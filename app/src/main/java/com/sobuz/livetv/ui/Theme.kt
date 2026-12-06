package com.sobuz.livetv.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

val Accent = Color(0xFF00B4FF)
val LiveRed = Color(0xFFFF3B30)
val Gold = Color(0xFFFFC233)
val Bg = Color(0xFF0B0F14)
val CardBg = Color(0xFF161D26)
val CardFocused = Color(0xFF1F3446)
val CardSelected = Color(0xFF1A2633)
val TextPrimary = Color(0xFFEAF0F6)
val TextSecondary = Color(0xFF9AA7B5)

@Composable
fun LiveTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            background = Bg,
            surface = CardBg,
            onBackground = TextPrimary,
            onSurface = TextPrimary,
        ),
        content = content,
    )
}

/** UI-wide flags set from settings. */
object UiPrefs {
    var lite by mutableStateOf(false)
}
