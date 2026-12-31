package me.ayebee.sop

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import kotlinx.coroutines.launch
import me.ayebee.sop.model.ScanMode
import me.ayebee.sop.ui.AboutScreen
import me.ayebee.sop.ui.AlbumDetailScreen
import me.ayebee.sop.ui.AlbumsScreen
import me.ayebee.sop.ui.AyeBeeTheme
import me.ayebee.sop.ui.CornersScreen
import me.ayebee.sop.ui.FixPhotoScreen
import me.ayebee.sop.ui.ReviewBatchScreen
import me.ayebee.sop.ui.SavedScreen
import me.ayebee.sop.ui.ScanScreen
import me.ayebee.sop.ui.SettingsScreen
import me.ayebee.sop.ui.SplashScreen
import me.ayebee.sop.ui.SplitNoticeDialog
import me.ayebee.sop.ui.TopMenuCallbacks

private sealed interface SopRoute {
    data object Scan : SopRoute
    data object Review : SopRoute
    data class FixPhoto(val photoId: String) : SopRoute
    data class Corners(val pageId: String, val returnPhotoId: String?) : SopRoute
    data object Saved : SopRoute
    data object Albums : SopRoute
    data class AlbumDetail(val albumName: String) : SopRoute
    data object Settings : SopRoute
    data object About : SopRoute

    fun encode(): String = when (this) {
        Scan -> "scan"
        Review -> "review"
        is FixPhoto -> "fix|$photoId"
        is Corners -> "corners|$pageId|${returnPhotoId.orEmpty()}"
        Saved -> "saved"
        Albums -> "albums"
        is AlbumDetail -> "album|$albumName"
        Settings -> "settings"
        About -> "about"
    }

    companion object {
        fun decode(raw: String): SopRoute {
            val parts = raw.split('|')
            return when (parts.firstOrNull()) {
                "review" -> Review
                "fix" -> parts.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { FixPhoto(it) } ?: Review
                "corners" -> {
                    val pageId = parts.getOrNull(1)?.takeIf { it.isNotEmpty() } ?: return Review
                    val retId = parts.getOrNull(2)?.takeIf { it.isNotEmpty() }
                    Corners(pageId, retId)
                }
                "saved" -> Saved
                "albums" -> Albums
                "album" -> parts.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { AlbumDetail(it) } ?: Albums
                "settings" -> Settings
                "about" -> About
                else -> Scan
            }
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        val app = application as SopApp
        val settingsStore = app.settingsStore
        val batchManager = app.batchManager

        setContent {
            val scope = rememberCoroutineScope()
            val settings by settingsStore.settings.collectAsState()
            var showSplash by rememberSaveable { mutableStateOf(settings.showSplashOnLaunch) }

            AyeBeeTheme(themeMode = settings.themeMode) { isDark ->
                val view = LocalView.current

                val pages by batchManager.pages.collectAsState()
                val albums by batchManager.albums.collectAsState()
                val libraryPhotos by batchManager.libraryPhotos.collectAsState()
                val selectedAlbum by batchManager.selectedAlbum.collectAsState()
                val pendingJobs by batchManager.pendingJobs.collectAsState()
                val pendingLibraryJobs by batchManager.pendingLibraryJobs.collectAsState()
                val isSaving by batchManager.isSaving.collectAsState()
                val statusError by batchManager.statusError.collectAsState()
                val splitNotice by batchManager.splitNotice.collectAsState()
                val lastSavedSummary by batchManager.lastSavedSummary.collectAsState()
                val totalStagedPhotos = pages.sumOf { it.photos.size }

                var modeName by rememberSaveable { mutableStateOf(settings.defaultScanMode.name) }
                val mode = runCatching { ScanMode.valueOf(modeName) }.getOrDefault(settings.defaultScanMode)
                var glareRemoval by rememberSaveable {
                    mutableStateOf(settings.settingsFor(settings.defaultScanMode).glareBurst)
                }
                var menuExpanded by remember { mutableStateOf(false) }

                // Start on Review if a persisted batch survived an app close/kill (PRD C5); preserve route across fold/rotate/theme changes
                var encodedRoute by rememberSaveable {
                    mutableStateOf(
                        if (batchManager.pages.value.isNotEmpty()) SopRoute.Review.encode() else SopRoute.Scan.encode()
                    )
                }
                val route = SopRoute.decode(encodedRoute)
                fun navigateTo(next: SopRoute) {
                    encodedRoute = next.encode()
                }

                // Keep status/nav bar icon polarity matched to the screen (camera/splash/corners are always dark)
                val darkBars = showSplash || route is SopRoute.Scan || route is SopRoute.Corners || isDark
                SideEffect {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !darkBars
                    controller.isAppearanceLightNavigationBars = !darkBars
                }

                if (showSplash) {
                    SplashScreen(onFinished = { showSplash = false })
                    return@AyeBeeTheme
                }

                var hasPermission by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(
                            this,
                            Manifest.permission.CAMERA,
                        ) == PackageManager.PERMISSION_GRANTED
                    )
                }
                var permissionDeniedOnce by rememberSaveable { mutableStateOf(false) }

                val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
                    val obs = androidx.lifecycle.LifecycleEventObserver { _, event ->
                        if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                            hasPermission = ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.CAMERA,
                            ) == PackageManager.PERMISSION_GRANTED
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(obs)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
                }

                val launcher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    hasPermission = granted
                    if (!granted) permissionDeniedOnce = true
                }

