package com.sobuz.livetv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sobuz.livetv.Screen
import com.sobuz.livetv.TvViewModel
import com.sobuz.livetv.data.Channel
import com.sobuz.livetv.data.Programme
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val SLOT_MIN = 30          // time-header step
private const val SPAN_MIN = 180         // three hours on screen
private const val MIN_MS = 60_000L
private const val DP_PER_MIN = 2.5f
private val CHANNEL_W = 150.dp
private val ROW_H = 60.dp
private val SPAN_W: Dp = (SPAN_MIN * DP_PER_MIN).dp

private fun floorToSlot(t: Long): Long = t - (t % (SLOT_MIN * MIN_MS))

/** Full TV guide: channels down the side, three hours across, programme blocks you can select. */
@Composable
fun GuideScreen(vm: TvViewModel) {
    BackHandler { vm.screen = Screen.HOME }

    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(30_000) } }
    var start by remember { mutableStateOf(floorToSlot(now)) }
    val end = start + SPAN_MIN * MIN_MS
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val channels = vm.visibleChannels

    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .padding(horizontal = 30.dp, vertical = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TvButton(tr("← Home", "← হোম")) { vm.screen = Screen.HOME }
            Spacer(Modifier.width(12.dp))
            TvButton("◀ 1h") { start -= 60 * MIN_MS }
            Spacer(Modifier.width(8.dp))
            TvButton(tr("Now", "এখন")) { start = floorToSlot(now) }
            Spacer(Modifier.width(8.dp))
            TvButton("1h ▶") { start += 60 * MIN_MS }
            Spacer(Modifier.width(16.dp))
            Text(
                tr("TV guide", "টিভি গাইড"),
                fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary,
            )
        }
        Spacer(Modifier.height(12.dp))

        when {
            !vm.epgEnabled -> Note(tr("TV guide is off. Turn it on in Settings → Guide.",
                "টিভি গাইড বন্ধ। সেটিংস → গাইড থেকে চালু করুন।"))
            vm.epgLoading && vm.epg.isEmpty() -> Note(tr("Loading guide…", "গাইড লোড হচ্ছে…"))
            channels.isEmpty() -> Note(tr("No channels to show.", "দেখানোর মতো চ্যানেল নেই।"))
            else -> {
                // Time header
                Row(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.width(CHANNEL_W + 6.dp))
                    for (i in 0 until SPAN_MIN / SLOT_MIN) {
                        Box(Modifier.width((SLOT_MIN * DP_PER_MIN).dp).height(26.dp)) {
                            Text(
                                timeFmt.format(Date(start + i * SLOT_MIN * MIN_MS)),
                                fontSize = 14.sp, color = TextSecondary,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxSize()) {
                    items(channels, key = { it.url }) { ch ->
                        GuideRow(
                            ch = ch,
                            progs = vm.programmesFor(ch),
                            start = start,
                            end = end,
                            now = now,
                            onOpen = { vm.openList(channels, ch) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideRow(ch: Channel, progs: List<Programme>, start: Long, end: Long, now: Long, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(ROW_H), verticalAlignment = Alignment.CenterVertically) {
        FocusBox(
            onClick = onOpen,
            modifier = Modifier.width(CHANNEL_W).fillMaxHeight().padding(end = 6.dp),
            shape = RoundedCornerShape(8.dp),
        ) { _ ->
            Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ChannelLogo(ch.name, ch.logo, size = 28.dp)
                Spacer(Modifier.width(8.dp))
                Text(ch.name, fontSize = 13.sp, color = TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(Modifier.width(SPAN_W).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(Color(0x14FFFFFF))) {
            if (progs.isEmpty()) {
                Text(tr("No guide data", "গাইড নেই"), fontSize = 12.sp, color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 10.dp).align(Alignment.CenterStart))
            }
            progs.filter { it.stop > start && it.start < end }.forEach { p ->
                val s = maxOf(p.start, start)
                val e = minOf(p.stop, end)
                val x = ((s - start) / MIN_MS.toFloat() * DP_PER_MIN).dp
                val w = ((e - s) / MIN_MS.toFloat() * DP_PER_MIN).dp
                FocusBox(
                    onClick = onOpen,
                    modifier = Modifier.offset(x = x).width(w).fillMaxHeight().padding(2.dp),
                    shape = RoundedCornerShape(6.dp),
                ) { _ ->
                    Column(Modifier.padding(horizontal = 6.dp)) {
                        Text(p.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (now in start until end) {
                val nx = ((now - start) / MIN_MS.toFloat() * DP_PER_MIN).dp
                Box(Modifier.offset(x = nx).width(2.dp).fillMaxHeight().background(Color(0xFFFFC233)))
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, fontSize = 16.sp, color = TextSecondary, modifier = Modifier.padding(top = 30.dp))
}
