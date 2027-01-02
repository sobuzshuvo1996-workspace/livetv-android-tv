package com.sobuz.livetv.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.foundation.clickable
import android.app.Activity
import android.os.SystemClock
import android.view.KeyEvent as AndroidKeyEvent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.sobuz.livetv.R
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.sobuz.livetv.Screen
import com.sobuz.livetv.TvViewModel
import com.sobuz.livetv.data.Aspect
import com.sobuz.livetv.data.Category
import com.sobuz.livetv.data.Channel
import com.sobuz.livetv.data.Programme
import com.sobuz.livetv.data.Quality
import com.sobuz.livetv.data.nowAndNext
import com.sobuz.livetv.player.PlayerController
import com.sobuz.livetv.player.StatusKind
import com.sobuz.livetv.player.TrackOption
import kotlinx.coroutines.delay

private enum class Overlay { NONE, DRAWER, INFO }

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(vm: TvViewModel, controller: PlayerController) {
    val context = LocalContext.current
    var overlay by remember { mutableStateOf(Overlay.NONE) }
    var showBanner by remember { mutableStateOf(true) }
    var digits by remember { mutableStateOf("") }
    var lastBack by remember { mutableLongStateOf(0L) }
    val rootFocus = remember { FocusRequester() }
    val okLong = remember { booleanArrayOf(false) }
    var lastInput by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    var askStillWatching by remember { mutableStateOf(false) }
    val buffering by controller.buffering.collectAsState()
    val status by controller.status.collectAsState()
    val paused by controller.paused.collectAsState()
    val readyCount by controller.readyCount.collectAsState()
    val channel = vm.currentChannel
    val locked = channel != null && vm.isLocked(channel)
    val swipeThreshold = with(LocalDensity.current) { 70.dp.toPx() }

    // ---------- play the selected channel (debounced so holding ◀ ▶ doesn't open every stream) ----------
    LaunchedEffect(vm.playIndex, vm.playList, locked) {
        val ch = vm.currentChannel ?: return@LaunchedEffect
        showBanner = true
        if (locked) { controller.stop(); return@LaunchedEffect }
        delay(180)
        controller.play(ch, vm.orderedStreams(ch))
        vm.rememberPlayed(ch)
        delay(3000)
        controller.warmUp(listOfNotNull(vm.neighbour(+1), vm.neighbour(-1)))
        delay(2000)
        showBanner = false
    }

    var zap by remember { mutableStateOf(false) }
    val firstZap = remember { booleanArrayOf(true) }
    LaunchedEffect(vm.playIndex, vm.playList) {
        val p = controller.player
        if (firstZap[0]) {
            firstZap[0] = false
            if (p.playbackState == androidx.media3.common.Player.STATE_READY) return@LaunchedEffect // continuing from the preview
        }
        zap = true
        var waited = 0
        delay(300)
        while (waited < 2500 && p.playbackState != androidx.media3.common.Player.STATE_READY) { delay(100); waited += 100 }
        zap = false
    }

    // A channel started → reset the auto-skip counter
    LaunchedEffect(readyCount) { vm.autoSkipCount = 0 }

    // Dead channel → show the banner, and auto-skip in the last direction
    LaunchedEffect(status?.kind) {
        if (status?.kind == StatusKind.DEAD) {
            showBanner = true
            if (vm.autoSkip && vm.autoSkipCount < 15 && overlay == Overlay.NONE) {
                delay(2500)
                vm.autoSkipCount++
                vm.step(vm.lastDirection)
            }
        }
    }

    // Sleep timer
    LaunchedEffect(vm.sleepAt) {
        val at = vm.sleepAt ?: return@LaunchedEffect
        val warnAt = at - 60_000
        if (warnAt > System.currentTimeMillis()) {
            delay(warnAt - System.currentTimeMillis())
            Toast.makeText(context, tr("Sleep timer: stopping in 1 minute", "স্লিপ টাইমার: ১ মিনিট পর বন্ধ হবে"), Toast.LENGTH_LONG).show()
        }
        delay((at - System.currentTimeMillis()).coerceAtLeast(0))
        vm.sleepAt = null
        controller.stop()
        (context as? Activity)?.finish()
    }

    // Stop when leaving the player; stop network use in the background
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        var stoppedInBackground = false
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_STOP -> { controller.stop(); stoppedInBackground = true }
                Lifecycle.Event.ON_START -> if (stoppedInBackground) {
                    stoppedInBackground = false
                    vm.currentChannel?.let { if (!vm.isLocked(it)) controller.play(it, vm.orderedStreams(it)) }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(obs)
            controller.stop()
        }
    }

    // "Are you still watching?" after N hours without any button press
    LaunchedEffect(lastInput, vm.stillWatchingHours) {
        askStillWatching = false
        val h = vm.stillWatchingHours
        if (h <= 0) return@LaunchedEffect
        delay(h * 3600_000L)
        askStillWatching = true
        delay(60_000)
        controller.stop()
        (context as? Activity)?.finish()
    }

    // Number keys: type 1..9999 then wait
    LaunchedEffect(digits) {
        if (digits.isNotEmpty()) {
            delay(1500)
            digits.toIntOrNull()?.let { vm.jumpToNumber(it) }
            digits = ""
        }
    }

    LaunchedEffect(overlay, locked) {
        if (overlay == Overlay.NONE && !locked) {
            withFrameNanos { }
            runCatching { rootFocus.requestFocus() }
        }
    }

    BackHandler(enabled = !locked) {
        if (overlay != Overlay.NONE) {
            overlay = Overlay.NONE
        } else {
            val now = SystemClock.uptimeMillis()
            if (now - lastBack < 2000) {
                vm.screen = Screen.HOME
            } else {
                lastBack = now
                Toast.makeText(context, tr("Press BACK again for the channel list", "চ্যানেল তালিকায় যেতে আবার BACK চাপুন"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            // Touch (phones): tap = channel list, tap right third = info, swipe up/down = change channel
            .pointerInput(Unit) {
                detectTapGestures(
                    // Double tap = play / pause (no more waiting for the menu to close)
                    onDoubleTap = {
                        lastInput = SystemClock.uptimeMillis()
                        if (overlay == Overlay.NONE) controller.togglePause()
                    },
                    onTap = { pos ->
                        lastInput = SystemClock.uptimeMillis()
                        overlay = when {
                            overlay != Overlay.NONE -> Overlay.NONE
                            pos.x > size.width * 0.66f -> Overlay.INFO
                            else -> Overlay.DRAWER
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        if (overlay == Overlay.NONE) {
                            if (total < -swipeThreshold) vm.step(+1)
                            else if (total > swipeThreshold) vm.step(-1)
                        }
                    },
                    onVerticalDrag = { change, dy -> change.consume(); total += dy },
                )
            }
            .onPreviewKeyEvent { e ->
                val isDown = e.type == KeyEventType.KeyDown
                if (isDown) lastInput = SystemClock.uptimeMillis()
                if (askStillWatching) {
                    if (!isDown) lastInput = SystemClock.uptimeMillis()
                    return@onPreviewKeyEvent true
                }
                // Media keys work everywhere
                when (e.key) {
                    Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause -> { if (isDown) controller.togglePause(); return@onPreviewKeyEvent true }
                    Key.MediaRewind -> { if (isDown) controller.seekBy(-15_000); return@onPreviewKeyEvent true }
                    Key.MediaFastForward -> { if (isDown) controller.seekBy(15_000); return@onPreviewKeyEvent true }
                    Key.ChannelUp -> { if (isDown) vm.step(+1); return@onPreviewKeyEvent true }
                    Key.ChannelDown -> { if (isDown) vm.step(-1); return@onPreviewKeyEvent true }
                    else -> Unit
                }
                if (overlay != Overlay.NONE || locked) return@onPreviewKeyEvent false
                val code = e.nativeKeyEvent.keyCode
                when (e.key) {
                    // ◀ ▶ (and ▲ ▼) change channel
                    Key.DirectionLeft, Key.DirectionDown, Key.PageDown -> { if (isDown) vm.step(-1); true }
                    Key.DirectionRight, Key.DirectionUp, Key.PageUp -> { if (isDown) vm.step(+1); true }
                    // OK = channel list; hold OK = info & options (opened on key-UP so the release doesn't click inside)
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (isDown) {
                            if (e.nativeKeyEvent.repeatCount > 0 && !okLong[0]) {
                                okLong[0] = true
                                overlay = Overlay.INFO
                            }
                        } else {
                            if (okLong[0]) okLong[0] = false
                            else if (paused) controller.togglePause()
                            else overlay = Overlay.DRAWER
                        }
                        true
                    }
                    Key.Guide -> { if (!isDown) overlay = Overlay.DRAWER; true }
                    Key.Menu, Key.Info -> { if (!isDown) overlay = Overlay.INFO; true }
                    else -> if (code in AndroidKeyEvent.KEYCODE_0..AndroidKeyEvent.KEYCODE_9) {
                        if (isDown && digits.length < 4) {
                            digits += (code - AndroidKeyEvent.KEYCODE_0).toString()
                            showBanner = true
                        }
                        true
                    } else false
                }
            }
            .focusRequester(rootFocus)
            .focusable()
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    keepScreenOn = true
                    isFocusable = false
                    isFocusableInTouchMode = false
                    player = controller.player
                }
            },
            update = { view ->
                view.resizeMode = when (vm.aspect) {
                    Aspect.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    Aspect.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                    Aspect.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                }
            },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )

        // Smooth "zap": dip to black while the next channel starts, so the old frame never freezes on screen
        AnimatedVisibility(visible = zap, enter = fadeIn(tween(90)), exit = fadeOut(tween(450))) {
            Box(Modifier.fillMaxSize().background(Color.Black))
        }

        if (vm.inPip) return@Box  // picture-in-picture: video only

        // App logo watermark (bottom-right), hidden while the channel banner or a panel is on screen
        val bannerShown = (showBanner || digits.isNotEmpty() || paused) && overlay == Overlay.NONE && !locked
        AnimatedVisibility(
            visible = vm.watermark && !bannerShown && overlay == Overlay.NONE && !locked,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 22.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.amar_tv_logo),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.width(if (LocalConfiguration.current.screenWidthDp < 760) 96.dp else 140.dp).alpha(0.55f),
            )
        }

        val st = status
        when {
            locked -> Unit
            st?.kind == StatusKind.DEAD -> CenterCard {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = Gold, modifier = Modifier.size(34.dp))
                Spacer(Modifier.height(6.dp))
                Text(tr(st.text, "এই চ্যানেলটি এখন চালু নেই"), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(
                    if (vm.autoSkip) tr("Skipping to the next channel…", "পরের চ্যানেলে যাচ্ছে…")
                    else tr("   change channel     OK  channel list", "   চ্যানেল বদল     OK  চ্যানেল তালিকা"),
                    color = TextSecondary, fontSize = 15.sp,
                )
            }
            paused -> CenterCard {
                Text("", color = Color.White, fontSize = 34.sp)
                Text(tr("Paused", "থামানো আছে"), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Text(tr("OK /  resume  ·  hold OK for live controls", "OK /  চালু  ·  লাইভ কন্ট্রোলের জন্য OK চেপে ধরুন"),
                    color = TextSecondary, fontSize = 14.sp)
            }
            buffering || st != null -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Accent, strokeWidth = 4.dp, modifier = Modifier.size(52.dp))
                st?.let {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        it.text, color = Color.White, fontSize = 15.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.6f))
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = (showBanner || digits.isNotEmpty() || paused) && overlay == Overlay.NONE && !locked,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            ChannelBanner(vm, controller, channel, digits, paused)
        }

        // Phones: top bar with back button, channel name and LIVE badge (auto-hides with the banner)
        val phoneUi = LocalConfiguration.current.screenWidthDp < 600
        AnimatedVisibility(
            visible = phoneUi && (showBanner || paused) && overlay == Overlay.NONE && !locked,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.8f), Color.Transparent)))
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                        .clickable { vm.screen = Screen.HOME },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp)) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        channel?.name ?: "", color = Color.White, fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(channel?.primaryCategory?.title ?: "", color = TextSecondary, fontSize = 12.sp, maxLines = 1)
                }
                Box(Modifier.clip(RoundedCornerShape(6.dp)).background(LiveRed).padding(horizontal = 6.dp, vertical = 2.dp)) {
                    Text("LIVE", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        AnimatedVisibility(
            visible = overlay == Overlay.DRAWER,
            enter = slideInHorizontally { -it } + fadeIn(),
            exit = slideOutHorizontally { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.CenterStart),
        ) {
            ChannelDrawer(vm, onInfo = { overlay = Overlay.INFO }) { cat, ch ->
                vm.open(cat, ch)
                overlay = Overlay.NONE
            }
        }

        AnimatedVisibility(
            visible = overlay == Overlay.INFO,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            if (channel != null) InfoPanel(vm, controller, channel) { overlay = Overlay.NONE }
        }

        if (askStillWatching) {
            var secs by remember { mutableIntStateOf(60) }
            LaunchedEffect(Unit) { while (secs > 0) { delay(1000); secs-- } }
            Box(Modifier.fillMaxSize().background(Color(0xB3000000)), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.clip(RoundedCornerShape(20.dp)).background(CardBg).padding(30.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(tr("Are you still watching?", "আপনি কি এখনো দেখছেন?"), color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(tr("Press any button to keep watching. Stopping in $secs s to save data.",
                        "দেখতে থাকলে যেকোনো বাটন চাপুন। ডাটা বাঁচাতে $secs সেকেন্ড পর বন্ধ হবে।"), color = TextSecondary, fontSize = 15.sp)
                }
            }
        }

        if (locked && channel != null) {
            PinDialog(
                title = tr("Locked channel", "লক করা চ্যানেল"),
                subtitle = channel.name,
                onSubmit = { if (vm.checkPin(it)) null else tr("Wrong PIN", "ভুল পিন") },
                onCancel = { vm.screen = Screen.HOME },
            )
        }
    }
}

@Composable
private fun CenterCard(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xE60B1C13))
                .padding(horizontal = 32.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { content() }
    }
}

