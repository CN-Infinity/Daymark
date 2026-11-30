package com.infinity.daymark.ui

import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import java.io.File

/**
 * 系统的 serif 家族名靠不住。
 *
 * 很多 ROM 的 fonts.xml 只把拉丁字体登记进 serif，中文不在里面，
 * 于是 FontFamily.Serif 的中文会静默回退到黑体。这里直接按文件加载
 * Noto Serif CJK 的简体 face（ttc 第 2 个），拉丁和中文一起解决。
 *
 * 找不到就退回 FontFamily.Serif，由 Typography 的固定行高兜住节奏。
 */
private val cjkSerifCandidates = listOf(
    "/system/fonts/NotoSerifCJK-Regular.ttc" to 2,
    "/system/fonts/NotoSerifCJKsc-Regular.otf" to 0,
    "/system/fonts/NotoSerifCJK-Regular.otf" to 0,
    "/system/fonts/NotoSerifSC-Regular.otf" to 0
)

object ReadingFont {

    val family: FontFamily by lazy {
        cjkSerifCandidates.firstNotNullOfOrNull { (path, index) ->
            runCatching {
                val file = File(path)
                if (!file.canRead()) return@runCatching null
                val typeface = Typeface.Builder(file)
                    .setTtcIndex(index)
                    .build()
                FontFamily(typeface)
            }.getOrNull()
        } ?: FontFamily.Serif
    }

    /** 实际用到的字体来源，方便在验收时一眼看出走的是哪条路。 */
    val source: String by lazy {
        cjkSerifCandidates.firstOrNull { (path, _) -> File(path).canRead() }
            ?.let { "${it.first}#${it.second}" }
            ?: "system:serif"
    }
}

@Composable
fun rememberReadingFont(): FontFamily = remember { ReadingFont.family }
