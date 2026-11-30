package com.infinity.daymark

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.infinity.daymark.data.AiAction
import com.infinity.daymark.data.AiClient
import com.infinity.daymark.data.AiDigestParser
import com.infinity.daymark.data.AiMode
import com.infinity.daymark.data.AiSettings
import com.infinity.daymark.data.DiaryEntry
import com.infinity.daymark.data.DiarySession
import com.infinity.daymark.data.SettingsStore
import com.infinity.daymark.data.TodayState
import com.infinity.daymark.ui.SettingsScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 今天这一页的完整接线：选文件夹、打开今天、停输自动存、离开前再存一次。
 *
 * 空白的新日记不落盘；写第一个字之后才创建 .md。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TodayRoute() {
    val context = LocalContext.current
    val session = remember { DiarySession(context) }
    val scope = rememberCoroutineScope()

    var hasFolder by remember { mutableStateOf(session.hasFolder()) }
    var state by remember { mutableStateOf<TodayState?>(null) }
    var body by remember { mutableStateOf("") }
    var savedBody by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var showAi by remember { mutableStateOf(false) }
    var aiError by remember { mutableStateOf<String?>(null) }
    var viewingDate by remember { mutableStateOf(LocalDate.now()) }
    var showHistory by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var aiSettings by remember { mutableStateOf(AiSettings()) }
    var editingTitle by remember { mutableStateOf(false) }
    var editingMood by remember { mutableStateOf(false) }

    suspend fun load(date: LocalDate) {
        loading = true
        runCatching { session.open(date) }
            .onSuccess { opened ->
                state = opened
                body = opened.entry.body
                savedBody = opened.entry.body
                hasFolder = true
                error = null
            }
            .onFailure { error = it.message ?: "打开日记失败" }
        loading = false
    }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching { session.setFolder(uri) }
            .onSuccess {
                hasFolder = true
                scope.launch { load(viewingDate) }
            }
            .onFailure { error = it.message ?: "选文件夹失败" }
    }

    LaunchedEffect(Unit) {
        if (session.hasFolder()) load(viewingDate)
    }

    // 停输约 900ms 自动存；内容没变就不动文件，也不生 .bak。
    LaunchedEffect(body, state) {
        val current = state ?: return@LaunchedEffect
        if (body == savedBody) return@LaunchedEffect
        if (current.isNew && body.isBlank()) return@LaunchedEffect
        delay(900)
        runCatching { session.save(current, body) }
            .onSuccess { saved ->
                state = saved
                savedBody = body
                status = "已存"
                error = null
            }
            .onFailure { error = it.message ?: "保存失败" }
    }

    // 切走或锁屏时再存一次，防止最后几个字没赶上防抖。
    val lifecycleOwner = context as? androidx.lifecycle.LifecycleOwner
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                val current = state
                if (current != null && body != savedBody) {
                    scope.launch {
                        runCatching { session.save(current, body) }
                            .onSuccess { saved -> state = saved; savedBody = body }
                    }
                }
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }

    if (showSettings) {
        SettingsScreen(onBack = { showSettings = false })
        return
    }

    if (!hasFolder) {
        FolderGate(onPick = { picker.launch(null) }, error = error)
        return
    }

    if (loading && state == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "正在打开今天…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val label = remember(viewingDate) {
        viewingDate.format(DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.CHINESE))
    }

    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    val requester = remember { BringIntoViewRequester() }

    LaunchedEffect(imeBottom, body.length) {
        if (imeBottom <= 0) return@LaunchedEffect
        val lr = layout ?: return@LaunchedEffect
        val offset = body.length.coerceIn(0, lr.layoutInput.text.length)
        val cursor = lr.getCursorRect(offset)
        if (cursor == Rect.Zero) return@LaunchedEffect
        runCatching {
            requester.bringIntoView(
                Rect(
                    left = 0f,
                    top = (cursor.top - 12f).coerceAtLeast(0f),
                    right = 0f,
                    bottom = cursor.bottom + 12f
                )
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 40.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { showHistory = true }) {
                        Text("翻看")
                    }
                    TextButton(onClick = { showSettings = true }) {
                        Text("设置")
                    }
                }
            }

            state?.entry?.let { entry ->
                Text(
                    text = entry.title.ifBlank { "加个标题" },
                    style = MaterialTheme.typography.headlineSmall,
                    color = if (entry.title.isBlank()) {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.clickable { editingTitle = true }
                )
                Text(
                    text = entry.mood.ifBlank { "记一下心情" },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (entry.mood.isBlank()) {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.clickable { editingMood = true }
                )
            }

            Box(modifier = Modifier.fillMaxWidth()) {
                if (body.isEmpty()) {
                    Text(
                        text = "今天还没写。",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    )
                }
                BasicTextField(
                    value = body,
                    onValueChange = { body = it; status = "" },
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(requester),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    onTextLayout = { layout = it }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                )
                if (body.isNotBlank()) {
                    TextButton(onClick = {
                        aiError = null
                        aiSettings = SettingsStore(context).load()
                        showAi = true
                    }) {
                        Text("AI 摘要")
                    }
                }
                Text(
                    text = if (body.isEmpty()) "" else "${body.length} 字",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    textAlign = TextAlign.End
                )
            }

            state?.entry?.aiSummary?.takeIf { it.isNotBlank() }?.let { summary ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "AI 摘要",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                )
                Text(
                    text = summary.replace("### ", ""),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            error?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }

    val current = state
    if (showAi && current != null) {
        AiSheet(
            entry = current.entry.copy(body = body),
            settings = aiSettings,
            error = aiError,
            onDismiss = { showAi = false },
            onApply = { raw ->
                scope.launch {
                    session.applyDigest(current, body, raw)
                        .onSuccess { saved ->
                            state = saved
                            savedBody = body
                            status = "已写入摘要"
                            aiError = null
                            showAi = false
                        }
                        .onFailure { aiError = it.message ?: "解析失败" }
                }
            },
            onApplyMarkdown = { raw ->
                val cleaned = AiDigestParser.stripCodeFence(raw)
                if (cleaned.isBlank()) {
                    aiError = "回复为空"
                } else {
                    scope.launch {
                        runCatching { session.save(current, cleaned) }
                            .onSuccess { saved ->
                                state = saved
                                body = cleaned
                                savedBody = cleaned
                                status = "已写入正文"
                                aiError = null
                                showAi = false
                            }
                            .onFailure { aiError = it.message ?: "写入失败" }
                    }
                }
            }
        )
    }

    if (showHistory) {
        HistorySheet(
            onDismiss = { showHistory = false },
            onPick = { date ->
                showHistory = false
                viewingDate = date
                scope.launch { load(date) }
            }
        )
    }

    if ((editingTitle || editingMood) && current != null) {
        val isTitle = editingTitle
        TextEditDialog(
            label = if (isTitle) "标题" else "心情",
            initial = if (isTitle) current.entry.title else current.entry.mood,
            onDismiss = { editingTitle = false; editingMood = false },
            onConfirm = { value ->
                editingTitle = false
                editingMood = false
                scope.launch {
                    runCatching {
                        session.save(
                            current,
                            body,
                            title = if (isTitle) value else current.entry.title,
                            mood = if (isTitle) current.entry.mood else value
                        )
                    }.onSuccess { saved ->
                        state = saved
                        savedBody = body
                        status = "已存"
                    }.onFailure {
                        error = it.message ?: "保存失败"
                    }
                }
            }
        )
    }
}

@Composable
private fun AiSheet(
    entry: DiaryEntry,
    settings: AiSettings,
    error: String?,
    onDismiss: () -> Unit,
    onApply: (String) -> Unit,
    onApplyMarkdown: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
        as android.content.ClipboardManager
    var action by remember { mutableStateOf(AiAction.Summary) }
    val prompt = remember(
        entry.body,
        entry.title,
        entry.mood,
        entry.createdDate,
        settings.promptTemplate,
        settings.markdownTemplate,
        action
    ) {
        if (action == AiAction.Summary) {
            AiDigestParser.buildPrompt(entry, entry.createdDate, settings.promptTemplate)
        } else {
            AiDigestParser.buildMarkdownPrompt(entry, entry.createdDate, settings.markdownTemplate)
        }
    }
    var reply by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }
    var generating by remember { mutableStateOf(false) }
    var genError by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "AI 工具",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = action == AiAction.Summary,
                        onClick = { action = AiAction.Summary; reply = "" },
                        label = { Text("摘要") }
                    )
                    FilterChip(
                        selected = action == AiAction.Markdown,
                        onClick = { action = AiAction.Markdown; reply = "" },
                        label = { Text("整理正文") }
                    )
                }
                Text(
                    text = if (settings.mode == AiMode.Api) {
                        "方式：API 自动 · ${settings.provider.label} / ${settings.effectiveModel}"
                    } else {
                        "方式：手动复制。复制提示词发给任意 AI，再把回复粘回来。只写回 .md，不联网。"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = {},
                    readOnly = true,
                    minLines = 6,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp),
                    textStyle = MaterialTheme.typography.bodyMedium
                )
                if (settings.mode == AiMode.Api) {
                    Button(
                        onClick = {
                            generating = true
                            genError = null
                            scope.launch {
                                AiClient.complete(settings, prompt)
                                    .onSuccess { reply = it }
                                    .onFailure { genError = it.message ?: "生成失败" }
                                generating = false
                            }
                        },
                        enabled = !generating && settings.apiKey.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            when {
                                generating -> "生成中…"
                                action == AiAction.Summary -> "生成摘要"
                                else -> "整理正文"
                            }
                        )
                    }
                    if (settings.apiKey.isBlank()) {
                        Text(
                            text = "先在设置里填 API Key",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    genError?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                } else {
                    Button(
                        onClick = {
                            clipboard.setPrimaryClip(
                                android.content.ClipData.newPlainText("daymark-prompt", prompt)
                            )
                            copied = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (copied) "已复制" else "复制提示词")
                    }
                }
                OutlinedTextField(
                    value = reply,
                    onValueChange = { reply = it; copied = false },
                    placeholder = { Text("粘贴 AI 回复") },
                    minLines = 5,
                    maxLines = 10,
                    isError = error != null,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 160.dp),
                    textStyle = MaterialTheme.typography.bodyMedium
                )
                error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Button(
                    onClick = {
                        if (action == AiAction.Summary) onApply(reply) else onApplyMarkdown(reply)
                    },
                    enabled = reply.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (action == AiAction.Summary) "解析并写入" else "写入正文")
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("关闭")
                }
            }
        }
    }
}

