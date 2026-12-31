package me.ayebee.sop.storage

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import me.ayebee.sop.model.SavedBatchSummary
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Lightweight zero-duplicate index of photos saved via MediaStore by this app.
 *
 * Stores ONLY metadata and content:// URIs — NEVER copies or mirrors image bytes.
 * Android grants permanent read/write/delete access to MediaStore rows owned by `me.ayebee.sop`
 * with zero storage permissions.
 */
data class LibraryPhoto(
    val id: String,
    val albumName: String,
    val enhancedUri: String,
    val originalUri: String? = null,
    val enhancedFileName: String,
    val originalFileName: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val savedAtMs: Long = System.currentTimeMillis(),
    val version: Int = 0, // bumped on in-place post-save rotate/restore so thumbnails reload
    val restoredActive: Boolean = true,
    val rotationDeg: Int = 0, // cumulative clockwise rotation applied after save so Restore preserves it
)

object SavedLibraryStore {

    private const val TAG = "SavedLibraryStore"
    private const val LIBRARY_FILE = "saved_library.json"
    private val writeLock = Any()

    fun load(filesDir: File): List<LibraryPhoto> {
        val file = File(filesDir, LIBRARY_FILE)
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText())
            List(arr.length()) { i -> jsonToPhoto(arr.getJSONObject(i)) }
                .filter { it.enhancedUri.isNotBlank() }
                .sortedByDescending { it.savedAtMs }
        }.getOrDefault(emptyList())
    }

    fun save(filesDir: File, photos: List<LibraryPhoto>) {
        val arr = JSONArray()
        photos.forEach { arr.put(photoToJson(it)) }
        writeAtomic(File(filesDir, LIBRARY_FILE), arr.toString())
    }

    fun appendBatch(existing: List<LibraryPhoto>, summary: SavedBatchSummary): List<LibraryPhoto> {
        val now = System.currentTimeMillis()
        val existingUris = existing.map { it.enhancedUri }.toSet()
        val added = summary.photos.mapIndexedNotNull { idx, sp ->
            val uriStr = sp.enhancedUri.toString()
            if (uriStr in existingUris) return@mapIndexedNotNull null
            LibraryPhoto(
                id = "${now}_${idx}_${sp.enhancedFileName}",
                albumName = summary.albumName,
                enhancedUri = uriStr,
                originalUri = sp.originalUri?.toString(),
                enhancedFileName = sp.enhancedFileName,
                originalFileName = sp.originalFileName,
                width = sp.width,
                height = sp.height,
                savedAtMs = now + idx,
            )
        }
        return (added + existing).sortedByDescending { it.savedAtMs }
    }

    /**
     * Parses album name from a MediaStore RELATIVE_PATH matching:
     *   Pictures/<root>/enhanced/<Album>/
     * Returns null for originals/, originals/pages/, or unrelated folders.
     */
    internal fun extractAlbumFromRelativePath(relativePath: String?): String? {
        if (relativePath.isNullOrBlank()) return null
        val normalized = relativePath.replace('\\', '/').trim('/')
        val marker = "/enhanced/"
        val idx = normalized.indexOf(marker)
        if (idx < 0) return null
        val albumPart = normalized.substring(idx + marker.length).trim('/')
        if (albumPart.isEmpty() || albumPart.contains('/')) return null
        return MediaStorePhotoStore.sanitizeAlbumName(albumPart)
    }

    /**
     * Parses album name from a MediaStore RELATIVE_PATH matching:
     *   Pictures/<root>/originals/<Album>/
     * Returns null for originals/pages/ or unrelated folders.
     */
    internal fun extractOriginalsAlbumFromRelativePath(relativePath: String?): String? {
        if (relativePath.isNullOrBlank()) return null
        val normalized = relativePath.replace('\\', '/').trim('/')
        val marker = "/originals/"
        val idx = normalized.indexOf(marker)
        if (idx < 0) return null
        val albumPart = normalized.substring(idx + marker.length).trim('/')
        if (albumPart.isEmpty() || albumPart.contains('/') || albumPart.equals("pages", ignoreCase = true)) return null
        return MediaStorePhotoStore.sanitizeAlbumName(albumPart)
    }

    internal fun expectedOriginalFileName(enhancedFileName: String): String {
        val base = enhancedFileName.replace(Regex("""\.jpe?g$""", RegexOption.IGNORE_CASE), "")
        return "${base}_orig.jpg"
    }

    /**
     * Syncs the in-app index directly against MediaStore rows owned by this app
     * (zero storage permissions required on Android 13+).
     *  - Excludes pending (`IS_PENDING = 1`) rows.
     *  - Links matching `originals/<Album>/<base>_orig.jpg` URIs scoped by album.
     *  - Preserves existing index metadata (`albumName`, `rotationDeg`, `restoredActive`).
     */
    fun syncWithMediaStore(
        context: Context,
        current: List<LibraryPhoto>,
    ): List<LibraryPhoto> {
        val resolver = context.contentResolver
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.IS_PENDING,
        )

        val discovered = linkedMapOf<String, LibraryPhoto>()
        val originalsByAlbumAndName = HashMap<Pair<String, String>, String>()
        val existingByUri = current.associateBy { it.enhancedUri }
        val enhancedRows = ArrayList<Triple<LibraryPhoto, String, String>>()

        val ok = runCatching {
            val selection = "${MediaStore.Images.Media.IS_PENDING} = 0 AND ${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
            val selectionArgs = arrayOf("%/enhanced/%")

            resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Images.Media.DATE_ADDED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val relCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.RELATIVE_PATH)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val displayName = cursor.getString(nameCol).orEmpty()
                    val relPath = cursor.getString(relCol)
                    val albumFromPath = extractAlbumFromRelativePath(relPath) ?: continue
                    val uriStr = ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        id,
                    ).toString()
                    val existing = existingByUri[uriStr]
                    val dateMs = cursor.getLong(dateCol) * 1000L
                    val photo = if (existing != null) {
                        existing.copy(
                            width = if (existing.width > 0) existing.width else cursor.getInt(wCol),
                            height = if (existing.height > 0) existing.height else cursor.getInt(hCol),
                        )
                    } else {
                        LibraryPhoto(
                            id = "ms_$id",
                            albumName = albumFromPath,
                            enhancedUri = uriStr,
                            originalUri = null,
                            enhancedFileName = displayName.ifBlank { "scan_$id.jpg" },
                            originalFileName = null,
                            width = cursor.getInt(wCol),
                            height = cursor.getInt(hCol),
                            savedAtMs = if (dateMs > 0) dateMs else System.currentTimeMillis(),
                        )
                    }
                    enhancedRows += Triple(photo, displayName, albumFromPath)
                }
            }

            // Second lightweight pass: index sibling app-owned _orig.jpg files scoped by album
            val origArgs = arrayOf("%/originals/%")
            resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(
                    MediaStore.Images.Media._ID,
                    MediaStore.Images.Media.DISPLAY_NAME,
                    MediaStore.Images.Media.RELATIVE_PATH,
                ),
                selection,
                origArgs,
                null,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val relCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.RELATIVE_PATH)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameCol).orEmpty()
                    if (name.endsWith("_orig.jpg", ignoreCase = true)) {
                        val origAlbum = extractOriginalsAlbumFromRelativePath(cursor.getString(relCol)) ?: continue
                        val id = cursor.getLong(idCol)
                        val uriStr = ContentUris.withAppendedId(
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            id,
                        ).toString()
                        originalsByAlbumAndName[origAlbum to name.lowercase()] = uriStr
                    }
                }
            }
        }.onFailure { t ->
            Log.w(TAG, "MediaStore sync failed: ${t.message}", t)
        }.isSuccess

        if (ok) {
            for ((photo, displayName, albumFromPath) in enhancedRows) {
                val expectedOrig = expectedOriginalFileName(displayName)
                val linkedOrigUri = photo.originalUri
                    ?: originalsByAlbumAndName[albumFromPath to expectedOrig.lowercase()]
                val linkedOrigName = photo.originalFileName ?: if (linkedOrigUri != null) expectedOrig else null
                discovered[photo.enhancedUri] = photo.copy(
                    originalUri = linkedOrigUri,
                    originalFileName = linkedOrigName,
                )
            }
        }

        // Keep any previously tracked URI that can still be opened even if an OEM LIKE query missed it
        if (discovered.isEmpty() && current.isNotEmpty()) {
            return current.filter { canOpenUri(context, it.enhancedUri) }
        }
        return if (ok) {
            discovered.values.sortedByDescending { it.savedAtMs }
        } else {
            current
        }
    }

    private fun canOpenUri(context: Context, uriStr: String): Boolean = runCatching {
        context.contentResolver.openAssetFileDescriptor(Uri.parse(uriStr), "r")?.use { true } ?: false
    }.getOrDefault(false)

    /**
     * Deletes an app-owned MediaStore photo (and its linked _orig.jpg if present).
     * Returns true if the enhanced file was deleted or already absent on disk.
     */
    fun deleteFromMediaStore(context: Context, photo: LibraryPhoto): Boolean {
        val resolver = context.contentResolver
        val enhUri = Uri.parse(photo.enhancedUri)
        val enhDeleted = runCatching {
            resolver.delete(enhUri, null, null) > 0 || !canOpenUri(context, photo.enhancedUri)
        }.onFailure { t ->
            Log.w(TAG, "Failed to delete $enhUri: ${t.message}")
        }.getOrDefault(false)
        if (enhDeleted) {
            photo.originalUri?.let { orig ->
                runCatching { resolver.delete(Uri.parse(orig), null, null) }
            }
        }
        return enhDeleted
    }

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

    private fun photoToJson(p: LibraryPhoto): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("albumName", p.albumName)
        put("enhancedUri", p.enhancedUri)
        if (p.originalUri != null) put("originalUri", p.originalUri)
        put("enhancedFileName", p.enhancedFileName)
        if (p.originalFileName != null) put("originalFileName", p.originalFileName)
        put("width", p.width)
        put("height", p.height)
        put("savedAtMs", p.savedAtMs)
        put("version", p.version)
        put("restoredActive", p.restoredActive)
        put("rotationDeg", ((p.rotationDeg % 360) + 360) % 360)
    }

    private fun jsonToPhoto(obj: JSONObject): LibraryPhoto = LibraryPhoto(
        id = obj.optString("id"),
        albumName = MediaStorePhotoStore.sanitizeAlbumName(obj.optString("albumName", "Unsorted")),
        enhancedUri = obj.optString("enhancedUri"),
        originalUri = obj.optString("originalUri", "").ifBlank { null },
        enhancedFileName = obj.optString("enhancedFileName"),
        originalFileName = obj.optString("originalFileName", "").ifBlank { null },
        width = obj.optInt("width", 0),
        height = obj.optInt("height", 0),
        savedAtMs = obj.optLong("savedAtMs", 0L),
        version = obj.optInt("version", 0),
        restoredActive = obj.optBoolean("restoredActive", true),
        rotationDeg = ((obj.optInt("rotationDeg", 0) % 360) + 360) % 360,
    )
}
