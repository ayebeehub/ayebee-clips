package me.ayebee.sop.storage

import me.ayebee.sop.model.NormalizedCropRect
import me.ayebee.sop.model.NormalizedPoint
import me.ayebee.sop.model.NormalizedQuad
import me.ayebee.sop.model.PhotoFilter
import me.ayebee.sop.model.ScanMode
import me.ayebee.sop.model.StagedPage
import me.ayebee.sop.model.StagedPhoto
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Atomic JSON persistence for staged batches (PRD C5) and user album names (PRD A3).
 * Uses app-private storage only.
 */
object BatchStore {

    private const val BATCH_FILE = "batch_state.json"
    private const val ALBUMS_FILE = "albums.json"
    const val DEFAULT_ALBUM = "Unsorted"

    fun batchDir(filesDir: File): File = File(filesDir, "batch").apply { mkdirs() }

    fun saveBatch(filesDir: File, pages: List<StagedPage>, selectedAlbum: String) {
        val root = JSONObject().apply {
            put("selectedAlbum", selectedAlbum)
            put("pages", JSONArray().apply {
                pages.forEach { put(pageToJson(it)) }
            })
        }
        writeAtomic(File(filesDir, BATCH_FILE), root.toString())
    }

    fun loadBatch(filesDir: File): Pair<List<StagedPage>, String> {
        val file = File(filesDir, BATCH_FILE)
        if (!file.exists()) return emptyList<StagedPage>() to DEFAULT_ALBUM
        return runCatching {
            val root = JSONObject(file.readText())
            val selectedAlbum = root.optString("selectedAlbum", DEFAULT_ALBUM).ifBlank { DEFAULT_ALBUM }
            val arr = root.optJSONArray("pages") ?: JSONArray()
            val pages = mutableListOf<StagedPage>()
            for (i in 0 until arr.length()) {
                val page = jsonToPage(arr.getJSONObject(i))
                // Only keep pages whose image files still exist on disk
                val validPhotos = page.photos.filter { File(it.origPath).exists() && File(it.enhancedPath).exists() }
                if (File(page.mergedPagePath).exists() && validPhotos.isNotEmpty()) {
                    pages += page.copy(photos = validPhotos)
                }
            }
            pages to selectedAlbum
        }.getOrDefault(emptyList<StagedPage>() to DEFAULT_ALBUM)
    }

    fun clearBatch(filesDir: File) {
        runCatching { File(filesDir, BATCH_FILE).delete() }
        runCatching { batchDir(filesDir).deleteRecursively() }
        batchDir(filesDir)
    }

    fun loadAlbums(filesDir: File): List<String> {
        val file = File(filesDir, ALBUMS_FILE)
        if (!file.exists()) return listOf(DEFAULT_ALBUM)
        return runCatching {
            val arr = JSONArray(file.readText())
            val names = LinkedHashSet<String>()
            names += DEFAULT_ALBUM
            for (i in 0 until arr.length()) {
                val clean = MediaStorePhotoStore.sanitizeAlbumName(arr.optString(i))
                if (clean.isNotBlank()) names += clean
            }
            names.toList()
        }.getOrDefault(listOf(DEFAULT_ALBUM))
    }

    fun saveAlbums(filesDir: File, albums: List<String>) {
        val unique = LinkedHashSet<String>()
        unique += DEFAULT_ALBUM
        albums.forEach { unique += MediaStorePhotoStore.sanitizeAlbumName(it) }
        val arr = JSONArray()
        unique.forEach { arr.put(it) }
        writeAtomic(File(filesDir, ALBUMS_FILE), arr.toString())
    }

    private val writeLock = Any()

