package com.sobuz.livetv.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import android.media.MediaPlayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sobuz.livetv.R
import kotlin.math.pow

/** The "amar tv" logo as vector paths (from amar_tv_icon.svg, 1024×1024 artboard). */
object Brand {
    private const val AMAR = "M173.697265625 481.953125C188.833984375 481.953125 199.380859375 475.8984375 205.337890625 464.66796875H206.216796875V480.0H238.248046875V405.87890625C238.248046875 382.44140625 216.861328125 369.453125 189.712890625 369.453125C162.369140625 369.453125 145.181640625 382.24609375 140.884765625 400.8984375L171.744140625 404.90234375C173.599609375 398.06640625 179.947265625 393.671875 189.419921875 393.671875C198.697265625 393.671875 204.263671875 397.96875 204.263671875 405.48828125V405.87890625C204.263671875 412.6171875 196.841796875 413.984375 178.384765625 415.546875C156.314453125 417.40234375 137.759765625 425.5078125 137.759765625 449.7265625C137.759765625 471.30859375 152.701171875 481.953125 173.697265625 481.953125ZM184.048828125 459.39453125C175.845703125 459.39453125 169.986328125 455.48828125 169.986328125 448.1640625C169.986328125 440.9375 175.650390625 436.640625 185.708984375 435.17578125C192.056640625 434.19921875 200.650390625 432.734375 204.556640625 430.68359375V441.1328125C204.556640625 451.875 195.474609375 459.39453125 184.048828125 459.39453125ZM260.806640625 480.0H294.888671875V415.15625C294.888671875 403.73046875 301.431640625 397.1875 310.708984375 397.1875C319.791015625 397.1875 325.943359375 403.53515625 325.943359375 413.59375V480.0H358.658203125V414.47265625C358.658203125 404.0234375 364.615234375 397.1875 374.283203125 397.1875C383.267578125 397.1875 389.615234375 403.046875 389.615234375 414.08203125V480.0H423.697265625V406.3671875C423.697265625 383.3203125 409.146484375 369.35546875 388.736328125 369.35546875C373.990234375 369.35546875 359.927734375 376.77734375 353.287109375 394.6484375C347.916015625 376.77734375 339.029296875 369.35546875 325.162109375 369.35546875C311.978515625 369.35546875 299.771484375 376.09375 293.716796875 392.5L292.154296875 370.8203125H260.806640625ZM476.822265625 481.953125C491.958984375 481.953125 502.505859375 475.8984375 508.462890625 464.66796875H509.341796875V480.0H541.373046875V405.87890625C541.373046875 382.44140625 519.986328125 369.453125 492.837890625 369.453125C465.494140625 369.453125 448.306640625 382.24609375 444.009765625 400.8984375L474.869140625 404.90234375C476.724609375 398.06640625 483.072265625 393.671875 492.544921875 393.671875C501.822265625 393.671875 507.388671875 397.96875 507.388671875 405.48828125V405.87890625C507.388671875 412.6171875 499.966796875 413.984375 481.509765625 415.546875C459.439453125 417.40234375 440.884765625 425.5078125 440.884765625 449.7265625C440.884765625 471.30859375 455.826171875 481.953125 476.822265625 481.953125ZM487.173828125 459.39453125C478.970703125 459.39453125 473.111328125 455.48828125 473.111328125 448.1640625C473.111328125 440.9375 478.775390625 436.640625 488.833984375 435.17578125C495.181640625 434.19921875 503.775390625 432.734375 507.681640625 430.68359375V441.1328125C507.681640625 451.875 498.599609375 459.39453125 487.173828125 459.39453125ZM563.931640625 480.0H598.013671875V420.4296875C598.013671875 407.34375 607.291015625 398.5546875 619.888671875 398.5546875C623.990234375 398.5546875 630.142578125 399.23828125 633.365234375 400.3125V370.625C630.533203125 369.94140625 626.919921875 369.453125 623.697265625 369.453125C611.685546875 369.453125 602.115234375 376.38671875 598.208984375 390.7421875H597.037109375V370.8203125H563.931640625Z"
    private const val TV = "M762.802734375 370.8203125H743.173828125V344.84375H709.091796875V370.8203125H694.638671875V396.11328125H709.091796875V449.62890625C709.091796875 470.4296875 721.298828125 481.5625 744.443359375 481.5625C750.888671875 481.5625 758.115234375 480.87890625 765.732421875 478.73046875L761.337890625 453.92578125C759.482421875 454.4140625 754.208984375 455.09765625 751.865234375 455.09765625C745.712890625 455.09765625 743.173828125 452.36328125 743.173828125 446.6015625V396.11328125H762.802734375ZM810.751953125 480.0H850.205078125L889.951171875 370.8203125H854.404296875L838.388671875 424.23828125C835.458984375 434.1015625 833.212890625 443.96484375 831.064453125 454.51171875C828.818359375 443.96484375 826.474609375 434.00390625 823.447265625 424.23828125L807.138671875 370.8203125H771.201171875Z"
    private const val SWOOSH = "M141.9 565.0C343.1 702.7 703.2 702.7 862.1 533.2C703.2 628.5 364.3 628.5 141.9 565.0Z"
    private const val ARROW = "M899.2 490.9L885.4 565.0L826.1 509.9Z"

