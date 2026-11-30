package com.infinity.daymark

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.infinity.daymark.data.SettingsStore
import com.infinity.daymark.data.ThemeMode
import com.infinity.daymark.ui.AppShell
import com.infinity.daymark.ui.DaymarkTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val store = remember { SettingsStore(context) }
            var themeMode by remember { mutableStateOf(store.loadTheme()) }

            DisposableEffect(Unit) {
                val dispose = store.observe { themeMode = store.loadTheme() }
                onDispose { dispose() }
            }

            val dark = when (themeMode) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }

            DaymarkTheme(darkTheme = dark) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppShell()
                }
            }
        }
    }
}

/**
 * 今天这一页。没有列表，没有侧边栏。
 * 有字就是阅读态，没字就是一个等着的光标。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TodayScreen() {
    var body by remember { mutableStateOf("") }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }

    val today = remember { LocalDate.now() }
    val label = remember(today) {
        today.format(DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.CHINESE))
    }

    // 键盘高度变化时，自己把光标带进视野。
    // 只靠文本框内部的 bring-into-view 不够：键盘弹起时光标没动，
    // 不会触发重新请求，视口却已经缩了。
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    val requester = remember { BringIntoViewRequester() }

    LaunchedEffect(imeBottom, body.length) {
        if (imeBottom <= 0) return@LaunchedEffect
        val lr = layout ?: return@LaunchedEffect
        // 布局可能还停留在上一帧的文本长度上，body 已经先变了。
        // 直接拿 body.length 取光标会越界，先夹到布局自己的文本长度里。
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
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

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
                    onValueChange = { body = it },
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

            if (body.isNotEmpty()) {
                Text(
                    text = "${body.length} 字",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
