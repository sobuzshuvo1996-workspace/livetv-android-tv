@file:OptIn(ExperimentalLayoutApi::class)

package com.sobuz.livetv.ui

import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.draw.clip
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.width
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
import com.sobuz.livetv.data.Category
import com.sobuz.livetv.data.Prefs
import com.sobuz.livetv.data.Quality

private data class Preset(val title: String, val bn: String, val urls: String)

private val presets = listOf(
    Preset("Bangladesh + India (default)", "বাংলাদেশ + ভারত (ডিফল্ট)", Prefs.DEFAULT_PLAYLISTS),
    Preset("Bangladesh only", "শুধু বাংলাদেশ", "https://iptv-org.github.io/iptv/countries/bd.m3u"),
    Preset("India only", "শুধু ভারত", "https://iptv-org.github.io/iptv/countries/in.m3u"),
    Preset("World Sports", "বিশ্ব খেলা", "https://iptv-org.github.io/iptv/categories/sports.m3u"),
    Preset("World News", "বিশ্ব সংবাদ", "https://iptv-org.github.io/iptv/categories/news.m3u"),
)

private enum class PinMode { NONE, CREATE, VERIFY_TO_EDIT }

@Composable
private fun Section(title: String, hint: String? = null) {
    Spacer(Modifier.height(26.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(4.dp).height(20.dp).clip(RoundedCornerShape(2.dp)).background(Accent))
        Spacer(Modifier.width(10.dp))
        Text(title, fontSize = 19.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold)
    }
    if (hint != null) Text(hint, fontSize = 14.sp, color = TextSecondary)
    Spacer(Modifier.height(10.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(content: @Composable FlowRowScope.() -> Unit) {
    // Wrap onto the next line instead of running off the screen edge.
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}

@Composable
private fun field(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    multiline: Boolean = false,
    onDone: () -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp),
        singleLine = !multiline,
        minLines = if (multiline) 3 else 1,
        placeholder = { Text(placeholder) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Accent, unfocusedBorderColor = TextSecondary,
            focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary, cursorColor = Accent,
        ),
    )
}

@Composable
fun SettingsScreen(vm: TvViewModel, onApplyQuality: (Quality) -> Unit) {
    val back = { vm.screen = Screen.HOME }
    val phone = LocalConfiguration.current.screenWidthDp < 600
    var text by remember { mutableStateOf(vm.playlistUrls) }
    var epgText by remember { mutableStateOf(vm.epgExtra) }
    // Four separate boxes for extra (ISP) links
    val extraLinks = remember {
        val saved = vm.extraPlaylists.lines().filter { it.isNotBlank() }
        mutableStateListOf(*Array(4) { saved.getOrElse(it) { "" } })
    }
    var pinMode by remember { mutableStateOf(PinMode.NONE) }
    var aboutTaps by remember { mutableIntStateOf(0) }
    var phoneSetup by remember { mutableStateOf(false) }
    val firstRequester = remember { FocusRequester() }
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
    }
    BackHandler(enabled = pinMode == PinMode.NONE && !phoneSetup) { back() }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { firstRequester.requestFocus() } }
    // Parental-lock settings need the PIN when one exists
    val lockEditable = !vm.pinSet || vm.unlocked

    fun save(value: String) {
        vm.setPlaylist(value)
        back()
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .background(Bg)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 48.dp, vertical = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Settings", "সেটিংস"), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(1f))
                TvButton(tr(" Back", " ফিরে যান"), Modifier.focusRequester(firstRequester)) { back() }
            }

            Section(tr("Language", "ভাষা"))
            ChipRow {
                OptionChip("English", selected = !I18n.bangla) { vm.updateBangla(false) }
                OptionChip("বাংলা", selected = I18n.bangla) { vm.updateBangla(true) }
            }

            Section(tr("Set up from phone", "ফোন দিয়ে সেটআপ"),
                tr("Paste long playlist links from your phone instead of typing with the remote. Backup & restore are there too.",
                    "রিমোটে টাইপ না করে ফোন থেকে লম্বা প্লেলিস্ট লিংক বসান। ব্যাকআপ ও রিস্টোরও সেখানে।"))
            TvButton(tr(" Open phone setup (QR code)", " ফোন সেটআপ খুলুন (QR কোড)"), color = Accent) { phoneSetup = true }

            Section(tr("Sound", "সাউন্ড"), tr("Even volume keeps loud and quiet channels at a similar level.",
                "সমান ভলিউম: জোরে আর আস্তে চ্যানেলের আওয়াজ কাছাকাছি রাখে।"))
            SwitchColumn {
                SwitchRow(tr("Even volume", "সমান ভলিউম"), checked = vm.evenVolume) { vm.updateEvenVolume(!vm.evenVolume) }
                SwitchRow(tr("Night mode (soft bangs, clear speech)", "নাইট মোড (বিকট শব্দ কম, কথা পরিষ্কার)"), checked = vm.nightMode) { vm.updateNightMode(!vm.nightMode) }
            }

            Section(tr("Are you still watching?", "আপনি কি এখনো দেখছেন?"),
                tr("Stops playback when no button was pressed for a long time – saves data and power.",
                    "অনেকক্ষণ কোনো বাটন না চাপলে বন্ধ করে দেয় – ডাটা ও বিদ্যুৎ বাঁচে।"))
            ChipRow {
                OptionChip(tr("Off", "বন্ধ"), selected = vm.stillWatchingHours == 0) { vm.updateStillWatching(0) }
                listOf(2, 3, 4, 6).forEach { h ->
                    OptionChip(tr("After $h hours", "$h ঘণ্টা পর"), selected = vm.stillWatchingHours == h) { vm.updateStillWatching(h) }
                }
            }

            Section(tr("Video quality", "ভিডিও কোয়ালিটি"), tr("Auto adjusts to your internet speed and is the smoothest.", "অটো আপনার নেটের গতি অনুযায়ী বদলায় — সবচেয়ে স্মুথ।"))
            ChipRow {
                Quality.entries.forEach { q -> OptionChip(q.title, selected = vm.quality == q) { vm.updateQuality(q); onApplyQuality(q) } }
            }

            Section(tr("Internet speed test", "ইন্টারনেট স্পিড টেস্ট"))
            ChipRow {
                TvButton(if (vm.speedRunning) tr(" Testing…", " পরীক্ষা চলছে…") else tr(" Run speed test", " স্পিড টেস্ট করুন")) { vm.runSpeedTest() }
                vm.speedResult?.let { Text(it, color = Gold, fontSize = 16.sp) }
            }

            Section(tr("Screen fit", "স্ক্রিন সাইজ"))
            ChipRow { Aspect.entries.forEach { a -> OptionChip(a.title, selected = vm.aspect == a) { vm.updateAspect(a) } } }

            Section(tr("Channels", "চ্যানেল"), tr("Offline links are found automatically every 6 hours.", "বন্ধ লিংক প্রতি ৬ ঘণ্টায় নিজে থেকে খোঁজা হয়।"))
            SwitchColumn {
                SwitchRow(tr("Hide offline channels", "বন্ধ চ্যানেল লুকান"), checked = vm.hideOffline) { vm.updateHideOffline(!vm.hideOffline) }
                SwitchRow(tr("Auto-skip offline channels", "বন্ধ চ্যানেল নিজে থেকে পার"), checked = vm.autoSkip) { vm.updateAutoSkip(!vm.autoSkip) }
                SwitchRow(tr("Open last channel on start", "শুরুতে শেষ চ্যানেল চালু"), checked = vm.resumeLast) { vm.updateResumeLast(!vm.resumeLast) }
                SwitchRow(tr("Live preview on home", "হোমে লাইভ প্রিভিউ"), checked = vm.previewEnabled) { vm.updatePreview(!vm.previewEnabled) }
                SwitchRow(tr("Logo watermark on video", "ভিডিওতে লোগো ওয়াটারমার্ক"), checked = vm.watermark) { vm.updateWatermark(!vm.watermark) }
            }
            Spacer(Modifier.height(10.dp))
            ChipRow {
                TvButton(vm.checkProgress?.let { "⏳ $it" } ?: tr("⟳ Check channels now", "⟳ এখনই চ্যানেল যাচাই")) { vm.checkChannels() }
                TvButton(tr(" Show / hide channels", " চ্যানেল দেখা / লুকানো")) { vm.screen = Screen.MANAGE }
                if (vm.hidden.isNotEmpty()) TvButton(tr("Show ${vm.hidden.size} hidden channel(s)", "${vm.hidden.size}টি লুকানো চ্যানেল দেখান")) { vm.unhideAll() }
            }

            Section(tr("TV box", "টিভি বক্স"))
            SwitchColumn {
                SwitchRow(tr("Start app when the box turns on", "বক্স চালু হলে অ্যাপ চালু"), checked = vm.autoStart) {
                    val v = !vm.autoStart
                    vm.updateAutoStart(v)
                }
                OptionChip(
                    tr("Lite mode", "লাইট মোড") + if (vm.liteSetting == null) tr(" (auto)", " (অটো)") else "",
                    selected = vm.lite,
                ) { vm.updateLite(!vm.lite) }
            }
            Spacer(Modifier.height(10.dp))
            SwitchColumn {
                SwitchRow(tr("Opening animation", "শুরুর অ্যানিমেশন"), checked = vm.introEnabled) { vm.updateIntro(!vm.introEnabled) }
                SwitchRow(tr("Opening sound", "শুরুর সাউন্ড"), checked = vm.introSound) { vm.updateIntroSound(!vm.introSound) }
            }
            Text(tr("Lite mode turns off logos and animations for weak boxes.", "লাইট মোডে লোগো ও অ্যানিমেশন বন্ধ থাকে — দুর্বল বক্সে দ্রুত চলে।"),
                fontSize = 13.sp, color = TextSecondary, modifier = Modifier.padding(top = 6.dp))

            Section(tr("TV guide (EPG)", "টিভি গাইড (EPG)"), tr("Shows what is on now and next.", "এখন কী চলছে আর পরে কী — দেখায়।"))
            SwitchColumn {
                SwitchRow(tr("TV guide on", "টিভি গাইড চালু"), checked = vm.epgEnabled) { vm.updateEpg(!vm.epgEnabled) }
                TvButton(if (vm.epgLoading) tr(" Loading…", " লোড হচ্ছে…") else tr("⟳ Reload guide", "⟳ গাইড রিলোড")) { vm.loadEpg(force = true) }
                Text(tr("${vm.epg.size} channels have a guide", "${vm.epg.size}টি চ্যানেলের গাইড আছে"), color = TextSecondary, fontSize = 14.sp,
                    )
            }
            Spacer(Modifier.height(10.dp))
            field(epgText, { epgText = it }, tr("Extra XMLTV guide link (optional)", "অতিরিক্ত XMLTV গাইড লিংক (ঐচ্ছিক)")) { vm.updateEpgExtra(epgText) }
            Spacer(Modifier.height(8.dp))
            TvButton(tr(" Save guide link", " গাইড লিংক সেভ")) { vm.updateEpgExtra(epgText) }

            Section(tr("Parental lock", "প্যারেন্টাল লক"), tr("Locked categories and channels ask for a PIN.", "লক করা ক্যাটাগরি ও চ্যানেল খুলতে পিন লাগবে।"))
            if (!lockEditable) {
                TvButton(tr(" Enter PIN to change", " পরিবর্তনের জন্য পিন দিন")) { pinMode = PinMode.VERIFY_TO_EDIT }
            } else {
                ChipRow {
                    TvButton(if (vm.pinSet) tr("Change PIN", "পিন বদলান") else tr("Set PIN", "পিন সেট করুন")) { pinMode = PinMode.CREATE }
                    if (vm.pinSet) TvButton(tr("Remove PIN", "পিন মুছুন")) { vm.setPin(null) }
                }
                if (vm.pinSet) {
                    Spacer(Modifier.height(10.dp))
                    Text(tr("Locked categories:", "লক করা ক্যাটাগরি:"), color = TextSecondary, fontSize = 14.sp)
                    Spacer(Modifier.height(6.dp))
                    ChipRow {
                        Category.entries.filter { !it.special && it != Category.ALL }.forEach { c ->
                            OptionChip(c.title, selected = c.name in vm.lockedCategories) { vm.toggleLockCategory(c) }
                        }
                    }
                    Text(tr("Lock single channels from the player: hold OK → Lock this channel.",
                        "একটি চ্যানেল লক করতে: দেখার সময় OK চেপে ধরুন → চ্যানেল লক করুন।"),
                        fontSize = 13.sp, color = TextSecondary, modifier = Modifier.padding(top = 6.dp))
                }
            }

            var entLink by remember { mutableStateOf(vm.entertainmentUrl) }
            Section(tr("Entertainment (movies & TV series)", "বিনোদন (মুভি ও টিভি সিরিজ)"),
                tr("Paste your ISP's movie/series M3U link here. Its items appear only in the Movies and TV Series sections, never in the live channel lists.",
                    "এখানে আপনার ISP-র মুভি/সিরিজের M3U লিংক দিন। এর আইটেমগুলো শুধু মুভি ও টিভি সিরিজ সেকশনে আসবে, লাইভ চ্যানেল তালিকায় নয়।"))
            field(entLink, { entLink = it }, "http://iptv.your-isp.net/movies.m3u") { }
            Spacer(Modifier.height(12.dp))
            ChipRow {
                TvButton(tr(" Save & Reload", " সেভ ও রিলোড")) { vm.saveEntertainment(entLink.trim()); back() }
                if (vm.entertainmentUrl.isNotBlank()) TvButton(tr("Remove", "মুছুন")) {
                    entLink = ""
                    vm.saveEntertainment("")
                }
            }
            Spacer(Modifier.height(20.dp))

            Section(tr("My ISP / extra playlist", "আমার ISP / অতিরিক্ত প্লেলিস্ট"),
                tr("Many ISPs in Bangladesh give customers a free IPTV (M3U) link with 50-100+ local channels that play fast over BDIX. Paste up to 4 links here, one per line - they are added on top of the main list.",
                    "বাংলাদেশের অনেক ISP গ্রাহকদের ফ্রি IPTV (M3U) লিংক দেয় — ৫০–১০০+ দেশি চ্যানেল, BDIX-এ দ্রুত চলে। ৪টি পর্যন্ত লিংক এখানে দিন, প্রতি লাইনে একটি — মূল তালিকার সাথে যোগ হবে।"))
            extraLinks.indices.forEach { i ->
                field(extraLinks[i], { extraLinks[i] = it }, "http://iptv.your-isp.net/link${i + 1}.m3u") { }
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(12.dp))
            ChipRow {
                TvButton(tr(" Save & Reload", " সেভ ও রিলোড")) { vm.saveExtraPlaylists(extraLinks.joinToString("\n")); back() }
                if (vm.extraPlaylists.isNotBlank()) TvButton(tr("Remove", "মুছুন")) {
                    extraLinks.indices.forEach { extraLinks[it] = "" }
                    vm.saveExtraPlaylists("")
                }
            }
            val savedExtra = vm.extraPlaylists.lines().count { it.isNotBlank() }
            Text(
                tr("Saved: $savedExtra of 4 links. Extra links beyond 4 are ignored.", "সেভ আছে: $savedExtra / ৪টি লিংক। ৪টির বেশি লিংক বাদ যাবে।"),
                fontSize = 13.sp, color = TextSecondary, modifier = Modifier.padding(top = 8.dp),
            )

            Section(tr("Playlist link (M3U / M3U8)", "প্লেলিস্ট লিংক (M3U / M3U8)"),
                tr("Bangladesh + India loads by default. Separate several links with a space.", "ডিফল্ট: বাংলাদেশ + ভারত। একাধিক লিংক স্পেস দিয়ে আলাদা করুন।"))
            field(text, { text = it }, "http://example.com/playlist.m3u") { save(text) }
            Spacer(Modifier.height(12.dp))
            ChipRow {
                TvButton(tr(" Save & Reload", " সেভ ও রিলোড")) { save(text) }
                TvButton(tr("Use built-in test list", "টেস্ট তালিকা ব্যবহার")) { text = ""; save("") }
            }
            Spacer(Modifier.height(14.dp))
            Text(tr("Quick presets (free public lists from iptv-org) — pick one, then Save & Reload:",
                "দ্রুত প্রিসেট (iptv-org-এর ফ্রি তালিকা) — একটি বেছে Save & Reload চাপুন:"), fontSize = 14.sp, color = TextSecondary)
            Spacer(Modifier.height(10.dp))
            ChipRow { presets.forEach { p -> OptionChip(tr(p.title, p.bn), selected = text.trim() == p.urls) { text = p.urls } } }

            Section(tr("App update", "অ্যাপ আপডেট"))
            ChipRow {
                TvButton(tr("⟳ Check for updates", "⟳ আপডেট খুঁজুন")) { vm.checkForUpdate(manual = true) }
                if (vm.update != null) TvButton(
                    vm.updateProgress?.let { tr("Downloading $it%", "ডাউনলোড $it%") } ?: tr(" Install ${vm.update?.name}", " ইনস্টল ${vm.update?.name}"),
                    color = Accent,
                ) { vm.installUpdate() }
                vm.updateMessage?.let { Text(it, color = Gold, fontSize = 14.sp) }
            }

            Section(tr("Status", "অবস্থা"))
            Text(
                tr("Channels: ${vm.channels.size}  ·  showing: ${vm.visibleChannels.size}  ·  favorites: ${vm.favorites.size}",
                    "চ্যানেল: ${vm.channels.size}  ·  দেখানো হচ্ছে: ${vm.visibleChannels.size}  ·  প্রিয়: ${vm.favorites.size}"),
                fontSize = 15.sp, color = TextSecondary,
            )
            vm.loadError?.let { Text(tr("Last problem: ", "সর্বশেষ সমস্যা: ") + it, fontSize = 15.sp, color = LiveRed) }

            Section(tr("Remote control", "রিমোট কন্ট্রোল"))
            if (phone) listOf(
                tr("Phone: tap = list, tap right side = options, swipe up / down = change channel, double tap = play / pause",
                    "ফোন: ট্যাপ = তালিকা, ডানে ট্যাপ = অপশন, উপরে / নিচে সোয়াইপ = চ্যানেল বদল, দুইবার ট্যাপ = চালু / থামান"),
            ).forEach { Text(it, fontSize = 15.sp, color = TextSecondary, modifier = Modifier.padding(vertical = 2.dp)) }
            else listOf(
                tr(" /   (also  / , CH− / CH+)  →  previous / next channel", " /   ( / , CH− / CH+ ও)  →  আগের / পরের চ্যানেল"),
                tr("OK  →  channel list & categories", "OK  →  চ্যানেল তালিকা ও ক্যাটাগরি"),
                tr("Hold OK (or MENU / INFO)  →  options: favorites, lock, sleep timer, quality, pause/rewind",
                    "OK চেপে ধরুন (বা MENU / INFO)  →  অপশন: প্রিয়, লক, স্লিপ টাইমার, কোয়ালিটি, পজ/রিওয়াইন্ড"),
                tr(" /  /  media keys  →  pause, rewind / forward 15 s", " /  /  বাটন  →  থামান, ১৫ সেকেন্ড পিছনে / সামনে"),
                tr("0 – 9  →  jump to a channel number (in Favorites:  position)", "0 – 9  →  চ্যানেল নম্বরে যান (প্রিয়তে:  নম্বর)"),
                tr(" / mic key on home  →  voice search", "হোমে  / মাইক বাটন  →  ভয়েস সার্চ"),
                tr("BACK  →  close panel · twice in player = channel grid · twice on home = exit",
                    "BACK  →  প্যানেল বন্ধ · প্লেয়ারে দুইবার = চ্যানেল গ্রিড · হোমে দুইবার = বের হওয়া"),
                tr("Phone: tap = list, tap right side = options, swipe up / down = change channel",
                    "ফোন: ট্যাপ = তালিকা, ডানে ট্যাপ = অপশন, উপরে / নিচে সোয়াইপ = চ্যানেল বদল"),
            ).forEach { Text(it, fontSize = 15.sp, color = TextSecondary, modifier = Modifier.padding(vertical = 2.dp)) }

            Section(tr("About", "অ্যাপ সম্পর্কে"))
            FocusBox(
                onClick = {
                    aboutTaps++
                    if (aboutTaps >= 5) {
                        aboutTaps = 0
                        Toast.makeText(context, tr("Made with  in Dhaka, Bangladesh — thank you for watching!",
                            "ঢাকা, বাংলাদেশে  দিয়ে তৈরি — দেখার জন্য ধন্যবাদ!"), Toast.LENGTH_LONG).show()
                    }
                },
                focusedScale = 1.03f,
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier.widthIn(max = 720.dp),
            ) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    AmarLogo(Modifier.height(64.dp))
                    Spacer(Modifier.width(24.dp))
                    Column {
                        Text("Amar Live TV", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(tr("Version ", "সংস্করণ ") + version, color = TextSecondary, fontSize = 14.sp)
                        Spacer(Modifier.height(6.dp))
                        Text(tr("Designed & developed by", "ডিজাইন ও ডেভেলপ করেছেন"), color = TextSecondary, fontSize = 13.sp)
                        Text(tr("Sobuz Islam Shuvo", "সবুজ ইসলাম শুভ"), color = Accent, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Text("© 2026", color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }

        when (pinMode) {
            PinMode.CREATE -> PinDialog(
                title = tr("Create a 4-digit PIN", "৪ সংখ্যার পিন তৈরি করুন"),
                onSubmit = { vm.setPin(it); vm.unlocked = true; pinMode = PinMode.NONE; null },
                onCancel = { pinMode = PinMode.NONE },
            )
            PinMode.VERIFY_TO_EDIT -> PinDialog(
                title = tr("Enter PIN", "পিন দিন"),
                onSubmit = { if (vm.checkPin(it)) { pinMode = PinMode.NONE; null } else tr("Wrong PIN", "ভুল পিন") },
                onCancel = { pinMode = PinMode.NONE },
            )
            PinMode.NONE -> Unit
        }
        if (phoneSetup) PhoneSetupDialog(vm) { phoneSetup = false }
    }
}

/** One on/off setting as a full-width row with a switch. */
@Composable
private fun SwitchRow(label: String, checked: Boolean, onClick: () -> Unit) {
    FocusBox(
        onClick = onClick,
        focusedScale = 1.02f,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
    ) { focused ->
        Row(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label, Modifier.weight(1f), fontSize = 15.sp,
                color = if (focused || checked) TextPrimary else TextSecondary,
            )
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(checkedTrackColor = Accent, checkedThumbColor = Bg),
            )
        }
    }
}

/** Vertical list of switch rows. */
@Composable
private fun SwitchColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(CardBg)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) { content() }
}
