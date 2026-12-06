package com.sobuz.livetv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sobuz.livetv.TvViewModel

private data class Preset(val title: String, val urls: String)

private val presets = listOf(
    Preset("Bangladesh + India (default)", com.sobuz.livetv.data.ChannelRepository.DEFAULT_PLAYLISTS),
    Preset("Bangladesh only", "https://iptv-org.github.io/iptv/countries/bd.m3u"),
    Preset("India only", "https://iptv-org.github.io/iptv/countries/in.m3u"),
    Preset("World Sports", "https://iptv-org.github.io/iptv/categories/sports.m3u"),
    Preset("World News", "https://iptv-org.github.io/iptv/categories/news.m3u"),
)

@Composable
fun SettingsScreen(vm: TvViewModel, onBack: () -> Unit) {
    var text by remember { mutableStateOf(vm.repo.playlistUrls) }
    val saveRequester = remember { FocusRequester() }
    BackHandler { onBack() }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { saveRequester.requestFocus() } }

    fun save(value: String) {
        vm.setPlaylist(value)
        onBack()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 56.dp, vertical = 32.dp)
    ) {
        Text("Settings", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        Spacer(Modifier.height(20.dp))
        Text("M3U / M3U8 playlist link", fontSize = 18.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold)
        Text(
            "Paste one or more links (separate several links with a space). The Bangladesh + India list is used by default.",
            fontSize = 14.sp, color = TextSecondary,
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp),
            singleLine = true,
            placeholder = { Text("http://example.com/playlist.m3u") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save(text) }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Accent,
                unfocusedBorderColor = TextSecondary,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                cursorColor = Accent,
            ),
        )
        Spacer(Modifier.height(16.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            FocusBox(onClick = { save(text) }, modifier = Modifier.focusRequester(saveRequester), focusedScale = 1.06f) {
                Text("✔  Save & Reload", Modifier.padding(horizontal = 20.dp, vertical = 12.dp), color = TextPrimary, fontSize = 17.sp)
            }
            FocusBox(onClick = { text = ""; save("") }, focusedScale = 1.06f) {
                Text("Use built-in sample list", Modifier.padding(horizontal = 20.dp, vertical = 12.dp), color = TextPrimary, fontSize = 17.sp)
            }
            FocusBox(onClick = onBack, focusedScale = 1.06f) {
                Text("Cancel", Modifier.padding(horizontal = 20.dp, vertical = 12.dp), color = TextPrimary, fontSize = 17.sp)
            }
        }

        Spacer(Modifier.height(28.dp))
        Text("Quick presets", fontSize = 18.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold)
        Text(
            "Public free-to-air playlists maintained by the iptv-org project. Pick one, then press Save & Reload.",
            fontSize = 14.sp, color = TextSecondary,
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            presets.forEach { p ->
                FocusBox(onClick = { text = p.urls }, focusedScale = 1.06f, selected = text.trim() == p.urls) {
                    Text(p.title, Modifier.padding(horizontal = 18.dp, vertical = 10.dp), color = TextPrimary, fontSize = 15.sp)
                }
            }
        }

        Spacer(Modifier.height(28.dp))
        Text("Status", fontSize = 18.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold)
        Text("Channels loaded: ${vm.channels.size}   ·   Source: ${vm.source.name.lowercase().replace('_', ' ')}",
            fontSize = 15.sp, color = TextSecondary)
        vm.loadError?.let { Text("Last problem: $it", fontSize = 15.sp, color = LiveRed) }

        Spacer(Modifier.height(28.dp))
        Text("Remote control", fontSize = 18.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold)
        listOf(
            "▲ / ▼  or  CH+ / CH−   →  next / previous channel",
            "◀  or  OK   →  channel list & categories over the video",
            "Phone: tap = channel list, tap right side = info, swipe up/down = change channel",
            "▶   →  stream info, video quality and audio track",
            "0–9   →  type a channel number to jump to it",
            "BACK   →  close panel; press twice to return to the channel grid",
        ).forEach { Text(it, fontSize = 15.sp, color = TextSecondary, modifier = Modifier.padding(vertical = 2.dp)) }
    }
}
