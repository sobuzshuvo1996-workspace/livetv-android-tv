package com.sobuz.livetv

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sobuz.livetv.data.Aspect
import com.sobuz.livetv.data.Category
import com.sobuz.livetv.data.Channel
import com.sobuz.livetv.data.ChannelRepository
import com.sobuz.livetv.data.EpgRepository
import com.sobuz.livetv.data.Prefs
import com.sobuz.livetv.data.Programme
import com.sobuz.livetv.data.Quality
import com.sobuz.livetv.data.SpeedTest
import com.sobuz.livetv.data.StreamChecker
import com.sobuz.livetv.data.StreamSource
import com.sobuz.livetv.data.Updater
import com.sobuz.livetv.ui.I18n
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class Screen { HOME, PLAYER, SETTINGS, SEARCH, MANAGE, GUIDE }

class TvViewModel(app: Application) : AndroidViewModel(app) {

    val prefs = Prefs(app)
    private val repo = ChannelRepository(app, prefs)
    private val checker = StreamChecker(app)
    private val epgRepo = EpgRepository(app)
    val updater = Updater(app)

    // ---- channel data ----
    var channels by mutableStateOf<List<Channel>>(emptyList()); private set
    var loading by mutableStateOf(true); private set
    var source by mutableStateOf(ChannelRepository.Source.BUILT_IN); private set
    var loadError by mutableStateOf<String?>(null); private set
    private var playlistEpg: List<String> = emptyList()

    /** Dead stream links (from the background check or from playback). */
    var deadUrls by mutableStateOf<Set<String>>(emptySet()); private set
    /** Response time (ms) of each working link, from the last health check. */
    var latency by mutableStateOf<Map<String, Long>>(emptyMap()); private set
    var checkProgress by mutableStateOf<String?>(null); private set
    var epg by mutableStateOf<Map<String, List<Programme>>>(emptyMap()); private set
    var epgLoading by mutableStateOf(false); private set

    // ---- user data ----
    var favorites by mutableStateOf(prefs.favorites); private set
    var recent by mutableStateOf(prefs.recent); private set
    var hidden by mutableStateOf(prefs.hidden); private set
    var lockedCategories by mutableStateOf(prefs.lockedCategories); private set
    var lockedChannels by mutableStateOf(prefs.lockedChannels); private set
    var pinSet by mutableStateOf(prefs.pin != null); private set
    /** Parental lock unlocked for this session. */
    var unlocked by mutableStateOf(false)

    // ---- settings ----
    var quality by mutableStateOf(prefs.quality); private set
    var aspect by mutableStateOf(prefs.aspect); private set
    var hideOffline by mutableStateOf(prefs.hideOffline); private set
    var resumeLast by mutableStateOf(prefs.resumeLast); private set
    var autoSkip by mutableStateOf(prefs.autoSkip); private set
    var autoStart by mutableStateOf(prefs.autoStart); private set
    var epgEnabled by mutableStateOf(prefs.epgEnabled); private set
    var epgExtra by mutableStateOf(prefs.epgExtra); private set
    var playlistUrls by mutableStateOf(prefs.playlistUrls); private set
    var extraPlaylists by mutableStateOf(prefs.extraPlaylists); private set
    var entertainmentUrl by mutableStateOf(prefs.entertainmentUrl); private set
    var evenVolume by mutableStateOf(prefs.evenVolume); private set
    var nightMode by mutableStateOf(prefs.nightMode); private set
    var stillWatchingHours by mutableIntStateOf(prefs.stillWatchingHours); private set
    var previewEnabled by mutableStateOf(prefs.previewEnabled); private set
    var watermark by mutableStateOf(prefs.watermark); private set

    // ---- programme reminders ----
    data class Reminder(val url: String, val start: Long, val title: String, val channelName: String) {
        fun encode() = listOf(url, start.toString(), title.replace('|', ' '), channelName.replace('|', ' ')).joinToString("|")
    }
    var reminders by mutableStateOf(prefs.reminders.mapNotNull { decodeReminder(it) }.filter { it.start > System.currentTimeMillis() - 3600_000L }); private set
    /** Reminder that is due now and shown on screen. */
    var activeReminder by mutableStateOf<Reminder?>(null)
    var liteSetting by mutableStateOf(prefs.lite); private set
    var introEnabled by mutableStateOf(prefs.introEnabled); private set
    var introSound by mutableStateOf(prefs.introSound); private set
    /** Opening animation finished (or switched off). */
    var introDone by mutableStateOf(!prefs.introEnabled); private set
    val lowRamDevice: Boolean = run {
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        am.isLowRamDevice || am.memoryClass <= 128
    }
    val lite: Boolean get() = liteSetting ?: lowRamDevice

