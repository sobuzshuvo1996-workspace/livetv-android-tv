package com.sobuz.livetv.player

import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * "Even volume": a gentle compressor + limiter so loud and quiet channels sound alike.
 * "Night mode": stronger compression — quiet speech louder, sudden bangs softer.
 * Uses DynamicsProcessing on Android 9+, LoudnessEnhancer on older boxes.
 */
class AudioFx {
    private var session = 0
    private var even = true
    private var night = false
    private var dp: Any? = null
    private var le: LoudnessEnhancer? = null

    fun attach(sessionId: Int) {
        if (sessionId == session) return
        release()
        session = sessionId
        apply()
    }

    fun update(even: Boolean, night: Boolean) {
        this.even = even
        this.night = night
        release()
        apply()
    }

    private fun apply() {
        if (session == 0 || (!even && !night)) return
        runCatching {
            if (Build.VERSION.SDK_INT >= 28) dp = Dp.create(session, night)
            else le = LoudnessEnhancer(session).apply {
                setTargetGain(if (night) 700 else 350)
                enabled = true
            }
        }
    }

    fun release() {
        runCatching { if (Build.VERSION.SDK_INT >= 28) Dp.release(dp) }
        dp = null
        runCatching { le?.release() }
        le = null
    }

    @RequiresApi(28)
    private object Dp {
        fun create(session: Int, night: Boolean): Any {
            val ratio = if (night) 6f else 3f
            val threshold = if (night) -38f else -28f
            val makeUp = if (night) 10f else 6f
            val b = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2,
                false, 0, true, 1, false, 0, true,
            )
            val mbc = DynamicsProcessing.Mbc(true, true, 1)
            mbc.setBand(0, DynamicsProcessing.MbcBand(true, 20000f, 8f, 250f, ratio, threshold, 8f, -90f, 1f, 0f, makeUp))
            b.setMbcAllChannelsTo(mbc)
            b.setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 10f, -3f, 0f))
            return DynamicsProcessing(0, session, b.build()).apply { enabled = true }
        }

        fun release(dp: Any?) { (dp as? DynamicsProcessing)?.release() }
    }
}
