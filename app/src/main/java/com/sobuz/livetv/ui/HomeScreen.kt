package com.sobuz.livetv.ui

import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import android.app.Activity
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout

import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.border
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sobuz.livetv.Screen
import com.sobuz.livetv.TvViewModel
import com.sobuz.livetv.data.Category
import com.sobuz.livetv.data.ChannelRepository
import com.sobuz.livetv.data.nowAndNext
import com.sobuz.livetv.data.Channel
import com.sobuz.livetv.player.PlayerController
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth

@OptIn(UnstableApi::class)
@Composable
fun HomeScreen(vm: TvViewModel, controller: PlayerController) {
    val isTv = rememberIsTv()
    val context = LocalContext.current
    var lastBack by remember { mutableLongStateOf(0L) }
    BackHandler {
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
    if (isTv) {
        TvLiveHome(vm)
        return
    }

    val list = remember(vm.visibleChannels, vm.favorites, vm.recent, vm.homeCategory) { vm.channelsFor(vm.homeCategory) }
    val counts = vm.counts
    val gridState = rememberLazyListState()
    val tabRequester = remember { FocusRequester() }
    val lastRequester = remember { FocusRequester() }
    val lastIndex = remember(list, vm.lastPlayedUrl) { list.indexOfFirst { it.url == vm.lastPlayedUrl } }
    val now = remember(vm.epg) { System.currentTimeMillis() }

    // ---------- live preview of the focused channel ----------
    var previewTarget by remember { mutableStateOf<Channel?>(null) }
    var previewing by remember { mutableStateOf<Channel?>(null) }
    val previewOn = vm.previewEnabled && !vm.lite
    LaunchedEffect(previewTarget, previewOn) {
        val t = previewTarget
        if (previewing != null && previewing?.url != t?.url) { controller.stop(); previewing = null }
        if (t == null || !previewOn || vm.isLocked(t) || vm.isOffline(t)) return@LaunchedEffect
        delay(1300)
        controller.preview(t, vm.orderedStreams(t))
        previewing = t
    }
    DisposableEffect(Unit) {
        onDispose { if (vm.screen != Screen.PLAYER) controller.stop() }
    }

    LaunchedEffect(Unit) {
        if (lastIndex >= 0) {
            runCatching { gridState.scrollToItem(lastIndex) }
            withFrameNanos { }
            if (runCatching { lastRequester.requestFocus() }.isSuccess) return@LaunchedEffect
        }
        withFrameNanos { }
        runCatching { tabRequester.requestFocus() }
    }

    Box(
        Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { e ->
                if (e.key == Key.Search && e.type == KeyEventType.KeyUp) {
                    vm.voiceRequested = true
                    vm.screen = Screen.SEARCH
                    true
                } else false
            }
    ) {
        Row(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0D2A1D), Bg, Bg)))) {
        if (isTv) SideRail(vm)
        Column(
            Modifier
                .weight(1f)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // ---------- top bar ----------
            Row(verticalAlignment = Alignment.CenterVertically) {
                AmarLogo(Modifier.height(32.dp))
                Spacer(Modifier.weight(1f))
                ClockText(fontSize = 14, showDate = false)
                Spacer(Modifier.width(10.dp))
                PhoneChip(if (I18n.bangla) "EN" else "বাংলা") { vm.updateBangla(!I18n.bangla) }
                Spacer(Modifier.width(8.dp))
                PhoneIconChip(Icons.Filled.Refresh) { vm.reload() }
            }
            Spacer(Modifier.height(10.dp))
            // ---------- live hero: previews the focused channel (same preview as before) ----------
            val heroCh = previewing ?: previewTarget ?: list.firstOrNull()
            if (heroCh != null && vm.homeCategory == Category.ALL) {
                Box(
                    Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(18.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF1E4D3A), CardBg)))
                        .clickable { vm.open(vm.homeCategory, heroCh) },
                ) {
                    if (previewing != null && previewing?.url == heroCh.url) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    useController = false
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                                    isFocusable = false
                                    player = controller.player
                                }
                            },
                            onRelease = { it.player = null },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        ChannelLogo(heroCh.name, heroCh.logo, 70.dp, Modifier.align(Alignment.Center))
                    }
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color(0xE6000000))))
                    Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(LiveRed))
                            Text(" LIVE", color = LiveRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(heroCh.name, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Bold, color = Color.White)
                        vm.epg[heroCh.url]?.nowAndNext(now)?.first?.title?.let {
                            Text(it, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = TextSecondary)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            // ---------- category tabs ----------
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp, horizontal = 0.dp),
            ) {
                items(Category.entries, key = { it.name }) { cat ->
                    val sel = cat == vm.homeCategory
                    FocusBox(
                        onClick = { vm.homeCategory = cat },
                        onFocused = { vm.homeCategory = cat },
                        selected = sel,
                        focusedScale = 1.06f,
                        shape = RoundedCornerShape(24.dp),
                        modifier = if (sel) Modifier.focusRequester(tabRequester) else Modifier,
                    ) { focused ->
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (vm.pinSet && cat.name in vm.lockedCategories) {
                                Icon(Icons.Filled.Lock, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(
                                cat.title, fontSize = 14.sp,
                                fontWeight = if (sel || focused) FontWeight.Bold else FontWeight.Normal,
                                color = if (sel || focused) TextPrimary else TextSecondary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "${counts[cat] ?: 0}", fontSize = 12.sp, color = if (sel) Bg else TextSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) Accent else CardBg)
                                    .padding(horizontal = 7.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))

            // ---------- channel grid ----------
            if (list.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        when (vm.homeCategory) {
                            Category.FAVORITES -> tr(
                                "No favorites yet.\nWhile watching, hold OK → Add to Favorites.",
                                "এখনো কোনো প্রিয় চ্যানেল নেই।\nদেখার সময় OK চেপে ধরে রাখুন → প্রিয়তে যোগ করুন।",
                            )
                            Category.RECENT -> tr("Channels you watch will appear here.", "আপনি যে চ্যানেল দেখবেন সেগুলো এখানে আসবে।")
                            else -> tr(
                                "No channels here yet.\nCheck your internet or the playlist link in Settings.",
                                "এখানে এখনো কোনো চ্যানেল নেই।\nইন্টারনেট বা Settings-এর প্লেলিস্ট লিংক দেখুন।",
                            )
                        },
                        color = TextSecondary, textAlign = TextAlign.Center, fontSize = 18.sp, lineHeight = 28.sp,
                    )
                }
            } else {
                val isFav = vm.homeCategory == Category.FAVORITES
                LazyColumn(
                    state = gridState,
                    contentPadding = PaddingValues(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    itemsIndexed(list, key = { _, ch -> ch.key }) { index, ch ->
                        val nowTitle = vm.epg[ch.url]?.nowAndNext(now)?.first?.title
                        FocusBox(
                            onClick = { vm.open(vm.homeCategory, ch) },
                            onFocused = { previewTarget = ch },
                            focusedScale = 1f,
                            shape = RoundedCornerShape(14.dp),
                            modifier = (if (index == lastIndex) Modifier.focusRequester(lastRequester) else Modifier).fillMaxWidth(),
                        ) { _ ->
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (isFav) {
                                    Text("%d".format(index + 1), color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                        modifier = Modifier.width(34.dp))
                                }
                                Box(
                                    Modifier.width(92.dp).height(60.dp).clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF0B1F15)),
                                    contentAlignment = Alignment.Center,
                                ) { ChannelLogo(ch.name, ch.logo, size = 44.dp) }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(ch.name, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Spacer(Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (ch.name.contains("HD", true)) ChannelBadge("HD")
                                        if (nowTitle != null) { Spacer(Modifier.width(6.dp)); ChannelBadge("EPG") }
                                    }
                                    Text(nowTitle ?: ch.group.ifBlank { " " }, color = TextSecondary, fontSize = 12.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (vm.isOffline(ch)) Text(tr("offline", "অফলাইন"), color = LiveRed, fontSize = 11.sp)
                                if (ch.url in vm.favorites) {
                                    Icon(Icons.Filled.Star, contentDescription = null, tint = Gold, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
            if (!isTv) PhoneBottomBar(vm)
        }
        }

        val upd = vm.update
        if (upd != null && !vm.updateDismissed) UpdateDialog(vm, upd.name)
    }
}

/** True on a real Android TV / box, decided by the device at run time (not by which APK was installed). */
@Composable
private fun rememberIsTv(): Boolean {
    val ctx = LocalContext.current
    return remember(ctx) {
        val mode = (ctx.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager)?.currentModeType
        mode == Configuration.UI_MODE_TYPE_TELEVISION || ctx.packageManager.hasSystemFeature("android.software.leanback")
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
                .background(CardBg)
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
                    if (p != null) tr("Downloading $p%", "ডাউনলোড $p%") else tr(" Update now", " এখন আপডেট"),
                    Modifier.focusRequester(first), color = Accent,
                ) { vm.installUpdate() }
                TvButton(tr("Later", "পরে")) { vm.updateDismissed = true }
            }
        }
    }
}

@Composable
private fun Splash() {
    // Fades in softly, then the spinner keeps the loading state visible.
    val reveal = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, androidx.compose.animation.core.tween(800)) }
    Box(
        Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFF0E3A27), Bg))),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.alpha(reveal.value)) {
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
    val err = vm.loadError?.let { "  ·  $it" } ?: ""
    return tr("${vm.visibleChannels.size} channels", "${vm.visibleChannels.size}টি চ্যানেল") + "  ·  $src$hidden$progress$epg$err"
}

