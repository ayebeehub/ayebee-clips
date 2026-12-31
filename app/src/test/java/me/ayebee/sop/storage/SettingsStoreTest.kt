package me.ayebee.sop.storage

import me.ayebee.sop.model.ScanMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class SettingsStoreTest {

    @Test
    fun albumAndSingleSettings_areCompletelyDecoupledAndPersist() {
        val dir = createTempDirectory("sop_settings_test").toFile()
        try {
            val store = SettingsStore(dir)
            store.update {
                it.updateMode(ScanMode.ALBUM_PAGE) { ms ->
                    ms.copy(autoRestore = false, keepOriginals = false, glareBurst = true, showSplitNotices = false)
                }
            }
            // Single mode must remain completely unaffected!
            val reloaded = SettingsStore(dir).settings.value
            assertFalse(reloaded.settingsFor(ScanMode.ALBUM_PAGE).autoRestore)
            assertFalse(reloaded.settingsFor(ScanMode.ALBUM_PAGE).keepOriginals)
            assertTrue(reloaded.settingsFor(ScanMode.ALBUM_PAGE).glareBurst)
            assertFalse(reloaded.settingsFor(ScanMode.ALBUM_PAGE).showSplitNotices)

            assertTrue(reloaded.settingsFor(ScanMode.SINGLE).autoRestore)
            assertTrue(reloaded.settingsFor(ScanMode.SINGLE).keepOriginals)
            assertFalse(reloaded.settingsFor(ScanMode.SINGLE).glareBurst)

            // Toggle Single independently
            store.update {
                it.updateMode(ScanMode.SINGLE) { ms ->
                    ms.copy(autoRestore = false, keepOriginals = true, glareBurst = true, showSplitNotices = true)
                }
            }
            val reloaded2 = SettingsStore(dir).settings.value
            assertFalse(reloaded2.settingsFor(ScanMode.SINGLE).autoRestore)
            assertTrue(reloaded2.settingsFor(ScanMode.SINGLE).keepOriginals)
            assertTrue(reloaded2.settingsFor(ScanMode.SINGLE).showSplitNotices)
            assertFalse(reloaded2.settingsFor(ScanMode.ALBUM_PAGE).keepOriginals)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun legacyFlatSettingsJson_migratesCleanlyToBothModes() {
        val dir = createTempDirectory("sop_legacy_test").toFile()
        try {
            File(dir, "settings.json").writeText(
                """{"jpegQuality":92,"storageFolderName":"myCLIPS","defaultGlareBurst":true,"autoRestoreDefault":false,"keepOriginalsDefault":false,"showSplitNotices":true}"""
            )
            val s = SettingsStore(dir).settings.value
            assertEquals(92, s.jpegQuality)
            assertTrue(s.albumSettings.glareBurst)
            assertFalse(s.albumSettings.autoRestore)
            assertFalse(s.albumSettings.keepOriginals)
            assertTrue(s.albumSettings.showSplitNotices)
            assertTrue(s.singleSettings.glareBurst)
            assertFalse(s.singleSettings.autoRestore)
            assertFalse(s.singleSettings.keepOriginals)
            assertFalse(s.singleSettings.showSplitNotices)
        } finally {
            dir.deleteRecursively()
        }
    }
}
