package me.ayebee.sop.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import me.ayebee.sop.model.NormalizedCropRect
import me.ayebee.sop.model.PhotoFilter
import me.ayebee.sop.model.StagedPhoto
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private enum class CropAspect(val label: String, val ratio: Float?) {
    FREE("Free", null),
    ORIG("Orig", -1f),
    R_3_2("3:2", 1.5f),
    R_4_3("4:3", 4f / 3f),
    R_1_1("1:1", 1f),
}

/**
 * Individual photo review & editing screen:
 *  - Live Before/After comparison slider
 *  - Inline interactive Crop editor (Free / Orig / 3:2 / 4:3 / 1:1)
 *  - Perspective correction (launches 4-corner warp view focused on this photo)
 *  - Original + 8 deterministic preset photo filters with live thumbnail strip
 *  - Rotate 90°, Restore toggle, Delete
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FixPhotoScreen(
    photo: StagedPhoto,
    photoIndex: Int, // 1-based
    totalCount: Int,
    onBack: () -> Unit,
    onOpenMenu: () -> Unit,
    menuExpanded: Boolean,
    onDismissMenu: () -> Unit,
    menuCallbacks: TopMenuCallbacks,
    onRotate: () -> Unit,
    onOpenCorners: () -> Unit,
    onSelectFilter: (PhotoFilter) -> Unit,
    onApplyCrop: suspend (NormalizedCropRect) -> Result<Unit>,
    onSetKeepOriginal: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val c = SopTheme.colors
    val scope = rememberCoroutineScope()

    val sliderState = remember(photo.id) { SliderState(value = 0.5f) }
    val splitFrac = sliderState.value
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var cropMode by remember(photo.id) { mutableStateOf(false) }
    var showFilters by remember(photo.id) { mutableStateOf(false) }
    var draftCrop by remember(photo.id, photo.cropRect, photo.rotationDeg) {
        mutableStateOf(photo.cropRect.toDisplaySpace(photo.rotationDeg))
    }
    var isApplyingCrop by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = !isApplyingCrop) {
        if (cropMode) {
            cropMode = false
            draftCrop = photo.cropRect.toDisplaySpace(photo.rotationDeg)
        } else {
            onBack()
        }
    }

    val origBmp by rememberDecodedBitmap(photo.origPath, maxDim = 1400, rotationDeg = photo.rotationDeg)
    val enhBmp by rememberDecodedBitmap(
        path = photo.enhancedPath,
        maxDim = 1400,
        rotationDeg = photo.rotationDeg,
        refreshKey = photo.version,
    )
    val filterThumbBmp by rememberDecodedBitmap(photo.origPath, maxDim = 200, rotationDeg = photo.rotationDeg)

    val activeFilter = photo.activeFilter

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
                title = if (cropMode) "Crop photo" else "Photo $photoIndex of $totalCount",
                subtitle = "${photo.displayWidth()} × ${photo.displayHeight()} px  •  ${activeFilter.label}${if (!photo.cropRect.isFullFrame()) "  •  Cropped" else ""}",
                onBack = {
                    if (cropMode) {
                        cropMode = false
                        draftCrop = photo.cropRect.toDisplaySpace(photo.rotationDeg)
                    } else {
                        onBack()
                    }
                },
                trailing = {
                    TextButton(
                        onClick = {
                            if (cropMode) {
                                cropMode = false
                                draftCrop = photo.cropRect.toDisplaySpace(photo.rotationDeg)
                            } else {
                                onBack()
                            }
                        },
                    ) {
                        Text(if (cropMode) "Cancel" else "Done", color = c.accentOrangeLight, fontSize = 18.sp)
                    }
                },
            )

            if (errorMsg != null) {
                Text(errorMsg!!, color = c.dangerText, fontSize = 14.sp)
            }

            // Hero preview / interactive crop canvas
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SopColors.CameraBg),
                contentAlignment = Alignment.Center,
            ) {
                if (cropMode) {
                    val cropSrc = origBmp
                    if (cropSrc != null) {
                        InlineCropEditor(
                            bitmap = cropSrc,
                            crop = draftCrop,
                            onCropChange = { draftCrop = it },
                        )
                    } else {
                        CircularProgressIndicator(color = SopColors.AccentOrange)
                    }
                } else {
                    val baseAfter = if (activeFilter != PhotoFilter.ORIGINAL || !photo.cropRect.isFullFrame()) enhBmp else origBmp
                    val baseBefore = origBmp
                    val showCompare = activeFilter != PhotoFilter.ORIGINAL && photo.cropRect.isFullFrame()

                    if (baseAfter != null) {
                        Image(
                            bitmap = baseAfter.asImageBitmap(),
                            contentDescription = "Edited photo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (showCompare && baseBefore != null) {
                        Image(
                            bitmap = baseBefore.asImageBitmap(),
                            contentDescription = "Original before filter",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .drawWithContent {
                                    clipRect(right = size.width * splitFrac) {
                                        this@drawWithContent.drawContent()
                                    }
                                },
                        )
                        val dividerX = constraints.maxWidth * splitFrac
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .offset { IntOffset(dividerX.roundToInt(), 0) }
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(Color.White),
                        )
                    }

                    if (showCompare) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xAA0D0C14))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text("Before", color = Color.White, fontSize = 13.sp)
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xAA0D0C14))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(activeFilter.label, color = SopColors.AccentOrangeLight, fontSize = 13.sp)
                        }
                    }
                }

                if (isApplyingCrop) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xAA0D0C14)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(30.dp), color = SopColors.AccentOrange)
                            Text("Applying crop…", color = Color.White, fontSize = 16.sp)
                        }
                    }
                }
            }

            if (cropMode) {
                // Aspect ratio quick presets
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CropAspect.entries.forEach { aspect ->
                        val bmp = origBmp
                        Text(
                            text = aspect.label,
                            color = c.textPrimary,
                            fontSize = 15.sp,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.chipBg)
                                .border(BorderStroke(1.dp, c.borderSubtle), RoundedCornerShape(10.dp))
                                .clickable(enabled = bmp != null) {
                                    if (bmp != null) {
                                        draftCrop = applyAspectPreset(bmp.width, bmp.height, aspect)
                                    }
                                }
                                .padding(vertical = 8.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SecondaryButton(
                        text = "Reset",
                        enabled = !isApplyingCrop,
                        onClick = { draftCrop = NormalizedCropRect() },
                        modifier = Modifier.weight(0.8f),
                    )
                    PrimaryButton(
                        text = "Apply crop",
                        enabled = !isApplyingCrop,
                        onClick = {
                            isApplyingCrop = true
                            errorMsg = null
                            val unrotatedCrop = draftCrop.clamped().fromDisplaySpace(photo.rotationDeg)
                            scope.launch {
                                val res = onApplyCrop(unrotatedCrop)
                                isApplyingCrop = false
                                res.fold(
                                    onSuccess = { cropMode = false },
                                    onFailure = { errorMsg = it.message ?: "Crop failed." },
                                )
                            }
                        },
                        modifier = Modifier.weight(1.3f),
                    )
                }
            } else {
                // Before & after slider (modern Slider overload — no deprecated warning)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.surfaceCard)
                        .border(BorderStroke(1.dp, c.borderSubtle), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Before & after",
                        color = c.textMuted,
                        fontSize = 15.sp,
                    )
                    Slider(
                        state = sliderState,
                        onValueChange = { sliderState.value = it },
                        enabled = activeFilter != PhotoFilter.ORIGINAL && photo.cropRect.isFullFrame(),
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = c.accentOrangeLight,
                            activeTrackColor = c.accentOrangeLight,
                            inactiveTrackColor = c.divider,
                        ),
                    )
                }

                // Optional expandable 8-filter preset strip (+ Original)
                if (showFilters) {
                    val thumb = filterThumbBmp
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.surfaceCard)
                            .border(BorderStroke(1.dp, c.borderSubtle), RoundedCornerShape(14.dp))
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(PhotoFilter.entries, key = { it.id }) { filter ->
                            val isSelected = filter == activeFilter
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(60.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) c.accentOrange.copy(alpha = 0.22f) else Color.Transparent)
                                    .border(
                                        BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) c.accentOrange else c.borderSubtle),
                                        RoundedCornerShape(10.dp),
                                    )
                                    .clickable { onSelectFilter(filter) }
                                    .padding(4.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(SopColors.CameraBg),
                                ) {
                                    if (thumb != null) {
                                        Image(
                                            bitmap = thumb.asImageBitmap(),
                                            contentDescription = filter.label,
                                            contentScale = ContentScale.Crop,
                                            colorFilter = previewColorFilter(filter),
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = filter.label,
                                    color = if (isSelected) c.accentOrangeLight else c.textPrimary,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                // 2x3 action toolbar: Crop | Perspective | Filters / Rotate 90° | Restore | Delete
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SecondaryButton(
                            text = "Crop",
                            active = !photo.cropRect.isFullFrame(),
                            onClick = {
                                draftCrop = photo.cropRect.toDisplaySpace(photo.rotationDeg)
                                showFilters = false
                                cropMode = true
                            },
                            modifier = Modifier.weight(1f),
                        )
                        SecondaryButton(
                            text = "Perspective",
                            onClick = onOpenCorners,
                            modifier = Modifier.weight(1f),
                        )
                        SecondaryButton(
                            text = if (showFilters) "Filters ▾" else "Filters (8)",
                            active = showFilters,
                            onClick = { showFilters = !showFilters },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SecondaryButton(
                            text = "Rotate 90°",
                            onClick = onRotate,
                            modifier = Modifier.weight(1f),
                        )
                        SecondaryButton(
                            text = if (activeFilter != PhotoFilter.ORIGINAL) "Auto: ON" else "Restore",
                            active = activeFilter == PhotoFilter.AUTO_RESTORE,
                            onClick = {
                                onSelectFilter(
                                    if (activeFilter == PhotoFilter.ORIGINAL) PhotoFilter.AUTO_RESTORE
                                    else PhotoFilter.ORIGINAL
                                )
                            },
                            modifier = Modifier.weight(1f),
                        )
                        SecondaryButton(
                            text = "Delete",
                            onClick = { showDeleteConfirm = true },
                            textColor = c.dangerText,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    // Per-photo Original copy control (prevents _orig duplicates in gallery)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.surfaceCard)
                            .border(BorderStroke(1.dp, c.borderSubtle), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Original copy", color = c.textPrimary, fontSize = 15.sp)
                            Text(
                                text = if (photo.keepOriginal) "Saves both edited & _orig" else "Edited only (no duplicate)",
                                color = c.textMuted,
                                fontSize = 13.sp,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Keep",
                                color = if (photo.keepOriginal) Color.White else c.textPrimary,
                                fontSize = 14.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (photo.keepOriginal) c.accentOrange else c.chipBg)
                                    .clickable { onSetKeepOriginal(true) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                            Text(
                                text = "Replace orig",
                                color = if (!photo.keepOriginal) Color.White else c.textPrimary,
                                fontSize = 14.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (!photo.keepOriginal) c.accentOrange else c.chipBg)
                                    .clickable { onSetKeepOriginal(false) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = c.dialogBg,
            titleContentColor = c.textPrimary,
            textContentColor = c.textMuted,
            title = { Text("Remove this photo?", fontSize = 21.sp) },
            text = { Text("Photo $photoIndex will be removed from this unsaved batch.", fontSize = 16.sp) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                ) {
                    Text("Delete", color = c.danger, fontSize = 17.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = c.textMuted, fontSize = 17.sp)
                }
            },
        )
    }
}

@Composable
private fun InlineCropEditor(
    bitmap: android.graphics.Bitmap,
    crop: NormalizedCropRect,
    onCropChange: (NormalizedCropRect) -> Unit,
) {
    val handleRadiusPx = with(LocalDensity.current) { 34.dp.toPx() }
    val latestCrop by androidx.compose.runtime.rememberUpdatedState(crop)
    val latestOnChange by androidx.compose.runtime.rememberUpdatedState(onCropChange)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val viewW = constraints.maxWidth.toFloat()
        val viewH = constraints.maxHeight.toFloat()
        val scale = min(viewW / bitmap.width.toFloat(), viewH / bitmap.height.toFloat())
        val dispW = bitmap.width * scale
        val dispH = bitmap.height * scale
        val offX = (viewW - dispW) * 0.5f
        val offY = (viewH - dispH) * 0.5f

        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Crop source photo",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(dispW, dispH, offX, offY) {
                    // 0=TL, 1=TR, 2=BR, 3=BL, 4=move-body
                    var activeHandle = -1
                    var startCrop = NormalizedCropRect()
                    var startPos = Offset.Zero

                    detectDragGestures(
                        onDragStart = { start ->
                            val cur = latestCrop
                            startCrop = cur
                            startPos = start
                            val l = offX + cur.left * dispW
                            val t = offY + cur.top * dispH
                            val r = offX + cur.right * dispW
                            val b = offY + cur.bottom * dispH
                            val corners = listOf(Offset(l, t), Offset(r, t), Offset(r, b), Offset(l, b))
                            val nearest = corners.indices.minByOrNull { hypot(corners[it].x - start.x, corners[it].y - start.y) }
                            val dist = nearest?.let { hypot(corners[it].x - start.x, corners[it].y - start.y) } ?: Float.MAX_VALUE
                            activeHandle = when {
                                dist <= handleRadiusPx -> nearest ?: -1
                                start.x in l..r && start.y in t..b -> 4
                                else -> -1
                            }
                        },
                        onDragEnd = { activeHandle = -1 },
                        onDragCancel = { activeHandle = -1 },
                        onDrag = { change, _ ->
                            if (activeHandle < 0) return@detectDragGestures
                            change.consume()
                            val dx = (change.position.x - startPos.x) / dispW
                            val dy = (change.position.y - startPos.y) / dispH
                            val minSpan = 0.14f
                            val next = when (activeHandle) {
                                0 -> startCrop.copy(
                                    left = (startCrop.left + dx).coerceIn(0f, startCrop.right - minSpan),
                                    top = (startCrop.top + dy).coerceIn(0f, startCrop.bottom - minSpan),
                                )
                                1 -> startCrop.copy(
                                    right = (startCrop.right + dx).coerceIn(startCrop.left + minSpan, 1f),
                                    top = (startCrop.top + dy).coerceIn(0f, startCrop.bottom - minSpan),
                                )
                                2 -> startCrop.copy(
                                    right = (startCrop.right + dx).coerceIn(startCrop.left + minSpan, 1f),
                                    bottom = (startCrop.bottom + dy).coerceIn(startCrop.top + minSpan, 1f),
                                )
                                3 -> startCrop.copy(
                                    left = (startCrop.left + dx).coerceIn(0f, startCrop.right - minSpan),
                                    bottom = (startCrop.bottom + dy).coerceIn(startCrop.top + minSpan, 1f),
                                )
                                4 -> {
                                    val wFrac = startCrop.widthFrac()
                                    val hFrac = startCrop.heightFrac()
                                    val nl = (startCrop.left + dx).coerceIn(0f, 1f - wFrac)
                                    val nt = (startCrop.top + dy).coerceIn(0f, 1f - hFrac)
                                    NormalizedCropRect(nl, nt, nl + wFrac, nt + hFrac)
                                }
                                else -> startCrop
                            }
                            latestOnChange(next)
                        },
                    )
                },
        ) {
            val l = offX + crop.left * dispW
            val t = offY + crop.top * dispH
            val r = offX + crop.right * dispW
            val b = offY + crop.bottom * dispH

            // Dim outside crop area
            val shade = Color(0x99000000)
            drawRect(shade, Offset(offX, offY), Size(dispW, t - offY))
            drawRect(shade, Offset(offX, b), Size(dispW, (offY + dispH) - b))
            drawRect(shade, Offset(offX, t), Size(l - offX, b - t))
            drawRect(shade, Offset(r, t), Size((offX + dispW) - r, b - t))

            // Rule-of-thirds grid lines
            val w = r - l
            val h = b - t
            drawLine(Color(0x66FFFFFF), Offset(l + w / 3f, t), Offset(l + w / 3f, b), 1.5f)
            drawLine(Color(0x66FFFFFF), Offset(l + w * 2f / 3f, t), Offset(l + w * 2f / 3f, b), 1.5f)
            drawLine(Color(0x66FFFFFF), Offset(l, t + h / 3f), Offset(r, t + h / 3f), 1.5f)
            drawLine(Color(0x66FFFFFF), Offset(l, t + h * 2f / 3f), Offset(r, t + h * 2f / 3f), 1.5f)

            drawRect(SopColors.AccentOrange, Offset(l, t), Size(w, h), style = Stroke(width = 4f))

            listOf(Offset(l, t), Offset(r, t), Offset(r, b), Offset(l, b)).forEach { pt ->
                drawCircle(SopColors.AccentOrange, radius = 18f, center = pt)
                drawCircle(Color.White, radius = 18f, center = pt, style = Stroke(width = 3.5f))
            }
        }
    }
}

private fun applyAspectPreset(imgW: Int, imgH: Int, aspect: CropAspect): NormalizedCropRect {
    if (aspect == CropAspect.FREE || aspect == CropAspect.ORIG) return NormalizedCropRect()
    val target = aspect.ratio ?: return NormalizedCropRect()
    val imgRatio = imgW.toFloat() / imgH.coerceAtLeast(1).toFloat()
    return if (imgRatio > target) {
        val wFrac = (target / imgRatio).coerceIn(0.2f, 1f)
        val pad = (1f - wFrac) * 0.5f
        NormalizedCropRect(pad, 0f, 1f - pad, 1f)
    } else {
        val hFrac = (imgRatio / target).coerceIn(0.2f, 1f)
        val pad = (1f - hFrac) * 0.5f
        NormalizedCropRect(0f, pad, 1f, 1f - pad)
    }
}

/**
 * Lightweight ColorMatrix previews for the 8 filter thumbnails (+ Original).
 * Final saved JPEGs are always rendered deterministically by OpenCV in [me.ayebee.sop.pipeline.PhotoFilters].
 */
