package com.sobuz.livetv.ui

import android.app.Activity
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.sobuz.livetv.Screen
import com.sobuz.livetv.TvViewModel
import com.sobuz.livetv.data.Category
import com.sobuz.livetv.data.Channel
import com.sobuz.livetv.data.ChannelRepository
import com.sobuz.livetv.data.nowAndNext
import com.sobuz.livetv.player.PlayerController
import kotlinx.coroutines.delay

private data class HomeRow(val title: String, val category: Category, val channels: List<Channel>)

/**
 * Premium home: a big "hero" area that plays the focused channel live in the background,
 * with Netflix-style rows of channels underneath.
 */
@OptIn(UnstableApi::class)
@Composable
fun HomeScreen(vm: TvViewModel, controller: PlayerController) {
    val context = LocalContext.current
    var lastBack by remember { mutableLongStateOf(0L) }
    var lastInput by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    var screensaver by remember { mutableStateOf(false) }

    BackHandler {
        if (screensaver) { screensaver = false; lastInput = SystemClock.uptimeMillis(); return@BackHandler }
        val now = SystemClock.uptimeMillis()
        if (now - lastBack < 2000) (context as? Activity)?.finish()
        else {
            lastBack = now
            Toast.makeText(context, tr("Press BACK again to exit", "বের হতে আবার BACK চাপুন"), Toast.LENGTH_SHORT).show()
        }
    }

    if (vm.loading && vm.channels.isEmpty()) {
        Splash()
        return
    }

    val rows = remember(vm.visibleChannels, vm.favorites, vm.recent, I18n.bangla) {
        buildList {
            add(HomeRow(tr("Continue watching", "আবার দেখুন"), Category.RECENT, vm.channelsFor(Category.RECENT).take(20)))
            add(HomeRow(tr("★ My favorites", "★ আমার প্রিয়"), Category.FAVORITES, vm.channelsFor(Category.FAVORITES)))
            listOf(Category.BANGLADESHI, Category.SPORTS, Category.NEWS, Category.INDIAN, Category.ENTERTAINMENT).forEach { c ->
                add(HomeRow(c.title, c, vm.channelsFor(c)))
            }
            add(HomeRow(tr("All channels", "সব চ্যানেল"), Category.ALL, vm.channelsFor(Category.ALL)))
        }.filter { it.channels.isNotEmpty() }
    }
    val firstCh = remember(rows, vm.lastPlayedUrl) {
        rows.flatMap { it.channels }.firstOrNull { it.url == vm.lastPlayedUrl } ?: rows.firstOrNull()?.channels?.firstOrNull()
    }

    val firstInRow0 = remember(rows, firstCh) { rows.firstOrNull()?.channels?.any { it.url == firstCh?.url } == true }

    // ---------- hero + live preview ----------
    var focusedCh by remember { mutableStateOf(firstCh) }
    var heroCh by remember { mutableStateOf(firstCh) }
    var previewing by remember { mutableStateOf<Channel?>(null) }
    val previewOn = vm.previewEnabled && !vm.lite && !screensaver
    LaunchedEffect(focusedCh) { delay(280); heroCh = focusedCh }
    LaunchedEffect(heroCh, previewOn) {
        val t = heroCh
        if (previewing != null && (previewing?.url != t?.url || !previewOn)) { controller.stop(); previewing = null }
        if (t == null || !previewOn || vm.isLocked(t) || vm.isOffline(t)) return@LaunchedEffect
        if (previewing?.url == t.url) return@LaunchedEffect
        delay(1100)
        controller.preview(t, vm.orderedStreams(t))
        previewing = t
    }
    DisposableEffect(Unit) {
        onDispose { if (vm.screen != Screen.PLAYER) controller.stop() }
    }

    // ---------- screensaver after 5 minutes without input ----------
    LaunchedEffect(lastInput) {
        screensaver = false
        delay(5 * 60_000L)
        screensaver = true
    }

    val firstRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { firstRequester.requestFocus() }
    }
    val small = LocalConfiguration.current.screenWidthDp < 760
    val now = remember(vm.epg) { System.currentTimeMillis() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .onPreviewKeyEvent { e ->
                lastInput = SystemClock.uptimeMillis()
                if (screensaver) return@onPreviewKeyEvent true
                if (e.key == Key.Search && e.type == KeyEventType.KeyUp) {
                    vm.voiceRequested = true
                    vm.screen = Screen.SEARCH
                    true
                } else false
            }
            .pointerInput(Unit) { detectTapGestures(onPress = { lastInput = SystemClock.uptimeMillis() }) }
    ) {
        // ===== hero background =====
        BoxWithConstraints(Modifier.fillMaxWidth().fillMaxHeight(if (small) 0.55f else 0.62f)) {
            val hero = heroCh
            // ambient glow in the channel's colour
            val hue = ((hero?.name?.hashCode() ?: 0) and 0x7FFFFFFF) % 360
            Box(
                Modifier.fillMaxSize().background(
                    Brush.radialGradient(
                        listOf(Color.hsv(hue.toFloat(), 0.55f, 0.32f), Bg),
                        center = androidx.compose.ui.geometry.Offset(constraints.maxWidth * 0.78f, constraints.maxHeight * 0.35f),
                        radius = constraints.maxWidth * 0.6f,
                    )
                )
            )
            // big faded logo when there is no live video
            if (hero != null && previewing?.url != hero.url) {
                ChannelLogo(hero.name, hero.logo, 160.dp,
                    Modifier.align(Alignment.CenterEnd).padding(end = 80.dp).width(maxWidth * 0.32f).height(maxHeight * 0.6f).alpha(0.35f))
            }
            // live video
            AnimatedVisibility(visible = previewing != null && previewing?.url == hero?.url, enter = fadeIn(tween(700)), exit = fadeOut(tween(300)),
                modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                            isFocusable = false
                            player = controller.player
                        }
                    },
                    onRelease = { it.player = null },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // cinematic gradients
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Bg, 0.38f to Bg.copy(alpha = 0.85f), 0.7f to Color.Transparent)))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Bg)))
        }

        Column(Modifier.fillMaxSize()) {
            // ===== top bar =====
            Row(Modifier.padding(start = 40.dp, end = 40.dp, top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                AmarLogo(Modifier.height(34.dp))
                Spacer(Modifier.width(18.dp))
                Text(statusText(vm), fontSize = 12.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f))
                ClockText(fontSize = 17, showDate = !small)
                Spacer(Modifier.width(14.dp))
                PillButton("🔍", tr("Search", "খুঁজুন")) { vm.screen = Screen.SEARCH }
                Spacer(Modifier.width(8.dp))
                PillButton("অ/A", if (I18n.bangla) "English" else "বাংলা") { vm.updateBangla(!I18n.bangla) }
                Spacer(Modifier.width(8.dp))
                PillButton("⟳", tr("Refresh", "রিফ্রেশ")) { vm.reload() }
                Spacer(Modifier.width(8.dp))
                PillButton("⚙", tr("Settings", "সেটিংস")) { vm.screen = Screen.SETTINGS }
            }

            // ===== hero text =====
            Box(Modifier.fillMaxWidth().height(if (small) 150.dp else 250.dp).padding(start = 48.dp, top = 14.dp)) {
                Crossfade(targetState = heroCh, animationSpec = tween(if (vm.lite) 0 else 350), label = "hero") { ch ->
                    if (ch != null) HeroInfo(vm, ch, small, live = previewing?.url == ch.url)
                }
            }

            // ===== rows =====
            if (rows.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(tr("No channels yet.\nCheck your internet or the playlist link in Settings.",
                        "এখনো কোনো চ্যানেল নেই।\nইন্টারনেট বা Settings-এর প্লেলিস্ট লিংক দেখুন।"),
                        color = TextSecondary, textAlign = TextAlign.Center, fontSize = 18.sp)
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(rows, key = { _, r -> r.category.name }) { rowIndex, row ->
                        Column {
                            Row(Modifier.padding(start = 48.dp, top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(row.title, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.width(10.dp))
                                Text("${row.channels.size}", color = TextSecondary, fontSize = 13.sp)
                                if (vm.pinSet && row.category.name in vm.lockedCategories) Text("  🔒", fontSize = 13.sp)
                            }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 44.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(18.dp),
                            ) {
                                itemsIndexed(row.channels, key = { _, ch -> ch.key }) { i, ch ->
                                    val isFirst = rowIndex == 0 && (if (firstInRow0) ch.url == firstCh?.url else i == 0)
                                    ChannelCard(
                                        ch,
                                        favorite = ch.url in vm.favorites,
                                        offline = vm.isOffline(ch),
                                        locked = vm.pinSet && (ch.url in vm.lockedChannels || ch.categories.any { it.name in vm.lockedCategories }),
                                        numberText = if (row.category == Category.FAVORITES) "★%d".format(i + 1) else null,
                                        nowTitle = vm.epg[ch.url]?.nowAndNext(now)?.first?.title,
                                        onFocusChange = { f -> if (f) focusedCh = ch },
                                        modifier = Modifier
                                            .width(if (small) 150.dp else 196.dp)
                                            .then(if (isFirst) Modifier.focusRequester(firstRequester) else Modifier),
                                        onClick = { vm.open(row.category, ch) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val upd = vm.update
        if (upd != null && !vm.updateDismissed) UpdateDialog(vm, upd.name)

        AnimatedVisibility(visible = screensaver, enter = fadeIn(tween(1200)), exit = fadeOut(tween(300))) {
            Screensaver(heroCh) { screensaver = false; lastInput = SystemClock.uptimeMillis() }
        }
    }
}

/** Big title area for the focused channel. */
@Composable
private fun HeroInfo(vm: TvViewModel, ch: Channel, small: Boolean, live: Boolean) {
    val (now, next) = remember(ch, vm.epg) { vm.programmesFor(ch).nowAndNext() }
    Column(Modifier.widthIn(max = 640.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(RoundedCornerShape(6.dp)).background(LiveRed).padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White))
                Text(" LIVE", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
            Text("CH %03d".format(ch.number), color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(10.dp))
            Text(ch.categoryText(), color = Accent, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            ch.name, color = Color.White, fontSize = if (small) 28.sp else 44.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, lineHeight = if (small) 32.sp else 50.sp,
        )
        if (now != null) {
            Spacer(Modifier.height(4.dp))
            Text(now.title, color = TextPrimary, fontSize = if (small) 14.sp else 18.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            val total = (now.stop - now.start).coerceAtLeast(1)
            val p = ((System.currentTimeMillis() - now.start).toFloat() / total).coerceIn(0f, 1f)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Text(timeText(now.start), color = TextSecondary, fontSize = 12.sp)
                Box(Modifier.padding(horizontal = 8.dp).width(160.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x33FFFFFF))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(p).background(Accent))
                }
                Text(timeText(now.stop), color = TextSecondary, fontSize = 12.sp)
            }
            if (next != null && !small) Text(tr("Next: ", "পরে: ") + next.title, color = TextSecondary, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        } else if (!small) {
            Spacer(Modifier.height(6.dp))
            Text(
                if (live) tr("Playing live in the background · press OK to watch full screen", "পেছনে লাইভ চলছে · পুরো স্ক্রিনে দেখতে OK চাপুন")
                else tr("Press OK to watch", "দেখতে OK চাপুন"),
                color = TextSecondary, fontSize = 15.sp,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("▶  OK  Watch now", "▶  OK  এখন দেখুন"), color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color.White).padding(horizontal = 14.dp, vertical = 6.dp))
            if (vm.isFavorite(ch)) Text("   ★ " + tr("Favorite", "প্রিয়"), color = Gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Small round icon button with its label. */
@Composable
private fun PillButton(icon: String, label: String, onClick: () -> Unit) {
    FocusBox(onClick = onClick, focusedScale = 1.08f, shape = RoundedCornerShape(20.dp)) { focused ->
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(icon, color = if (focused) Accent else TextPrimary, fontSize = 14.sp)
            if (focused) Text("  $label", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/** Ambient screensaver: drifting logo, big clock — any key wakes it up. */
@Composable
private fun Screensaver(ch: Channel?, onWake: () -> Unit) {
    val t = rememberInfiniteTransition(label = "ss")
    val x by t.animateFloat(0f, 1f, infiniteRepeatable(tween(41_000, easing = LinearEasing), RepeatMode.Reverse), label = "x")
    val y by t.animateFloat(0f, 1f, infiniteRepeatable(tween(29_000, easing = LinearEasing), RepeatMode.Reverse), label = "y")
    val glow by t.animateFloat(0.2f, 0.45f, infiniteRepeatable(tween(6_000), RepeatMode.Reverse), label = "g")
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color(0xFF020805)).pointerInput(Unit) { detectTapGestures { onWake() } }
    ) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFF0C4A34).copy(alpha = glow), Color.Transparent))))
        Column(
            Modifier.offset(x = (maxWidth - 420.dp) * x, y = (maxHeight - 260.dp) * y).width(420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ClockText(fontSize = 64, showDate = false)
            Spacer(Modifier.height(4.dp))
            Text(java.text.SimpleDateFormat("EEEE, d MMMM", java.util.Locale.US).format(java.util.Date()), color = TextSecondary, fontSize = 18.sp)
            Spacer(Modifier.height(18.dp))
            AmarLogo(Modifier.width(150.dp).alpha(0.7f))
            if (ch != null) Text(tr("Last: ", "শেষ: ") + ch.name, color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
        }
        CreditLine(Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 20.dp))
    }
}

@Composable
private fun UpdateDialog(vm: TvViewModel, name: String) {
    val first = remember { FocusRequester() }
    BackHandler { vm.updateDismissed = true }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { first.requestFocus() } }
    Box(Modifier.fillMaxSize().background(Color(0x99000000)), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF0E2018))
                .padding(28.dp),
        ) {
            Text(tr("Update available", "নতুন আপডেট এসেছে"), color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(name, color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                tr("A newer version of Amar Live TV is ready. Install now?", "Amar Live TV-এর নতুন সংস্করণ তৈরি। এখন ইনস্টল করবেন?"),
                color = TextSecondary, fontSize = 15.sp,
            )
            vm.updateMessage?.let { Spacer(Modifier.height(8.dp)); Text(it, color = Gold, fontSize = 14.sp) }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val p = vm.updateProgress
                TvButton(
                    if (p != null) tr("Downloading $p%", "ডাউনলোড $p%") else tr("⬇ Update now", "⬇ এখন আপডেট"),
                    Modifier.focusRequester(first), color = Accent,
                ) { vm.installUpdate() }
                TvButton(tr("Later", "পরে")) { vm.updateDismissed = true }
            }
        }
    }
}

