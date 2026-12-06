package com.sobuz.livetv

import android.os.Bundle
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
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.util.UnstableApi
import com.sobuz.livetv.player.PlayerController
import com.sobuz.livetv.ui.HomeScreen
import com.sobuz.livetv.ui.LiveTvTheme
import com.sobuz.livetv.ui.PlayerScreen
import com.sobuz.livetv.ui.SearchScreen
import com.sobuz.livetv.ui.SettingsScreen

@OptIn(UnstableApi::class)
class MainActivity : ComponentActivity() {

    private lateinit var controller: PlayerController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        controller = PlayerController(this)
        // Full-screen (hide status / navigation bars on phones; swipe from the edge to show them)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent {
            LiveTvTheme {
                val vm: TvViewModel = viewModel()
                LaunchedEffect(vm.quality) { controller.applyQuality(vm.quality) }
                DisposableEffect(vm) {
                    controller.onDead = { ch -> vm.markOffline(ch) }
                    onDispose { controller.onDead = null }
                }
                Crossfade(targetState = vm.screen, animationSpec = tween(180), label = "screen") { screen ->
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

    override fun onDestroy() {
        controller.release()
        super.onDestroy()
    }
}
