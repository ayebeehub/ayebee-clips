package me.ayebee.sop.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.ayebee.sop.BuildConfig
import me.ayebee.sop.R
import java.io.File
import kotlin.math.max

/**
 * Legacy constant palette retained for always-dark camera/corners overlays.
 * Non-camera screens read live theme colors from [SopTheme.colors].
 */
object SopColors {
    val CameraBg = Color(0xFF0D0C14)
    val Twilight = Color(0xFF2D3252)
    val ScreenBg = Color(0xFF1D1938)
    val SurfaceDark = Color(0xFF262A44)
    val SurfacePill = Color(0xFF2C2B28)
    val FrameBg = Color(0xFF1A1922)
    val AccentOrange = Color(0xFFE4572E)
    val AccentOrangeLight = Color(0xFFFF9A6E)
    val SageMint = Color(0xFF81B69D)
    val TextPrimary = Color(0xFFF4F2EE)
    val TextMuted = Color(0xFFC9C5BC)
    val DotDone = Color(0xFF56B870)
    val Danger = Color(0xFFE04848)
    val ScreenGradient = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF2D213F),
            Color(0xFF1D1938),
            Color(0xFF142E38),
        )
    )
}

data class TopMenuCallbacks(
    val selectedAlbum: String,
    val storageRoot: String,
    val stagedPagesCount: Int,
    val stagedPhotosCount: Int,
    val onOpenScan: () -> Unit,
    val onOpenImport: () -> Unit,
    val onOpenReview: () -> Unit,
    val onOpenAlbums: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenAbout: () -> Unit,
)

/**
 * Wordmark kept in its original bold sans-serif styling per user preference
 * (`AyeBee` #F8F0D2 + `CLIPS` #81B69D) regardless of theme or body font.
 */
@Composable
fun WordmarkTitle(
    fontSize: androidx.compose.ui.unit.TextUnit = 19.sp,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "AyeBee ",
            color = Color(0xFFF8F0D2),
            fontFamily = FontFamily.SansSerif,
            fontSize = fontSize,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.2.sp,
        )
        Text(
            text = "CLIPS",
            color = SopColors.SageMint,
            fontFamily = FontFamily.SansSerif,
            fontSize = fontSize,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.2.sp,
        )
    }
}

/**
 * Prominent AyeBee CLIPS wordmark headline bar shown on top of non-camera screens.
 * Includes the anchored top hamburger dropdown menu.
 */
@Composable
fun WordmarkHeader(
    onOpenMenu: () -> Unit,
    menuExpanded: Boolean = false,
    onDismissMenu: () -> Unit = {},
    menuCallbacks: TopMenuCallbacks? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SopColors.Twilight.copy(alpha = 0.96f))
            .border(BorderStroke(1.dp, Color(0x30FFFFFF)), RoundedCornerShape(16.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(0x26FFFFFF))
                        .clickable(onClick = onOpenMenu),
                    contentAlignment = Alignment.Center,
                ) {
                    HamburgerGlyph(color = SopColors.TextPrimary, sizeDp = 16)
                }
                if (menuCallbacks != null) {
                    TopHamburgerDropdown(
                        expanded = menuExpanded,
                        onDismiss = onDismissMenu,
                        callbacks = menuCallbacks,
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Image(
                painter = painterResource(id = R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(7.dp)),
                contentScale = ContentScale.Crop,
            )
            Spacer(modifier = Modifier.width(8.dp))
            WordmarkTitle(fontSize = 18.sp)
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0x3381B69D))
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Text(
                text = "OFFLINE",
                color = SopColors.SageMint,
                fontSize = 12.sp,
                letterSpacing = 0.8.sp,
            )
        }
    }
}

/**
 * Compact top bar for the live camera Scan screen (leaves maximum room for the viewfinder).
 */
