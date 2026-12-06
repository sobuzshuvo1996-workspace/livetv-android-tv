package com.sobuz.livetv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sobuz.livetv.TvViewModel
import com.sobuz.livetv.data.Category
import com.sobuz.livetv.data.Channel
import com.sobuz.livetv.data.ChannelRepository

@Composable
fun HomeScreen(vm: TvViewModel, onOpenSettings: () -> Unit) {
    val list = remember(vm.channels, vm.homeCategory) { vm.channelsFor(vm.homeCategory) }
    val gridState = rememberLazyGridState()
    val tabRequester = remember { FocusRequester() }
    val lastRequester = remember { FocusRequester() }
    val lastIndex = remember(list, vm.lastPlayedUrl) { list.indexOfFirst { it.url == vm.lastPlayedUrl } }

    // Initial focus: the last watched channel if visible, otherwise the category tabs.
    LaunchedEffect(vm.loading) {
        if (vm.loading) return@LaunchedEffect
        if (lastIndex >= 0) {
            runCatching { gridState.scrollToItem(lastIndex) }
            withFrameNanos { }
            if (runCatching { lastRequester.requestFocus() }.isSuccess) return@LaunchedEffect
        }
        withFrameNanos { }
        runCatching { tabRequester.requestFocus() }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .padding(horizontal = 48.dp, vertical = 24.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(LiveRed))
            Spacer(Modifier.width(10.dp))
            Text("AMAR LIVE TV", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = TextPrimary)
            Spacer(Modifier.width(20.dp))
            Text(statusText(vm), fontSize = 14.sp, color = TextSecondary, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            FocusBox(onClick = { vm.reload() }, focusedScale = 1.06f) {
                Text("⟳  Refresh", Modifier.padding(horizontal = 18.dp, vertical = 10.dp), color = TextPrimary, fontSize = 16.sp)
            }
            Spacer(Modifier.width(14.dp))
            FocusBox(onClick = onOpenSettings, focusedScale = 1.06f) {
                Text("⚙  Settings", Modifier.padding(horizontal = 18.dp, vertical = 10.dp), color = TextPrimary, fontSize = 16.sp)
            }
        }
        Spacer(Modifier.height(18.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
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
                    Text(
                        "${cat.label}  ${vm.countFor(cat)}",
                        Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
                        fontSize = 17.sp,
                        fontWeight = if (sel || focused) FontWeight.Bold else FontWeight.Normal,
                        color = if (sel || focused) TextPrimary else TextSecondary,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        when {
            vm.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Accent)
                    Spacer(Modifier.height(12.dp))
                    Text("Loading channels…", color = TextSecondary)
                }
            }
            list.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No channels in this category.\nAdd a playlist link in Settings.",
                    color = TextSecondary, textAlign = TextAlign.Center, fontSize = 18.sp)
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 170.dp),
                state = gridState,
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(list, key = { _, ch -> ch.key }) { index, ch ->
                    ChannelCard(
                        ch,
                        modifier = if (index == lastIndex) Modifier.focusRequester(lastRequester) else Modifier,
                        onClick = { vm.open(vm.homeCategory, ch) },
                    )
                }
            }
        }
    }
}

private fun statusText(vm: TvViewModel): String {
    val src = when (vm.source) {
        ChannelRepository.Source.REMOTE -> "Online playlist"
        ChannelRepository.Source.CACHE -> "Saved copy (offline)"
        ChannelRepository.Source.BUILT_IN -> "Built-in sample list"
    }
    val err = vm.loadError?.let { "  ·  ⚠ $it" } ?: ""
    return "${vm.channels.size} channels  ·  $src$err"
}

@Composable
private fun ChannelCard(ch: Channel, modifier: Modifier, onClick: () -> Unit) {
    FocusBox(onClick = onClick, modifier = modifier.fillMaxWidth().aspectRatio(16f / 10f)) { focused ->
        Column(
            Modifier.fillMaxSize().padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            ChannelLogo(ch.name, ch.logo, 52.dp, Modifier.fillMaxWidth().height(60.dp))
            Spacer(Modifier.height(8.dp))
            Text(
                ch.name,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
                color = TextPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                "%03d  ·  %s".format(ch.number, ch.primaryCategory.label),
                fontSize = 11.sp, color = if (focused) Accent else TextSecondary, maxLines = 1,
            )
        }
    }
}