/** Compact button for phone top bar. */
@Composable
private fun PhoneChip(label: String, onClick: () -> Unit) {
    FocusBox(onClick = onClick, focusedScale = 1.04f) {
        Text(label, Modifier.padding(horizontal = 12.dp, vertical = 6.dp), color = TextPrimary, fontSize = 13.sp)
    }
}

/** Phone navigation bar at the bottom: Home, Guide, Search, Favorites, Settings. */
@Composable
private fun PhoneBottomBar(vm: TvViewModel) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0x66000000))
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        PhoneNavItem(Icons.Filled.Home, tr("Home", "হোম"), Modifier.weight(1f), true) { vm.screen = Screen.HOME }
        PhoneNavItem(Icons.Filled.List, tr("Guide", "গাইড"), Modifier.weight(1f), false) { vm.screen = Screen.GUIDE }
        PhoneNavItem(Icons.Filled.Search, tr("Search", "খুঁজুন"), Modifier.weight(1f), false) { vm.screen = Screen.SEARCH }
        PhoneNavItem(Icons.Filled.Star, tr("Favorites", "প্রিয়"), Modifier.weight(1f), false) { vm.homeCategory = Category.FAVORITES }
        PhoneNavItem(Icons.Filled.Settings, tr("Settings", "সেটিংস"), Modifier.weight(1f), false) { vm.screen = Screen.SETTINGS }
    }
}

