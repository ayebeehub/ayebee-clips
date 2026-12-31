package me.ayebee.sop.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.ayebee.sop.model.SavedBatchSummary
import me.ayebee.sop.model.SavedPhotoSummary

/**
 * Confirmation screen after saving a batch to MediaStore.
 * Includes explicit top-left ← Return/Back button + Android BackHandler per user feedback.
 */
@Composable
fun SavedScreen(
    summary: SavedBatchSummary,
    onOpenMenu: () -> Unit,
    menuExpanded: Boolean,
    onDismissMenu: () -> Unit,
    menuCallbacks: TopMenuCallbacks,
    onReturnToScanner: () -> Unit,
) {
    BackHandler { onReturnToScanner() }
    val c = SopTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.screenGradient)
            .statusBarsPadding()
            .navigationBarsPadding()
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
            title = "Saved ${summary.photoCount} photo${if (summary.photoCount == 1) "" else "s"}",
            subtitle = "Album: ${summary.albumName}  •  ${summary.pageCount} page${if (summary.pageCount == 1) "" else "s"}",
            onBack = onReturnToScanner,
        )

        // Diagnostic card for PRD §12 measurements on the OnePlus 15
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.surfaceCard)
                .border(BorderStroke(1.dp, c.borderSubtle), RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = "Source resolution: ${summary.sourceResolutions.joinToString(", ")}",
                color = c.textPrimary,
                fontSize = 16.sp,
            )
            Text(
                text = "Processing time: %.2f s total".format(summary.totalProcessingMs / 1000.0),
                color = c.textMuted,
                fontSize = 15.sp,
            )
            val usbFolders = when {
                summary.savedOriginalsCount == 0 && summary.savedPagesCount == 0 ->
                    "USB: ${summary.storageRoot}/enhanced/${summary.albumName}"
                summary.savedPagesCount == 0 ->
                    "USB: ${summary.storageRoot}/enhanced|originals/${summary.albumName}"
                else ->
                    "USB: ${summary.storageRoot}/enhanced|originals|originals/pages/${summary.albumName}"
            }
            Text(
                text = usbFolders,
                color = c.textMuted,
                fontSize = 14.sp,
            )
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(summary.photos, key = { it.enhancedFileName }) { photo ->
                SavedTile(photo = photo)
            }
        }

        val footerNote = if (summary.savedOriginalsCount == 0) {
            "Saved edited copies only — originals replaced (no duplicates, no GPS data)."
        } else {
            "Saved ${summary.photoCount} edited + ${summary.savedOriginalsCount} _orig + ${summary.savedPagesCount} _page copies (no GPS data)."
        }
        Text(
            text = footerNote,
            color = c.textMuted,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PrimaryButton(
                text = "Return to scanner",
                onClick = onReturnToScanner,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SavedTile(photo: SavedPhotoSummary) {
    val c = SopTheme.colors
    val bmp by rememberDecodedBitmap(photo.previewPath, maxDim = 360)
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(c.surfaceCard)
            .border(BorderStroke(1.dp, c.borderSubtle), RoundedCornerShape(10.dp))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val img = bmp
        if (img != null) {
            Image(
                bitmap = img.asImageBitmap(),
                contentDescription = photo.enhancedFileName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(SopColors.CameraBg),
            )
        }
        Text(
            text = "${photo.width} × ${photo.height} px",
            color = c.textPrimary,
            fontSize = 15.sp,
        )
        Text(
            text = photo.enhancedFileName,
            color = c.textMuted,
            fontSize = 13.sp,
            lineHeight = 15.sp,
        )
    }
}