    // ---- navigation / playback ----
    var screen by mutableStateOf(Screen.HOME)
    var homeCategory by mutableStateOf(Category.ALL)
    var searchQuery by mutableStateOf("")
    var voiceRequested by mutableStateOf(false)
    var inPip by mutableStateOf(false)

    var playCategory by mutableStateOf(Category.ALL); private set
    var playList by mutableStateOf<List<Channel>>(emptyList()); private set
    var playIndex by mutableIntStateOf(0); private set
    var lastPlayedUrl by mutableStateOf(prefs.lastChannelUrl); private set
    var lastDirection = 1; private set
    var autoSkipCount = 0

    /** Sleep timer: epoch ms when playback stops, or null. */
    var sleepAt by mutableStateOf<Long?>(null)

    // ---- update / speed test ----
    var update by mutableStateOf<Updater.Release?>(null); private set
    var updateProgress by mutableStateOf<Int?>(null); private set
    var updateMessage by mutableStateOf<String?>(null); private set
    var updateDismissed by mutableStateOf(false)
    var speedResult by mutableStateOf<String?>(null); private set
    var speedRunning by mutableStateOf(false); private set

    private var resumedOnce = false
    private var checkJob: Job? = null
    private var epgJob: Job? = null

    val currentChannel: Channel? get() = playList.getOrNull(playIndex)

    fun isOffline(ch: Channel) = ch.streams.all { it.url in deadUrls }

    val visibleChannels: List<Channel> by derivedStateOf {
        channels.filter { ch -> ch.url !in hidden && !(hideOffline && deadUrls.isNotEmpty() && isOffline(ch)) }
    }
    private val byUrl: Map<String, Channel> by derivedStateOf { channels.associateBy { it.url } }

    val counts: Map<Category, Int> by derivedStateOf {
        Category.entries.associateWith { channelsFor(it).size }
    }

    init {
        I18n.bangla = prefs.bangla
        reload()
        checkForUpdate(manual = false)
    }

    fun reload() {
        checkJob?.cancel()
        checkProgress = null
        viewModelScope.launch {
            loading = true
            val r = repo.load()
            channels = r.channels
            source = r.source
            loadError = r.error
            playlistEpg = r.epgUrls
            val urls = r.channels.flatMapTo(HashSet()) { ch -> ch.streams.map { it.url } }
            val cached = checker.loadCached()
            val fresh = cached != null && System.currentTimeMillis() - cached.checkedAt < HEALTH_TTL_MS
            deadUrls = if (fresh) cached!!.offline.filterTo(HashSet()) { it in urls } else emptySet()
            latency = if (fresh) cached!!.latency.filterKeys { it in urls } else emptyMap()
            loading = false
            maybeResume()
            if (!fresh && r.source != ChannelRepository.Source.BUILT_IN) checkChannels()
            loadEpg(force = false)
        }
    }

    /** Background check that finds dead links so they can be hidden / tried last. */
    fun checkChannels() {
        checkJob?.cancel()
        val list = channels
        if (list.isEmpty()) return
        checkJob = viewModelScope.launch {
            // Let the first screen draw before the background probe starts (matters on TV boxes)
            delay(if (com.sobuz.livetv.BuildConfig.IS_TV) 4000L else 1500L)
            checkProgress = I18n.tr("Checking channels…", "চ্যানেল যাচাই হচ্ছে…")
            val result = checker.check(list) { d, t -> checkProgress = I18n.tr("Checking channels $d/$t", "চ্যানেল যাচাই $d/$t") }
            val totalLinks = list.sumOf { it.streams.size }
            if (result.dead.size < totalLinks * 0.9) { // nearly all dead = internet down: ignore
                deadUrls = result.dead
                latency = result.latency
                checker.save(result)
            }
            checkProgress = null
        }
    }

