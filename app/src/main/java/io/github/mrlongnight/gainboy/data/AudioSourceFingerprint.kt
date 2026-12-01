package io.github.mrlongnight.gainboy.data

/** Metadata tuple used to invalidate cached analysis when a MediaStore source changes. */
data class AudioSourceFingerprint(
    val dateModifiedSeconds: Long,
    val sizeBytes: Long,
    val durationMillis: Long
) {
    fun cacheKey(): String = "$dateModifiedSeconds:$sizeBytes:$durationMillis"
}
