package io.github.mrlongnight.gainboy.data

import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class AudioSourceFingerprintTest {
    @Test
    fun equalMediaMetadataProducesEqualCacheKeys() {
        val first = AudioSourceFingerprint(1_700_000_000L, 42_000L, 12_500L)
        val second = AudioSourceFingerprint(1_700_000_000L, 42_000L, 12_500L)
        assertEquals(first.cacheKey(), second.cacheKey())
    }

    @Test
    fun changingModificationTimeInvalidatesTheCacheKey() {
        val original = AudioSourceFingerprint(100L, 42_000L, 12_500L)
        assertNotEquals(original.cacheKey(), original.copy(dateModifiedSeconds = 101L).cacheKey())
    }

    @Test
    fun changingFileSizeInvalidatesTheCacheKey() {
        val original = AudioSourceFingerprint(100L, 42_000L, 12_500L)
        assertNotEquals(original.cacheKey(), original.copy(sizeBytes = 42_001L).cacheKey())
    }

    @Test
    fun changingDurationInvalidatesTheCacheKey() {
        val original = AudioSourceFingerprint(100L, 42_000L, 12_500L)
        assertNotEquals(original.cacheKey(), original.copy(durationMillis = 12_501L).cacheKey())
    }
}
