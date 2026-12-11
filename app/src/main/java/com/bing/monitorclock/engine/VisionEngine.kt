package com.bing.monitorclock.engine

import com.bing.monitorclock.model.Behavior
import com.bing.monitorclock.model.VisionResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * 统一视觉模型接口（PRD 第五部分：VisionEngine）。
 * 真实版由 GemmaEngine 实现，demo 使用 MockVisionEngine。
 * 业务层只依赖此接口，未来替换模型不影响上层。
 */
interface VisionEngine {
    /** 持续产出识别结果。真实实现中每帧来自摄像头 + 模型推理。 */
    fun analyze(): Flow<VisionResult>

    /** 外部注入下一帧的行为（demo 用：模拟用户行为切换）。 */
    fun inject(behavior: Behavior)

    /** 释放资源。 */
    fun release()
}

/**
 * 模拟视觉引擎：不接摄像头、不加载模型。
 * - 默认以固定间隔产出一帧识别结果，模拟抽帧（PRD 12.2 每 2 秒）。
 * - 支持手动注入行为，以及自动演示剧本，便于完整演示状态机与提醒流程。
 *
 * demo 中 confidence 仅作展示，业务判断不依赖它（PRD 11.2 / 24.11）。
 */
class MockVisionEngine : VisionEngine {

    private var currentBehavior = Behavior.READING
    private var reasonOverride: String? = null
    private var released = false

    /** 自动演示剧本：依次为各状态分配停留的帧数。 */
    private var demoScript: List<Behavior> = emptyList()
    private var demoIndex = 0
    private var demoRunning = false

    override fun analyze(): Flow<VisionResult> = flow {
        while (!released) {
            emit(nextResult())
            delay(FRAME_INTERVAL_MS)
        }
    }

    override fun inject(behavior: Behavior) {
        currentBehavior = behavior
        reasonOverride = null
        demoRunning = false
        demoScript = emptyList()
    }

    /** 注入一帧并自定义判断依据文本，用于演示 AI 返回的 reason。 */
    fun inject(behavior: Behavior, reason: String) {
        currentBehavior = behavior
        reasonOverride = reason
        demoRunning = false
        demoScript = emptyList()
    }

    /** 启动自动演示：走一遍 阅读→玩手机→(提醒)→恢复→离开→返回 的完整剧本。 */
    fun startDemo() {
        demoScript = listOf(
            Behavior.READING, Behavior.READING,
            Behavior.PHONE_USE, Behavior.PHONE_USE, Behavior.PHONE_USE,
            Behavior.PHONE_USE, Behavior.PHONE_USE, Behavior.PHONE_USE,
            Behavior.READING, Behavior.READING,
            Behavior.ABSENT, Behavior.ABSENT,
            Behavior.READING
        )
        demoIndex = 0
        demoRunning = true
    }

    fun stopDemo() {
        demoRunning = false
        demoScript = emptyList()
    }

    val isDemoRunning: Boolean get() = demoRunning

    private fun nextResult(): VisionResult {
        val behavior = if (demoRunning && demoScript.isNotEmpty()) {
            val b = demoScript[demoIndex % demoScript.size]
            demoIndex++
            // 播完一轮后回到阅读状态，避免无限循环演示。
            if (demoIndex >= demoScript.size) {
                demoRunning = false
                currentBehavior = Behavior.READING
            }
            b
        } else {
            currentBehavior
        }
        return VisionResult(
            behavior = behavior,
            confidence = defaultConfidence(behavior),
            reason = reasonOverride ?: defaultReason(behavior),
            timestamp = System.currentTimeMillis()
        )
    }

    override fun release() {
        released = true
        demoRunning = false
    }

    companion object {
        /** 每 2 秒抽一帧，与 PRD 12.2 一致；demo 中保持此节奏让状态变化可观察。 */
        const val FRAME_INTERVAL_MS = 2_000L

        fun defaultConfidence(behavior: Behavior): Float = when (behavior) {
            Behavior.PHONE_USE -> 0.87f
            Behavior.READING -> 0.91f
            Behavior.WRITING -> 0.88f
            Behavior.COMPUTER_WORK -> 0.90f
            Behavior.ABSENT -> 0.95f
            Behavior.OTHER -> 0.72f
            Behavior.UNCERTAIN -> 0.41f
        }

        fun defaultReason(behavior: Behavior): String = when (behavior) {
            Behavior.PHONE_USE -> "用户低头并持续注视手中的手机"
            Behavior.READING -> "用户低头阅读纸质材料，手部无明显手机操作"
            Behavior.WRITING -> "用户俯身书写，手中为纸笔"
            Behavior.COMPUTER_WORK -> "用户面向电脑屏幕工作"
            Behavior.ABSENT -> "画面中未检测到用户"
            Behavior.OTHER -> "用户在进行其他正常活动"
            Behavior.UNCERTAIN -> "画面不清晰或行为证据不足"
        }
    }
}
