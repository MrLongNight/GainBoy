package io.github.mrlongnight.gainboy

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Focused source-boundary audit for the real-time stereo RMS and peak notification path. */
class StereoRmsEventArchitectureTest {
    @Test
    fun stereoRmsEventsUseAtomicSnapshotsAndAreCollectedOnlyByLifecycleAwareVisualizer() {
        val root = projectRoot()
        val events = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/StereoRmsEvents.kt").readText()
        val stage = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/MeteringTapStage.kt").readText()
        val visualizer = File(root, "app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/OutputMeters.kt").readText()

        assertTrue("DSP event stream must replay its latest change signal", events.contains("replay = 1"))
        assertTrue("DSP event stream must drop oldest buffered signals", events.contains("BufferOverflow.DROP_OLDEST"))
        assertTrue("RMS and peak values must live in atomic primitive snapshots", events.contains("AtomicLong") &&
            events.contains("private val latestRms") && events.contains("private val latestPeak"))
        assertTrue("The notification flow must not carry a recycled mutable payload", events.contains("MutableSharedFlow<Unit>"))
        assertTrue("SharedFlow replay storage must be warmed before audio callbacks", events.contains("mutableFlow.tryEmit(Unit)"))
        assertTrue("Snapshot reads must use the sequence guard", events.contains("writeSequence.get()") &&
            events.contains("writeSequence.incrementAndGet()"))
        assertTrue("Audio callback must accumulate both RMS and peak windows", stage.contains("stereoRmsWindowPeakL") &&
            stage.contains("stereoRmsWindowPeakR") && stage.contains("stereoRmsEvents.publish("))
        assertTrue("Audio callback must publish at the configured 25 ms interval", events.contains("INTERVAL_MILLIS = 25L"))
        assertTrue("Only the visualizer should lifecycle-collect high-frequency meter signals", visualizer.contains("collectAsStateWithLifecycle"))
        assertTrue("Visualizer must read a stable scalar snapshot on the collector side", visualizer.contains("StereoRmsEvents.readLatest()"))
    }

    private fun projectRoot(): File {
        var current = File(System.getProperty("user.dir")).canonicalFile
        while (!File(current, "settings.gradle.kts").isFile && current.parentFile != null) {
            current = current.parentFile
        }
        check(File(current, "settings.gradle.kts").isFile)
        return current
    }
}
