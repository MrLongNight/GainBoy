package io.github.mrlongnight.gainboy.ui.state

import android.content.Context
import androidx.work.WorkInfo
import androidx.work.WorkManager
import io.github.mrlongnight.gainboy.worker.SetAnalysisBatchWork
import io.github.mrlongnight.gainboy.worker.SetAnalysisLogReporter
import io.github.mrlongnight.gainboy.worker.SetAnalysisBatchWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class SetAnalysisBatchUiState(
    val hasWork: Boolean = false,
    val isQueued: Boolean = false,
    val isRunning: Boolean = false,
    val completed: Int = 0,
    val total: Int = 0,
    val succeeded: Int = 0,
    val failed: Int = 0,
    val percent: Int = 0,
    val trackPercent: Int = 0,
    val phase: String = "",
    val currentTitle: String = ""
) {
    val isActive: Boolean get() = isQueued || isRunning
}

/** WorkManager-backed state and controls for the single unique batch analysis. */
class SetAnalysisBatchController(
    context: Context,
    private val scope: CoroutineScope
) {
    private val appContext = context.applicationContext
    private val workManager = WorkManager.getInstance(appContext)

    val state: StateFlow<SetAnalysisBatchUiState> =
        workManager.getWorkInfosForUniqueWorkFlow(SetAnalysisBatchWorker.UNIQUE_WORK_NAME)
            .map(::toUiState)
            .stateIn(scope, SharingStarted.Eagerly, SetAnalysisBatchUiState())

    /** Wait for the permission-gated library refresh before scanning missing cache entries. */
    fun startMissingOnlyAfterLibraryLoad(libraryState: StateFlow<AudioLibraryState>) {
        scope.launch {
            SetAnalysisLogReporter.batchEvent(appContext, "waiting_for_library")
            try {
                libraryState.first { it.loaded && !it.loading }
                SetAnalysisLogReporter.batchEvent(appContext, "library_ready_enqueue_missing")
                SetAnalysisBatchWork.enqueueMissing(appContext)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                SetAnalysisLogReporter.batchEvent(appContext, "startup_wait_cancelled")
                throw cancelled
            } catch (failure: Exception) {
                SetAnalysisLogReporter.batchFailure(
                    appContext, "wait_for_library", "startup-controller", failure
                )
            }
        }
    }

    /** Replace the current batch and analyze every visible set, including cached sets. */
    fun forceReanalysis() {
        SetAnalysisBatchWork.enqueueFullReanalysis(appContext)
    }

    fun cancel() {
        SetAnalysisBatchWork.cancel(appContext)
    }

    private fun toUiState(infos: List<WorkInfo>): SetAnalysisBatchUiState {
        val active = infos.firstOrNull {
            it.state == WorkInfo.State.ENQUEUED ||
                it.state == WorkInfo.State.RUNNING ||
                it.state == WorkInfo.State.BLOCKED
        }
        val info = active ?: infos.lastOrNull() ?: return SetAnalysisBatchUiState()
        val completed = info.outputData.getInt(
            SetAnalysisBatchWorker.KEY_PROGRESS_COMPLETED,
            info.progress.getInt(SetAnalysisBatchWorker.KEY_PROGRESS_COMPLETED, 0)
        )
        val succeeded = info.outputData.getInt(
            SetAnalysisBatchWorker.KEY_PROGRESS_SUCCEEDED,
            info.progress.getInt(SetAnalysisBatchWorker.KEY_PROGRESS_SUCCEEDED, 0)
        )
        val failed = info.outputData.getInt(
            SetAnalysisBatchWorker.KEY_PROGRESS_FAILED,
            info.progress.getInt(SetAnalysisBatchWorker.KEY_PROGRESS_FAILED, 0)
        )
        val total = info.outputData.getInt(
            SetAnalysisBatchWorker.KEY_PROGRESS_TOTAL,
            info.progress.getInt(SetAnalysisBatchWorker.KEY_PROGRESS_TOTAL, 0)
        )
        val percent = info.outputData.getInt(
            SetAnalysisBatchWorker.KEY_PROGRESS_PERCENT,
            info.progress.getInt(SetAnalysisBatchWorker.KEY_PROGRESS_PERCENT, 0)
        )
        val trackPercent = info.outputData.getInt(
            SetAnalysisBatchWorker.KEY_PROGRESS_TRACK_PERCENT,
            info.progress.getInt(SetAnalysisBatchWorker.KEY_PROGRESS_TRACK_PERCENT, 0)
        )
        val title = info.outputData.getString(SetAnalysisBatchWorker.KEY_PROGRESS_TITLE)
            ?: info.progress.getString(SetAnalysisBatchWorker.KEY_PROGRESS_TITLE).orEmpty()
        val queued = info.state == WorkInfo.State.ENQUEUED || info.state == WorkInfo.State.BLOCKED
        val running = info.state == WorkInfo.State.RUNNING
        val phase = when (info.state) {
            WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> PHASE_QUEUED
            WorkInfo.State.RUNNING -> info.progress.getString(SetAnalysisBatchWorker.KEY_PROGRESS_PHASE)
                ?: PHASE_RUNNING
            WorkInfo.State.SUCCEEDED -> info.outputData.getString(SetAnalysisBatchWorker.KEY_PROGRESS_PHASE)
                ?: PHASE_COMPLETE
            WorkInfo.State.FAILED -> PHASE_FAILED
            WorkInfo.State.CANCELLED -> PHASE_CANCELLED
        }
        return SetAnalysisBatchUiState(
            hasWork = true,
            isQueued = queued,
            isRunning = running,
            completed = completed.coerceAtLeast(0),
            total = total.coerceAtLeast(0),
            succeeded = succeeded.coerceAtLeast(0),
            failed = failed.coerceAtLeast(0),
            percent = percent.coerceIn(0, 100),
            trackPercent = trackPercent.coerceIn(0, 100),
            phase = phase,
            currentTitle = title
        )
    }

    private companion object {
        const val PHASE_QUEUED = "queued"
        const val PHASE_RUNNING = "running"
        const val PHASE_COMPLETE = "complete"
        const val PHASE_FAILED = "failed"
        const val PHASE_CANCELLED = "cancelled"
    }
}