@Composable
private fun HistorySheet(
    onDismiss: () -> Unit,
    onPick: (LocalDate) -> Unit
) {
    val context = LocalContext.current
    val session = remember { DiarySession(context) }
    var entries by remember { mutableStateOf<List<DiaryEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<DiaryEntry?>(null) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(refreshKey) {
        entries = runCatching { session.listAll() }.getOrDefault(emptyList())
        loading = false
    }

    val filtered = remember(entries, query) {
        if (query.isBlank()) entries else entries.filter { entry ->
            entry.title.contains(query, ignoreCase = true) ||
                entry.body.contains(query, ignoreCase = true) ||
                entry.aiSummary.contains(query, ignoreCase = true)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "翻看",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(onClick = { onPick(LocalDate.now()) }) {
                    Text("回到今天")
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("搜索标题、正文、摘要") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth()
                )
                if (loading) {
                    Text(
                        text = "正在读取…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (filtered.isEmpty()) {
                    Text(
                        text = if (query.isBlank()) "还没有写过。" else "没有匹配的日记。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filtered) { entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            runCatching { onPick(LocalDate.parse(entry.createdDate)) }
                                        }
                                        .padding(vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = entry.createdDate,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    )
                                    if (entry.title.isNotBlank()) {
                                        Text(
                                            text = entry.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Text(
                                        text = entry.body.take(80).replace("\n", " ").ifBlank { "（空白）" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = { deleting = entry }) {
                                    Text("删除")
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("关闭")
                }
                deleteError?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }

    deleting?.let { target ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除这篇日记？") },
            text = { Text("${target.createdDate} 的文件会被删除，无法恢复。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleting = null
                        deleteError = null
                        scope.launch {
                            runCatching { session.deleteEntry(target) }
                                .onFailure { deleteError = "${it.javaClass.simpleName}: ${it.message}" }
                            refreshKey++
                        }
                    }
                ) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun TextEditDialog(
    label: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var value by remember { mutableStateOf(initial) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodyMedium
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("取消")
                    }
                    Button(onClick = { onConfirm(value.trim()) }) {
                        Text("保存")
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderGate(onPick: () -> Unit, error: String?) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "先选一个文件夹",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "日记会以 .md 文件存在那里。换手机、换 App，文件都还在。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(onClick = onPick) {
                Text("选择日记文件夹")
            }
            error?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
