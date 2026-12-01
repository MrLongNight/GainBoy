package io.github.mrlongnight.gainboy.ui.state

import androidx.media3.common.C
import androidx.media3.common.Player

/** Maps Media3's current snapshot, including its real queue, into slow UI state. */
internal object PlayerUiStateMapper {
    fun merge(current: PlayerUiState, player: Player): PlayerUiState {
        val item = player.currentMediaItem
        val duration = player.duration.takeIf { it != C.TIME_UNSET }?.coerceAtLeast(0L) ?: 0L
        val queueIndex = player.currentMediaItemIndex.takeIf { it in 0 until player.mediaItemCount } ?: -1
        val queue = ArrayList<QueueTrack>(player.mediaItemCount)
        var index = 0
        while (index < player.mediaItemCount) {
            val queuedItem = player.getMediaItemAt(index)
            queue += QueueTrack(
                mediaId = queuedItem.mediaId,
                title = queuedItem.mediaMetadata.title?.toString()
                    ?.takeIf { it.isNotBlank() } ?: queuedItem.mediaId,
                uri = queuedItem.localConfiguration?.uri?.toString(),
                durationMs = if (index == queueIndex) duration else 0L
            )
            index++
        }
        return current.copy(
            trackTitle = item?.mediaMetadata?.title?.toString() ?: item?.mediaId ?: "No track selected",
            trackArtist = item?.mediaMetadata?.artist?.toString().orEmpty(),
            currentTrackUri = item?.localConfiguration?.uri?.toString(),
            durationMs = duration,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            isPlaying = player.isPlaying,
            queueIndex = queueIndex,
            queue = queue
        )
    }
}
