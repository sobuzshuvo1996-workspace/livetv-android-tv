package com.sobuz.livetv

import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModelProvider
import androidx.media3.common.util.UnstableApi
import com.sobuz.livetv.player.PlayerController
import com.sobuz.livetv.ui.HomeScreen
import com.sobuz.livetv.ui.IntroScreen
import com.sobuz.livetv.ui.LiveTvTheme
import com.sobuz.livetv.ui.PlayerScreen
import com.sobuz.livetv.ui.SearchScreen
import com.sobuz.livetv.ui.SettingsScreen
import com.sobuz.livetv.ui.UiPrefs

@OptIn(UnstableApi::class)
class MainActivity : ComponentActivity() {

    private lateinit var controller: PlayerController
    private lateinit var vm: TvViewModel
    private val isTv by lazy { packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        controller = PlayerController(this)
        vm = ViewModelProvider(this)[TvViewModel::class.java]
        // Full-screen (hide status / navigation bars on phones; swipe from the edge to show them)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent {
            LiveTvTheme {
                LaunchedEffect(vm.quality) { controller.applyQuality(vm.quality) }
                LaunchedEffect(vm.lite) { UiPrefs.lite = vm.lite }
                DisposableEffect(vm) {
                    controller.onDead = { ch -> vm.markChannelDead(ch) }
                    controller.onStreamFailed = { url -> vm.markDead(url) }
                    onDispose {
                        controller.onDead = null
                        controller.onStreamFailed = null
                    }
                }
                if (!vm.introDone) {
                    IntroScreen(withSound = vm.introSound, onFinish = { vm.finishIntro() })
                } else Crossfade(targetState = vm.screen, animationSpec = tween(if (vm.lite) 0 else 220), label = "screen") { screen ->
                    when (screen) {
                        Screen.HOME -> HomeScreen(vm)
                        Screen.PLAYER -> PlayerScreen(vm, controller)
                        Screen.SETTINGS -> SettingsScreen(vm, onApplyQuality = { controller.applyQuality(it) })
                        Screen.SEARCH -> SearchScreen(vm)
                    }
                }
            }
        }
    }

    /** Phones/tablets: pressing Home while watching keeps the video in a small window. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= 26 && !isTv && vm.screen == Screen.PLAYER) {
            runCatching {
                enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build())
            }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        vm.inPip = isInPictureInPictureMode
    }

    override fun onDestroy() {
        controller.release()
        super.onDestroy()
    }
}
