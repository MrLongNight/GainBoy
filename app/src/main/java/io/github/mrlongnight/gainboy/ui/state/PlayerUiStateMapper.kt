package io.github.mrlongnight.gainboy.ui.state

import androidx.media3.common.C
import androidx.media3.common.Player

/** Maps Media3's current snapshot into the slow UI state without touching DSP metering. */
internal object PlayerUiStateMapper {
    fun merge(current: PlayerUiState, player: Player): PlayerUiState {
        val item = player.currentMediaItem
        val duration = player.duration.takeIf { it != C.TIME_UNSET }?.coerceAtLeast(0L) ?: 0L
        return current.copy(
            trackTitle = item?.mediaMetadata?.title?.toString() ?: item?.mediaId ?: "No track selected",
            trackArtist = item?.mediaMetadata?.artist?.toString().orEmpty(),
            currentTrackUri = item?.localConfiguration?.uri?.toString(),
            durationMs = duration,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            isPlaying = player.isPlaying,
            queueIndex = -1,
            queue = emptyList()
        )
    }
}
