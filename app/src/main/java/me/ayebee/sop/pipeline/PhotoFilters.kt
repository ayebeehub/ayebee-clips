package me.ayebee.sop.pipeline

import me.ayebee.sop.model.NormalizedCropRect
import me.ayebee.sop.model.PhotoFilter
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Deterministic on-device crop + 8 preset filters (no AI, nothing redrawn).
 * Works directly on BGR OpenCV Mats so saved JPEGs match the selected look exactly.
 */
object PhotoFilters {

    /**
     * Applies a normalized crop rect in the photo's unrotated image coordinates.
     * Always returns a freshly allocated Mat.
     */
    fun applyCrop(srcBgr: Mat, crop: NormalizedCropRect): Mat {
        val c = crop.clamped(minSpan = 0.12f)
        if (c.isFullFrame()) return srcBgr.clone()
        val w = srcBgr.cols()
        val h = srcBgr.rows()
        if (w < 2 || h < 2) return srcBgr.clone()
        val minSpan = kotlin.math.min(16, kotlin.math.min(w, h))
        val x = (c.left * w).roundToInt().coerceIn(0, max(0, w - minSpan))
        val y = (c.top * h).roundToInt().coerceIn(0, max(0, h - minSpan))
        val cw = ((c.right - c.left) * w).roundToInt().coerceIn(minSpan, w - x)
        val ch = ((c.bottom - c.top) * h).roundToInt().coerceIn(minSpan, h - y)
        return Mat(srcBgr, Rect(x, y, cw, ch)).clone()
    }

    /**
     * Applies the chosen filter preset deterministically on a BGR Mat.
     * Always returns a freshly allocated Mat (caller releases input).
     */
    fun applyFilter(srcBgr: Mat, filter: PhotoFilter): Mat {
        return when (filter) {
            PhotoFilter.ORIGINAL -> srcBgr.clone()
            PhotoFilter.AUTO_RESTORE -> PhotoRestorer.restore(srcBgr)
            PhotoFilter.WARM -> applyWarm(srcBgr)
            PhotoFilter.COOL -> applyCool(srcBgr)
            PhotoFilter.VIVID -> applyVivid(srcBgr)
            PhotoFilter.CRISP -> applyCrisp(srcBgr)
            PhotoFilter.SOFT_FADE -> applySoftFade(srcBgr)
            PhotoFilter.BW -> applyBlackAndWhite(srcBgr)
            PhotoFilter.SEPIA -> applySepia(srcBgr)
        }
    }

    private fun applyWarm(srcBgr: Mat): Mat {
        val ch = ArrayList<Mat>()
        Core.split(srcBgr, ch)
        ch[0].convertTo(ch[0], CvType.CV_8U, 0.90, -2.0)  // B slightly down
        ch[1].convertTo(ch[1], CvType.CV_8U, 1.02, 2.0)   // G gentle lift
        ch[2].convertTo(ch[2], CvType.CV_8U, 1.10, 6.0)   // R warm lift
        val out = Mat()
        Core.merge(ch, out)
        ch.forEach { it.release() }
        return out
    }

    private fun applyCool(srcBgr: Mat): Mat {
        val ch = ArrayList<Mat>()
        Core.split(srcBgr, ch)
        ch[0].convertTo(ch[0], CvType.CV_8U, 1.12, 6.0)   // B cool lift
        ch[1].convertTo(ch[1], CvType.CV_8U, 1.02, 1.0)   // G slight lift
        ch[2].convertTo(ch[2], CvType.CV_8U, 0.90, -3.0)  // R down
        val out = Mat()
        Core.merge(ch, out)
        ch.forEach { it.release() }
        return out
    }

