package io.github.mrlongnight.gainboy.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.getValue
import io.github.mrlongnight.gainboy.ui.screens.AppRoot
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel
import io.github.mrlongnight.gainboy.ui.theme.ColorVariant
import io.github.mrlongnight.gainboy.ui.theme.GainBoyTheme
import io.github.mrlongnight.gainboy.ui.theme.UiStyle
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var notificationPermissionRequested = false

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val viewModel = ViewModelProvider(this)[PlayerViewModel::class.java]
        val notificationPermissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) {
            // A denial must not prevent playback or analysis.
            viewModel.onNotificationPermissionRequestResolved()
        }
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                if (!notificationPermissionRequested) {
                    notificationPermissionRequested = true
                    if (
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        viewModel.onNotificationPermissionRequestResolved()
                    }
                }
                viewModel.setUiForeground(true)
                viewModel.refreshAudioPermission()
                try {
                    awaitCancellation()
                } finally {
                    viewModel.setUiForeground(false)
                }
            }
        }
        setContent {
            val appearance by viewModel.uiAppearanceController.settings.collectAsStateWithLifecycle()
            GainBoyTheme(
                uiStyle = UiStyle.fromStored(appearance.uiStyle),
                colorVariant = ColorVariant.fromStored(appearance.colorVariant)
            ) {
                AppRoot(viewModel)
            }
        }
    }
}
