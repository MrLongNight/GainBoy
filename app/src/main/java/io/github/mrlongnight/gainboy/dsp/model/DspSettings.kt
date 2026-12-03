package io.github.mrlongnight.gainboy.dsp.model

import kotlinx.serialization.Serializable
import java.util.Collections

@Serializable
data class DspSettings(
    val masterBypass: Boolean = false,
    val preGainDb: Float = 0f,
    val outputTrimDb: Float = 0f,
    val targetLufs: Float = -8f,
    val allowedLimiterGrDb: Float = 1f,
    val automaticTrimDb: Float = 0f,
    val autoLevel: AutoLevelSettings = AutoLevelSettings(),
    val staticEq: StaticEqSettings = StaticEqSettings(enabled = false),
    val dynamicBalancer: DynamicBalancerSettings = DynamicBalancerSettings(),
    val sidechainAgc: SidechainAgcSettings = SidechainAgcSettings(),
    val limiter: LookaheadLimiterSettings = LookaheadLimiterSettings(),
    val advancedDspEnabled: Boolean = false
)

@Serializable
data class EqBand(val frequencyHz: Float = 1000f, val gainDb: Float = 0f, val q: Float = 0.707f, val enabled: Boolean = true)

@Serializable
data class AutoLevelSettings(
    val enabled: Boolean = true,
    val targetRmsDb: Float = -15f,
    val maxBoostDb: Float = 12f,
    val maxCutDb: Float = 18f,
    val gateDb: Float = -40f
)

@Serializable
data class StaticEqSettings(
    val enabled: Boolean = true,
    val subBassShelfDb: Float = 0f,
    val subBassShelfHz: Float = 55f,
    val bands: List<EqBand> = listOf(EqBand(120f), EqBand(800f), EqBand(3500f), EqBand(10000f))
)

@Serializable
data class DynamicBalancerSettings(
    val enabled: Boolean = false,
    val targetDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    val strength: Float = 0.35f,
    val attackMs: Float = 180f,
    val releaseMs: Float = 900f,
    val breakFreezeThresholdDb: Float = -48f,
    val bandKillFreezeThresholdDb: Float = -30f
)

@Serializable
data class SidechainAgcSettings(
    val enabled: Boolean = false,
    val targetLufs: Float = -16f,
    val targetRmsDb: Float = -18f,
    val sidechainHpfHz: Float = 150f,
    val maxBoostDb: Float = 6f,
    val attackMs: Float = 500f,
    val releaseMs: Float = 2500f,
    val freezeThresholdDb: Float = -55f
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


/**
 * Copies collection-backed settings into read-only JVM lists before cross-thread publication.
 * Kotlin's List interface alone does not prevent mutation through a caller-owned MutableList.
 */
internal fun DspSettings.freezeForHandoff(): DspSettings {
    val eqBands = Collections.unmodifiableList(ArrayList(staticEq.bands))
    val targetCurve = Collections.unmodifiableList(ArrayList(dynamicBalancer.targetDb))
    return copy(
        automaticTrimDb = (if (automaticTrimDb.isFinite()) automaticTrimDb else 0f).coerceIn(-12f, 18f),
        staticEq = staticEq.copy(bands = eqBands),
        dynamicBalancer = dynamicBalancer.copy(targetDb = targetCurve)
    )
}
