package com.infinity.daymark.data

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 文件名就是状态，所以这里只做一件事：从 createdLocal 推导名字，再从名字反向解析日期。
 *
 * 规则：
 * - 当天只有一篇：Diary25.03.14.md
 * - 当天多篇：Diary25.03.14.09-00.md，时刻取创建时间
 * - 备份：Diary25.03.14.md.153012.bak（同一秒撞了追加 -2）
 */
object DiaryNaming {

    private val DATE = DateTimeFormatter.ofPattern("yy.MM.dd")
    private val TIME = DateTimeFormatter.ofPattern("HH-mm")
    private val BACKUP_TIME = DateTimeFormatter.ofPattern("HHmmss")

    private val ENTRY = Regex("""^Diary(\d{2}\.\d{2}\.\d{2})(?:\.(\d{2})-(\d{2}))?\.md$""")
    private val BACKUP = Regex("""^Diary\d{2}\.\d{2}\.\d{2}(?:\.\d{2}-\d{2})?\.md\.\d{6}(?:-\d+)?\.bak$""")

    fun baseName(entry: DiaryEntry): String {
        val odt = createdOffset(entry)
        return "Diary" + odt.format(DATE)
    }

    fun timePart(entry: DiaryEntry): String = createdOffset(entry).format(TIME)

    fun desiredName(entry: DiaryEntry, entriesOnSameDay: Int): String {
        val base = baseName(entry)
        return if (entriesOnSameDay <= 1) {
            "$base.md"
        } else {
            "$base.${timePart(entry)}.md"
        }
    }

    fun newEntryName(
        entry: DiaryEntry,
        existingNames: Set<String>,
        entriesOnSameDay: Int
    ): String {
        val base = baseName(entry)
        val stem = if (entriesOnSameDay == 0) base else "$base.${timePart(entry)}"
        var candidate = "$stem.md"
        var i = 2
        while (candidate in existingNames) {
            candidate = "$stem-$i.md"
            i++
        }
        return candidate
    }

    fun backupName(
        currentName: String,
        now: Long,
        exists: (String) -> Boolean
    ): String {
        val stamp = Instant.ofEpochMilli(now)
            .atZone(ZoneId.systemDefault())
            .format(BACKUP_TIME)
        var candidate = "$currentName.$stamp.bak"
        var i = 2
        while (exists(candidate)) {
            candidate = "$currentName.$stamp-$i.bak"
            i++
        }
        return candidate
    }

    fun isEntryFile(name: String): Boolean = ENTRY.matches(name)

    fun isBackupFile(name: String): Boolean = BACKUP.matches(name)

    fun dateFromName(name: String): String? = ENTRY.find(name)?.groupValues?.get(1)

    /**
     * 启动校准只做改名，不触发保存、不写 frontmatter。
     * 目标名被占用时保留原样并标记冲突，交给上层记日志。
     */
    fun planReconcile(files: List<Pair<String, DiaryEntry>>): List<RenamePlan> {
        val byDate = files.groupBy { it.second.createdDate }
        val result = mutableListOf<RenamePlan>()

        for ((_, group) in byDate) {
            val sorted = group.sortedBy { it.second.createdAt }
            val count = sorted.size
            val claimed = mutableSetOf<String>()

            for ((name, entry) in sorted) {
                val desired = desiredName(entry, count)
                if (name == desired) {
                    claimed += name
                    continue
                }

                val occupiedByOther = files.any { (otherName, otherEntry) ->
                    otherName == desired && otherEntry.id != entry.id
                }
                if (desired in claimed || occupiedByOther) {
                    result += RenamePlan(name, name, entry.id, conflict = true)
                    claimed += name
                } else {
                    result += RenamePlan(name, desired, entry.id, conflict = false)
                    claimed += desired
                }
            }
        }
        return result
    }

    private fun createdOffset(entry: DiaryEntry): OffsetDateTime =
        runCatching { OffsetDateTime.parse(entry.createdLocal) }.getOrElse {
            Instant.ofEpochMilli(entry.createdAt)
                .atZone(ZoneId.systemDefault())
                .toOffsetDateTime()
        }
}

data class RenamePlan(
    val from: String,
    val to: String,
    val entryId: String,
    val conflict: Boolean
) {
    val isNoop: Boolean get() = from == to
}
