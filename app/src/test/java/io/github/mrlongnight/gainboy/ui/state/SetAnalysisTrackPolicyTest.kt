package io.github.mrlongnight.gainboy.ui.state

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetAnalysisTrackPolicyTest {
    @Test fun automaticAnalysisStartsOnlyForAnUnseenTrackDuringPlayback() {
        val attempted = setOf("content://audio/already-scanned")
        assertTrue(SetAnalysisTrackPolicy.shouldAutoAnalyze("content://audio/new", true, attempted))
        assertFalse(SetAnalysisTrackPolicy.shouldAutoAnalyze("content://audio/new", false, attempted))
        assertFalse(SetAnalysisTrackPolicy.shouldAutoAnalyze("content://audio/already-scanned", true, attempted))
        assertFalse(SetAnalysisTrackPolicy.shouldAutoAnalyze(null, true, attempted))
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

    @Test fun onlyTheStillSelectedTrackCanPublishAnAnalysisResult() {
        assertTrue(SetAnalysisTrackPolicy.mayPublish("content://audio/1", "content://audio/1"))
        assertFalse(SetAnalysisTrackPolicy.mayPublish("content://audio/2", "content://audio/1"))
        assertFalse(SetAnalysisTrackPolicy.mayPublish(null, "content://audio/1"))
    }
}
