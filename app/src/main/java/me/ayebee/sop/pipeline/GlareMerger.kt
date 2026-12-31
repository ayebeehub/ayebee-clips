package me.ayebee.sop.pipeline

import org.opencv.calib3d.Calib3d
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.DMatch
import org.opencv.core.Mat
import org.opencv.core.MatOfDMatch
import org.opencv.core.MatOfKeyPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.features2d.BFMatcher
import org.opencv.features2d.ORB
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Aligns 2..5 handheld shots to the centre reference frame (index 0) via ORB + RANSAC homography,
 * then composites per-pixel using a valid-mask median to strip moving specular glare patches.
 *
 * Implements PRD G1 & G2: never silently saves a ghosted merge when alignment fails.
 */
object GlareMerger {

    private const val ALIGN_MAX_DIM = 1280.0
    private const val ORB_FEATURES = 2500
    private const val LOWE_RATIO = 0.78
    private const val MIN_GOOD_MATCHES = 22
    private const val MIN_INLIERS = 14
    private const val STRIP_HEIGHT = 64

    sealed interface Result {
        data class Merged(
            val image: Mat,
            val alignedCount: Int,
            val totalCount: Int,
        ) : Result

        data class Failed(
            val reason: String,
            val alignedCount: Int,
            val totalCount: Int,
            val perShotDetails: List<String>,
        ) : Result
    }

