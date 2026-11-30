package com.infinity.daymark.data

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import java.io.IOException
import java.nio.charset.StandardCharsets

/**
 * SAF 文件层。
 *
 * 这里不追“原子写”。SAF 没有可靠的 rename-over，能承诺的只有：
 * 先写 .tmp 并校验，再把旧内容复制成 .bak，最后覆盖正式文件。
 * 任何一步断电，至少还有一份完整的好文件。
 */
class SafDiaryStore(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val index = DiaryIndex(context.applicationContext)

    fun folderUri(): Uri? = prefs.getString(KEY_FOLDER, null)?.let(Uri::parse)

    fun hasFolder(): Boolean = rootFolder() != null

    fun setFolder(uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            context.contentResolver.takePersistableUriPermission(uri, flags)
        } catch (e: SecurityException) {
            throw IOException("没有拿到这个文件夹的长期读写权限", e)
        }
        prefs.edit().putString(KEY_FOLDER, uri.toString()).apply()
    }

    @Synchronized
    fun list(): List<EntryRef> {
        val dir = folder() ?: return emptyList()
        cleanupTemp(dir)
        return dir.listFiles()
            .filter { it.isFile && DiaryNaming.isEntryFile(it.name.orEmpty()) }
            .sortedBy { it.name.orEmpty() }
            .map { EntryRef(it.name.orEmpty(), it.uri) }
    }

    @Synchronized
    fun read(ref: EntryRef): DiaryEntry {
        val text = readText(ref.uri, ref.name)
        val entry = Frontmatter.parse(text, fallbackId = ref.uri.toString())
        return entry.copy(
            aiHistory = index.history(entry.id),
            changeLog = index.changes(entry.id)
        )
    }

    fun recordAiHistory(id: String, rawJson: String) {
        index.appendAi(id, rawJson)
    }

    @Synchronized
    fun readAll(): List<Pair<EntryRef, DiaryEntry>> =
        list().mapNotNull { ref -> runCatching { ref to read(ref) }.getOrNull() }

    @Synchronized
    fun create(entry: DiaryEntry): EntryRef {
        val dir = folder() ?: throw IOException("还没有选择日记文件夹")
        val existing = readAll()
        val sameDay = existing.count { it.second.createdDate == entry.createdDate }
        val names = existing.map { it.first.name }.toSet()
        val name = DiaryNaming.newEntryName(entry, names, sameDay)
        val doc = dir.createFile(MIME_MD, name) ?: throw IOException("无法创建 $name")
        if (doc.name != name) doc.renameTo(name)

        try {
            writeText(doc, Frontmatter.serialize(entry))
        } catch (e: Exception) {
            runCatching { doc.delete() }
            throw e
        }

        reconcile()
        return EntryRef(doc.name ?: name, doc.uri)
    }

    @Synchronized
    fun save(ref: EntryRef, entry: DiaryEntry): EntryRef {
        val dir = folder() ?: throw IOException("还没有选择日记文件夹")
        val doc = docFor(ref) ?: throw IOException("文件不存在：${ref.name}")
        val oldText = readText(doc.uri, ref.name)
        val oldEntry = Frontmatter.parse(oldText, ref.uri.toString())
        val now = System.currentTimeMillis()
        val updated = entry.copy(updatedAt = now)

        // updatedAt 每次都会变，不能拿序列化结果直接比。
        // 只比较用户真正能感知的内容。
        val changed = oldEntry.body != updated.body ||
            oldEntry.title != updated.title ||
            oldEntry.mood != updated.mood ||
            oldEntry.aiSummary != updated.aiSummary
        if (!changed) return EntryRef(doc.name ?: ref.name, doc.uri)

        val backupName = backup(dir, doc, oldText, now)
        writeText(doc, Frontmatter.serialize(updated))
        index.appendChange(updated.id, ChangeRecord(backupName, now))
        reconcile()
        return EntryRef(doc.name ?: ref.name, doc.uri)
    }

    /**
     * 软删：改名为 .deleted，留在原地。列表和校准都会跳过它。
     */
    @Synchronized
    fun delete(ref: EntryRef) {
        val dir = folder() ?: throw IOException("还没有选择日记文件夹")
        val doc = docFor(ref) ?: throw IOException("找不到 ${ref.name}")
        val target = uniqueName(dir, "${ref.name}.deleted")
        try {
            DocumentsContract.renameDocument(context.contentResolver, doc.uri, target)
                ?: throw IOException("无法软删 ${ref.name}")
        } catch (e: UnsupportedOperationException) {
            throw IOException("这个文件管理器不支持改名，无法软删", e)
        }
        reconcile()
    }

    /**
     * 启动校准：只改名，不写 frontmatter、不触发保存。
     * 目标名被占用时保留原样并标记冲突，交给上层记日志。
     */
    @Synchronized
    fun reconcile(): List<RenamePlan> {
        val dir = folder() ?: return emptyList()
        val all = readAll()
        val plans = DiaryNaming.planReconcile(all.map { it.first.name to it.second })
        val applied = mutableListOf<RenamePlan>()

        for (plan in plans) {
            if (plan.isNoop) continue
            if (plan.conflict) {
                applied += plan
                continue
            }
            val doc = dir.findFile(plan.from) ?: continue
            if (dir.findFile(plan.to) != null) {
                applied += plan.copy(conflict = true)
                continue
            }
            if (doc.renameTo(plan.to)) {
                applied += plan
            } else {
                applied += plan.copy(conflict = true)
            }
        }
        return applied
    }

    private fun backup(dir: DocumentFile, doc: DocumentFile, old: String, now: Long): String {
        val name = DiaryNaming.backupName(doc.name.orEmpty(), now) { dir.findFile(it) != null }
        val bak = dir.createFile(MIME_TXT, name) ?: throw IOException("无法创建备份 $name")
        if (bak.name != name && !bak.renameTo(name)) {
            runCatching { bak.delete() }
            throw IOException("无法命名备份 $name")
        }
        writeText(bak, old)
        return name
    }

    /**
     * 先落 .tmp 并读回校验，再覆盖正式文件。备份由调用方在此前完成。
     */
    private fun writeText(doc: DocumentFile, text: String) {
        // fromSingleUri 拿到的 DocumentFile 没有 parentFile，
        // 临时文件统一放当前日记目录里。
        val dir = folder() ?: throw IOException("无法定位父目录")
        val tmpName = "${doc.name}.tmp"
        val tmp = dir.createFile(MIME_TXT, tmpName) ?: throw IOException("无法创建临时文件")

        try {
            writeRaw(tmp, text)
            if (readText(tmp.uri, tmp.name.orEmpty()) != text) {
                throw IOException("临时文件校验失败")
            }
            writeRaw(doc, text)
            if (readText(doc.uri, doc.name.orEmpty()) != text) {
                throw IOException("正式文件校验失败")
            }
        } finally {
            runCatching { tmp.delete() }
        }
    }

    private fun writeRaw(doc: DocumentFile, text: String) {
        context.contentResolver.openOutputStream(doc.uri, "wt")?.use { out ->
            out.write(text.toByteArray(StandardCharsets.UTF_8))
            out.flush()
        } ?: throw IOException("无法写入 ${doc.name}")
    }

    private fun readText(uri: Uri, name: String): String =
        context.contentResolver.openInputStream(uri)?.use { input ->
            input.readBytes().toString(StandardCharsets.UTF_8)
        } ?: throw IOException("无法读取 $name")

    private fun cleanupTemp(dir: DocumentFile) {
        dir.listFiles()
            .filter { it.isFile && it.name.orEmpty().contains(".tmp") }
            .forEach { runCatching { it.delete() } }
    }

    private fun docFor(ref: EntryRef): DocumentFile? =
        DocumentFile.fromSingleUri(context, ref.uri)?.takeIf { it.exists() }
            ?: folder()?.findFile(ref.name)

    private fun uniqueName(dir: DocumentFile, base: String): String {
        if (dir.findFile(base) == null) return base
        var i = 2
        while (dir.findFile("$base-$i") != null) i++
        return "$base-$i"
    }

    private fun folder(): DocumentFile? {
        val root = rootFolder() ?: return null

        // 用户选的是 Documents 这种大目录时，日记统一收进 Daymark 子目录；
        // 用户直接选中 Daymark 本身时，不再套一层。
        if (root.name.equals(SUBDIR, ignoreCase = true)) {
            return root.takeIf { it.canWrite() }
        }
        val existing = root.findFile(SUBDIR)?.takeIf { it.isDirectory }
        if (existing != null) return existing.takeIf { it.canWrite() }
        return root.createDirectory(SUBDIR)?.takeIf { it.canWrite() }
    }

    private fun rootFolder(): DocumentFile? {
        val uri = folderUri() ?: return null
        val doc = DocumentFile.fromTreeUri(context, uri) ?: return null
        return if (doc.isDirectory && doc.canWrite()) doc else null
    }

    companion object {
        private const val PREFS = "daymark"
        private const val KEY_FOLDER = "folder_uri"
        private const val SUBDIR = "Daymark"
        private const val MIME_MD = "text/markdown"
        private const val MIME_TXT = "text/plain"
    }
}

data class EntryRef(
    val name: String,
    val uri: Uri
)
