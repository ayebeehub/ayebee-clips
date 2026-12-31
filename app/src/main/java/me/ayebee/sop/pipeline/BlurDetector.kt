package me.ayebee.sop.pipeline

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max

/**
 * Deterministic on-device blur detector (PRD §8.1 C7).
 * Uses variance of Laplacian on a downsampled grayscale frame (~512 px max edge).
 */
object BlurDetector {

    const val DEFAULT_BLUR_THRESHOLD = 65.0

    /** Pure-Kotlin threshold gate kept separate for JVM unit tests. */
    fun isBlurryVariance(variance: Double, threshold: Double = DEFAULT_BLUR_THRESHOLD): Boolean =
        variance < threshold

    /**
     * Measures sharpness as the Laplacian variance of a BGR Mat.
     * Higher values mean sharper edges; very low values indicate motion blur or out-of-focus shots.
     */
    fun measureSharpness(bgr: Mat): Double {
        if (bgr.empty() || bgr.cols() < 32 || bgr.rows() < 32) return DEFAULT_BLUR_THRESHOLD * 2
        val maxDim = max(bgr.cols(), bgr.rows()).toDouble()
        val scale = if (maxDim > 512.0) 512.0 / maxDim else 1.0
        val small = Mat()
        if (scale < 0.99) {
            Imgproc.resize(bgr, small, Size(bgr.cols() * scale, bgr.rows() * scale), 0.0, 0.0, Imgproc.INTER_AREA)
        } else {
            bgr.copyTo(small)
        }
        val gray = Mat()
        val lap = Mat()
        val mean = MatOfDouble()
        val std = MatOfDouble()
        return try {
            Imgproc.cvtColor(small, gray, Imgproc.COLOR_BGR2GRAY)
            Imgproc.Laplacian(gray, lap, CvType.CV_64F)
            Core.meanStdDev(lap, mean, std)
            val sd = std.toArray().firstOrNull() ?: 0.0
            sd * sd
        } finally {
            small.release()
            gray.release()
            lap.release()
            mean.release()
            std.release()
        }
    }

    fun isBlurry(bgr: Mat, threshold: Double = DEFAULT_BLUR_THRESHOLD): Pair<Boolean, Double> {
        val score = measureSharpness(bgr)
        return isBlurryVariance(score, threshold) to score
    }
}
