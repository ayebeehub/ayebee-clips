package me.ayebee.sop.storage

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaStorePhotoStoreTest {

    @Test
    fun sanitizeAlbumName_stripsUnsafeCharsAndFallsBack() {
        assertEquals("Family 1994", MediaStorePhotoStore.sanitizeAlbumName("Family 1994"))
        assertEquals("SummerTrip", MediaStorePhotoStore.sanitizeAlbumName("""Summer/Trip:*?"<>|\"""))
        assertEquals("Unsorted", MediaStorePhotoStore.sanitizeAlbumName("   /:*?   "))
    }

    @Test
    fun pathsAndFilenames_useDefaultMyClipsFolder() {
        val album = "Family 1994"
        val ts = "20261228-143022"
        assertEquals(
            "Pictures/myCLIPS/enhanced/Family 1994",
            MediaStorePhotoStore.enhancedRelativePath(album),
        )
        assertEquals(
            "Pictures/myCLIPS/originals/Family 1994",
            MediaStorePhotoStore.originalsRelativePath(album),
        )
        assertEquals(
            "Pictures/myCLIPS/originals/pages/Family 1994",
            MediaStorePhotoStore.pagesRelativePath(album),
        )
        assertEquals(
            "Family 1994_20261228-143022-01.jpg",
            MediaStorePhotoStore.enhancedFileName(album, ts, 1),
        )
        assertEquals(
            "Family 1994_20261228-143022-03_orig.jpg",
            MediaStorePhotoStore.originalFileName(album, ts, 3),
        )
        assertEquals(
            "Family 1994_20261228-143022_page.jpg",
            MediaStorePhotoStore.pageFileName(album, ts),
        )
    }

    @Test
    fun customRootFolder_sanitizesAndBuildsPaths() {
        assertEquals("AyeBeeCLIPS", MediaStorePhotoStore.sanitizeFolderName("AyeBee/CLIPS.."))
        assertEquals("myCLIPS", MediaStorePhotoStore.sanitizeFolderName("   ...  "))
        assertEquals(
            "Pictures/ScanOldPhotos/enhanced/Unsorted",
            MediaStorePhotoStore.enhancedRelativePath("Unsorted", "ScanOldPhotos"),
        )
    }

    @Test
    fun sanitizeAlbumName_rejectsDotTraversalAndClampsLength() {
        assertEquals("Unsorted", MediaStorePhotoStore.sanitizeAlbumName("."))
        assertEquals("Unsorted", MediaStorePhotoStore.sanitizeAlbumName(".."))
        assertEquals("Unsorted", MediaStorePhotoStore.sanitizeAlbumName("..."))
        assertEquals("Holiday 1998", MediaStorePhotoStore.sanitizeAlbumName("  ..Holiday   1998..  "))
        val longName = "A".repeat(120)
        assertEquals(64, MediaStorePhotoStore.sanitizeAlbumName(longName).length)
    }
}
