package io.github.mrlongnight.gainboy.dsp.model

import kotlinx.serialization.Serializable

@Serializable
data class DspSettings(
    val targetLufs: Float = -8f,
    val allowedLimiterGrDb: Float = 1f,
    val automaticTrimDb: Float = 0f,
    val limiter: LookaheadLimiterSettings = LookaheadLimiterSettings()
)

@Serializable
data class LookaheadLimiterSettings(
    val enabled: Boolean = true,
    val ceilingDbtp: Float = -1f,
    val driveDb: Float = 0f,
    val makeupDb: Float = 0f,
    val lookaheadMs: Float = 5f,
    val releaseMs: Float = 80f
)

/** Sanitize values before publishing an immutable settings snapshot across threads. */
internal fun DspSettings.freezeForHandoff(): DspSettings = copy(
    automaticTrimDb = GainPolicy.clampTrimDb(automaticTrimDb),
    limiter = limiter.copy(driveDb = 0f, makeupDb = 0f)
)
