package me.ayebee.sop.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SavedLibraryStoreTest {

    @Test
    fun extractAlbumFromRelativePath_parsesOnlyEnhancedAlbumFolders() {
        assertEquals(
            "Family 1994",
            SavedLibraryStore.extractAlbumFromRelativePath("Pictures/myCLIPS/enhanced/Family 1994/"),
        )
        assertEquals(
            "Unsorted",
            SavedLibraryStore.extractAlbumFromRelativePath("Pictures/ScanOldPhotos/enhanced/Unsorted"),
        )
        assertNull(SavedLibraryStore.extractAlbumFromRelativePath("Pictures/myCLIPS/originals/Family 1994/"))
        assertNull(SavedLibraryStore.extractAlbumFromRelativePath("Pictures/myCLIPS/originals/pages/Unsorted/"))
        assertNull(SavedLibraryStore.extractAlbumFromRelativePath("DCIM/Camera/"))
        assertNull(SavedLibraryStore.extractAlbumFromRelativePath(null))
    }

    @Test
    fun extractOriginalsAlbumFromRelativePath_excludesPagesFolder() {
        assertEquals(
            "Family 1994",
            SavedLibraryStore.extractOriginalsAlbumFromRelativePath("Pictures/myCLIPS/originals/Family 1994/"),
        )
        assertNull(SavedLibraryStore.extractOriginalsAlbumFromRelativePath("Pictures/myCLIPS/originals/pages/Family 1994/"))
        assertNull(SavedLibraryStore.extractOriginalsAlbumFromRelativePath("Pictures/myCLIPS/enhanced/Family 1994/"))
    }

    @Test
    fun expectedOriginalFileName_handlesMixedCaseExtensions() {
        assertEquals(
            "Album_20261231-120000-01_orig.jpg",
            SavedLibraryStore.expectedOriginalFileName("Album_20261231-120000-01.jpg"),
        )
        assertEquals(
            "Album_20261231-120000-01_orig.jpg",
            SavedLibraryStore.expectedOriginalFileName("Album_20261231-120000-01.JPG"),
        )
        assertEquals(
            "Album_20261231-120000-01_orig.jpg",
            SavedLibraryStore.expectedOriginalFileName("Album_20261231-120000-01.jpeg"),
        )
    }
}
