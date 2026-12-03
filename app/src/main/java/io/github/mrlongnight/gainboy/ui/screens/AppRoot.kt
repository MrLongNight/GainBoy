package io.github.mrlongnight.gainboy.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.mrlongnight.gainboy.ui.state.PlayerTab
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors

@Composable
fun AppRoot(viewModel: PlayerViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val showingSettings = state.activeTab == PlayerTab.SETTINGS

    Scaffold(
        containerColor = GainBoyColors.Background,
        topBar = {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        viewModel.setActiveTab(
                            if (showingSettings) PlayerTab.PLAYER else PlayerTab.SETTINGS
                        )
                    }
                ) {
                    Icon(
                        imageVector = if (showingSettings) Icons.Filled.ArrowBack else Icons.Filled.Settings,
                        contentDescription = null,
                        tint = GainBoyColors.Olive
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (showingSettings) "ZURÜCK" else "EINSTELLUNGEN",
                        color = GainBoyColors.Olive
                    )
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (showingSettings) {
                SettingsScreen(state, viewModel)
            } else {
                PlayerScreen(state, viewModel)
            }
        }
    }
}