    val amar: Path by lazy { PathParser().parsePathString(AMAR).toPath() }
    val tv: Path by lazy { PathParser().parsePathString(TV).toPath() }
    val swoosh: Path by lazy { PathParser().parsePathString(SWOOSH).toPath() }
    val arrow: Path by lazy { PathParser().parsePathString(ARROW).toPath() }

    // Logo bounding box inside the artboard
    const val X0 = 128f
    const val Y0 = 334f
    const val W = 780f
    const val H = 348f

    val Green1 = Color(0xFF0C4A34)
    val Green2 = Color(0xFF020D08)
    val TextWhite = Brush.verticalGradient(listOf(Color.White, Color(0xFFCFE6DA)), startY = 369f, endY = 482f)
    val TextGreen = Brush.linearGradient(listOf(Color(0xFF7CF0B0), Color(0xFF14B866)), start = Offset(694f, 344f), end = Offset(890f, 482f))
    val Red = Brush.horizontalGradient(
        0f to Color(0xFFFF6A3D), 0.55f to Color(0xFFF03A2E), 1f to Color(0xFFC8102E),
        startX = 141f, endX = 862f,
    )
    val ArrowRed = Color(0xFFC8102E)
}

/**
 * Draws the logo. Animation parameters (0..1) let the intro build it piece by piece;
 * all default to the finished logo.
 */
/**
 * New logo: a rounded badge with three flowing waves (symbol of live signal) and the
 * "AMAR / LIVE TV" wordmark. Sized by height.
 */
@Composable
fun AmarLogo(
    modifier: Modifier = Modifier,
    amarAlpha: Float = 1f,
    amarRise: Float = 0f,
    tvScale: Float = 1f,
    tvAlpha: Float = 1f,
    swoosh: Float = 1f,
    arrowScale: Float = 1f,
    shine: Float = -1f,
) {
    BoxWithConstraints(modifier) {
        val h = maxHeight
        Row(verticalAlignment = Alignment.CenterVertically) {
            WaveBadge(Modifier.size(h))
            Spacer(Modifier.width(h * 0.24f))
            Column {
                Text(
                    "AMAR",
                    color = TextPrimary.copy(alpha = amarAlpha.coerceIn(0f, 1f)),
                    fontSize = (h.value * 0.40f).sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (h.value * 0.02f).sp,
                    lineHeight = (h.value * 0.42f).sp,
                )
                Text(
                    "LIVE TV",
                    color = Accent.copy(alpha = amarAlpha.coerceIn(0f, 1f)),
                    fontSize = (h.value * 0.22f).sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (h.value * 0.05f).sp,
                    lineHeight = (h.value * 0.24f).sp,
                )
            }
        }
    }
}

