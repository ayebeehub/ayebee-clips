package me.ayebee.sop.storage

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import java.io.IOException

/**
 * Saves JPEGs to Pictures/myCLIPS/ via MediaStore (PRD §8.6).
 * No storage permissions required on Android 10+ for files created by this app.
 * JPEG bytes are encoded directly from OpenCV Mats (no EXIF/GPS metadata).
 */
object MediaStorePhotoStore {

    const val DEFAULT_ROOT_FOLDER_NAME = "myCLIPS"
    const val JPEG_QUALITY = 95

    private const val MAX_FOLDER_LEN = 48
    private const val MAX_ALBUM_LEN = 64

    fun sanitizeFolderName(raw: String): String {
        val stripped = raw
            .replace(Regex("""[/\\:*?"<>|.]"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(MAX_FOLDER_LEN)
            .trim()
        return stripped.ifEmpty { DEFAULT_ROOT_FOLDER_NAME }
    }

    fun sanitizeAlbumName(raw: String): String {
        val stripped = raw
            .replace(Regex("""[/\\:*?"<>|]"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('.')
            .trim()
            .take(MAX_ALBUM_LEN)
            .trim()
            .trim('.')
            .trim()
        return if (stripped.isEmpty() || stripped == "." || stripped == "..") "Unsorted" else stripped
    }

    fun enhancedRelativePath(albumName: String, rootFolderName: String = DEFAULT_ROOT_FOLDER_NAME): String =
        "Pictures/${sanitizeFolderName(rootFolderName)}/enhanced/${sanitizeAlbumName(albumName)}"

    fun originalsRelativePath(albumName: String, rootFolderName: String = DEFAULT_ROOT_FOLDER_NAME): String =
        "Pictures/${sanitizeFolderName(rootFolderName)}/originals/${sanitizeAlbumName(albumName)}"

    fun pagesRelativePath(albumName: String, rootFolderName: String = DEFAULT_ROOT_FOLDER_NAME): String =
        "Pictures/${sanitizeFolderName(rootFolderName)}/originals/pages/${sanitizeAlbumName(albumName)}"

    fun enhancedFileName(albumName: String, timestamp: String, index: Int): String =
        "${sanitizeAlbumName(albumName)}_${timestamp}-${index.toString().padStart(2, '0')}.jpg"

    fun originalFileName(albumName: String, timestamp: String, index: Int): String =
        "${sanitizeAlbumName(albumName)}_${timestamp}-${index.toString().padStart(2, '0')}_orig.jpg"

    fun pageFileName(albumName: String, timestamp: String): String =
        "${sanitizeAlbumName(albumName)}_${timestamp}_page.jpg"

    fun saveJpeg(
        context: Context,
        relativePath: String,
        displayName: String,
        jpegBytes: ByteArray,
        width: Int = 0,
        height: Int = 0,
    ): Uri {
        val resolver = context.contentResolver
        val normalizedPath = relativePath.trimEnd('/') + "/"
        val nowMs = System.currentTimeMillis()
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, normalizedPath)
            put(MediaStore.Images.Media.SIZE, jpegBytes.size)
            put(MediaStore.Images.Media.DATE_TAKEN, nowMs)
            put(MediaStore.Images.Media.DATE_MODIFIED, nowMs / 1000L)
            if (width > 0) put(MediaStore.Images.Media.WIDTH, width)
            if (height > 0) put(MediaStore.Images.Media.HEIGHT, height)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }

        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("MediaStore returned null URI for $relativePath/$displayName")

        try {
            resolver.openOutputStream(uri, "w")?.use { out ->
                out.write(jpegBytes)
                out.flush()
            } ?: throw IOException("Unable to open MediaStore output stream for $uri")

            val publish = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            resolver.update(uri, publish, null, null)
            return uri
        } catch (e: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    /**
     * Overwrites an app-owned MediaStore JPEG in place (zero duplicates, zero storage permissions).
     * Tries "rwt" first and falls back to "wt" for OEM ContentProviders that reject "rwt".
     */
    fun overwriteJpeg(
        context: Context,
        uri: Uri,
        jpegBytes: ByteArray,
        newWidth: Int,
        newHeight: Int,
    ) {
        val resolver = context.contentResolver
        val stream = runCatching { resolver.openOutputStream(uri, "rwt") }
            .getOrNull()
            ?: resolver.openOutputStream(uri, "wt")
            ?: throw IOException("Unable to open MediaStore URI for overwrite: $uri")
        stream.use { out ->
            out.write(jpegBytes)
            out.flush()
        }
        val updated = ContentValues().apply {
            put(MediaStore.Images.Media.SIZE, jpegBytes.size)
            if (newWidth > 0) put(MediaStore.Images.Media.WIDTH, newWidth)
            if (newHeight > 0) put(MediaStore.Images.Media.HEIGHT, newHeight)
            put(MediaStore.Images.Media.DATE_MODIFIED, System.currentTimeMillis() / 1000L)
        }
        resolver.update(uri, updated, null, null)
    }
}
