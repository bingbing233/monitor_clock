package com.bing.monitorclock.engine

import android.content.Context
import androidx.camera.core.ImageProxy
import com.bing.monitorclock.camera.CameraManager
import com.bing.monitorclock.model.Behavior
import com.bing.monitorclock.model.VisionResult
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseDetectorOptionsBase
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * 基于 ML Kit 姿态检测的真实视觉引擎（实现 PRD 第七部分的 VisionEngine）。
 *
 * 与 MockVisionEngine 的区别：
 * - 输入来自 CameraX ImageAnalysis 的真实摄像头帧
 * - 用 ML Kit Pose Detection 提取 33 个关键点
 * - 用 PoseClassifier 把关键点映射为行为
 *
 * 注意：姿态检测无法识别"手机"物体，仅做保守姿态推断；证据不足返回 UNCERTAIN。
 */
class PoseVisionEngine(
    context: Context,
    private val cameraManager: CameraManager
) : VisionEngine {

    private val detector = PoseDetection.getClient(
        PoseDetectorOptions.Builder()
            .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
            .build()
    )

    private val busy = java.util.concurrent.atomic.AtomicBoolean(false)
    private var released = false

    /** 最近一次 ML Kit 原始分类结果，供 UI 展示更细信息。 */
    var lastClassification: PoseClassifier.Classification? = null
        private set

    /** 最近一次取景质量评估（校准页实时显示哪些关键点可见）。 */
    private val _framing = MutableStateFlow(PoseClassifier.FramingAssessment())
    val framing: StateFlow<PoseClassifier.FramingAssessment> = _framing.asStateFlow()


    override fun analyze(): Flow<VisionResult> = kotlinx.coroutines.flow.flow {
        // 串行推理：同一时间只有一个检测任务（PRD 24.5 / 12.4）。
        // 帧监听器只投递信号，真正的推理在协程中串行执行，避免任务堆积。
        while (!released) {
            val frame = frameSignal.receive()
            val imageProxy = frame
            try {
                val result = detect(imageProxy)
                emit(result)
            } finally {
                imageProxy.close()
            }
        }
    }

    /** 帧信号通道：CameraManager 的监听器把最新帧投递进来。 */
    private val frameSignal = kotlinx.coroutines.channels.Channel<ImageProxy>(capacity = 1)

    init {
        cameraManager.setFrameListener { proxy ->
            // STRATEGY_KEEP_ONLY_LATEST + capacity=1：丢旧帧，只保留最新帧（PRD 12.4）。
            if (!busy.get()) {
                busy.set(true)
                val offered = frameSignal.trySend(proxy).isSuccess
                if (!offered) busy.set(false)
            } else {
                proxy.close()
            }
        }
    }

    /** 在 ImageProxy 上执行 ML Kit 姿态检测。 */
    private suspend fun detect(proxy: ImageProxy): VisionResult {
        val result = VisionResult(
            behavior = Behavior.UNCERTAIN,
            confidence = 0f,
            reason = "暂时无法判断",
            timestamp = System.currentTimeMillis()
        )
        val mediaImage = proxy.image ?: run {
            busy.set(false)
            return result
        }
        val image = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
        return try {
            val pose = suspendCancellableCoroutine { cont ->
                detector.process(image)
                    .addOnSuccessListener { cont.resume(it) }
                    .addOnFailureListener { cont.resume(null) }
            }
            // 取景评估独立于行为分类：即使人体不全（classify 会提前返回 ABSENT），
            // 也要告诉用户画面里到底看到了哪些部位，供校准页引导调整。
            if (pose != null) {
                _framing.value = PoseClassifier.assessFraming(pose)
            }
            val classification = if (pose != null) PoseClassifier.classify(pose) else null
            lastClassification = classification
            busy.set(false)
            classification?.let {
                VisionResult(it.behavior, it.confidence, it.reason, System.currentTimeMillis())
            } ?: result.copy(reason = "姿态检测失败，安全降级为 UNCERTAIN")
        } catch (e: Exception) {
            busy.set(false)
            result.copy(reason = "姿态检测异常：${e.message ?: "未知错误"}")
        }
    }

    /** 恢复推理前调用：清空忙碌标志，避免 flow 取消后残留 busy=true 导致丢帧。 */
    fun resetForResume() {
        busy.set(false)
        // 清空通道中的过期帧（PRD 20：恢复时清理旧窗口）。
        while (frameSignal.tryReceive().getOrNull()?.let { it.close(); true } == true) { /* drain */ }
    }

    override fun inject(behavior: Behavior) {
        // 真实引擎不支持手动注入；演示请用 Mock 模式。
    }

    override fun release() {
        released = true
        cameraManager.setFrameListener(null)
        detector.close()
    }
}
