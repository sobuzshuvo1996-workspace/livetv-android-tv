package com.sobuz.livetv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sobuz.livetv.TvViewModel

/** "Your programme is starting" card with a one-press "Watch now". */
@Composable
fun ReminderPopup(vm: TvViewModel, r: TvViewModel.Reminder) {
    val first = remember { FocusRequester() }
    BackHandler { vm.activeReminder = null }
    LaunchedEffect(r) { withFrameNanos { }; runCatching { first.requestFocus() } }
    Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.TopEnd) {
        Column(
            Modifier.widthIn(max = 460.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xF20E2018)).padding(22.dp),
        ) {
            Text(tr("🔔 Starting now", "🔔 এখনই শুরু হচ্ছে"), color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(r.title, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(r.channelName + "  ·  " + timeText(r.start), color = TextSecondary, fontSize = 14.sp)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvButton(tr("▶ Watch now", "▶ এখন দেখুন"), Modifier.focusRequester(first), color = Accent) { vm.watchReminder(r) }
                TvButton(tr("Dismiss", "বাদ দিন")) { vm.activeReminder = null }
            }
        }
    }
}