    private fun applyVivid(srcBgr: Mat): Mat {
        val lab = Mat()
        Imgproc.cvtColor(srcBgr, lab, Imgproc.COLOR_BGR2Lab)
        val ch = ArrayList<Mat>()
        Core.split(lab, ch)
        lab.release()
        ch[0].convertTo(ch[0], CvType.CV_8U, 1.08, -8.0)              // crisp contrast
        ch[1].convertTo(ch[1], CvType.CV_8U, 1.32, 128.0 * (1 - 1.32)) // rich chroma a
        ch[2].convertTo(ch[2], CvType.CV_8U, 1.32, 128.0 * (1 - 1.32)) // rich chroma b
        val merged = Mat()
        Core.merge(ch, merged)
        ch.forEach { it.release() }
        val out = Mat()
        Imgproc.cvtColor(merged, out, Imgproc.COLOR_Lab2BGR)
        merged.release()
        return out
    }

    private fun applyCrisp(srcBgr: Mat): Mat {
        val lab = Mat()
        Imgproc.cvtColor(srcBgr, lab, Imgproc.COLOR_BGR2Lab)
        val ch = ArrayList<Mat>()
        Core.split(lab, ch)
        lab.release()
        val clahe = Imgproc.createCLAHE(2.2, Size(8.0, 8.0))
        val eq = Mat()
        clahe.apply(ch[0], eq)
        Core.addWeighted(ch[0], 0.55, eq, 0.45, 0.0, ch[0])
        eq.release()
        val merged = Mat()
        Core.merge(ch, merged)
        ch.forEach { it.release() }
        val contrasted = Mat()
        Imgproc.cvtColor(merged, contrasted, Imgproc.COLOR_Lab2BGR)
        merged.release()

        val blurred = Mat()
        Imgproc.GaussianBlur(contrasted, blurred, Size(0.0, 0.0), 1.1)
        val out = Mat()
        Core.addWeighted(contrasted, 1.45, blurred, -0.45, 0.0, out)
        contrasted.release()
        blurred.release()
        return out
    }

    private fun applySoftFade(srcBgr: Mat): Mat {
        val out = Mat()
        // Gently lift shadows, compress highlights, slightly soften saturation
        srcBgr.convertTo(out, CvType.CV_8U, 0.84, 24.0)
        val gray = Mat()
        Imgproc.cvtColor(out, gray, Imgproc.COLOR_BGR2GRAY)
        val grayBgr = Mat()
        Imgproc.cvtColor(gray, grayBgr, Imgproc.COLOR_GRAY2BGR)
        gray.release()
        val blended = Mat()
        Core.addWeighted(out, 0.78, grayBgr, 0.22, 0.0, blended)
        out.release()
        grayBgr.release()
        return blended
    }

    private fun applyBlackAndWhite(srcBgr: Mat): Mat {
        val gray = Mat()
        Imgproc.cvtColor(srcBgr, gray, Imgproc.COLOR_BGR2GRAY)
        val clahe = Imgproc.createCLAHE(1.8, Size(8.0, 8.0))
        val eq = Mat()
        clahe.apply(gray, eq)
        val balanced = Mat()
        Core.addWeighted(gray, 0.60, eq, 0.40, 0.0, balanced)
        gray.release()
        eq.release()
        balanced.convertTo(balanced, CvType.CV_8U, 1.10, -10.0)
        val out = Mat()
        Imgproc.cvtColor(balanced, out, Imgproc.COLOR_GRAY2BGR)
        balanced.release()
        return out
    }

    private fun applySepia(srcBgr: Mat): Mat {
        val kernel = Mat(3, 3, CvType.CV_32F)
        // OpenCV channels are BGR order:
        // B' = 0.131 B + 0.534 G + 0.272 R
        // G' = 0.168 B + 0.686 G + 0.349 R
        // R' = 0.189 B + 0.769 G + 0.393 R
        kernel.put(
            0, 0,
            0.131, 0.534, 0.272,
            0.168, 0.686, 0.349,
            0.189, 0.769, 0.393,
        )
        val out = Mat()
        Core.transform(srcBgr, out, kernel)
        kernel.release()
        return out
    }
}
