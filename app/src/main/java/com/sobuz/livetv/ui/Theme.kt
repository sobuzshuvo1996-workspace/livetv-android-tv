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
val CardBg = Color(0xCC0F2119)
// Frosted-glass tokens: translucent fills with a light rim, so the green backdrop shows through.
val GlassTop = Color(0x33FFFFFF)
val GlassBottom = Color(0x0DFFFFFF)
val GlassEdge = Color(0x3DFFFFFF)
val CardFocused = Color(0xD9184030)
val CardSelected = Color(0xB3122C20)
val TextPrimary = Color(0xFFF0F8F3)
val TextSecondary = Color(0xFF9DB8AA)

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
