package io.github.mrlongnight.gainboy.ui.screens

import org.junit.Assert.assertEquals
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
    fun gameBoyInspiredTitleSequenceAddsSixPointFiveSeconds() {
        assertEquals(6_500L, GainBoyBootAnimationTiming.GAME_INTRO_DURATION_MS)
        assertEquals(8_700L, GainBoyBootAnimationTiming.TOTAL_DURATION_MS)
    }

    @Test
    fun logoRevealStartsWhileTheSubtitleIsStillFadingIn() {
        assertEquals(
            400L,
            GainBoyBootAnimationTiming.POWER_ON_MS +
                GainBoyBootAnimationTiming.LOGO_START_OFFSET_MS
        )
        assertEquals(500L, GainBoyBootAnimationTiming.POWER_ON_MS + GainBoyBootAnimationTiming.SUBTITLE_MS)
    }
}
