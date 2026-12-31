package me.ayebee.sop.pipeline

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max

/**
 * Conservative deterministic orientation detector for sideways printed photos (PRD §8.3 S3).
 *
 * Uses directional Sobel energy (strong horizontal horizon/ground lines vs vertical edges) combined
 * with top-vs-bottom luminance balance (brighter sky/ceiling on top when upright).
 * Returns 0 when ambiguous so correctly oriented prints are never wrongly rotated.
 */
object AutoRotator {

    /**
     * Pure-Kotlin decision rule (unit-testable on the JVM).
     *
     * @param leftMean Average luminance of the left 25% strip
     * @param rightMean Average luminance of the right 25% strip
     * @param topMean Average luminance of the top 25% strip
     * @param bottomMean Average luminance of the bottom 25% strip
     * @param horizGradSum Sum of |SobelY| (horizontal edges, typical of horizons)
     * @param vertGradSum Sum of |SobelX| (vertical edges, rotated horizons)
     * @return clockwise rotation in degrees (0, 90, 270)
     */
    fun suggestClockwiseRotation(
        leftMean: Double,
        rightMean: Double,
        topMean: Double,
        bottomMean: Double,
        horizGradSum: Double,
        vertGradSum: Double,
    ): Int {
        val total = max(1.0, horizGradSum + vertGradSum)
        val vertRatio = vertGradSum / total
        val tbDiff = topMean - bottomMean
        val lrDiff = leftMean - rightMean

        // Only suggest rotating if vertical horizon-like edges strongly dominate AND left/right sky contrast is clear
        if (vertRatio < 0.60) return 0
        if (kotlin.math.abs(lrDiff) < 18.0) return 0
        if (kotlin.math.abs(lrDiff) < kotlin.math.abs(tbDiff) * 1.45) return 0

        // Bright left side -> rotate 90° clockwise so left moves to top
        // Bright right side -> rotate 270° clockwise so right moves to top
        return if (lrDiff > 0) 90 else 270
    }

    fun detectSuggestedRotationDeg(bgr: Mat): Int {
        if (bgr.empty() || bgr.cols() < 64 || bgr.rows() < 64) return 0
        val maxDim = max(bgr.cols(), bgr.rows()).toDouble()
        val scale = if (maxDim > 256.0) 256.0 / maxDim else 1.0
        val small = Mat()
        if (scale < 0.99) {
            Imgproc.resize(bgr, small, Size(bgr.cols() * scale, bgr.rows() * scale), 0.0, 0.0, Imgproc.INTER_AREA)
        } else {
            bgr.copyTo(small)
        }
        val gray = Mat()
        val gx = Mat()
        val gy = Mat()
        val ax = Mat()
        val ay = Mat()
        return try {
            Imgproc.cvtColor(small, gray, Imgproc.COLOR_BGR2GRAY)
            val w = gray.cols()
            val h = gray.rows()
            val stripW = max(1, w / 4)
            val stripH = max(1, h / 4)

            val leftMean = Core.mean(gray.submat(0, h, 0, stripW)).`val`[0]
            val rightMean = Core.mean(gray.submat(0, h, w - stripW, w)).`val`[0]
            val topMean = Core.mean(gray.submat(0, stripH, 0, w)).`val`[0]
            val bottomMean = Core.mean(gray.submat(h - stripH, h, 0, w)).`val`[0]

            Imgproc.Sobel(gray, gx, CvType.CV_32F, 1, 0, 3)
            Imgproc.Sobel(gray, gy, CvType.CV_32F, 0, 1, 3)
            Core.convertScaleAbs(gx, ax)
            Core.convertScaleAbs(gy, ay)
            val vertSum = Core.sumElems(ax).`val`[0]
            val horizSum = Core.sumElems(ay).`val`[0]

            suggestClockwiseRotation(leftMean, rightMean, topMean, bottomMean, horizSum, vertSum)
        } finally {
            small.release()
            gray.release()
            gx.release()
            gy.release()
            ax.release()
            ay.release()
        }
    }
}
