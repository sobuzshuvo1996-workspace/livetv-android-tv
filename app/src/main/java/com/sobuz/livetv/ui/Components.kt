package com.sobuz.livetv.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Context
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.SvgDecoder
import coil.memory.MemoryCache
import coil.request.CachePolicy
import androidx.compose.ui.platform.LocalContext
import androidx.annotation.OptIn
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.sobuz.livetv.data.Channel
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * D-pad friendly focusable surface: grows and glows when focused (flat highlight in Lite mode).
 * OK / Enter / D-pad centre (or a tap) triggers [onClick].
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
    val lite = UiPrefs.lite
    val target = if (focused && !lite) focusedScale else 1f
    val scale by animateFloatAsState(target, tween(if (lite) 0 else 120), label = "scale")
    if (onFocused != null) {
        LaunchedEffect(focused) { if (focused) onFocused() }
    }
    val bg = when {
        focused -> CardFocused
        selected -> CardSelected
        else -> CardBg
    }
    var m = modifier.graphicsLayer { scaleX = scale; scaleY = scale }
    if (focused && !lite) m = m.shadow(14.dp, shape, ambientColor = Color.White, spotColor = Color.White)
    m = m.clip(shape).background(bg)
    if (!focused && !selected) {
        m = m.background(Brush.verticalGradient(listOf(GlassTop, GlassBottom)))
            .border(1.dp, GlassEdge, shape)
    }
    m = when {
        focused -> m.border(2.dp, TextPrimary.copy(alpha = 0.85f), shape)
        selected -> m.border(1.dp, TextSecondary.copy(alpha = 0.45f), shape)
        else -> m
    }
    Box(
        modifier = m.clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = contentAlignment,
    ) { content(focused) }
}

private var logoLoader: ImageLoader? = null

/** One shared loader for channel logos; adds SVG support (many logos are .svg). */
private fun logoLoader(context: Context): ImageLoader =
    logoLoader ?: ImageLoader.Builder(context.applicationContext)
        .components { add(SvgDecoder.Factory()) }
        // Keep logo memory small: TV boxes often have 1–2 GB RAM.
        .memoryCache { MemoryCache.Builder(context.applicationContext).maxSizePercent(0.12).build() }
        .diskCachePolicy(CachePolicy.ENABLED)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .build()
        .also { logoLoader = it }

/** Channel logo with a coloured initial shown until (or instead of) the logo image. */
@Composable
fun ChannelLogo(name: String, logo: String?, size: Dp, modifier: Modifier = Modifier) {
    var loaded by remember(logo) { mutableStateOf(false) }
    val showImage = !logo.isNullOrBlank()
    Box(modifier, contentAlignment = Alignment.Center) {
        if (!loaded || !showImage) {
            val initial = name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "TV"
            val hue = ((name.hashCode() and 0x7FFFFFFF) % 360).toFloat()
            Box(
                Modifier.size(size).clip(CircleShape).background(Color.hsv(hue, 0.55f, 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(initial, fontSize = (size.value * 0.45f).sp, fontWeight = FontWeight.Bold,
                    color = Color.White, textAlign = TextAlign.Center)
            }
        }
        if (showImage) {
            val ctx = LocalContext.current
            // Decode logos at roughly the on-screen size (smaller memory, smoother scrolling on TV)
            val px = with(LocalDensity.current) { (size * 2).roundToPx() }
            AsyncImage(
                model = remember(logo, px) {
                    coil.request.ImageRequest.Builder(ctx).data(logo).size(px).build()
                },
                imageLoader = logoLoader(ctx),
                contentDescription = name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
                onSuccess = { loaded = true },
                onError = { loaded = false },
            )
        }
    }
}

/** Grid card used on Home and Search. */
@OptIn(UnstableApi::class)
@Composable
fun ChannelCard(
    ch: Channel,
    favorite: Boolean,
    offline: Boolean,
    modifier: Modifier = Modifier,
    locked: Boolean = false,
    numberText: String? = null,
    nowTitle: String? = null,
    onFocusChange: ((Boolean) -> Unit)? = null,
    previewPlayer: Player? = null,
    onClick: () -> Unit,
) {
    FocusBox(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().aspectRatio(1.2f),
        shape = RoundedCornerShape(16.dp),
    ) { focused ->
        if (onFocusChange != null) LaunchedEffect(focused) { onFocusChange(focused) }
        if (previewPlayer != null) {
            // Live preview inside the card
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                        isFocusable = false
                        player = previewPlayer
                    }
                },
                onRelease = { it.player = null },
                modifier = Modifier.fillMaxSize(),
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color(0xE6000000))))
            Column(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(LiveRed))
                    Text(" LIVE", color = LiveRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Text(ch.name, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold, color = Color.White)
            }
            return@FocusBox
        }
        Column(
            Modifier.fillMaxSize().padding(10.dp).alpha(if (offline) 0.45f else 1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            ChannelLogo(
                ch.name, ch.logo, 30.dp,
                Modifier.fillMaxWidth().height(36.dp)
                    .background(Color(0xFFF4F8F6), RoundedCornerShape(8.dp))
                    .padding(3.dp),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                ch.name, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
                color = TextPrimary, textAlign = TextAlign.Center,
            )
            val sub = when {
                offline -> "%s  ·  %s".format(numberText ?: "%03d".format(ch.number), tr("offline", "বন্ধ"))
                nowTitle != null -> nowTitle
                else -> "%s  ·  %s".format(numberText ?: "%03d".format(ch.number), ch.primaryCategory.title)
            }
            Text(sub, fontSize = 11.sp, color = if (focused) Accent else TextSecondary, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.align(Alignment.TopEnd).padding(7.dp)) {
            if (locked) Icon(Icons.Filled.Lock, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
            if (favorite) Icon(Icons.Filled.Star, contentDescription = null, tint = Gold, modifier = Modifier.size(18.dp))
        }
    }
}

/** Small selectable chip used for settings choices. */
@Composable
fun OptionChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FocusBox(onClick = onClick, selected = selected, focusedScale = 1.06f, shape = RoundedCornerShape(22.dp), modifier = modifier) { focused ->
        Row(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selected) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = Accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(label, color = if (selected || focused) TextPrimary else TextSecondary, fontSize = 15.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
        }
    }
}

/** Plain button. */
@Composable
fun TvButton(
    label: String,
    modifier: Modifier = Modifier,
    color: Color = TextPrimary,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    FocusBox(onClick = onClick, focusedScale = 1.06f, modifier = modifier) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(label, color = color, fontSize = 16.sp)
        }
    }
}

/** Live clock. */
@Composable
fun ClockText(fontSize: Int = 18, showDate: Boolean = false) {
    val now by produceState(System.currentTimeMillis()) {
        while (true) { value = System.currentTimeMillis(); delay(5_000) }
    }
    val time = remember(now) { SimpleDateFormat("hh:mm a", Locale.US).format(Date(now)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (showDate) {
            val date = remember(now) { SimpleDateFormat("EEE, d MMM", Locale.US).format(Date(now)) }
            Text(date, color = TextSecondary, fontSize = (fontSize - 4).sp)
            Spacer(Modifier.width(10.dp))
        }
        Text(time, color = TextPrimary, fontSize = fontSize.sp, fontWeight = FontWeight.SemiBold)
    }
}

fun timeText(ms: Long): String = SimpleDateFormat("hh:mm a", Locale.US).format(Date(ms))