@Composable
private fun Splash() {
    Box(
        Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFF0E3A27), Bg))),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AmarLogo(Modifier.width(360.dp))
            Spacer(Modifier.height(8.dp))
            Text("Bangla • India • Sports • News", fontSize = 16.sp, color = TextSecondary)
            Spacer(Modifier.height(36.dp))
            CircularProgressIndicator(color = Accent, strokeWidth = 3.dp, modifier = Modifier.size(40.dp))
            Spacer(Modifier.height(14.dp))
            Text(tr("Loading channels…", "চ্যানেল লোড হচ্ছে…"), color = TextSecondary, fontSize = 15.sp)
        }
        CreditLine(Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 20.dp))
    }
}

private fun statusText(vm: TvViewModel): String {
    val src = when (vm.source) {
        ChannelRepository.Source.REMOTE -> tr("Online", "অনলাইন")
        ChannelRepository.Source.CACHE -> tr("Offline copy", "সংরক্ষিত কপি")
        ChannelRepository.Source.BUILT_IN -> tr("Sample list", "নমুনা তালিকা")
    }
    val offlineCount = vm.channels.count { vm.isOffline(it) }
    val hidden = if (vm.hideOffline && offlineCount > 0) tr("  ·  $offlineCount offline hidden", "  ·  $offlineCount বন্ধ চ্যানেল লুকানো") else ""
    val progress = vm.checkProgress?.let { "  ·  $it" } ?: ""
    val epg = if (vm.epgLoading) tr("  ·  loading TV guide…", "  ·  টিভি গাইড লোড হচ্ছে…") else ""
    val err = vm.loadError?.let { "  ·  ⚠ $it" } ?: ""
    return tr("${vm.visibleChannels.size} channels", "${vm.visibleChannels.size}টি চ্যানেল") + "  ·  $src$hidden$progress$epg$err"
}

