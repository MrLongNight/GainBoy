package io.github.mrlongnight.gainboy.ui.state

import io.github.mrlongnight.gainboy.dsp.SetAnalysisResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetAnalysisTrackPolicyTest {
    @Test
    fun cacheLookupRunsOnTrackChangeRegardlessOfPlaybackState() {
        assertTrue(SetAnalysisTrackPolicy.shouldLookupCache("content://audio/new", null))
        assertFalse(SetAnalysisTrackPolicy.shouldLookupCache("content://audio/new", "content://audio/new"))
        assertTrue(SetAnalysisTrackPolicy.shouldLookupCache(null, "content://audio/new"))
        assertFalse(SetAnalysisTrackPolicy.shouldLookupCache(null, null))
    }

    @Test fun revisitingAPreviouslyActiveTrackTriggersCacheLookupAgain() {
        assertTrue(SetAnalysisTrackPolicy.shouldLookupCache("content://audio/previous", null))
        assertFalse(SetAnalysisTrackPolicy.shouldLookupCache("content://audio/previous", "content://audio/previous"))
    }

    @Test fun completedOldRequestCannotPublishAfterANewerRequestForTheSameTrackStarts() {
        assertFalse(
            SetAnalysisTrackPolicy.mayPublish(
                activeGeneration = 12L,
                requestGeneration = 11L,
                analysisUriKey = "content://audio/1",
                requestUriKey = "content://audio/1"
            )
        )
        assertTrue(
            SetAnalysisTrackPolicy.mayPublish(
                activeGeneration = 12L,
                requestGeneration = 12L,
                analysisUriKey = "content://audio/1",
                requestUriKey = "content://audio/1"
            )
        )
    }

    @Test fun automaticTrimIsAppliedOncePerTrackWithoutChangingThePersistedBaseGain() {
        val uri = "content://audio/1"
        val initial = AutomaticTrimState()
        val applied = initial.apply(uri, -3f)
        assertTrue(applied.trackUri == uri)
        assertTrue(applied.effectivePreGainDb(0f) == -3f)
        assertTrue(applied.apply(uri, -3f) == applied)
        val updated = applied.apply(uri, -1f)
        assertTrue(updated.trimDb == -1f)

        // The UI/DataStore keep the user's base gain; only the engine receives the overlay.
        assertTrue(applied.effectivePreGainDb(2f) == -1f)
        val reset = applied.resetForTrack("content://audio/2")
        assertTrue(reset.trackUri == "content://audio/2")
        assertTrue(reset.trimDb == 0f)
        assertTrue(reset.effectivePreGainDb(2f) == 2f)
    }

    @Test fun automaticTrimClampsTheEffectiveEngineGainAndIgnoresNonFiniteRecommendations() {
        val high = AutomaticTrimState().apply("content://audio/1", 18f)
        assertTrue(high.effectivePreGainDb(8f) == 18f)
        assertTrue(high.effectivePreGainDb(0f) == 18f)
        val invalid = AutomaticTrimState().apply("content://audio/2", Float.NaN)
        assertTrue(invalid.effectivePreGainDb(0f) == 0f)
    }

    @Test
    fun cachedAnalysisStatusShowsIntegratedLoudnessPeakAndCurrentStaticGain() {
        val result = SetAnalysisResult(
            integratedLufs = -8.2f,
            maxPeakDbfs = -1.2f,
            durationMs = 120_000L,
            samplesAnalyzed = 5_760_000L,
            loudnessApplicable = true
        )
        assertEquals(
            "Analysiert (−8,2 LUFS, Peak −1,2 dBFS, Gain +3,0 dB)",
            formatSetAnalysisStatus(result, 3f)
        )
        assertEquals("Nicht analysiert", formatSetAnalysisStatus(null, 0f))
    }

    @Test fun onlyTheStillSelectedTrackCanPublishAnAnalysisResult() {
        assertTrue(SetAnalysisTrackPolicy.mayPublish("content://audio/1", "content://audio/1"))
        assertFalse(SetAnalysisTrackPolicy.mayPublish("content://audio/2", "content://audio/1"))
        assertFalse(SetAnalysisTrackPolicy.mayPublish(null, "content://audio/1"))
    }
}
