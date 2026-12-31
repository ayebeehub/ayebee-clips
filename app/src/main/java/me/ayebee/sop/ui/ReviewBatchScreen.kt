package me.ayebee.sop.ui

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.ayebee.sop.model.StagedPage
import me.ayebee.sop.model.StagedPhoto

/**
 * Matches locked photo-scanner-mockup.html Screen 3 ("Review scan") with top menu bar
 * and bottom capability sections.
 */
@Composable
fun ReviewBatchScreen(
    pages: List<StagedPage>,
    albums: List<String>,
    selectedAlbum: String,
    pendingJobs: Int,
    isSaving: Boolean,
    statusError: String?,
    onBack: () -> Unit,
    onOpenMenu: () -> Unit,
    menuExpanded: Boolean,
    onDismissMenu: () -> Unit,
    menuCallbacks: TopMenuCallbacks,
    onSelectOrCreateAlbum: (String) -> Unit,
    onSetAllOriginalsKept: (Boolean) -> Unit,
    onPhotoClick: (StagedPhoto) -> Unit,
    onSaveBatch: () -> Unit,
) {
    BackHandler(enabled = !isSaving) { onBack() }

    val c = SopTheme.colors
    var showAlbumDialog by remember { mutableStateOf(false) }
    val allPhotos = remember(pages) { pages.flatMap { it.photos } }
    val fallbackPages = remember(pages) { pages.count { it.usedWholePageFallback } }
    val keptOriginalsCount = remember(allPhotos) { allPhotos.count { it.keepOriginal } }
    val allReplaced = allPhotos.isNotEmpty() && keptOriginalsCount == 0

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
                title = "Review scan",
                subtitle = "${pages.size} page${if (pages.size == 1) "" else "s"}, ${allPhotos.size} photo${if (allPhotos.size == 1) "" else "s"}",
                onBack = onBack,
            )

            Text(
                text = if (fallbackPages > 0) {
                    "Restored automatically. Tap a photo to fix it ($fallbackPages page${if (fallbackPages == 1) "" else "s"} used full frame — tap Perspective to split)."
                } else {
                    "Restored automatically. Tap a photo to crop, filter, adjust perspective, or remove its original."
                },
                color = if (fallbackPages > 0) c.accentOrangeLight else c.textMuted,
                fontSize = 15.sp,
            )

            if (pendingJobs > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.surfaceCard)
                        .border(BorderStroke(1.dp, c.borderSubtle), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = c.accentOrange,
                    )
                    Text(
                        text = "Finishing $pendingJobs more page${if (pendingJobs == 1) "" else "s"} in the background…",
                        color = c.textPrimary,
                        fontSize = 15.sp,
                    )
                }
            }

            if (statusError != null) {
                Text(
                    text = statusError,
                    color = c.dangerText,
                    fontSize = 15.sp,
                )
            }

            if (allPhotos.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (pendingJobs > 0) "Processing your scan…" else "No photos in this batch yet.",
                        color = c.textMuted,
                        fontSize = 18.sp,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(allPhotos, key = { it.id }) { photo ->
                        ReviewThumbnailTile(photo = photo, onClick = { onPhotoClick(photo) })
                    }
                }
            }

            // Original-duplicate control row (lets user avoid duplicate _orig / _page photos in gallery)
            if (allPhotos.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.surfaceCard)
                        .border(BorderStroke(1.dp, c.borderSubtle), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Originals", color = c.textPrimary, fontSize = 15.sp)
                        Text(
                            text = when {
                                allReplaced -> "Replacing originals (no duplicates)"
                                keptOriginalsCount == allPhotos.size -> "Keeping ${allPhotos.size} _orig + ${pages.size} _page"
                                else -> "Keeping $keptOriginalsCount of ${allPhotos.size} originals"
                            },
                            color = c.textMuted,
                            fontSize = 13.sp,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Keep",
                            color = if (!allReplaced) Color.White else c.textPrimary,
                            fontSize = 14.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (!allReplaced) c.accentOrange else c.chipBg)
                                .clickable(enabled = !isSaving) { onSetAllOriginalsKept(true) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                        Text(
                            text = "Replace",
                            color = if (allReplaced) Color.White else c.textPrimary,
                            fontSize = 14.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (allReplaced) c.accentOrange else c.chipBg)
                                .clickable(enabled = !isSaving) { onSetAllOriginalsKept(false) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            // Album picker row (.field) matching mockup Screen 3
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surfaceCard)
                    .border(BorderStroke(1.dp, c.borderSubtle), RoundedCornerShape(16.dp))
                    .clickable(enabled = !isSaving) { showAlbumDialog = true }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "Save to album", color = c.textMuted, fontSize = 16.sp)
                Text(
                    text = "$selectedAlbum  ▾",
                    color = c.textPrimary,
                    fontSize = 18.sp,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryButton(
                    text = "Scan more",
                    onClick = onBack,
                    enabled = !isSaving,
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    text = if (isSaving) {
                        "Saving…"
                    } else {
                        "Save ${allPhotos.size} photo${if (allPhotos.size == 1) "" else "s"}"
                    },
                    onClick = onSaveBatch,
                    enabled = allPhotos.isNotEmpty() && !isSaving && pendingJobs == 0,
                    modifier = Modifier.weight(1.3f),
                )
            }
        }
    }

    if (showAlbumDialog) {
        AlbumPickerDialog(
            albums = albums,
            selectedAlbum = selectedAlbum,
            onDismiss = { showAlbumDialog = false },
            onConfirm = { name ->
                onSelectOrCreateAlbum(name)
                showAlbumDialog = false
            },
        )
    }
}

