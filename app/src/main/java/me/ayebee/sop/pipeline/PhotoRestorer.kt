package me.ayebee.sop.pipeline

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Minimal deterministic restoration pass for Milestone 1 (PRD R1, R2, R5).
 * No AI, no redrawing, nothing invented. Gently corrects colour cast, compressed contrast,
 * mild fading, noise, and softness while keeping well-exposed prints natural.
 */
object PhotoRestorer {

    private const val HIST_BINS = 256

    fun restore(srcBgr: Mat): Mat {
        val balanced = gentleGreyWorld(srcBgr)
        val lab = Mat()
        Imgproc.cvtColor(balanced, lab, Imgproc.COLOR_BGR2Lab)
        balanced.release()

        val channels = ArrayList<Mat>()
        Core.split(lab, channels)
        val l = channels[0]
        val a = channels[1]
        val b = channels[2]

        // Measure dynamic range on L to avoid over-processing already well-exposed prints (R5).
        val (p2, p98) = percentiles(l, 0.02, 0.98)
        val span = max(1, p98 - p2)
        val fadeFactor = ((225.0 - span) / 110.0).coerceIn(0.0, 1.0)

        val lRestored = restoreLuminance(l, p2, p98, fadeFactor)
        val aRestored = if (fadeFactor > 0.15) boostChroma(a, 1.0 + 0.12 * fadeFactor) else a.clone()
        val bRestored = if (fadeFactor > 0.15) boostChroma(b, 1.0 + 0.12 * fadeFactor) else b.clone()

        l.release()
        a.release()
        b.release()
        channels.clear()

        val mergedLab = Mat()
        Core.merge(listOf(lRestored, aRestored, bRestored), mergedLab)
        lRestored.release()
        aRestored.release()
        bRestored.release()
        lab.release()

        val restoredBgr = Mat()
        Imgproc.cvtColor(mergedLab, restoredBgr, Imgproc.COLOR_Lab2BGR)
        mergedLab.release()

        // Mild denoise + gentle unsharp mask (never smears faces or creates halos)
        val denoised = Mat()
        Imgproc.bilateralFilter(restoredBgr, denoised, 5, 18.0, 18.0)
        restoredBgr.release()

        val blurred = Mat()
        Imgproc.GaussianBlur(denoised, blurred, Size(0.0, 0.0), 1.2)
        val sharpened = Mat()
        val amount = 0.30
        Core.addWeighted(denoised, 1.0 + amount, blurred, -amount, 0.0, sharpened)
        denoised.release()
        blurred.release()

        return sharpened
    }

    private fun gentleGreyWorld(srcBgr: Mat): Mat {
        val channels = ArrayList<Mat>()
        Core.split(srcBgr, channels)
        val means = DoubleArray(3) { Core.mean(channels[it]).`val`[0].coerceAtLeast(1.0) }
        val avg = (means[0] + means[1] + means[2]) / 3.0

        // Blend only 45% toward neutral and clamp gains so warm scenes stay natural.
        val strength = 0.45
        for (c in 0 until 3) {
            val rawGain = (avg / means[c]).coerceIn(0.84, 1.20)
            val gain = 1.0 + (rawGain - 1.0) * strength
            if (abs(gain - 1.0) > 0.01) {
                channels[c].convertTo(channels[c], CvType.CV_8U, gain, 0.0)
            }
        }

        val out = Mat()
        Core.merge(channels, out)
        channels.forEach { it.release() }
        return out
    }

    private fun restoreLuminance(l: Mat, p2: Int, p98: Int, fadeFactor: Double): Mat {
        val stretched = Mat()
        if (fadeFactor > 0.05) {
            val targetLow = 8.0
            val targetHigh = 247.0
            val alpha = (targetHigh - targetLow) / max(20, p98 - p2)
            val beta = targetLow - p2 * alpha
            val rawStretch = Mat()
            l.convertTo(rawStretch, CvType.CV_8U, alpha, beta)
            Core.addWeighted(l, 1.0 - fadeFactor * 0.70, rawStretch, fadeFactor * 0.70, 0.0, stretched)
            rawStretch.release()
        } else {
            l.copyTo(stretched)
        }

        val clahe = Imgproc.createCLAHE(1.5, Size(8.0, 8.0))
        val eq = Mat()
        clahe.apply(stretched, eq)

        val claheBlend = 0.18 + 0.25 * fadeFactor
        val out = Mat()
        Core.addWeighted(stretched, 1.0 - claheBlend, eq, claheBlend, 0.0, out)
        stretched.release()
        eq.release()
        return out
    }

    private fun boostChroma(channel: Mat, factor: Double): Mat {
        val out = Mat()
        channel.convertTo(out, CvType.CV_8U, factor, 128.0 * (1.0 - factor))
        return out
    }

    private fun percentiles(gray: Mat, lowFrac: Double, highFrac: Double): Pair<Int, Int> {
        val hist = IntArray(HIST_BINS)
        val total = gray.rows() * gray.cols()
        if (total <= 0) return 0 to 255
        val rowBuf = ByteArray(gray.cols())
        for (r in 0 until gray.rows()) {
            gray.get(r, 0, rowBuf)
            for (c in rowBuf) {
                hist[c.toInt() and 0xFF]++
            }
        }
        val lowTarget = (total * lowFrac).toInt()
        val highTarget = (total * highFrac).toInt()
        var acc = 0
        var low = 0
        var high = 255
        for (i in 0 until HIST_BINS) {
            acc += hist[i]
            if (acc >= lowTarget) {
                low = i
                break
            }
        }
        acc = 0
        for (i in 0 until HIST_BINS) {
            acc += hist[i]
            if (acc >= highTarget) {
                high = i
                break
            }
        }
        return low to max(low + 1, high)
    }
}
