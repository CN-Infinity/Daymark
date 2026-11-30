package com.infinity.daymark.data

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.UUID

/**
 * 一篇日记在内存里的样子。
 *
 * 文件是源，内存对象只是它的一次投影。id 一旦写入 frontmatter 就不再变，
 * 文件名可以从 createdLocal 重新推导，所以改名不会丢身份。
 */
data class DiaryEntry(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val mood: String = "",
    val body: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val createdLocal: String = OffsetDateTime.now().toString(),
    val updatedAt: Long = createdAt,
    val aiSummary: String = "",
    val aiHistory: List<String> = emptyList(),
    val changeLog: List<ChangeRecord> = emptyList()
) {
    val createdDate: String
        get() = runCatching {
            OffsetDateTime.parse(createdLocal).toLocalDate().toString()
        }.getOrElse {
            Instant.ofEpochMilli(createdAt)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .toString()
        }
}

/**
 * 只记“某时刻产生了一个备份文件”，不存备份内容。
 */
data class ChangeRecord(
    val fileName: String,
    val at: Long
)
