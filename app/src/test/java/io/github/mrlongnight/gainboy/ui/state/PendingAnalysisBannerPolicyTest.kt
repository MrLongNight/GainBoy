package io.github.mrlongnight.gainboy.ui.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PendingAnalysisBannerPolicyTest {

    @Test
    fun dismissalLastUntilThePendingCountChanges() {
        var memory = PendingAnalysisBannerMemory()
        memory = PendingAnalysisBannerPolicy.onCount(memory, 4)
        assertEquals(4, PendingAnalysisBannerPolicy.visibleCount(memory))

        memory = PendingAnalysisBannerPolicy.dismiss(memory)
        assertNull(PendingAnalysisBannerPolicy.visibleCount(memory))
        memory = PendingAnalysisBannerPolicy.onCount(memory, 4)
        assertNull(PendingAnalysisBannerPolicy.visibleCount(memory))

        memory = PendingAnalysisBannerPolicy.onCount(memory, 3)
        assertEquals(3, PendingAnalysisBannerPolicy.visibleCount(memory))
        memory = PendingAnalysisBannerPolicy.onCount(memory, 4)
        assertEquals(4, PendingAnalysisBannerPolicy.visibleCount(memory))
    }
}