    fun loadEpg(force: Boolean) {
        epgJob?.cancel()
        if (!epgEnabled || channels.isEmpty()) { if (!epgEnabled) epg = emptyMap(); return }
        val urls = (playlistEpg + epgExtra.split(' ', '\n').filter { it.startsWith("http") } + Prefs.DEFAULT_EPG).distinct()
        val list = channels
        epgJob = viewModelScope.launch {
            epgLoading = true
            epg = epgRepo.load(urls, list, force)
            epgLoading = false
        }
    }

    fun programmesFor(ch: Channel?): List<Programme> = ch?.let { epg[it.url] } ?: emptyList()

    fun finishIntro() {
        introDone = true
        if (!loading) maybeResume()
    }

    private fun maybeResume() {
        if (resumedOnce || !introDone) return
        resumedOnce = true
        if (!resumeLast || screen != Screen.HOME) return
        val ch = prefs.lastChannelUrl?.let { byUrl[it] } ?: return
        if (isLocked(ch)) return
        open(Category.ALL, ch)
    }

    fun channelsFor(cat: Category): List<Channel> = when (cat) {
        Category.ALL -> visibleChannels.filter { !it.isEntertainment }
        Category.FAVORITES -> favorites.mapNotNull { byUrl[it] }
        Category.RECENT -> recent.mapNotNull { byUrl[it] }.filter { it.url !in hidden }
        else -> visibleChannels.filter { cat in it.categories }
    }

    fun search(q: String): List<Channel> {
        val t = q.trim()
        if (t.isEmpty()) return emptyList()
        val num = t.toIntOrNull()
        return channels.filter { ch ->
            ch.name.contains(t, ignoreCase = true) || ch.group.contains(t, ignoreCase = true) || ch.number == num
        }.sortedBy { if (isOffline(it)) 1 else 0 }
    }

    /** Links of a channel, working ones first. */
    /** Working links first, then the fastest to answer; dead links go last. */
    fun orderedStreams(ch: Channel): List<StreamSource> = ch.streams.sortedWith(
        compareBy({ if (it.url in deadUrls) 1 else 0 }, { latency[it.url] ?: Long.MAX_VALUE }),
    )

    // ---- favorites / hidden ----
    fun isFavorite(ch: Channel?) = ch != null && ch.url in favorites
    fun toggleFavorite(ch: Channel) {
        favorites = if (ch.url in favorites) favorites - ch.url else favorites + ch.url
        prefs.favorites = favorites
    }
    fun moveFavorite(ch: Channel, delta: Int) {
        val i = favorites.indexOf(ch.url)
        val j = i + delta
        if (i < 0 || j !in favorites.indices) return
        val l = favorites.toMutableList()
        l[i] = l[j].also { l[j] = l[i] }
        favorites = l
        prefs.favorites = l
    }
    fun favoritePosition(ch: Channel): Int = favorites.indexOf(ch.url) + 1

    fun hideChannel(ch: Channel) { hidden = hidden + ch.url; prefs.hidden = hidden }
    fun unhideAll() { hidden = emptySet(); prefs.hidden = hidden }
    fun unhideChannel(ch: Channel) { hidden = hidden - ch.url; prefs.hidden = hidden }

    fun markDead(url: String) { if (url !in deadUrls) deadUrls = deadUrls + url }
    fun markChannelDead(ch: Channel) { deadUrls = deadUrls + ch.streams.map { it.url } }

    // ---- parental lock ----
    fun isLocked(ch: Channel): Boolean =
        pinSet && !unlocked && (ch.url in lockedChannels || ch.categories.any { it.name in lockedCategories })
    fun checkPin(pin: String): Boolean = (prefs.pin == pin).also { if (it) unlocked = true }
    fun setPin(pin: String?) { prefs.pin = pin; pinSet = pin != null; if (pin == null) unlocked = false }
    fun toggleLockCategory(cat: Category) {
        lockedCategories = if (cat.name in lockedCategories) lockedCategories - cat.name else lockedCategories + cat.name
        prefs.lockedCategories = lockedCategories
    }
    fun toggleLockChannel(ch: Channel) {
        lockedChannels = if (ch.url in lockedChannels) lockedChannels - ch.url else lockedChannels + ch.url
        prefs.lockedChannels = lockedChannels
    }

    // ---- playback navigation ----
    fun open(cat: Category, channel: Channel) {
        var list = channelsFor(cat)
        if (channel !in list) list = channels
        playCategory = cat
        playList = list
        playIndex = list.indexOf(channel).coerceAtLeast(0)
        autoSkipCount = 0
        screen = Screen.PLAYER
    }

