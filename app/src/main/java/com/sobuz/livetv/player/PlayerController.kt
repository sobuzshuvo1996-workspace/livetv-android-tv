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
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import com.sobuz.livetv.data.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.min

data class TrackOption(val label: String, val group: TrackGroup?, val index: Int, val selected: Boolean)

/**
 * Owns the single ExoPlayer instance, tuned for live HLS/DASH:
 * fast start (1 s), small buffers, adaptive bitrate, endless auto-reconnect.
 */
@UnstableApi
class PlayerController(context: Context) {

    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())

    private val bandwidthMeter = DefaultBandwidthMeter.Builder(appContext)
        .setInitialBitrateEstimate(1_500_000L) // start at a modest rung -> first frame comes fast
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
            /* minBufferMs = */ 12_000,
            /* maxBufferMs = */ 40_000,
            /* bufferForPlaybackMs = */ 1_000,
            /* bufferForPlaybackAfterRebufferMs = */ 2_000,
        )
        .setPrioritizeTimeOverSizeThresholds(true)
        .setBackBuffer(0, false)
        .build()

    private val errorPolicy = DefaultLoadErrorHandlingPolicy(/* minimumLoadableRetryCount = */ 8)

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
        .build()

    private val _buffering = MutableStateFlow(false)
    val buffering: StateFlow<Boolean> = _buffering
    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status
    private val _tracksVersion = MutableStateFlow(0)
    val tracksVersion: StateFlow<Int> = _tracksVersion

    private var current: Channel? = null
    private var retryCount = 0
    private val retryRunnable = Runnable { current?.let { prepare(it) } }

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            _buffering.value = state == Player.STATE_BUFFERING
            if (state == Player.STATE_READY) {
                retryCount = 0
                _status.value = null
            }
            if (state == Player.STATE_ENDED && current != null) {
                // live stream "ended" usually means the server dropped us: reconnect
                scheduleRetry("Stream ended")
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                player.seekToDefaultPosition()
                player.prepare()
                return
            }
            scheduleRetry(error.errorCodeName.removePrefix("ERROR_CODE_").replace('_', ' ').lowercase())
        }

        override fun onTracksChanged(tracks: Tracks) { _tracksVersion.value++ }
        override fun onVideoSizeChanged(videoSize: VideoSize) { _tracksVersion.value++ }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            handler.post {
                val ch = current ?: return@post
                if (player.playerError != null || player.playbackState == Player.STATE_IDLE || retryCount > 0) {
                    handler.removeCallbacks(retryRunnable)
                    _status.value = "Network back – reconnecting…"
                    prepare(ch)
                }
            }
        }
    }

    init {
        player.addListener(listener)
        runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.registerNetworkCallback(
                NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),
                networkCallback,
            )
        }
    }

    fun play(channel: Channel) {
        handler.removeCallbacks(retryRunnable)
        retryCount = 0
        _status.value = null
        current = channel
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().clearOverrides().build()
        prepare(channel)
    }

    fun stop() {
        handler.removeCallbacks(retryRunnable)
        current = null
        _status.value = null
        player.stop()
        player.clearMediaItems()
    }

    fun release() {
        stop()
        runCatching {
            (appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager)
                .unregisterNetworkCallback(networkCallback)
        }
        player.release()
    }

    private fun scheduleRetry(reason: String) {
        if (current == null) return
        retryCount++
        val delay = min(1_000L shl min(retryCount - 1, 4), 15_000L) // 1,2,4,8,15,15…
        _status.value = "Connection problem ($reason) – retrying in ${delay / 1000}s (try $retryCount)"
        handler.removeCallbacks(retryRunnable)
        handler.postDelayed(retryRunnable, delay)
    }

    private fun prepare(ch: Channel) {
        val headers = HashMap<String, String>()
        ch.referrer?.let { headers["Referer"] = it; headers["Origin"] = it.trimEnd('/') }
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(ch.userAgent ?: DEFAULT_UA)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(8_000)
            .setReadTimeoutMs(10_000)
            .setKeepPostFor302Redirects(true)
            .setDefaultRequestProperties(headers)
        val sourceFactory = DefaultMediaSourceFactory(DefaultDataSource.Factory(appContext, http))
            .setLoadErrorHandlingPolicy(errorPolicy)

        val item = MediaItem.Builder()
            .setUri(ch.url)
            .apply { mimeFor(ch.url)?.let { setMimeType(it) } }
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
        val buf = player.totalBufferedDuration
        lines += "Buffer: ${"%.1f".format(buf / 1000.0)} s"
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

    companion object {
        const val DEFAULT_UA =
            "Mozilla/5.0 (Linux; Android 10; Android TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"
    }
}
