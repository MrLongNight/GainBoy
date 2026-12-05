package io.github.mrlongnight.gainboy.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import io.github.mrlongnight.gainboy.dsp.model.GainPolicy
import kotlin.math.PI
import kotlin.math.sin

class SetAnalysisMathTest {
    @Test
    fun oneKilohertzMinusTwentyDbfsStereoToneMeasuresApproximatelyMinusTwentyThreeLufs() {
        val sampleRate = 48_000
        val accumulator = LoudnessAccumulator(sampleRate, 2)
        addSine(accumulator, sampleRate, seconds = 4, peakAmplitude = 0.1f)

        val result = accumulator.result()

        assertTrue(result.applicable)
        assertNotNull(result.integratedLufs)
        assertEquals(-23.0f, result.integratedLufs!!, 0.3f)
    }

    @Test
    fun sixtySecondsOfLoudAudioFollowedBySilenceKeepsTheSameIntegratedLoudness() {
        val sampleRate = 8_000
        val loudOnly = LoudnessAccumulator(sampleRate, 2)
        addSine(loudOnly, sampleRate, seconds = 60, peakAmplitude = 0.1f)

        val loudThenSilence = LoudnessAccumulator(sampleRate, 2)
        addSine(loudThenSilence, sampleRate, seconds = 60, peakAmplitude = 0.1f)
        addSilence(loudThenSilence, sampleRate, seconds = 60)

        assertEquals(
            loudOnly.result().integratedLufs!!,
            loudThenSilence.result().integratedLufs!!,
            0.1f
        )
    }

    @Test
    fun twentyDecibelQuieterPassageFallsBelowTheRelativeGate() {
        val sampleRate = 8_000
        val loudOnly = LoudnessAccumulator(sampleRate, 2)
        addSine(loudOnly, sampleRate, seconds = 60, peakAmplitude = 0.1f)

        val loudAndQuiet = LoudnessAccumulator(sampleRate, 2)
        addSine(loudAndQuiet, sampleRate, seconds = 60, peakAmplitude = 0.1f)
        addSine(loudAndQuiet, sampleRate, seconds = 60, peakAmplitude = 0.01f)

        assertEquals(
            loudOnly.result().integratedLufs!!,
            loudAndQuiet.result().integratedLufs!!,
            0.5f
        )
    }

    @Test
    fun maximumSamplePeakIsMeasuredAcrossTheWholeSet() {
        val accumulator = LoudnessAccumulator(8_000, 2)
        repeat(8_000 * 2) {
            accumulator.add(0f)
            accumulator.add(0f)
        }
        accumulator.add(0.5f)
        accumulator.add(0f)

        assertEquals(-6.0206f, accumulator.result().maxPeakDbfs, 0.01f)
    }

    @Test
    fun quietSetGainIsLimitedToEighteenDecibels() {
        assertEquals(
            18f,
            SetAnalysisMath.calculateStaticTrimDb(-30f, -30f, -8f, -1f, 1f),
            0.001f
        )
    }

    @Test
    fun loudSetIsCutToTheConfiguredTargetLoudness() {
        assertEquals(
            -4f,
            SetAnalysisMath.calculateStaticTrimDb(-4f, -4f, -8f, -1f, 1f),
            0.001f
        )
    }

    @Test
    fun peakHeadroomLimitsGainAndIncludesAllowedLimiterReduction() {
        assertEquals(
            1.5f,
            SetAnalysisMath.calculateStaticTrimDb(-18f, -2f, -8f, -1f, 1f),
            0.001f
        )
    }

    @Test
    fun staticTrimIsTheDifferenceBetweenRequestedTotalGainAndFixedPreGain() {
        assertEquals(
            12f,
            SetAnalysisMath.calculateStaticTrimDb(
                integratedLufs = -14f,
                maxPeakDbfs = -6f,
                targetLufs = -8f,
                ceilingDb = -1f,
                allowedLimiterGrDb = 1.5f,
                preGainDb = GainPolicy.PRE_GAIN_DB
            ),
            0.001f
        )
    }

    @Test
    fun peakHeadroomLimitsTheTotalGainBeforeConvertingItToRelativeTrim() {
        assertEquals(
            6f,
            SetAnalysisMath.calculateStaticTrimDb(
                integratedLufs = -14f,
                maxPeakDbfs = 0f,
                targetLufs = -8f,
                ceilingDb = -1f,
                allowedLimiterGrDb = 1.5f,
                preGainDb = GainPolicy.PRE_GAIN_DB
            ),
            0.001f
        )
    }

    private fun addSine(
        accumulator: LoudnessAccumulator,
        sampleRate: Int,
        seconds: Int,
        peakAmplitude: Float
    ) {
        val frameCount = sampleRate * seconds
        var frame = 0
        while (frame < frameCount) {
            val phase = 2.0 * PI * 1_000.0 * frame / sampleRate
            accumulator.add((peakAmplitude * sin(phase)).toFloat())
            accumulator.add(0f)
            frame++
        }
    }

    private fun addSilence(accumulator: LoudnessAccumulator, sampleRate: Int, seconds: Int) {
        repeat(sampleRate * seconds) {
            accumulator.add(0f)
            accumulator.add(0f)
        }
    }
}
