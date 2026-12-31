package me.ayebee.sop.model

import android.net.Uri
import org.opencv.core.Point
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light"),
}

enum class ScanMode(val label: String) {
    ALBUM_PAGE("Album page"),
    SINGLE("Single"),
}

/**
 * Deterministic on-device photo filter presets (no AI, nothing redrawn).
 * ORIGINAL leaves the deskewed crop untouched; the 8 presets adjust tone/colour deterministically.
 */
enum class PhotoFilter(val id: String, val label: String) {
    ORIGINAL("original", "Original"),
    AUTO_RESTORE("auto", "Auto"),
    WARM("warm", "Warm"),
    COOL("cool", "Cool"),
    VIVID("vivid", "Vivid"),
    CRISP("crisp", "Crisp"),
    SOFT_FADE("fade", "Fade"),
    BW("bw", "B&W"),
    SEPIA("sepia", "Sepia");

    companion object {
        val PRESETS_8: List<PhotoFilter> = listOf(
            AUTO_RESTORE, WARM, COOL, VIVID, CRISP, SOFT_FADE, BW, SEPIA,
        )
        fun fromId(id: String?, restoreEnabledFallback: Boolean = true): PhotoFilter =
            entries.firstOrNull { it.id == id }
                ?: if (restoreEnabledFallback) AUTO_RESTORE else ORIGINAL
    }
}

data class NormalizedCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    fun clamped(minSpan: Float = 0.12f): NormalizedCropRect {
        val safeL = if (left.isFinite()) left else 0f
        val safeT = if (top.isFinite()) top else 0f
        val safeR = if (right.isFinite()) right else 1f
        val safeB = if (bottom.isFinite()) bottom else 1f
        val span = minSpan.coerceIn(0.01f, 0.99f)
        val l = safeL.coerceIn(0f, 1f - span)
        val t = safeT.coerceIn(0f, 1f - span)
        val r = safeR.coerceIn(l + span, 1f)
        val b = safeB.coerceIn(t + span, 1f)
        return NormalizedCropRect(l, t, r, b)
    }

    fun isFullFrame(eps: Float = 0.002f): Boolean =
        left <= eps && top <= eps && right >= 1f - eps && bottom >= 1f - eps

    fun widthFrac(): Float = (right - left).coerceIn(0.01f, 1f)
    fun heightFrac(): Float = (bottom - top).coerceIn(0.01f, 1f)

    /**
     * Converts a crop rectangle from unrotated image coordinates into display coordinates
     * after applying a clockwise rotation of [rotationDeg] (0, 90, 180, 270).
     */
    fun toDisplaySpace(rotationDeg: Int): NormalizedCropRect = when (((rotationDeg % 360) + 360) % 360) {
        90 -> NormalizedCropRect(left = 1f - bottom, top = left, right = 1f - top, bottom = right)
        180 -> NormalizedCropRect(left = 1f - right, top = 1f - bottom, right = 1f - left, bottom = 1f - top)
        270 -> NormalizedCropRect(left = top, top = 1f - right, right = bottom, bottom = 1f - left)
        else -> this
    }.clamped()

    /**
     * Converts a crop rectangle from display coordinates (rotated clockwise by [rotationDeg])
     * back into unrotated image coordinates for OpenCV cropping.
     */
    fun fromDisplaySpace(rotationDeg: Int): NormalizedCropRect = when (((rotationDeg % 360) + 360) % 360) {
        90 -> NormalizedCropRect(left = top, top = 1f - right, right = bottom, bottom = 1f - left)
        180 -> NormalizedCropRect(left = 1f - right, top = 1f - bottom, right = 1f - left, bottom = 1f - top)
        270 -> NormalizedCropRect(left = 1f - bottom, top = left, right = 1f - top, bottom = right)
        else -> this
    }.clamped()
}

