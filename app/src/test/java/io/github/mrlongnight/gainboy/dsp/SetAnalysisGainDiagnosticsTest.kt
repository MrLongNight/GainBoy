package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SetAnalysisGainDiagnosticsTest {
    @Test
    fun peakHeadroomIsReportedWhenItLimitsTheStaticTrim() {
        val result = SetAnalysisGainDiagnostics.attach(diagnostics(-14f, -6f), DspSettings())

        assertEquals(11.5f, result.calculatedTrimDb!!, 0.001f)
        assertEquals("PEAK", result.activeGainLimit)
    }

    @Test
    fun loudnessTargetIsReportedWhenPeakHeadroomIsSufficient() {
        val result = SetAnalysisGainDiagnostics.attach(diagnostics(-10f, -10f), DspSettings())

        assertEquals(8f, result.calculatedTrimDb!!, 0.001f)
        assertEquals("LOUDNESS", result.activeGainLimit)
    }

    @Test
    fun totalGainClampIsReportedWhenRequestedGainExceedsPolicyRange() {
        val result = SetAnalysisGainDiagnostics.attach(diagnostics(-40f, -20f), DspSettings())

        assertEquals(24f, result.calculatedTrimDb!!, 0.001f)
        assertEquals("CLAMP", result.activeGainLimit)
    }

    @Test
    fun missingIntegratedLoudnessDoesNotInventAnActiveLimit() {
        val result = SetAnalysisGainDiagnostics.attach(diagnostics(null, -12f), DspSettings())

        assertEquals(0f, result.calculatedTrimDb!!, 0.001f)
        assertNull(result.activeGainLimit)
    }

    private fun diagnostics(integratedLufs: Float?, peakDbfs: Float) = SetAnalysisDiagnostics(
        uriScheme = "content",
        mimeType = "audio/flac",
        channelCount = 2,
        sampleRateHz = 48_000,
        durationMs = 60_000L,
        sourceSizeBytes = 10_000_000L,
        decoderName = "test-decoder",
        decoderHardwareAccelerated = false,
        wallTimeMs = 100L,
        processCpuTimeMs = 45L,
        realtimeFactor = 600f,
        extractorReadMs = 5L,
        inputWaitMs = 10L,
        outputWaitMs = 10L,
        accumulationMs = 20L,
        timeoutCount = 1L,
        integratedLufsMinus10 = integratedLufs,
        integratedLufsMinus15 = integratedLufs,
        integratedLufsWithoutRelativeGate = integratedLufs,
        relativeGateDiscardedBlocks = 0L,
        relativeGateTotalBlocks = 1_000L,
        relativeGateDiscardedBlockRatio = 0f,
        maxPeakDbfs = peakDbfs
    )
}
