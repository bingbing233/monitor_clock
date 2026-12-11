package com.bing.monitorclock.engine

import android.content.Context
import com.bing.monitorclock.camera.CameraManager
import com.bing.monitorclock.model.Behavior
import com.bing.monitorclock.model.VisionResult
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Gemma 端侧多模态视觉引擎（PRD 第七 / 十一部分）。
 *
 * 双后端设计（保证 demo 在任何设备都能跑通）：
 * - REAL：模型已下载 + 设备内存达标 → 加载 LiteRT-LM，ImageFile + 文本提示 → JSON 解析。
 * - SIMULATED：模型缺失/设备不达标/加载失败 → 模拟 Gemma 的语义判断，标注来源。
 *
 * 设计要点：
 * - Gemma 推理很慢（秒级），采用低频取帧（默认每 10 秒一次），不逐帧调用（PRD 12.3）。
 * - 帧来自 CameraManager 的 JPEG 快照，写临时文件供 ImageFile 读取。
 * - 通过 [ready] / [backend] / [lastError] 暴露状态给 UI。
 */
class GemmaVisionEngine(
    private val context: Context,
    private val cameraManager: CameraManager,
    private val modelManager: GemmaModelManager
) : VisionEngine {

    /** 实际使用的后端。 */
    enum class BackendKind { REAL, SIMULATED }

    data class Status(
        val backend: BackendKind = BackendKind.SIMULATED,
        val ready: Boolean = false,
        val initializing: Boolean = false,
        val lastError: String? = null,
        val inferenceCount: Int = 0,
        val lastRawOutput: String = ""
    )

    @Volatile
    private var status = Status()
    fun currentStatus(): Status = status

    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private var released = false
    private var simulatedBehavior = Behavior.UNCERTAIN
    private var simulatedReason: String? = null

    /** 低频推理间隔：默认 10 秒（PRD 12.3 建议不逐帧）。 */
    var intervalMs: Long = 10_000L

    /** 临时图片文件（复用，避免频繁创建）。 */
    private val frameFile: File by lazy { File(context.cacheDir, "gemma_frame.jpg") }

    /**
     * 尝试初始化真实引擎。成功返回 true；任何失败都安全降级为 SIMULATED。
     * 应在后台线程调用（initialize 可能耗时 10 秒以上）。
     */
    suspend fun initializeRealIfPossible(): Boolean = withContext(Dispatchers.IO) {
        if (status.ready && status.backend == BackendKind.REAL) return@withContext true
        val st = modelManager.state.value
        if (!st.installed || st.path == null) {
            status = status.copy(
                backend = BackendKind.SIMULATED,
                lastError = "模型未下载，使用模拟推理"
            )
            return@withContext false
        }
        if (!modelManager.deviceMeetsRequirement()) {
            status = status.copy(
                backend = BackendKind.SIMULATED,
                lastError = "设备内存不足（${modelManager.deviceTotalRamMb()}MB），使用模拟推理"
            )
            return@withContext false
        }
        status = status.copy(initializing = true, lastError = null)
        try {
            val config = EngineConfig(
                modelPath = st.path!!,
                backend = Backend.CPU(),          // 先 CPU，兼容性最好；GPU 需 OpenCL，旧机多不支持
                visionBackend = Backend.CPU(),
                maxNumImages = 1,
                cacheDir = context.cacheDir.absolutePath
            )
            val eng = Engine(config)
            eng.initialize()
            val conv = eng.createConversation(
                ConversationConfig(
                    systemInstruction = Contents.of(GemmaResultParser.SYSTEM_PROMPT),
                    maxOutputToken = 128
                )
            )
            engine = eng
            conversation = conv
            status = status.copy(
                backend = BackendKind.REAL, ready = true,
                initializing = false, lastError = null
            )
            true
        } catch (e: Exception) {
            engine?.close()
            engine = null
            conversation = null
            status = status.copy(
                backend = BackendKind.SIMULATED,
                ready = false, initializing = false,
                lastError = "模型加载失败：${e.message ?: "未知错误"}，降级模拟推理"
            )
            false
        }
    }

    /**
     * analyze()：每 [intervalMs] 产出一次结果。
     * - REAL：取摄像头快照 → 模型推理 → 解析。
     * - SIMULATED：产出可注入的模拟结果（供 UI/融合调度演示）。
     */
    override fun analyze(): Flow<VisionResult> = flow {
        cameraManager.setSnapshotEnabled(true)
        while (!released) {
            val result = if (status.backend == BackendKind.REAL && status.ready) {
                runRealInference()
            } else {
                simulatedResult()
            }
            emit(result)
            delay(intervalMs)
        }
        cameraManager.setSnapshotEnabled(false)
    }

    /** 手动触发一次真实推理（供融合调度在 UNCERTAIN 时调用）。 */
    suspend fun analyzeOnce(): VisionResult = withContext(Dispatchers.IO) {
        if (status.backend == BackendKind.REAL && status.ready) {
            // HYBRID 模式未走 analyze()，需主动开启快照采集。
            cameraManager.setSnapshotEnabled(true)
            runRealInference()
        } else {
            simulatedResult()
        }
    }

    /** 真实推理：从快照 Flow 取最新 JPEG → 写临时文件 → 模型看图回答 → 解析 JSON。 */
    private suspend fun runRealInference(): VisionResult = withContext(Dispatchers.IO) {
        val conv = conversation
        if (conv == null) {
            return@withContext VisionResult(
                Behavior.UNCERTAIN, 0.2f, "Gemma 会话未初始化", System.currentTimeMillis()
            )
        }
        // 等待最多 1.5 秒拿到一帧快照（StateFlow 当前值可能尚未就绪）。
        val snapshot = withTimeoutOrNull(1_500L) {
            cameraManager.snapshot.filterNotNull().firstOrNull()
        }
        if (snapshot == null) {
            return@withContext VisionResult(
                Behavior.UNCERTAIN, 0.2f, "Gemma 等待摄像头画面", System.currentTimeMillis()
            )
        }
        try {
            FileOutputStream(frameFile).use { it.write(snapshot) }
            val contents = Contents.of(
                Content.ImageFile(frameFile.absolutePath),
                Content.Text("判断画面中用户此刻的行为，只输出约定的 JSON。")
            )
            // sendMessage 是同步阻塞调用，已在 IO 调度器执行。
            val reply: Message = conv.sendMessage(contents)
            val raw = reply.contents.contents
                .filterIsInstance<Content.Text>()
                .joinToString("") { it.text }
            status = status.copy(
                inferenceCount = status.inferenceCount + 1,
                lastRawOutput = raw.take(300)
            )
            GemmaResultParser.parse(raw)
        } catch (e: Exception) {
            status = status.copy(lastError = "推理异常：${e.message ?: "未知错误"}")
            VisionResult(
                Behavior.UNCERTAIN, 0.2f,
                "Gemma 推理异常，安全降级：${e.message ?: "未知错误"}",
                System.currentTimeMillis()
            )
        }
    }

    /** 模拟推理：产出可注入结果，标注来源为 Gemma（模拟）。 */
    private fun simulatedResult(): VisionResult {
        val behavior = simulatedBehavior
        return VisionResult(
            behavior = behavior,
            confidence = MockVisionEngine.defaultConfidence(behavior),
            reason = simulatedReason ?: "Gemma 模拟推理：${MockVisionEngine.defaultReason(behavior)}",
            timestamp = System.currentTimeMillis()
        )
    }

    /** 注入模拟结果（仅在 SIMULATED 后端生效，供演示/测试）。 */
    fun injectSimulated(behavior: Behavior, reason: String? = null) {
        simulatedBehavior = behavior
        simulatedReason = reason
    }

    override fun inject(behavior: Behavior) {
        injectSimulated(behavior)
    }

    /**
     * 卸载已加载的模型并回到模拟后端，但**不结束引擎生命周期**（不置 released），
     * 以便用户再次开启模型功能时可以重新 initialize。用于「关闭模型功能」时释放内存。
     */
    fun unloadModel() {
        try { conversation?.close() } catch (_: Exception) {}
        try { engine?.close() } catch (_: Exception) {}
        conversation = null
        engine = null
        cameraManager.setSnapshotEnabled(false)
        status = status.copy(
            backend = BackendKind.SIMULATED,
            ready = false,
            initializing = false,
            lastError = "模型功能已关闭"
        )
    }

    override fun release() {
        released = true
        cameraManager.setSnapshotEnabled(false)
        try { conversation?.close() } catch (_: Exception) {}
        try { engine?.close() } catch (_: Exception) {}
        conversation = null
        engine = null
        status = status.copy(ready = false)
    }
}
