package com.sobuz.livetv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
