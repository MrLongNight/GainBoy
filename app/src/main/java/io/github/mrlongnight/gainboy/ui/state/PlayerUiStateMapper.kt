package io.github.mrlongnight.gainboy.ui.state

import androidx.media3.common.C
import androidx.media3.common.Player

/** Maps Media3's current snapshot into the slow UI state without touching DSP metering. */
internal object PlayerUiStateMapper {
    fun merge(current: PlayerUiState, player: Player): PlayerUiState {
        val item = player.currentMediaItem
        val duration = player.duration.takeIf { it != C.TIME_UNSET }?.coerceAtLeast(0L) ?: 0L
        val queue = buildList {
            var index = 0
            while (index < player.mediaItemCount) {
                val queued = player.getMediaItemAt(index)
                add(
                    QueueTrack(
                        mediaId = queued.mediaId,
                        title = queued.mediaMetadata.title?.toString() ?: queued.mediaId,
                        uri = queued.localConfiguration?.uri?.toString(),
                        durationMs = 0L
                    )
                )
                index++
            }
        }
        return current.copy(
            trackTitle = item?.mediaMetadata?.title?.toString() ?: item?.mediaId ?: "No track selected",
            durationMs = duration,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            isPlaying = player.isPlaying,
            queueIndex = player.currentMediaItemIndex,
            queue = queue
        )
    }
}
