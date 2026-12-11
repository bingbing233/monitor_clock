package com.bing.monitorclock.viewmodel

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bing.monitorclock.camera.CameraManager
import com.bing.monitorclock.engine.BehaviorEngine
import com.bing.monitorclock.engine.GemmaModelManager
import com.bing.monitorclock.engine.GemmaVisionEngine
import com.bing.monitorclock.engine.MockVisionEngine
import com.bing.monitorclock.engine.PoseClassifier
import com.bing.monitorclock.engine.PoseVisionEngine
import com.bing.monitorclock.engine.ReminderChannel
import com.bing.monitorclock.engine.ReminderManager
import com.bing.monitorclock.engine.VisionEngine
import com.bing.monitorclock.model.AppSettings
import com.bing.monitorclock.model.Behavior
import com.bing.monitorclock.model.BehaviorEvent
import com.bing.monitorclock.model.BehaviorState
import com.bing.monitorclock.model.FocusPhase
import com.bing.monitorclock.model.FocusSession
import com.bing.monitorclock.model.FocusSummary
import com.bing.monitorclock.model.Screen
import com.bing.monitorclock.model.VisionMode
import com.bing.monitorclock.model.VisionResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 应用核心状态与业务协调（PRD 中的 FocusManager + 页面状态）。
 * 各模块通过接口组合，CameraX / AI 实现可替换而不影响本层。
 */
class FocusViewModel(application: Application) : AndroidViewModel(application) {

    // ---- 导航 ----
    var screen by mutableStateOf<Screen>(Screen.Home)
        private set

    fun navigate(screen: Screen) {
        // 模型功能关闭时禁止进入模型管理页（防呆，避免深层入口绕过开关）。
        this.screen = if (screen == Screen.ModelManager && !gemmaEnabled) Screen.Settings else screen
    }

    fun navigateBack() {
        // 监督页返回视为结束当前任务并查看结果。
        if (screen == Screen.Focus) {
            finishFocus()
            return
        }
        screen = when (screen) {
            Screen.Setup, Screen.History, Screen.Settings, Screen.Result, Screen.ModelManager -> Screen.Home
            Screen.Calibration -> Screen.Setup
            Screen.Home -> Screen.Home
            Screen.Focus -> Screen.Home
        }
    }

