package io.github.mrlongnight.gainboy.ui.visualizer

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.pow

class StereoMeterScaleTest {
    @Test
    fun mapsSilenceAndVeryLowRmsToAnUnlitMeter() {
        assertEquals(0, StereoMeterScale.segmentsForRms(0f))
        assertEquals(0, StereoMeterScale.segmentsForRms(Float.NaN))
        assertEquals(0, StereoMeterScale.segmentsForRms(10f.pow(-60f / 20f)))
    }

    @Test
    fun mapsNegative54DbfsToFullScaleAcrossTwentyFourSegments() {
        assertEquals(0, StereoMeterScale.segmentsForRms(10f.pow(-54f / 20f)))
        assertEquals(24, StereoMeterScale.segmentsForRms(1f))
        assertEquals(24, StereoMeterScale.segmentsForRms(1.5f))
    }

    @Test
    fun convertsAmplitudeToNumericDbfsIncludingOverRangePeaks() {
        assertEquals(-6.0206f, StereoMeterScale.decibelsForAmplitude(0.5f), 0.001f)
        assertEquals(0f, StereoMeterScale.decibelsForAmplitude(1f), 0f)
        assertEquals(6.0206f, StereoMeterScale.decibelsForAmplitude(2f), 0.001f)
        assertEquals(-120f, StereoMeterScale.decibelsForAmplitude(0f), 0f)
    }

    @Test
    fun classifiesSafeWarningAndClippingSegmentRanges() {
        assertEquals(MeterZone.SAFE, StereoMeterScale.zoneForSegment(0))
        assertEquals(MeterZone.SAFE, StereoMeterScale.zoneForSegment(17))
        assertEquals(MeterZone.WARNING, StereoMeterScale.zoneForSegment(18))
        assertEquals(MeterZone.WARNING, StereoMeterScale.zoneForSegment(21))
        assertEquals(MeterZone.CLIPPING, StereoMeterScale.zoneForSegment(22))
        assertEquals(MeterZone.CLIPPING, StereoMeterScale.zoneForSegment(23))
    }

    @Test
    fun loudSignalLightsWarningAndClippingRangeInOrder() {
        val warm = StereoMeterScale.segmentsForRms(10f.pow(-12f / 20f))
        val hot = StereoMeterScale.segmentsForRms(10f.pow(-1f / 20f))
        assertEquals(18, warm)
        assertEquals(23, hot)
    }
}
