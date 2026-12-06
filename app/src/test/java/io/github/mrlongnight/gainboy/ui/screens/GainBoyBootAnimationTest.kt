package io.github.mrlongnight.gainboy.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GainBoyBootAnimationTest {
    @Test
    fun logoBootSequenceKeepsItsTwoPointTwoSecondTiming() {
        val timeline = GainBoyBootAnimationTiming.POWER_ON_MS +
            GainBoyBootAnimationTiming.LOGO_START_OFFSET_MS +
            GainBoyBootAnimationTiming.LOGO_REVEAL_MS +
            GainBoyBootAnimationTiming.SETTLE_MS +
            GainBoyBootAnimationTiming.HOLD_MS +
            GainBoyBootAnimationTiming.EXIT_MS

        assertEquals(GainBoyBootAnimationTiming.LOGO_PHASE_DURATION_MS, timeline)
    }

    @Test
    fun gameIntroAddsTwoSecondsAndKeepsTheTransitionAtTheEnd() {
        assertEquals(8_500L, GainBoyBootAnimationTiming.GAME_INTRO_DURATION_MS)
        assertEquals(10_700L, GainBoyBootAnimationTiming.TOTAL_DURATION_MS)
        assertEquals(7_300L, GainBoyBootAnimationTiming.PIXEL_TRANSITION_START_MS)
        assertEquals(1_200L, GainBoyBootAnimationTiming.PIXEL_TRANSITION_DURATION_MS)
    }

    @Test
    fun gainBoyTitleAppearsAfterThreePointSixSecondsAndFinishesItsRevealAtFourSeconds() {
        assertEquals(0f, GainBoyBootAnimationTiming.titleRevealProgressAt(3_599L), 0f)
        assertEquals(0f, GainBoyBootAnimationTiming.titleRevealProgressAt(3_600L), 0f)
        assertEquals(0.5f, GainBoyBootAnimationTiming.titleRevealProgressAt(3_800L), 0.001f)
        assertEquals(1f, GainBoyBootAnimationTiming.titleRevealProgressAt(4_000L), 0f)
    }

    @Test
    fun pixelTransitionStartsAfterTitleHoldAndRevealsAppByIntroEnd() {
        assertEquals(0f, GainBoyBootAnimationTiming.pixelTransitionProgressAt(7_299L), 0f)
        assertEquals(0f, GainBoyBootAnimationTiming.pixelTransitionProgressAt(7_300L), 0f)
        assertEquals(0.5f, GainBoyBootAnimationTiming.pixelTransitionProgressAt(7_900L), 0.001f)
        assertEquals(1f, GainBoyBootAnimationTiming.pixelTransitionProgressAt(8_500L), 0f)
    }

    @Test
    fun pixelDissolveThresholdsAreDeterministicAndStayWithinTheTransitionRange() {
        val threshold = pixelDissolveThreshold(3, 5, 12, 20)

        assertEquals(threshold, pixelDissolveThreshold(3, 5, 12, 20), 0f)
        assertTrue(threshold >= 0f)
        assertTrue(threshold <= 1f)
        assertTrue(pixelDissolveThreshold(0, 0, 12, 20) !=
            pixelDissolveThreshold(6, 10, 12, 20))
    }

    @Test
    fun logoRevealStartsWhileTheSubtitleIsStillFadingIn() {
        assertEquals(
            400L,
            GainBoyBootAnimationTiming.POWER_ON_MS +
                GainBoyBootAnimationTiming.LOGO_START_OFFSET_MS
        )
        assertEquals(
            500L,
            GainBoyBootAnimationTiming.POWER_ON_MS + GainBoyBootAnimationTiming.SUBTITLE_MS
        )
    }
}