    // ---- 设置 ----
    var settings by mutableStateOf(AppSettings())
        private set

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        settings = transform(settings)
    }

    // ---- 专注任务状态 ----
    var focusPhase by mutableStateOf(FocusPhase.IDLE)
        private set
    var remainingSec by mutableStateOf(0L)
        private set
    var totalPlannedSec by mutableStateOf(0L)
        private set
    var elapsedSec by mutableStateOf(0L)
        private set
    var distractionCount by mutableStateOf(0)
        private set
    var pauseCount by mutableStateOf(0)
        private set
    var behaviorSnapshot by mutableStateOf(BehaviorEngine.Snapshot())
        private set
    var reminderText by mutableStateOf("")
        private set
    /** 静音/振动时的弹窗提醒内容，null 表示不显示弹窗。 */
    var reminderDialog by mutableStateOf<String?>(null)
        private set
    /** 最近一次提醒采用的通道，供 UI 区分展示。 */
    var lastReminderChannel by mutableStateOf<ReminderChannel?>(null)
        private set
    var sessions by mutableStateOf<List<FocusSession>>(emptyList())
        private set
    var behaviorEvents by mutableStateOf<List<BehaviorEvent>>(emptyList())
        private set
    var summary by mutableStateOf<FocusSummary?>(null)
        private set

    private val behaviorEngine = BehaviorEngine()
    private val mockVisionEngine = MockVisionEngine()
    val cameraManager = CameraManager(application)
    private val poseVisionEngine = PoseVisionEngine(application, cameraManager)
    val gemmaModelManager = GemmaModelManager(application)
    val gemmaVisionEngine = GemmaVisionEngine(application, cameraManager, gemmaModelManager)
    private val reminderManager = ReminderManager(application)

    /** Gemma 引擎状态（后端类型/就绪/推理次数），供 UI 展示。 */
    var gemmaStatus by mutableStateOf(gemmaVisionEngine.currentStatus())
        private set

    /** 端侧模型功能总开关；默认关闭（AppSettings.gemmaEnabled = false）。 */
    val gemmaEnabled: Boolean get() = settings.gemmaEnabled

    /**
     * 当前可选的识别模式：模型功能关闭时只暴露「姿态 / 模拟演示」，
     * 开启后才追加「Gemma 语义 / 融合识别」。
     */
    val availableVisionModes: List<VisionMode>
        get() = if (gemmaEnabled) VisionMode.entries
        else listOf(VisionMode.POSE, VisionMode.MOCK)

    /** 视觉识别模式：默认真实 ML Kit 姿态识别，可切回模拟演示。 */
    var visionMode by mutableStateOf(VisionMode.POSE)
        private set

    /** 摄像头权限是否已授予（由 UI 层申请后通知）。 */
    var cameraPermissionGranted by mutableStateOf(false)
        private set

    /** 摄像头是否已绑定成功。 */
    var cameraReady by mutableStateOf(false)
        private set

    /** 校准页实时取景评估（哪些关键点可见、是否达标）。 */
    var framing by mutableStateOf(PoseClassifier.FramingAssessment())
        private set

    /** 是否处于校准自检阶段（校准页 collect analyze() 但不喂给行为引擎）。 */
    private var calibrationJob: Job? = null

    /** 由 UI 层传入的 LifecycleOwner，用于绑定 CameraX。 */
    private var lifecycleOwner: androidx.lifecycle.LifecycleOwner? = null

    /** Gemma 状态轮询任务；模型功能关闭时不启动、开启时才常驻。 */
    private var gemmaPollingJob: Job? = null

    init {
        // 持续镜像姿态引擎的取景评估，供校准页实时显示。
        viewModelScope.launch {
            poseVisionEngine.framing.collect { framing = it }
        }
        // 模型功能默认关闭：不启动轮询、不初始化、不加载模型。
        if (gemmaEnabled) startGemmaStatusPolling()
    }

    /** UI 层在获得 CAMERA 权限后调用。绑定到当前页面所需的模式。 */
    fun onCameraPermissionGranted(owner: androidx.lifecycle.LifecycleOwner) {
        cameraPermissionGranted = true
        lifecycleOwner = owner
        rebindCameraForState()
    }

    /**
     * 根据当前页面/阶段决定是否需要帧分析并重新绑定。
     * CameraPreview 在每次组合（校准页↔监督页）时都会回调授权，若固定 bind(false)
     * 会覆盖监督页与校准自检所需的分析模式，导致姿态识别失效——故集中到此处判断。
     */
    private fun rebindCameraForState() {
        val needAnalysis = when {
            focusPhase == FocusPhase.RUNNING -> true
            focusPhase == FocusPhase.IDLE && screen == Screen.Calibration -> true
            else -> false
        }
        bindCamera(enableAnalysis = needAnalysis)
    }

    fun onCameraPermissionDenied() {
        cameraPermissionGranted = false
        cameraReady = false
    }

    /** 是否需要摄像头：除 MOCK 外都需要。 */
    private val usesCamera: Boolean
        get() = visionMode != VisionMode.MOCK

    /** 是否依赖姿态关键点（POSE / HYBRID 的主链路）。UI 层据此决定是否显示取景自检。 */
    val usesPose: Boolean
        get() = visionMode == VisionMode.POSE || visionMode == VisionMode.HYBRID

    private fun bindCamera(enableAnalysis: Boolean) {
        val owner = lifecycleOwner ?: return
        if (!usesCamera) return
        try {
            cameraManager.bind(owner, enableAnalysis)
            cameraReady = true
        } catch (e: Exception) {
            cameraReady = false
        }
    }

    /**
     * 校准阶段启动取景自检：以分析模式绑定摄像头，collect 姿态帧但只刷新取景评估，
     * 不喂给行为引擎、不计时、不触发提醒。
     */
    fun startCalibration() {
        if (!usesPose || !cameraPermissionGranted) return
        bindCamera(enableAnalysis = true)
        calibrationJob?.cancel()
        poseVisionEngine.resetForResume()
        calibrationJob = viewModelScope.launch {
            poseVisionEngine.analyze().collect { /* 校准只更新 framing，忽略行为结果 */ }
        }
    }

    /** 离开校准页时停止自检并回到纯预览绑定。 */
    fun stopCalibration() {
        calibrationJob?.cancel()
        calibrationJob = null
        if (usesCamera && cameraPermissionGranted && focusPhase == FocusPhase.IDLE) {
            bindCamera(enableAnalysis = false)
        }
    }

    /** 取景是否达标：POSE/HYBRID 需关键点可见；GEMMA/MOCK 用 Gemma 引擎就绪或无需校准。 */
    val calibrationPassed: Boolean
        get() = when (visionMode) {
            VisionMode.MOCK -> true
            VisionMode.GEMMA -> gemmaStatus.ready || gemmaStatus.backend == GemmaVisionEngine.BackendKind.SIMULATED
            VisionMode.POSE, VisionMode.HYBRID -> framing.ready
        }

    /** 切换识别模式。需要摄像头的模式若已授权则绑定。 */
    fun switchVisionMode(mode: VisionMode) {
        if (visionMode == mode) return
        // 模型功能关闭时，Gemma 语义 / 融合识别不可选。
        if (!gemmaEnabled && (mode == VisionMode.GEMMA || mode == VisionMode.HYBRID)) return
        stopVision()
        visionMode = mode
        when {
            mode == VisionMode.MOCK -> {
                cameraManager.unbind()
                cameraReady = false
            }
            cameraPermissionGranted -> {
                bindCamera(enableAnalysis = focusPhase == FocusPhase.RUNNING)
            }
        }
        // 切到 Gemma 相关模式时尝试初始化真实引擎（后台）。
        if (mode == VisionMode.GEMMA || mode == VisionMode.HYBRID) {
            ensureGemmaInitialized()
        }
        if (focusPhase == FocusPhase.RUNNING) startVision()
    }

    /** 主视觉引擎：GEMMA 模式直接用 Gemma；POSE/HYBRID 用姿态作主链路；MOCK 用模拟。 */
    private val visionEngine: VisionEngine
        get() = when (visionMode) {
            VisionMode.POSE, VisionMode.HYBRID -> poseVisionEngine
            VisionMode.GEMMA -> gemmaVisionEngine
            VisionMode.MOCK -> mockVisionEngine
        }

    /** 最近一次 Gemma 复核的文字说明，供 UI 展示。 */
    var gemmaReviewText by mutableStateOf("")
        private set
    /** Gemma 是否正在复核（推理中）。 */
    var gemmaReviewing by mutableStateOf(false)
        private set

    private var visionJob: Job? = null
    private var gemmaReviewJob: Job? = null
    private var timerJob: Job? = null
    private var sessionStartAt = 0L
    private var lastEventStart = 0L
    private var lastEventBehavior: Behavior? = null
    private var lastGemmaReviewAt = 0L

    companion object {
        /** HYBRID 下 Gemma 复核的最小间隔（避免秒级推理拖垮体验）。 */
        const val GEMMA_REVIEW_INTERVAL_MS = 12_000L
    }

    /** 异步初始化 Gemma 真实引擎（失败安全降级为模拟），并同步状态到 UI。 */
    private fun ensureGemmaInitialized() {
        if (!gemmaEnabled) return // 模型功能关闭时绝不加载模型
        viewModelScope.launch {
            gemmaVisionEngine.initializeRealIfPossible()
            gemmaStatus = gemmaVisionEngine.currentStatus()
        }
    }

    /** 持续刷新 Gemma 引擎状态（推理次数/错误等），供 UI 观察。仅模型功能开启时运行。 */
    private fun startGemmaStatusPolling() {
        if (gemmaPollingJob?.isActive == true) return
        gemmaPollingJob = viewModelScope.launch {
            while (isActive) {
                delay(1_000)
                val cur = gemmaVisionEngine.currentStatus()
                if (cur != gemmaStatus) gemmaStatus = cur
            }
        }
    }

    private fun stopGemmaStatusPolling() {
        gemmaPollingJob?.cancel()
        gemmaPollingJob = null
    }

    /**
     * 开启/关闭端侧模型功能（默认关闭）。
     * - 开启：启动状态轮询；若模型已下载则后台尝试初始化（失败安全降级）。
     * - 关闭：把 GEMMA/HYBRID 模式回退到姿态、取消复核、卸载已加载模型、停止轮询、清理展示状态。
     */
    fun setGemmaEnabled(enabled: Boolean) {
        if (settings.gemmaEnabled == enabled) return
        updateSettings { it.copy(gemmaEnabled = enabled) }
        if (enabled) {
            startGemmaStatusPolling()
            if (gemmaModelManager.state.value.installed) ensureGemmaInitialized()
        } else {
            if (visionMode == VisionMode.GEMMA || visionMode == VisionMode.HYBRID) {
                switchVisionMode(VisionMode.POSE)
            }
            gemmaReviewJob?.cancel()
            gemmaReviewJob = null
            gemmaReviewing = false
            gemmaReviewText = ""
            gemmaVisionEngine.unloadModel()
            stopGemmaStatusPolling()
            gemmaStatus = gemmaVisionEngine.currentStatus()
        }
    }

    val isDemoRunning: Boolean get() = mockVisionEngine.isDemoRunning

    // ---- 任务生命周期 ----

    /** 从设置页进入校准页：创建任务但不开始计时与推理。 */
    fun prepareFocus() {
        // 重新进入校准页时重新绑定摄像头预览（上一次结束后已 unbind）。
        if (usesCamera && cameraPermissionGranted) {
            bindCamera(enableAnalysis = false)
        }
        totalPlannedSec = settings.focusDurationMin * 60L
        remainingSec = totalPlannedSec
        elapsedSec = 0L
        distractionCount = 0
        pauseCount = 0
        behaviorEngine.reset()
        behaviorSnapshot = behaviorEngine.snapshot()
        reminderText = ""
        reminderDialog = null
        lastReminderChannel = null
        focusPhase = FocusPhase.IDLE
        navigate(Screen.Calibration)
    }

    /** 校准完成，开始监督（PRD 20：开始监督流程）。 */
    fun startFocus(force: Boolean = false) {
        if (focusPhase == FocusPhase.RUNNING) return
        // 取景未达标时默认拦截；force 为用户确认"仍要开始"的逃生口，避免极端情况卡死。
        if (!force && !calibrationPassed) return
        stopCalibration()
        sessionStartAt = System.currentTimeMillis()
        lastEventStart = sessionStartAt
        lastEventBehavior = behaviorSnapshot.lastResult?.behavior
        focusPhase = FocusPhase.RUNNING
        navigate(Screen.Focus)
        if (usesCamera) {
            if (cameraPermissionGranted) {
                bindCamera(enableAnalysis = true)
            }
            cameraManager.resumeAnalysis()
        }
        // GEMMA / HYBRID 模式确保 Gemma 引擎已初始化（后台，失败自动降级）。
        if (visionMode == VisionMode.GEMMA || visionMode == VisionMode.HYBRID) {
            ensureGemmaInitialized()
        }
        startTimer()
        startVision()
    }

    /** 暂停监督（PRD 20：停止采集与推理、暂停计时）。 */
    fun pauseFocus() {
        if (focusPhase != FocusPhase.RUNNING) return
        focusPhase = FocusPhase.PAUSED
        pauseCount++
        stopVision()
        if (usesCamera) cameraManager.pauseAnalysis()
        timerJob?.cancel()
        timerJob = null
        behaviorEngine.reset() // 清理过期帧与时间窗口（PRD 恢复时清理）
    }

    /** 恢复监督（PRD 20：重新绑定、清理旧窗口、恢复计时）。 */
    fun resumeFocus() {
        if (focusPhase != FocusPhase.PAUSED) return
        focusPhase = FocusPhase.RUNNING
        behaviorEngine.reset()
        behaviorSnapshot = behaviorEngine.snapshot()
        if (usesCamera) cameraManager.resumeAnalysis()
        startTimer()
        startVision()
    }

    /** 结束监督并保存记录（PRD 20：释放资源、保存专注记录）。 */
    fun finishFocus() {
        stopVision()
        gemmaReviewJob?.cancel()
        gemmaReviewJob = null
        if (usesCamera) cameraManager.unbind()
        cameraReady = false
        timerJob?.cancel()
        timerJob = null
        if (focusPhase == FocusPhase.FINISHED) return

        focusPhase = FocusPhase.FINISHED
        val endTime = System.currentTimeMillis()
        closeBehaviorEvent(endTime)

        val session = FocusSession(
            startTime = sessionStartAt,
            endTime = endTime,
            plannedDurationSec = totalPlannedSec,
            actualDurationSec = elapsedSec,
            distractionCount = distractionCount,
            pauseCount = pauseCount
        )
        sessions = listOf(session) + sessions
        summary = FocusSummary(
            plannedSec = totalPlannedSec,
            actualSec = elapsedSec,
            effectiveSec = (elapsedSec - distractionCount * settings.phoneReminderSec).coerceAtLeast(0L),
            distractionCount = distractionCount,
            pauseCount = pauseCount
        )
        navigate(Screen.Result)
    }

    /** demo：直接跳到完成页，便于快速查看结果。 */
    fun finishNow() = finishFocus()

    // ---- 提醒 ----

    /** 触发提醒：语音通道用横幅，静音/振动通道用振动 + 弹窗。 */
    private fun triggerReminder(now: Long) {
        distractionCount++
        val outcome = reminderManager.notify(now)
        lastReminderChannel = outcome.channel
        reminderText = when (outcome.channel) {
            ReminderChannel.VOICE -> outcome.message
            ReminderChannel.VIBRATE_DIALOG -> "静音模式：已振动提醒 — ${outcome.message}"
        }
        if (outcome.channel == ReminderChannel.VIBRATE_DIALOG) {
            reminderDialog = outcome.message
        }
        behaviorEngine.acknowledgeReminder()
        behaviorSnapshot = behaviorEngine.snapshot()
    }

    /** 关闭提醒弹窗。 */
    fun dismissReminderDialog() {
        reminderDialog = null
    }

    /** demo：手动测试提醒效果（不受冷却限制，方便验证语音/振动弹窗切换）。 */
    fun testReminder() {
        triggerReminder(System.currentTimeMillis())
    }

    // ---- 计时与推理 ----

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive && focusPhase == FocusPhase.RUNNING && remainingSec > 0) {
                delay(1_000)
                if (focusPhase != FocusPhase.RUNNING) break
                remainingSec--
                elapsedSec++
                if (remainingSec <= 0) finishFocus()
            }
        }
    }

    private fun startVision() {
        visionJob?.cancel()
        if (usesPose) poseVisionEngine.resetForResume()
        visionJob = viewModelScope.launch {
            visionEngine.analyze().collect { result ->
                if (focusPhase != FocusPhase.RUNNING) return@collect
                consumeResult(result)

                // HYBRID：姿态持续判不出时，低频触发 Gemma 语义复核（不阻塞主链路）。
                if (
                    gemmaEnabled &&
                    visionMode == VisionMode.HYBRID &&
                    result.behavior == Behavior.UNCERTAIN &&
                    framing.ready
                ) {
                    triggerGemmaReview()
                }
            }
        }
    }

    /** 把一帧结果送入行为引擎并处理提醒（主引擎与 Gemma 复核共用）。 */
    private fun consumeResult(result: VisionResult) {
        if (focusPhase != FocusPhase.RUNNING) return
        recordBehaviorEvent(result.behavior)
        val snapshot = behaviorEngine.onResult(
            result = result,
            windowSize = 5,
            recoverMs = settings.recoverSec * 1_000L
        )
        behaviorSnapshot = snapshot

        if (snapshot.state == BehaviorState.NORMAL && reminderText.isNotEmpty()) {
            reminderText = ""
            behaviorEngine.clearSuspicion()
            behaviorSnapshot = behaviorEngine.snapshot()
        }

        val now = System.currentTimeMillis()
        if (
            behaviorEngine.shouldRemind(settings.phoneReminderSec * 1_000L) &&
            reminderManager.canRemind(now, settings.cooldownSec * 1_000L, settings.voiceEnabled)
        ) {
            triggerReminder(now)
        }
    }

    /**
     * 触发一次 Gemma 语义复核（HYBRID 模式）。
     * 条件：距上次复核超过间隔、当前无复核任务在进行。结果作为一帧送回行为引擎。
     */
    private fun triggerGemmaReview() {
        if (!gemmaEnabled) return
        val now = System.currentTimeMillis()
        if (now - lastGemmaReviewAt < GEMMA_REVIEW_INTERVAL_MS) return
        if (gemmaReviewJob?.isActive == true) return
        lastGemmaReviewAt = now
        gemmaReviewing = true
        gemmaReviewJob = viewModelScope.launch {
            val result = gemmaVisionEngine.analyzeOnce()
            if (focusPhase == FocusPhase.RUNNING) {
                consumeResult(result)
                gemmaReviewText = "${result.reason}（置信度 ${(result.confidence * 100).toInt()}%）"
                gemmaStatus = gemmaVisionEngine.currentStatus()
            }
            gemmaReviewing = false
        }
    }

    /** 下载 Gemma 模型（供 UI 调用），完成后自动尝试初始化真实引擎。 */
    fun downloadGemmaModel() {
        if (!gemmaEnabled) return
        viewModelScope.launch {
            val ok = gemmaModelManager.downloadModel()
            if (ok) {
                ensureGemmaInitialized()
            }
        }
    }

    /** demo：手动触发一次 Gemma 复核（供 UI 按钮验证）。 */
    fun testGemmaReview() {
        if (!gemmaEnabled) return
        if (gemmaReviewJob?.isActive == true) return
        gemmaReviewing = true
        gemmaReviewJob = viewModelScope.launch {
            val result = gemmaVisionEngine.analyzeOnce()
            if (focusPhase == FocusPhase.RUNNING) {
                consumeResult(result)
            }
            gemmaReviewText = result.reason
            gemmaStatus = gemmaVisionEngine.currentStatus()
            gemmaReviewing = false
        }
    }

    private fun stopVision() {
        visionJob?.cancel()
        visionJob = null
        gemmaReviewJob?.cancel()
        gemmaReviewJob = null
        gemmaReviewing = false
    }

    // ---- 行为注入（demo 交互） ----

    fun injectBehavior(behavior: Behavior) {
        mockVisionEngine.inject(behavior)
        behaviorSnapshot = behaviorEngine.snapshot()
    }

    fun injectBehavior(behavior: Behavior, reason: String) {
        mockVisionEngine.inject(behavior, reason)
    }

    fun toggleDemo(): Boolean {
        if (mockVisionEngine.isDemoRunning) {
            mockVisionEngine.stopDemo()
        } else {
            mockVisionEngine.startDemo()
        }
        return mockVisionEngine.isDemoRunning
    }

    // ---- 行为事件记录（只记录类型与时间，不保存画面） ----

    private fun recordBehaviorEvent(behavior: Behavior) {
        val now = System.currentTimeMillis()
        if (lastEventBehavior == null) {
            lastEventBehavior = behavior
            lastEventStart = now
            return
        }
        if (behavior != lastEventBehavior) {
            closeBehaviorEvent(now)
            lastEventBehavior = behavior
            lastEventStart = now
        }
    }

    private fun closeBehaviorEvent(endTime: Long) {
        val behavior = lastEventBehavior ?: return
        val event = BehaviorEvent(
            sessionId = sessionStartAt,
            behavior = behavior,
            startTime = lastEventStart,
            endTime = endTime
        )
        behaviorEvents = listOf(event) + behaviorEvents
        lastEventBehavior = null
    }

    /** 供历史页使用的示例记录，让 demo 首次进入也有内容。 */
    fun seedDemoSessionsIfNeeded() {
        if (sessions.isNotEmpty()) return
        val now = System.currentTimeMillis()
        sessions = listOf(
            FocusSession(
                startTime = now - 86_400_000L, endTime = now - 84_600_000L,
                plannedDurationSec = 25 * 60L, actualDurationSec = 23 * 60L + 12L,
                distractionCount = 1, pauseCount = 1
            ),
            FocusSession(
                startTime = now - 172_800_000L, endTime = now - 170_400_000L,
                plannedDurationSec = 25 * 60L, actualDurationSec = 25 * 60L,
                distractionCount = 0, pauseCount = 0
            ),
            FocusSession(
                startTime = now - 259_200_000L, endTime = now - 256_980_000L,
                plannedDurationSec = 25 * 60L, actualDurationSec = 22 * 60L + 5L,
                distractionCount = 3, pauseCount = 2
            )
        )
    }

    override fun onCleared() {
        stopVision()
        stopGemmaStatusPolling()
        calibrationJob?.cancel()
        timerJob?.cancel()
        reminderManager.release()
        mockVisionEngine.release()
        poseVisionEngine.release()
        gemmaVisionEngine.release()
        cameraManager.release()
        super.onCleared()
    }
}
