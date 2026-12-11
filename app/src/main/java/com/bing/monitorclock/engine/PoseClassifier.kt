package com.bing.monitorclock.engine

import com.bing.monitorclock.model.Behavior
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseLandmark
import kotlin.math.abs
import kotlin.math.hypot

/**
 * 姿态动作分类器：把 ML Kit 的 33 个关键点转换为业务行为。
 *
 * ⚠️ 技术边界（重要）：
 * 姿态检测只输出骨骼关键点，**不包含"手机"这个物体**，因此无法真正"看到"手机。
 * 本分类器遵循 PRD 的保守原则：
 *  - 不把低头直接等同于玩手机（PRD 24.12）
 *  - 只有"低头 + 手腕明显高于常规桌面高度、靠近头部/脸部"这类较强证据才判 PHONE_USE
 *  - 证据不足一律返回 UNCERTAIN（PRD 7.2），不触发提醒
 *
 * 坐标说明：ML Kit 关键点为图像归一化坐标 (0~1)，原点左上；前置摄像头画面为镜像，
 * 但不影响相对位置计算。
 */
object PoseClassifier {

    data class Classification(
        val behavior: Behavior,
        val confidence: Float,
        val reason: String
    )

    /**
     * 取景质量评估（校准页用）。
     *
     * 行为判定的两个核心判据——手腕靠近脸部、髋部可见——在"只拍到脸"的坐姿下
     * 会同时失效，导致把人误判为 ABSENT 或永远 UNCERTAIN。因此在校准阶段
     * 先自检关键点可见性，达标才允许开始监督。
     *
     * @param ready 脸 + 双肩 + 至少一只手腕可见，满足最低识别条件
     * @param optimal 在 ready 基础上髋部也可见，识别最稳定
     */
    data class FramingAssessment(
        val faceVisible: Boolean = false,
        val shouldersVisible: Boolean = false,
        val wristsVisible: Boolean = false,
        val hipsVisible: Boolean = false,
        val ready: Boolean = false,
        val optimal: Boolean = false,
        val tip: String = "正在检测取景…"
    ) {
        /** 供 UI 逐项展示的可见性清单。 */
        fun items(): List<Pair<String, Boolean>> = listOf(
            "脸部" to faceVisible,
            "双肩" to shouldersVisible,
            "手腕" to wristsVisible,
            "髋部" to hipsVisible
        )
    }

    /** 评估当前画面是否满足姿态识别的最低取景条件。 */
    fun assessFraming(pose: Pose): FramingAssessment {
        fun visible(idx: Int, threshold: Float = 0.5f): Boolean =
            pose.getPoseLandmark(idx)?.inFrameLikelihood?.let { it >= threshold } ?: false

        val face = visible(PoseLandmark.NOSE)
        val shoulders = visible(PoseLandmark.LEFT_SHOULDER) && visible(PoseLandmark.RIGHT_SHOULDER)
        val wrists = visible(PoseLandmark.LEFT_WRIST) || visible(PoseLandmark.RIGHT_WRIST)
        val hips = visible(PoseLandmark.LEFT_HIP) && visible(PoseLandmark.RIGHT_HIP)
        val ready = face && shoulders && wrists

        val tip = when {
            !face -> "未看到脸部，请正对摄像头"
            !shoulders -> "只能看到脸部——请把手机往上挪或拉远到 60cm 以上，让上半身进入画面"
            !wrists -> "看不到手腕——请把手放到桌面上或抬到胸前，让手进入取景框"
            !hips -> "取景基本合格；再拉远一点拍到腰胯会更稳定"
            else -> "取景合格，可以开始监督"
        }
        return FramingAssessment(face, shoulders, wrists, hips, ready, ready && hips, tip)
    }

