package me.ayebee.sop.ui

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.ayebee.sop.storage.LibraryPhoto

/**
 * Zero-duplicate Album detail & share screen (PRD §8.5 A5–A6, T2).
 *  - Renders images directly from MediaStore content:// URIs via 4-stage Android 13+ decoder
 *  - Supports multi-select sharing/deleting of a subset of photos
 *  - Supports post-save Rotate 90° and Restore toggle (in-place MediaStore overwrite, 0 duplicates)
 */
@Composable
fun AlbumDetailScreen(
    albumName: String,
    photos: List<LibraryPhoto>,
    storageRoot: String,
    statusError: String? = null,
    isBusy: Boolean = false,
    onClearError: () -> Unit = {},
    onBack: () -> Unit,
    onOpenMenu: () -> Unit,
    menuExpanded: Boolean,
    onDismissMenu: () -> Unit,
    menuCallbacks: TopMenuCallbacks,
    onScanIntoAlbum: () -> Unit,
    onRenameAlbum: (String) -> Unit,
    onRotatePhoto: (LibraryPhoto) -> Unit,
    onToggleRestorePhoto: (LibraryPhoto) -> Unit,
    onDeletePhotos: (List<LibraryPhoto>) -> Unit,
) {
    val context = LocalContext.current
    val c = SopTheme.colors
    var previewPhotoId by remember { mutableStateOf<String?>(null) }
    var selectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var deleteCandidates by remember { mutableStateOf<List<LibraryPhoto>>(emptyList()) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var shareOverrideTargets by remember { mutableStateOf<List<LibraryPhoto>?>(null) }
    var showShareDialog by remember { mutableStateOf(false) }

    val previewPhoto = previewPhotoId?.let { id -> photos.find { it.id == id } }
    LaunchedEffect(photos, previewPhotoId) {
        if (previewPhotoId != null && previewPhoto == null) previewPhotoId = null
    }
    val selectedPhotos = remember(photos, selectedIds) { photos.filter { it.id in selectedIds } }
    val shareTargets = shareOverrideTargets ?: if (selectMode && selectedPhotos.isNotEmpty()) selectedPhotos else photos
    val hasAnyOriginals = remember(shareTargets) { shareTargets.any { it.originalUri != null } }

    BackHandler {
        when {
            previewPhoto != null -> previewPhotoId = null
            selectMode -> {
                selectMode = false
                selectedIds = emptySet()
            }
            else -> onBack()
        }
    }

    fun shareUris(uris: List<Uri>, subject: String) {
        if (uris.isEmpty()) return
        val clip = ClipData.newUri(context.contentResolver, subject, uris.first()).apply {
            for (i in 1 until uris.size) {
                addItem(ClipData.Item(uris[i]))
            }
        }
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uris.first())
                putExtra(Intent.EXTRA_SUBJECT, subject)
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "image/jpeg"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                putExtra(Intent.EXTRA_SUBJECT, subject)
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val chooser = Intent.createChooser(intent, "Share $subject").apply {
            clipData = clip
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(chooser)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.screenGradient)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            WordmarkHeader(
                onOpenMenu = onOpenMenu,
                menuExpanded = menuExpanded,
                onDismissMenu = onDismissMenu,
                menuCallbacks = menuCallbacks,
            )

            BackHeader(
                title = if (selectMode) "${selectedIds.size} selected" else albumName,
                subtitle = if (selectMode) "Tap photos to select or cancel" else "${photos.size} photo${if (photos.size == 1) "" else "s"} • live view (no duplicates)",
                onBack = {
                    if (selectMode) {
                        selectMode = false
                        selectedIds = emptySet()
                    } else {
                        onBack()
                    }
                },
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (photos.isNotEmpty()) {
                            SecondaryButton(
                                text = if (selectMode) "Done" else "Select",
                                active = selectMode,
                                onClick = {
                                    selectMode = !selectMode
                                    if (!selectMode) selectedIds = emptySet()
                                },
                            )
                        }
                        if (!selectMode && albumName != "Unsorted") {
                            SecondaryButton(
                                text = "Rename",
                                onClick = { showRenameDialog = true },
                            )
                        }
                    }
                },
            )

            if (statusError != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surfaceCard)
                        .border(BorderStroke(1.dp, c.danger.copy(alpha = 0.5f)), RoundedCornerShape(10.dp))
                        .clickable { onClearError() }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = statusError, color = c.dangerText, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(text = "×", color = c.textMuted, fontSize = 16.sp, modifier = Modifier.padding(start = 8.dp))
                }
            }

            if (photos.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MiniIconBadge(color = Color(0xFF2FA37D), kind = IconKind.FOLDER, sizeDp = 44)
                        Text(
                            text = "No saved photos in $albumName yet.",
                            color = c.textMuted,
                            fontSize = 18.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(photos, key = { it.id }) { photo ->
                        val isSelected = photo.id in selectedIds
                        SavedUriTile(
                            photo = photo,
                            selectMode = selectMode,
                            isSelected = isSelected,
                            onClick = {
                                if (selectMode) {
                                    selectedIds = if (isSelected) selectedIds - photo.id else selectedIds + photo.id
                                } else {
                                    previewPhotoId = photo.id
                                }
                            },
                        )
                    }
                }
            }

            Text(
                text = "Also on USB: $storageRoot/enhanced/$albumName",
                color = c.textMuted,
                fontSize = 14.sp,
            )

            if (selectMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SecondaryButton(
                        text = "Delete (${selectedPhotos.size})",
                        enabled = selectedPhotos.isNotEmpty(),
                        textColor = c.dangerText,
                        onClick = { deleteCandidates = selectedPhotos },
                        modifier = Modifier.weight(1f),
                    )
                    PrimaryButton(
                        text = "Share (${selectedPhotos.size})",
                        enabled = selectedPhotos.isNotEmpty(),
                        onClick = {
                            shareOverrideTargets = null
                            if (selectedPhotos.any { it.originalUri != null }) showShareDialog = true
                            else shareUris(selectedPhotos.map { Uri.parse(it.enhancedUri) }, albumName)
                        },
                        modifier = Modifier.weight(1.1f),
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SecondaryButton(
                        text = "Scan into album",
                        onClick = onScanIntoAlbum,
                        modifier = Modifier.weight(1f),
                    )
                    PrimaryButton(
                        text = "Share to drive",
                        enabled = photos.isNotEmpty(),
                        onClick = {
                            shareOverrideTargets = null
                            if (photos.any { it.originalUri != null }) {
                                showShareDialog = true
                            } else {
                                shareUris(photos.map { Uri.parse(it.enhancedUri) }, albumName)
                            }
                        },
                        modifier = Modifier.weight(1.1f),
                    )
                }
            }
        }

        // Full-screen in-app preview overlay with post-save Rotate, Restore toggle, Share, and Delete
        previewPhoto?.let { active ->
            FullScreenSavedPhotoOverlay(
                photo = active,
                isBusy = isBusy,
                statusError = statusError,
                onClearError = onClearError,
                onClose = { previewPhotoId = null },
                onRotate = { onRotatePhoto(active) },
                onToggleRestore = { onToggleRestorePhoto(active) },
                onShare = {
                    if (active.originalUri != null) {
                        shareOverrideTargets = listOf(active)
                        showShareDialog = true
                    } else {
                        shareUris(listOf(Uri.parse(active.enhancedUri)), active.enhancedFileName)
                    }
                },
                onDelete = { deleteCandidates = listOf(active) },
            )
        }
    }

    if (showShareDialog) {
        var includeOriginals by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = {
                showShareDialog = false
                shareOverrideTargets = null
            },
            containerColor = c.dialogBg,
            titleContentColor = c.textPrimary,
            textContentColor = c.textPrimary,
            title = { Text("Share ${shareTargets.size} photo${if (shareTargets.size == 1) "" else "s"}", fontSize = 22.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Opens Android's share sheet (e.g. Google Drive). AyeBee CLIPS stays 100% offline.",
                        color = c.textMuted,
                        fontSize = 15.sp,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Include originals (_orig)", color = c.textPrimary, fontSize = 16.sp)
                            Text("Enhanced copies are always included", color = c.textMuted, fontSize = 13.sp)
                        }
                        Switch(
                            checked = includeOriginals,
                            onCheckedChange = { includeOriginals = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = c.accentOrange,
                            ),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val targets = shareTargets
                        showShareDialog = false
                        shareOverrideTargets = null
                        val uris = buildList {
                            targets.forEach { p ->
                                add(Uri.parse(p.enhancedUri))
                                if (includeOriginals && p.originalUri != null) {
                                    add(Uri.parse(p.originalUri))
                                }
                            }
                        }
                        shareUris(uris, if (targets.size == 1) targets.first().enhancedFileName else albumName)
                    },
                ) {
                    Text("Share", color = c.accentOrangeLight, fontSize = 17.sp)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showShareDialog = false
                        shareOverrideTargets = null
                    },
                ) {
                    Text("Cancel", color = c.textMuted, fontSize = 17.sp)
                }
            },
        )
    }

    if (showRenameDialog) {
        var newName by remember(albumName) { mutableStateOf(albumName) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = c.dialogBg,
            titleContentColor = c.textPrimary,
            textContentColor = c.textPrimary,
            title = { Text("Rename album", fontSize = 22.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("New album name") },
                        singleLine = true,
                        colors = sopTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "Updates the album label in AyeBee CLIPS. Existing files remain in their original folder path on disk.",
                        color = c.textMuted,
                        fontSize = 13.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newName.isNotBlank()) onRenameAlbum(newName)
                        showRenameDialog = false
                    },
                ) {
                    Text("Save", color = c.accentOrangeLight, fontSize = 17.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel", color = c.textMuted, fontSize = 17.sp)
                }
            },
        )
    }

    if (deleteCandidates.isNotEmpty()) {
        val namesSummary = if (deleteCandidates.size == 1) {
            val v = deleteCandidates.first()
            "${v.enhancedFileName}${if (v.originalFileName != null) " and ${v.originalFileName}" else ""}"
        } else {
            "${deleteCandidates.size} selected photo(s) (plus any linked _orig copies)"
        }
        AlertDialog(
            onDismissRequest = { deleteCandidates = emptyList() },
            containerColor = c.dialogBg,
            titleContentColor = c.textPrimary,
            textContentColor = c.textMuted,
            title = { Text("Delete saved photo${if (deleteCandidates.size == 1) "" else "s"}?", fontSize = 21.sp) },
            text = {
                Text(
                    text = "This permanently removes $namesSummary from your phone.",
                    fontSize = 15.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val victims = deleteCandidates
                        onDeletePhotos(victims)
                        if (victims.any { it.id == previewPhotoId }) previewPhotoId = null
                        selectedIds = selectedIds - victims.map { it.id }.toSet()
                        if (selectedIds.isEmpty()) selectMode = false
                        deleteCandidates = emptyList()
                    },
                ) {
                    Text("Delete", color = c.danger, fontSize = 17.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidates = emptyList() }) {
                    Text("Cancel", color = c.textMuted, fontSize = 17.sp)
                }
            },
        )
    }
}

