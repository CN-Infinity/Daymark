package com.infinity.daymark.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import java.time.OffsetDateTime

/**
 * 今天这一页的会话。
 *
 * UI 只关心三件事：有没有文件夹、打开今天、保存。
 * 新日记第一次保存才落盘，没写字的空白页不会在文件夹里留文件。
 */
class DiarySession(context: Context) {

    private val store = SafDiaryStore(context.applicationContext)

    fun hasFolder(): Boolean = store.hasFolder()

    fun folderUri(): Uri? = store.folderUri()

    fun setFolder(uri: Uri) {
        store.setFolder(uri)
    }

    suspend fun openToday(): TodayState = open(LocalDate.now())

    suspend fun open(date: LocalDate): TodayState = withContext(Dispatchers.IO) {
        val day = date.toString()
        val picked = store.readAll()
            .filter { it.second.createdDate == day }
            .maxByOrNull { it.second.createdAt }

        if (picked != null) {
            TodayState(entry = picked.second, ref = picked.first, isNew = false)
        } else {
            val at = date.atStartOfDay(java.time.ZoneId.systemDefault()).toOffsetDateTime()
            TodayState(
                entry = DiaryEntry(
                    createdAt = at.toInstant().toEpochMilli(),
                    createdLocal = at.toString()
                ),
                ref = null,
                isNew = true
            )
        }
    }

    suspend fun listAll(): List<DiaryEntry> = withContext(Dispatchers.IO) {
        store.readAll()
            .map { it.second }
            .sortedByDescending { it.createdDate }
    }

    suspend fun save(
        state: TodayState,
        body: String,
        title: String = state.entry.title,
        mood: String = state.entry.mood
    ): TodayState = withContext(Dispatchers.IO) {
        val updated = state.entry.copy(body = body, title = title, mood = mood)
        val ref = if (state.ref == null) {
            store.create(updated)
        } else {
            store.save(state.ref, updated)
        }
        TodayState(entry = store.read(ref), ref = ref, isNew = false)
    }

    suspend fun delete(state: TodayState) = withContext(Dispatchers.IO) {
        state.ref?.let { store.delete(it) }
    }

    /** 按日记内容找到对应文件并删除（用于历史列表）。 */
    suspend fun deleteEntry(entry: DiaryEntry) = withContext(Dispatchers.IO) {
        val ref = store.readAll().firstOrNull { it.second.id == entry.id }?.first
            ?: throw IOException("找不到这篇日记的文件")
        store.delete(ref)
    }

    /**
     * 解析 AI 回复并写回 .md。
     * 解析失败返回 Result.failure，界面负责提示，不把坏内容写进文件。
     */
    suspend fun applyDigest(
        state: TodayState,
        body: String,
        rawReply: String
    ): Result<TodayState> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = AiDigestParser.clean(rawReply)
            val digest = AiDigestParser.parse(cleaned).getOrThrow()
            val updated = state.entry.copy(
                body = body,
                aiSummary = AiDigestParser.renderMarkdown(digest),
                updatedAt = System.currentTimeMillis()
            )
            val ref = state.ref?.let { store.save(it, updated) } ?: store.create(updated)
            store.recordAiHistory(updated.id, cleaned)
            TodayState(entry = store.read(ref), ref = ref, isNew = false)
        }
    }

    suspend fun reconcile(): List<RenamePlan> = withContext(Dispatchers.IO) {
        store.reconcile()
    }
}

data class TodayState(
    val entry: DiaryEntry,
    val ref: EntryRef?,
    val isNew: Boolean
)
