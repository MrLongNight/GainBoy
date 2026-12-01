package io.github.mrlongnight.gainboy.ui.state

import android.content.Context
import android.net.Uri
import android.util.Log
import io.github.mrlongnight.gainboy.data.CalibrationToneFile
import io.github.mrlongnight.gainboy.data.CalibrationTonePlan
import io.github.mrlongnight.gainboy.dsp.model.DspMetering
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.service.DspEngineBridge
import java.io.File
import java.util.Locale
import kotlin.math.log10
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Manages reference-tone settings and records gain/output measurements outside the audio callback. */
internal class CalibrationController(context: Context, private val scope: CoroutineScope) {
    private val appContext = context.applicationContext
    private val gainSumsDb = DoubleArray(CalibrationTonePlan.tones.size)
    private val maximumGainDb = FloatArray(CalibrationTonePlan.tones.size)
    private val maximumOutputPeak = FloatArray(CalibrationTonePlan.tones.size)
    private val sampleCounts = IntArray(CalibrationTonePlan.tones.size)
    private var startJob: Job? = null
    private var samplingJob: Job? = null
    private var originalSettings: DspSettings? = null
    private var samplingStarted = false
    var isRunning: Boolean = false
        private set

    fun start(
        settings: DspSettings,
        positionProvider: () -> Long,
        isPlayingProvider: () -> Boolean,
        meteringProvider: () -> DspMetering,
        onStarted: (Uri, DspSettings) -> Unit,
        onFailure: () -> Unit
    ) {
        if (isRunning) return
        isRunning = true
        originalSettings = settings
        resetMeasurements()
        startJob = scope.launch {
            try {
                val uri = withContext(Dispatchers.IO) { CalibrationToneFile.create(appContext) }
                if (!isRunning) return@launch
                val calibrationSettings = settings.copy(
                    masterBypass = false,
                    preGainDb = 0f,
                    outputTrimDb = 0f,
                    autoLevel = settings.autoLevel.copy(enabled = true),
                    limiter = settings.limiter.copy(
                        enabled = true, ceilingDbtp = -0.1f, driveDb = 0f, makeupDb = 0f
                    ),
                    advancedDspEnabled = false
                )
                DspEngineBridge.setSettings(calibrationSettings)
                samplingStarted = true
                samplingJob = scope.launch {
                    while (isActive && isRunning) {
                        if (isPlayingProvider()) {
                            val index = CalibrationTonePlan.toneIndexAtPosition(positionProvider())
                            if (index >= 0) accumulate(index, meteringProvider())
                        }
                        delay(SAMPLE_INTERVAL_MILLIS)
                    }
                }
                onStarted(uri, calibrationSettings)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                finish()
                onFailure()
            }
        }
    }

    /** Stops once, restores the exact settings snapshot and writes a partial or complete report. */
    fun finish(): DspSettings? {
        if (!isRunning) return null
        isRunning = false
        startJob?.cancel()
        startJob = null
        samplingJob?.cancel()
        samplingJob = null
        val restore = originalSettings
        originalSettings = null
        if (restore != null) DspEngineBridge.setSettings(restore)
        if (samplingStarted) {
            samplingStarted = false
            val sums = gainSumsDb.copyOf()
            val gains = maximumGainDb.copyOf()
            val peaks = maximumOutputPeak.copyOf()
            val counts = sampleCounts.copyOf()
            scope.launch(Dispatchers.IO) { writeReport(sums, gains, peaks, counts) }
        }
        return restore
    }

    private fun accumulate(index: Int, meter: DspMetering) {
        val gain = meter.agcGainDb
        val peak = maxOf(meter.outputPeakL, meter.outputPeakR)
        if (!gain.isFinite() || !peak.isFinite()) return
        gainSumsDb[index] += gain.toDouble()
        maximumGainDb[index] = maxOf(maximumGainDb[index], gain)
        maximumOutputPeak[index] = maxOf(maximumOutputPeak[index], peak)
        sampleCounts[index]++
    }

    private fun writeReport(sums: DoubleArray, gains: FloatArray, peaks: FloatArray, counts: IntArray) {
        val file = File(appContext.cacheDir, REPORT_FILE_NAME)
        val report = buildString {
            appendLine("GainBoy 3x3 calibration")
            appendLine("Auto-Loudness: enabled; limiter true-peak ceiling: -0.1 dBTP")
            appendLine("Gain source: DspMetering.agcGainDb; output peak source: post-limiter DspMetering")
            CalibrationTonePlan.tones.forEachIndexed { index, tone ->
                val count = counts[index]
                val averageGain = if (count > 0) String.format(Locale.US, "%+.2f", sums[index] / count) else "n/a"
                val maximumGain = if (count > 0) String.format(Locale.US, "%+.2f", gains[index]) else "n/a"
                val peakDbfs = if (count > 0 && peaks[index] > 0f) {
                    String.format(Locale.US, "%+.2f", 20f * log10(peaks[index]))
                } else "n/a"
                appendLine(
                    String.format(
                        Locale.US,
                        "level=%+.0f dBFS, frequency=%d Hz, average_gain=%s dB, maximum_gain=%s dB, output_peak=%s dBFS, samples=%d",
                        tone.levelDbfs, tone.frequencyHz, averageGain, maximumGain, peakDbfs, count
                    )
                )
            }
        }
        runCatching { file.writeText(report) }
            .onSuccess {
                Log.i(LOG_TAG, "Calibration report written to ${file.absolutePath}")
                report.lineSequence().filter { it.startsWith("level=") }.forEach { Log.i(LOG_TAG, it) }
            }
            .onFailure { Log.w(LOG_TAG, "Could not write calibration report", it) }
    }

    private fun resetMeasurements() {
        gainSumsDb.fill(0.0)
        maximumGainDb.fill(Float.NEGATIVE_INFINITY)
        maximumOutputPeak.fill(0f)
        sampleCounts.fill(0)
        samplingStarted = false
    }

    private companion object {
        const val SAMPLE_INTERVAL_MILLIS = 50L
        const val REPORT_FILE_NAME = "gainboy-calibration-log.txt"
        const val LOG_TAG = "GainBoyCalibration"
    }
}
