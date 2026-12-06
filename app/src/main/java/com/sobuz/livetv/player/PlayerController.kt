package com.sobuz.livetv.player

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.sobuz.livetv.data.Channel
import com.sobuz.livetv.data.Net
import com.sobuz.livetv.data.Quality
import com.sobuz.livetv.data.StreamSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import kotlin.math.max
import kotlin.math.min

enum class StatusKind { RETRYING, BACKUP, DEAD }
data class PlayerStatus(val kind: StatusKind, val text: String)

data class TrackOption(val label: String, val group: TrackGroup?, val index: Int, val selected: Boolean)

/**
 * Owns the single ExoPlayer instance, tuned for live HLS/DASH:
 * fast start, generous buffer for smoothness, adaptive bitrate, backup links,
 * endless auto-reconnect once a channel has played, dead-link detection.
 */
@UnstableApi
class PlayerController(context: Context) {

    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())

    private val bandwidthMeter = DefaultBandwidthMeter.Builder(appContext)
        .setInitialBitrateEstimate(2_500_000L)
        .build()

    private val trackSelector = DefaultTrackSelector(appContext).apply {
        setParameters(
            buildUponParameters()
                .setExceedRendererCapabilitiesIfNecessary(true)
                .setAllowVideoMixedMimeTypeAdaptiveness(true)
                .setAllowVideoNonSeamlessAdaptiveness(true)
                .setPreferredAudioLanguages("bn", "en", "hi")
        )
    }

    private val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            /* minBufferMs = */ 20_000,
            /* maxBufferMs = */ 60_000,
            /* bufferForPlaybackMs = */ 1_200,
            /* bufferForPlaybackAfterRebufferMs = */ 3_000,
        )
        .setPrioritizeTimeOverSizeThresholds(true)
        .setBackBuffer(30_000, false) // lets you rewind a little without re-downloading
        .build()

    val player: ExoPlayer = ExoPlayer.Builder(appContext, DefaultRenderersFactory(appContext).setEnableDecoderFallback(true))
        .setLoadControl(loadControl)
        .setTrackSelector(trackSelector)
        .setBandwidthMeter(bandwidthMeter)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
            /* handleAudioFocus = */ true,
        )
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .setSeekBackIncrementMs(15_000)
        .setSeekForwardIncrementMs(15_000)
        .build()

    private val _buffering = MutableStateFlow(false)
    val buffering: StateFlow<Boolean> = _buffering
    private val _status = MutableStateFlow<PlayerStatus?>(null)
    val status: StateFlow<PlayerStatus?> = _status
    private val _tracksVersion = MutableStateFlow(0)
    val tracksVersion: StateFlow<Int> = _tracksVersion
    /** Increments every time a channel actually starts playing. */
    private val _readyCount = MutableStateFlow(0)
    val readyCount: StateFlow<Int> = _readyCount
    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused

    /** Called when every link of a channel failed. */
    var onDead: ((Channel) -> Unit)? = null
    /** Called when one link failed (so it can be tried last next time). */
    var onStreamFailed: ((String) -> Unit)? = null

    private val audioFx = AudioFx()
    private var current: Channel? = null
    private var streams: List<StreamSource> = emptyList()
    private var streamIndex = 0
    private var retryCount = 0
    private var everReady = false
    private val retryRunnable = Runnable { current?.let { prepare() } }
    private val startWatchdog = Runnable { if (!everReady && current != null) handleFailure("no response") }

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            _buffering.value = state == Player.STATE_BUFFERING
            if (state == Player.STATE_READY) {
                if (!everReady) _readyCount.value++
                everReady = true
                retryCount = 0
                _status.value = null
                handler.removeCallbacks(startWatchdog)
            }
            if (state == Player.STATE_ENDED && current != null) handleFailure("stream ended")
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _paused.value = !player.playWhenReady
        }

        override fun onPlayerError(error: PlaybackException) {
            if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                player.seekToDefaultPosition()
                player.prepare()
                return
            }
            handleFailure(error.errorCodeName.removePrefix("ERROR_CODE_").replace('_', ' ').lowercase())
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) { audioFx.attach(audioSessionId) }

        override fun onTracksChanged(tracks: Tracks) { _tracksVersion.value++ }
        override fun onVideoSizeChanged(videoSize: VideoSize) { _tracksVersion.value++ }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            handler.post {
                if (current == null || _status.value?.kind == StatusKind.DEAD) return@post
                if (player.playerError != null || player.playbackState == Player.STATE_IDLE || retryCount > 0) {
                    handler.removeCallbacks(retryRunnable)
                    _status.value = PlayerStatus(StatusKind.RETRYING, "Internet is back – reconnecting…")
                    prepare()
                }
            }
        }
    }

    init {
        player.addListener(listener)
        audioFx.attach(player.audioSessionId)
        runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.registerNetworkCallback(
                NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),
                networkCallback,
            )
        }
    }

    fun setAudioFx(even: Boolean, night: Boolean) = audioFx.update(even, night)

    /** Muted live preview (home screen). Opening the same channel afterwards continues instantly. */
    fun preview(channel: Channel, ordered: List<StreamSource>) {
        play(channel, ordered)
        player.volume = 0f
    }

    /** Plays a channel. [ordered] = its links, best first (links known to be dead last). */
    fun play(channel: Channel, ordered: List<StreamSource> = channel.streams) {
        player.volume = 1f
        // Already playing this channel (e.g. from the preview)? Just keep going.
        if (current?.url == channel.url && player.playerError == null &&
            player.playbackState != Player.STATE_IDLE && _status.value?.kind != StatusKind.DEAD
        ) {
            player.playWhenReady = true
            return
        }
        handler.removeCallbacks(retryRunnable)
        handler.removeCallbacks(startWatchdog)
        retryCount = 0
        everReady = false
        _status.value = null
        current = channel
        streams = ordered.ifEmpty { channel.streams }
        streamIndex = 0
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().clearOverrides().build()
        prepare()
    }

    fun retryNow() { val c = current ?: return; current = null; play(c, streams) }

    fun stop() {
        handler.removeCallbacks(retryRunnable)
        handler.removeCallbacks(startWatchdog)
        current = null
        _status.value = null
        _buffering.value = false
        player.stop()
        player.clearMediaItems()
    }

    fun release() {
        stop()
        audioFx.release()
        runCatching {
            (appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager)
                .unregisterNetworkCallback(networkCallback)
        }
        player.release()
    }

    // ---------- live controls ----------

    fun togglePause() {
        if (current == null) return
        player.playWhenReady = !player.playWhenReady
        _paused.value = !player.playWhenReady
    }

    fun seekBy(ms: Long) {
        if (current == null || !player.isCurrentMediaItemSeekable) return
        val dur = player.duration
        var target = max(0L, player.currentPosition + ms)
        if (dur != C.TIME_UNSET) target = min(target, dur)
        player.seekTo(target)
    }

    fun goLive() {
        if (current == null) return
        player.seekToDefaultPosition()
        player.playWhenReady = true
        _paused.value = false
    }

    /** How far behind the live edge we are, in ms (0 if at live / unknown). */
    fun behindLiveMs(): Long {
        val off = player.currentLiveOffset
        return if (off == C.TIME_UNSET) 0L else max(0L, off - 12_000L)
    }

    // ---------- failure handling ----------

    private fun handleFailure(reason: String) {
        val ch = current ?: return
        handler.removeCallbacks(startWatchdog)
        retryCount++
        if (!everReady && retryCount > 1) {
            // This link never started – try the next backup link, else give up
            onStreamFailed?.invoke(streams[streamIndex].url)
            if (streamIndex + 1 < streams.size) {
                streamIndex++
                retryCount = 0
                _status.value = PlayerStatus(StatusKind.BACKUP, "Trying backup link ${streamIndex + 1} of ${streams.size}…")
                handler.removeCallbacks(retryRunnable)
                handler.post(retryRunnable)
                return
            }
            handler.removeCallbacks(retryRunnable)
            player.stop()
            _buffering.value = false
            _status.value = PlayerStatus(StatusKind.DEAD, "This channel is not available right now")
            onDead?.invoke(ch)
            return
        }
        val delay = min(1_000L shl min(retryCount - 1, 4), 15_000L) // 1,2,4,8,15…
        _status.value = PlayerStatus(StatusKind.RETRYING, "Reconnecting… ($reason)")
        handler.removeCallbacks(retryRunnable)
        handler.postDelayed(retryRunnable, delay)
    }

    private fun prepare() {
        val st = streams.getOrNull(streamIndex) ?: return
        val headers = HashMap<String, String>()
        st.referrer?.let { headers["Referer"] = it; headers["Origin"] = it.trimEnd('/') }
        val http = OkHttpDataSource.Factory(Net.client)
            .setUserAgent(st.userAgent ?: Net.UA)
            .setDefaultRequestProperties(headers)
        val policy = object : DefaultLoadErrorHandlingPolicy(if (everReady) 10 else 2) {
            override fun getRetryDelayMsFor(info: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
                val e = info.exception
                // A 4xx on a link that never played is a dead link: fail fast
                if (!everReady && e is HttpDataSource.InvalidResponseCodeException && e.responseCode in 400..499) {
                    return C.TIME_UNSET
                }
                return super.getRetryDelayMsFor(info)
            }
        }
        val sourceFactory = DefaultMediaSourceFactory(DefaultDataSource.Factory(appContext, http))
            .setLoadErrorHandlingPolicy(policy)

        val item = MediaItem.Builder()
            .setUri(st.url)
            .apply { mimeFor(st.url)?.let { setMimeType(it) } }
            .setLiveConfiguration(
                MediaItem.LiveConfiguration.Builder()
                    .setMinPlaybackSpeed(0.97f)
                    .setMaxPlaybackSpeed(1.03f)
                    .build()
            )
            .build()

        player.setMediaSource(sourceFactory.createMediaSource(item))
        player.prepare()
        player.playWhenReady = true
        _paused.value = false
        if (!everReady) {
            handler.removeCallbacks(startWatchdog)
            handler.postDelayed(startWatchdog, 15_000)
        }
    }

    /**
     * Opens connections to the neighbouring channels in the background (DNS + TLS + first
     * playlist), so switching to them with ◀ ▶ starts noticeably faster.
     */
    fun warmUp(channels: List<Channel>) {
        channels.forEach { ch ->
            val st = ch.streams.first()
            if (!st.url.startsWith("http", true)) return@forEach
            val req = runCatching {
                Request.Builder().url(st.url)
                    .header("User-Agent", st.userAgent ?: Net.UA)
                    .apply { st.referrer?.let { header("Referer", it) } }
                    .build()
            }.getOrNull() ?: return@forEach
            Net.checkClient.newCall(req).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = Unit
                override fun onResponse(call: Call, response: Response) {
                    response.use { r -> runCatching { r.body?.source()?.request(16_384) } }
                }
            })
        }
    }

    fun applyQuality(q: Quality) {
        val b = player.trackSelectionParameters.buildUpon()
            .setForceHighestSupportedBitrate(q == Quality.HIGH)
        if (q == Quality.SAVER) b.setMaxVideoSize(854, 480).setMaxVideoBitrate(1_500_000)
        else b.clearVideoSizeConstraints().setMaxVideoBitrate(Int.MAX_VALUE)
        player.trackSelectionParameters = b.build()
    }

    private fun mimeFor(url: String): String? {
        val path = url.substringBefore('?').lowercase()
        return when {
            path.endsWith(".m3u8") || path.endsWith(".m3u") || "m3u8" in path -> MimeTypes.APPLICATION_M3U8
            path.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
            else -> null
        }
    }

    // ---------- info & quality ----------

    fun currentLinkText(): String =
        if (streams.size > 1) "Link ${streamIndex + 1} of ${streams.size}" else "1 link"

    fun statsLines(): List<String> {
        val lines = ArrayList<String>()
        val v: Format? = player.videoFormat
        val a: Format? = player.audioFormat
        if (v != null && v.width > 0) {
            val fps = if (v.frameRate > 0) " @ ${"%.0f".format(v.frameRate)}fps" else ""
            lines += "Resolution: ${v.width}×${v.height}$fps"
            lines += "Video: ${codecName(v)}" + bitrateText(v.bitrate)
        } else lines += "Resolution: –"
        if (a != null) {
            val ch = if (a.channelCount > 0) " ${a.channelCount}ch" else ""
            val sr = if (a.sampleRate > 0) " ${a.sampleRate / 1000}kHz" else ""
            lines += "Audio: ${codecName(a)}$ch$sr" + bitrateText(a.bitrate)
        }
        val est = bandwidthMeter.bitrateEstimate
        if (est > 0) lines += "Network speed: ${"%.1f".format(est / 1_000_000.0)} Mbps"
        lines += "Buffer: ${"%.1f".format(player.totalBufferedDuration / 1000.0)} s  ·  ${currentLinkText()}"
        return lines
    }

    private fun bitrateText(b: Int) = if (b > 0) " · ${"%.2f".format(b / 1_000_000.0)} Mbps" else ""

    private fun codecName(f: Format): String {
        val m = f.sampleMimeType ?: f.codecs ?: return "unknown"
        return when (m) {
            MimeTypes.VIDEO_H264 -> "H.264"
            MimeTypes.VIDEO_H265 -> "H.265/HEVC"
            MimeTypes.VIDEO_VP9 -> "VP9"
            MimeTypes.VIDEO_AV1 -> "AV1"
            MimeTypes.AUDIO_AAC -> "AAC"
            MimeTypes.AUDIO_AC3 -> "Dolby AC3"
            MimeTypes.AUDIO_E_AC3 -> "Dolby E-AC3"
            MimeTypes.AUDIO_MPEG -> "MP3"
            MimeTypes.AUDIO_OPUS -> "Opus"
            else -> m.substringAfter('/')
        }
    }

    fun videoOptions(): List<TrackOption> {
        val overridden = player.trackSelectionParameters.overrides.keys.any { it.type == C.TRACK_TYPE_VIDEO }
        val opts = ArrayList<TrackOption>()
        for (g in player.currentTracks.groups) {
            if (g.type != C.TRACK_TYPE_VIDEO) continue
            for (i in 0 until g.length) {
                if (!g.isTrackSupported(i)) continue
                val f = g.getTrackFormat(i)
                val h = if (f.height > 0) "${f.height}p" else "Track ${i + 1}"
                opts += TrackOption(h + bitrateText(f.bitrate), g.mediaTrackGroup, i, overridden && g.isTrackSelected(i))
            }
        }
        opts.sortByDescending { it.group?.getFormat(it.index)?.height ?: 0 }
        val list = ArrayList<TrackOption>()
        list += TrackOption("Auto (adaptive)", null, -1, !overridden)
        list += opts
        return list
    }

    fun audioOptions(): List<TrackOption> {
        val list = ArrayList<TrackOption>()
        for (g in player.currentTracks.groups) {
            if (g.type != C.TRACK_TYPE_AUDIO) continue
            for (i in 0 until g.length) {
                if (!g.isTrackSupported(i)) continue
                val f = g.getTrackFormat(i)
                val name = f.label ?: f.language?.let { java.util.Locale(it).displayLanguage } ?: "Audio ${list.size + 1}"
                val ch = if (f.channelCount > 0) " (${f.channelCount}ch)" else ""
                list += TrackOption(name + ch, g.mediaTrackGroup, i, g.isTrackSelected(i))
            }
        }
        return list
    }

    fun select(type: Int, option: TrackOption) {
        val b = player.trackSelectionParameters.buildUpon()
        val group = option.group
        if (group == null) b.clearOverridesOfType(type)
        else b.setOverrideForType(TrackSelectionOverride(group, option.index))
        player.trackSelectionParameters = b.build()
        _tracksVersion.value++
    }
}