                LaunchedEffect(Unit) {
                    if (!hasPermission && !permissionDeniedOnce) {
                        launcher.launch(Manifest.permission.CAMERA)
                    }
                }

                val photoPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickMultipleVisualMedia(5),
                ) { uris ->
                    if (uris.isNotEmpty()) {
                        batchManager.clearError()
                        batchManager.importAndEnqueue(uris, mode, glareRemoval)
                    }
                }

                fun openImport() {
                    runCatching {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }.onFailure {
                        batchManager.setUiError("Photo Picker is unavailable on this device.")
                    }
                }

                fun openAppSettings() {
                    runCatching {
                        startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", packageName, null),
                            )
                        )
                    }
                }

                val menuCallbacks = TopMenuCallbacks(
                    selectedAlbum = selectedAlbum,
                    storageRoot = settings.storageRelativeRoot(),
                    stagedPagesCount = pages.size,
                    stagedPhotosCount = totalStagedPhotos,
                    onOpenScan = { navigateTo(SopRoute.Scan) },
                    onOpenImport = ::openImport,
                    onOpenReview = { navigateTo(SopRoute.Review) },
                    onOpenAlbums = { navigateTo(SopRoute.Albums) },
                    onOpenSettings = { navigateTo(SopRoute.Settings) },
                    onOpenAbout = { navigateTo(SopRoute.About) },
                )

                when (val current = route) {
                    SopRoute.Scan -> ScanScreen(
                        hasCameraPermission = hasPermission,
                        onRequestPermission = { launcher.launch(Manifest.permission.CAMERA) },
                        showOpenSettingsButton = permissionDeniedOnce,
                        onOpenAppSettings = ::openAppSettings,
                        mode = mode,
                        onModeChange = { nextMode ->
                            modeName = nextMode.name
                            glareRemoval = settings.settingsFor(nextMode).glareBurst
                        },
                        glareRemoval = glareRemoval,
                        onGlareRemovalChange = { glareRemoval = it },
                        jpegQuality = settings.jpegQuality,
                        stagedPages = pages,
                        pendingJobs = pendingJobs,
                        statusError = statusError,
                        onClearError = { batchManager.clearError() },
                        onEnqueuePage = { files, m, glare ->
                            batchManager.enqueuePage(files, m, glare)
                        },
                        onOpenMenu = { menuExpanded = true },
                        menuExpanded = menuExpanded,
                        onDismissMenu = { menuExpanded = false },
                        menuCallbacks = menuCallbacks,
                        onOpenReview = { navigateTo(SopRoute.Review) },
                    )

                    SopRoute.Review -> ReviewBatchScreen(
                        pages = pages,
                        albums = albums,
                        selectedAlbum = selectedAlbum,
                        pendingJobs = pendingJobs,
                        isSaving = isSaving,
                        statusError = statusError,
                        onBack = { navigateTo(SopRoute.Scan) },
                        onOpenMenu = { menuExpanded = true },
                        menuExpanded = menuExpanded,
                        onDismissMenu = { menuExpanded = false },
                        menuCallbacks = menuCallbacks,
                        onSelectOrCreateAlbum = { batchManager.selectOrCreateAlbum(it) },
                        onSetAllOriginalsKept = { keep -> batchManager.setAllOriginalsKept(keep) },
                        onPhotoClick = { photo -> navigateTo(SopRoute.FixPhoto(photo.id)) },
                        onSaveBatch = {
                            scope.launch {
                                val result = batchManager.commitBatch()
                                if (result.isSuccess) {
                                    navigateTo(SopRoute.Saved)
                                }
                            }
                        },
                    )

                    is SopRoute.FixPhoto -> {
                        val allPhotos = pages.flatMap { it.photos }
                        val idx = allPhotos.indexOfFirst { it.id == current.photoId }
                        val photo = allPhotos.getOrNull(idx)
                        if (photo == null) {
                            LaunchedEffect(Unit) { navigateTo(SopRoute.Review) }
                        } else {
                            FixPhotoScreen(
                                photo = photo,
                                photoIndex = idx + 1,
                                totalCount = allPhotos.size,
                                onBack = { navigateTo(SopRoute.Review) },
                                onOpenMenu = { menuExpanded = true },
                                menuExpanded = menuExpanded,
                                onDismissMenu = { menuExpanded = false },
                                menuCallbacks = menuCallbacks,
                                onRotate = { batchManager.rotatePhotoClockwise(photo.id) },
                                onOpenCorners = {
                                    navigateTo(SopRoute.Corners(pageId = photo.pageId, returnPhotoId = photo.id))
                                },
                                onSelectFilter = { filter -> batchManager.setPhotoFilter(photo.id, filter) },
                                onApplyCrop = { cropRect -> batchManager.applyPhotoCrop(photo.id, cropRect) },
                                onSetKeepOriginal = { keep -> batchManager.setKeepOriginal(photo.id, keep) },
                                onDelete = {
                                    batchManager.deletePhoto(photo.id)
                                    navigateTo(SopRoute.Review)
                                },
                            )
                        }
                    }

                    is SopRoute.Corners -> {
                        val page = pages.find { it.id == current.pageId }
                        if (page == null) {
                            LaunchedEffect(Unit) { navigateTo(SopRoute.Review) }
                        } else {
                            CornersScreen(
                                page = page,
                                initialPhotoId = current.returnPhotoId,
                                onBack = {
                                    val returnId = current.returnPhotoId
                                    navigateTo(
                                        if (returnId != null && pages.flatMap { it.photos }.any { it.id == returnId }) {
                                            SopRoute.FixPhoto(returnId)
                                        } else {
                                            SopRoute.Review
                                        }
                                    )
                                },
                                onApply = { draftQuads ->
                                    batchManager.applyCornerEdits(page.id, draftQuads)
                                },
                            )
                        }
                    }

                    SopRoute.Saved -> {
                        val summary = lastSavedSummary
                        if (summary == null) {
                            LaunchedEffect(Unit) { navigateTo(SopRoute.Scan) }
                        } else {
                            SavedScreen(
                                summary = summary,
                                onOpenMenu = { menuExpanded = true },
                                menuExpanded = menuExpanded,
                                onDismissMenu = { menuExpanded = false },
                                menuCallbacks = menuCallbacks,
                                onReturnToScanner = {
                                    batchManager.clearLastSavedSummary()
                                    navigateTo(SopRoute.Scan)
                                },
                            )
                        }
                    }

                    SopRoute.Albums -> AlbumsScreen(
                        albums = albums,
                        selectedAlbum = selectedAlbum,
                        libraryPhotos = libraryPhotos,
                        storageRoot = settings.storageRelativeRoot(),
                        onRefreshLibrary = { batchManager.syncLibrary() },
                        onBack = { navigateTo(SopRoute.Scan) },
                        onOpenMenu = { menuExpanded = true },
                        menuExpanded = menuExpanded,
                        onDismissMenu = { menuExpanded = false },
                        menuCallbacks = menuCallbacks,
                        onCreateAlbum = { name -> batchManager.selectOrCreateAlbum(name) },
                        onOpenAlbum = { albumName -> navigateTo(SopRoute.AlbumDetail(albumName)) },
                        onScanPhotos = { navigateTo(SopRoute.Scan) },
                    )

                    is SopRoute.AlbumDetail -> {
                        val albumPhotos = libraryPhotos.filter { it.albumName == current.albumName }
                        AlbumDetailScreen(
                            albumName = current.albumName,
                            photos = albumPhotos,
                            storageRoot = settings.storageRelativeRoot(),
                            statusError = statusError,
                            isBusy = pendingLibraryJobs > 0,
                            onClearError = { batchManager.clearError() },
                            onBack = { navigateTo(SopRoute.Albums) },
                            onOpenMenu = { menuExpanded = true },
                            menuExpanded = menuExpanded,
                            onDismissMenu = { menuExpanded = false },
                            menuCallbacks = menuCallbacks,
                            onScanIntoAlbum = {
                                batchManager.selectOrCreateAlbum(current.albumName)
                                navigateTo(SopRoute.Scan)
                            },
                            onRenameAlbum = { newName ->
                                val renamed = batchManager.renameAlbum(current.albumName, newName)
                                navigateTo(SopRoute.AlbumDetail(renamed))
                            },
                            onRotatePhoto = { photo -> batchManager.rotateSavedPhoto(photo) },
                            onToggleRestorePhoto = { photo -> batchManager.toggleRestoreSavedPhoto(photo) },
                            onDeletePhotos = { victims -> batchManager.deleteSavedPhotos(victims) },
                        )
                    }

                    SopRoute.Settings -> SettingsScreen(
                        settings = settings,
                        stagedPhotosCount = totalStagedPhotos,
                        onUpdate = { transform -> settingsStore.update(transform) },
                        onClearStagedBatch = { batchManager.clearStagedBatch() },
                        onResetDefaults = { settingsStore.resetToDefaults() },
                        onBack = { navigateTo(SopRoute.Scan) },
                        onOpenMenu = { menuExpanded = true },
                        menuExpanded = menuExpanded,
                        onDismissMenu = { menuExpanded = false },
                        menuCallbacks = menuCallbacks,
                    )

                    SopRoute.About -> AboutScreen(
                        onBack = { navigateTo(SopRoute.Scan) },
                        onOpenMenu = { menuExpanded = true },
                        menuExpanded = menuExpanded,
                        onDismissMenu = { menuExpanded = false },
                        menuCallbacks = menuCallbacks,
                    )
                }

                splitNotice?.let { notice ->
                    SplitNoticeDialog(
                        notice = notice,
                        onEditCorners = {
                            batchManager.clearSplitNotice()
                            navigateTo(SopRoute.Corners(pageId = notice.pageId, returnPhotoId = null))
                        },
                        onRetake = {
                            batchManager.discardPage(notice.pageId)
                            navigateTo(SopRoute.Scan)
                        },
                        onDismiss = { batchManager.clearSplitNotice() },
                    )
                }
            }
        }
    }
}
