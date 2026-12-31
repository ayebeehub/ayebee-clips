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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.ayebee.sop.storage.LibraryPhoto

/**
 * Zero-duplicate Albums home screen (PRD §8.5 A4 / mockup Screen 1).
 * Renders album cover thumbnails straight from MediaStore content:// URIs — no duplicate image copies.
 */
@Composable
fun AlbumsScreen(
    albums: List<String>,
    selectedAlbum: String,
    libraryPhotos: List<LibraryPhoto>,
    storageRoot: String,
    onRefreshLibrary: () -> Unit,
    onBack: () -> Unit,
    onOpenMenu: () -> Unit,
    menuExpanded: Boolean,
    onDismissMenu: () -> Unit,
    menuCallbacks: TopMenuCallbacks,
    onCreateAlbum: (String) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onScanPhotos: () -> Unit,
) {
    BackHandler { onBack() }
    LaunchedEffect(Unit) { onRefreshLibrary() }

    val c = SopTheme.colors
    var showCreateDialog by remember { mutableStateOf(false) }

    val photosByAlbum = remember(libraryPhotos) {
        libraryPhotos.groupBy { it.albumName }
    }
    val allAlbumNames = remember(albums, photosByAlbum) {
        (albums + photosByAlbum.keys).distinct()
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            WordmarkHeader(
                onOpenMenu = onOpenMenu,
                menuExpanded = menuExpanded,
                onDismissMenu = onDismissMenu,
                menuCallbacks = menuCallbacks,
            )

            BackHeader(
                title = "My albums",
                subtitle = "${allAlbumNames.size} album${if (allAlbumNames.size == 1) "" else "s"} • ${libraryPhotos.size} saved photo${if (libraryPhotos.size == 1) "" else "s"}",
                onBack = onBack,
                trailing = {
                    SecondaryButton(
                        text = "+ Album",
                        onClick = { showCreateDialog = true },
                    )
                },
            )

            Text(
                text = "Viewing directly from $storageRoot/ — zero duplicate copies stored.",
                color = c.textMuted,
                fontSize = 14.sp,
            )

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(allAlbumNames, key = { it }) { albumName ->
                    val items = photosByAlbum[albumName].orEmpty()
                    val cover = items.firstOrNull()
                    AlbumCard(
                        albumName = albumName,
                        photoCount = items.size,
                        coverUri = cover?.enhancedUri,
                        coverVersion = cover?.version ?: 0,
                        isActive = albumName == selectedAlbum,
                        onClick = { onOpenAlbum(albumName) },
                    )
                }
            }

            PrimaryButton(
                text = "Scan photos",
                onClick = onScanPhotos,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showCreateDialog) {
        var newName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = c.dialogBg,
            titleContentColor = c.textPrimary,
            textContentColor = c.textPrimary,
            title = { Text("Create new album", fontSize = 22.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Album name") },
                        singleLine = true,
                        colors = sopTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "New scans will save to $storageRoot/enhanced/<Album>/",
                        color = c.textMuted,
                        fontSize = 14.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newName.isNotBlank()) onCreateAlbum(newName)
                        showCreateDialog = false
                    },
                ) {
                    Text("Create", color = c.accentOrangeLight, fontSize = 17.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel", color = c.textMuted, fontSize = 17.sp)
                }
            },
        )
    }
}

@Composable
private fun AlbumCard(
    albumName: String,
    photoCount: Int,
    coverUri: String?,
    coverVersion: Int,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    val c = SopTheme.colors
    val coverState by rememberDecodedUriBitmap(coverUri, maxDim = 420, refreshKey = coverVersion)

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(c.surfaceCard)
            .border(
                BorderStroke(if (isActive) 1.5.dp else 1.dp, if (isActive) c.accentOrange else c.borderSubtle),
                RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.1f)
                .clip(RoundedCornerShape(10.dp))
                .background(c.frameBg),
            contentAlignment = Alignment.Center,
        ) {
            val img = coverState.bitmap
            when {
                img != null -> Image(
                    bitmap = img.asImageBitmap(),
                    contentDescription = albumName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                coverState.loading -> androidx.compose.material3.CircularProgressIndicator(
                    color = c.accentOrange,
                    strokeWidth = 2.dp,
                )
                else -> MiniIconBadge(color = Color(0xFF2FA37D), kind = IconKind.FOLDER, sizeDp = 42)
            }
            if (isActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.accentOrange)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text("Active", color = Color.White, fontSize = 11.sp)
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = albumName, color = c.textPrimary, fontSize = 18.sp, maxLines = 1)
                Text(
                    text = "$photoCount photo${if (photoCount == 1) "" else "s"}",
                    color = c.textMuted,
                    fontSize = 14.sp,
                )
            }
            Text("›", color = c.textMuted, fontSize = 20.sp)
        }
        Spacer(modifier = Modifier.height(1.dp))
    }
}
