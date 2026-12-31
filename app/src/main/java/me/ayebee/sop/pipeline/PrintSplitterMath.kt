package me.ayebee.sop.pipeline

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure-Kotlin background modeling & geometry helpers for PrintSplitter v3.
 * Kept free of OpenCV native calls so JVM unit tests can verify dark-wood, checkered-tile,
 * grass, and multi-colored cloth scenarios directly.
 */
object PrintSplitterMath {

    data class LabMode(
        val l: Float,
        val a: Float,
        val b: Float,
        val weight: Double,
    )

    /**
     * Extracts up to [maxModes] dominant Lab color clusters from the outer border ring of the image.
     * Supports solid backgrounds (1 cluster), checkered/tiled floors (2-3 clusters),
     * sunlit+shaded grass, and multi-colored cloths (up to 6 clusters).
     */
    fun computeBackgroundModesFromLab(
        labBytes: ByteArray,
        w: Int,
        h: Int,
        maxModes: Int = 6,
        binSize: Int = 14,
        minModeFraction: Double = 0.06,
    ): List<LabMode> {
        if (w <= 0 || h <= 0 || labBytes.size < w * h * 3) {
            return listOf(LabMode(128f, 128f, 128f, 1.0))
        }
        val ring = max(6, min(w, h) / 14)
        val counts = HashMap<Int, Int>()
        val sumL = HashMap<Int, Double>()
        val sumA = HashMap<Int, Double>()
        val sumB = HashMap<Int, Double>()
        var totalSamples = 0

        val step = max(1, min(w, h) / 220)
        for (y in 0 until h step step) {
            val isEdgeY = y < ring || y >= h - ring
            for (x in 0 until w step step) {
                if (!isEdgeY && x >= ring && x < w - ring) continue
                val idx = (y * w + x) * 3
                val lv = labBytes[idx].toInt() and 0xFF
                val av = labBytes[idx + 1].toInt() and 0xFF
                val bv = labBytes[idx + 2].toInt() and 0xFF
                val code = (lv / binSize) * 10000 + (av / binSize) * 100 + (bv / binSize)
                counts[code] = (counts[code] ?: 0) + 1
                sumL[code] = (sumL[code] ?: 0.0) + lv
                sumA[code] = (sumA[code] ?: 0.0) + av
                sumB[code] = (sumB[code] ?: 0.0) + bv
                totalSamples++
            }
        }
        if (totalSamples == 0 || counts.isEmpty()) {
            return listOf(LabMode(128f, 128f, 128f, 1.0))
        }

        val sortedBins = counts.entries.sortedByDescending { it.value }
        val modes = mutableListOf<LabMode>()
        for (entry in sortedBins) {
            val frac = entry.value.toDouble() / totalSamples
            if (modes.isNotEmpty() && frac < minModeFraction) break
            val code = entry.key
            val cnt = entry.value.toDouble()
            val ml = (sumL[code]!! / cnt).toFloat()
            val ma = (sumA[code]!! / cnt).toFloat()
            val mb = (sumB[code]!! / cnt).toFloat()
            // Merge into an existing close mode so slight grass/wood noise doesn't split one surface
            val mergeIdx = modes.indexOfFirst { weightedLabDistance(ml, ma, mb, it) < 18.0 }
            if (mergeIdx >= 0) {
                val existing = modes[mergeIdx]
                val totalW = existing.weight + frac
                val alpha = frac / totalW
                modes[mergeIdx] = LabMode(
                    l = (existing.l * (1.0 - alpha) + ml * alpha).toFloat(),
                    a = (existing.a * (1.0 - alpha) + ma * alpha).toFloat(),
                    b = (existing.b * (1.0 - alpha) + mb * alpha).toFloat(),
                    weight = totalW,
                )
            } else if (modes.size < maxModes) {
                modes += LabMode(ml, ma, mb, frac)
            }
        }
        return modes.ifEmpty { listOf(LabMode(128f, 128f, 128f, 1.0)) }
    }

    fun weightedLabDistance(l: Float, a: Float, b: Float, mode: LabMode): Double {
        val dL = l - mode.l
        val dA = a - mode.a
        val dB = b - mode.b
        return sqrt(dL * dL + 1.5 * dA * dA + 1.5 * dB * dB)
    }

    fun minDistanceToModes(l: Float, a: Float, b: Float, modes: List<LabMode>): Double {
        var best = Double.MAX_VALUE
        for (m in modes) {
            val d = weightedLabDistance(l, a, b, m)
            if (d < best) best = d
        }
        return best
    }

    /**
     * Builds a binary foreground mask (0 or 255) where a pixel is marked foreground only if
     * it differs from ALL learned background modes by at least [distThresh].
     */
    fun buildMultiModeForegroundMask(
        labBytes: ByteArray,
        w: Int,
        h: Int,
        modes: List<LabMode>,
        distThresh: Double,
    ): ByteArray {
        val out = ByteArray(w * h)
        val threshSq = distThresh * distThresh
        for (p in 0 until w * h) {
            val idx = p * 3
            val lv = (labBytes[idx].toInt() and 0xFF).toFloat()
            val av = (labBytes[idx + 1].toInt() and 0xFF).toFloat()
            val bv = (labBytes[idx + 2].toInt() and 0xFF).toFloat()
            var bestSq = Double.MAX_VALUE
            for (m in modes) {
                val dL = lv - m.l
                val dA = av - m.a
                val dB = bv - m.b
                val dSq = dL * dL + 1.5 * dA * dA + 1.5 * dB * dB
                if (dSq < bestSq) bestSq = dSq
                if (bestSq < threshSq) break
            }
            if (bestSq >= threshSq) out[p] = 255.toByte()
        }
        return out
    }

    /**
     * Returns true if the sampled interior pixels are mostly indistinguishable from a background
     * cluster (used to suppress empty floor tiles on tiled/checkered surfaces).
     */
    fun fractionMatchingBackground(
        sampleLab: List<FloatArray>,
        modes: List<LabMode>,
        matchDist: Double = 16.0,
    ): Double {
        if (sampleLab.isEmpty() || modes.isEmpty()) return 0.0
        val matches = sampleLab.count { px ->
            minDistanceToModes(px[0], px[1], px[2], modes) < matchDist
        }
        return matches.toDouble() / sampleLab.size
    }

    /**
     * Scores how parallel opposite sides of a quad are (0..1).
     * Real prints (even tilted under perspective) score high; jagged grass/shadow blobs score low.
     */
    fun oppositeEdgeParallelism(
        x0: Double, y0: Double,
        x1: Double, y1: Double,
        x2: Double, y2: Double,
        x3: Double, y3: Double,
    ): Double {
        fun cosine(ax: Double, ay: Double, bx: Double, by: Double): Double {
            val denom = sqrt(ax * ax + ay * ay) * sqrt(bx * bx + by * by)
            if (denom < 1e-6) return 0.0
            return abs((ax * bx + ay * by) / denom).coerceIn(0.0, 1.0)
        }
        val topBot = cosine(x1 - x0, y1 - y0, x2 - x3, y2 - y3)
        val leftRight = cosine(x3 - x0, y3 - y0, x2 - x1, y2 - y1)
        return min(topBot, leftRight)
    }

    /**
     * Computes fraction of pixels in a region that match any single dominant mode.
     * On grass/busy rugs, background variance is high; a smooth photo interior has higher coherence.
     */
    fun backgroundIsBusy(modes: List<LabMode>, borderGradMean: Double): Boolean {
        return modes.size >= 3 || borderGradMean > 24.0
    }
}
