package io.github.mrlongnight.gainboy.ui.state

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetAnalysisTrackPolicyTest {
    @Test fun analysisLoadsForAPlayingTrackOnlyWhenItIsNotAlreadyActive() {
        assertTrue(SetAnalysisTrackPolicy.shouldLoadAnalysis("content://audio/new", true, null))
        assertFalse(SetAnalysisTrackPolicy.shouldLoadAnalysis("content://audio/new", false, null))
        assertFalse(SetAnalysisTrackPolicy.shouldLoadAnalysis(null, true, null))
        assertFalse(SetAnalysisTrackPolicy.shouldLoadAnalysis("content://audio/new", true, "content://audio/new"))
    }

    @Test
    fun analysisWaitsForNotificationPermissionResultButDenialDoesNotBlockIt() {
        assertFalse(SetAnalysisTrackPolicy.mayStartAnalysis(true, false))
        assertTrue(SetAnalysisTrackPolicy.mayStartAnalysis(true, true))
        assertFalse(SetAnalysisTrackPolicy.mayStartAnalysis(false, true))
    }

    @Test fun revisitingAPreviouslyActiveTrackTriggersCacheLookupAgain() {
        assertTrue(SetAnalysisTrackPolicy.shouldLoadAnalysis("content://audio/previous", true, null))
        assertFalse(SetAnalysisTrackPolicy.shouldLoadAnalysis("content://audio/previous", true, "content://audio/previous"))
    }

    @Test fun activeAnalysisIsCancelledWhenThePlayerMovesToAnotherTrack() {
        assertTrue(SetAnalysisTrackPolicy.shouldCancel("content://audio/1", "content://audio/2"))
        assertTrue(SetAnalysisTrackPolicy.shouldCancel("content://audio/1", null))
        assertFalse(SetAnalysisTrackPolicy.shouldCancel("content://audio/1", "content://audio/1"))
        assertFalse(SetAnalysisTrackPolicy.shouldCancel(null, "content://audio/2"))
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

    @Test fun onlyTheStillSelectedTrackCanPublishAnAnalysisResult() {
        assertTrue(SetAnalysisTrackPolicy.mayPublish("content://audio/1", "content://audio/1"))
        assertFalse(SetAnalysisTrackPolicy.mayPublish("content://audio/2", "content://audio/1"))
        assertFalse(SetAnalysisTrackPolicy.mayPublish(null, "content://audio/1"))
    }
}
