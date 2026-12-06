package com.sobuz.livetv.ui

import android.os.SystemClock
import android.view.KeyEvent as AndroidKeyEvent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.sobuz.livetv.TvViewModel
import com.sobuz.livetv.data.Category
import com.sobuz.livetv.data.Channel
import com.sobuz.livetv.player.PlayerController
import com.sobuz.livetv.player.TrackOption
import com.sobuz.livetv.player.StatusKind
import com.sobuz.livetv.data.Aspect
import com.sobuz.livetv.data.Quality
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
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
    val buffering by controller.buffering.collectAsState()
    val status by controller.status.collectAsState()
    val channel = vm.currentChannel
    val swipeThreshold = with(LocalDensity.current) { 70.dp.toPx() }

    // Play (debounced so holding UP/DOWN doesn't open every stream on the way)
    LaunchedEffect(vm.playIndex, vm.playList) {
        val ch = vm.currentChannel ?: return@LaunchedEffect
        showBanner = true
        delay(180)
        controller.play(ch)
        vm.rememberPlayed(ch)
        delay(4000)
        showBanner = false
    }

    // Stop when leaving the player; pause network use when the app goes to background
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        var stoppedInBackground = false
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_STOP -> { controller.stop(); stoppedInBackground = true }
                Lifecycle.Event.ON_START -> if (stoppedInBackground) {
                    stoppedInBackground = false
                    vm.currentChannel?.let { controller.play(it) }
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

    // Number keys: type 1..9999 then wait
    LaunchedEffect(digits) {
        if (digits.isNotEmpty()) {
            delay(1500)
            digits.toIntOrNull()?.let { vm.jumpToNumber(it) }
            digits = ""
        }
    }

    LaunchedEffect(status?.kind) {
        if (status?.kind == StatusKind.DEAD) showBanner = true
    }

    LaunchedEffect(overlay) {
        if (overlay == Overlay.NONE) {
            withFrameNanos { }
            runCatching { rootFocus.requestFocus() }
        }
    }

    BackHandler {
        if (overlay != Overlay.NONE) {
            overlay = Overlay.NONE
        } else {
            val now = SystemClock.uptimeMillis()
            if (now - lastBack < 2000) {
                vm.screen = com.sobuz.livetv.Screen.HOME
            } else {
                lastBack = now
                Toast.makeText(context, "Press BACK again to return to the channel list", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            // Touch (phones): tap left/centre = channel list, tap right third = info,
            // tap while a panel is open = close it, swipe up/down = next/previous channel.
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    overlay = when {
                        overlay != Overlay.NONE -> Overlay.NONE
                        pos.x > size.width * 0.66f -> Overlay.INFO
                        else -> Overlay.DRAWER
                    }
                }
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
                if (overlay != Overlay.NONE) {
                    // Channel +/- still work while a panel is open
                    if (e.type == KeyEventType.KeyDown) when (e.key) {
                        Key.ChannelUp -> { vm.step(+1); return@onPreviewKeyEvent true }
                        Key.ChannelDown -> { vm.step(-1); return@onPreviewKeyEvent true }
                        else -> Unit
                    }
                    return@onPreviewKeyEvent false
                }
                val code = e.nativeKeyEvent.keyCode
                val isDown = e.type == KeyEventType.KeyDown
                when (e.key) {
                    // ◀ ▶ (and ▲ ▼, CH-/CH+) change channel
                    Key.DirectionLeft, Key.DirectionDown, Key.ChannelDown, Key.PageDown -> { if (isDown) vm.step(-1); true }
                    Key.DirectionRight, Key.DirectionUp, Key.ChannelUp, Key.PageUp -> { if (isDown) vm.step(+1); true }
                    // OK = channel list; hold OK = info & quality.
                    // Panels open on key-UP so the release doesn't "click" an item inside them.
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (isDown) {
                            if (e.nativeKeyEvent.repeatCount > 0 && !okLong[0]) {
                                okLong[0] = true
                                overlay = Overlay.INFO
                            }
                        } else {
                            if (okLong[0]) okLong[0] = false else overlay = Overlay.DRAWER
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
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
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

        val st = status
        if (st?.kind == StatusKind.DEAD) {
            Column(
                Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xE6101820))
                    .padding(horizontal = 32.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("⚠", color = Gold, fontSize = 34.sp)
                Spacer(Modifier.height(6.dp))
                Text(st.text, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text("◀ ▶  change channel     OK  channel list", color = TextSecondary, fontSize = 15.sp)
            }
        } else if (buffering || st != null) {
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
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
            visible = (showBanner || digits.isNotEmpty()) && overlay == Overlay.NONE,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            ChannelBanner(channel, digits, vm.playIndex + 1, vm.playList.size, vm.neighbour(-1)?.name, vm.neighbour(+1)?.name, vm.isFavorite(channel))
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
            if (channel != null) InfoPanel(vm, controller, channel)
        }
    }
}

@Composable
private fun ChannelBanner(
    channel: Channel?, digits: String, position: Int, total: Int,
    prevName: String?, nextName: String?, favorite: Boolean,
) {
    Column(
        Modifier
            .padding(start = 32.dp, end = 32.dp, bottom = 30.dp)
            .widthIn(max = 980.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xF0101820), Color(0xE00B0F14))))
            .padding(horizontal = 24.dp, vertical = 14.dp),
    ) {
        if (digits.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Go to channel  ", color = TextSecondary, fontSize = 20.sp)
                Text(digits + "_", color = Accent, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            }
            return@Column
        }
        if (channel == null) return@Column
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("%03d".format(channel.number), color = Accent, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(16.dp))
            ChannelLogo(channel.name, channel.logo, 40.dp, Modifier.size(width = 64.dp, height = 44.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f, fill = false)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(channel.name, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (favorite) Text("  ★", color = Gold, fontSize = 20.sp)
                }
                Text("${channel.categoryLabel}   ·   $position / $total", color = TextSecondary, fontSize = 13.sp, maxLines = 1)
            }
            Spacer(Modifier.width(18.dp))
            Box(Modifier.size(9.dp).clip(CircleShape).background(LiveRed))
            Text(" LIVE", color = LiveRed, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(18.dp))
            ClockText(fontSize = 18)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("◀ " + (prevName ?: "–"), color = TextSecondary, fontSize = 13.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("OK list  ·  hold OK info", color = TextSecondary.copy(alpha = 0.7f), fontSize = 12.sp)
            Text((nextName ?: "–") + " ▶", color = TextSecondary, fontSize = 13.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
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
    val listWidth = if (small) 330.dp else 440.dp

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
            .background(Brush.horizontalGradient(listOf(Color(0xF20B0F14), Color(0xD90B0F14))))
            .padding(vertical = 24.dp, horizontal = 20.dp)
    ) {
        Column(Modifier.width(catWidth).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FocusBox(
                onClick = onInfo, focusedScale = 1.04f, contentAlignment = Alignment.CenterStart,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("ⓘ  Info & Quality", color = Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
            }
            Spacer(Modifier.height(4.dp))
            Text("CATEGORIES", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 6.dp, bottom = 6.dp))
            Category.entries.forEach { c ->
                FocusBox(
                    onClick = { cat = c },
                    onFocused = { cat = c },
                    selected = c == cat,
                    focusedScale = 1.04f,
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (c == cat) Modifier.focusRequester(catRequester) else Modifier),
                ) {
                    Text("${c.label}  (${vm.counts[c] ?: 0})", color = TextPrimary, fontSize = 16.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                }
            }
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.width(listWidth)) {
            Text("${cat.label.uppercase()}  ·  ${list.size}", color = TextSecondary, fontSize = 13.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp, bottom = 12.dp))
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            ) {
                itemsIndexed(list, key = { _, ch -> ch.key }) { _, ch ->
                    val playing = ch.key == current?.key
                    FocusBox(
                        onClick = { onPick(cat, ch) },
                        selected = playing,
                        focusedScale = 1.03f,
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (playing) Modifier.focusRequester(currentRequester) else Modifier),
                    ) { focused ->
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("%03d".format(ch.number), color = if (focused) Accent else TextSecondary,
                                fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(44.dp))
                            ChannelLogo(ch.name, ch.logo, 28.dp, Modifier.size(width = 46.dp, height = 32.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(ch.name, color = TextPrimary, fontSize = 17.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                                fontWeight = if (focused || playing) FontWeight.Bold else FontWeight.Normal)
                            if (ch.url in vm.favorites) Text("★ ", color = Gold, fontSize = 14.sp)
                            if (playing) Text("▶", color = LiveRed, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun InfoPanel(vm: TvViewModel, controller: PlayerController, channel: Channel) {
    val panelWidth = if (LocalConfiguration.current.screenWidthDp < 760) 340.dp else 440.dp
    val version by controller.tracksVersion.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); tick++ } }
    val stats = remember(version, tick) { controller.statsLines() }
    val video = remember(version) { controller.videoOptions() }
    val audio = remember(version) { controller.audioOptions() }
    val firstRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { firstRequester.requestFocus() } }

    Column(
        Modifier
            .width(panelWidth)
            .fillMaxHeight()
            .pointerInput(Unit) { detectTapGestures { } }
            .background(Brush.horizontalGradient(listOf(Color(0xD90B0F14), Color(0xF20B0F14))))
            .verticalScroll(rememberScrollState())
            .padding(28.dp),
    ) {
        Text("STREAM INFO", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text(channel.name, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("Channel %03d  ·  %s".format(channel.number, channel.categoryLabel), color = Accent, fontSize = 14.sp)
        if (channel.group.isNotBlank()) Text("Group: ${channel.group}", color = TextSecondary, fontSize = 13.sp)
        Spacer(Modifier.height(14.dp))
        stats.forEach { Text(it, color = TextPrimary, fontSize = 15.sp, modifier = Modifier.padding(vertical = 2.dp)) }

        Spacer(Modifier.height(18.dp))
        val fav = vm.isFavorite(channel)
        FocusBox(
            onClick = { vm.toggleFavorite(channel) },
            focusedScale = 1.03f, contentAlignment = Alignment.CenterStart,
            modifier = Modifier.fillMaxWidth().focusRequester(firstRequester),
        ) {
            Text(if (fav) "★  Remove from Favorites" else "☆  Add to Favorites",
                color = if (fav) Gold else TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp))
        }

        Spacer(Modifier.height(18.dp))
        Text("THIS STREAM", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        video.forEach { opt -> OptionRow(opt, Modifier) { controller.select(C.TRACK_TYPE_VIDEO, opt) } }
        if (audio.size > 1) {
            Spacer(Modifier.height(18.dp))
            Text("AUDIO", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            audio.forEach { opt -> OptionRow(opt, Modifier) { controller.select(C.TRACK_TYPE_AUDIO, opt) } }
        }

        Spacer(Modifier.height(18.dp))
        Text("QUALITY MODE (all channels)", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Quality.entries.forEach { q ->
                OptionChip(q.label.substringBefore(" ("), selected = vm.quality == q) {
                    vm.updateQuality(q); controller.applyQuality(q)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("SCREEN", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Aspect.entries.forEach { a ->
                OptionChip(a.label, selected = vm.aspect == a) { vm.updateAspect(a) }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("BACK to close", color = TextSecondary, fontSize = 12.sp)
    }
}

@Composable
private fun OptionRow(opt: TrackOption, modifier: Modifier, onClick: () -> Unit) {
    FocusBox(
        onClick = onClick,
        selected = opt.selected,
        focusedScale = 1.03f,
        contentAlignment = Alignment.CenterStart,
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(opt.label, color = TextPrimary, fontSize = 16.sp, modifier = Modifier.weight(1f))
            if (opt.selected) Text("✓", color = Accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}
