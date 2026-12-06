package com.sobuz.livetv

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sobuz.livetv.data.Category
import com.sobuz.livetv.data.Channel
import com.sobuz.livetv.data.ChannelRepository
import kotlinx.coroutines.launch

enum class Screen { HOME, PLAYER, SETTINGS }

class TvViewModel(app: Application) : AndroidViewModel(app) {

    val repo = ChannelRepository(app)

    var channels by mutableStateOf<List<Channel>>(emptyList()); private set
    var loading by mutableStateOf(true); private set
    var source by mutableStateOf(ChannelRepository.Source.BUILT_IN); private set
    var loadError by mutableStateOf<String?>(null); private set

    var screen by mutableStateOf(Screen.HOME)
    var homeCategory by mutableStateOf(Category.ALL)

    var playCategory by mutableStateOf(Category.ALL); private set
    var playList by mutableStateOf<List<Channel>>(emptyList()); private set
    var playIndex by mutableIntStateOf(0); private set

    var lastPlayedUrl by mutableStateOf(repo.lastChannelUrl); private set

    val currentChannel: Channel? get() = playList.getOrNull(playIndex)

    init { reload() }

    fun reload() {
        viewModelScope.launch {
            loading = true
            val r = repo.load()
            channels = r.channels
            source = r.source
            loadError = r.error
            loading = false
        }
    }

    fun setPlaylist(urls: String) {
        repo.playlistUrls = urls
        reload()
    }

    fun channelsFor(cat: Category): List<Channel> =
        if (cat == Category.ALL) channels else channels.filter { cat in it.categories }

    fun countFor(cat: Category): Int = channelsFor(cat).size

    fun open(cat: Category, channel: Channel) {
        val list = channelsFor(cat).ifEmpty { channels }
        playCategory = cat
        playList = list
        playIndex = list.indexOf(channel).coerceAtLeast(0)
        screen = Screen.PLAYER
    }

    fun step(delta: Int) {
        val n = playList.size
        if (n == 0) return
        playIndex = ((playIndex + delta) % n + n) % n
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
        repo.lastChannelUrl = ch.url
    }
}