@Composable
private fun SavedUriTile(
    photo: LibraryPhoto,
    selectMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val state by rememberDecodedUriBitmap(photo.enhancedUri, maxDim = 320, refreshKey = photo.version)
    val c = SopTheme.colors
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(c.frameBg)
            .border(
                BorderStroke(if (isSelected) 2.5.dp else 1.dp, if (isSelected) c.accentOrange else c.borderSubtle),
                RoundedCornerShape(8.dp),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val img = state.bitmap
        when {
            img != null -> Image(
                bitmap = img.asImageBitmap(),
                contentDescription = photo.enhancedFileName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            state.loading -> CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = c.accentOrange,
            )
            else -> Text(
                text = "Tap to\nopen",
                color = c.textMuted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
            )
        }
        if (selectMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) c.accentOrange else Color(0x88000000))
                    .border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) Text("✓", color = Color.White, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun FullScreenSavedPhotoOverlay(
    photo: LibraryPhoto,
    isBusy: Boolean = false,
    statusError: String? = null,
    onClearError: () -> Unit = {},
    onClose: () -> Unit,
    onRotate: () -> Unit,
    onToggleRestore: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val state by rememberDecodedUriBitmap(photo.enhancedUri, maxDim = 1600, refreshKey = photo.version)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF50D0C14))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(12.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BackHeader(
                title = photo.enhancedFileName,
                subtitle = if (photo.width > 0 && photo.height > 0) "${photo.width} × ${photo.height} px • ${photo.albumName}" else photo.albumName,
                onBack = onClose,
                forceDark = true,
            )
            if (statusError != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF331D22))
                        .border(BorderStroke(1.dp, Color(0x88E04848)), RoundedCornerShape(10.dp))
                        .clickable { onClearError() }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = statusError, color = Color(0xFFFFB0B0), fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(text = "×", color = Color.White, fontSize = 16.sp, modifier = Modifier.padding(start = 8.dp))
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SopColors.FrameBg),
                contentAlignment = Alignment.Center,
            ) {
                val img = state.bitmap
                when {
                    img != null -> Image(
                        bitmap = img.asImageBitmap(),
                        contentDescription = photo.enhancedFileName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                    state.loading -> CircularProgressIndicator(color = SopColors.AccentOrange)
                    else -> Text(
                        text = "Could not decode image from MediaStore.\nTry checking the file in Pictures/.",
                        color = SopColors.TextMuted,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                    )
                }
                if (isBusy) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0x880D0C14)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), color = SopColors.AccentOrange)
                            Text("Updating saved photo…", color = Color.White, fontSize = 15.sp)
                        }
                    }
                }
            }
            // Post-save Rotate + Restore toggle (PRD §8.5)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryButton(
                    text = "Rotate 90°",
                    forceDark = true,
                    enabled = !isBusy,
                    onClick = onRotate,
                    modifier = Modifier.weight(1f),
                )
                SecondaryButton(
                    text = if (photo.restoredActive) "Restore: ON" else "Restore: OFF",
                    forceDark = true,
                    active = photo.restoredActive && photo.originalUri != null,
                    enabled = !isBusy && photo.originalUri != null,
                    onClick = onToggleRestore,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryButton(
                    text = "Delete",
                    forceDark = true,
                    enabled = !isBusy,
                    textColor = Color(0xFFFFB0B0),
                    onClick = onDelete,
                    modifier = Modifier.weight(0.9f),
                )
                PrimaryButton(
                    text = "Share photo",
                    enabled = !isBusy,
                    onClick = onShare,
                    modifier = Modifier.weight(1.2f),
                )
            }
        }
    }
}