    fun merge(framesBgr: List<Mat>): Result {
        require(framesBgr.isNotEmpty()) { "framesBgr must not be empty" }
        if (framesBgr.size == 1) {
            return Result.Merged(framesBgr[0].clone(), alignedCount = 1, totalCount = 1)
        }

        val ref = framesBgr[0]
        val width = ref.cols()
        val height = ref.rows()
        val refScale = computeScale(width, height)
        val refSmallGray = toScaledGray(ref, refScale)

        val orb = ORB.create(ORB_FEATURES)
        val matcher = BFMatcher.create(Core.NORM_HAMMING, false)
        val refKp = MatOfKeyPoint()
        val refDesc = Mat()
        orb.detectAndCompute(refSmallGray, Mat(), refKp, refDesc)
        val refKpArr = refKp.toArray()

        val alignedFrames = mutableListOf(ref.clone())
        val validMasks = mutableListOf(Mat.ones(height, width, CvType.CV_8UC1))
        val shotDetails = mutableListOf("Shot 1 (reference)")

        if (refDesc.empty() || refKpArr.size < MIN_GOOD_MATCHES) {
            refSmallGray.release()
            refKp.release()
            refDesc.release()
            alignedFrames.forEach { it.release() }
            validMasks.forEach { it.release() }
            return Result.Failed(
                reason = "Not enough visible detail in shot 1 to align the burst. Hold steadier and retake, or turn Glare removal off for a single shot.",
                alignedCount = 1,
                totalCount = framesBgr.size,
                perShotDetails = shotDetails,
            )
        }

        for (i in 1 until framesBgr.size) {
            val moving = framesBgr[i]
            val movScale = computeScale(moving.cols(), moving.rows())
            val movSmallGray = toScaledGray(moving, movScale)

            val movKp = MatOfKeyPoint()
            val movDesc = Mat()
            orb.detectAndCompute(movSmallGray, Mat(), movKp, movDesc)
            movSmallGray.release()

            if (movDesc.empty() || movKp.rows() < MIN_GOOD_MATCHES) {
                shotDetails += "Shot ${i + 1}: too few features (${movKp.rows()})"
                movKp.release()
                movDesc.release()
                continue
            }

            val knnMatches = ArrayList<MatOfDMatch>()
            matcher.knnMatch(movDesc, refDesc, knnMatches, 2)
            val good = ArrayList<DMatch>()
            for (pair in knnMatches) {
                val arr = pair.toArray()
                if (arr.size >= 2 && arr[0].distance < LOWE_RATIO * arr[1].distance) {
                    good += arr[0]
                }
                pair.release()
            }
            movDesc.release()

            if (good.size < MIN_GOOD_MATCHES) {
                shotDetails += "Shot ${i + 1}: only ${good.size} matches (need $MIN_GOOD_MATCHES)"
                movKp.release()
                continue
            }

            val movKpArr = movKp.toArray()
            val srcPts = MatOfPoint2f(*good.map { movKpArr[it.queryIdx].pt }.toTypedArray())
            val dstPts = MatOfPoint2f(*good.map { refKpArr[it.trainIdx].pt }.toTypedArray())
            val inlierMask = Mat()
            val hSmall = Calib3d.findHomography(srcPts, dstPts, Calib3d.RANSAC, 4.5, inlierMask)
            val inliers = if (!inlierMask.empty()) Core.countNonZero(inlierMask) else 0
            srcPts.release()
            dstPts.release()
            inlierMask.release()
            movKp.release()

            if (hSmall.empty() || inliers < MIN_INLIERS) {
                shotDetails += "Shot ${i + 1}: weak alignment ($inliers inliers)"
                hSmall.release()
                continue
            }

            val hFull = scaleHomography(hSmall, movScale, refScale)
            hSmall.release()

            if (!isSanityHomography(hFull, moving.cols(), moving.rows(), width, height)) {
                shotDetails += "Shot ${i + 1}: extreme angle/scale — skipped"
                hFull.release()
                continue
            }

            val warped = Mat(height, width, ref.type(), Scalar(0.0, 0.0, 0.0))
            Imgproc.warpPerspective(
                moving,
                warped,
                hFull,
                Size(width.toDouble(), height.toDouble()),
                Imgproc.INTER_LINEAR,
                Core.BORDER_CONSTANT,
                Scalar(0.0, 0.0, 0.0),
            )

            val ones = Mat.ones(moving.rows(), moving.cols(), CvType.CV_8UC1)
            val mask = Mat(height, width, CvType.CV_8UC1, Scalar(0.0))
            Imgproc.warpPerspective(
                ones,
                mask,
                hFull,
                Size(width.toDouble(), height.toDouble()),
                Imgproc.INTER_NEAREST,
                Core.BORDER_CONSTANT,
                Scalar(0.0),
            )
            ones.release()
            hFull.release()

            alignedFrames += warped
            validMasks += mask
            shotDetails += "Shot ${i + 1}: aligned ($inliers inliers)"
        }

        refSmallGray.release()
        refKp.release()
        refDesc.release()

        // Allow flexible 2..5 shot bursts (if 4-5 shots taken require at least 3 aligned; if 2-3 taken require at least 2)
        val minRequired = if (framesBgr.size >= 4) 3 else 2
        if (alignedFrames.size < minRequired) {
            alignedFrames.forEach { it.release() }
            validMasks.forEach { it.release() }
            return Result.Failed(
                reason = "Only ${alignedFrames.size} of ${framesBgr.size} shots aligned. Keep the whole page in frame and retake, or turn Glare removal off for 1 shot.",
                alignedCount = alignedFrames.size,
                totalCount = framesBgr.size,
                perShotDetails = shotDetails,
            )
        }

        val merged = try {
            computeMaskedMedian(alignedFrames, validMasks, width, height)
        } finally {
            alignedFrames.forEach { it.release() }
            validMasks.forEach { it.release() }
        }

        return Result.Merged(
            image = merged,
            alignedCount = alignedFrames.size,
            totalCount = framesBgr.size,
        )
    }

    internal fun computeMaskedMedian(
        frames: List<Mat>,
        masks: List<Mat>,
        width: Int,
        height: Int,
    ): Mat {
        val n = frames.size
        val channels = frames[0].channels()
        val output = Mat(height, width, frames[0].type())

        val frameRowBufs = Array(n) { ByteArray(STRIP_HEIGHT * width * channels) }
        val maskRowBufs = Array(n) { ByteArray(STRIP_HEIGHT * width) }
        val outBuf = ByteArray(STRIP_HEIGHT * width * channels)
        val vals = IntArray(n)

        var yStart = 0
        while (yStart < height) {
            val rows = min(STRIP_HEIGHT, height - yStart)
            val pixelCount = rows * width
            val byteCount = pixelCount * channels

            for (i in 0 until n) {
                val fSub = frames[i].rowRange(yStart, yStart + rows)
                fSub.get(0, 0, frameRowBufs[i])
                fSub.release()
                val mSub = masks[i].rowRange(yStart, yStart + rows)
                mSub.get(0, 0, maskRowBufs[i])
                mSub.release()
            }

            for (p in 0 until pixelCount) {
                val baseByte = p * channels
                for (c in 0 until channels) {
                    var count = 0
                    for (i in 0 until n) {
                        if (maskRowBufs[i][p].toInt() != 0) {
                            vals[count++] = frameRowBufs[i][baseByte + c].toInt() and 0xFF
                        }
                    }
                    val chosen = if (count == 0) {
                        frameRowBufs[0][baseByte + c].toInt() and 0xFF
                    } else if (count == 1) {
                        vals[0]
                    } else if (count == 2) {
                        // With only 2 aligned shots, pick the darker pixel to reject a specular glare spike!
                        min(vals[0], vals[1])
                    } else {
                        medianInPlace(vals, count)
                    }
                    outBuf[baseByte + c] = chosen.toByte()
                }
            }

            val outSub = output.rowRange(yStart, yStart + rows)
            val putData = if (byteCount == outBuf.size) outBuf else outBuf.copyOf(byteCount)
            outSub.put(0, 0, putData)
            outSub.release()
            yStart += rows
        }

        return output
    }

