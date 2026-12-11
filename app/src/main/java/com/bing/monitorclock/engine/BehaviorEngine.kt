package com.bing.monitorclock.engine

import com.bing.monitorclock.model.Behavior
import com.bing.monitorclock.model.BehaviorState
import com.bing.monitorclock.model.VisionResult

/**
 * BehaviorEngine：行为聚合引擎（PRD 第 15 节）。
 *
 * 职责：把单帧 VisionResult 聚合成稳定的 BehaviorState。
 * 关键原则（PRD 第 24 节）：
 *  - UNCERTAIN 不触发提醒
 *  - 不允许单帧 PHONE_USE 直接触发提醒
 *  - 不把模型自报 confidence 当成真实概率
 *  - 不把低头等同于玩手机
 *
 * 该引擎只消费识别结果，不关心结果来自 Gemma 还是 MockVisionEngine。
 */
class BehaviorEngine {

    data class Snapshot(
        val state: BehaviorState = BehaviorState.NORMAL,
        val phoneUseAccumMs: Long = 0L,
        val absentAccumMs: Long = 0L,
        val normalAccumMs: Long = 0L,
        val lastResult: VisionResult? = null,
        val recentBehaviors: List<Behavior> = emptyList()
    )

    private var state: BehaviorState = BehaviorState.NORMAL
    private var phoneUseAccumMs: Long = 0L
    private var absentAccumMs: Long = 0L
    private var normalAccumMs: Long = 0L
    private var lastResult: VisionResult? = null
    private var lastTimestamp: Long = 0L

    private val recentResults = ArrayDeque<VisionResult>()

    /** 重置引擎，用于开始/恢复专注时清理时间窗口（PRD 20）。 */
    fun reset() {
        state = BehaviorState.NORMAL
        phoneUseAccumMs = 0L
        absentAccumMs = 0L
        normalAccumMs = 0L
        lastResult = null
        lastTimestamp = 0L
        recentResults.clear()
    }

    /**
     * 消费一帧识别结果。
     * @param windowSize 行为判断窗口大小（PRD 建议最近 5 次）
     * @param recoverMs  正常行为持续多久后清除分心状态（设置项 recoverSec）
     */
    fun onResult(result: VisionResult, windowSize: Int = 5, recoverMs: Long = 3_000L): Snapshot {
        lastResult = result
        recentResults.addLast(result)
        while (recentResults.size > windowSize) recentResults.removeFirst()

        // 用真实时间差累计，避免"5 次结果≠5 秒"的误判（PRD 14）。
        // 单帧最大增量限制 5s，防止切后台回来后一次性累计过量。
        val delta = if (lastTimestamp == 0L) 0L else (result.timestamp - lastTimestamp).coerceIn(0L, 5_000L)
        lastTimestamp = result.timestamp

        when (result.behavior) {
            Behavior.PHONE_USE -> {
                absentAccumMs = 0L
                normalAccumMs = 0L
                phoneUseAccumMs += delta
                // 已 CONFIRMED 且仍在玩手机时保持确认态，不被降级。
                if (state != BehaviorState.PHONE_CONFIRMED) state = BehaviorState.PHONE_SUSPECTED
            }
            Behavior.ABSENT -> {
                phoneUseAccumMs = 0L
                normalAccumMs = 0L
                absentAccumMs += delta
                state = BehaviorState.ABSENT
            }
            Behavior.UNCERTAIN -> {
                // 保守降级：不触发提醒、不累计分心，但保留已累计时长。
                if (state != BehaviorState.PHONE_CONFIRMED) state = BehaviorState.UNCERTAIN
            }
            else -> {
                // READING / WRITING / COMPUTER_WORK / OTHER 均为正常行为。
                absentAccumMs = 0L
                normalAccumMs += delta
                if (normalAccumMs >= recoverMs) {
                    phoneUseAccumMs = 0L
                    state = BehaviorState.NORMAL
                } else if (state != BehaviorState.PHONE_CONFIRMED) {
                    // 恢复期内保持 NORMAL，但不清空疑似时长（未满 recoverMs 前保留证据）。
                    state = BehaviorState.NORMAL
                }
            }
        }

        return snapshot()
    }

    /**
     * 是否达到"持续玩手机"提醒条件。
     * 条件：连续 PHONE_USE 时长达标 + 窗口内过半为 PHONE_USE（PRD 8.1）。
     * 注意：这里只判断"是否该提醒"，冷却时间由 ReminderManager 独立控制。
     */
    fun shouldRemind(thresholdMs: Long): Boolean {
        if (state != BehaviorState.PHONE_SUSPECTED && state != BehaviorState.PHONE_CONFIRMED) return false
        if (phoneUseAccumMs < thresholdMs) return false
        if (recentResults.isEmpty()) return false
        val phoneCount = recentResults.count { it.behavior == Behavior.PHONE_USE }
        return phoneCount * 2 >= recentResults.size
    }

    /** 提醒触发后重置累计时长，避免持续玩手机时每帧都提醒；state 保持 CONFIRMED 供 UI 展示。 */
    fun acknowledgeReminder() {
        phoneUseAccumMs = 0L
        state = BehaviorState.PHONE_CONFIRMED
    }

    /** 正常行为恢复后清除分心状态。 */
    fun clearSuspicion() {
        phoneUseAccumMs = 0L
        normalAccumMs = 0L
        state = BehaviorState.NORMAL
    }

    fun snapshot(): Snapshot = Snapshot(
        state,
        phoneUseAccumMs,
        absentAccumMs,
        normalAccumMs,
        lastResult,
        recentResults.map { it.behavior }.toList()
    )
}