data class NormalizedPoint(val x: Float, val y: Float) {
    fun clamped(): NormalizedPoint = NormalizedPoint(
        x = if (x.isFinite()) x.coerceIn(0f, 1f) else 0.5f,
        y = if (y.isFinite()) y.coerceIn(0f, 1f) else 0.5f,
    )
}

data class NormalizedQuad(
    val topLeft: NormalizedPoint,
    val topRight: NormalizedPoint,
    val bottomRight: NormalizedPoint,
    val bottomLeft: NormalizedPoint,
) {
    fun toList(): List<NormalizedPoint> = listOf(topLeft, topRight, bottomRight, bottomLeft)

    fun toPixelQuad(width: Int, height: Int): DetectedQuad {
        val w = max(1, width - 1).toDouble()
        val h = max(1, height - 1).toDouble()
        return DetectedQuad(
            topLeft = Point(topLeft.x * w, topLeft.y * h),
            topRight = Point(topRight.x * w, topRight.y * h),
            bottomRight = Point(bottomRight.x * w, bottomRight.y * h),
            bottomLeft = Point(bottomLeft.x * w, bottomLeft.y * h),
        )
    }

    fun withCorner(index: Int, pt: NormalizedPoint): NormalizedQuad {
        val c = pt.clamped()
        return when (index) {
            0 -> copy(topLeft = c)
            1 -> copy(topRight = c)
            2 -> copy(bottomRight = c)
            else -> copy(bottomLeft = c)
        }
    }

    /**
     * Prevents dragging a corner across an opposite edge, keeping the quad strictly convex
     * and non-self-intersecting with a minimum normalized area.
     */
    fun isConvexAndNonDegenerate(minArea: Float = 0.0025f): Boolean {
        val pts = toList()
        var sign = 0f
        var area2 = 0f
        for (i in 0 until 4) {
            val a = pts[i]
            val b = pts[(i + 1) % 4]
            val c = pts[(i + 2) % 4]
            val abx = b.x - a.x
            val aby = b.y - a.y
            val bcx = c.x - b.x
            val bcy = c.y - b.y
            val cross = abx * bcy - aby * bcx
            if (abs(cross) < 1e-5f) return false
            if (sign == 0f) {
                sign = cross
            } else if ((sign > 0f) != (cross > 0f)) {
                return false
            }
            area2 += a.x * b.y - b.x * a.y
        }
        return abs(area2) * 0.5f >= minArea
    }

    /**
     * Ray-casting point-in-polygon check used by CornersScreen so tapping inside a print
     * accurately selects it without jumping to a neighbor's corner.
     */
    fun containsPoint(pt: NormalizedPoint): Boolean {
        val pts = toList()
        var inside = false
        var j = 3
        for (i in 0 until 4) {
            val pi = pts[i]
            val pj = pts[j]
            val intersects = ((pi.y > pt.y) != (pj.y > pt.y)) &&
                (pt.x < (pj.x - pi.x) * (pt.y - pi.y) / ((pj.y - pi.y).takeIf { abs(it) > 1e-6f } ?: 1e-6f) + pi.x)
            if (intersects) inside = !inside
            j = i
        }
        return inside
    }

    companion object {
        fun fromPixelQuad(q: DetectedQuad, width: Int, height: Int): NormalizedQuad {
            val w = max(1, width - 1).toFloat()
            val h = max(1, height - 1).toFloat()
            return NormalizedQuad(
                topLeft = NormalizedPoint((q.topLeft.x.toFloat() / w).coerceIn(0f, 1f), (q.topLeft.y.toFloat() / h).coerceIn(0f, 1f)),
                topRight = NormalizedPoint((q.topRight.x.toFloat() / w).coerceIn(0f, 1f), (q.topRight.y.toFloat() / h).coerceIn(0f, 1f)),
                bottomRight = NormalizedPoint((q.bottomRight.x.toFloat() / w).coerceIn(0f, 1f), (q.bottomRight.y.toFloat() / h).coerceIn(0f, 1f)),
                bottomLeft = NormalizedPoint((q.bottomLeft.x.toFloat() / w).coerceIn(0f, 1f), (q.bottomLeft.y.toFloat() / h).coerceIn(0f, 1f)),
            )
        }

        fun centeredDefault(halfW: Float = 0.22f, halfH: Float = 0.18f): NormalizedQuad {
            val cx = 0.5f
            val cy = 0.5f
            return NormalizedQuad(
                topLeft = NormalizedPoint(max(0.02f, cx - halfW), max(0.02f, cy - halfH)),
                topRight = NormalizedPoint(min(0.98f, cx + halfW), max(0.02f, cy - halfH)),
                bottomRight = NormalizedPoint(min(0.98f, cx + halfW), min(0.98f, cy + halfH)),
                bottomLeft = NormalizedPoint(max(0.02f, cx - halfW), min(0.98f, cy + halfH)),
            )
        }
    }
}

