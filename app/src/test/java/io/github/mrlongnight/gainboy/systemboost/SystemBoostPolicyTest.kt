package io.github.mrlongnight.gainboy.systemboost

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemBoostPolicyTest {

    @Test
    fun boostRequiresEnabledHeadphonesAndGainBoyPlaybackToBePaused() {
        assertTrue(SystemBoostPolicy.shouldBoost(true, true, false))
        assertFalse(SystemBoostPolicy.shouldBoost(false, true, false))
        assertFalse(SystemBoostPolicy.shouldBoost(true, false, false))
        assertFalse(SystemBoostPolicy.shouldBoost(true, true, true))
    }
}
