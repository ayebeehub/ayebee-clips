package me.ayebee.sop.pipeline

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.SystemClock
import androidx.camera.core.ImageProxy
import androidx.exifinterface.media.ExifInterface
import me.ayebee.sop.model.NormalizedQuad
import me.ayebee.sop.model.SavedBatchSummary
import me.ayebee.sop.model.SavedPhotoSummary
import me.ayebee.sop.model.ScanMode
import me.ayebee.sop.model.StagedPage
import me.ayebee.sop.model.StagedPhoto
import me.ayebee.sop.storage.MediaStorePhotoStore
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfByte
import org.opencv.core.MatOfInt
import org.opencv.core.Size
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Offline pipeline (v0.4.0, Android 13+):
 *  - Dynamic low-RAM decode cap + ImageDecoder fallback + all 8 EXIF orientations
 *  - Blur detection warning (PRD C7), live preview quad detection (PRD C6), auto-rotate sideways prints (PRD S3)
 *  - Crop + 8 deterministic filters + optional glare merge + MediaStore commit & in-place post-save edits
 */
object ScanPipeline {

    private val timestampFormatter = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)

    /** Safe maximum long-edge pixels for decoded frames based on device RAM class (prevents OOM on 4–6 GB phones). */
    fun maxDecodeEdgeForMemoryClass(memoryClassMb: Int): Int = when {
        memoryClassMb <= 192 -> 3200
        memoryClassMb <= 256 -> 4096
        else -> 5120
    }

    fun recommendedMaxDecodeEdge(context: Context): Int {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memClass = am?.memoryClass ?: 256
        return maxDecodeEdgeForMemoryClass(memClass)
    }

    sealed interface StageOutcome {
        data class Success(
            val page: StagedPage,
            val notice: me.ayebee.sop.model.SplitNotice? = null,
        ) : StageOutcome
        data class AlignmentFailed(val message: String) : StageOutcome
        data class Error(val message: String) : StageOutcome
    }

    fun sweepStaleTempFiles(filesDir: File, maxAgeMs: Long = 60L * 60L * 1000L) {
        val dir = File(filesDir, "staged_shots")
        if (!dir.exists()) return
        val cutoff = System.currentTimeMillis() - maxAgeMs
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff) {
                runCatching { file.delete() }
            }
        }
    }

    fun clearLastSavedPreviews(filesDir: File) {
        runCatching { File(filesDir, "last_saved_previews").deleteRecursively() }
    }

    private fun extensionForMime(mime: String?): String = when (mime?.lowercase(Locale.US)) {
        "image/png" -> "png"
        "image/webp" -> "webp"
        "image/heif", "image/heic" -> "heic"
        "image/avif" -> "avif"
        else -> "jpg"
    }

    fun importUrisToTempFiles(context: Context, uris: List<Uri>): List<File> {
        val dir = File(context.filesDir, "staged_shots").apply { mkdirs() }
        val result = mutableListOf<File>()
        try {
            uris.forEachIndexed { idx, uri ->
                val ext = extensionForMime(context.contentResolver.getType(uri))
                val out = File(dir, "import_${System.currentTimeMillis()}_${idx + 1}.$ext")
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw IOException("Could not open selected image.")
                input.use { stream ->
                    out.outputStream().use { output -> stream.copyTo(output) }
                }
                if (out.length() == 0L) {
                    runCatching { out.delete() }
                    throw IOException("Selected image is empty or unreadable.")
                }
                result += out
            }
            return result
        } catch (t: Throwable) {
            result.forEach { runCatching { it.delete() } }
            throw t
        }
    }

    fun stagePage(
        batchRootDir: File,
        shotFiles: List<File>,
        mode: ScanMode,
        glareRemovalEnabled: Boolean,
        jpegQuality: Int = MediaStorePhotoStore.JPEG_QUALITY,
        autoRestoreDefault: Boolean = true,
        keepOriginalsDefault: Boolean = true,
        warnOnBlur: Boolean = true,
        autoRotateSideways: Boolean = true,
        maxDecodeEdge: Int = 5120,
    ): StageOutcome {
        val startMs = SystemClock.elapsedRealtime()
        if (shotFiles.isEmpty()) {
            return StageOutcome.Error("No shots captured.")
        }

        val pageId = UUID.randomUUID().toString().take(8)
        val pageDir = File(batchRootDir, pageId).apply { mkdirs() }
        val timestamp = synchronized(timestampFormatter) { timestampFormatter.format(Date()) }
        val decodedFrames = mutableListOf<Mat>()
        var mergedMat: Mat? = null
        val cropMats = mutableListOf<Mat>()

        try {
            for (file in shotFiles) {
                val mat = decodeUprightBgr(file, maxDecodeEdge)
                    ?: return StageOutcome.Error("Could not read image (${file.name}). Try another format or retake.")
                decodedFrames += mat
            }

            val refFrame = decodedFrames[0]
            val sourceWidth = refFrame.cols()
            val sourceHeight = refFrame.rows()

            val alignedCount: Int
            val glareMerged: Boolean
            if (glareRemovalEnabled && decodedFrames.size > 1) {
                when (val mergeResult = GlareMerger.merge(decodedFrames)) {
                    is GlareMerger.Result.Failed -> {
                        pageDir.deleteRecursively()
                        return StageOutcome.AlignmentFailed(mergeResult.reason)
                    }
                    is GlareMerger.Result.Merged -> {
                        mergedMat = mergeResult.image
                        alignedCount = mergeResult.alignedCount
                        glareMerged = true
                    }
                }
            } else {
                mergedMat = refFrame.clone()
                alignedCount = 1
                glareMerged = false
            }

            // Persist untouched centre/single frame (_page.jpg) and merged page for Corners editing
            val pageOrigFile = File(pageDir, "page_orig.jpg")
            writeJpegNoExif(refFrame, pageOrigFile, jpegQuality)
            for (i in 1 until decodedFrames.size) {
                decodedFrames[i].release()
            }
            decodedFrames.clear()
            refFrame.release()

            val mergedPageFile = File(pageDir, "page_merged.jpg")
            if (glareMerged) {
                writeJpegNoExif(mergedMat, mergedPageFile, jpegQuality)
            } else {
                pageOrigFile.copyTo(mergedPageFile, overwrite = true)
            }

            val (isBlurry, sharpnessScore) = BlurDetector.isBlurry(mergedMat)
            val splitResult = PrintSplitter.splitAndWarp(mergedMat, mode)
            splitResult.crops.forEach { cropMats += it.image }

            val stagedPhotos = mutableListOf<StagedPhoto>()
            for ((idx, crop) in splitResult.crops.withIndex()) {
                val photoId = "${pageId}_${idx + 1}_${UUID.randomUUID().toString().take(4)}"
                val origFile = File(pageDir, "${photoId}_orig.jpg")
                val enhFile = File(pageDir, "${photoId}_enh.jpg")
                val defaultFilter = if (autoRestoreDefault) {
                    me.ayebee.sop.model.PhotoFilter.AUTO_RESTORE
                } else {
                    me.ayebee.sop.model.PhotoFilter.ORIGINAL
                }
                val suggestedRot = if (autoRotateSideways) {
                    AutoRotator.detectSuggestedRotationDeg(crop.image)
                } else {
                    0
                }
                val restored = PhotoFilters.applyFilter(crop.image, defaultFilter)
                try {
                    writeJpegNoExif(crop.image, origFile, jpegQuality)
                    writeJpegNoExif(restored, enhFile, jpegQuality)
                    stagedPhotos += StagedPhoto(
                        id = photoId,
                        pageId = pageId,
                        quad = crop.normalizedQuad,
                        origPath = origFile.absolutePath,
                        enhancedPath = enhFile.absolutePath,
                        width = restored.cols(),
                        height = restored.rows(),
                        rotationDeg = suggestedRot,
                        restoreEnabled = autoRestoreDefault,
                        filterId = defaultFilter.id,
                        keepOriginal = keepOriginalsDefault,
                    )
                } finally {
                    restored.release()
                }
            }

            val elapsed = SystemClock.elapsedRealtime() - startMs
            val notice = when {
                warnOnBlur && isBlurry -> me.ayebee.sop.model.SplitNotice(
                    pageId = pageId,
                    title = "Shot may be blurry",
                    message = "Sharpness looks low (score %.0f). You can discard and retake now or keep it and review.".format(sharpnessScore),
                    tips = listOf(
                        "Hold steady, tap to focus, or try the 3-second countdown timer.",
                        "Add even room lighting so the shutter fires faster.",
                        "Tap Retake to discard this page cleanly.",
                    ),
                    isBlurWarning = true,
                )
                splitResult.usedWholePageFallback -> me.ayebee.sop.model.SplitNotice(
                    pageId = pageId,
                    title = "No separate prints detected",
                    message = "The whole frame was kept as 1 image because individual print borders were hard to spot.",
                    tips = listOf(
                        "Leave a small gap (~1 cm) between prints so their edges don't touch.",
                        "Use a plain matte surface (avoid grass, heavy patterns, or bright glare).",
                        "Tap Edit corners now to add each print manually (+ Add print).",
                    ),
                )
                splitResult.hitPageCap -> me.ayebee.sop.model.SplitNotice(
                    pageId = pageId,
                    title = "12-photo page limit reached",
                    message = "Detected ${splitResult.rawDetectedCount} shapes on this page, so only the top ${PrintSplitter.MAX_PRINTS_PER_PAGE} prints were separated.",
                    tips = listOf(
                        "Split big layouts into 2 shots of 4–6 prints each for sharpest resolution.",
                        "Keep table edges, tile grout lines, or shiny reflections outside the frame.",
                        "Tap Edit corners to remove extra boxes or add any missed print.",
                    ),
                )
                splitResult.suspiciousUnderSplit -> me.ayebee.sop.model.SplitNotice(
                    pageId = pageId,
                    title = "Only 1 print separated",
                    message = "In Album page mode only one smaller print was found. If there are more prints on the page, they may be blending into the background.",
                    tips = listOf(
                        "Leave at least ~1 cm gap between prints on a contrasting background.",
                        "Prints smaller than ~2.5% of the frame are ignored to filter dust/glare.",
                        "Tap Edit corners now to add any missed prints (+ Add print).",
                    ),
                )
                else -> null
            }

            return StageOutcome.Success(
                page = StagedPage(
                    id = pageId,
                    captureTimestamp = timestamp,
                    mode = mode,
                    pageOriginalPath = pageOrigFile.absolutePath,
                    mergedPagePath = mergedPageFile.absolutePath,
                    sourceWidth = sourceWidth,
                    sourceHeight = sourceHeight,
                    glareMerged = glareMerged,
                    alignedShotCount = alignedCount,
                    usedWholePageFallback = splitResult.usedWholePageFallback,
                    processingMs = elapsed,
                    photos = stagedPhotos,
                    keepPageCopy = keepOriginalsDefault,
                    isBlurry = isBlurry,
                    sharpnessScore = sharpnessScore,
                ),
                notice = notice,
            )
        } catch (t: Throwable) {
            pageDir.deleteRecursively()
            return StageOutcome.Error("Processing failed: ${t.message ?: t::class.simpleName}")
        } finally {
            decodedFrames.forEach { it.release() }
            cropMats.forEach { it.release() }
            mergedMat?.release()
            shotFiles.forEach { runCatching { it.delete() } }
        }
    }

    /**
     * Re-crops one print (existing or newly added) from its page's merged image using updated corners,
     * preserves its active filter, and writes updated staged files.
     */
    fun recropPhoto(
        page: StagedPage,
        photoId: String,
        quad: NormalizedQuad,
        rotationDeg: Int = 0,
        restoreEnabled: Boolean = true,
        filterId: String = if (restoreEnabled) me.ayebee.sop.model.PhotoFilter.AUTO_RESTORE.id else me.ayebee.sop.model.PhotoFilter.ORIGINAL.id,
        jpegQuality: Int = MediaStorePhotoStore.JPEG_QUALITY,
        maxDecodeEdge: Int = 5120,
    ): StagedPhoto {
        val pageFile = File(page.mergedPagePath)
        val pageMat = decodeUprightBgr(pageFile, maxDecodeEdge)
            ?: throw IOException("Source page image is missing.")
        val pixelQuad = quad.toPixelQuad(pageMat.cols(), pageMat.rows())
        val cropped = PrintSplitter.warpQuad(pageMat, pixelQuad)
        pageMat.release()

        val pageDir = pageFile.parentFile ?: throw IOException("Invalid page directory.")
        val origFile = File(pageDir, "${photoId}_orig.jpg")
        val enhFile = File(pageDir, "${photoId}_enh.jpg")
        val filter = me.ayebee.sop.model.PhotoFilter.fromId(filterId, restoreEnabledFallback = restoreEnabled)
        val restored = PhotoFilters.applyFilter(cropped, filter)
        return try {
            writeJpegNoExif(cropped, origFile, jpegQuality)
            writeJpegNoExif(restored, enhFile, jpegQuality)
            StagedPhoto(
                id = photoId,
                pageId = page.id,
                quad = quad,
                origPath = origFile.absolutePath,
                enhancedPath = enhFile.absolutePath,
                width = restored.cols(),
                height = restored.rows(),
                rotationDeg = rotationDeg,
                restoreEnabled = filter != me.ayebee.sop.model.PhotoFilter.ORIGINAL,
                filterId = filter.id,
                cropRect = me.ayebee.sop.model.NormalizedCropRect(),
            )
        } finally {
            cropped.release()
            restored.release()
        }
    }

    /**
     * Re-renders a staged photo's enhanced file from its untouched _orig file using the chosen
     * crop rect and deterministic filter preset. Keeps origPath intact so edits are reversible.
     */
    fun renderEnhancedPhoto(
        photo: StagedPhoto,
        cropRect: me.ayebee.sop.model.NormalizedCropRect,
        filter: me.ayebee.sop.model.PhotoFilter,
        jpegQuality: Int = MediaStorePhotoStore.JPEG_QUALITY,
        maxDecodeEdge: Int = 5120,
    ): StagedPhoto {
        val origMat = decodeUprightBgr(File(photo.origPath), maxDecodeEdge)
            ?: throw IOException("Original crop is missing.")
        val cropped = PhotoFilters.applyCrop(origMat, cropRect)
        origMat.release()
        val filtered = PhotoFilters.applyFilter(cropped, filter)
        cropped.release()
        return try {
            writeJpegNoExif(filtered, File(photo.enhancedPath), jpegQuality)
            photo.copy(
                width = filtered.cols(),
                height = filtered.rows(),
                restoreEnabled = filter != me.ayebee.sop.model.PhotoFilter.ORIGINAL,
                filterId = filter.id,
                cropRect = cropRect.clamped(),
                version = photo.version + 1,
            )
        } finally {
            filtered.release()
        }
    }

    /**
     * Saves every staged page and photo into MediaStore under Pictures/<rootFolderName>/<kind>/<Album>/.
     * Keeps saved preview copies in filesDir/last_saved_previews/ so the Saved summary screen can display them.
     */
    fun commitBatchToMediaStore(
        context: Context,
        pages: List<StagedPage>,
        albumName: String,
        rootFolderName: String = MediaStorePhotoStore.DEFAULT_ROOT_FOLDER_NAME,
        jpegQuality: Int = MediaStorePhotoStore.JPEG_QUALITY,
    ): SavedBatchSummary {
        val cleanAlbum = MediaStorePhotoStore.sanitizeAlbumName(albumName)
        val cleanRoot = MediaStorePhotoStore.sanitizeFolderName(rootFolderName)
        val previewDir = File(context.filesDir, "last_saved_previews").apply {
            deleteRecursively()
            mkdirs()
        }

        val savedPhotos = mutableListOf<SavedPhotoSummary>()
        var savedOriginalsCount = 0
        var savedPagesCount = 0
        var totalMs = 0L
        val resolutions = mutableListOf<String>()

        for (page in pages) {
            totalMs += page.processingMs
            resolutions += "${page.sourceWidth} × ${page.sourceHeight} px"

            val pageFile = File(page.pageOriginalPath)
            val shouldSavePage = page.keepPageCopy && page.photos.any { it.keepOriginal }
            if (shouldSavePage && pageFile.exists()) {
                val pageDisplayName = MediaStorePhotoStore.pageFileName(cleanAlbum, page.captureTimestamp)
                MediaStorePhotoStore.saveJpeg(
                    context = context,
                    relativePath = MediaStorePhotoStore.pagesRelativePath(cleanAlbum, cleanRoot),
                    displayName = pageDisplayName,
                    jpegBytes = pageFile.readBytes(),
                    width = page.sourceWidth,
                    height = page.sourceHeight,
                )
                savedPagesCount++
            }

            page.photos.forEachIndexed { idx, photo ->
                val number = idx + 1
                val enhancedSourceFile = File(photo.displayPath())
                val enhBytes = loadRotatedJpegBytesIfNeeded(enhancedSourceFile, photo.rotationDeg, jpegQuality)
                val enhName = MediaStorePhotoStore.enhancedFileName(cleanAlbum, page.captureTimestamp, number)
                val dispW = photo.displayWidth()
                val dispH = photo.displayHeight()

                var origName: String? = null
                var origUri: Uri? = null
                if (photo.keepOriginal) {
                    val origBytes = loadRotatedJpegBytesIfNeeded(File(photo.origPath), photo.rotationDeg, jpegQuality)
                    val computedOrigName = MediaStorePhotoStore.originalFileName(cleanAlbum, page.captureTimestamp, number)
                    val origW = if (photo.cropRect.isFullFrame()) dispW else 0
                    val origH = if (photo.cropRect.isFullFrame()) dispH else 0
                    origUri = MediaStorePhotoStore.saveJpeg(
                        context = context,
                        relativePath = MediaStorePhotoStore.originalsRelativePath(cleanAlbum, cleanRoot),
                        displayName = computedOrigName,
                        jpegBytes = origBytes,
                        width = origW,
                        height = origH,
                    )
                    origName = computedOrigName
                    savedOriginalsCount++
                }

                val enhUri = MediaStorePhotoStore.saveJpeg(
                    context = context,
                    relativePath = MediaStorePhotoStore.enhancedRelativePath(cleanAlbum, cleanRoot),
                    displayName = enhName,
                    jpegBytes = enhBytes,
                    width = dispW,
                    height = dispH,
                )

                val previewFile = File(previewDir, "saved_${savedPhotos.size + 1}.jpg")
                previewFile.writeBytes(enhBytes)

                savedPhotos += SavedPhotoSummary(
                    enhancedFileName = enhName,
                    originalFileName = origName,
                    enhancedUri = enhUri,
                    originalUri = origUri,
                    previewPath = previewFile.absolutePath,
                    width = dispW,
                    height = dispH,
                )
            }
        }

        return SavedBatchSummary(
            albumName = cleanAlbum,
            storageRoot = "Pictures/$cleanRoot",
            pageCount = pages.size,
            photoCount = savedPhotos.size,
            savedOriginalsCount = savedOriginalsCount,
            savedPagesCount = savedPagesCount,
            totalProcessingMs = totalMs,
            sourceResolutions = resolutions.distinct(),
            photos = savedPhotos,
        )
    }

    private fun loadRotatedJpegBytesIfNeeded(
        file: File,
        rotationDeg: Int,
        jpegQuality: Int,
    ): ByteArray {
        val norm = ((rotationDeg % 360) + 360) % 360
        if (norm == 0) return file.readBytes()
        val mat = decodeUprightBgr(file) ?: return file.readBytes()
        val rotated = Mat()
        try {
            when (norm) {
                90 -> Core.rotate(mat, rotated, Core.ROTATE_90_CLOCKWISE)
                180 -> Core.rotate(mat, rotated, Core.ROTATE_180)
                270 -> Core.rotate(mat, rotated, Core.ROTATE_90_COUNTERCLOCKWISE)
                else -> mat.copyTo(rotated)
            }
            return encodeJpegNoExif(rotated, jpegQuality)
        } finally {
            mat.release()
            rotated.release()
        }
    }

    /**
     * Robust upright BGR decoder (Android 13+):
     *  - Applies dynamic memory-class max edge cap to avoid OOM on high-MP mid-range phones.
     *  - Uses OpenCV Imgcodecs first, then ImageDecoder (ALLOCATOR_SOFTWARE for HEIC/WebP/gainmap),
     *    then BitmapFactory fallback.
     *  - Handles all 8 EXIF orientation tags including TRANSPOSE and TRANSVERSE.
     */
    fun decodeUprightBgr(file: File, maxDecodeEdge: Int = 5120): Mat? {
        if (!file.exists() || file.length() == 0L) return null

        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val rawOpenCv = runCatching {
            Imgcodecs.imread(
                file.absolutePath,
                Imgcodecs.IMREAD_COLOR or Imgcodecs.IMREAD_IGNORE_ORIENTATION,
            )
        }.getOrNull()

        val rawBgr = if (rawOpenCv != null && !rawOpenCv.empty()) {
            rawOpenCv
        } else {
            rawOpenCv?.release()
            decodeViaImageDecoder(file, maxDecodeEdge)
                ?: decodeViaBitmapFactory(file, maxDecodeEdge)
                ?: return null
        }

        val capped = capMatLongEdge(rawBgr, maxDecodeEdge)
        return applyExifOrientation(capped, orientation)
    }

    private fun decodeViaImageDecoder(file: File, maxEdge: Int): Mat? = runCatching {
        val source = ImageDecoder.createSource(file)
        val bmp = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val maxDim = max(w, h)
            if (maxDim > maxEdge) {
                val scale = maxEdge.toFloat() / maxDim.toFloat()
                decoder.setTargetSize((w * scale).roundToInt().coerceAtLeast(1), (h * scale).roundToInt().coerceAtLeast(1))
            }
        }
        bitmapToBgrMat(bmp)
    }.getOrNull()

    private fun decodeViaBitmapFactory(file: File, maxEdge: Int): Mat? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        val largest = max(bounds.outWidth, bounds.outHeight)
        while (largest / sample > maxEdge * 2) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inSampleSize = sample
        }
        val bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        bitmapToBgrMat(bmp)
    }.getOrNull()

    private fun bitmapToBgrMat(bmp: Bitmap): Mat {
        val rgba = Mat()
        val bgr = Mat()
        return try {
            Utils.bitmapToMat(bmp, rgba)
            Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
            bgr
        } finally {
            rgba.release()
            bmp.recycle()
        }
    }

    private fun capMatLongEdge(mat: Mat, maxEdge: Int): Mat {
        val largest = max(mat.cols(), mat.rows())
        if (largest <= maxEdge) return mat
        val scale = maxEdge.toDouble() / largest.toDouble()
        val resized = Mat()
        Imgproc.resize(
            mat,
            resized,
            Size((mat.cols() * scale).roundToInt().toDouble(), (mat.rows() * scale).roundToInt().toDouble()),
            0.0,
            0.0,
            Imgproc.INTER_AREA,
        )
        mat.release()
        return resized
    }

    private fun applyExifOrientation(raw: Mat, orientation: Int): Mat {
        return when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> Mat().also {
                Core.rotate(raw, it, Core.ROTATE_90_CLOCKWISE)
                raw.release()
            }
            ExifInterface.ORIENTATION_ROTATE_180 -> Mat().also {
                Core.rotate(raw, it, Core.ROTATE_180)
                raw.release()
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> Mat().also {
                Core.rotate(raw, it, Core.ROTATE_90_COUNTERCLOCKWISE)
                raw.release()
            }
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> Mat().also {
                Core.flip(raw, it, 1)
                raw.release()
            }
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> Mat().also {
                Core.flip(raw, it, 0)
                raw.release()
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                val t = Mat()
                Core.transpose(raw, t)
                raw.release()
                t
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                val t = Mat()
                val out = Mat()
                Core.transpose(raw, t)
                Core.flip(t, out, -1)
                raw.release()
                t.release()
                out
            }
            else -> raw
        }
    }

    /**
     * Lightweight live outline detector for CameraX ImageAnalysis (PRD §8.1 C6).
     * Converts a throttled YUV_420_888 frame to a small upright BGR Mat and returns normalized quads.
     */
    fun liveDetectFromImageProxy(imageProxy: ImageProxy, mode: ScanMode): List<NormalizedQuad> {
        var bgr: Mat? = null
        var upright: Mat? = null
        return try {
            val yPlane = imageProxy.planes.getOrNull(0) ?: return emptyList()
            val uPlane = imageProxy.planes.getOrNull(1) ?: return emptyList()
            val vPlane = imageProxy.planes.getOrNull(2) ?: return emptyList()
            val w = imageProxy.width
            val h = imageProxy.height
            if (w <= 0 || h <= 0) return emptyList()

            // Downsample directly on row/col stride (~320-480 px long edge) for minimal CPU & battery
            val step = max(1, max(w, h) / 420)
            val dw = w / step
            val dh = h / step
            val yBuf = yPlane.buffer
            val uBuf = uPlane.buffer
            val vBuf = vPlane.buffer
            if (yBuf.limit() <= 0 || uBuf.limit() <= 0 || vBuf.limit() <= 0) return emptyList()
            val yRowStride = yPlane.rowStride
            val yPixStride = yPlane.pixelStride
            val uRowStride = uPlane.rowStride
            val uPixStride = uPlane.pixelStride
            val vRowStride = vPlane.rowStride
            val vPixStride = vPlane.pixelStride

            val bgrBytes = ByteArray(dw * dh * 3)
            var outIdx = 0
            for (r in 0 until dh) {
                val sy = r * step
                val cy = sy / 2
                for (c in 0 until dw) {
                    val sx = c * step
                    val cx = sx / 2
                    val yi = sy * yRowStride + sx * yPixStride
                    val ui = cy * uRowStride + cx * uPixStride
                    val vi = cy * vRowStride + cx * vPixStride
                    val y = (yBuf.get(yi.coerceIn(0, yBuf.limit() - 1)).toInt() and 0xFF)
                    val u = (uBuf.get(ui.coerceIn(0, uBuf.limit() - 1)).toInt() and 0xFF) - 128
                    val v = (vBuf.get(vi.coerceIn(0, vBuf.limit() - 1)).toInt() and 0xFF) - 128
                    val rVal = (y + 1.402 * v).roundToInt().coerceIn(0, 255)
                    val gVal = (y - 0.344 * u - 0.714 * v).roundToInt().coerceIn(0, 255)
                    val bVal = (y + 1.772 * u).roundToInt().coerceIn(0, 255)
                    bgrBytes[outIdx++] = bVal.toByte()
                    bgrBytes[outIdx++] = gVal.toByte()
                    bgrBytes[outIdx++] = rVal.toByte()
                }
            }
            bgr = Mat(dh, dw, CvType.CV_8UC3)
            bgr.put(0, 0, bgrBytes)
            upright = when (imageProxy.imageInfo.rotationDegrees) {
                90 -> Mat().also { Core.rotate(bgr, it, Core.ROTATE_90_CLOCKWISE) }
                180 -> Mat().also { Core.rotate(bgr, it, Core.ROTATE_180) }
                270 -> Mat().also { Core.rotate(bgr, it, Core.ROTATE_90_COUNTERCLOCKWISE) }
                else -> bgr.clone()
            }
            val result = PrintSplitter.detectQuadsWithStats(upright, mode)
            result.quads.map { NormalizedQuad.fromPixelQuad(it, upright.cols(), upright.rows()) }
        } catch (_: Throwable) {
            emptyList()
        } finally {
            bgr?.release()
            upright?.release()
        }
    }

    private fun decodeBytesToCappedBgr(bytes: ByteArray, maxDecodeEdge: Int): Mat? {
        val matBuf = MatOfByte(*bytes)
        return try {
            val raw = Imgcodecs.imdecode(matBuf, Imgcodecs.IMREAD_COLOR)
            if (raw.empty()) {
                raw.release()
                null
            } else {
                capMatLongEdge(raw, maxDecodeEdge)
            }
        } finally {
            matBuf.release()
        }
    }

    private fun rotateMatClockwise(src: Mat, rotationDeg: Int): Mat {
        val norm = ((rotationDeg % 360) + 360) % 360
        return when (norm) {
            90 -> Mat().also { Core.rotate(src, it, Core.ROTATE_90_CLOCKWISE) }
            180 -> Mat().also { Core.rotate(src, it, Core.ROTATE_180) }
            270 -> Mat().also { Core.rotate(src, it, Core.ROTATE_90_COUNTERCLOCKWISE) }
            else -> src.clone()
        }
    }

    /**
     * Rotates an app-owned MediaStore JPEG 90° clockwise in place (zero duplicates).
     */
    fun rotateSavedUriInPlace(
        context: Context,
        uriStr: String,
        jpegQuality: Int,
        maxDecodeEdge: Int = 5120,
    ): Pair<Int, Int>? = runCatching {
        val uri = Uri.parse(uriStr)
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        val raw = decodeBytesToCappedBgr(bytes, maxDecodeEdge) ?: return null
        val rotated = rotateMatClockwise(raw, 90)
        try {
            val outBytes = encodeJpegNoExif(rotated, jpegQuality)
            MediaStorePhotoStore.overwriteJpeg(context, uri, outBytes, rotated.cols(), rotated.rows())
            rotated.cols() to rotated.rows()
        } finally {
            raw.release()
            rotated.release()
        }
    }.getOrNull()

    /**
     * Toggles restoration on a saved photo in place when its _orig.jpg URI is available,
     * preserving any post-save [rotationDeg] applied by the user.
     */
    fun toggleRestoreOnSavedUri(
        context: Context,
        enhancedUriStr: String,
        originalUriStr: String,
        enableRestore: Boolean,
        jpegQuality: Int,
        rotationDeg: Int = 0,
        maxDecodeEdge: Int = 5120,
    ): Pair<Int, Int>? = runCatching {
        val origUri = Uri.parse(originalUriStr)
        val enhUri = Uri.parse(enhancedUriStr)
        val origBytes = context.contentResolver.openInputStream(origUri)?.use { it.readBytes() } ?: return null
        val origMat = decodeBytesToCappedBgr(origBytes, maxDecodeEdge) ?: return null
        val processed = if (enableRestore) PhotoRestorer.restore(origMat) else origMat.clone()
        val finalMat = rotateMatClockwise(processed, rotationDeg)
        try {
            val outBytes = encodeJpegNoExif(finalMat, jpegQuality)
            MediaStorePhotoStore.overwriteJpeg(context, enhUri, outBytes, finalMat.cols(), finalMat.rows())
            finalMat.cols() to finalMat.rows()
        } finally {
            origMat.release()
            processed.release()
            finalMat.release()
        }
    }.getOrNull()

    private fun writeJpegNoExif(bgr: Mat, target: File, jpegQuality: Int) {
        target.writeBytes(encodeJpegNoExif(bgr, jpegQuality))
    }

    private fun encodeJpegNoExif(bgr: Mat, jpegQuality: Int): ByteArray {
        val params = MatOfInt(Imgcodecs.IMWRITE_JPEG_QUALITY, jpegQuality.coerceIn(70, 100))
        val buf = MatOfByte()
        return try {
            val ok = Imgcodecs.imencode(".jpg", bgr, buf, params)
            check(ok) { "OpenCV JPEG encode failed" }
            buf.toArray()
        } finally {
            params.release()
            buf.release()
        }
    }
}
