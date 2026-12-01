package io.github.mrlongnight.gainboy.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import io.github.mrlongnight.gainboy.ui.screens.AppRoot
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel
import io.github.mrlongnight.gainboy.ui.theme.GainBoyTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val viewModel = ViewModelProvider(this)[PlayerViewModel::class.java]
        lifecycle.addObserver(LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.setUiForeground(true)
                Lifecycle.Event.ON_RESUME -> viewModel.refreshAudioPermission()
                Lifecycle.Event.ON_STOP -> viewModel.setUiForeground(false)
                else -> Unit
            }
        })
        setContent {
            GainBoyTheme {
                AppRoot(viewModel)
            }
        }
    }
}
