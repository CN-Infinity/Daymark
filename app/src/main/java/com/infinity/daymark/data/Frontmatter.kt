package com.infinity.daymark.data

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.UUID

/**
 * .md 的读写格式。
 *
 * 文件结构：
 * ---
 * id: ...
 * title: ...
 * mood: ...
 * created_at: 1795960187602
 * created_local: 2026-11-29T21:49:47.602+08:00
 * updated_at: 1795960187602
 * ---
 * 正文原样
 *
 * <!-- AI_SUMMARY_START -->
 * ## AI 摘要
 * ...
 * <!-- AI_SUMMARY_END -->
 *
 * 用 HTML 注释做边界，Markdown 渲染时看不见，程序又能精确剥离。
 */
object Frontmatter {

    private const val DELIM = "---"
    private const val AI_START = "<!-- AI_SUMMARY_START -->"
    private const val AI_END = "<!-- AI_SUMMARY_END -->"
    private const val AI_HEADING = "## AI 摘要"

    fun serialize(entry: DiaryEntry): String {
        val sb = StringBuilder()
        sb.append(DELIM).append('\n')
        sb.append("id: ").append(singleLine(entry.id)).append('\n')
        sb.append("title: ").append(singleLine(entry.title)).append('\n')
        sb.append("mood: ").append(singleLine(entry.mood)).append('\n')
        sb.append("created_at: ").append(entry.createdAt).append('\n')
        sb.append("created_local: ").append(singleLine(entry.createdLocal)).append('\n')
        sb.append("updated_at: ").append(entry.updatedAt).append('\n')
        sb.append(DELIM).append('\n')
        sb.append(entry.body)

        if (entry.aiSummary.isNotBlank()) {
            // 正文后面固定补两个换行，解析时也固定去掉两个。
            // 不能按“结尾有几个换行”去判断，否则正文自己的尾行会被吃掉。
            sb.append("\n\n").append(AI_START).append('\n')
            sb.append(AI_HEADING).append("\n\n")
            sb.append(entry.aiSummary.trim()).append('\n')
            sb.append(AI_END).append('\n')
        }
        return sb.toString()
    }

    fun parse(raw: String, fallbackId: String = ""): DiaryEntry {
        val text = raw
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        val lines = text.split('\n')

        if (lines.firstOrNull()?.trim() != DELIM) {
            return DiaryEntry(
                id = fallbackId.ifBlank { UUID.randomUUID().toString() },
                body = text
            )
        }

        val end = lines.drop(1).indexOfFirst { it.trim() == DELIM }
        if (end < 0) {
            return DiaryEntry(
                id = fallbackId.ifBlank { UUID.randomUUID().toString() },
                body = text
            )
        }

        val header = lines.subList(1, end + 1)
        val bodyStart = end + 2
        val rest = if (bodyStart < lines.size) {
            lines.subList(bodyStart, lines.size).joinToString("\n")
        } else {
            ""
        }

        val map = header.mapNotNull { line ->
            val i = line.indexOf(':')
            if (i <= 0) null else line.substring(0, i).trim() to line.substring(i + 1).trim()
        }.toMap()

        val createdAt = map["created_at"]?.toLongOrNull() ?: System.currentTimeMillis()
        val createdLocal = map["created_local"].orEmpty().ifBlank {
            Instant.ofEpochMilli(createdAt)
                .atZone(ZoneId.systemDefault())
                .toOffsetDateTime()
                .toString()
        }

        val (body, ai) = splitAi(rest)

        return DiaryEntry(
            id = map["id"].orEmpty().ifBlank {
                fallbackId.ifBlank { UUID.randomUUID().toString() }
            },
            title = map["title"].orEmpty(),
            mood = map["mood"].orEmpty(),
            body = body,
            createdAt = createdAt,
            createdLocal = createdLocal,
            updatedAt = map["updated_at"]?.toLongOrNull() ?: createdAt,
            aiSummary = ai
        )
    }

    private fun splitAi(rest: String): Pair<String, String> {
        val start = rest.indexOf(AI_START)
        if (start < 0) return rest to ""

        val end = rest.indexOf(AI_END, start)
        if (end < 0) return rest to ""

        // 序列化固定补两个换行，这里固定去掉两个。
        // 正文自己的结尾空行原样保留。
        val body = rest.substring(0, start).removeSuffix("\n\n")
        var ai = rest.substring(start + AI_START.length, end).trim()
        if (ai.startsWith(AI_HEADING)) {
            ai = ai.removePrefix(AI_HEADING).trim()
        }
        return body to ai
    }

    private fun singleLine(value: String): String =
        value.replace('\n', ' ').replace('\r', ' ')
}