    fun openList(list: List<Channel>, channel: Channel) {
        playCategory = Category.ALL
        playList = list.ifEmpty { channels }
        playIndex = playList.indexOf(channel).coerceAtLeast(0)
        autoSkipCount = 0
        screen = Screen.PLAYER
    }

    fun step(delta: Int) {
        val n = playList.size
        if (n == 0) return
        lastDirection = if (delta >= 0) 1 else -1
        playIndex = ((playIndex + delta) % n + n) % n
    }

    fun neighbour(delta: Int): Channel? {
        val n = playList.size
        if (n < 2) return null
        return playList[((playIndex + delta) % n + n) % n]
    }

    fun jumpToNumber(number: Int) {
        if (playCategory == Category.FAVORITES) {
            val idx = number - 1
            if (idx in playList.indices) { playIndex = idx; return }
        }
        val idx = playList.indexOfFirst { it.number == number }
        if (idx >= 0) { playIndex = idx; return }
        val ch = channels.firstOrNull { it.number == number } ?: return
        playCategory = Category.ALL
        playList = channels
        playIndex = channels.indexOf(ch)
    }

    fun rememberPlayed(ch: Channel) {
        lastPlayedUrl = ch.url
        prefs.lastChannelUrl = ch.url
        recent = (listOf(ch.url) + recent.filter { it != ch.url }).take(30)
        prefs.recent = recent
    }

    // ---- settings ----
    fun saveExtraPlaylists(urls: String) {
        // Keep at most 4 extra links, one per line.
        prefs.extraPlaylists = urls.split('\n', ' ', ';', '\t').map { it.trim() }
            .filter { it.startsWith("http") }.distinct().take(4).joinToString("\n")
        extraPlaylists = prefs.extraPlaylists
        reload()
    }

    fun saveEntertainment(url: String) { prefs.entertainmentUrl = url; entertainmentUrl = prefs.entertainmentUrl; reload() }
    fun setPlaylist(urls: String) { prefs.playlistUrls = urls; playlistUrls = prefs.playlistUrls; reload() }
    fun updateQuality(q: Quality) { quality = q; prefs.quality = q }
    fun updateAspect(a: Aspect) { aspect = a; prefs.aspect = a }
    fun updateHideOffline(v: Boolean) { hideOffline = v; prefs.hideOffline = v }
    fun updateResumeLast(v: Boolean) { resumeLast = v; prefs.resumeLast = v }
    fun updateAutoSkip(v: Boolean) { autoSkip = v; prefs.autoSkip = v }
    fun updateAutoStart(v: Boolean) { autoStart = v; prefs.autoStart = v }
    fun updateBangla(v: Boolean) { I18n.bangla = v; prefs.bangla = v }
    fun updateLite(v: Boolean?) { liteSetting = v; prefs.lite = v }
    fun updateIntro(v: Boolean) { introEnabled = v; prefs.introEnabled = v }
    fun updateIntroSound(v: Boolean) { introSound = v; prefs.introSound = v }
    fun updateEpg(enabled: Boolean) { epgEnabled = enabled; prefs.epgEnabled = enabled; loadEpg(force = false) }
    fun updateEpgExtra(v: String) { prefs.epgExtra = v; epgExtra = prefs.epgExtra; loadEpg(force = true) }

    // ---- updates ----
    fun checkForUpdate(manual: Boolean) {
        val now = System.currentTimeMillis()
        if (!manual && now - prefs.lastUpdateCheck < 12 * 3600_000L) return
        viewModelScope.launch {
            if (manual) updateMessage = I18n.tr("Checking for updates…", "আপডেট খোঁজা হচ্ছে…")
            val r = updater.latest()
            prefs.lastUpdateCheck = now
            val cur = updater.currentVersionCode()
            if (r != null && r.versionCode > cur) {
                update = r
                updateDismissed = false
                updateMessage = null
            } else if (manual) {
                updateMessage = if (r == null) I18n.tr("Could not check (no internet?)", "যাচাই করা যায়নি (ইন্টারনেট?)")
                else I18n.tr("You have the latest version", "আপনার অ্যাপ সর্বশেষ সংস্করণে আছে")
            }
        }
    }

