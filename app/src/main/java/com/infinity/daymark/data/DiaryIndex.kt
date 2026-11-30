package com.infinity.daymark.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * App 私有索引：只放 .md 里不该出现的东西。
 *
 * - AI 摘要的原始 JSON 历史
 * - 改动记录（只记备份文件名和时间）
 *
 * 索引是缓存，不是唯一副本；丢了可以从 .md 重建目录，
 * 但 AI 历史会跟着丢，界面要明确说这一点。
 */
class DiaryIndex(context: Context) {

    private val file = File(context.filesDir, "diary-index.json")

    data class Record(
        val aiHistory: List<String> = emptyList(),
        val changes: List<ChangeRecord> = emptyList()
    )

    @Synchronized
    fun readAll(): MutableMap<String, Record> {
        if (!file.exists()) return mutableMapOf()
        return runCatching {
            val root = JSONObject(file.readText())
            val map = mutableMapOf<String, Record>()
            root.keys().forEach { id ->
                val obj = root.optJSONObject(id) ?: return@forEach
                val ai = obj.optJSONArray("ai_history")?.let { arr ->
                    (0 until arr.length()).mapNotNull { i ->
                        arr.optString(i).takeIf { it.isNotBlank() }
                    }
                }.orEmpty()
                val changes = obj.optJSONArray("changes")?.let { arr ->
                    (0 until arr.length()).mapNotNull { i ->
                        val c = arr.optJSONObject(i) ?: return@mapNotNull null
                        ChangeRecord(
                            fileName = c.optString("file"),
                            at = c.optLong("at")
                        )
                    }
                }.orEmpty()
                map[id] = Record(ai, changes)
            }
            map
        }.getOrElse { mutableMapOf() }
    }

    @Synchronized
    fun writeAll(map: Map<String, Record>) {
        val root = JSONObject()
        map.forEach { (id, rec) ->
            root.put(id, JSONObject().apply {
                put("ai_history", JSONArray(rec.aiHistory))
                put("changes", JSONArray().apply {
                    rec.changes.forEach { change ->
                        put(JSONObject().apply {
                            put("file", change.fileName)
                            put("at", change.at)
                        })
                    }
                })
            })
        }
        runCatching { file.writeText(root.toString()) }
    }

    fun history(id: String): List<String> = readAll()[id]?.aiHistory.orEmpty()

    fun changes(id: String): List<ChangeRecord> = readAll()[id]?.changes.orEmpty()

    @Synchronized
    fun appendAi(id: String, rawJson: String) {
        if (rawJson.isBlank()) return
        val map = readAll()
        val rec = map[id] ?: Record()
        if (rec.aiHistory.lastOrNull() == rawJson) return
        map[id] = rec.copy(aiHistory = rec.aiHistory + rawJson)
        writeAll(map)
    }

    @Synchronized
    fun appendChange(id: String, change: ChangeRecord) {
        val map = readAll()
        val rec = map[id] ?: Record()
        map[id] = rec.copy(changes = rec.changes + change)
        writeAll(map)
    }
}
