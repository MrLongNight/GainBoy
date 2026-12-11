package io.github.mrlongnight.gainboy

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class SetAnalysisUiArchitectureAuditTest {

    @Test
    fun pcm16ProfilingSamplesFilterAndEnergyWorkAtSparseFrameIntervals() {
        val root = projectRoot()
        val accumulator = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp/LoudnessAccumulator.kt").readText()
        val profiler = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp/PcmAccumulationProfiler.kt").readText()
        val decodeLoop = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAnalyzerDecodeLoop.kt").readText()
        val reporter = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/worker/SetAnalysisLogReporter.kt").readText()
        val filter = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp/BiquadFilter.kt").readText()
        val analyzer = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAudioAnalyzer.kt").readText()

        assertTrue("API 33+ selects fused filter arithmetic while older Android retains the portable path",
            analyzer.contains("Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU") &&
                accumulator.contains("withFusedMultiplyAdd") && filter.contains("Math.fma"))
        assertTrue("PCM16 profiling samples the filter and energy-window stages separately",
            accumulator.contains("pcmProfiler.shouldSample(frameCount)") &&
                accumulator.contains("pcmProfiler.recordFilter") &&
                accumulator.contains("pcmProfiler.recordEnergy"))
        assertTrue("Profiling samples sparsely rather than timing every PCM frame",
            profiler.contains("DEFAULT_SAMPLE_INTERVAL_FRAMES = 4_096L"))
        assertTrue("Decode loop publishes snapshots after PCM buffers",
            decodeLoop.contains("diagnostics.recordPcmProfile(accumulator.pcmProfileSnapshot())"))
        assertTrue("Heartbeat and completion logs expose both sampled timing buckets",
            reporter.contains("pcmFilterSampledUs=") &&
                reporter.contains("pcmEnergySampledUs="))
    }

    @Test
    fun batchAnalysisUiExposesCurrentTrackProgressSeparatelyFromOverallBatchProgress() {
        val root = projectRoot()
        val controller = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/SetAnalysisBatchController.kt").readText()
        val worker = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/worker/SetAnalysisBatchWorker.kt").readText()
        val settings = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/SettingsScreen.kt").readText()

        assertTrue("Batch UI state must expose and forward the current track percentage",
            controller.contains("val trackPercent: Int = 0") &&
                controller.contains("KEY_PROGRESS_TRACK_PERCENT") &&
                controller.contains("trackPercent = trackPercent.coerceIn(0, 100)"))
        assertTrue("The worker must publish current-track and overall batch percentages independently",
            worker.contains("KEY_PROGRESS_TRACK_PERCENT to trackPercent") &&
                worker.contains("KEY_PROGRESS_PERCENT to percent"))
        assertTrue("Settings must display current-track progress separately from overall batch progress",
            settings.contains("batchState.trackPercent") &&
                settings.contains("Aktueller Track") &&
                settings.contains("Gesamtfortschritt"))
    }

    @Test
    fun analysisSettingsSectionIsExpandedForImmediateProgressVisibility() {
        val root = projectRoot()
        val settings = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/SettingsScreen.kt").readText()
        val analysisSection = settings.substringAfter("title = \"ANALYSE & ANZEIGE\"")
            .substringBefore("LiveVisualizerHeader")

        assertTrue("Analysis settings must be expanded immediately so current-track progress is visible",
            analysisSection.contains("initiallyExpanded = true"))
    }

    private fun projectRoot(): File {
        var current = File(System.getProperty("user.dir")).canonicalFile
        while (!File(current, "settings.gradle.kts").isFile && current.parentFile != null) {
            current = current.parentFile
        }
        check(File(current, "settings.gradle.kts").isFile) {
            "Could not locate repository settings.gradle.kts from " + System.getProperty("user.dir")
        }
        return current
    }
}
