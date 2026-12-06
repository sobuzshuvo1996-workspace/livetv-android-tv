package com.sobuz.livetv.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

val Accent = Color(0xFF22D184)
val LiveRed = Color(0xFFFF3B30)
val Gold = Color(0xFFFFC233)
val Bg = Color(0xFF05110B)
val CardBg = Color(0xFF0F2119)
val CardFocused = Color(0xFF184030)
val CardSelected = Color(0xFF122C20)
val TextPrimary = Color(0xFFF0F8F3)
val TextSecondary = Color(0xFF9DB8AA)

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
