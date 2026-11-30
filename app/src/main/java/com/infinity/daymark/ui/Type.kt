package com.infinity.daymark.ui

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp

/**
 * 排版在这里一次定死，不让字体自身的 metrics 决定行高。
 *
 * 换字体那天，页面不该重排。lineHeight、lineHeightStyle、letterSpacing
 * 都是写死的绝对值，字体只负责字形，不负责节奏。
 */
private val readingLineHeight = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None
)

private val sansLabel = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None
)

/** 正文：衬线，宽行距，字距略开。 */
fun readingBody(serif: FontFamily): TextStyle = TextStyle(
    fontFamily = serif,
    fontWeight = FontWeight.Normal,
    fontSize = 17.sp,
    lineHeight = 30.sp,
    lineHeightStyle = readingLineHeight,
    letterSpacing = 0.3.sp
)

fun daymarkTypography(serif: FontFamily = FontFamily.Serif): Typography {
    val body = readingBody(serif)
    return Typography(
        bodyLarge = body,
        bodyMedium = body.copy(fontSize = 15.sp, lineHeight = 26.sp),
        titleLarge = TextStyle(
            fontFamily = serif,
            fontWeight = FontWeight.Medium,
            fontSize = 26.sp,
            lineHeight = 36.sp,
            lineHeightStyle = readingLineHeight,
            letterSpacing = 0.5.sp
        ),
        labelMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            lineHeightStyle = sansLabel,
            letterSpacing = 1.2.sp
        )
    )
}
