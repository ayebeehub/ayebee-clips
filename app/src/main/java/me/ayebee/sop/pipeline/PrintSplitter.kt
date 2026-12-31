package me.ayebee.sop.pipeline

import me.ayebee.sop.model.DetectedQuad
import me.ayebee.sop.model.NormalizedQuad
import me.ayebee.sop.model.ScanMode
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfInt
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * PrintSplitter v2:
 *  - Detects prints against dark/textured wood, cream/white pages, and cling-film glare.
 *  - Uses RETR_LIST + Sobel edge-support + Lab border-contrast scoring so real print borders win.
 *  - Uses inverted container rejection: if a large box wraps 2+ crisp inner prints, drop the wrapper.
 *  - Uses high-value Lab chroma instead of noisy dark HSV saturation.
 *  - Caps detections at MAX_PRINTS_PER_PAGE (12) and reports honest diagnostics for in-app popups.
 */
object PrintSplitter {

    private const val DETECT_MAX_DIM = 1024.0
    private const val MIN_ASPECT = 0.32
    private const val MAX_ASPECT = 3.0
    private const val MIN_CORNER_DEG = 55.0
    private const val MAX_CORNER_DEG = 125.0
    private const val NMS_IOU_THRESHOLD = 0.35
    const val MAX_PRINTS_PER_PAGE = 12

    data class SplitResult(
        val crops: List<CroppedPrint>,
        val usedWholePageFallback: Boolean,
        val hitPageCap: Boolean = false,
        val rawDetectedCount: Int = crops.size,
        val suspiciousUnderSplit: Boolean = false,
    )

    data class CroppedPrint(
        val quad: DetectedQuad,
        val normalizedQuad: NormalizedQuad,
        val image: Mat,
    )

    data class DetectionOutput(
        val quads: List<DetectedQuad>,
        val hitPageCap: Boolean,
        val rawCount: Int,
        val totalAreaFraction: Double,
    )

