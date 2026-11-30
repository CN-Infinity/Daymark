package com.infinity.daymark.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/**
 * 纸的颜色。Android 12 以上跟着壁纸走，以下用这套手调的暖白与旧墨。
 */
private val PaperLight = lightColorScheme(
    primary = Color(0xFF6B5B4A),
    onPrimary = Color(0xFFFFFFFF),
    background = Color(0xFFF7F4EF),
    onBackground = Color(0xFF23201C),
    surface = Color(0xFFF7F4EF),
    onSurface = Color(0xFF23201C),
    surfaceVariant = Color(0xFFEDE7DD),
    onSurfaceVariant = Color(0xFF6F675C),
    outlineVariant = Color(0xFFDDD4C6)
)

private val PaperDark = darkColorScheme(
    primary = Color(0xFFCDBB9F),
    onPrimary = Color(0xFF33291C),
    background = Color(0xFF15130F),
    onBackground = Color(0xFFE6DFD3),
    surface = Color(0xFF15130F),
    onSurface = Color(0xFFE6DFD3),
    surfaceVariant = Color(0xFF26221C),
    onSurfaceVariant = Color(0xFFA79C8B),
    outlineVariant = Color(0xFF3A342B)
)

@Composable
fun DaymarkTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val scheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> PaperDark
        else -> PaperLight
    }

    MaterialTheme(
        colorScheme = scheme,
        typography = daymarkTypography(rememberReadingFont()),
        content = content
    )
}