    private fun writeAtomic(target: File, content: String) {
        synchronized(writeLock) {
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, "${target.name}.${System.nanoTime()}.tmp")
            try {
                tmp.writeText(content)
                if (!tmp.renameTo(target)) {
                    target.writeText(content)
                }
            } finally {
                if (tmp.exists()) runCatching { tmp.delete() }
            }
        }
    }

    private fun pageToJson(p: StagedPage): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("captureTimestamp", p.captureTimestamp)
        put("mode", p.mode.name)
        put("pageOriginalPath", p.pageOriginalPath)
        put("mergedPagePath", p.mergedPagePath)
        put("sourceWidth", p.sourceWidth)
        put("sourceHeight", p.sourceHeight)
        put("glareMerged", p.glareMerged)
        put("alignedShotCount", p.alignedShotCount)
        put("usedWholePageFallback", p.usedWholePageFallback)
        put("processingMs", p.processingMs)
        put("keepPageCopy", p.keepPageCopy)
        put("isBlurry", p.isBlurry)
        put("sharpnessScore", p.sharpnessScore)
        put("photos", JSONArray().apply {
            p.photos.forEach { put(photoToJson(it)) }
        })
    }

    private fun jsonToPage(obj: JSONObject): StagedPage {
        val photosArr = obj.optJSONArray("photos") ?: JSONArray()
        val photos = List(photosArr.length()) { i -> jsonToPhoto(photosArr.getJSONObject(i)) }
        val mode = runCatching { ScanMode.valueOf(obj.optString("mode")) }.getOrDefault(ScanMode.ALBUM_PAGE)
        return StagedPage(
            id = obj.getString("id"),
            captureTimestamp = obj.getString("captureTimestamp"),
            mode = mode,
            pageOriginalPath = obj.getString("pageOriginalPath"),
            mergedPagePath = obj.getString("mergedPagePath"),
            sourceWidth = obj.optInt("sourceWidth"),
            sourceHeight = obj.optInt("sourceHeight"),
            glareMerged = obj.optBoolean("glareMerged"),
            alignedShotCount = obj.optInt("alignedShotCount", 1),
            usedWholePageFallback = obj.optBoolean("usedWholePageFallback"),
            processingMs = obj.optLong("processingMs"),
            photos = photos,
            keepPageCopy = obj.optBoolean("keepPageCopy", true),
            isBlurry = obj.optBoolean("isBlurry", false),
            sharpnessScore = obj.optDouble("sharpnessScore", 0.0),
        )
    }

    private fun photoToJson(ph: StagedPhoto): JSONObject = JSONObject().apply {
        put("id", ph.id)
        put("pageId", ph.pageId)
        put("origPath", ph.origPath)
        put("enhancedPath", ph.enhancedPath)
        put("width", ph.width)
        put("height", ph.height)
        put("rotationDeg", ((ph.rotationDeg % 360) + 360) % 360)
        put("restoreEnabled", ph.restoreEnabled)
        put("filterId", ph.filterId)
        put("keepOriginal", ph.keepOriginal)
        put("cropRect", JSONObject().apply {
            put("l", ph.cropRect.left.toDouble())
            put("t", ph.cropRect.top.toDouble())
            put("r", ph.cropRect.right.toDouble())
            put("b", ph.cropRect.bottom.toDouble())
        })
        put("quad", JSONArray().apply {
            ph.quad.toList().forEach { pt ->
                put(JSONObject().put("x", pt.x.toDouble()).put("y", pt.y.toDouble()))
            }
        })
    }

    private fun jsonToPhoto(obj: JSONObject): StagedPhoto {
        val qArr = obj.getJSONArray("quad")
        fun pt(i: Int): NormalizedPoint {
            val p = qArr.getJSONObject(i)
            return NormalizedPoint(p.getDouble("x").toFloat(), p.getDouble("y").toFloat()).clamped()
        }
        val restoreEnabled = obj.optBoolean("restoreEnabled", true)
        val filterId = obj.optString("filterId", "").ifBlank {
            if (restoreEnabled) PhotoFilter.AUTO_RESTORE.id else PhotoFilter.ORIGINAL.id
        }
        val cropObj = obj.optJSONObject("cropRect")
        val cropRect = if (cropObj != null) {
            NormalizedCropRect(
                left = cropObj.optDouble("l", 0.0).toFloat(),
                top = cropObj.optDouble("t", 0.0).toFloat(),
                right = cropObj.optDouble("r", 1.0).toFloat(),
                bottom = cropObj.optDouble("b", 1.0).toFloat(),
            ).clamped()
        } else {
            NormalizedCropRect()
        }
        val rawRot = obj.optInt("rotationDeg", 0)
        return StagedPhoto(
            id = obj.getString("id"),
            pageId = obj.getString("pageId"),
            quad = NormalizedQuad(pt(0), pt(1), pt(2), pt(3)),
            origPath = obj.getString("origPath"),
            enhancedPath = obj.getString("enhancedPath"),
            width = obj.optInt("width"),
            height = obj.optInt("height"),
            rotationDeg = ((rawRot % 360) + 360) % 360,
            restoreEnabled = restoreEnabled,
            filterId = filterId,
            cropRect = cropRect,
            keepOriginal = obj.optBoolean("keepOriginal", true),
        )
    }
}