@Composable
fun TopMenuBar(
    onOpenMenu: () -> Unit,
    menuExpanded: Boolean = false,
    onDismissMenu: () -> Unit = {},
    menuCallbacks: TopMenuCallbacks? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xCC1B1D30))
            .border(BorderStroke(1.dp, Color(0x24FFFFFF)), RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(0x24FFFFFF))
                        .clickable(onClick = onOpenMenu),
                    contentAlignment = Alignment.Center,
                ) {
                    HamburgerGlyph(color = SopColors.TextPrimary, sizeDp = 15)
                }
                if (menuCallbacks != null) {
                    TopHamburgerDropdown(
                        expanded = menuExpanded,
                        onDismiss = onDismissMenu,
                        callbacks = menuCallbacks,
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Image(
                painter = painterResource(id = R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(6.dp)),
                contentScale = ContentScale.Crop,
            )
            Spacer(modifier = Modifier.width(7.dp))
            WordmarkTitle(fontSize = 14.sp)
        }
        if (trailing != null) {
            trailing()
        } else {
            Text(
                text = "OFFLINE",
                color = SopColors.SageMint,
                fontSize = 12.sp,
                letterSpacing = 0.8.sp,
                modifier = Modifier.padding(end = 4.dp),
            )
        }
    }
}

