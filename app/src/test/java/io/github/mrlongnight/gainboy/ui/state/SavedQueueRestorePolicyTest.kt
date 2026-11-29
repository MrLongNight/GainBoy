package io.github.mrlongnight.gainboy.ui.state

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedQueueRestorePolicyTest {
    @Test
    fun restoresNonEmptyPersistedQueueOnlyOnce() {
        val policy = SavedQueueRestorePolicy()
        assertTrue(policy.shouldRestore(listOf("content://audio/1"), userSelectedQueue = false))
        assertFalse(policy.shouldRestore(listOf("content://audio/2"), userSelectedQueue = false))
    }

    @Test
    fun emptyInitialQueueDoesNotRestoreLaterChangesOverTheCurrentSession() {
        val policy = SavedQueueRestorePolicy()
        assertFalse(policy.shouldRestore(emptyList(), userSelectedQueue = false))
        assertFalse(policy.shouldRestore(listOf("content://audio/1"), userSelectedQueue = false))
    }

    @Test
    fun explicitUserQueueAlwaysWinsOverPersistedQueue() {
        val policy = SavedQueueRestorePolicy()
        assertFalse(policy.shouldRestore(listOf("content://audio/1"), userSelectedQueue = true))
    }
}
