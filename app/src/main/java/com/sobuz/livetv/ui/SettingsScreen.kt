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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sobuz.livetv.Screen
import com.sobuz.livetv.TvViewModel
import com.sobuz.livetv.data.Aspect
import com.sobuz.livetv.data.Prefs
import com.sobuz.livetv.data.Quality

private data class Preset(val title: String, val urls: String)

private val presets = listOf(
    Preset("Bangladesh + India (default)", Prefs.DEFAULT_PLAYLISTS),
    Preset("Bangladesh only", "https://iptv-org.github.io/iptv/countries/bd.m3u"),
    Preset("India only", "https://iptv-org.github.io/iptv/countries/in.m3u"),
    Preset("World Sports", "https://iptv-org.github.io/iptv/categories/sports.m3u"),
    Preset("World News", "https://iptv-org.github.io/iptv/categories/news.m3u"),
)

@Composable
private fun Section(title: String, hint: String? = null) {
    Spacer(Modifier.height(26.dp))
    Text(title, fontSize = 19.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold)
    if (hint != null) Text(hint, fontSize = 14.sp, color = TextSecondary)
    Spacer(Modifier.height(10.dp))
}

@Composable
fun SettingsScreen(vm: TvViewModel, onApplyQuality: (Quality) -> Unit) {
    val back = { vm.screen = Screen.HOME }
    var text by remember { mutableStateOf(vm.playlistUrls) }
    val firstRequester = remember { FocusRequester() }
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
    }
    BackHandler { back() }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { firstRequester.requestFocus() } }

    fun save(value: String) {
        vm.setPlaylist(value)
        back()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 48.dp, vertical = 28.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Settings", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(1f))
            TvButton("← Back", Modifier.focusRequester(firstRequester)) { back() }
        }

        Section("Video quality", "Auto adjusts to your internet speed and gives the smoothest playback.")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Quality.entries.forEach { q ->
                OptionChip(q.label, selected = vm.quality == q) { vm.updateQuality(q); onApplyQuality(q) }
            }
        }

        Section("Screen fit")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Aspect.entries.forEach { a -> OptionChip(a.label, selected = vm.aspect == a) { vm.updateAspect(a) } }
        }

        Section("Channels", "Offline channels are found automatically in the background (every 6 hours).")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OptionChip("Hide offline channels", selected = vm.hideOffline) { vm.updateHideOffline(!vm.hideOffline) }
            OptionChip("Open last channel on start", selected = vm.resumeLast) { vm.updateResumeLast(!vm.resumeLast) }
            TvButton(if (vm.checkProgress != null) "⏳  ${vm.checkProgress}" else "⟳  Check channels now") { vm.checkChannels() }
        }

        Section("Playlist link (M3U / M3U8)", "Bangladesh + India loads by default. Separate several links with a space.")
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp),
            singleLine = true,
            placeholder = { Text("http://example.com/playlist.m3u") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save(text) }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Accent, unfocusedBorderColor = TextSecondary,
                focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary, cursorColor = Accent,
            ),
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TvButton("✔  Save & Reload") { save(text) }
            TvButton("Use built-in test list") { text = ""; save("") }
        }
        Spacer(Modifier.height(14.dp))
        Text("Quick presets (free public lists from iptv-org) — pick one, then Save & Reload:", fontSize = 14.sp, color = TextSecondary)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            presets.forEach { p -> OptionChip(p.title, selected = text.trim() == p.urls) { text = p.urls } }
        }

        Section("Status")
        Text(
            "Channels: ${vm.channels.size}  ·  online: ${vm.visibleChannels.size}  ·  offline: ${vm.offline.size}  ·  favorites: ${vm.favorites.size}",
            fontSize = 15.sp, color = TextSecondary,
        )
        vm.loadError?.let { Text("Last problem: $it", fontSize = 15.sp, color = LiveRed) }

        Section("Remote control")
        listOf(
            "◀ / ▶   (also ▲ / ▼, CH− / CH+)   →  previous / next channel",
            "OK   →  channel list & categories over the video",
            "Hold OK  (or MENU / INFO key)   →  favorites, stream info, quality, screen fit",
            "0 – 9   →  type a channel number to jump straight to it",
            "BACK   →  close panel  ·  twice in player = channel grid  ·  twice on home = exit",
            "Phone: tap = channel list, tap right side = info, swipe up / down = change channel",
        ).forEach { Text(it, fontSize = 15.sp, color = TextSecondary, modifier = Modifier.padding(vertical = 2.dp)) }

        Spacer(Modifier.height(24.dp))
        Text("Amar Live TV  v$version", fontSize = 13.sp, color = TextSecondary)
    }
}
