package io.github.mrlongnight.gainboy.data

import android.content.Context
import android.os.Build
import android.util.Log
import io.github.mrlongnight.gainboy.BuildConfig
import java.io.File
import java.util.concurrent.Executors

/**
 * Process-wide pipeline logger. All filesystem writes are serialized on one background thread.
 *
 * Call only from workers or UI/view-model code, never from an audio callback.
 */
object PipelineLog {
    private const val LOG_DIRECTORY = "logs"
    private const val THREAD_NAME = "GainBoy-PipelineLog"
    private const val TAG = "GainBoyPipelineLog"

    private val lock = Any()
    private val writer = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, THREAD_NAME).apply { isDaemon = true }
    }
    private var store: PipelineLogStore? = null

    fun record(context: Context, event: String) {
        val destination = store(context)
        val line = PipelineLogFormatter.formatRecord(System.currentTimeMillis(), event)
        writer.execute {
            try {
                destination.append(line)
            } catch (failure: Exception) {
                Log.w(TAG, "Could not write pipeline log entry", failure)
            }
        }
    }

    /** Existing log files, oldest first, for sharing outside the app. */
    fun logFiles(context: Context): List<File> {
        val directory = directory(context)
        return listOf(
            File(directory, PipelineLogStore.PREVIOUS_FILE_NAME),
            File(directory, PipelineLogStore.CURRENT_FILE_NAME)
        ).filter { it.isFile }
    }

    private fun store(context: Context): PipelineLogStore = synchronized(lock) {
        store ?: run {
            val header = PipelineLogFormatter.formatHeader(
                versionName = BuildConfig.VERSION_NAME,
                versionCode = BuildConfig.VERSION_CODE,
                device = Build.MODEL ?: "unknown",
                androidVersion = Build.VERSION.RELEASE ?: "unknown"
            )
            PipelineLogStore(directory(context), header).also { store = it }
        }
    }

    private fun directory(context: Context): File =
        File(context.applicationContext.filesDir, LOG_DIRECTORY)
}
