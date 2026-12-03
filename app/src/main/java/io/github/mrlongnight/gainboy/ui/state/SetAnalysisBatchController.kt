package io.github.mrlongnight.gainboy.ui.state

import android.content.Context
import androidx.work.WorkInfo
import androidx.work.WorkManager
import io.github.mrlongnight.gainboy.worker.SetAnalysisBatchWork
import io.github.mrlongnight.gainboy.worker.SetAnalysisBatchWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class SetAnalysisBatchUiState(
    val hasWork: Boolean = false,
    val isRunning: Boolean = false,
    val completed: Int = 0,
    val total: Int = 0,
    val percent: Int = 0,
    val currentTitle: String = ""
)

/** WorkManager-backed state and controls for the single unique batch analysis. */
class SetAnalysisBatchController(
    context: Context,
    scope: CoroutineScope
) {
    private val appContext = context.applicationContext
    private val workManager = WorkManager.getInstance(appContext)

    val state: StateFlow<SetAnalysisBatchUiState> =
        workManager.getWorkInfosForUniqueWorkFlow(SetAnalysisBatchWorker.UNIQUE_WORK_NAME)
            .map(::toUiState)
            .stateIn(scope, SharingStarted.WhileSubscribed(5_000), SetAnalysisBatchUiState())

    fun start() {
        SetAnalysisBatchWork.enqueue(appContext)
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
        val total = info.outputData.getInt(
            SetAnalysisBatchWorker.KEY_PROGRESS_TOTAL,
            info.progress.getInt(SetAnalysisBatchWorker.KEY_PROGRESS_TOTAL, 0)
        )
        val percent = info.outputData.getInt(
            SetAnalysisBatchWorker.KEY_PROGRESS_PERCENT,
            info.progress.getInt(SetAnalysisBatchWorker.KEY_PROGRESS_PERCENT, 0)
        )
        val title = info.outputData.getString(SetAnalysisBatchWorker.KEY_PROGRESS_TITLE)
            ?: info.progress.getString(SetAnalysisBatchWorker.KEY_PROGRESS_TITLE).orEmpty()
        return SetAnalysisBatchUiState(
            hasWork = true,
            isRunning = active != null,
            completed = completed.coerceAtLeast(0),
            total = total.coerceAtLeast(0),
            percent = percent.coerceIn(0, 100),
            currentTitle = title
        )
    }
}
