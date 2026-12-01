package io.github.mrlongnight.gainboy.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.mrlongnight.gainboy.ui.controls.TactileChip
import io.github.mrlongnight.gainboy.ui.state.PlayerUiState
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors

/** Compact transport strip kept visible above the navigation bar while editing the Rack. */
@Composable
fun MiniPlayerBar(state: PlayerUiState, viewModel: PlayerViewModel) {
    Surface(color = GainBoyColors.Card, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                state.trackTitle,
                modifier = Modifier.weight(1f),
                color = GainBoyColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            TactileChip("PREV", onClick = viewModel::previous)
            TactileChip(
                if (state.isPlaying) "Ⅱ" else "PLAY",
                active = true,
                play = state.isPlaying,
                onClick = viewModel::playPause
            )
            TactileChip("NEXT", onClick = viewModel::next)
        }
    }
}
