package io.github.mrlongnight.gainboy.dsp.model

import kotlinx.serialization.Serializable

@Serializable
data class DspPreset(
    val id: String,
    val name: String,
    val settings: DspSettings,
    val factory: Boolean = true
)

object DspPresets {
    val all: List<DspPreset> = listOf(
        DspPreset(
            "flat-ref",
            "FLAT REF",
            DspSettings()
        ),
        DspPreset(
            "club-sub",
            "CLUB SUB",
            DspSettings(
                preGainDb = -1f,
                staticEq = StaticEqSettings(subBassShelfDb = 3.5f),
                limiter = LookaheadLimiterSettings(ceilingDbtp = -1.2f, driveDb = 1f)
            )
        ),
        DspPreset(
            "dub-vinyl",
            "DUB VINYL",
            DspSettings(
                staticEq = StaticEqSettings(
                    subBassShelfDb = 1.5f,
                    bands = listOf(
                        EqBand(120f, 1f),
                        EqBand(800f, -1.5f),
                        EqBand(3500f, -1f),
                        EqBand(10000f, 1.5f)
                    )
                )
            )
        ),
        DspPreset(
            "pocket-loud",
            "POCKET LOUD",
            DspSettings(
                preGainDb = 1f,
                sidechainAgc = SidechainAgcSettings(enabled = true, maxBoostDb = 3f),
                limiter = LookaheadLimiterSettings(
                    ceilingDbtp = -1.5f,
                    driveDb = 3f,
                    makeupDb = 1f
                )
            )
        ),
        DspPreset(
            "dj-set-max",
            "DJ-SET MAX",
            DspSettings(
                targetLufs = -8f,
                allowedLimiterGrDb = 1f,
                staticEq = StaticEqSettings(enabled = false),
                dynamicBalancer = DynamicBalancerSettings(enabled = false),
                sidechainAgc = SidechainAgcSettings(enabled = false),
                advancedDspEnabled = false,
                limiter = LookaheadLimiterSettings(
                    enabled = true,
                    ceilingDbtp = -1f,
                    lookaheadMs = 10f,
                    releaseMs = 150f
                )
            )
        )
    )
}
