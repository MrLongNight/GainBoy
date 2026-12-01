package io.github.mrlongnight.gainboy.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import io.github.mrlongnight.gainboy.ui.state.PlayerTab
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors

@Composable
fun AppRoot(viewModel: PlayerViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    Scaffold(
        containerColor = GainBoyColors.Background,
        bottomBar = {
            Column {
                if (state.activeTab == PlayerTab.RACK) {
                    MiniPlayerBar(state, viewModel)
                }
                NavigationBar(containerColor = GainBoyColors.Card) {
                    NavigationBarItem(
                        selected = state.activeTab == PlayerTab.DECK,
                        onClick = { viewModel.setActiveTab(PlayerTab.DECK) },
                        icon = { Text("♫") },
                        label = { Text("DECK") }
                    )
                    NavigationBarItem(
                        selected = state.activeTab == PlayerTab.RACK,
                        onClick = { viewModel.setActiveTab(PlayerTab.RACK) },
                        icon = { Text("▤") },
                        label = { Text("RACK") }
                    )
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).statusBarsPadding()) {
            if (state.activeTab == PlayerTab.RACK) {
                RackScreen(state, viewModel)
            } else {
                PlayerScreen(state, viewModel)
            }
        }
    }
}