@Composable
private fun HamburgerGlyph(color: Color, sizeDp: Int) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val stroke = 2.dp.toPx()
        val ys = listOf(0.22f, 0.50f, 0.78f)
        ys.forEach { yf ->
            drawLine(
                color = color,
                start = Offset(0f, size.height * yf),
                end = Offset(size.width, size.height * yf),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun TopHamburgerDropdown(
    expanded: Boolean,
    onDismiss: () -> Unit,
    callbacks: TopMenuCallbacks,
) {
    val c = SopTheme.colors
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier
            .width(250.dp)
            .background(c.dialogBg)
            .border(BorderStroke(1.dp, c.borderSubtle), RoundedCornerShape(12.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.ayebee_clips_logo),
                contentDescription = "AyeBee CLIPS logo",
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Crop,
            )
            Column {
                Text(
                    text = "AyeBee CLIPS",
                    color = c.textPrimary,
                    fontSize = 18.sp,
                )
                Text(
                    text = "v${BuildConfig.VERSION_NAME} • ${callbacks.storageRoot}",
                    color = c.textMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        HorizontalDivider(color = c.divider)

        DropdownMenuItem(
            text = { Text("Scan photos", color = c.textPrimary, fontSize = 17.sp) },
            onClick = { onDismiss(); callbacks.onOpenScan() },
            leadingIcon = { MiniIconBadge(color = Color(0xFFE4572E), kind = IconKind.CAMERA) },
        )
        DropdownMenuItem(
            text = { Text("Import photos", color = c.textPrimary, fontSize = 17.sp) },
            onClick = { onDismiss(); callbacks.onOpenImport() },
            leadingIcon = { MiniIconBadge(color = Color(0xFF4F8FF7), kind = IconKind.IMPORT) },
        )
        DropdownMenuItem(
            text = {
                Text(
                    text = "Review batch (${callbacks.stagedPhotosCount})",
                    color = c.textPrimary,
                    fontSize = 17.sp,
                )
            },
            onClick = { onDismiss(); callbacks.onOpenReview() },
            leadingIcon = { MiniIconBadge(color = Color(0xFF9C6ADE), kind = IconKind.GRID) },
        )
        DropdownMenuItem(
            text = { Text("Albums • ${callbacks.selectedAlbum}", color = c.textPrimary, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            onClick = { onDismiss(); callbacks.onOpenAlbums() },
            leadingIcon = { MiniIconBadge(color = Color(0xFF2FA37D), kind = IconKind.FOLDER) },
        )
        HorizontalDivider(color = c.divider)
        DropdownMenuItem(
            text = { Text("Settings", color = c.textPrimary, fontSize = 17.sp) },
            onClick = { onDismiss(); callbacks.onOpenSettings() },
            leadingIcon = { MiniIconBadge(color = Color(0xFF3E8ED0), kind = IconKind.SETTINGS) },
        )
        DropdownMenuItem(
            text = { Text("About AyeBee CLIPS", color = c.textPrimary, fontSize = 17.sp) },
            onClick = { onDismiss(); callbacks.onOpenAbout() },
            leadingIcon = { MiniIconBadge(color = Color(0xFF6B7894), kind = IconKind.INFO) },
        )
    }
}

enum class IconKind {
    CAMERA, IMPORT, GRID, FOLDER, SETTINGS, INFO, THEME, SPARKLES, SHIELD, LOCK, TRASH, RESET, IMAGE, BELL
}

/**
 * Crisp Telegram-style tinted rounded-square icon badge (zero extra icon-pack dependency bloat).
 */
@Composable
fun MiniIconBadge(
    color: Color,
    kind: IconKind,
    sizeDp: Int = 30,
) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size((sizeDp * 0.56f).dp)) {
            val w = size.width
            val h = size.height
            val sw = 1.7.dp.toPx()
            val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
            when (kind) {
                IconKind.CAMERA -> {
                    drawRoundRect(Color.White, Offset(0f, h * 0.22f), Size(w, h * 0.68f), CornerRadius(3f, 3f), style = stroke)
                    drawCircle(Color.White, w * 0.20f, Offset(w * 0.5f, h * 0.56f), style = stroke)
                }
                IconKind.IMPORT -> {
                    drawLine(Color.White, Offset(w * 0.5f, h * 0.1f), Offset(w * 0.5f, h * 0.68f), sw, StrokeCap.Round)
                    drawLine(Color.White, Offset(w * 0.26f, h * 0.45f), Offset(w * 0.5f, h * 0.70f), sw, StrokeCap.Round)
                    drawLine(Color.White, Offset(w * 0.74f, h * 0.45f), Offset(w * 0.5f, h * 0.70f), sw, StrokeCap.Round)
                    drawLine(Color.White, Offset(w * 0.15f, h * 0.86f), Offset(w * 0.85f, h * 0.86f), sw, StrokeCap.Round)
                }
                IconKind.GRID -> {
                    val s = w * 0.38f
                    drawRoundRect(Color.White, Offset(w * 0.06f, h * 0.06f), Size(s, s), CornerRadius(2f, 2f), style = stroke)
                    drawRoundRect(Color.White, Offset(w * 0.56f, h * 0.06f), Size(s, s), CornerRadius(2f, 2f), style = stroke)
                    drawRoundRect(Color.White, Offset(w * 0.06f, h * 0.56f), Size(s, s), CornerRadius(2f, 2f), style = stroke)
                    drawRoundRect(Color.White, Offset(w * 0.56f, h * 0.56f), Size(s, s), CornerRadius(2f, 2f), style = stroke)
                }
                IconKind.FOLDER -> {
                    val p = Path().apply {
                        moveTo(0f, h * 0.22f)
                        lineTo(w * 0.38f, h * 0.22f)
                        lineTo(w * 0.50f, h * 0.34f)
                        lineTo(w, h * 0.34f)
                        lineTo(w, h * 0.86f)
                        lineTo(0f, h * 0.86f)
                        close()
                    }
                    drawPath(p, Color.White, style = stroke)
                }
                IconKind.SETTINGS -> {
                    drawCircle(Color.White, w * 0.36f, Offset(w * 0.5f, h * 0.5f), style = stroke)
                    drawCircle(Color.White, w * 0.14f, Offset(w * 0.5f, h * 0.5f), style = stroke)
                }
                IconKind.INFO -> {
                    drawCircle(Color.White, w * 0.44f, Offset(w * 0.5f, h * 0.5f), style = stroke)
                    drawLine(Color.White, Offset(w * 0.5f, h * 0.46f), Offset(w * 0.5f, h * 0.74f), sw, StrokeCap.Round)
                    drawCircle(Color.White, 1.3.dp.toPx(), Offset(w * 0.5f, h * 0.29f))
                }
                IconKind.THEME -> {
                    drawCircle(Color.White, w * 0.38f, Offset(w * 0.5f, h * 0.5f), style = stroke)
                    drawArc(Color.White, 90f, 180f, true, Offset(w * 0.12f, h * 0.12f), Size(w * 0.76f, h * 0.76f))
                }
                IconKind.SPARKLES -> {
                    val p = Path().apply {
                        moveTo(w * 0.5f, h * 0.05f)
                        lineTo(w * 0.62f, h * 0.38f)
                        lineTo(w * 0.95f, h * 0.5f)
                        lineTo(w * 0.62f, h * 0.62f)
                        lineTo(w * 0.5f, h * 0.95f)
                        lineTo(w * 0.38f, h * 0.62f)
                        lineTo(w * 0.05f, h * 0.5f)
                        lineTo(w * 0.38f, h * 0.38f)
                        close()
                    }
                    drawPath(p, Color.White)
                }
                IconKind.SHIELD -> {
                    val p = Path().apply {
                        moveTo(w * 0.5f, h * 0.08f)
                        lineTo(w * 0.88f, h * 0.24f)
                        lineTo(w * 0.82f, h * 0.62f)
                        lineTo(w * 0.5f, h * 0.92f)
                        lineTo(w * 0.18f, h * 0.62f)
                        lineTo(w * 0.12f, h * 0.24f)
                        close()
                    }
                    drawPath(p, Color.White, style = stroke)
                }
                IconKind.LOCK -> {
                    drawRoundRect(Color.White, Offset(w * 0.14f, h * 0.44f), Size(w * 0.72f, h * 0.48f), CornerRadius(3f, 3f), style = stroke)
                    drawArc(Color.White, 180f, 180f, false, Offset(w * 0.26f, h * 0.12f), Size(w * 0.48f, h * 0.52f), style = stroke)
                }
                IconKind.TRASH -> {
                    drawLine(Color.White, Offset(w * 0.14f, h * 0.26f), Offset(w * 0.86f, h * 0.26f), sw, StrokeCap.Round)
                    drawRoundRect(Color.White, Offset(w * 0.22f, h * 0.26f), Size(w * 0.56f, h * 0.64f), CornerRadius(2f, 2f), style = stroke)
                    drawLine(Color.White, Offset(w * 0.36f, h * 0.12f), Offset(w * 0.64f, h * 0.12f), sw, StrokeCap.Round)
                }
                IconKind.RESET -> {
                    drawArc(Color.White, 30f, 290f, false, Offset(w * 0.12f, h * 0.12f), Size(w * 0.76f, h * 0.76f), style = stroke)
                    drawLine(Color.White, Offset(w * 0.72f, h * 0.08f), Offset(w * 0.74f, h * 0.36f), sw, StrokeCap.Round)
                    drawLine(Color.White, Offset(w * 0.74f, h * 0.36f), Offset(w * 0.48f, h * 0.34f), sw, StrokeCap.Round)
                }
                IconKind.IMAGE -> {
                    drawRoundRect(Color.White, Offset(w * 0.08f, h * 0.14f), Size(w * 0.84f, h * 0.72f), CornerRadius(3f, 3f), style = stroke)
                    drawCircle(Color.White, w * 0.1f, Offset(w * 0.32f, h * 0.36f))
                    drawLine(Color.White, Offset(w * 0.14f, h * 0.78f), Offset(w * 0.46f, h * 0.52f), sw, StrokeCap.Round)
                    drawLine(Color.White, Offset(w * 0.46f, h * 0.52f), Offset(w * 0.84f, h * 0.78f), sw, StrokeCap.Round)
                }
                IconKind.BELL -> {
                    drawArc(Color.White, 180f, 180f, false, Offset(w * 0.18f, h * 0.12f), Size(w * 0.64f, h * 0.72f), style = stroke)
                    drawLine(Color.White, Offset(w * 0.10f, h * 0.72f), Offset(w * 0.90f, h * 0.72f), sw, StrokeCap.Round)
                    drawCircle(Color.White, w * 0.10f, Offset(w * 0.5f, h * 0.84f))
                }
            }
        }
    }
}

@Composable
fun SplitNoticeDialog(
    notice: me.ayebee.sop.model.SplitNotice,
    onEditCorners: () -> Unit,
    onRetake: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val c = SopTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.dialogBg,
        titleContentColor = c.textPrimary,
        textContentColor = c.textPrimary,
        title = {
            Text(text = notice.title, fontSize = 21.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = notice.message, color = c.textPrimary, fontSize = 16.sp, lineHeight = 20.sp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surfaceMuted)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = if (notice.isBlurWarning) "TIPS" else "HOW TO FIX",
                        color = c.sageMint,
                        fontSize = 13.sp,
                        letterSpacing = 0.6.sp,
                    )
                    notice.tips.forEach { tip ->
                        Text(text = "• $tip", color = c.textMuted, fontSize = 15.sp, lineHeight = 19.sp)
                    }
                }
            }
        },
        confirmButton = {
            if (notice.isBlurWarning && onRetake != null) {
                TextButton(onClick = onRetake) {
                    Text("Retake", color = c.dangerText, fontSize = 17.sp)
                }
            } else {
                TextButton(onClick = onEditCorners) {
                    Text("Edit corners", color = c.accentOrangeLight, fontSize = 17.sp)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (notice.isBlurWarning) "Keep photo" else "Continue", color = c.textMuted, fontSize = 17.sp)
            }
        },
    )
}