@Composable
private fun WaveBadge(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFF2BE08F), Color(0xFF0B7A4E)), start = Offset.Zero, end = Offset(w, h)),
            cornerRadius = CornerRadius(w * 0.28f, w * 0.28f),
        )
        fun wave(yc: Float, amp: Float, dx: Float): Path = Path().apply {
            moveTo(w * (0.18f + dx), yc)
            quadraticBezierTo(w * (0.30f + dx), yc - amp, w * (0.42f + dx), yc)
            quadraticBezierTo(w * (0.54f + dx), yc + amp, w * (0.66f + dx), yc)
            quadraticBezierTo(w * (0.78f + dx), yc - amp, w * (0.90f + dx), yc)
        }
        val stroke = Stroke(width = h * 0.075f, cap = StrokeCap.Round)
        drawPath(wave(h * 0.36f, h * 0.10f, 0f), Color.White.copy(alpha = 0.55f), style = stroke)
        drawPath(wave(h * 0.52f, h * 0.10f, 0f), Color.White, style = stroke)
        drawPath(wave(h * 0.68f, h * 0.10f, 0f), Color.White.copy(alpha = 0.55f), style = stroke)
    }
}

private fun DrawScope.drawLogo(
    amarAlpha: Float, amarRise: Float, tvScale: Float, tvAlpha: Float,
    swoosh: Float, arrowScale: Float, shine: Float,
) {
    // "amar"
    if (amarAlpha > 0f) withTransform({ translate(0f, amarRise) }) {
        drawPath(Brand.amar, Brand.TextWhite, alpha = amarAlpha.coerceIn(0f, 1f))
    }
    // "tv"
    if (tvAlpha > 0f && tvScale > 0f) withTransform({ scale(tvScale, tvScale, pivot = Offset(792f, 413f)) }) {
        drawPath(Brand.tv, Brand.TextGreen, alpha = tvAlpha.coerceIn(0f, 1f))
    }
    // red smile, drawn left -> right
    if (swoosh > 0f) {
        val right = 135f + (870f - 135f) * swoosh.coerceIn(0f, 1f)
        clipRect(left = 120f, top = 480f, right = right, bottom = 700f) {
            drawPath(Brand.swoosh, Brand.Red)
        }
    }
    // arrow head pops in
    if (arrowScale > 0f) withTransform({ scale(arrowScale, arrowScale, pivot = Offset(870f, 525f)) }) {
        drawPath(Brand.arrow, Brand.ArrowRed)
        drawPath(Brand.arrow, Brand.ArrowRed, style = Stroke(width = 6.4f, join = StrokeJoin.Round))
    }
    // light sweep across the letters
    if (shine in 0f..1f) {
        val x = 100f + 900f * shine
        val band = Brush.linearGradient(
            listOf(Color.Transparent, Color.White.copy(alpha = 0.85f), Color.Transparent),
            start = Offset(x - 90f, 330f), end = Offset(x + 40f, 500f),
        )
        drawPath(Brand.amar, band)
        drawPath(Brand.tv, band)
    }
}

