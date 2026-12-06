package com.sobuz.livetv

import android.app.Application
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
import com.sobuz.livetv.data.Prefs
import com.sobuz.livetv.data.Quality
import com.sobuz.livetv.data.StreamChecker
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

enum class Screen { HOME, PLAYER, SETTINGS, SEARCH }

class TvViewModel(app: Application) : AndroidViewModel(app) {

    val prefs = Prefs(app)
    private val repo = ChannelRepository(app, prefs)
    private val checker = StreamChecker(app)

    var channels by mutableStateOf<List<Channel>>(emptyList()); private set
    var loading by mutableStateOf(true); private set
    var source by mutableStateOf(ChannelRepository.Source.BUILT_IN); private set
    var loadError by mutableStateOf<String?>(null); private set

    var offline by mutableStateOf<Set<String>>(emptySet()); private set
    var checkProgress by mutableStateOf<String?>(null); private set

    var favorites by mutableStateOf(prefs.favorites); private set
    var recent by mutableStateOf(prefs.recent); private set
    var quality by mutableStateOf(prefs.quality); private set
    var aspect by mutableStateOf(prefs.aspect); private set
    var hideOffline by mutableStateOf(prefs.hideOffline); private set
    var resumeLast by mutableStateOf(prefs.resumeLast); private set
    var playlistUrls by mutableStateOf(prefs.playlistUrls); private set

    var screen by mutableStateOf(Screen.HOME)
    var homeCategory by mutableStateOf(Category.ALL)
    var searchQuery by mutableStateOf("")

    var playCategory by mutableStateOf(Category.ALL); private set
    var playList by mutableStateOf<List<Channel>>(emptyList()); private set
    var playIndex by mutableIntStateOf(0); private set
    var lastPlayedUrl by mutableStateOf(prefs.lastChannelUrl); private set

    private var resumedOnce = false
    private var checkJob: Job? = null

    val currentChannel: Channel? get() = playList.getOrNull(playIndex)

    val visibleChannels: List<Channel> by derivedStateOf {
        if (hideOffline && offline.isNotEmpty()) channels.filter { it.url !in offline } else channels
    }
    private val byUrl: Map<String, Channel> by derivedStateOf { channels.associateBy { it.url } }

    val counts: Map<Category, Int> by derivedStateOf {
        Category.entries.associateWith { channelsFor(it).size }
    }

    init { reload() }

    fun reload() {
        checkJob?.cancel()
        checkProgress = null
        viewModelScope.launch {
            loading = true
            val r = repo.load()
            channels = r.channels
            source = r.source
            loadError = r.error
            val urls = r.channels.mapTo(HashSet()) { it.url }
            val cached = checker.loadCached()
            val fresh = cached != null && System.currentTimeMillis() - cached.checkedAt < HEALTH_TTL_MS
            offline = if (fresh) cached!!.offline.filterTo(HashSet()) { it in urls } else emptySet()
            loading = false
            maybeResume()
            if (!fresh && r.source != ChannelRepository.Source.BUILT_IN) checkChannels()
        }
    }

    /** Background check that finds dead links so they can be hidden. */
    fun checkChannels() {
        checkJob?.cancel()
        val list = channels
        if (list.isEmpty()) return
        checkJob = viewModelScope.launch {
            checkProgress = "Checking channels…"
            val dead = checker.check(list) { d, t -> checkProgress = "Checking channels $d/$t" }
            // If nearly everything failed the internet is probably down: don't hide anything
            if (dead.size < list.size * 0.9) {
                offline = dead
                checker.save(dead)
            }
            checkProgress = null
        }
    }

    private fun maybeResume() {
        if (resumedOnce) return
        resumedOnce = true
        if (!resumeLast || screen != Screen.HOME) return
        val ch = prefs.lastChannelUrl?.let { byUrl[it] } ?: return
        open(Category.ALL, ch)
    }

    fun channelsFor(cat: Category): List<Channel> = when (cat) {
        Category.ALL -> visibleChannels
        Category.FAVORITES -> channels.filter { it.url in favorites }
        Category.RECENT -> recent.mapNotNull { byUrl[it] }
        else -> visibleChannels.filter { cat in it.categories }
    }

    fun search(q: String): List<Channel> {
        val t = q.trim()
        if (t.isEmpty()) return emptyList()
        val num = t.toIntOrNull()
        return channels.filter { ch ->
            ch.name.contains(t, ignoreCase = true) || ch.group.contains(t, ignoreCase = true) || ch.number == num
        }.sortedBy { if (it.url in offline) 1 else 0 }
    }

    fun isFavorite(ch: Channel?) = ch != null && ch.url in favorites
    fun isOffline(ch: Channel) = ch.url in offline

    fun toggleFavorite(ch: Channel) {
        favorites = if (ch.url in favorites) favorites - ch.url else favorites + ch.url
        prefs.favorites = favorites
    }

    fun markOffline(ch: Channel) {
        if (ch.url !in offline) offline = offline + ch.url
    }

    fun open(cat: Category, channel: Channel) {
        var list = channelsFor(cat)
        if (channel !in list) list = channels
        playCategory = cat
        playList = list
        playIndex = list.indexOf(channel).coerceAtLeast(0)
        screen = Screen.PLAYER
    }

    fun openList(list: List<Channel>, channel: Channel) {
        playCategory = Category.ALL
        playList = list.ifEmpty { channels }
        playIndex = playList.indexOf(channel).coerceAtLeast(0)
        screen = Screen.PLAYER
    }

    fun step(delta: Int) {
        val n = playList.size
        if (n == 0) return
        playIndex = ((playIndex + delta) % n + n) % n
    }

    fun neighbour(delta: Int): Channel? {
        val n = playList.size
        if (n < 2) return null
        return playList[((playIndex + delta) % n + n) % n]
    }

    fun jumpToNumber(number: Int) {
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
    fun setPlaylist(urls: String) { prefs.playlistUrls = urls; playlistUrls = prefs.playlistUrls; reload() }
    fun updateQuality(q: Quality) { quality = q; prefs.quality = q }
    fun updateAspect(a: Aspect) { aspect = a; prefs.aspect = a }
    fun updateHideOffline(v: Boolean) { hideOffline = v; prefs.hideOffline = v }
    fun updateResumeLast(v: Boolean) { resumeLast = v; prefs.resumeLast = v }

    companion object {
        private const val HEALTH_TTL_MS = 6 * 60 * 60 * 1000L
    }
}