@Composable
fun BackHeader(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    forceDark: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = SopTheme.colors
    val primary = if (forceDark) SopColors.TextPrimary else c.textPrimary
    val muted = if (forceDark) SopColors.TextMuted else c.textMuted
    val btnBg = if (forceDark) Color(0x33FFFFFF) else c.surfaceMuted
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(btnBg)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "←",
                    color = primary,
                    fontSize = 20.sp,
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    color = primary,
                    fontSize = 24.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = muted,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = SopTheme.colors
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(
            containerColor = c.accentOrange,
            contentColor = Color.White,
            disabledContainerColor = if (c.isDark) Color(0xFF4A3D45) else Color(0xFFD5D7DF),
            disabledContentColor = if (c.isDark) Color(0xFF9C96A4) else Color(0xFF83889B),
        ),
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
    ) {
        Text(text = text, fontSize = 18.sp, maxLines = 1)
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    textColor: Color? = null,
    forceDark: Boolean = false,
) {
    val c = SopTheme.colors
    val effectiveText = textColor ?: when {
        active -> Color.White
        forceDark -> Color.White
        else -> c.textPrimary
    }
    val container = when {
        active -> c.accentOrange
        forceDark -> Color(0x33FFFFFF)
        else -> c.chipBg
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = effectiveText,
            disabledContainerColor = if (forceDark || c.isDark) Color(0x18FFFFFF) else Color(0xFFE7E9F0),
            disabledContentColor = if (forceDark || c.isDark) Color(0x66FFFFFF) else Color(0xFF9AA0B2),
        ),
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
    ) {
        Text(
            text = text,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun rememberDecodedBitmap(
    path: String,
    maxDim: Int,
    rotationDeg: Int = 0,
    refreshKey: Int = 0,
): State<Bitmap?> = produceState(initialValue = null, path, maxDim, rotationDeg, refreshKey) {
    value = withContext(Dispatchers.IO) {
        decodeSampledBitmap(path, maxDim, rotationDeg)
    }
}

fun decodeSampledBitmap(path: String, maxDim: Int, rotationDeg: Int = 0): Bitmap? {
    val file = File(path)
    if (!file.exists()) return null

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    val largest = max(bounds.outWidth, bounds.outHeight)
    while (largest / sample > maxDim * 2) {
        sample *= 2
    }

    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    val base = BitmapFactory.decodeFile(path, opts) ?: return null
    val normRot = ((rotationDeg % 360) + 360) % 360
    return if (normRot == 0) {
        base
    } else {
        val m = Matrix().apply { postRotate(normRot.toFloat()) }
        val rotated = Bitmap.createBitmap(base, 0, 0, base.width, base.height, m, true)
        if (rotated !== base) base.recycle()
        rotated
    }
}

/**
 * Decodes a MediaStore content:// URI directly into RAM (zero duplicate image files written).
 *
 * Uses a 4-stage fallback chain for rock-solid Android 13–16 OEM compatibility (including OxygenOS 16):
 *  1. ImageDecoder with ALLOCATOR_SOFTWARE (single-pass, handles JPEG/HEIF/WebP/EXIF/gainmaps)
 *  2. ContentResolver.loadThumbnail (fast OS cache for grid thumbnails)
 *  3. ContentResolver.openFileDescriptor + BitmapFactory.decodeFileDescriptor
 *  4. ContentResolver.openInputStream readBytes + BitmapFactory.decodeByteArray
 */
data class UriBitmapResult(
    val bitmap: Bitmap? = null,
    val loading: Boolean = true,
    val failed: Boolean = false,
)

@Composable
fun rememberDecodedUriBitmap(
    uriString: String?,
    maxDim: Int,
    refreshKey: Int = 0,
): State<UriBitmapResult> {
    val context = androidx.compose.ui.platform.LocalContext.current
    return produceState(
        initialValue = UriBitmapResult(bitmap = null, loading = !uriString.isNullOrBlank(), failed = false),
        uriString,
        maxDim,
        refreshKey,
    ) {
        if (uriString.isNullOrBlank()) {
            value = UriBitmapResult(bitmap = null, loading = false, failed = false)
            return@produceState
        }
        val decoded = withContext(Dispatchers.IO) {
            decodeSampledUriBitmap(context, uriString, maxDim)
        }
        value = UriBitmapResult(
            bitmap = decoded,
            loading = false,
            failed = decoded == null,
        )
    }
}

private fun decodeSampledUriBitmap(
    context: android.content.Context,
    uriString: String,
    maxDim: Int,
): Bitmap? {
    val uri = android.net.Uri.parse(uriString)
    val resolver = context.contentResolver

    // Stage 1: ImageDecoder (Android 13+ native, single pass, software bitmap for Compose)
    runCatching {
        val source = android.graphics.ImageDecoder.createSource(resolver, uri)
        android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val largest = max(w, h)
            if (largest > maxDim) {
                val scale = maxDim.toFloat() / largest.toFloat()
                decoder.setTargetSize(
                    (w * scale).toInt().coerceAtLeast(1),
                    (h * scale).toInt().coerceAtLeast(1),
                )
            }
        }
    }.onSuccess { return it }
        .onFailure { android.util.Log.w("UriBitmap", "ImageDecoder failed for $uriString: ${it.message}") }

    // Stage 2: OS thumbnail cache (only for grid thumbnails)
    if (maxDim <= 512) {
        runCatching {
            val thumb = resolver.loadThumbnail(uri, android.util.Size(maxDim, maxDim), null)
            thumb.copy(Bitmap.Config.ARGB_8888, false).also { if (it !== thumb) thumb.recycle() }
        }.onSuccess { return it }
            .onFailure { android.util.Log.w("UriBitmap", "loadThumbnail failed for $uriString: ${it.message}") }
    }

    // Stage 3: FileDescriptor decode (reopens FD after bounds pass to avoid FUSE EOF offset issues)
    runCatching {
        val sample = resolver.openFileDescriptor(uri, "r")?.use { pfd ->
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, bounds)
            var s = 1
            val largest = max(bounds.outWidth, bounds.outHeight)
            while (largest / s > maxDim * 2) s *= 2
            s
        } ?: 1
        val bmp = resolver.openFileDescriptor(uri, "r")?.use { pfd ->
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, opts)
        }
        bmp?.let { applyExifOrientationToBitmap(resolver, uri, it) }
    }.getOrNull()?.let { return it }

    // Stage 4: Read bytes + decodeByteArray fallback
    return runCatching {
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        val largest = max(bounds.outWidth, bounds.outHeight)
        while (largest / sample > maxDim * 2) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        applyExifOrientationToBitmap(resolver, uri, bmp)
    }.onFailure { android.util.Log.w("UriBitmap", "byte fallback failed for $uriString: ${it.message}") }
        .getOrNull()
}

private fun applyExifOrientationToBitmap(
    resolver: android.content.ContentResolver,
    uri: android.net.Uri,
    bmp: Bitmap,
): Bitmap {
    val orientation = runCatching {
        resolver.openInputStream(uri)?.use { stream ->
            androidx.exifinterface.media.ExifInterface(stream).getAttributeInt(
                androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
                androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL,
            )
        } ?: androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL
    }.getOrDefault(androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL)

    val matrix = Matrix()
    when (orientation) {
        androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        androidx.exifinterface.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
        androidx.exifinterface.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
        androidx.exifinterface.media.ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.preScale(1f, -1f)
        }
        androidx.exifinterface.media.ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.preScale(1f, -1f)
        }
        else -> return bmp
    }
    return runCatching {
        val out = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
        if (out !== bmp) bmp.recycle()
        out
    }.getOrDefault(bmp)
}
