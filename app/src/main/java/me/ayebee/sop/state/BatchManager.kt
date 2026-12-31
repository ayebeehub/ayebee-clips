package me.ayebee.sop.state

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.ayebee.sop.model.NormalizedQuad
import me.ayebee.sop.model.SavedBatchSummary
import me.ayebee.sop.model.ScanMode
import me.ayebee.sop.model.StagedPage
import me.ayebee.sop.model.StagedPhoto
import me.ayebee.sop.pipeline.ScanPipeline
import me.ayebee.sop.storage.BatchStore
import me.ayebee.sop.storage.LibraryPhoto
import me.ayebee.sop.storage.MediaStorePhotoStore
import me.ayebee.sop.storage.SavedLibraryStore
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

/**
 * Application-scoped batch manager so camera capture stays responsive while pages
 * process sequentially in the background (PRD §11) and staged pages survive restarts (PRD C5).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BatchManager(
    private val appContext: Context,
    private val settingsStore: me.ayebee.sop.storage.SettingsStore,
) {

    private val workerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val batchEpoch = AtomicLong(0L)

    private val _pages = MutableStateFlow<List<StagedPage>>(emptyList())
    val pages: StateFlow<List<StagedPage>> = _pages.asStateFlow()

    private val _albums = MutableStateFlow<List<String>>(listOf(BatchStore.DEFAULT_ALBUM))
    val albums: StateFlow<List<String>> = _albums.asStateFlow()

    private val _libraryPhotos = MutableStateFlow<List<LibraryPhoto>>(emptyList())
    val libraryPhotos: StateFlow<List<LibraryPhoto>> = _libraryPhotos.asStateFlow()

    private val _selectedAlbum = MutableStateFlow(BatchStore.DEFAULT_ALBUM)
    val selectedAlbum: StateFlow<String> = _selectedAlbum.asStateFlow()

    private val _pendingJobs = MutableStateFlow(0)
    val pendingJobs: StateFlow<Int> = _pendingJobs.asStateFlow()

    private val _pendingLibraryJobs = MutableStateFlow(0)
    val pendingLibraryJobs: StateFlow<Int> = _pendingLibraryJobs.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _statusError = MutableStateFlow<String?>(null)
    val statusError: StateFlow<String?> = _statusError.asStateFlow()

    private val _splitNotice = MutableStateFlow<me.ayebee.sop.model.SplitNotice?>(null)
    val splitNotice: StateFlow<me.ayebee.sop.model.SplitNotice?> = _splitNotice.asStateFlow()

    private val _lastSavedSummary = MutableStateFlow<SavedBatchSummary?>(null)
    val lastSavedSummary: StateFlow<SavedBatchSummary?> = _lastSavedSummary.asStateFlow()

    init {
        val (restoredPages, restoredAlbum) = BatchStore.loadBatch(appContext.filesDir)
        _albums.value = BatchStore.loadAlbums(appContext.filesDir)
        _pages.value = restoredPages
        _selectedAlbum.value = restoredAlbum
        _libraryPhotos.value = SavedLibraryStore.load(appContext.filesDir)
        ioScope.launch { ScanPipeline.sweepStaleTempFiles(appContext.filesDir) }
        syncLibrary()
    }

    fun syncLibrary() {
        ioScope.launch {
            val current = _libraryPhotos.value
            val synced = SavedLibraryStore.syncWithMediaStore(appContext, current)
            _libraryPhotos.value = synced
            persistScope.launch { SavedLibraryStore.save(appContext.filesDir, synced) }
            // Ensure any discovered album names appear in the album list too
            val discoveredAlbums = synced.map { it.albumName }.distinct()
            val merged = (_albums.value + discoveredAlbums).distinct()
            if (merged.size != _albums.value.size) {
                _albums.value = merged
                persistScope.launch { BatchStore.saveAlbums(appContext.filesDir, merged) }
            }
        }
    }

    fun setUiError(message: String) {
        _statusError.value = message
    }

    fun clearError() {
        _statusError.value = null
    }

    fun clearSplitNotice() {
        _splitNotice.value = null
    }

    fun clearStagedBatch() {
        batchEpoch.incrementAndGet()
        _pages.value = emptyList()
        _splitNotice.value = null
        persistScope.launch { BatchStore.clearBatch(appContext.filesDir) }
    }

    fun discardPage(pageId: String) {
        val target = _pages.value.find { it.id == pageId } ?: return
        _pages.update { it.filterNot { p -> p.id == pageId } }
        _splitNotice.value = null
        ioScope.launch {
            runCatching { File(target.mergedPagePath).parentFile?.deleteRecursively() }
        }
        persistBatch()
    }

    fun enqueuePage(
        shotFiles: List<File>,
        mode: ScanMode,
        glareRemovalEnabled: Boolean,
    ) {
        _statusError.value = null
        _pendingJobs.update { it + 1 }
        val epoch = batchEpoch.get()
        val settings = settingsStore.settings.value
        val modeSettings = settings.settingsFor(mode)
        val maxEdge = ScanPipeline.recommendedMaxDecodeEdge(appContext)
        workerScope.launch {
            try {
                val outcome = ScanPipeline.stagePage(
                    batchRootDir = BatchStore.batchDir(appContext.filesDir),
                    shotFiles = shotFiles,
                    mode = mode,
                    glareRemovalEnabled = glareRemovalEnabled,
                    jpegQuality = settings.jpegQuality,
                    autoRestoreDefault = modeSettings.autoRestore,
                    keepOriginalsDefault = modeSettings.keepOriginals,
                    warnOnBlur = settings.warnOnBlur,
                    autoRotateSideways = settings.autoRotateSideways,
                    maxDecodeEdge = maxEdge,
                )
                handleOutcome(outcome, mode, epoch)
            } finally {
                _pendingJobs.update { (it - 1).coerceAtLeast(0) }
            }
        }
    }

    fun importAndEnqueue(
        uris: List<Uri>,
        mode: ScanMode,
        glareRemovalEnabled: Boolean,
    ) {
        if (uris.isEmpty()) return
        _statusError.value = null
        _pendingJobs.update { it + 1 }
        val epoch = batchEpoch.get()
        val settings = settingsStore.settings.value
        val modeSettings = settings.settingsFor(mode)
        val maxEdge = ScanPipeline.recommendedMaxDecodeEdge(appContext)
        workerScope.launch {
            try {
                val tempFiles = ScanPipeline.importUrisToTempFiles(appContext, uris)
                if (glareRemovalEnabled && tempFiles.size > 1) {
                    val outcome = ScanPipeline.stagePage(
                        batchRootDir = BatchStore.batchDir(appContext.filesDir),
                        shotFiles = tempFiles,
                        mode = mode,
                        glareRemovalEnabled = true,
                        jpegQuality = settings.jpegQuality,
                        autoRestoreDefault = modeSettings.autoRestore,
                        keepOriginalsDefault = modeSettings.keepOriginals,
                        warnOnBlur = settings.warnOnBlur,
                        autoRotateSideways = settings.autoRotateSideways,
                        maxDecodeEdge = maxEdge,
                    )
                    handleOutcome(outcome, mode, epoch)
                } else {
                    for (file in tempFiles) {
                        if (epoch != batchEpoch.get()) {
                            runCatching { file.delete() }
                            continue
                        }
                        val outcome = ScanPipeline.stagePage(
                            batchRootDir = BatchStore.batchDir(appContext.filesDir),
                            shotFiles = listOf(file),
                            mode = mode,
                            glareRemovalEnabled = false,
                            jpegQuality = settings.jpegQuality,
                            autoRestoreDefault = modeSettings.autoRestore,
                            keepOriginalsDefault = modeSettings.keepOriginals,
                            warnOnBlur = settings.warnOnBlur,
                            autoRotateSideways = settings.autoRotateSideways,
                            maxDecodeEdge = maxEdge,
                        )
                        handleOutcome(outcome, mode, epoch)
                    }
                }
            } catch (t: Throwable) {
                if (epoch == batchEpoch.get()) {
                    _statusError.value = "Could not import photo: ${t.message ?: t::class.simpleName}"
                }
            } finally {
                _pendingJobs.update { (it - 1).coerceAtLeast(0) }
            }
        }
    }

    private fun handleOutcome(outcome: ScanPipeline.StageOutcome, mode: ScanMode, epoch: Long) {
        if (epoch != batchEpoch.get()) {
            // Batch was cleared while this job ran — drop output cleanly
            if (outcome is ScanPipeline.StageOutcome.Success) {
                runCatching { File(outcome.page.mergedPagePath).parentFile?.deleteRecursively() }
            }
            return
        }
        val settings = settingsStore.settings.value
        val modeSettings = settings.settingsFor(mode)
        when (outcome) {
            is ScanPipeline.StageOutcome.Success -> {
                _pages.update { it + outcome.page }
                val notice = outcome.notice
                if (notice != null) {
                    val shouldShow = if (notice.isBlurWarning) settings.warnOnBlur else modeSettings.showSplitNotices
                    if (shouldShow) _splitNotice.value = notice
                }
                persistBatch()
            }
            is ScanPipeline.StageOutcome.AlignmentFailed -> _statusError.value = outcome.message
            is ScanPipeline.StageOutcome.Error -> _statusError.value = outcome.message
        }
    }

    fun selectOrCreateAlbum(rawName: String) {
        val clean = MediaStorePhotoStore.sanitizeAlbumName(rawName)
        _selectedAlbum.value = clean
        if (clean !in _albums.value) {
            val updated = _albums.value + clean
            _albums.value = updated
            persistScope.launch { BatchStore.saveAlbums(appContext.filesDir, updated) }
        }
        persistBatch()
    }

    fun rotatePhotoClockwise(photoId: String) {
        updatePhoto(photoId) { p -> p.copy(rotationDeg = (p.rotationDeg + 90) % 360) }
    }

    fun toggleRestore(photoId: String) {
        val photo = _pages.value.flatMap { it.photos }.find { it.id == photoId } ?: return
        val nextFilter = if (photo.activeFilter == me.ayebee.sop.model.PhotoFilter.ORIGINAL) {
            me.ayebee.sop.model.PhotoFilter.AUTO_RESTORE
        } else {
            me.ayebee.sop.model.PhotoFilter.ORIGINAL
        }
        setPhotoFilter(photoId, nextFilter)
    }

    fun setPhotoFilter(photoId: String, filter: me.ayebee.sop.model.PhotoFilter) {
        val quality = settingsStore.settings.value.jpegQuality
        val maxEdge = ScanPipeline.recommendedMaxDecodeEdge(appContext)
        workerScope.launch {
            // Re-read the latest StagedPhoto inside workerScope so rapid Rotate/Crop/Filter edits never clobber each other
            val latest = _pages.value.flatMap { it.photos }.find { it.id == photoId } ?: return@launch
            runCatching {
                ScanPipeline.renderEnhancedPhoto(
                    photo = latest,
                    cropRect = latest.cropRect,
                    filter = filter,
                    jpegQuality = quality,
                    maxDecodeEdge = maxEdge,
                )
            }.onSuccess { updated ->
                updatePhoto(photoId) { current ->
                    current.copy(
                        width = updated.width,
                        height = updated.height,
                        restoreEnabled = updated.restoreEnabled,
                        filterId = updated.filterId,
                        cropRect = updated.cropRect,
                        version = current.version + 1,
                    )
                }
            }.onFailure { t ->
                _statusError.value = "Could not apply filter: ${t.message ?: t::class.simpleName}"
            }
        }
    }

    suspend fun applyPhotoCrop(
        photoId: String,
        cropRect: me.ayebee.sop.model.NormalizedCropRect,
    ): Result<Unit> = withContext(workerScope.coroutineContext) {
        val latest = _pages.value.flatMap { it.photos }.find { it.id == photoId }
            ?: return@withContext Result.failure(IllegalStateException("Photo not found"))
        val quality = settingsStore.settings.value.jpegQuality
        val maxEdge = ScanPipeline.recommendedMaxDecodeEdge(appContext)
        runCatching {
            val updated = ScanPipeline.renderEnhancedPhoto(
                photo = latest,
                cropRect = cropRect,
                filter = latest.activeFilter,
                jpegQuality = quality,
                maxDecodeEdge = maxEdge,
            )
            updatePhoto(photoId) { current ->
                current.copy(
                    width = updated.width,
                    height = updated.height,
                    restoreEnabled = updated.restoreEnabled,
                    filterId = updated.filterId,
                    cropRect = updated.cropRect,
                    version = current.version + 1,
                )
            }
        }
    }

    fun setKeepOriginal(photoId: String, keepOriginal: Boolean) {
        updatePhoto(photoId) { p -> p.copy(keepOriginal = keepOriginal) }
    }

    fun setAllOriginalsKept(keepOriginal: Boolean) {
        _pages.update { list ->
            list.map { page ->
                page.copy(
                    keepPageCopy = keepOriginal,
                    photos = page.photos.map { it.copy(keepOriginal = keepOriginal) },
                )
            }
        }
        persistBatch()
    }

    fun deletePhoto(photoId: String) {
        var removed: StagedPhoto? = null
        val updatedPages = _pages.value.mapNotNull { page ->
            val target = page.photos.find { it.id == photoId }
            if (target != null) {
                removed = target
                val remaining = page.photos.filterNot { it.id == photoId }
                if (remaining.isEmpty()) {
                    ioScope.launch { File(page.mergedPagePath).parentFile?.deleteRecursively() }
                    null
                } else {
                    page.copy(photos = remaining)
                }
            } else {
                page
            }
        }
        _pages.value = updatedPages
        removed?.let { ph ->
            ioScope.launch {
                runCatching { File(ph.origPath).delete() }
                runCatching { File(ph.enhancedPath).delete() }
            }
        }
        persistBatch()
    }

    suspend fun applyCornerEdits(
        pageId: String,
        draftQuads: List<Pair<String?, NormalizedQuad>>,
    ): Result<Unit> = withContext(workerScope.coroutineContext) {
        val page = _pages.value.find { it.id == pageId }
            ?: return@withContext Result.failure(IllegalStateException("Page not found"))
        if (draftQuads.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Keep at least one print on the page."))
        }

        val settings = settingsStore.settings.value
        val maxEdge = ScanPipeline.recommendedMaxDecodeEdge(appContext)
        try {
            val existingById = page.photos.associateBy { it.id }
            val updatedPhotos = mutableListOf<StagedPhoto>()
            val keptIds = mutableSetOf<String>()

            for ((existingId, quad) in draftQuads) {
                val existing = existingId?.let { existingById[it] }
                if (existing != null && existing.quad == quad) {
                    updatedPhotos += existing
                    keptIds += existing.id
                } else {
                    val photoId = existing?.id ?: "${page.id}_add_${UUID.randomUUID().toString().take(4)}"
                    val pageModeSettings = settings.settingsFor(page.mode)
                    val defaultFilter = existing?.filterId ?: if (pageModeSettings.autoRestore) {
                        me.ayebee.sop.model.PhotoFilter.AUTO_RESTORE.id
                    } else {
                        me.ayebee.sop.model.PhotoFilter.ORIGINAL.id
                    }
                    val recropped = ScanPipeline.recropPhoto(
                        page = page,
                        photoId = photoId,
                        quad = quad,
                        rotationDeg = existing?.rotationDeg ?: 0,
                        restoreEnabled = existing?.restoreEnabled ?: pageModeSettings.autoRestore,
                        filterId = defaultFilter,
                        jpegQuality = settings.jpegQuality,
                        maxDecodeEdge = maxEdge,
                    )
                    updatedPhotos += recropped.copy(
                        version = (existing?.version ?: 0) + 1,
                        keepOriginal = existing?.keepOriginal ?: pageModeSettings.keepOriginals,
                    )
                    keptIds += photoId
                }
            }

            existingById.values.filterNot { it.id in keptIds }.forEach { old ->
                runCatching { File(old.origPath).delete() }
                runCatching { File(old.enhancedPath).delete() }
            }

            _pages.update { list ->
                list.map { if (it.id == pageId) it.copy(photos = updatedPhotos, usedWholePageFallback = false) else it }
            }
            persistBatch()
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun commitBatch(): Result<SavedBatchSummary> {
        val currentPages = _pages.value
        if (currentPages.isEmpty() || currentPages.sumOf { it.photos.size } == 0) {
            return Result.failure(IllegalStateException("No photos staged to save."))
        }
        if (_isSaving.value) {
            return Result.failure(IllegalStateException("Already saving."))
        }
        _isSaving.value = true
        val settings = settingsStore.settings.value
        return try {
            val album = _selectedAlbum.value
            val summary = withContext(Dispatchers.IO) {
                ScanPipeline.commitBatchToMediaStore(
                    context = appContext,
                    pages = currentPages,
                    albumName = album,
                    rootFolderName = settings.storageFolderName,
                    jpegQuality = settings.jpegQuality,
                )
            }
            _lastSavedSummary.value = summary
            val updatedLibrary = SavedLibraryStore.appendBatch(_libraryPhotos.value, summary)
            _libraryPhotos.value = updatedLibrary
            batchEpoch.incrementAndGet()
            _pages.value = emptyList()
            withContext(persistScope.coroutineContext) {
                SavedLibraryStore.save(appContext.filesDir, updatedLibrary)
                BatchStore.clearBatch(appContext.filesDir)
            }
            Result.success(summary)
        } catch (t: Throwable) {
            _statusError.value = "Save failed: ${t.message ?: t::class.simpleName}"
            Result.failure(t)
        } finally {
            _isSaving.value = false
        }
    }

    fun renameAlbum(oldName: String, rawNewName: String): String {
        val cleanNew = MediaStorePhotoStore.sanitizeAlbumName(rawNewName)
        if (cleanNew == oldName) return oldName
        val updatedAlbums = _albums.value
            .map { if (it == oldName) cleanNew else it }
            .let { if (BatchStore.DEFAULT_ALBUM in it) it else listOf(BatchStore.DEFAULT_ALBUM) + it }
            .distinct()
        _albums.value = updatedAlbums
        if (_selectedAlbum.value == oldName) {
            _selectedAlbum.value = cleanNew
        }
        val updatedLibrary = _libraryPhotos.value.map { p ->
            if (p.albumName == oldName) p.copy(albumName = cleanNew) else p
        }
        _libraryPhotos.value = updatedLibrary
        persistScope.launch {
            BatchStore.saveAlbums(appContext.filesDir, updatedAlbums)
            SavedLibraryStore.save(appContext.filesDir, updatedLibrary)
        }
        persistBatch()
        return cleanNew
    }

    fun deleteSavedPhoto(photo: LibraryPhoto) {
        deleteSavedPhotos(listOf(photo))
    }

    fun deleteSavedPhotos(photos: List<LibraryPhoto>) {
        if (photos.isEmpty()) return
        ioScope.launch {
            val deletedIds = mutableSetOf<String>()
            var failedCount = 0
            photos.forEach { photo ->
                if (SavedLibraryStore.deleteFromMediaStore(appContext, photo)) {
                    deletedIds += photo.id
                } else {
                    failedCount++
                }
            }
            if (deletedIds.isNotEmpty()) {
                val remaining = _libraryPhotos.value.filterNot { it.id in deletedIds }
                _libraryPhotos.value = remaining
                persistScope.launch { SavedLibraryStore.save(appContext.filesDir, remaining) }
            }
            if (failedCount > 0) {
                _statusError.value = "Could not delete $failedCount photo(s) from MediaStore (it may belong to an earlier install — delete it from your Gallery app)."
            }
        }
    }

    fun rotateSavedPhoto(photo: LibraryPhoto) {
        val quality = settingsStore.settings.value.jpegQuality
        val maxEdge = ScanPipeline.recommendedMaxDecodeEdge(appContext)
        _pendingLibraryJobs.update { it + 1 }
        _statusError.value = null
        workerScope.launch {
            try {
                val latest = _libraryPhotos.value.find { it.id == photo.id } ?: return@launch
                val dims = ScanPipeline.rotateSavedUriInPlace(appContext, latest.enhancedUri, quality, maxEdge)
                if (dims == null) {
                    _statusError.value = "Could not rotate ${latest.enhancedFileName}. Check that the file still exists in Pictures/."
                    return@launch
                }
                val updated = _libraryPhotos.value.map { p ->
                    if (p.id == latest.id) {
                        p.copy(
                            width = dims.first,
                            height = dims.second,
                            rotationDeg = (p.rotationDeg + 90) % 360,
                            version = p.version + 1,
                        )
                    } else {
                        p
                    }
                }
                _libraryPhotos.value = updated
                persistScope.launch { SavedLibraryStore.save(appContext.filesDir, updated) }
            } finally {
                _pendingLibraryJobs.update { (it - 1).coerceAtLeast(0) }
            }
        }
    }

    fun toggleRestoreSavedPhoto(photo: LibraryPhoto) {
        val quality = settingsStore.settings.value.jpegQuality
        val maxEdge = ScanPipeline.recommendedMaxDecodeEdge(appContext)
        _pendingLibraryJobs.update { it + 1 }
        _statusError.value = null
        workerScope.launch {
            try {
                val latest = _libraryPhotos.value.find { it.id == photo.id } ?: return@launch
                val origUri = latest.originalUri ?: return@launch
                val nextRestored = !latest.restoredActive
                val dims = ScanPipeline.toggleRestoreOnSavedUri(
                    context = appContext,
                    enhancedUriStr = latest.enhancedUri,
                    originalUriStr = origUri,
                    enableRestore = nextRestored,
                    jpegQuality = quality,
                    rotationDeg = latest.rotationDeg,
                    maxDecodeEdge = maxEdge,
                )
                if (dims == null) {
                    _statusError.value = "Could not update restoration for ${latest.enhancedFileName}. The _orig copy may have been moved or deleted."
                    return@launch
                }
                val updated = _libraryPhotos.value.map { p ->
                    if (p.id == latest.id) {
                        p.copy(
                            width = dims.first,
                            height = dims.second,
                            restoredActive = nextRestored,
                            version = p.version + 1,
                        )
                    } else {
                        p
                    }
                }
                _libraryPhotos.value = updated
                persistScope.launch { SavedLibraryStore.save(appContext.filesDir, updated) }
            } finally {
                _pendingLibraryJobs.update { (it - 1).coerceAtLeast(0) }
            }
        }
    }

    fun clearLastSavedSummary() {
        _lastSavedSummary.value = null
        ioScope.launch { ScanPipeline.clearLastSavedPreviews(appContext.filesDir) }
    }

    private fun updatePhoto(photoId: String, transform: (StagedPhoto) -> StagedPhoto) {
        _pages.update { list ->
            list.map { page ->
                if (page.photos.any { it.id == photoId }) {
                    page.copy(photos = page.photos.map { if (it.id == photoId) transform(it) else it })
                } else {
                    page
                }
            }
        }
        persistBatch()
    }

    private fun persistBatch() {
        val snapshot = _pages.value
        val album = _selectedAlbum.value
        persistScope.launch {
            BatchStore.saveBatch(appContext.filesDir, snapshot, album)
        }
    }
}
