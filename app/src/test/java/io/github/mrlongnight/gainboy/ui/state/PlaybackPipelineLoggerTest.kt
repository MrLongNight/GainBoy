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
        val settings = DspSettings()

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
    fun playbackStateAndPlayingChangesAreLoggedOncePerTransition() {
        val events = mutableListOf<String>()
        val logger = PlaybackPipelineLogger(events::add) { 0L }
        val uri = "content://audio/state-track"
        val settings = DspSettings()

        logger.onPlaybackSnapshot(uri, 0f, settings, false, false, 0f, playbackState = 3)
        logger.onPlaybackSnapshot(uri, 0f, settings, false, false, 0f, playbackState = 3)
        logger.onPlaybackSnapshot(uri, 0f, settings, true, false, 0f, playbackState = 3)
        logger.onPlaybackSnapshot(uri, 0f, settings, true, false, 0f, playbackState = 2)

        assertEquals(1, events.count { it.startsWith("playback=is_playing_changed") && it.contains("isPlaying=false") })
        assertEquals(1, events.count { it.startsWith("playback=is_playing_changed") && it.contains("isPlaying=true") })
        assertEquals(1, events.count { it.startsWith("playback=state_changed") && it.contains("state=ready") })
        assertEquals(1, events.count { it.startsWith("playback=state_changed") && it.contains("state=buffering") })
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

        val limiterEvents = events.filter { it.startsWith("playback=limiter_reduction") }
        assertEquals(1, limiterEvents.size)
        assertTrue(limiterEvents.single().contains("maxSinceLastSampleDb=4.00"))
        assertTrue(limiterEvents.single().contains("active=true"))

        now = 2_000L
        logger.onPlaybackSnapshot(uri, 0f, settings, true, false, 8f)
        now = 3_000L
        logger.onPlaybackSnapshot(uri, 0f, settings, false, true, 9f)
        assertEquals(1, events.count { it.startsWith("playback=limiter_reduction") })
    }

    @Test
    fun limiterDoesNotWriteRepeatedZeroOrInsignificantReductionSamples() {
        val events = mutableListOf<String>()
        var now = 0L
        val logger = PlaybackPipelineLogger(events::add) { now }
        val uri = "content://audio/quiet-track"
        val settings = DspSettings()
        logger.onTrackAnalysis(uri, null)

        logger.onPlaybackSnapshot(uri, 0f, settings, true, true, 0f)
        now = 1_000L
        logger.onPlaybackSnapshot(uri, 0f, settings, true, true, 0.02f)
        now = 2_000L
        logger.onPlaybackSnapshot(uri, 0f, settings, true, true, 0.09f)
        now = 3_000L
        logger.onPlaybackSnapshot(uri, 0f, settings, true, true, 0f)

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
