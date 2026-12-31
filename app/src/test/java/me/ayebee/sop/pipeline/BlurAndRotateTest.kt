package me.ayebee.sop.pipeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlurAndRotateTest {

    @Test
    fun blurDetector_flagsLowVarianceOnly() {
        assertTrue(BlurDetector.isBlurryVariance(22.0))
        assertTrue(BlurDetector.isBlurryVariance(64.9))
        assertFalse(BlurDetector.isBlurryVariance(65.0))
        assertFalse(BlurDetector.isBlurryVariance(240.0))
    }

    @Test
    fun autoRotator_rotatesOnlyStronglySidewaysSkyContrast() {
        // Upright landscape (bright top, horizontal edges dominate) -> 0
        assertEquals(
            0,
            AutoRotator.suggestClockwiseRotation(
                leftMean = 120.0, rightMean = 122.0,
                topMean = 210.0, bottomMean = 95.0,
                horizGradSum = 8000.0, vertGradSum = 2000.0,
            ),
        )
        // Sideways with bright sky on left -> rotate 90° clockwise
        assertEquals(
            90,
            AutoRotator.suggestClockwiseRotation(
                leftMean = 215.0, rightMean = 95.0,
                topMean = 130.0, bottomMean = 125.0,
                horizGradSum = 2200.0, vertGradSum = 7800.0,
            ),
        )
        // Sideways with bright sky on right -> rotate 270° clockwise
        assertEquals(
            270,
            AutoRotator.suggestClockwiseRotation(
                leftMean = 90.0, rightMean = 210.0,
                topMean = 128.0, bottomMean = 132.0,
                horizGradSum = 2000.0, vertGradSum = 8000.0,
            ),
        )
        // Ambiguous portrait with vertical trees -> stays 0
        assertEquals(
            0,
            AutoRotator.suggestClockwiseRotation(
                leftMean = 130.0, rightMean = 138.0,
                topMean = 180.0, bottomMean = 100.0,
                horizGradSum = 3000.0, vertGradSum = 7000.0,
            ),
        )
    }

    @Test
    fun maxDecodeEdge_capsLowMemoryDevicesSafely() {
        assertEquals(3200, ScanPipeline.maxDecodeEdgeForMemoryClass(128))
        assertEquals(3200, ScanPipeline.maxDecodeEdgeForMemoryClass(192))
        assertEquals(4096, ScanPipeline.maxDecodeEdgeForMemoryClass(256))
        assertEquals(5120, ScanPipeline.maxDecodeEdgeForMemoryClass(512))
    }
}