@Composable
private fun PhoneNavItem(icon: ImageVector, label: String, modifier: Modifier, selected: Boolean, onClick: () -> Unit) {
    FocusBox(onClick = onClick, focusedScale = 1.04f, selected = selected, shape = RoundedCornerShape(14.dp), modifier = modifier) {
        Column(Modifier.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = if (selected) Accent else TextSecondary, modifier = Modifier.size(22.dp))
            Text(label, fontSize = 11.sp, color = if (selected) TextPrimary else TextSecondary)
        }
    }
}

/** Side navigation rail (Home, Guide, Search, Favorites, Settings) for phone and TV. */
@Composable
private fun SideRail(vm: TvViewModel) {
    Column(
        Modifier
            .fillMaxHeight()
            .padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 4.dp)
            .width(72.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0x66000000))
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RailItem(Icons.Filled.Home, tr("Home", "হোম"), true) { vm.screen = Screen.HOME }
        RailItem(Icons.Filled.List, tr("Guide", "গাইড"), false) { vm.screen = Screen.GUIDE }
        RailItem(Icons.Filled.Search, tr("Search", "খুঁজুন"), false) { vm.screen = Screen.SEARCH }
        RailItem(Icons.Filled.Star, tr("Favorites", "প্রিয়"), false) { vm.homeCategory = Category.FAVORITES }
        RailItem(Icons.Filled.Settings, tr("Settings", "সেটিংস"), false) { vm.screen = Screen.SETTINGS }
    }
}

@Composable
private fun RailItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    FocusBox(onClick = onClick, focusedScale = 1.08f, selected = selected, shape = RoundedCornerShape(16.dp)) {
        Column(
            Modifier.width(60.dp).padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, contentDescription = null, tint = if (selected) Accent else TextSecondary, modifier = Modifier.size(24.dp))
            Text(label, fontSize = 10.sp, maxLines = 1, color = if (selected) TextPrimary else TextSecondary)
        }
    }
}