private fun previewColorFilter(filter: PhotoFilter): ColorFilter? {
    return when (filter) {
        PhotoFilter.ORIGINAL -> null
        PhotoFilter.AUTO_RESTORE -> ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    1.08f, 0f, 0f, 0f, 4f,
                    0f, 1.08f, 0f, 0f, 4f,
                    0f, 0f, 1.08f, 0f, 4f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
        PhotoFilter.WARM -> ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    1.10f, 0f, 0f, 0f, 8f,
                    0f, 1.02f, 0f, 0f, 2f,
                    0f, 0f, 0.88f, 0f, -4f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
        PhotoFilter.COOL -> ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    0.88f, 0f, 0f, 0f, -4f,
                    0f, 1.02f, 0f, 0f, 2f,
                    0f, 0f, 1.12f, 0f, 8f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
        PhotoFilter.VIVID -> ColorFilter.colorMatrix(
            ColorMatrix().apply { setToSaturation(1.42f) }
        )
        PhotoFilter.CRISP -> ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    1.22f, 0f, 0f, 0f, -18f,
                    0f, 1.22f, 0f, 0f, -18f,
                    0f, 0f, 1.22f, 0f, -18f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
        PhotoFilter.SOFT_FADE -> ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    0.82f, 0f, 0f, 0f, 26f,
                    0f, 0.82f, 0f, 0f, 26f,
                    0f, 0f, 0.82f, 0f, 26f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
        PhotoFilter.BW -> ColorFilter.colorMatrix(
            ColorMatrix().apply { setToSaturation(0f) }
        )
        PhotoFilter.SEPIA -> ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    0.393f, 0.769f, 0.189f, 0f, 0f,
                    0.349f, 0.686f, 0.168f, 0f, 0f,
                    0.272f, 0.534f, 0.131f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
    }
}
