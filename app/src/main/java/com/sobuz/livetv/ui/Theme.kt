package com.sobuz.livetv.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

val Accent = Color(0xFFF0428A)
val LiveRed = Color(0xFFFF3B30)
val Gold = Color(0xFFFFC233)
val Bg = Color(0xFF1A0914)
val CardBg = Color(0xFF2B1426)
val CardFocused = Color(0xFF4A1E3E)
val CardSelected = Color(0xFF3A1A31)
val TextPrimary = Color(0xFFF0F8F3)
val TextSecondary = Color(0xFFC9AAB9)

val Poppins = androidx.compose.ui.text.font.FontFamily(
    androidx.compose.ui.text.font.Font(com.sobuz.livetv.R.font.poppins_regular, androidx.compose.ui.text.font.FontWeight.Normal),
    androidx.compose.ui.text.font.Font(com.sobuz.livetv.R.font.poppins_medium, androidx.compose.ui.text.font.FontWeight.Medium),
    androidx.compose.ui.text.font.Font(com.sobuz.livetv.R.font.poppins_medium, androidx.compose.ui.text.font.FontWeight.SemiBold),
    androidx.compose.ui.text.font.Font(com.sobuz.livetv.R.font.poppins_bold, androidx.compose.ui.text.font.FontWeight.Bold),
    androidx.compose.ui.text.font.Font(com.sobuz.livetv.R.font.poppins_bold, androidx.compose.ui.text.font.FontWeight.ExtraBold),
)

private fun premiumTypography(): androidx.compose.material3.Typography {
    val base = androidx.compose.material3.Typography()
    fun androidx.compose.ui.text.TextStyle.p() = copy(fontFamily = Poppins)
    return base.copy(
        displayLarge = base.displayLarge.p(), displayMedium = base.displayMedium.p(), displaySmall = base.displaySmall.p(),
        headlineLarge = base.headlineLarge.p(), headlineMedium = base.headlineMedium.p(), headlineSmall = base.headlineSmall.p(),
        titleLarge = base.titleLarge.p(), titleMedium = base.titleMedium.p(), titleSmall = base.titleSmall.p(),
        bodyLarge = base.bodyLarge.p(), bodyMedium = base.bodyMedium.p(), bodySmall = base.bodySmall.p(),
        labelLarge = base.labelLarge.p(), labelMedium = base.labelMedium.p(), labelSmall = base.labelSmall.p(),
    )
}

@Composable
fun LiveTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        typography = premiumTypography(),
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
