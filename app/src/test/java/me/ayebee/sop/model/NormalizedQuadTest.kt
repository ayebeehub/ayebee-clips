package me.ayebee.sop.model

import org.junit.Assert.assertEquals
import org.junit.Test

class NormalizedQuadTest {

    @Test
    fun withCorner_clampsOutOfBoundsCoordinates() {
        val q = NormalizedQuad.centeredDefault()
        val updated = q.withCorner(0, NormalizedPoint(-0.2f, 1.4f))
        assertEquals(0f, updated.topLeft.x, 1e-6f)
        assertEquals(1f, updated.topLeft.y, 1e-6f)
        assertEquals(q.bottomRight, updated.bottomRight)
    }

    @Test
    fun displayDimensions_swapOnQuarterTurn() {
        val q = NormalizedQuad.centeredDefault()
        val p0 = StagedPhoto("1", "p", q, "a", "b", width = 1800, height = 1200, rotationDeg = 0)
        assertEquals(1800, p0.displayWidth())
        assertEquals(1200, p0.displayHeight())

        val p90 = p0.copy(rotationDeg = 90)
        assertEquals(1200, p90.displayWidth())
        assertEquals(1800, p90.displayHeight())

        val p180 = p0.copy(rotationDeg = 180)
        assertEquals(1800, p180.displayWidth())
        assertEquals(1200, p180.displayHeight())
    }

    @Test
    fun cropRect_roundTripsAcrossAllQuarterTurns() {
        val orig = NormalizedCropRect(left = 0.1f, top = 0.2f, right = 0.7f, bottom = 0.85f)
        for (deg in listOf(0, 90, 180, 270)) {
            val back = orig.toDisplaySpace(deg).fromDisplaySpace(deg)
            assertEquals("left@$deg", orig.left, back.left, 1e-5f)
            assertEquals("top@$deg", orig.top, back.top, 1e-5f)
            assertEquals("right@$deg", orig.right, back.right, 1e-5f)
            assertEquals("bottom@$deg", orig.bottom, back.bottom, 1e-5f)
        }
        // Check exact 90° CW mapping: unrotated top-left (0.1, 0.2) -> rotated top-right (0.8, 0.1)
        val rot90 = orig.toDisplaySpace(90)
        assertEquals(0.15f, rot90.left, 1e-5f)
        assertEquals(0.1f, rot90.top, 1e-5f)
        assertEquals(0.8f, rot90.right, 1e-5f)
        assertEquals(0.7f, rot90.bottom, 1e-5f)
    }

    @Test
    fun cropRectAndPoint_handleNaNSafely() {
        val badPt = NormalizedPoint(Float.NaN, Float.POSITIVE_INFINITY).clamped()
        assertEquals(0.5f, badPt.x, 1e-6f)
        assertEquals(0.5f, badPt.y, 1e-6f)

        val badCrop = NormalizedCropRect(Float.NaN, Float.NEGATIVE_INFINITY, Float.NaN, Float.POSITIVE_INFINITY).clamped()
        assertEquals(0f, badCrop.left, 1e-6f)
        assertEquals(0f, badCrop.top, 1e-6f)
        assertEquals(1f, badCrop.right, 1e-6f)
        assertEquals(1f, badCrop.bottom, 1e-6f)
    }
}
