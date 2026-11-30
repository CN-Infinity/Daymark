package com.infinity.daymark.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.infinity.daymark.data.AiDigestParser
import com.infinity.daymark.data.AiMode
import com.infinity.daymark.data.AiProvider
import com.infinity.daymark.data.AiSettings
import com.infinity.daymark.data.SettingsStore
import com.infinity.daymark.data.ThemeMode

@Composable
fun SettingsScreen(
    contentPadding: PaddingValues,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val store = remember { SettingsStore(context) }
    var mode by remember { mutableStateOf(store.load().mode) }
    var provider by remember { mutableStateOf(store.load().provider) }
    var baseUrl by remember {
        mutableStateOf(
            store.load().let {
                if (it.baseUrl.isBlank() && it.provider != AiProvider.Custom) {
                    it.provider.defaultBaseUrl
                } else {
                    it.baseUrl
                }
            }
        )
    }
    var apiKey by remember { mutableStateOf(store.load().apiKey) }
    var model by remember { mutableStateOf(store.load().model) }
    var prompt by remember { mutableStateOf(store.load().promptTemplate) }
    var markdownPrompt by remember { mutableStateOf(store.load().markdownTemplate) }
    var theme by remember { mutableStateOf(store.loadTheme()) }
    var providerMenu by remember { mutableStateOf(false) }
    var savedHint by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "主题",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = theme == ThemeMode.System,
                    onClick = {
                        theme = ThemeMode.System
                        store.saveTheme(ThemeMode.System)
                    },
                    label = { Text("跟随系统") }
                )
                FilterChip(
                    selected = theme == ThemeMode.Light,
                    onClick = {
                        theme = ThemeMode.Light
                        store.saveTheme(ThemeMode.Light)
                    },
                    label = { Text("亮色") }
                )
                FilterChip(
                    selected = theme == ThemeMode.Dark,
                    onClick = {
                        theme = ThemeMode.Dark
                        store.saveTheme(ThemeMode.Dark)
                    },
                    label = { Text("暗色") }
                )
            }

            Text(
                text = "AI 摘要方式",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = mode == AiMode.Manual,
                    onClick = { mode = AiMode.Manual },
                    label = { Text("手动复制") }
                )
                FilterChip(
                    selected = mode == AiMode.Api,
                    onClick = { mode = AiMode.Api },
                    label = { Text("API 自动") }
                )
            }
            Text(
                text = "手动复制：把提示词发给任意 AI，再粘回复。API 自动：填好下面的配置，点生成直接写入。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (mode == AiMode.Api) {
                Text(
                    text = "服务商",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = { providerMenu = true }) {
                    Text(provider.label)
                }
                DropdownMenu(
                    expanded = providerMenu,
                    onDismissRequest = { providerMenu = false }
                ) {
                    AiProvider.entries.forEach { item ->
                        DropdownMenuItem(
                            text = { Text(item.label) },
                            onClick = {
                                provider = item
                                baseUrl = item.defaultBaseUrl
                                providerMenu = false
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL") },
                    placeholder = { Text(provider.defaultBaseUrl.ifBlank { "https://…" }) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key") },
                    placeholder = { Text("sk-...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("模型") },
                    placeholder = { Text(provider.defaultModel.ifBlank { "模型名" }) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Key 只存在本机 SharedPreferences 里，不存在进日记文件夹。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = "提示词模板",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                placeholder = { Text("留空使用默认模板") },
                minLines = 8,
                maxLines = 16,
                modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                textStyle = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "占位符：{{date}} {{title}} {{mood}} {{body}}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = { prompt = AiDigestParser.defaultPromptTemplate() }) {
                Text("载入默认提示词")
            }

            Text(
                text = "整理正文模板",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = markdownPrompt,
                onValueChange = { markdownPrompt = it },
                placeholder = { Text("留空使用默认模板") },
                minLines = 6,
                maxLines = 14,
                modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                textStyle = MaterialTheme.typography.bodyMedium
            )
            TextButton(onClick = { markdownPrompt = AiDigestParser.defaultMarkdownTemplate() }) {
                Text("载入默认整理提示词")
            }

            Button(
                onClick = {
                    store.save(
                        AiSettings(
                            mode = mode,
                            provider = provider,
                            baseUrl = baseUrl,
                            apiKey = apiKey,
                            model = model,
                            promptTemplate = prompt,
                            markdownTemplate = markdownPrompt
                        )
                    )
                    store.saveTheme(theme)
                    savedHint = true
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("保存")
            }
            if (savedHint) {
                Text(
                    text = "已保存",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
            Text(
                text = "关于",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Daymark v$DAYMARK_VERSION",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "每天一个 Markdown 文件。数据存在你选的文件夹里，卸载应用不会删。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