private fun seg(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
private fun easeOutCubic(x: Float) = 1f - (1f - x).pow(3)
private fun backOut(x: Float): Float { val c1 = 1.70158f; val c3 = c1 + 1f; return 1f + c3 * (x - 1f).pow(3) + c1 * (x - 1f).pow(2) }

/**
 * Opening animation (≈3.3 s) with sound, timed to the music:
 * "amar" rises in, "tv" pops on the chime, the red smile sweeps across and the arrow
 * lands on the deep hit, then a light sweep and fade out. Any key / tap skips it.
 */
@Composable
fun IntroScreen(withSound: Boolean, onFinish: () -> Unit) {
    val context = LocalContext.current
    val time = remember { Animatable(0f) }
    val focus = remember { FocusRequester() }
    val done = remember { booleanArrayOf(false) }
    val player = remember {
        if (withSound) runCatching { MediaPlayer.create(context, R.raw.intro_sound) }.getOrNull() else null
    }
    fun finish() {
        if (done[0]) return
        done[0] = true
        runCatching { player?.stop() }
        onFinish()
    }
    DisposableEffect(Unit) { onDispose { runCatching { player?.release() } } }
    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
        runCatching { player?.start() }
        time.animateTo(3.3f, tween(3300, easing = LinearEasing))
        finish()
    }

    val t = time.value
    val bgIn = seg(t, 0f, 0.35f)
    val amarP = easeOutCubic(seg(t, 0.2f, 0.85f))
    val tvP = seg(t, 0.78f, 1.08f)
    val swooshP = easeOutCubic(seg(t, 0.9f, 1.45f))
    val arrowP = seg(t, 1.42f, 1.68f)
    val hit = seg(t, 1.45f, 2.3f)
    val shine = if (t in 1.6f..2.35f) seg(t, 1.6f, 2.35f) else -1f
    val tagline = seg(t, 1.75f, 2.25f)
    val out = 1f - seg(t, 2.85f, 3.3f)
    val glow = if (t >= 1.45f) (1f - hit) else 0f

    Box(
        Modifier
            .fillMaxSize()
            .background(Brand.Green2)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { e -> if (e.type == KeyEventType.KeyUp) finish(); true }
            .pointerInput(Unit) { detectTapGestures { finish() } }
            .alpha(out),
        contentAlignment = Alignment.Center,
    ) {
        // background: deep green radial light that brightens on the hit
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                Brush.radialGradient(
                    listOf(Brand.Green1.copy(alpha = bgIn), Brand.Green2),
                    center = Offset(size.width * 0.5f, size.height * 0.42f),
                    radius = size.maxDimension * (0.55f + 0.1f * glow),
                )
            )
            if (glow > 0f) drawCircle(
                Brush.radialGradient(
                    listOf(Color(0xFFFF5A36).copy(alpha = 0.35f * glow), Color.Transparent),
                    center = Offset(size.width * 0.72f, size.height * 0.52f),
                    radius = size.minDimension * 0.45f,
                ),
                radius = size.minDimension * 0.45f,
                center = Offset(size.width * 0.72f, size.height * 0.52f),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth(0.58f)) {
            AmarLogo(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val sc = 0.94f + 0.06f * easeOutCubic(seg(t, 0f, 2.2f))
                        scaleX = sc; scaleY = sc
                    },
                amarAlpha = amarP,
                amarRise = 40f * (1f - amarP),
                tvScale = if (tvP > 0f) backOut(tvP) else 0f,
                tvAlpha = tvP,
                swoosh = swooshP,
                arrowScale = if (arrowP > 0f) backOut(arrowP) else 0f,
                shine = shine,
            )
            Spacer(Modifier.height(18.dp))
            Text(
                "Bangla • India • Sports • News",
                color = Color(0xFF9FD9BC).copy(alpha = tagline),
                fontSize = 20.sp, fontWeight = FontWeight.Medium, letterSpacing = 2.sp,
            )
        }
        // slim progress line along the bottom; fills over the same 3.3 s as the animation
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 56.dp)
                .width(180.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.12f * tagline)),
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(seg(t, 0.2f, 3.3f))
                    .background(Brush.horizontalGradient(listOf(Color(0xFF2BD17E), Color(0xFFFF3B30)))),
            )
        }
    }
}

/** Small "Designed & developed by Sobuz Islam Shuvo" credit, shown in the bottom-right corner. */
@Composable
fun CreditLine(modifier: Modifier = Modifier, size: Int = 11) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Designed & developed by ", "ডিজাইন ও ডেভেলপ: "), color = Color(0xFF8FA99B), fontSize = size.sp)
        Text(tr("Sobuz Islam Shuvo", "সবুজ ইসলাম শুভ"), color = Color(0xFFDDEEE4), fontSize = size.sp, fontWeight = FontWeight.SemiBold)
    }
}