    private fun medianInPlace(arr: IntArray, count: Int): Int {
        for (i in 1 until count) {
            val key = arr[i]
            var j = i - 1
            while (j >= 0 && arr[j] > key) {
                arr[j + 1] = arr[j]
                j--
            }
            arr[j + 1] = key
        }
        val mid = count / 2
        return if (count % 2 == 1) arr[mid] else (arr[mid - 1] + arr[mid]) / 2
    }

    private fun computeScale(width: Int, height: Int): Double {
        val maxDim = max(width, height).toDouble()
        return if (maxDim > ALIGN_MAX_DIM) ALIGN_MAX_DIM / maxDim else 1.0
    }

    private fun toScaledGray(src: Mat, scale: Double): Mat {
        val gray = Mat()
        if (src.channels() == 1) {
            src.copyTo(gray)
        } else {
            Imgproc.cvtColor(src, gray, Imgproc.COLOR_BGR2GRAY)
        }
        if (scale >= 0.999) return gray
        val scaled = Mat()
        Imgproc.resize(
            gray,
            scaled,
            Size(src.cols() * scale, src.rows() * scale),
            0.0,
            0.0,
            Imgproc.INTER_AREA,
        )
        gray.release()
        return scaled
    }

    private fun scaleHomography(hSmall: Mat, movScale: Double, refScale: Double): Mat {
        val h = Mat(3, 3, CvType.CV_64F)
        val invRef = 1.0 / refScale
        for (r in 0 until 3) {
            val rowScale = if (r < 2) invRef else 1.0
            for (c in 0 until 3) {
                val colScale = if (c < 2) movScale else 1.0
                val v = hSmall.get(r, c)[0]
                h.put(r, c, v * rowScale * colScale)
            }
        }
        return h
    }

    private fun isSanityHomography(
        h: Mat,
        srcW: Int,
        srcH: Int,
        dstW: Int,
        dstH: Int,
    ): Boolean {
        val srcCorners = MatOfPoint2f(
            Point(0.0, 0.0),
            Point(srcW.toDouble(), 0.0),
            Point(srcW.toDouble(), srcH.toDouble()),
            Point(0.0, srcH.toDouble()),
        )
        val dstCorners = MatOfPoint2f()
        Core.perspectiveTransform(srcCorners, dstCorners, h)
        val pts = dstCorners.toArray()
        srcCorners.release()
        dstCorners.release()

        if (pts.size != 4) return false
        for (p in pts) {
            if (!p.x.isFinite() || !p.y.isFinite()) return false
        }

        var sign = 0.0
        for (i in 0 until 4) {
            val a = pts[i]
            val b = pts[(i + 1) % 4]
            val c = pts[(i + 2) % 4]
            val cross = (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)
            if (abs(cross) < 1.0) return false
            if (sign == 0.0) sign = cross else if (sign * cross <= 0.0) return false
        }

        var area2 = 0.0
        for (i in 0 until 4) {
            val a = pts[i]
            val b = pts[(i + 1) % 4]
            area2 += a.x * b.y - b.x * a.y
        }
        val warpedArea = abs(area2) * 0.5
        val refArea = dstW.toDouble() * dstH.toDouble()
        return warpedArea in (refArea * 0.30)..(refArea * 2.8)
    }
}