    /** Downloads the new APK inside the app and starts the installer. */
    fun installUpdate() {
        val r = update ?: return
        if (updateProgress != null) return
        viewModelScope.launch {
            updateProgress = 0
            val f = updater.download(r.apkUrl) { updateProgress = it }
            updateProgress = null
            if (f == null) {
                updateMessage = I18n.tr("Download failed – try again", "ডাউনলোড হয়নি – আবার চেষ্টা করুন")
                return@launch
            }
            if (!updater.install(f)) {
                updateMessage = I18n.tr(
                    "Allow \"Install unknown apps\" for Amar Live TV, then press Update again",
                    "Amar Live TV-কে \"Install unknown apps\" অনুমতি দিন, তারপর আবার Update চাপুন",
                )
            }
        }
    }

    fun runSpeedTest() {
        if (speedRunning) return
        viewModelScope.launch {
            speedRunning = true
            speedResult = I18n.tr("Testing…", "পরীক্ষা চলছে…")
            val mbps = SpeedTest.run { speedResult = "%.1f Mbps…".format(it) }
            speedRunning = false
            speedResult = if (mbps == null) I18n.tr("Test failed – check internet", "পরীক্ষা ব্যর্থ – ইন্টারনেট দেখুন")
            else {
                val advice = when {
                    mbps < 2 -> I18n.tr("slow: use Data saver", "ধীর: Data saver ব্যবহার করুন")
                    mbps < 6 -> I18n.tr("good for SD/HD (Auto)", "SD/HD-র জন্য ভালো (Auto)")
                    mbps < 15 -> I18n.tr("great for Full HD", "Full HD-র জন্য চমৎকার")
                    else -> I18n.tr("excellent – Best quality", "অসাধারণ – Best quality চালান")
                }
                "%.1f Mbps — %s".format(mbps, advice)
            }
        }
    }

    private fun decodeReminder(s: String): Reminder? {
        val p = s.split('|')
        if (p.size < 4) return null
        return Reminder(p[0], p[1].toLongOrNull() ?: return null, p[2], p[3])
    }

    fun hasReminder(ch: Channel, prog: Programme) = reminders.any { it.url == ch.url && it.start == prog.start }

    fun toggleReminder(ch: Channel, prog: Programme) {
        reminders = if (hasReminder(ch, prog)) reminders.filterNot { it.url == ch.url && it.start == prog.start }
        else reminders + Reminder(ch.url, prog.start, prog.title, ch.name)
        prefs.reminders = reminders.map { it.encode() }
    }

    /** Called every ~20 s: shows a reminder 2 minutes before its programme starts. */
    fun checkReminders() {
        if (activeReminder != null) return
        val now = System.currentTimeMillis()
        val due = reminders.firstOrNull { it.start - now in -10 * 60_000L..2 * 60_000L } ?: return
        reminders = reminders - due
        prefs.reminders = reminders.map { it.encode() }
        activeReminder = due
    }

    fun watchReminder(r: Reminder) {
        activeReminder = null
        val ch = byUrl[r.url] ?: return
        open(Category.ALL, ch)
    }

    // ---- phone setup / backup ----
    fun savedLinks(): Map<String, String> = mapOf("main" to prefs.playlistUrls, "extra" to prefs.extraPlaylists, "epg" to prefs.epgExtra, "ent" to prefs.entertainmentUrl)

    fun saveFromPhone(main: String, extra: String, epg: String, ent: String) {
        prefs.playlistUrls = main
        prefs.extraPlaylists = extra
        prefs.epgExtra = epg
        prefs.entertainmentUrl = ent.trim()
        entertainmentUrl = prefs.entertainmentUrl
        playlistUrls = prefs.playlistUrls
        extraPlaylists = prefs.extraPlaylists
        epgExtra = prefs.epgExtra
        reload()
    }

    fun updateEvenVolume(v: Boolean) { evenVolume = v; prefs.evenVolume = v }
    fun updateNightMode(v: Boolean) { nightMode = v; prefs.nightMode = v }
    fun updateStillWatching(h: Int) { stillWatchingHours = h; prefs.stillWatchingHours = h }
    fun updatePreview(v: Boolean) { previewEnabled = v; prefs.previewEnabled = v }
    fun updateWatermark(v: Boolean) { watermark = v; prefs.watermark = v }

    companion object {
        private const val HEALTH_TTL_MS = 6 * 60 * 60 * 1000L
    }
}
