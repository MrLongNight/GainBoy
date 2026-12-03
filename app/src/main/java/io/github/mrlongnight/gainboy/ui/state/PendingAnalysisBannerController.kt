package io.github.mrlongnight.gainboy.ui.state

import android.content.Context
import io.github.mrlongnight.gainboy.data.PendingAnalysisCounter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Recomputes pending titles after library reloads and when batch work stops. */
internal class PendingAnalysisBannerController(
    context: Context,
    scope: CoroutineScope,
    libraryState: StateFlow<AudioLibraryState>,
    playerState: StateFlow<PlayerUiState>,
    batchState: StateFlow<SetAnalysisBatchUiState>,
    private val onPendingCount: (Int?) -> Unit
) {
    private val counter = PendingAnalysisCounter(context)
    private var memory = PendingAnalysisBannerMemory()

    init {
        scope.launch {
            combine(libraryState, playerState, batchState) { library, player, batch ->
                Triple(library, player.hasAudioPermission, batch.isRunning)
            }.collectLatest { (library, hasPermission, batchRunning) ->
                if (!hasPermission || !library.loaded || library.loading || batchRunning) {
                    onPendingCount(null)
                    return@collectLatest
                }
                val count = counter.countPending(library.tracks)
                memory = PendingAnalysisBannerPolicy.onCount(memory, count)
                onPendingCount(PendingAnalysisBannerPolicy.visibleCount(memory))
            }
        }
    }

    fun dismiss() {
        memory = PendingAnalysisBannerPolicy.dismiss(memory)
        onPendingCount(PendingAnalysisBannerPolicy.visibleCount(memory))
    }
}