    fun detectQuadsWithStats(pageBgr: Mat, mode: ScanMode): DetectionOutput {
        val width = pageBgr.cols()
        val height = pageBgr.rows()
        if (pageBgr.empty() || width < 32 || height < 32) {
            return DetectionOutput(emptyList(), hitPageCap = false, rawCount = 0, totalAreaFraction = 0.0)
        }
        val scale = computeScale(width, height)

        val small = Mat()
        if (scale < 0.999) {
            Imgproc.resize(
                pageBgr,
                small,
                Size(width * scale, height * scale),
                0.0,
                0.0,
                Imgproc.INTER_AREA,
            )
        } else {
            pageBgr.copyTo(small)
        }

        val sw = small.cols()
        val sh = small.rows()
        val pageArea = sw.toDouble() * sh.toDouble()
        val minAreaFrac = if (mode == ScanMode.SINGLE) 0.10 else 0.025
        val maxAreaFrac = if (mode == ScanMode.SINGLE) 0.98 else 0.80
        val isSingle = mode == ScanMode.SINGLE

        val gray = Mat()
        Imgproc.cvtColor(small, gray, Imgproc.COLOR_BGR2GRAY)
        val blurred = Mat()
        Imgproc.GaussianBlur(gray, blurred, Size(5.0, 5.0), 0.0)

        // Sobel gradient magnitude for real edge-support scoring
        val gx = Mat()
        val gy = Mat()
        val gradMag = Mat()
        Imgproc.Sobel(blurred, gx, CvType.CV_32F, 1, 0, 3)
        Imgproc.Sobel(blurred, gy, CvType.CV_32F, 0, 1, 3)
        Core.magnitude(gx, gy, gradMag)
        gx.release()
        gy.release()

        val labU8 = Mat()
        Imgproc.cvtColor(small, labU8, Imgproc.COLOR_BGR2Lab)
        val labBytes = ByteArray(sw * sh * 3)
        labU8.get(0, 0, labBytes)
        val gradFloats = FloatArray(sw * sh)
        gradMag.get(0, 0, gradFloats)

        val k5 = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0))
        val candidates = mutableListOf<Candidate>()

        // Strategy 1: Multi-threshold Canny (standard Gaussian + median-blurred to suppress grass/fabric micro-texture)
        for ((lo, hi) in listOf(20.0 to 70.0, 35.0 to 110.0)) {
            val edges = Mat()
            Imgproc.Canny(blurred, edges, lo, hi)
            val closed = Mat()
            Imgproc.morphologyEx(edges, closed, Imgproc.MORPH_CLOSE, k5)
            collectCandidates(closed, sw, sh, pageArea, minAreaFrac, maxAreaFrac, isSingle, gradFloats, labBytes, bgModes = emptyList(), isBusyBg = false, out = candidates)
            edges.release()
            closed.release()
        }

        // Compute multi-modal Lab background palette once for all remaining strategies & scoring
        val bgModes = PrintSplitterMath.computeBackgroundModesFromLab(labBytes, sw, sh)
        val borderGradMean = computeBorderGradientMean(gradFloats, sw, sh)
        val isBusyBg = PrintSplitterMath.backgroundIsBusy(bgModes, borderGradMean)

        // Backfill strategy 1 scoring awareness by passing bgModes on median-blurred Canny for busy surfaces
        val medianSrc = Mat()
        Imgproc.medianBlur(gray, medianSrc, 7)
        for ((lo, hi) in listOf(22.0 to 75.0, 40.0 to 120.0)) {
            val edges = Mat()
            Imgproc.Canny(medianSrc, edges, lo, hi)
            val closed = Mat()
            Imgproc.morphologyEx(edges, closed, Imgproc.MORPH_CLOSE, k5)
            collectCandidates(closed, sw, sh, pageArea, minAreaFrac, maxAreaFrac, isSingle, gradFloats, labBytes, bgModes, isBusyBg, candidates)
            edges.release()
            closed.release()
        }
        medianSrc.release()

        // Strategy 2: Otsu threshold + inverse
        val otsu = Mat()
        Imgproc.threshold(blurred, otsu, 0.0, 255.0, Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU)
        val otsuClean = Mat()
        Imgproc.morphologyEx(otsu, otsuClean, Imgproc.MORPH_OPEN, k5)
        Imgproc.morphologyEx(otsuClean, otsuClean, Imgproc.MORPH_CLOSE, k5)
        collectCandidates(otsuClean, sw, sh, pageArea, minAreaFrac, maxAreaFrac, isSingle, gradFloats, labBytes, bgModes, isBusyBg, candidates)
        val otsuInv = Mat()
        Core.bitwise_not(otsuClean, otsuInv)
        collectCandidates(otsuInv, sw, sh, pageArea, minAreaFrac, maxAreaFrac, isSingle, gradFloats, labBytes, bgModes, isBusyBg, candidates)
        otsu.release()
        otsuClean.release()
        otsuInv.release()

        // Strategy 3: Multi-modal Lab background distance (handles solid dark wood, checkered tiles, grass, multi-color cloth)
        val kOpen = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(7.0, 7.0))
        for (thresh in doubleArrayOf(18.0, 26.0, 36.0)) {
            val maskBytes = PrintSplitterMath.buildMultiModeForegroundMask(labBytes, sw, sh, bgModes, thresh)
            val bgMask = Mat(sh, sw, CvType.CV_8UC1)
            bgMask.put(0, 0, maskBytes)
            val bgClean = Mat()
            Imgproc.morphologyEx(bgMask, bgClean, Imgproc.MORPH_OPEN, if (isBusyBg) kOpen else k5)
            Imgproc.morphologyEx(bgClean, bgClean, Imgproc.MORPH_CLOSE, k5)
            collectCandidates(bgClean, sw, sh, pageArea, minAreaFrac, maxAreaFrac, isSingle, gradFloats, labBytes, bgModes, isBusyBg, candidates)
            bgMask.release()
            bgClean.release()
        }
        kOpen.release()

        // Strategy 4: High-luminance Lab chroma (replaces noisy dark-pixel HSV saturation)
        val chromaMask = buildChromaMask(labBytes, sw, sh)
        val chromaClean = Mat()
        Imgproc.morphologyEx(chromaMask, chromaClean, Imgproc.MORPH_OPEN, k5)
        Imgproc.morphologyEx(chromaClean, chromaClean, Imgproc.MORPH_CLOSE, k5)
        collectCandidates(chromaClean, sw, sh, pageArea, minAreaFrac, maxAreaFrac, isSingle, gradFloats, labBytes, bgModes, isBusyBg, candidates)
        chromaMask.release()
        chromaClean.release()

        // Strategy 5: Local texture-energy contrast (isolates smooth photo prints on rough grass/wood/carpet)
        if (isBusyBg) {
            val texEnergy = Mat()
            Imgproc.blur(gradMag, texEnergy, Size(15.0, 15.0))
            val texU8 = Mat()
            texEnergy.convertTo(texU8, CvType.CV_8U, 2.0, 0.0)
            val texMask = Mat()
            Imgproc.threshold(texU8, texMask, 0.0, 255.0, Imgproc.THRESH_BINARY_INV or Imgproc.THRESH_OTSU)
            val texClean = Mat()
            Imgproc.morphologyEx(texMask, texClean, Imgproc.MORPH_OPEN, k5)
            Imgproc.morphologyEx(texClean, texClean, Imgproc.MORPH_CLOSE, k5)
            collectCandidates(texClean, sw, sh, pageArea, minAreaFrac, maxAreaFrac, isSingle, gradFloats, labBytes, bgModes, isBusyBg, candidates)
            texEnergy.release()
            texU8.release()
            texMask.release()
            texClean.release()
        }

        // Filter out false-positive empty tiles / busy-background patches when we already learned a rich background palette
        val filteredCandidates = if (isSingle || bgModes.isEmpty()) {
            candidates
        } else {
            candidates.filter { c ->
                val bgMatch = interiorBackgroundMatch(c.quad, labBytes, sw, sh, bgModes)
                if (isBusyBg && bgMatch > 0.72 && c.borderContrast < 0.45) {
                    false
                } else {
                    bgMatch < 0.88 || c.borderContrast > 0.50
                }
            }
        }

        k5.release()
        gradMag.release()
        labU8.release()
        blurred.release()
        gray.release()
        small.release()

        val nmsKept = nonMaxSuppress(filteredCandidates, isSingle)

        // Inverted containment: drop any big merged blob that wraps 2+ smaller crisp prints!
        val afterContainerDrop = if (isSingle) {
            nmsKept
        } else {
            nmsKept.filterIndexed { i, big ->
                val innerCount = nmsKept.indices.count { j ->
                    i != j &&
                        big.area > nmsKept[j].area * 1.45 &&
                        boxContainment(nmsKept[j].quad, big.quad) > 0.72
                }
                innerCount < 2
            }
        }

        // Standard containment: drop a tiny inner detail box sitting inside one single crisp print
        val deduped = if (isSingle) {
            afterContainerDrop
        } else {
            afterContainerDrop.filterIndexed { i, c ->
                afterContainerDrop.indices.none { j ->
                    i != j &&
                        afterContainerDrop[j].area > c.area * 1.45 &&
                        boxContainment(c.quad, afterContainerDrop[j].quad) > 0.78
                }
            }
        }

        val hitCap = !isSingle && deduped.size > MAX_PRINTS_PER_PAGE
        val capped = if (hitCap) deduped.sortedByDescending { it.score }.take(MAX_PRINTS_PER_PAGE) else deduped
        val totalAreaFrac = capped.sumOf { it.area / pageArea }
        val sorted = sortReadingOrder(capped.map { it.quad })
        val invScale = 1.0 / scale

        val fullQuads = sorted.map { q ->
            DetectedQuad(
                topLeft = clampPoint(q.topLeft.x * invScale, q.topLeft.y * invScale, width, height),
                topRight = clampPoint(q.topRight.x * invScale, q.topRight.y * invScale, width, height),
                bottomRight = clampPoint(q.bottomRight.x * invScale, q.bottomRight.y * invScale, width, height),
                bottomLeft = clampPoint(q.bottomLeft.x * invScale, q.bottomLeft.y * invScale, width, height),
            )
        }
        return DetectionOutput(
            quads = fullQuads,
            hitPageCap = hitCap,
            rawCount = deduped.size,
            totalAreaFraction = totalAreaFrac,
        )
    }

    fun splitAndWarp(pageBgr: Mat, mode: ScanMode): SplitResult {
        val output = detectQuadsWithStats(pageBgr, mode)
        if (output.quads.isEmpty()) {
            val fullQuad = DetectedQuad(
                topLeft = Point(0.0, 0.0),
                topRight = Point((pageBgr.cols() - 1).toDouble(), 0.0),
                bottomRight = Point((pageBgr.cols() - 1).toDouble(), (pageBgr.rows() - 1).toDouble()),
                bottomLeft = Point(0.0, (pageBgr.rows() - 1).toDouble()),
            )
            return SplitResult(
                crops = listOf(
                    CroppedPrint(
                        quad = fullQuad,
                        normalizedQuad = NormalizedQuad.fromPixelQuad(fullQuad, pageBgr.cols(), pageBgr.rows()),
                        image = pageBgr.clone(),
                    )
                ),
                usedWholePageFallback = true,
                hitPageCap = false,
                rawDetectedCount = 0,
                suspiciousUnderSplit = mode == ScanMode.ALBUM_PAGE,
            )
        }

        val crops = output.quads.map { quad ->
            CroppedPrint(
                quad = quad,
                normalizedQuad = NormalizedQuad.fromPixelQuad(quad, pageBgr.cols(), pageBgr.rows()),
                image = warpQuad(pageBgr, quad),
            )
        }
        val suspicious = mode == ScanMode.ALBUM_PAGE &&
            crops.size == 1 &&
            output.totalAreaFraction < 0.45

        return SplitResult(
            crops = crops,
            usedWholePageFallback = false,
            hitPageCap = output.hitPageCap,
            rawDetectedCount = output.rawCount,
            suspiciousUnderSplit = suspicious,
        )
    }

    fun warpQuad(src: Mat, quad: DetectedQuad): Mat {
        val topW = hypot(quad.topRight.x - quad.topLeft.x, quad.topRight.y - quad.topLeft.y)
        val botW = hypot(quad.bottomRight.x - quad.bottomLeft.x, quad.bottomRight.y - quad.bottomLeft.y)
        val leftH = hypot(quad.bottomLeft.x - quad.topLeft.x, quad.bottomLeft.y - quad.topLeft.y)
        val rightH = hypot(quad.bottomRight.x - quad.topRight.x, quad.bottomRight.y - quad.topRight.y)

        val outW = max(16, max(topW, botW).roundToInt())
        val outH = max(16, max(leftH, rightH).roundToInt())

        val srcPts = MatOfPoint2f(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft)
        val dstPts = MatOfPoint2f(
            Point(0.0, 0.0),
            Point((outW - 1).toDouble(), 0.0),
            Point((outW - 1).toDouble(), (outH - 1).toDouble()),
            Point(0.0, (outH - 1).toDouble()),
        )
        val transform = Imgproc.getPerspectiveTransform(srcPts, dstPts)
        val dst = Mat()
        Imgproc.warpPerspective(
            src,
            dst,
            transform,
            Size(outW.toDouble(), outH.toDouble()),
            Imgproc.INTER_CUBIC,
        )
        srcPts.release()
        dstPts.release()
        transform.release()
        return dst
    }

    private fun buildChromaMask(labBytes: ByteArray, w: Int, h: Int): Mat {
        val out = ByteArray(w * h)
        val chromaThreshSq = 14.0 * 14.0
        for (p in 0 until w * h) {
            val idx = p * 3
            val l = labBytes[idx].toInt() and 0xFF
            if (l < 55) continue
            val da = (labBytes[idx + 1].toInt() and 0xFF) - 128.0
            val db = (labBytes[idx + 2].toInt() and 0xFF) - 128.0
            if (da * da + db * db >= chromaThreshSq) out[p] = 255.toByte()
        }
        val mask = Mat(h, w, CvType.CV_8UC1)
        mask.put(0, 0, out)
        return mask
    }

    private data class Candidate(
        val quad: DetectedQuad,
        val area: Double,
        val score: Double,
        val borderContrast: Double,
    )

    private fun computeBorderGradientMean(gradFloats: FloatArray, w: Int, h: Int): Double {
        val ring = max(6, min(w, h) / 14)
        var sum = 0.0
        var count = 0
        for (y in 0 until h step 3) {
            val isEdgeY = y < ring || y >= h - ring
            for (x in 0 until w step 3) {
                if (!isEdgeY && x >= ring && x < w - ring) continue
                sum += gradFloats[y * w + x]
                count++
            }
        }
        return if (count > 0) sum / count else 0.0
    }

    private fun interiorBackgroundMatch(
        q: DetectedQuad,
        labBytes: ByteArray,
        w: Int,
        h: Int,
        bgModes: List<PrintSplitterMath.LabMode>,
    ): Double {
        val pts = q.toList()
        val cx = pts.map { it.x }.average()
        val cy = pts.map { it.y }.average()
        val samples = ArrayList<FloatArray>(25)
        for (ry in 0 until 5) {
            val ty = (ry + 1) / 6.0
            for (rx in 0 until 5) {
                val tx = (rx + 1) / 6.0
                val topX = q.topLeft.x + (q.topRight.x - q.topLeft.x) * tx
                val topY = q.topLeft.y + (q.topRight.y - q.topLeft.y) * tx
                val botX = q.bottomLeft.x + (q.bottomRight.x - q.bottomLeft.x) * tx
                val botY = q.bottomLeft.y + (q.bottomRight.y - q.bottomLeft.y) * tx
                val px = (cx * 0.15 + (topX + (botX - topX) * ty) * 0.85).roundToInt().coerceIn(0, w - 1)
                val py = (cy * 0.15 + (topY + (botY - topY) * ty) * 0.85).roundToInt().coerceIn(0, h - 1)
                val idx = (py * w + px) * 3
                samples += floatArrayOf(
                    (labBytes[idx].toInt() and 0xFF).toFloat(),
                    (labBytes[idx + 1].toInt() and 0xFF).toFloat(),
                    (labBytes[idx + 2].toInt() and 0xFF).toFloat(),
                )
            }
        }
        return PrintSplitterMath.fractionMatchingBackground(samples, bgModes, matchDist = 16.0)
    }

    private fun collectCandidates(
        binary: Mat,
        w: Int,
        h: Int,
        pageArea: Double,
        minAreaFrac: Double,
        maxAreaFrac: Double,
        isSingle: Boolean,
        gradFloats: FloatArray,
        labBytes: ByteArray,
        bgModes: List<PrintSplitterMath.LabMode>,
        isBusyBg: Boolean,
        out: MutableList<Candidate>,
    ) {
        val contours = ArrayList<MatOfPoint>()
        val hierarchy = Mat()
        Imgproc.findContours(binary, contours, hierarchy, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)
        hierarchy.release()

        for (contour in contours) {
            val area = Imgproc.contourArea(contour)
            val frac = area / pageArea
            if (frac !in minAreaFrac..maxAreaFrac) {
                contour.release()
                continue
            }

            val hullIdx = MatOfInt()
            Imgproc.convexHull(contour, hullIdx)
            val cPts = contour.toArray()
            val idxArr = hullIdx.toArray()
            val hullPts = Array(idxArr.size) { cPts[idxArr[it]] }
            hullIdx.release()
            contour.release()

            val hullMat = MatOfPoint(*hullPts)
            val hullArea = Imgproc.contourArea(hullMat)
            hullMat.release()
            val solidity = if (hullArea > 1.0) area / hullArea else 0.0
            if (solidity < 0.72) continue

            val rawPts = tightenQuadFromHull(hullPts)
            val ordered = orderCorners(rawPts)
            if (!isValidPrintQuad(ordered, w, h, pageArea, isSingle)) continue

            val qa = quadArea(ordered)
            val rectFill = area / max(1.0, qa)
            if (rectFill !in 0.72..1.30) continue

            val parallelism = PrintSplitterMath.oppositeEdgeParallelism(
                ordered.topLeft.x, ordered.topLeft.y,
                ordered.topRight.x, ordered.topRight.y,
                ordered.bottomRight.x, ordered.bottomRight.y,
                ordered.bottomLeft.x, ordered.bottomLeft.y,
            )
            if (isBusyBg && parallelism < 0.80) continue

            val edgeSup = polyEdgeSupport(ordered, gradFloats, w, h)
            val borderC = min(1.0, borderContrastScore(ordered, labBytes, w, h))
            val minEdgeGate = if (isBusyBg) 0.50 else 0.45
            if (edgeSup < minEdgeGate && borderC < 0.35) continue

            val bgPenalty = if (bgModes.isNotEmpty() && isBusyBg) {
                interiorBackgroundMatch(ordered, labBytes, w, h, bgModes) * 0.25
            } else {
                0.0
            }

            val score = (
                edgeSup * 0.36 +
                    borderC * 0.29 +
                    min(1.0, rectFill) * 0.20 +
                    parallelism * 0.15 -
                    bgPenalty
                ).coerceAtLeast(0.0)
            out += Candidate(quad = ordered, area = qa, score = score, borderContrast = borderC)
        }
    }

    private fun tightenQuadFromHull(hullPts: Array<Point>): Array<Point> {
        val hull2f = MatOfPoint2f(*hullPts)
        val peri = Imgproc.arcLength(hull2f, true)
        for (eps in doubleArrayOf(0.02, 0.03, 0.04, 0.055, 0.07)) {
            val approx = MatOfPoint2f()
            Imgproc.approxPolyDP(hull2f, approx, eps * peri, true)
            if (approx.rows() == 4) {
                val polyInt = MatOfPoint(*approx.toArray())
                val convex = Imgproc.isContourConvex(polyInt)
                polyInt.release()
                if (convex) {
                    val pts = approx.toArray()
                    approx.release()
                    hull2f.release()
                    return pts
                }
            }
            approx.release()
        }
        val rect = Imgproc.minAreaRect(hull2f)
        hull2f.release()
        val boxPts = arrayOfNulls<Point>(4)
        rect.points(boxPts)
        return Array(4) { boxPts[it]!! }
    }

    private fun polyEdgeSupport(q: DetectedQuad, gradFloats: FloatArray, w: Int, h: Int): Double {
        val pts = q.toList()
        var hits = 0
        var total = 0
        for (i in 0 until 4) {
            val p1 = pts[i]
            val p2 = pts[(i + 1) % 4]
            val len = hypot(p2.x - p1.x, p2.y - p1.y)
            val steps = max(12, (len / 4.0).toInt())
            for (s in 1 until steps) {
                val t = s.toDouble() / steps
                val cx = (p1.x + (p2.x - p1.x) * t).roundToInt()
                val cy = (p1.y + (p2.y - p1.y) * t).roundToInt()
                var maxGrad = 0f
                val y0 = max(0, cy - 2)
                val y1 = min(h - 1, cy + 2)
                val x0 = max(0, cx - 2)
                val x1 = min(w - 1, cx + 2)
                for (yy in y0..y1) {
                    val rowOff = yy * w
                    for (xx in x0..x1) {
                        val g = gradFloats[rowOff + xx]
                        if (g > maxGrad) maxGrad = g
                    }
                }
                if (maxGrad >= 38f) hits++
                total++
            }
        }
        return if (total > 0) hits.toDouble() / total else 0.0
    }

    private fun borderContrastScore(q: DetectedQuad, labBytes: ByteArray, w: Int, h: Int): Double {
        val pts = q.toList()
        val sideScores = ArrayList<Double>(4)
        for (i in 0 until 4) {
            val p1 = pts[i]
            val p2 = pts[(i + 1) % 4]
            val dx = p2.x - p1.x
            val dy = p2.y - p1.y
            val len = hypot(dx, dy)
            if (len < 10.0) continue
            val nx = dy / len
            val ny = -dx / len
            val diffs = ArrayList<Double>()
            val steps = max(10, (len / 8.0).toInt())
            for (s in 2 until steps - 1) {
                val t = s.toDouble() / steps
                val mx = p1.x + dx * t
                val my = p1.y + dy * t
                val ix = (mx - nx * 6.0).roundToInt()
                val iy = (my - ny * 6.0).roundToInt()
                val ox = (mx + nx * 6.0).roundToInt()
                val oy = (my + ny * 6.0).roundToInt()
                if (ix in 0 until w && iy in 0 until h && ox in 0 until w && oy in 0 until h) {
                    val ii = (iy * w + ix) * 3
                    val oi = (oy * w + ox) * 3
                    val dL = (labBytes[ii].toInt() and 0xFF) - (labBytes[oi].toInt() and 0xFF)
                    val dA = (labBytes[ii + 1].toInt() and 0xFF) - (labBytes[oi + 1].toInt() and 0xFF)
                    val dB = (labBytes[ii + 2].toInt() and 0xFF) - (labBytes[oi + 2].toInt() and 0xFF)
                    diffs += sqrt(dL * dL + 1.2 * dA * dA + 1.2 * dB * dB)
                }
            }
            if (diffs.isNotEmpty()) {
                diffs.sort()
                sideScores += diffs[diffs.size / 2]
            }
        }
        if (sideScores.size < 4) return 0.0
        val meanSide = sideScores.average()
        val minSide = sideScores.min()
        return (meanSide * 0.65 + minSide * 0.35) / 80.0
    }

    private fun orderCorners(pts: Array<Point>): DetectedQuad {
        val sortedBySum = pts.sortedBy { it.x + it.y }
        val sortedByDiff = pts.sortedBy { it.y - it.x }
        val tl = sortedBySum.first()
        val br = sortedBySum.last()
        val tr = sortedByDiff.first()
        val bl = sortedByDiff.last()
        if (setOf(tl, tr, br, bl).size < 4) {
            val cx = pts.map { it.x }.average()
            val cy = pts.map { it.y }.average()
            val byAngle = pts.sortedBy { atan2(it.y - cy, it.x - cx) }
            val startIdx = byAngle.indices.minByOrNull { byAngle[it].x + byAngle[it].y } ?: 0
            return DetectedQuad(
                topLeft = byAngle[startIdx],
                topRight = byAngle[(startIdx + 1) % 4],
                bottomRight = byAngle[(startIdx + 2) % 4],
                bottomLeft = byAngle[(startIdx + 3) % 4],
            )
        }
        return DetectedQuad(tl, tr, br, bl)
    }

    private fun quadArea(q: DetectedQuad): Double {
        val pts = q.toList()
        var s = 0.0
        for (i in 0 until 4) {
            val a = pts[i]
            val b = pts[(i + 1) % 4]
            s += a.x * b.y - b.x * a.y
        }
        return abs(s) * 0.5
    }

    private fun isValidPrintQuad(
        q: DetectedQuad,
        w: Int,
        h: Int,
        pageArea: Double,
        isSingle: Boolean,
    ): Boolean {
        val pts = q.toList()
        val width = (hypot(q.topRight.x - q.topLeft.x, q.topRight.y - q.topLeft.y) +
            hypot(q.bottomRight.x - q.bottomLeft.x, q.bottomRight.y - q.bottomLeft.y)) * 0.5
        val height = (hypot(q.bottomLeft.x - q.topLeft.x, q.bottomLeft.y - q.topLeft.y) +
            hypot(q.bottomRight.x - q.topRight.x, q.bottomRight.y - q.topRight.y)) * 0.5
        if (width < 50.0 || height < 50.0) return false
        val aspect = width / height
        if (aspect !in MIN_ASPECT..MAX_ASPECT) return false

        for (i in 0 until 4) {
            val a = pts[(i + 3) % 4]
            val b = pts[i]
            val c = pts[(i + 1) % 4]
            val v1x = a.x - b.x
            val v1y = a.y - b.y
            val v2x = c.x - b.x
            val v2y = c.y - b.y
            val denom = hypot(v1x, v1y) * hypot(v2x, v2y)
            if (denom < 1e-3) return false
            val cosAngle = ((v1x * v2x + v1y * v2y) / denom).coerceIn(-1.0, 1.0)
            val deg = Math.toDegrees(acos(cosAngle))
            if (deg !in MIN_CORNER_DEG..MAX_CORNER_DEG) return false
        }

        if (!isSingle) {
            val xs = pts.map { it.x }
            val ys = pts.map { it.y }
            var touches = 0
            if (xs.min() <= 3.0) touches++
            if (xs.max() >= w - 4.0) touches++
            if (ys.min() <= 3.0) touches++
            if (ys.max() >= h - 4.0) touches++
            if (touches >= 2 && quadArea(q) / pageArea > 0.20) return false
        }
        return true
    }

    private fun nonMaxSuppress(candidates: List<Candidate>, isSingle: Boolean): List<Candidate> {
        val sorted = candidates.sortedByDescending { it.score }
        val kept = mutableListOf<Candidate>()
        for (c in sorted) {
            if (kept.none { bboxIoU(it.quad, c.quad) > NMS_IOU_THRESHOLD }) {
                kept += c
                if (isSingle) break
            }
        }
        return kept
    }

    private fun bboxIoU(a: DetectedQuad, b: DetectedQuad): Double {
        val ax1 = a.toList().minOf { it.x }
        val ay1 = a.toList().minOf { it.y }
        val ax2 = a.toList().maxOf { it.x }
        val ay2 = a.toList().maxOf { it.y }
        val bx1 = b.toList().minOf { it.x }
        val by1 = b.toList().minOf { it.y }
        val bx2 = b.toList().maxOf { it.x }
        val by2 = b.toList().maxOf { it.y }

        val ix1 = max(ax1, bx1)
        val iy1 = max(ay1, by1)
        val ix2 = min(ax2, bx2)
        val iy2 = min(ay2, by2)
        val iw = max(0.0, ix2 - ix1)
        val ih = max(0.0, iy2 - iy1)
        val inter = iw * ih
        val areaA = (ax2 - ax1) * (ay2 - ay1)
        val areaB = (bx2 - bx1) * (by2 - by1)
        val union = areaA + areaB - inter
        return if (union > 0.0) inter / union else 0.0
    }

    private fun boxContainment(inner: DetectedQuad, outer: DetectedQuad): Double {
        val ix1 = max(inner.toList().minOf { it.x }, outer.toList().minOf { it.x })
        val iy1 = max(inner.toList().minOf { it.y }, outer.toList().minOf { it.y })
        val ix2 = min(inner.toList().maxOf { it.x }, outer.toList().maxOf { it.x })
        val iy2 = min(inner.toList().maxOf { it.y }, outer.toList().maxOf { it.y })
        val inter = max(0.0, ix2 - ix1) * max(0.0, iy2 - iy1)
        val innerW = inner.toList().maxOf { it.x } - inner.toList().minOf { it.x }
        val innerH = inner.toList().maxOf { it.y } - inner.toList().minOf { it.y }
        val innerArea = innerW * innerH
        return if (innerArea > 0.0) inter / innerArea else 0.0
    }

    private fun sortReadingOrder(quads: List<DetectedQuad>): List<DetectedQuad> {
        if (quads.size <= 1) return quads
        val avgH = quads.map {
            val ys = it.toList().map { p -> p.y }
            ys.max() - ys.min()
        }.average()
        val rowTol = avgH * 0.45
        return quads.sortedWith(compareBy({
            val cy = it.toList().map { p -> p.y }.average()
            (cy / max(1.0, rowTol)).toInt()
        }, {
            it.toList().map { p -> p.x }.average()
        }))
    }

    private fun clampPoint(x: Double, y: Double, width: Int, height: Int): Point =
        Point(x.coerceIn(0.0, (width - 1).toDouble()), y.coerceIn(0.0, (height - 1).toDouble()))

    private fun computeScale(width: Int, height: Int): Double {
        val maxDim = max(width, height).toDouble()
        return if (maxDim > DETECT_MAX_DIM) DETECT_MAX_DIM / maxDim else 1.0
    }
}
