package me.ayebee.sop.pipeline

import me.ayebee.sop.model.NormalizedPoint
import me.ayebee.sop.model.NormalizedQuad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrintSplitterMathTest {

    private fun makeLabImage(w: Int, h: Int, fill: (x: Int, y: Int) -> Triple<Int, Int, Int>): ByteArray {
        val bytes = ByteArray(w * h * 3)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val (l, a, b) = fill(x, y)
                val idx = (y * w + x) * 3
                bytes[idx] = l.toByte()
                bytes[idx + 1] = a.toByte()
                bytes[idx + 2] = b.toByte()
            }
        }
        return bytes
    }

    @Test
    fun backgroundModes_detectsSingleModeDarkWoodAndSeparatesPrint() {
        val w = 120
        val h = 120
        val lab = makeLabImage(w, h) { x, y ->
            if (x in 35..85 && y in 35..85) Triple(200, 132, 136) // warm bright print
            else Triple(28, 129, 131) // dark wood
        }
        val modes = PrintSplitterMath.computeBackgroundModesFromLab(lab, w, h)
        assertEquals(1, modes.size)
        val mask = PrintSplitterMath.buildMultiModeForegroundMask(lab, w, h, modes, 24.0)
        assertEquals(255.toByte(), mask[60 * w + 60])
        assertEquals(0.toByte(), mask[4 * w + 4])
    }

    @Test
    fun backgroundModes_modelsCheckeredTileFloorAsTwoModes() {
        val w = 120
        val h = 120
        val lab = makeLabImage(w, h) { x, y ->
            if (x in 40..80 && y in 40..80) {
                Triple(175, 165, 150) // colourful photo print
            } else if (((x / 15) + (y / 15)) % 2 == 0) {
                Triple(220, 128, 128) // light tile
            } else {
                Triple(60, 128, 128) // dark tile
            }
        }
        val modes = PrintSplitterMath.computeBackgroundModesFromLab(lab, w, h)
        assertEquals(2, modes.size)
        val mask = PrintSplitterMath.buildMultiModeForegroundMask(lab, w, h, modes, 24.0)
        // Both tile colours must be suppressed as background!
        assertEquals(0.toByte(), mask[2 * w + 2])
        assertEquals(0.toByte(), mask[2 * w + 18])
        // Print interior must stand out as foreground!
        assertEquals(255.toByte(), mask[60 * w + 60])
    }

    @Test
    fun backgroundModes_suppressesNoisyGrassAndEmptyTileMatch() {
        val w = 120
        val h = 120
        val lab = makeLabImage(w, h) { x, y ->
            val jitter = ((x * 7 + y * 13) % 11) - 5
            Triple(105 + jitter, 92 + jitter / 2, 162 - jitter / 2) // green grass variations
        }
        val modes = PrintSplitterMath.computeBackgroundModesFromLab(lab, w, h)
        assertTrue(modes.size <= 2)
        val samples = listOf(floatArrayOf(104f, 92f, 162f), floatArrayOf(108f, 94f, 160f))
        assertTrue(PrintSplitterMath.fractionMatchingBackground(samples, modes) > 0.99)
    }

    @Test
    fun backgroundModes_handlesMultiColorCloth() {
        val w = 120
        val h = 120
        val lab = makeLabImage(w, h) { x, y ->
            when {
                x < 40 -> Triple(90, 180, 140)   // red stripe
                x < 80 -> Triple(120, 95, 165)   // green stripe
                else -> Triple(110, 120, 80)     // blue stripe
            }
        }
        val modes = PrintSplitterMath.computeBackgroundModesFromLab(lab, w, h)
        assertEquals(3, modes.size)
        assertTrue(PrintSplitterMath.backgroundIsBusy(modes, borderGradMean = 10.0))
    }

    @Test
    fun oppositeEdgeParallelism_distinguishesPrintFromIrregularShape() {
        val rectScore = PrintSplitterMath.oppositeEdgeParallelism(
            10.0, 10.0, 110.0, 14.0, 108.0, 86.0, 12.0, 82.0,
        )
        val skewedScore = PrintSplitterMath.oppositeEdgeParallelism(
            10.0, 10.0, 110.0, 10.0, 60.0, 95.0, 10.0, 45.0,
        )
        assertTrue(rectScore > 0.98)
        assertTrue("Expected skewedScore < 0.80, got $skewedScore", skewedScore < 0.80)
    }

    @Test
    fun normalizedQuad_convexityAndContainsPointPreventOverlapTwists() {
        val q = NormalizedQuad(
            topLeft = NormalizedPoint(0.1f, 0.1f),
            topRight = NormalizedPoint(0.4f, 0.1f),
            bottomRight = NormalizedPoint(0.4f, 0.4f),
            bottomLeft = NormalizedPoint(0.1f, 0.4f),
        )
        assertTrue(q.isConvexAndNonDegenerate())
        assertTrue(q.containsPoint(NormalizedPoint(0.25f, 0.25f)))
        assertFalse(q.containsPoint(NormalizedPoint(0.7f, 0.7f)))

        // Simulate pulling top-left corner across the opposite edge (self-intersecting twist)
        val twisted = q.withCorner(0, NormalizedPoint(0.6f, 0.6f))
        assertFalse(twisted.isConvexAndNonDegenerate())
    }
}
