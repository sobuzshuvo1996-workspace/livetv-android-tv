package com.sobuz.livetv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sobuz.livetv.Screen
import com.sobuz.livetv.TvViewModel
import com.sobuz.livetv.data.Category

/** Show or hide channels one by one, grouped by category. Hidden channels never appear on Home. */
@Composable
fun ChannelManagerScreen(vm: TvViewModel) {
    BackHandler { vm.screen = Screen.SETTINGS }

    val groups = listOf(
        Category.ALL, Category.BANGLADESHI, Category.INDIAN, Category.SPORTS,
        Category.NEWS, Category.MOVIES, Category.SERIES, Category.DRAMA_BD, Category.DRAMA_IN, Category.DRAMA_PK, Category.ENTERTAINMENT,
    )
    var group by remember { mutableStateOf(Category.ALL) }
    val list = remember(vm.channels, group) {
        vm.channels.filter { group == Category.ALL || group in it.categories }
    }
    val hiddenHere = list.count { it.url in vm.hidden }

    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .padding(horizontal = 40.dp, vertical = 22.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TvButton(tr(" Settings", " সেটিংস")) { vm.screen = Screen.SETTINGS }
            Spacer(Modifier.width(18.dp))
            Column {
                Text(tr("Show / hide channels", "চ্যানেল দেখা / লুকানো"), fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Text(
                    tr("Press OK on a channel to hide or show it. $hiddenHere hidden in this group.",
                        "চ্যানেলে OK চাপুন — লুকাবে বা দেখাবে। এই গ্রুপে $hiddenHere টি লুকানো।"),
                    fontSize = 14.sp, color = TextSecondary,
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            groups.forEach { g ->
                OptionChip(tr(g.label, g.bn), selected = g == group) { group = g }
            }
        }
        Spacer(Modifier.height(12.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
            items(list, key = { it.key }) { ch ->
                val isHidden = ch.url in vm.hidden
                FocusBox(
                    onClick = { if (isHidden) vm.unhideChannel(ch) else vm.hideChannel(ch) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    focusedScale = 1.01f,
                ) { _ ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${ch.number}", color = TextSecondary, fontSize = 14.sp, modifier = Modifier.width(56.dp))
                        ChannelLogo(name = ch.name, logo = ch.logo, size = 36.dp)
                        Spacer(Modifier.width(14.dp))
                        Text(
                            ch.name,
                            color = if (isHidden) TextSecondary else TextPrimary,
                            fontSize = 17.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            if (isHidden) tr(" Hidden", " লুকানো") else tr(" Shown", " দেখাবে"),
                            color = if (isHidden) TextSecondary else Accent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}
