package com.bing.monitorclock.model

/**
 * AI 视觉模型输出的行为类别（对应 PRD 7.1）。
 * demo 中由 MockVisionEngine 产生，真实版由 Gemma 输出后解析得到。
 */
enum class Behavior(val label: String) {
    PHONE_USE("操作手机"),
    READING("阅读"),
    WRITING("写字"),
    COMPUTER_WORK("使用电脑"),
    OTHER("其他"),
    ABSENT("离开画面"),
    UNCERTAIN("无法确定");

    /** 是否属于需要累计分心时长的行为 */
    val isDistraction: Boolean get() = this == PHONE_USE
}

/** 单帧视觉识别结果，必须带时间戳（PRD 第五部分第 10 条）。 */
data class VisionResult(
    val behavior: Behavior,
    val confidence: Float,
    val reason: String,
    val timestamp: Long = System.currentTimeMillis()
)

/** 行为引擎对外输出的状态（对应 PRD 15）。 */
enum class BehaviorState(val label: String) {
    NORMAL("正在专注"),
    PHONE_SUSPECTED("疑似分心"),
    PHONE_CONFIRMED("检测到持续玩手机"),
    ABSENT("用户暂时离开"),
    UNCERTAIN("暂时无法判断");

    /** 状态对应的强调色由 UI 层映射，这里只提供语义分组 */
    val isAlert: Boolean get() = this == PHONE_CONFIRMED
}

/** 专注任务生命周期状态（对应 PRD 17）。 */
enum class FocusPhase(val label: String) {
    IDLE("未开始"),
    RUNNING("监督中"),
    PAUSED("已暂停"),
    FINISHED("已结束")
}

/** 用户可配置项（对应 PRD 6.2 / 18.3）。demo 中保存在内存，真实版使用 DataStore。 */
data class AppSettings(
    val focusDurationMin: Int = 25,
    val phoneReminderSec: Int = 10,
    val cooldownSec: Int = 60,
    val absentSec: Int = 5,
    val recoverSec: Int = 3,
    val voiceEnabled: Boolean = true,
    /**
     * 端侧模型功能总开关，**默认关闭**。
     * 关闭时不下载/不加载/不轮询模型，监督页不显示 Gemma 语义与融合模式，设置页不显示模型管理入口。
     */
    val gemmaEnabled: Boolean = false
)

/** 专注记录（对应 PRD 18.1）。demo 不持久化原始图片与视频。 */
data class FocusSession(
    val id: Long = System.currentTimeMillis(),
    val startTime: Long,
    val endTime: Long,
    val plannedDurationSec: Long,
    val actualDurationSec: Long,
    val distractionCount: Int,
    val pauseCount: Int
) {
    val plannedMinutesText: String get() = "${plannedDurationSec / 60} 分钟"
    val actualMinutesText: String get() = "${actualDurationSec / 60} 分 ${actualDurationSec % 60} 秒"
}

/** 行为事件记录（对应 PRD 18.2）。 */
data class BehaviorEvent(
    val id: Long = System.currentTimeMillis(),
    val sessionId: Long,
    val behavior: Behavior,
    val startTime: Long,
    val endTime: Long
)

/** 页面路由。使用轻量自实现导航，避免 demo 引入额外依赖。 */
sealed class Screen(val route: String) {
    data object Home : Screen("home")
    data object Setup : Screen("setup")
    data object Calibration : Screen("calibration")
    data object Focus : Screen("focus")
    data object Result : Screen("result")
    data object History : Screen("history")
    data object Settings : Screen("settings")
    data object ModelManager : Screen("model_manager")
}

/** 视觉识别模式：真实 ML Kit 姿态识别 / Gemma 语义 / 两者融合 / 模拟演示。 */
enum class VisionMode(val label: String) {
    POSE("ML Kit 姿态"),
    GEMMA("Gemma 语义"),
    HYBRID("融合识别"),
    MOCK("模拟演示")
}

/** 完成页统计信息。 */
data class FocusSummary(
    val plannedSec: Long,
    val actualSec: Long,
    val effectiveSec: Long,
    val distractionCount: Int,
    val pauseCount: Int
)