/** TV home: dark side menu, search bar, then rows of channels by category (yellow headings). */
@Composable
private fun TvHome(vm: TvViewModel) {
    val rowCats = listOf(
        Category.ALL, Category.SPORTS, Category.NEWS, Category.MOVIES, Category.SERIES, Category.ENTERTAINMENT,
        Category.DRAMA_BD, Category.BANGLADESHI, Category.INDIAN, Category.DRAMA_IN, Category.DRAMA_PK,
    )
    val rows = remember(vm.visibleChannels, vm.favorites, vm.recent) {
        rowCats.map { it to vm.channelsFor(it).take(15) }.filter { it.second.isNotEmpty() }
    }
    Row(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0D2A1D), Bg)))) {
        TvSideMenu(vm)
        Column(Modifier.weight(1f).fillMaxSize().padding(start = 24.dp, end = 32.dp, top = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FocusBox(
                    onClick = { vm.screen = Screen.SEARCH },
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f),
                ) { _ ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)) {
                        Text(tr("Search channels", "চ্যানেল খুঁজুন"), color = TextSecondary, fontSize = 15.sp)
                    }
                }
                Spacer(Modifier.width(12.dp))
                PhoneChip(if (I18n.bangla) "EN" else "বাংলা") { vm.updateBangla(!I18n.bangla) }
                Spacer(Modifier.width(8.dp))
                PhoneIconChip(Icons.Filled.Refresh) { vm.reload() }
            }
            Spacer(Modifier.height(14.dp))
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(rows, key = { it.first.name }) { (cat, list) ->
                    TvRowSection(
                        title = if (cat == Category.ALL) tr("Latest channel", "সর্বশেষ চ্যানেল") else cat.title,
                        list = list,
                        onOpen = { ch -> vm.open(cat, ch) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TvSideMenu(vm: TvViewModel) {
    Column(
        Modifier
            .width(200.dp)
            .fillMaxHeight()
            .background(Color(0xFF0D2A1D))
            .border(1.dp, CardEdge, RoundedCornerShape(topEnd = 0.dp, bottomEnd = 0.dp))
            .verticalScroll(rememberScrollState())
            .padding(start = 14.dp, end = 12.dp, top = 24.dp, bottom = 18.dp),
    ) {
        AmarLogo(Modifier.height(44.dp).padding(start = 6.dp))
        Spacer(Modifier.height(24.dp))
        Text(
            tr("MENU", "মেনু"), fontSize = 11.sp, color = TextSecondary,
            letterSpacing = 1.5.sp, modifier = Modifier.padding(start = 10.dp, bottom = 8.dp),
        )
        TvMenuItem(Icons.Filled.Home, tr("Home", "হোম"), true) { vm.screen = Screen.HOME; vm.homeCategory = Category.ALL }
        TvMenuItem(Icons.Filled.Star, tr("Favorites", "প্রিয়"), false) { vm.screen = Screen.HOME; vm.homeCategory = Category.FAVORITES }
        TvMenuItem(Icons.Filled.Movie, tr("Movies", "মুভি"), false) { vm.screen = Screen.HOME; vm.homeCategory = Category.MOVIES }
        TvMenuItem(Icons.Filled.LiveTv, tr("TV Series", "টিভি সিরিজ"), false) { vm.screen = Screen.HOME; vm.homeCategory = Category.SERIES }
        TvMenuItem(Icons.Filled.List, tr("Guide", "গাইড"), false) { vm.screen = Screen.GUIDE }
        TvMenuItem(Icons.Filled.Search, tr("Search", "খুঁজুন"), false) { vm.screen = Screen.SEARCH }
        TvMenuItem(Icons.Filled.Settings, tr("Settings", "সেটিংস"), false) { vm.screen = Screen.SETTINGS }
        Spacer(Modifier.height(20.dp))
        Text(
            "Amar Live TV  ·  v${com.sobuz.livetv.BuildConfig.VERSION_NAME}",
            fontSize = 11.sp, color = TextSecondary.copy(alpha = 0.7f), modifier = Modifier.padding(start = 10.dp),
        )
    }
}

/** Plain menu row (no card): accent bar + icon + label; focus shows a soft green highlight. */
@Composable
private fun TvMenuItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val tint = if (selected || focused) Accent else TextSecondary
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    focused -> Accent.copy(alpha = 0.20f)
                    selected -> Color.White.copy(alpha = 0.06f)
                    else -> Color.Transparent
                }
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(3.dp).height(20.dp).clip(RoundedCornerShape(2.dp))
                .background(if (selected) Accent else Color.Transparent),
        )
        Spacer(Modifier.width(10.dp))
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            label, fontSize = 15.sp, maxLines = 1, softWrap = false,
            overflow = TextOverflow.Ellipsis,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected || focused) TextPrimary else TextSecondary,
        )
    }
}

