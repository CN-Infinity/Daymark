package com.infinity.daymark.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.infinity.daymark.TodayScreen
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class Screen {
    Today,
    Journal,
    Settings
}

const val DAYMARK_VERSION = "1.1.0"

/**
 * 应用外壳：抽屉导航 + 顶部栏 + 三个页面。
 *
 * 今天 / 所有日记 / 设置，都在一个 Scaffold 里切换，抽屉是全局导航。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppShell() {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var screen by remember { mutableStateOf(Screen.Today) }
    var viewingDate by remember { mutableStateOf(LocalDate.now()) }

    val dateLabel = remember(viewingDate) {
        viewingDate.format(DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.CHINESE))
    }

    fun go(target: Screen) {
        screen = target
        scope.launch { drawerState.close() }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                DrawerHeader()
                NavigationDrawerItem(
                    icon = { Icon(Icons.Filled.DateRange, contentDescription = null) },
                    label = { Text("今天") },
                    selected = screen == Screen.Today,
                    onClick = {
                        viewingDate = LocalDate.now()
                        go(Screen.Today)
                    },
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                NavigationDrawerItem(
                    icon = { Icon(Icons.Filled.List, contentDescription = null) },
                    label = { Text("所有日记") },
                    selected = screen == Screen.Journal,
                    onClick = { go(Screen.Journal) },
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                NavigationDrawerItem(
                    icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                    label = { Text("设置") },
                    selected = screen == Screen.Settings,
                    onClick = { go(Screen.Settings) },
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "Daymark v$DAYMARK_VERSION",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(28.dp)
                )
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            when (screen) {
                                Screen.Today -> dateLabel
                                Screen.Journal -> "所有日记"
                                Screen.Settings -> "设置"
                            }
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Filled.Menu, contentDescription = "菜单")
                        }
                    }
                )
            }
        ) { padding ->
            when (screen) {
                Screen.Today -> TodayScreen(
                    contentPadding = padding,
                    viewingDate = viewingDate
                )

                Screen.Journal -> JournalScreen(
                    contentPadding = padding,
                    onPick = { date ->
                        viewingDate = date
                        screen = Screen.Today
                    }
                )

                Screen.Settings -> SettingsScreen(
                    contentPadding = padding,
                    onBack = { screen = Screen.Today }
                )
            }
        }
    }
}

@Composable
private fun DrawerHeader() {
    Column(Modifier.padding(horizontal = 28.dp, vertical = 32.dp)) {
        Text(
            text = "Daymark",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "日笺 · 每天一个 Markdown 文件",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
