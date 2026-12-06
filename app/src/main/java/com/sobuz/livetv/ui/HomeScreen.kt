package com.sobuz.livetv.ui

import android.app.Activity
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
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
import com.sobuz.livetv.data.YouTubeLive
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth

@Composable
fun HomeScreen(vm: TvViewModel) {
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

    val list = remember(vm.visibleChannels, vm.favorites, vm.recent, vm.homeCategory) { vm.channelsFor(vm.homeCategory) }
    val counts = vm.counts
    val gridState = rememberLazyGridState()
    val tabRequester = remember { FocusRequester() }
    val lastRequester = remember { FocusRequester() }
    val lastIndex = remember(list, vm.lastPlayedUrl) { list.indexOfFirst { it.url == vm.lastPlayedUrl } }
    val now = remember(vm.epg) { System.currentTimeMillis() }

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
        Column(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF0D2A1D), Bg, Bg)))
                .padding(horizontal = 40.dp, vertical = 22.dp)
        ) {
            // ---------- top bar ----------
            Row(verticalAlignment = Alignment.CenterVertically) {
                AmarLogo(Modifier.height(44.dp))
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("Live TV", "লাইভ টিভি"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Text(statusText(vm), fontSize = 13.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                ClockText(fontSize = 18, showDate = true)
                Spacer(Modifier.width(16.dp))
                TvButton(tr("🔍 Search", "🔍 খুঁজুন")) { vm.screen = Screen.SEARCH }
                Spacer(Modifier.width(10.dp))
                TvButton(if (I18n.bangla) "EN" else "বাংলা") { vm.updateBangla(!I18n.bangla) }
                Spacer(Modifier.width(10.dp))
                TvButton(tr("⟳ Refresh", "⟳ রিফ্রেশ")) { vm.reload() }
                Spacer(Modifier.width(10.dp))
                TvButton(tr("⚙ Settings", "⚙ সেটিংস")) { vm.screen = Screen.SETTINGS }
            }
            Spacer(Modifier.height(14.dp))

            // ---------- category tabs ----------
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 8.dp, horizontal = 6.dp),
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
                        Row(Modifier.padding(horizontal = 18.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (vm.pinSet && cat.name in vm.lockedCategories) Text("🔒 ", fontSize = 13.sp)
                            Text(
                                cat.title, fontSize = 16.sp,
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
            if (vm.homeCategory == Category.YOUTUBE) {
                YouTubeGrid(vm)
            } else if (list.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        when (vm.homeCategory) {
                            Category.FAVORITES -> tr(
                                "No favorites yet.\nWhile watching, hold OK → ★ Add to Favorites.",
                                "এখনো কোনো প্রিয় চ্যানেল নেই।\nদেখার সময় OK চেপে ধরে রাখুন → ★ প্রিয়তে যোগ করুন।",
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
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 170.dp),
                    state = gridState,
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(list, key = { _, ch -> ch.key }) { index, ch ->
                        val nowTitle = vm.epg[ch.url]?.nowAndNext(now)?.first?.title
                        ChannelCard(
                            ch,
                            favorite = ch.url in vm.favorites,
                            offline = vm.isOffline(ch),
                            locked = vm.pinSet && (ch.url in vm.lockedChannels || ch.categories.any { it.name in vm.lockedCategories }),
                            numberText = if (isFav) "★%d".format(index + 1) else null,
                            nowTitle = nowTitle,
                            modifier = if (index == lastIndex) Modifier.focusRequester(lastRequester) else Modifier,
                            onClick = { vm.open(vm.homeCategory, ch) },
                        )
                    }
                }
            }
        }

        val upd = vm.update
        if (upd != null && !vm.updateDismissed) UpdateDialog(vm, upd.name)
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
        CreditLine(Modifier.align(Alignment.BottomCenter).padding(bottom = 30.dp))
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

@Composable
private fun YouTubeGrid(vm: TvViewModel) {
    val context = LocalContext.current
    Column {
        Text(
            tr("Official live streams from the channels' own YouTube pages — opens in the YouTube app.",
                "চ্যানেলগুলোর নিজস্ব YouTube-এর অফিসিয়াল লাইভ — YouTube অ্যাপে খুলবে।"),
            color = TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 12.dp, bottom = 4.dp),
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 170.dp),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(YouTubeLive.channels.size) { i ->
                val ch = YouTubeLive.channels[i]
                val opening = vm.ytOpening == ch.name
                FocusBox(onClick = { vm.openYouTube(context, ch) }, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f)) { focused ->
                    Column(
                        Modifier.fillMaxSize().padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        ChannelLogo(ch.name, null, 46.dp, Modifier.fillMaxWidth().height(52.dp))
                        Spacer(Modifier.height(6.dp))
                        Text(tr(ch.name, ch.bn), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium, color = TextPrimary)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (opening) CircularProgressIndicator(color = Accent, strokeWidth = 2.dp, modifier = Modifier.size(12.dp))
                            else Text("▶", color = LiveRed, fontSize = 11.sp)
                            Text(if (opening) tr("  opening…", "  খুলছে…") else "  YouTube Live", fontSize = 11.sp,
                                color = if (focused) Accent else TextSecondary)
                        }
                    }
                }
            }
        }
    }
}