    /** 是否在画面中检测到足够可信的人体。 */
    fun hasPerson(pose: Pose): Boolean {
        val landmarks = pose.getAllPoseLandmarks()
        if (landmarks.size < 33) return false
        // 至少肩/髋等关键部位在画面内且可信。
        return listOf(
            PoseLandmark.LEFT_SHOULDER, PoseLandmark.RIGHT_SHOULDER,
            PoseLandmark.LEFT_HIP, PoseLandmark.RIGHT_HIP
        ).all { idx ->
            val lm = pose.getPoseLandmark(idx)
            lm != null && lm.inFrameLikelihood >= 0.5f
        }
    }

    fun classify(pose: Pose): Classification {
        if (!hasPerson(pose)) {
            return Classification(
                Behavior.ABSENT,
                0.9f,
                "画面中未检测到完整人体"
            )
        }

        val nose = pose.getPoseLandmark(PoseLandmark.NOSE) ?: return uncertain("未检测到头部")
        val lShoulder = pose.getPoseLandmark(PoseLandmark.LEFT_SHOULDER) ?: return uncertain("未检测到肩部")
        val rShoulder = pose.getPoseLandmark(PoseLandmark.RIGHT_SHOULDER) ?: return uncertain("未检测到肩部")
        val lWrist = pose.getPoseLandmark(PoseLandmark.LEFT_WRIST)
        val rWrist = pose.getPoseLandmark(PoseLandmark.RIGHT_WRIST)
        val lHip = pose.getPoseLandmark(PoseLandmark.LEFT_HIP)
        val rHip = pose.getPoseLandmark(PoseLandmark.RIGHT_HIP)

        // 肩宽作为尺度基准，消除距离摄像头远近的影响。
        val shoulderWidth = hypot(
            lShoulder.position.x - rShoulder.position.x,
            lShoulder.position.y - rShoulder.position.y
        ).coerceAtLeast(0.01f)
        val shoulderY = (lShoulder.position.y + rShoulder.position.y) / 2f
        val noseY = nose.position.y

        // 头部相对肩部的下沉量：越大表示低头越明显。
        val headDrop = (noseY - shoulderY) / shoulderWidth

        // 手腕相对肩部的高度（负值表示手腕高于肩）。
        val wrists = listOfNotNull(lWrist, rWrist).filter { it.inFrameLikelihood >= 0.5f }
        val wristAboveShoulder = wrists.any { (shoulderY - it.position.y) / shoulderWidth > -0.2f }
        val wristNearHead = wrists.any { wrist ->
            hypot(
                wrist.position.x - nose.position.x,
                wrist.position.y - nose.position.y
            ) / shoulderWidth < 1.6f
        }

        val hipsVisible = lHip != null && rHip != null &&
            lHip.inFrameLikelihood >= 0.4f && rHip.inFrameLikelihood >= 0.4f

        return when {
            // 强证据：明显低头 + 手腕靠近头部/脸部区域 → 疑似玩手机。
            // 注意这里仍不做"确凿玩手机"的绝对判断，交给 BehaviorEngine 用时间窗口确认。
            headDrop > 0.15f && wristNearHead -> Classification(
                Behavior.PHONE_USE,
                0.78f,
                "用户低头且手部靠近脸部，姿态疑似操作手机"
            )

            // 低头 + 手腕在肩部以下（桌面高度）→ 阅读或写字。
            headDrop > 0.15f && !wristAboveShoulder && hipsVisible -> Classification(
                Behavior.READING,
                0.7f,
                "用户低头且手部位于桌面高度，姿态符合阅读/书写"
            )

            // 头部直立（未低头）且面向前方 → 使用电脑。
            headDrop <= 0.15f && hipsVisible -> Classification(
                Behavior.COMPUTER_WORK,
                0.66f,
                "用户头部直立面向前方，姿态符合使用电脑"
            )

            else -> uncertain("姿态证据不足，无法明确判断行为")
        }
    }

    private fun uncertain(reason: String) = Classification(Behavior.UNCERTAIN, 0.35f, reason)
}
