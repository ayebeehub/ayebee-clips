package me.ayebee.sop.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import me.ayebee.sop.model.NormalizedPoint
import me.ayebee.sop.model.NormalizedQuad
import me.ayebee.sop.model.StagedPage
import java.util.UUID
import kotlin.math.hypot
import kotlin.math.min

private data class DraftQuad(
    val uid: String = UUID.randomUUID().toString(),
    val existingPhotoId: String?,
    val quad: NormalizedQuad,
)

/**
 * Interactive Corners & Perspective view (PRD §8.3 S2).
 *
 * Bugfix (v0.3.0-md):
 *  - Uses stable [DraftQuad.uid] instead of list index.
 *  - Locks `(dragUid, dragCorner)` synchronously inside `onDragStart` (never reads stale Compose state).
 *  - Only corners of the currently selected quad can be dragged; tap inside another print to switch.
 *  - Uses delta dragging + [NormalizedQuad.isConvexAndNonDegenerate] so lines can never twist or jump
 *    across adjacent photos.
 */
@Composable
fun CornersScreen(
    page: StagedPage,
    initialPhotoId: String?,
    onBack: () -> Unit,
    onApply: suspend (List<Pair<String?, NormalizedQuad>>) -> Result<Unit>,
) {
    val scope = rememberCoroutineScope()
    var isApplying by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = !isApplying) { onBack() }

    val pageBmp by rememberDecodedBitmap(page.mergedPagePath, maxDim = 1600)
    val drafts = remember(page.id) {
        mutableStateListOf<DraftQuad>().apply {
            page.photos.forEach { add(DraftQuad(existingPhotoId = it.id, quad = it.quad)) }
        }
    }
    var selectedUid by remember(page.id, initialPhotoId) {
        val found = drafts.firstOrNull { it.existingPhotoId == initialPhotoId }?.uid
            ?: drafts.firstOrNull()?.uid
        mutableStateOf(found)
    }

    val latestSelectedUid by rememberUpdatedState(selectedUid)
    val hitRadiusPx = with(LocalDensity.current) { 38.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SopColors.CameraBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BackHeader(
                title = "Edit corners & perspective",
                subtitle = "${drafts.size} print${if (drafts.size == 1) "" else "s"} — tap a print to select, drag orange dots",
                onBack = { if (!isApplying) onBack() },
                forceDark = true,
            )

            if (errorMsg != null) {
                Text(text = errorMsg!!, color = SopColors.AccentOrangeLight, fontSize = 14.sp)
            }

            // Full page image with strictly isolated interactive quad overlays
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SopColors.FrameBg),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = pageBmp
                if (bmp == null) {
                    CircularProgressIndicator(color = SopColors.AccentOrange)
                } else {
                    val viewW = constraints.maxWidth.toFloat()
                    val viewH = constraints.maxHeight.toFloat()
                    val scale = if (bmp.width > 0 && bmp.height > 0 && viewW > 0f && viewH > 0f) {
                        min(viewW / bmp.width.toFloat(), viewH / bmp.height.toFloat())
                    } else {
                        1f
                    }
                    val dispW = (bmp.width * scale).coerceAtLeast(1f)
                    val dispH = (bmp.height * scale).coerceAtLeast(1f)
                    val offX = (viewW - dispW) * 0.5f
                    val offY = (viewH - dispH) * 0.5f

                    fun toScreen(pt: NormalizedPoint): Offset =
                        Offset(offX + pt.x * dispW, offY + pt.y * dispH)

                    fun fromScreen(pos: Offset): NormalizedPoint =
                        NormalizedPoint(
                            x = ((pos.x - offX) / dispW).coerceIn(0f, 1f),
                            y = ((pos.y - offY) / dispH).coerceIn(0f, 1f),
                        )

                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Album page source",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(dispW, dispH, offX, offY, hitRadiusPx) {
                                detectTapGestures { tap ->
                                    val tapNorm = fromScreen(tap)
                                    // Prefer exact polygon containment (ray-cast) so tapping inside a print selects it reliably
                                    val containing = drafts.filter { it.quad.containsPoint(tapNorm) }
                                    val target = if (containing.isNotEmpty()) {
                                        containing.minByOrNull { dq ->
                                            val pts = dq.quad.toList()
                                            val cx = pts.map { it.x }.average().toFloat()
                                            val cy = pts.map { it.y }.average().toFloat()
                                            hypot(cx - tapNorm.x, cy - tapNorm.y)
                                        }
                                    } else {
                                        drafts.minByOrNull { dq ->
                                            val pts = dq.quad.toList().map { toScreen(it) }
                                            val cx = pts.map { it.x }.average().toFloat()
                                            val cy = pts.map { it.y }.average().toFloat()
                                            hypot(cx - tap.x, cy - tap.y)
                                        }
                                    }
                                    if (target != null) {
                                        selectedUid = target.uid
                                    }
                                }
                            }
                            .pointerInput(dispW, dispH, offX, offY, hitRadiusPx) {
                                // Local drag state locked synchronously inside onDragStart — prevents cross-quad jumps!
                                var activeDragUid: String? = null
                                var activeDragCorner = -1
                                var dragStartPointer = Offset.Zero
                                var dragStartCorner = NormalizedPoint(0f, 0f)

                                detectDragGestures(
                                    onDragStart = { start ->
                                        val selUid = latestSelectedUid
                                        val current = drafts.firstOrNull { it.uid == selUid }
                                        if (current != null) {
                                            val pts = current.quad.toList().map { toScreen(it) }
                                            val nearest = pts.indices.minByOrNull {
                                                hypot(pts[it].x - start.x, pts[it].y - start.y)
                                            }
                                            if (nearest != null) {
                                                val dist = hypot(pts[nearest].x - start.x, pts[nearest].y - start.y)
                                                if (dist <= hitRadiusPx) {
                                                    activeDragUid = current.uid
                                                    activeDragCorner = nearest
                                                    dragStartPointer = start
                                                    dragStartCorner = current.quad.toList()[nearest]
                                                    return@detectDragGestures
                                                }
                                            }
                                        }
                                        activeDragUid = null
                                        activeDragCorner = -1
                                    },
                                    onDragEnd = {
                                        activeDragUid = null
                                        activeDragCorner = -1
                                    },
                                    onDragCancel = {
                                        activeDragUid = null
                                        activeDragCorner = -1
                                    },
                                    onDrag = { change, _ ->
                                        val uid = activeDragUid ?: return@detectDragGestures
                                        val cIdx = activeDragCorner
                                        if (cIdx !in 0..3) return@detectDragGestures
                                        val idx = drafts.indexOfFirst { it.uid == uid }
                                        if (idx < 0) return@detectDragGestures

                                        change.consume()
                                        val dxNorm = (change.position.x - dragStartPointer.x) / dispW
                                        val dyNorm = (change.position.y - dragStartPointer.y) / dispH
                                        val updatedPt = NormalizedPoint(
                                            x = dragStartCorner.x + dxNorm,
                                            y = dragStartCorner.y + dyNorm,
                                        ).clamped()

                                        val existing = drafts[idx]
                                        val candidateQuad = existing.quad.withCorner(cIdx, updatedPt)
                                        // Guard against twisted / self-intersecting / collapsed quads
                                        if (candidateQuad.isConvexAndNonDegenerate()) {
                                            drafts[idx] = existing.copy(quad = candidateQuad)
                                        }
                                    },
                                )
                            },
                    ) {
                        val selUid = selectedUid
                        // Draw unselected quads first, then selected quad on top
                        val ordered = drafts.filter { it.uid != selUid } +
                            drafts.filter { it.uid == selUid }

                        for (dq in ordered) {
                            val isSelected = dq.uid == selUid
                            val pts = dq.quad.toList().map { toScreen(it) }
                            val path = Path().apply {
                                moveTo(pts[0].x, pts[0].y)
                                lineTo(pts[1].x, pts[1].y)
                                lineTo(pts[2].x, pts[2].y)
                                lineTo(pts[3].x, pts[3].y)
                                close()
                            }
                            drawPath(
                                path = path,
                                color = if (isSelected) Color(0x2AE4572E) else Color(0x10FFFFFF),
                            )
                            drawPath(
                                path = path,
                                color = if (isSelected) SopColors.AccentOrange else Color(0xAAFFFFFF),
                                style = Stroke(width = if (isSelected) 5.5f else 2.5f),
                            )

                            if (isSelected) {
                                pts.forEach { corner ->
                                    drawCircle(
                                        color = SopColors.AccentOrange,
                                        radius = 22f,
                                        center = corner,
                                    )
                                    drawCircle(
                                        color = Color.White,
                                        radius = 22f,
                                        center = corner,
                                        style = Stroke(width = 4f),
                                    )
                                }
                            } else {
                                // Subtle non-draggable corner dots on unselected prints so user clearly sees which quad is active
                                pts.forEach { corner ->
                                    drawCircle(
                                        color = Color(0x88FFFFFF),
                                        radius = 7f,
                                        center = corner,
                                    )
                                }
                            }
                        }
                    }
                }

                if (isApplying) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xAA0D0C14)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp), color = SopColors.AccentOrange)
                            Text("Re-cropping & straightening…", color = SopColors.TextPrimary, fontSize = 16.sp)
                        }
                    }
                }
            }

            // Bottom toolbar: Add | Delete | Apply
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryButton(
                    text = "+ Add print",
                    enabled = !isApplying,
                    forceDark = true,
                    onClick = {
                        val shift = ((drafts.size % 4) - 1.5f) * 0.04f
                        val base = NormalizedQuad.centeredDefault()
                        val shifted = NormalizedQuad(
                            topLeft = NormalizedPoint(base.topLeft.x + shift, base.topLeft.y + shift).clamped(),
                            topRight = NormalizedPoint(base.topRight.x + shift, base.topRight.y + shift).clamped(),
                            bottomRight = NormalizedPoint(base.bottomRight.x + shift, base.bottomRight.y + shift).clamped(),
                            bottomLeft = NormalizedPoint(base.bottomLeft.x + shift, base.bottomLeft.y + shift).clamped(),
                        )
                        val added = DraftQuad(existingPhotoId = null, quad = shifted)
                        drafts.add(added)
                        selectedUid = added.uid
                        errorMsg = null
                    },
                    modifier = Modifier.weight(1f),
                )
                SecondaryButton(
                    text = "Delete",
                    enabled = !isApplying && drafts.size > 1 && selectedUid != null,
                    forceDark = true,
                    textColor = Color(0xFFFFB0B0),
                    onClick = {
                        val idx = drafts.indexOfFirst { it.uid == selectedUid }
                        if (idx >= 0) {
                            drafts.removeAt(idx)
                            selectedUid = drafts.getOrNull(idx.coerceAtMost(drafts.lastIndex))?.uid
                            errorMsg = null
                        }
                    },
                    modifier = Modifier.weight(0.8f),
                )
                PrimaryButton(
                    text = "Apply",
                    enabled = !isApplying && drafts.isNotEmpty(),
                    onClick = {
                        isApplying = true
                        errorMsg = null
                        scope.launch {
                            val res = onApply(drafts.map { it.existingPhotoId to it.quad })
                            isApplying = false
                            res.fold(
                                onSuccess = { onBack() },
                                onFailure = { errorMsg = it.message ?: "Could not apply corner edits." },
                            )
                        }
                    },
                    modifier = Modifier.weight(0.9f),
                )
            }
        }
    }
}
