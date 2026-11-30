package com.infinity.daymark.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * AI 摘要的提示词、容错解析和 Markdown 渲染。
 *
 * 这里不联网、不调模型。只负责把日记变成一段可复制的提示词，
 * 再把 C 端 AI 的回复洗干净，变成能写回 .md 的四段文字。
 */
data class AiDigest(
    val oneLine: String,
    val events: List<String>,
    val mood: String,
    val insight: String
)

/** AI 面板可以做两件事：生成摘要，或把正文整理成 Markdown。 */
enum class AiAction {
    Summary,
    Markdown
}

object AiDigestParser {

    /** 整理正文的默认提示词。占位符：{{date}} {{title}} {{mood}} {{body}} */
    fun defaultMarkdownTemplate(): String = """
        你是一位中文日记编辑。请把下面这篇日记整理成干净的 Markdown：
        - 保留原意、语气和细节，不添加新内容，不删减情绪
        - 只加结构：按语义分段，并列的内容用列表，需要的时候加小标题
        - 不要输出代码块，不要输出任何解释
        - 直接输出整理后的正文

        日期：{{date}}
        标题：{{title}}
        心情：{{mood}}

        正文：
        {{body}}
    """.trimIndent()

    fun buildMarkdownPrompt(entry: DiaryEntry, dateLabel: String, template: String = ""): String {
        val t = template.ifBlank { defaultMarkdownTemplate() }
        return t
            .replace("{{date}}", dateLabel)
            .replace("{{title}}", entry.title.ifBlank { "（无）" })
            .replace("{{mood}}", entry.mood.ifBlank { "（未选）" })
            .replace("{{body}}", entry.body)
    }

    /** 去掉模型可能包的 ```markdown 代码块外壳，返回纯正文。 */
    fun stripCodeFence(raw: String): String {
        var s = raw.trim()
        if (s.startsWith("```")) {
            s = s.substringAfter('\n', s)
            if (s.endsWith("```")) s = s.dropLast(3)
        }
        return s.trim()
    }

    /** 默认提示词模板。可在设置里改，占位符：{{date}} {{title}} {{mood}} {{body}} */
    fun defaultPromptTemplate(): String = """
        你是一位温和、克制的中文日记编辑。请只根据下面这篇日记，输出一个 JSON 对象，不要输出 Markdown 代码块，不要输出任何解释。

        JSON 必须且只能包含这四个字段：
        {
          "一句话摘要": "不超过40字，概括这一天",
          "关键事件": ["2到5条，每条不超过25字"],
          "心情与情绪": "主要情绪、触发点、可能没有说出口的感受",
          "洞察与模式": "反复出现的想法、习惯或行为模式；没有就写“暂未发现明显模式”"
        }

        日期：{{date}}
        标题：{{title}}
        心情：{{mood}}

        正文：
        {{body}}
    """.trimIndent()

    fun buildPrompt(entry: DiaryEntry, dateLabel: String, template: String = ""): String {
        val t = template.ifBlank { defaultPromptTemplate() }
        return t
            .replace("{{date}}", dateLabel)
            .replace("{{title}}", entry.title.ifBlank { "（无）" })
            .replace("{{mood}}", entry.mood.ifBlank { "（未选）" })
            .replace("{{body}}", entry.body)
    }

    fun parse(raw: String): Result<AiDigest> = runCatching {
        val cleaned = clean(raw)
        val obj = JSONObject(cleaned)
        val digest = AiDigest(
            oneLine = obj.optString("一句话摘要").ifBlank { obj.optString("summary") }.trim(),
            events = (obj.optJSONArray("关键事件") ?: obj.optJSONArray("events"))
                ?.toStringList().orEmpty(),
            mood = obj.optString("心情与情绪").ifBlank { obj.optString("mood") }.trim(),
            insight = obj.optString("洞察与模式").ifBlank { obj.optString("insight") }.trim()
        )
        require(digest.oneLine.isNotBlank()) { "缺少一句话摘要" }
        digest
    }

    /**
     * 剥掉 ```json 外壳，抓第一个 { 到最后一个 }。
     * 救不回来就抛错，让界面明确提示，不悄悄当成功。
     */
    fun clean(raw: String): String {
        var s = raw.trim()
        if (s.startsWith("```")) {
            s = s.substringAfter('\n', s)
            if (s.endsWith("```")) s = s.dropLast(3)
        }
        val start = s.indexOf('{')
        val end = s.lastIndexOf('}')
        require(start >= 0 && end > start) { "没有找到 JSON 对象" }
        return s.substring(start, end + 1).trim()
    }

    fun renderMarkdown(digest: AiDigest): String = buildString {
        append("### 一句话摘要\n").append(digest.oneLine).append("\n\n")
        append("### 关键事件\n")
        if (digest.events.isEmpty()) {
            append("- （未提取到关键事件）\n")
        } else {
            digest.events.forEach { append("- ").append(it).append('\n') }
        }
        append("\n### 心情与情绪\n").append(digest.mood).append("\n\n")
        append("### 洞察与模式\n").append(digest.insight)
    }

    fun toJson(digest: AiDigest): String = JSONObject().apply {
        put("一句话摘要", digest.oneLine)
        put("关键事件", JSONArray(digest.events))
        put("心情与情绪", digest.mood)
        put("洞察与模式", digest.insight)
    }.toString()

    private fun JSONArray.toStringList(): List<String> =
        (0 until length()).mapNotNull { index ->
            optString(index).trim().takeIf { it.isNotBlank() }
        }
}