@Composable
private fun TvRowSection(title: String, list: List<Channel>, onOpen: (Channel) -> Unit) {
    Column {
        Text(title.uppercase(), color = Accent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(end = 8.dp)) {
            items(list, key = { it.key }) { ch ->
                FocusBox(
                    onClick = { onOpen(ch) },
                    focusedScale = 1.06f,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.width(190.dp),
                ) { focused ->
                    Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(16f / 10f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White)
                                .padding(12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            ChannelLogo(ch.name, ch.logo, 40.dp, Modifier.fillMaxSize())
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            ch.name, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (focused) Accent else TextPrimary, textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}


/** Chip with an icon only (refresh, etc.). */
@Composable
private fun PhoneIconChip(icon: ImageVector, onClick: () -> Unit) {
    FocusBox(onClick = onClick, focusedScale = 1.06f, shape = RoundedCornerShape(50.dp)) {
        Icon(icon, contentDescription = null, tint = TextPrimary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp).size(20.dp))
    }
}

@Composable
private fun ChannelBadge(text: String) {
    Text(
        text, color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.border(1.dp, CardEdge, RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

/**
 * TV home as a Live TV screen: side menu, category rail, channel list, and a "Now playing" panel
 * for the focused channel. Uses only our own categories, logos and EPG (no brand art).
 */
@Composable
private fun TvLiveHome(vm: TvViewModel) {
    val cats = remember(vm.counts) {
        listOf(Category.ALL, Category.FAVORITES, Category.SPORTS, Category.NEWS, Category.MOVIES, Category.SERIES,
            Category.ENTERTAINMENT, Category.BANGLADESHI, Category.INDIAN, Category.DRAMA_BD, Category.DRAMA_IN,
            Category.DRAMA_PK).filter { it == Category.ALL || it == Category.FAVORITES || (vm.counts[it] ?: 0) > 0 }
    }
    val list = remember(vm.homeCategory, vm.visibleChannels, vm.favorites, vm.recent) { vm.channelsFor(vm.homeCategory) }
    var focused by remember { mutableStateOf<Channel?>(null) }
    val shown = focused?.takeIf { it in list } ?: list.firstOrNull()
    // Now/next titles computed once per list (not per row per recomposition)
    val titles = remember(list, vm.epg) { list.associateWith { vm.programmesFor(it).nowAndNext().first?.title } }

    Row(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0D2A1D), Bg)))) {
        TvSideMenu(vm)

        // Category rail
        Column(
            Modifier.width(210.dp).fillMaxHeight().padding(start = 16.dp, end = 8.dp, top = 22.dp),
        ) {
            Text(tr("Categories", "ক্যাটাগরি"), color = TextSecondary, fontSize = 12.sp, letterSpacing = 1.2.sp,
                modifier = Modifier.padding(start = 6.dp, bottom = 10.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(cats, key = { it.name }) { cat ->
                    val selected = vm.homeCategory == cat
                    FocusBox(
                        onClick = { vm.homeCategory = cat; focused = null },
                        selected = selected,
                        focusedScale = 1f,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) { focusedNow ->
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (cat == Category.ALL) tr("All channels", "সব চ্যানেল") else cat.title,
                                color = if (selected || focusedNow) TextPrimary else TextSecondary,
                                fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.weight(1f),
                            )
                            Text("${if (cat == Category.FAVORITES) vm.favorites.size else (vm.counts[cat] ?: 0)}",
                                color = TextSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Channel list
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 12.dp, end = 12.dp, top = 22.dp)) {
            Text(
                (if (vm.homeCategory == Category.ALL) tr("All channels", "সব চ্যানেল") else vm.homeCategory.title) +
                    "  ·  ${list.size}",
                color = Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 6.dp, bottom = 10.dp),
            )
            if (list.isEmpty()) {
                Text(tr("No channels in this category yet.", "এই ক্যাটাগরিতে এখনো কিছু নেই।"), color = TextSecondary, fontSize = 14.sp,
                    modifier = Modifier.padding(start = 6.dp))
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(list, key = { it.key }) { ch ->
                    val nowTitle = titles[ch]
                    FocusBox(
                        onClick = { vm.open(vm.homeCategory, ch) },
                        onFocused = { focused = ch },
                        focusedScale = 1f,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) { _ ->
                        Row(
                            Modifier.fillMaxWidth().height(96.dp).padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // Logo tile on a dark square, like the reference
                            Box(
                                Modifier.width(132.dp).fillMaxHeight().clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF0B1F15)),
                                contentAlignment = Alignment.Center,
                            ) { ChannelLogo(ch.name, ch.logo, size = 64.dp) }
                            Spacer(Modifier.width(18.dp))
                            Column(Modifier.weight(1f)) {
                                Text(ch.name, color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(6.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (ch.name.contains("4K", true)) ChannelBadge("4K")
                                    if (ch.name.contains("HD", true)) { Spacer(Modifier.width(6.dp)); ChannelBadge("HD") }
                                    if (nowTitle != null) { Spacer(Modifier.width(6.dp)); ChannelBadge("EPG") }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(nowTitle ?: ch.group.ifBlank { " " }, color = TextSecondary, fontSize = 13.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (ch.url in vm.favorites) {
                                Icon(Icons.Filled.Star, contentDescription = null, tint = Gold, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }

        // Now playing panel
        Column(
            Modifier.width(360.dp).fillMaxHeight().padding(start = 8.dp, end = 28.dp, top = 22.dp, bottom = 22.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth()) {
                ClockText(fontSize = 16)
                Spacer(Modifier.width(12.dp))
                FocusBox(onClick = { vm.screen = Screen.SEARCH }, shape = RoundedCornerShape(20.dp)) { _ ->
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Icon(Icons.Filled.Search, contentDescription = tr("Search", "খুঁজুন"), tint = TextPrimary,
                            modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            if (shown != null) {
                val now = remember(shown) { System.currentTimeMillis() }
                val (cur, next) = vm.programmesFor(shown).nowAndNext()
                Box(
                    Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(18.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF1E4D3A), Color(0xFF0B1F15)))),
                    contentAlignment = Alignment.Center,
                ) {
                    ChannelLogo(shown.name, shown.logo, size = 150.dp)
                }
                Spacer(Modifier.height(18.dp))
                Text(tr("Now Playing", "এখন চলছে"), color = TextSecondary, fontSize = 13.sp)
                Text(cur?.title ?: shown.name, color = TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!cur?.desc.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(cur!!.desc!!, color = TextSecondary, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                } else {
                    Spacer(Modifier.height(6.dp))
                    Text(shown.name, color = TextSecondary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (cur != null) {
                    val total = (cur.stop - cur.start).coerceAtLeast(1L)
                    val frac = ((now - cur.start).toFloat() / total).coerceIn(0f, 1f)
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(TrackBg)) {
                        Box(Modifier.fillMaxWidth(frac).height(4.dp).background(Accent))
                    }
                    Spacer(Modifier.height(6.dp))
                    val fmt = remember { java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()) }
                    Text("${fmt.format(java.util.Date(cur.start))} – ${fmt.format(java.util.Date(cur.stop))}",
                        color = TextSecondary, fontSize = 12.sp)
                }
                if (next != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(tr("Next: ", "এরপর: ") + next.title, color = TextSecondary, fontSize = 13.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TvButton(tr("Watch", "দেখুন"), color = Accent, icon = Icons.Filled.PlayArrow) { vm.open(vm.homeCategory, shown) }
                    Spacer(Modifier.width(10.dp))
                    FocusBox(onClick = { vm.toggleFavorite(shown) }, shape = RoundedCornerShape(20.dp)) { _ ->
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Star, contentDescription = null,
                                tint = if (vm.isFavorite(shown)) Gold else TextSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