data class DetectedQuad(
    val topLeft: Point,
    val topRight: Point,
    val bottomRight: Point,
    val bottomLeft: Point,
) {
    fun toList(): List<Point> = listOf(topLeft, topRight, bottomRight, bottomLeft)
}

/**
 * A staged print inside an unsaved batch. All files live in app-private storage (filesDir/batch/)
 * until the user taps "Save N photos", so staged pages survive process kill (PRD C5).
 */
data class StagedPhoto(
    val id: String,
    val pageId: String,
    val quad: NormalizedQuad,
    val origPath: String,
    val enhancedPath: String,
    val width: Int,
    val height: Int,
    val rotationDeg: Int = 0, // 0, 90, 180, 270 clockwise
    val restoreEnabled: Boolean = true,
    val filterId: String = PhotoFilter.AUTO_RESTORE.id,
    val cropRect: NormalizedCropRect = NormalizedCropRect(),
    val version: Int = 0, // bumped when enhancedPath is re-rendered so thumbnails refresh
    val keepOriginal: Boolean = true, // false = replace original (save enhanced only, no _orig duplicate)
) {
    val activeFilter: PhotoFilter
        get() = PhotoFilter.fromId(filterId, restoreEnabledFallback = restoreEnabled)

    fun displayPath(): String = if (restoreEnabled || !cropRect.isFullFrame()) enhancedPath else origPath
    fun displayWidth(): Int = if (rotationDeg % 180 == 0) width else height
    fun displayHeight(): Int = if (rotationDeg % 180 == 0) height else width
}

/**
 * A staged page captured during the current batch.
 */
data class StagedPage(
    val id: String,
    val captureTimestamp: String,
    val mode: ScanMode,
    val pageOriginalPath: String, // untouched centre/single frame (_page.jpg)
    val mergedPagePath: String,   // glare-merged full page used for cropping & Corners view
    val sourceWidth: Int,
    val sourceHeight: Int,
    val glareMerged: Boolean,
    val alignedShotCount: Int,
    val usedWholePageFallback: Boolean,
    val processingMs: Long,
    val photos: List<StagedPhoto>,
    val keepPageCopy: Boolean = true, // false = do not export _page.jpg into gallery
    val isBlurry: Boolean = false,
    val sharpnessScore: Double = 0.0,
)

data class SavedPhotoSummary(
    val enhancedFileName: String,
    val originalFileName: String?,
    val enhancedUri: Uri,
    val originalUri: Uri?,
    val previewPath: String,
    val width: Int,
    val height: Int,
)

data class SavedBatchSummary(
    val albumName: String,
    val storageRoot: String = "Pictures/myCLIPS",
    val pageCount: Int,
    val photoCount: Int,
    val savedOriginalsCount: Int = photoCount,
    val savedPagesCount: Int = pageCount,
    val totalProcessingMs: Long,
    val sourceResolutions: List<String>,
    val photos: List<SavedPhotoSummary>,
)

data class SplitNotice(
    val pageId: String,
    val title: String,
    val message: String,
    val tips: List<String>,
    val isBlurWarning: Boolean = false,
)
