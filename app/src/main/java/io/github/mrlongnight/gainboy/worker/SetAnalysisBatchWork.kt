package io.github.mrlongnight.gainboy.worker

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf

/** Unique work prevents overlapping scans; explicit full scans replace a previous batch. */
object SetAnalysisBatchWork {
    fun enqueueMissing(context: Context) {
        enqueue(context, forceReanalysis = false)
    }
    fun enqueueFullReanalysis(context: Context) {
        enqueue(context, forceReanalysis = true)
    }
    private fun enqueue(context: Context, forceReanalysis: Boolean) {
        SetAnalysisLogReporter.batchEvent(
            context.applicationContext,
            "enqueue_requested",
            "mode=" + (if (forceReanalysis) "full_reanalysis" else "missing_only") +
                " policy=" + (if (forceReanalysis) "REPLACE" else "KEEP")
        )
        val request = OneTimeWorkRequestBuilder<SetAnalysisBatchWorker>()
            .setInputData(workDataOf(SetAnalysisBatchWorker.KEY_FORCE_REANALYSIS to forceReanalysis))
            .build()
        try {
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                SetAnalysisBatchWorker.UNIQUE_WORK_NAME,
                if (forceReanalysis) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                request
            )
        } catch (failure: Exception) {
            SetAnalysisLogReporter.batchFailure(
                context.applicationContext, "enqueue_work", "batch-enqueue", failure
            )
            throw failure
        }
    }
    fun cancel(context: Context) {
        SetAnalysisLogReporter.batchEvent(context.applicationContext, "cancel_requested")
        try {
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork(SetAnalysisBatchWorker.UNIQUE_WORK_NAME)
        } catch (failure: Exception) {
            SetAnalysisLogReporter.batchFailure(
                context.applicationContext, "cancel_work", "batch-cancel", failure
            )
            throw failure
        }
    }
}
