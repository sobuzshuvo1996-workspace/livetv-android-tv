package com.sobuz.livetv.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

/**
 * D-pad friendly focusable surface: grows and glows when focused.
 * OK / Enter / D-pad centre triggers [onClick].
 */
@Composable
fun FocusBox(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    focusedScale: Float = 1.08f,
    shape: Shape = RoundedCornerShape(12.dp),
    onFocused: (() -> Unit)? = null,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) focusedScale else 1f, tween(120), label = "scale")
    if (onFocused != null) {
        LaunchedEffect(focused) { if (focused) onFocused() }
    }
    val bg = when {
        focused -> CardFocused
        selected -> CardSelected
        else -> CardBg
    }
    var m = modifier
        .graphicsLayer { scaleX = scale; scaleY = scale }
    if (focused) m = m.shadow(18.dp, shape, ambientColor = Accent, spotColor = Accent)
    m = m.clip(shape).background(bg)
    m = when {
        focused -> m.border(3.dp, Accent, shape)
        selected -> m.border(1.5.dp, Accent.copy(alpha = 0.55f), shape)
        else -> m
    }
    Box(
        modifier = m.clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = contentAlignment,
    ) { content(focused) }
}

/** Channel logo with a coloured initial shown until (or instead of) the logo image. */
@Composable
fun ChannelLogo(name: String, logo: String?, size: Dp, modifier: Modifier = Modifier) {
    var loaded by remember(logo) { mutableStateOf(false) }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (!loaded) {
            val initial = name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "TV"
            val hue = ((name.hashCode() and 0x7FFFFFFF) % 360).toFloat()
            Box(
                Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(Color.hsv(hue, 0.55f, 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    initial,
                    fontSize = (size.value * 0.45f).sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
            }
        }
        if (!logo.isNullOrBlank()) {
            AsyncImage(
                model = logo,
                contentDescription = name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
                onSuccess = { loaded = true },
                onError = { loaded = false },
            )
        }
    }
}
