package io.github.mrlongnight.gainboy.ui.state

import io.github.mrlongnight.gainboy.dsp.SetAnalysisResult
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackPipelineLoggerTest {
    @Test
    fun trackEventContainsOnlyUriHashAndAnalysisAvailability() {
        val events = mutableListOf<String>()
        val logger = PlaybackPipelineLogger(events::add) { 0L }
        val uri = "content://media/external/audio/media/12345"

        logger.onTrackAnalysis(uri, analyzedResult())

        assertEquals(1, events.size)
        assertTrue(events.single().startsWith("playback=track_changed "))
        assertTrue(events.single().contains("analyzed=true"))
        assertFalse(events.single().contains("12345"))
        assertTrue(events.single().contains("uriHash="))
    }

    @Test
    fun trimChangesRecordTrimPreGainAndActiveBoundaryOnlyWhenValuesChange() {
        val events = mutableListOf<String>()
        val logger = PlaybackPipelineLogger(events::add) { 0L }
        val uri = "content://audio/track"
        val settings = DspSettings().copy(preGainDb = -6f)

        logger.onTrackAnalysis(uri, analyzedResult())
        logger.onPlaybackSnapshot(uri, 2f, settings, false, false, 0f)
        logger.onPlaybackSnapshot(uri, 2f, settings, false, false, 0f)
        logger.onPlaybackSnapshot(uri, 3f, settings, false, false, 0f)

        val trimEvents = events.filter { it.startsWith("playback=trim_changed") }
        assertEquals(2, trimEvents.size)
        assertTrue(trimEvents.first().contains("trimDb=2.00"))
        assertTrue(trimEvents.first().contains("preGainDb=-6.00"))
        assertTrue(trimEvents.first().contains("boundary=LOUDNESS"))
        assertTrue(trimEvents.last().contains("trimDb=3.00"))
    }

    @Test
    fun limiterLogsTheMaximumOverOneSecondOnlyWhilePlayingAndMeteringIsActive() {
        val events = mutableListOf<String>()
        var now = 0L
        val logger = PlaybackPipelineLogger(events::add) { now }
        val uri = "content://audio/track"
        val settings = DspSettings()
        logger.onTrackAnalysis(uri, null)

        logger.onPlaybackSnapshot(uri, 0f, settings, true, true, 1f)
        now = 250L
        logger.onPlaybackSnapshot(uri, 0f, settings, true, true, 4f)
        now = 500L
        logger.onPlaybackSnapshot(uri, 0f, settings, true, true, 2f)
        now = 1_000L
        logger.onPlaybackSnapshot(uri, 0f, settings, true, true, 0.5f)
        now = 2_000L
        logger.onPlaybackSnapshot(uri, 0f, settings, true, true, 4f)

        val limiterEvents = events.filter { it.startsWith("playback=limiter_reduction") }
        assertEquals(1, limiterEvents.size)
        assertTrue(limiterEvents.single().contains("maxSinceLastSampleDb=4.00"))

        now = 3_000L
        logger.onPlaybackSnapshot(uri, 0f, settings, true, true, 4f)
        assertEquals("Unchanged sustained reduction must not be repeated every second", 1,
            events.count { it.startsWith("playback=limiter_reduction") })

        now = 4_000L
        logger.onPlaybackSnapshot(uri, 0f, settings, true, true, 5f)
        now = 5_000L
        logger.onPlaybackSnapshot(uri, 0f, settings, true, true, 5f)
        assertEquals("A materially changed limiter reduction is logged once", 2,
            events.count { it.startsWith("playback=limiter_reduction") })

        now = 6_000L
        logger.onPlaybackSnapshot(uri, 0f, settings, true, false, 8f)
        now = 7_000L
        logger.onPlaybackSnapshot(uri, 0f, settings, false, true, 9f)
        assertEquals(2, events.count { it.startsWith("playback=limiter_reduction") })
    }


    @Test
    fun zeroAndNegligibleLimiterReductionNeverCreateLogEntries() {
        val events = mutableListOf<String>()
        var now = 0L
        val logger = PlaybackPipelineLogger(events::add) { now }
        val uri = "content://audio/quiet-track"
        val settings = DspSettings()
        logger.onTrackAnalysis(uri, null)

        repeat(8) {
            now += 1_000L
            logger.onPlaybackSnapshot(uri, 0f, settings, true, true, 0f)
        }
        now += 1_000L
        logger.onPlaybackSnapshot(uri, 0f, settings, true, true, 0.05f)

        assertTrue(events.none { it.startsWith("playback=limiter_reduction") })
    }

    private fun analyzedResult() = SetAnalysisResult(
        integratedLufs = -10f,
        maxPeakDbfs = -10f,
        durationMs = 60_000L,
        samplesAnalyzed = 2_880_000L,
        loudnessApplicable = true
    )
}
