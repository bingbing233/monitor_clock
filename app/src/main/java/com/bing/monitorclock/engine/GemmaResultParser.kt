package com.bing.monitorclock.engine

import com.bing.monitorclock.model.Behavior
import com.bing.monitorclock.model.VisionResult
import org.json.JSONObject

/**
 * Gemma 结构化输出解析器（PRD 第五部分第 10 条 / 11.1）。
 *
 * 要求模型仅输出一个 JSON 对象：
 * {"behavior": "PHONE_USE|READING|WRITING|COMPUTER_WORK|OTHER|ABSENT|UNCERTAIN",
 *  "confidence": 0.0..1.0, "reason": "简短判断依据"}
 *
 * 解析策略：
 * - 容忍 Markdown 代码块 ```json ... ``` 包裹，容错提取首个 {...} 片段。
 * - 行为字符串做大小写/别名归一化，未知值一律 UNCERTAIN（PRD 7.2/24.12）。
 */
object GemmaResultParser {

    /** 给模型的系统提示词，约束结构化输出与保守判断原则。 */
    const val SYSTEM_PROMPT = """你是一个专注监督助手，只根据画面判断用户当前行为。
只输出一个 JSON 对象，不要输出任何解释性文字，格式：
{"behavior":"<标签>","confidence":<0到1>,"reason":"<简短依据>"}
behavior 只能是以下之一：PHONE_USE, READING, WRITING, COMPUTER_WORK, ABSENT, UNCERTAIN。
判断规则：
- PHONE_USE：用户手里拿着手机并明显在操作/注视屏幕。
- READING：阅读纸质书或纸张。
- WRITING：用笔书写。
- COMPUTER_WORK：面对电脑屏幕工作。
- ABSENT：画面中看不到用户。
- UNCERTAIN：看不清或证据不足时，必须输出此值。
保守原则：拿不准就输出 UNCERTAIN，不要猜测。"""

    fun parse(raw: String, timestamp: Long = System.currentTimeMillis()): VisionResult {
        val jsonText = extractJson(raw)
        return try {
            val obj = JSONObject(jsonText)
            val behavior = normalizeBehavior(obj.optString("behavior", ""))
            val confidence = runCatching { obj.optDouble("confidence", 0.5) }
                .getOrDefault(0.5)
                .toFloat()
                .coerceIn(0f, 1f)
            val reason = obj.optString("reason", "模型未给出依据").ifBlank { "模型未给出依据" }
            VisionResult(behavior, confidence, "Gemma：$reason", timestamp)
        } catch (e: Exception) {
            VisionResult(
                Behavior.UNCERTAIN,
                0.3f,
                "Gemma 输出解析失败，安全降级为 UNCERTAIN：${e.message ?: "格式错误"}",
                timestamp
            )
        }
    }

    /** 从可能带 Markdown 包裹/前后缀的文本中提取首个 JSON 对象。 */
    private fun extractJson(raw: String): String {
        val trimmed = raw.trim()
        val start = trimmed.indexOf('{')
        if (start < 0) return trimmed
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until trimmed.length) {
            val c = trimmed[i]
            if (inString) {
                if (escaped) escaped = false
                else if (c == '\\') escaped = true
                else if (c == '"') inString = false
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return trimmed.substring(start, i + 1)
                }
            }
        }
        return trimmed.substring(start)
    }

    /** 行为标签归一化：大小写、别名映射；未知一律 UNCERTAIN。 */
    private fun normalizeBehavior(value: String): Behavior {
        val v = value.trim().uppercase().replace('-', '_').replace(' ', '_')
        return when (v) {
            "PHONE_USE", "PHONE", "PLAYING_PHONE", "USING_PHONE" -> Behavior.PHONE_USE
            "READING", "READ" -> Behavior.READING
            "WRITING", "WRITE" -> Behavior.WRITING
            "COMPUTER_WORK", "COMPUTER", "WORKING" -> Behavior.COMPUTER_WORK
            "ABSENT", "NOT_PRESENT", "NO_PERSON" -> Behavior.ABSENT
            "OTHER" -> Behavior.OTHER
            else -> Behavior.UNCERTAIN
        }
    }
}
