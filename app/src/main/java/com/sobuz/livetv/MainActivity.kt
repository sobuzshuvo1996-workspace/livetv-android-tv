package com.sobuz.livetv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.annotation.OptIn
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.util.UnstableApi
import com.sobuz.livetv.player.PlayerController
import com.sobuz.livetv.ui.HomeScreen
import com.sobuz.livetv.ui.LiveTvTheme
import com.sobuz.livetv.ui.PlayerScreen
import com.sobuz.livetv.ui.SettingsScreen

@OptIn(UnstableApi::class)
class MainActivity : ComponentActivity() {

    private lateinit var controller: PlayerController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        controller = PlayerController(this)
        // Full-screen on phones too (hide status / navigation bars; swipe from edge to show)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent {
            LiveTvTheme {
                val vm: TvViewModel = viewModel()
                when (vm.screen) {
                    Screen.HOME -> HomeScreen(vm, onOpenSettings = { vm.screen = Screen.SETTINGS })
                    Screen.PLAYER -> PlayerScreen(vm, controller)
                    Screen.SETTINGS -> SettingsScreen(vm, onBack = { vm.screen = Screen.HOME })
                }
            }
        }
    }

    override fun onDestroy() {
        controller.release()
        super.onDestroy()
    }
}