private fun mmss(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

@OptIn(UnstableApi::class)
@Composable
private fun ChannelBanner(vm: TvViewModel, controller: PlayerController, channel: Channel?, digits: String, paused: Boolean) {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); tick++ } }
    val behind = remember(tick) { controller.behindLiveMs() }
    val (now, next) = remember(channel, vm.epg, tick / 30) { vm.programmesFor(channel).nowAndNext() }
    val prevName = vm.neighbour(-1)?.name
    val nextName = vm.neighbour(+1)?.name
    val fmt = remember { java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()) }

    // Bottom overlay on a soft fade, laid out like the reference: info left, controls centred, actions right.
    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xF005110B))))
            .padding(start = 48.dp, end = 48.dp, top = 120.dp, bottom = 34.dp),
    ) {
        if (digits.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Go to channel  ", "চ্যানেল নম্বর  "), color = TextSecondary, fontSize = 20.sp)
                Text(digits + "_", color = Accent, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            }
            return@Column
        }
        if (channel == null) return@Column
        val numText = if (vm.playCategory == Category.FAVORITES) "%d".format(vm.playIndex + 1) else "%03d".format(channel.number)

        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LiveChip(behind)
                    Spacer(Modifier.width(10.dp))
                    Text(numText, color = TextSecondary, fontSize = 13.sp)
                }
                Spacer(Modifier.height(10.dp))
                Text(channel.name, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(now?.title ?: channel.categoryText(), color = Color.White.copy(alpha = 0.88f), fontSize = 16.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (now != null) {
                    Text("${fmt.format(java.util.Date(now.start))} – ${fmt.format(java.util.Date(now.stop))}",
                        color = TextSecondary, fontSize = 13.sp, maxLines = 1)
                }
            }
            ClockText(fontSize = 18)
        }
        if (next != null) {
            Spacer(Modifier.height(4.dp))
            Text(tr("Next: ", "এরপর: ") + next.title, color = TextSecondary, fontSize = 13.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(18.dp))
        // Remote keys do the real work; these show what each key does and the current state.
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(prevName?.let { "◀ $it" } ?: "", color = TextSecondary, fontSize = 12.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ControlIcon(Icons.Filled.SkipPrevious, tr("Previous", "আগের"))
                Spacer(Modifier.width(14.dp))
                ControlIcon(if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    if (paused) tr("Play", "চালান") else tr("Pause", "থামান"), big = true)
                Spacer(Modifier.width(14.dp))
                ControlIcon(Icons.Filled.SkipNext, tr("Next", "পরের"))
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                ControlIcon(Icons.Filled.Subtitles, tr("Subtitles", "সাবটাইটেল"))
                Spacer(Modifier.width(10.dp))
                ControlIcon(Icons.Filled.Star, tr("Favourite", "ফেভারিট"), tint = if (vm.isFavorite(channel)) Gold else Color.White)
                Spacer(Modifier.width(10.dp))
                ControlIcon(Icons.Filled.Settings, tr("Options", "অপশন"))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Text(nextName?.let { "$it ▶" } ?: "", color = TextSecondary, fontSize = 12.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(tr("OK list  ·  hold OK options", "OK তালিকা  ·  OK চেপে ধরুন: অপশন"),
                color = TextSecondary.copy(alpha = 0.7f), fontSize = 12.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun LiveChip(behind: Long) {
    if (behind > 3000) {
        Text("−" + mmss(behind), color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFF3A3000)).padding(horizontal = 8.dp, vertical = 3.dp))
    } else {
        Text("LIVE", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(LiveRed).padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

@Composable
private fun ControlIcon(icon: ImageVector, label: String, big: Boolean = false, tint: Color = Color.White) {
    val size = if (big) 52.dp else 42.dp
    Box(
        Modifier.size(size).clip(CircleShape).background(Color(0xFF17352A)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(if (big) 28.dp else 22.dp))
    }
}

@Composable
private fun EpgLine(now: Programme?, next: Programme?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (now != null) {
            val total = (now.stop - now.start).coerceAtLeast(1)
            val progress = ((System.currentTimeMillis() - now.start).toFloat() / total).coerceIn(0f, 1f)
            Text(tr("NOW ", "এখন "), color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(now.title, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.width(80.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF244232))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(Accent))
            }
            Spacer(Modifier.width(16.dp))
        }
        if (next != null) {
            Text(tr("NEXT ", "পরে ") + timeText(next.start) + "  ", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(next.title, color = TextSecondary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false))
        }
    }
}

@Composable
private fun ChannelDrawer(vm: TvViewModel, onInfo: () -> Unit, onPick: (Category, Channel) -> Unit) {
    var cat by remember { mutableStateOf(vm.playCategory) }
    val list = remember(cat, vm.visibleChannels, vm.favorites, vm.recent) { vm.channelsFor(cat) }
    val listState = rememberLazyListState()
    val current = vm.currentChannel
    val currentRequester = remember { FocusRequester() }
    val catRequester = remember { FocusRequester() }
    val small = LocalConfiguration.current.screenWidthDp < 760
    val catWidth = if (small) 170.dp else 210.dp
    val listWidth = if (small) 330.dp else 460.dp
    val now = remember { System.currentTimeMillis() }

    LaunchedEffect(Unit) {
        val idx = list.indexOfFirst { it.key == current?.key }
        if (idx >= 0) {
            listState.scrollToItem((idx - 3).coerceAtLeast(0))
            withFrameNanos { }
            if (runCatching { currentRequester.requestFocus() }.isSuccess) return@LaunchedEffect
        }
        withFrameNanos { }
        runCatching { catRequester.requestFocus() }
    }

    Row(
        Modifier
            .fillMaxHeight()
            .pointerInput(Unit) { detectTapGestures { } }
            .background(Brush.horizontalGradient(listOf(Color(0xF205110B), Color(0xD905110B))))
            .padding(vertical = 24.dp, horizontal = 20.dp)
    ) {
        Column(Modifier.width(catWidth).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FocusBox(onClick = onInfo, focusedScale = 1.04f, contentAlignment = Alignment.CenterStart, modifier = Modifier.fillMaxWidth()) {
                Text(tr("ⓘ  Options", "ⓘ  অপশন"), color = Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
            }
            Spacer(Modifier.height(4.dp))
            Text(tr("CATEGORIES", "ক্যাটাগরি"), color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 6.dp, bottom = 6.dp))
            Category.entries.forEach { c ->
                FocusBox(
                    onClick = { cat = c },
                    onFocused = { cat = c },
                    selected = c == cat,
                    focusedScale = 1.04f,
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier.fillMaxWidth().then(if (c == cat) Modifier.focusRequester(catRequester) else Modifier),
                ) {
                    Text("${c.title}  (${vm.counts[c] ?: 0})", color = TextPrimary, fontSize = 16.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                }
            }
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.width(listWidth)) {
            Text("${cat.title.uppercase()}  ·  ${list.size}", color = TextSecondary, fontSize = 13.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp, bottom = 12.dp))
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            ) {
                itemsIndexed(list, key = { _, ch -> ch.key }) { i, ch ->
                    val playing = ch.key == current?.key
                    val nowTitle = vm.epg[ch.url]?.nowAndNext(now)?.first?.title
                    FocusBox(
                        onClick = { onPick(cat, ch) },
                        selected = playing,
                        focusedScale = 1.03f,
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier.fillMaxWidth().then(if (playing) Modifier.focusRequester(currentRequester) else Modifier),
                    ) { focused ->
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (cat == Category.FAVORITES) "${i + 1}" else "%03d".format(ch.number),
                                color = if (focused) Accent else TextSecondary,
                                fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(46.dp))
                            ChannelLogo(ch.name, ch.logo, 28.dp, Modifier.size(width = 46.dp, height = 32.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(ch.name, color = TextPrimary, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    fontWeight = if (focused || playing) FontWeight.Bold else FontWeight.Normal)
                                if (nowTitle != null) Text(nowTitle, color = TextSecondary, fontSize = 12.sp, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                            }
                            if (vm.isLocked(ch)) Icon(Icons.Filled.Lock, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
                            if (ch.url in vm.favorites) Icon(Icons.Filled.Star, contentDescription = null, tint = Gold, modifier = Modifier.size(16.dp))
                            if (playing) Text(" ", color = LiveRed, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Spacer(Modifier.height(18.dp))
    Text(text, color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun ActionRow(label: String, modifier: Modifier = Modifier, color: Color = TextPrimary, onClick: () -> Unit) {
    FocusBox(onClick = onClick, focusedScale = 1.03f, contentAlignment = Alignment.CenterStart,
        modifier = modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, color = color, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp))
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun InfoPanel(vm: TvViewModel, controller: PlayerController, channel: Channel, close: () -> Unit) {
    val version by controller.tracksVersion.collectAsState()
    val paused by controller.paused.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); tick++ } }
    val stats = remember(version, tick) { controller.statsLines() }
    val video = remember(version) { controller.videoOptions() }
    val audio = remember(version) { controller.audioOptions() }
    val (now, next) = remember(channel, vm.epg) { vm.programmesFor(channel).nowAndNext() }
    val firstRequester = remember { FocusRequester() }
    var askPin by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { firstRequester.requestFocus() } }
    val panelWidth = if (LocalConfiguration.current.screenWidthDp < 760) 360.dp else 460.dp

    Column(
        Modifier
            .width(panelWidth)
            .fillMaxHeight()
            .pointerInput(Unit) { detectTapGestures { } }
            .background(Brush.horizontalGradient(listOf(Color(0xD905110B), Color(0xF205110B))))
            .verticalScroll(rememberScrollState())
            .padding(26.dp),
    ) {
        Text(channel.name, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(tr("Channel", "চ্যানেল") + " %03d  ·  %s".format(channel.number, channel.categoryText()), color = Accent, fontSize = 14.sp)
        if (now != null) {
            Spacer(Modifier.height(10.dp))
            Text(tr("NOW  ", "এখন  ") + timeText(now.start) + " – " + timeText(now.stop), color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(now.title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            now.desc?.let { Text(it, color = TextSecondary, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis) }
        }
        val upcoming = remember(channel, vm.epg) {
            val t = System.currentTimeMillis()
            vm.programmesFor(channel).filter { it.start > t }.take(5)
        }
        if (upcoming.isNotEmpty()) {
            SectionTitle(tr("COMING UP  ·   = remind me", "পরবর্তী অনুষ্ঠান  ·   = মনে করিয়ে দিন"))
            upcoming.forEach { p ->
                val on = vm.hasReminder(channel, p)
                FocusBox(
                    onClick = { vm.toggleReminder(channel, p) },
                    selected = on, focusedScale = 1.03f, contentAlignment = Alignment.CenterStart,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(timeText(p.start), color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(74.dp))
                        Text(p.title, color = TextPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Icon(if (on) Icons.Filled.Notifications else Icons.Filled.NotificationsOff, contentDescription = null, tint = if (on) Accent else TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        SectionTitle(tr("LIVE", "লাইভ"))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TvButton(if (paused) tr(" Play", " চালু") else tr(" Pause", " থামান"), Modifier.focusRequester(firstRequester)) { controller.togglePause() }
            TvButton("⏪ 15s") { controller.seekBy(-15_000) }
            TvButton("⏩ 15s") { controller.seekBy(15_000) }
            TvButton(tr("● Live", "● লাইভ"), color = LiveRed) { controller.goLive() }
        }

        SectionTitle(tr("CHANNEL", "চ্যানেল"))
        val fav = vm.isFavorite(channel)
        ActionRow(if (fav) tr("  Remove from Favorites", "  প্রিয় থেকে সরান") else tr("  Add to Favorites", "  প্রিয়তে যোগ করুন"),
            color = if (fav) Gold else TextPrimary) { vm.toggleFavorite(channel) }
        if (fav) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvButton(tr(" Move up", " উপরে")) { vm.moveFavorite(channel, -1) }
                TvButton(tr(" Move down", " নিচে")) { vm.moveFavorite(channel, +1) }
                Text("${vm.favoritePosition(channel)}", color = Gold, fontSize = 16.sp, modifier = Modifier.align(Alignment.CenterVertically))
            }
        }
        val chLocked = channel.url in vm.lockedChannels
        ActionRow(if (chLocked) tr("  Unlock this channel", "  চ্যানেল আনলক করুন") else tr("  Lock this channel (PIN)", "  চ্যানেল লক করুন (পিন)")) {
            if (!vm.pinSet) askPin = true else vm.toggleLockChannel(channel)
        }
        ActionRow(tr("  Hide this channel", "  চ্যানেলটি লুকান")) {
            vm.hideChannel(channel)
            close()
            vm.step(vm.lastDirection)
        }

        SectionTitle(tr("SLEEP TIMER", "স্লিপ টাইমার"))
        val left = vm.sleepAt?.let { ((it - System.currentTimeMillis()) / 60_000).coerceAtLeast(0) }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OptionChip(tr("Off", "বন্ধ"), selected = vm.sleepAt == null) { vm.sleepAt = null }
            listOf(30, 60, 90, 120).forEach { m ->
                OptionChip(tr("$m min", "$m মি."), selected = false) { vm.sleepAt = System.currentTimeMillis() + m * 60_000L }
            }
        }
        if (left != null) Text(tr("Stops in $left min", "$left মিনিট পর বন্ধ হবে"), color = Gold, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))

        SectionTitle(tr("STREAM", "স্ট্রিম"))
        stats.forEach { Text(it, color = TextPrimary, fontSize = 14.sp, modifier = Modifier.padding(vertical = 1.dp)) }
        Spacer(Modifier.height(8.dp))
        video.forEach { opt -> OptionRow(opt) { controller.select(C.TRACK_TYPE_VIDEO, opt) } }
        if (audio.size > 1) {
            SectionTitle(tr("AUDIO", "অডিও"))
            audio.forEach { opt -> OptionRow(opt) { controller.select(C.TRACK_TYPE_AUDIO, opt) } }
        }

        SectionTitle(tr("QUALITY MODE (all channels)", "কোয়ালিটি মোড (সব চ্যানেল)"))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Quality.entries.forEach { q ->
                OptionChip(q.title.substringBefore(" ("), selected = vm.quality == q) { vm.updateQuality(q); controller.applyQuality(q) }
            }
        }
        SectionTitle(tr("SCREEN", "স্ক্রিন"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Aspect.entries.forEach { a -> OptionChip(a.title, selected = vm.aspect == a) { vm.updateAspect(a) } }
        }
        Spacer(Modifier.height(16.dp))
        Text(tr("BACK to close", "বন্ধ করতে BACK"), color = TextSecondary, fontSize = 12.sp)
    }

    if (askPin) {
        PinDialog(
            title = tr("Create a 4-digit PIN", "৪ সংখ্যার পিন তৈরি করুন"),
            subtitle = tr("Needed to open locked channels", "লক করা চ্যানেল খুলতে লাগবে"),
            onSubmit = { vm.setPin(it); vm.unlocked = true; vm.toggleLockChannel(channel); askPin = false; null },
            onCancel = { askPin = false },
        )
    }
}

@Composable
private fun OptionRow(opt: TrackOption, onClick: () -> Unit) {
    FocusBox(
        onClick = onClick,
        selected = opt.selected,
        focusedScale = 1.03f,
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(opt.label, color = TextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
            if (opt.selected) Icon(Icons.Filled.Check, contentDescription = null, tint = Accent, modifier = Modifier.size(18.dp))
        }
    }
}