@Composable
private fun ReviewThumbnailTile(photo: StagedPhoto, onClick: () -> Unit) {
    val bmp by rememberDecodedBitmap(
        path = photo.displayPath(),
        maxDim = 320,
        rotationDeg = photo.rotationDeg,
        refreshKey = photo.version,
    )
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(SopTheme.colors.frameBg)
            .clickable(onClick = onClick),
    ) {
        val image = bmp
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = "Scanned photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        val filter = photo.activeFilter
        if (filter != me.ayebee.sop.model.PhotoFilter.AUTO_RESTORE) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .background(Color(0xBB0D0C14), RoundedCornerShape(6.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                Text(
                    text = if (filter == me.ayebee.sop.model.PhotoFilter.ORIGINAL) "Orig" else filter.label,
                    color = Color.White,
                    fontSize = 11.sp,
                )
            }
        }
        if (!photo.keepOriginal) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(Color(0xCC2C7B5F), RoundedCornerShape(6.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "No orig",
                    color = Color.White,
                    fontSize = 11.sp,
                )
            }
        }
    }
}

@Composable
private fun AlbumPickerDialog(
    albums: List<String>,
    selectedAlbum: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val c = SopTheme.colors
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.dialogBg,
        titleContentColor = c.textPrimary,
        textContentColor = c.textPrimary,
        title = { Text("Save to album", fontSize = 22.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    albums.forEach { name ->
                        val isSelected = name == selectedAlbum
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) c.accentOrange else c.surfaceMuted)
                                .clickable { onConfirm(name) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = name,
                                color = if (isSelected) Color.White else c.textPrimary,
                                fontSize = 17.sp,
                            )
                            if (isSelected) Text("✓", color = Color.White, fontSize = 17.sp)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Or create new album") },
                    singleLine = true,
                    colors = sopTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (newName.isNotBlank()) onConfirm(newName) else onDismiss() },
            ) {
                Text(
                    if (newName.isNotBlank()) "Create & select" else "Close",
                    color = c.accentOrangeLight,
                    fontSize = 17.sp,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = c.textMuted, fontSize = 17.sp)
            }
        },
    )
}
