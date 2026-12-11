package com.bing.monitorclock.engine

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import java.util.Locale

/** 提醒采用的实际通道。 */
enum class ReminderChannel {
    VOICE,             // 有声音，TTS 语音播报
    VIBRATE_DIALOG     // 静音/振动/无媒体音量，改为振动 + 弹窗
}

/** 一次提醒的结果，供 UI 决定展示形式。 */
data class ReminderOutcome(
    val message: String,
    val channel: ReminderChannel
)

/**
 * ReminderManager：提醒管理（PRD 第 16 节）。
 * - 独立管理 TTS 初始化、播报、冷却时间、防重复播报。
 * - 设备处于静音/振动、或媒体音量为 0、或 TTS 不可用时，不播报语音，改为振动 + 弹窗。
 * - 不写在 CameraAnalyzer / VisionEngine 中。
 */
class ReminderManager(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    /** 上次提醒时间戳，用于冷却判断。 */
    private var lastReminderAt = 0L

    init {
        tts = TextToSpeech(appContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                val result = tts?.setLanguage(Locale.CHINA)
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.setLanguage(Locale.US)
                }
            }
        }
    }

    /** 是否允许提醒：语音开关开启 + 冷却时间已过。 */
    fun canRemind(now: Long, cooldownMs: Long, voiceEnabled: Boolean): Boolean {
        if (!voiceEnabled) return false
        if (lastReminderAt == 0L) return true
        return now - lastReminderAt >= cooldownMs
    }

    /**
     * 触发一次提醒，自动根据当前音频状态选择通道。
     * 返回提醒结果供 UI 决定是文字横幅还是弹窗。
     */
    fun notify(now: Long): ReminderOutcome {
        lastReminderAt = now
        val message = REMINDER_MESSAGES[messageIndex % REMINDER_MESSAGES.size]
        messageIndex++
        lastSpokenMessage = message

        val channel = if (canPlayVoice()) {
            tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "focus_reminder")
            ReminderChannel.VOICE
        } else {
            vibrate()
            ReminderChannel.VIBRATE_DIALOG
        }
        return ReminderOutcome(message, channel)
    }

    /** 是否具备语音播报条件：TTS 就绪 + 非静音/振动模式 + 媒体音量大于 0。 */
    private fun canPlayVoice(): Boolean {
        if (!ttsReady || tts == null) return false
        val am = audioManager ?: return false
        if (am.ringerMode == AudioManager.RINGER_MODE_SILENT ||
            am.ringerMode == AudioManager.RINGER_MODE_VIBRATE
        ) return false
        // 注意：TTS 走 STREAM_MUSIC，媒体音量为 0 时同样"没开声音"。
        if (am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) return false
        return true
    }

    private fun vibrate() {
        val pattern = longArrayOf(0, 220, 120, 220, 120, 380)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = appContext.getSystemService(VibratorManager::class.java)
                val effect = VibrationEffect.createWaveform(pattern, -1)
                manager?.vibrate(android.os.CombinedVibration.createParallel(effect))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(pattern, -1)
                }
            }
        } catch (e: Exception) {
            // 设备无振动器时静默降级，弹窗仍会显示。
        }
    }

    var lastSpokenMessage: String = ""
        private set

    private var messageIndex = 0

    /** 冷却剩余毫秒，供 UI 展示。 */
    fun cooldownRemaining(now: Long, cooldownMs: Long): Long {
        if (lastReminderAt == 0L) return 0L
        return (cooldownMs - (now - lastReminderAt)).coerceAtLeast(0L)
    }

    fun release() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        ttsReady = false
    }

    companion object {
        val REMINDER_MESSAGES = listOf(
            "注意一下，别玩手机啦。",
            "手机先放一放，继续加油。",
            "别分心了，继续完成今天的目标。"
        )
    }
}
