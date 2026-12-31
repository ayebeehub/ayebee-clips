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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.ayebee.sop.BuildConfig
import me.ayebee.sop.R
import me.ayebee.sop.model.ScanMode
import me.ayebee.sop.model.ThemeMode
import me.ayebee.sop.storage.AppSettings
import me.ayebee.sop.storage.MediaStorePhotoStore

private enum class SettingsTab(val label: String) {
    GENERAL("General"),
    FOLDERS("Folders"),
    SECURITY("Security"),
}

/**
 * Telegram-inspired Settings UI organized into General (appearance, theme toggle, live preview,
 * capture defaults), Folders (storage path under Pictures/, JPEG quality, batch reset), and
 * Privacy & Security (offline-only status, locked-ON GPS strip, permissions audit).
 */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    stagedPhotosCount: Int,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onClearStagedBatch: () -> Unit,
    onResetDefaults: () -> Unit,
    onBack: () -> Unit,
    onOpenMenu: () -> Unit,
    menuExpanded: Boolean,
    onDismissMenu: () -> Unit,
    menuCallbacks: TopMenuCallbacks,
) {
    BackHandler { onBack() }

    val c = SopTheme.colors
    var activeTab by remember { mutableStateOf(SettingsTab.GENERAL) }
    var showCustomFolderDialog by remember { mutableStateOf(false) }
    var showClearBatchConfirm by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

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
            title = "Settings",
            subtitle = "Offline preferences • v${BuildConfig.VERSION_NAME}",
            onBack = onBack,
        )

        // Telegram-style compact profile/header card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(c.surfaceCard)
                .border(BorderStroke(1.dp, c.borderSubtle), RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.ayebee_clips_logo),
                contentDescription = "AyeBee CLIPS",
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape),
                contentScale = ContentScale.Crop,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AyeBee CLIPS",
                    color = c.textPrimary,
                    fontSize = 20.sp,
                )
                Text(
                    text = "${settings.storageRelativeRoot()}  •  JPEG ${settings.jpegQuality}  •  ${if (c.isDark) "Dark" else "Light"} mode",
                    color = c.textMuted,
                    fontSize = 14.sp,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.sageMint.copy(alpha = 0.18f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text("LOCAL", color = c.sageMint, fontSize = 12.sp)
            }
        }

        // Telegram-style segmented tab row (General | Folders | Security)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(c.surfaceCard)
                .border(BorderStroke(1.dp, c.borderSubtle), RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SettingsTab.entries.forEach { tab ->
                val selected = tab == activeTab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) c.accentOrange else Color.Transparent)
                        .clickable { activeTab = tab }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tab.label,
                        color = if (selected) Color.White else c.textMuted,
                        fontSize = 16.sp,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (activeTab) {
                SettingsTab.GENERAL -> ChatAndAppearanceTab(settings = settings, onUpdate = onUpdate)
                SettingsTab.FOLDERS -> FoldersAndStorageTab(
                    settings = settings,
                    stagedPhotosCount = stagedPhotosCount,
                    onUpdate = onUpdate,
                    onOpenCustomFolder = { showCustomFolderDialog = true },
                    onClearBatch = { showClearBatchConfirm = true },
                    onReset = { showResetConfirm = true },
                )
                SettingsTab.SECURITY -> SecurityAndPrivacyTab(settings = settings)
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    if (showCustomFolderDialog) {
        var custom by remember { mutableStateOf(settings.storageFolderName) }
        AlertDialog(
            onDismissRequest = { showCustomFolderDialog = false },
            containerColor = c.dialogBg,
            titleContentColor = c.textPrimary,
            textContentColor = c.textPrimary,
            title = { Text("Custom folder under Pictures/", fontSize = 21.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = custom,
                        onValueChange = { custom = it },
                        label = { Text("Folder name") },
                        singleLine = true,
                        colors = sopTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "Will save to Pictures/${MediaStorePhotoStore.sanitizeFolderName(custom)}/",
                        color = c.textMuted,
                        fontSize = 14.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdate { it.copy(storageFolderName = custom) }
                        showCustomFolderDialog = false
                    },
                ) {
                    Text("Save", color = c.accentOrangeLight, fontSize = 17.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomFolderDialog = false }) {
                    Text("Cancel", color = c.textMuted, fontSize = 17.sp)
                }
            },
        )
    }

    if (showClearBatchConfirm) {
        AlertDialog(
            onDismissRequest = { showClearBatchConfirm = false },
            containerColor = c.dialogBg,
            titleContentColor = c.textPrimary,
            textContentColor = c.textMuted,
            title = { Text("Clear unsaved batch?", fontSize = 21.sp) },
            text = { Text("This discards $stagedPhotosCount unsaved staged photo(s). Saved photos in Pictures/ are untouched.", fontSize = 16.sp) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearStagedBatch()
                        showClearBatchConfirm = false
                    },
                ) {
                    Text("Clear", color = c.danger, fontSize = 17.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearBatchConfirm = false }) {
                    Text("Cancel", color = c.textMuted, fontSize = 17.sp)
                }
            },
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = c.dialogBg,
            titleContentColor = c.textPrimary,
            textContentColor = c.textMuted,
            title = { Text("Reset settings?", fontSize = 21.sp) },
            text = { Text("Restore theme (System), quality (95), folder (Pictures/myCLIPS), and capture defaults.", fontSize = 16.sp) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onResetDefaults()
                        showResetConfirm = false
                    },
                ) {
                    Text("Reset", color = c.accentOrangeLight, fontSize = 17.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel", color = c.textMuted, fontSize = 17.sp)
                }
            },
        )
    }
}

@Composable
private fun ChatAndAppearanceTab(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
) {
    val c = SopTheme.colors

    // Telegram Chat Settings style live theme preview card
    TgSectionLabel("APPEARANCE PREVIEW")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (c.isDark) Color(0xFF171A2B) else Color(0xFFE7ECF3))
            .border(BorderStroke(1.dp, c.borderSubtle), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(c.surfaceCard)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Prints scanned in airplane mode stay right here.",
                color = c.textPrimary,
                fontSize = 15.sp,
            )
        }
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.accentOrange)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (c.isDark) "Dark twilight theme active" else "Bright daylight theme active",
                    color = Color.White,
                    fontSize = 15.sp,
                )
            }
        }
    }

    TgSectionLabel("COLOR THEME")
    TgGroupedCard {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MiniIconBadge(color = Color(0xFF5C6BC0), kind = IconKind.THEME)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Dark / Light mode", color = c.textPrimary, fontSize = 17.sp)
                    Text("Follows phone theme by default (${settings.themeMode.label})", color = c.textMuted, fontSize = 14.sp)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ThemeMode.entries.forEach { mode ->
                    TgChoiceChip(
                        label = mode.label,
                        selected = settings.themeMode == mode,
                        onClick = { onUpdate { it.copy(themeMode = mode) } },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        TgDivider()
        TgSwitchRow(
            iconColor = Color(0xFF26A69A),
            iconKind = IconKind.SPARKLES,
            title = "3-second launch screen",
            subtitle = "Show the full AyeBee CLIPS logo when opening the app",
            checked = settings.showSplashOnLaunch,
            onCheckedChange = { checked -> onUpdate { it.copy(showSplashOnLaunch = checked) } },
        )
    }

    TgSectionLabel("CAPTURE & GUIDANCE (PER MODE)")
    var editingMode by remember { mutableStateOf(settings.defaultScanMode) }
    val modeCfg = settings.settingsFor(editingMode)
    TgGroupedCard {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MiniIconBadge(color = Color(0xFFE4572E), kind = IconKind.CAMERA)
                Column {
                    Text("Default scan mode", color = c.textPrimary, fontSize = 17.sp)
                    Text("Chosen automatically on app launch", color = c.textMuted, fontSize = 14.sp)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ScanMode.entries.forEach { m ->
                    TgChoiceChip(
                        label = m.label,
                        selected = settings.defaultScanMode == m,
                        onClick = {
                            onUpdate { it.copy(defaultScanMode = m) }
                            editingMode = m
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        TgDivider()
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Configure independently for: ${editingMode.label}",
                color = c.sageMint,
                fontSize = 14.sp,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ScanMode.entries.forEach { m ->
                    TgChoiceChip(
                        label = "${m.label} options",
                        selected = editingMode == m,
                        onClick = { editingMode = m },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        TgDivider()
        TgSwitchRow(
            iconColor = Color(0xFFF57C00),
            iconKind = IconKind.IMAGE,
            title = "Start with Glare burst ON (${editingMode.label})",
            subtitle = "Off = 1 tap per shot. On = 2–5 shot glare merge",
            checked = modeCfg.glareBurst,
            onCheckedChange = { checked ->
                onUpdate { it.updateMode(editingMode) { ms -> ms.copy(glareBurst = checked) } }
            },
        )
        TgDivider()
        TgSwitchRow(
            iconColor = Color(0xFF7E57C2),
            iconKind = IconKind.SPARKLES,
            title = "Auto-restore before saving (${editingMode.label})",
            subtitle = "Independent from ${if (editingMode == ScanMode.ALBUM_PAGE) "Single" else "Album page"} mode",
            checked = modeCfg.autoRestore,
            onCheckedChange = { checked ->
                onUpdate { it.updateMode(editingMode) { ms -> ms.copy(autoRestore = checked) } }
            },
        )
        TgDivider()
        TgSwitchRow(
            iconColor = Color(0xFF2FA37D),
            iconKind = IconKind.FOLDER,
            title = "Keep original copies (${editingMode.label})",
            subtitle = if (modeCfg.keepOriginals) {
                "ON: saves edited + _orig & _page copies"
            } else {
                "OFF: replaces originals — edited only, no duplicates"
            },
            checked = modeCfg.keepOriginals,
            onCheckedChange = { checked ->
                onUpdate { it.updateMode(editingMode) { ms -> ms.copy(keepOriginals = checked) } }
            },
        )
        TgDivider()
        TgSwitchRow(
            iconColor = Color(0xFF29B6F6),
            iconKind = IconKind.BELL,
            title = "Detection limit popups (${editingMode.label})",
            subtitle = "Tips if a page hits 12 prints or looks under-split",
            checked = modeCfg.showSplitNotices,
            onCheckedChange = { checked ->
                onUpdate { it.updateMode(editingMode) { ms -> ms.copy(showSplitNotices = checked) } }
            },
        )
    }

    TgSectionLabel("SMART CAPTURE ASSISTS")
    TgGroupedCard {
        TgSwitchRow(
            iconColor = Color(0xFFEF6C00),
            iconKind = IconKind.INFO,
            title = "Warn on blurry shots",
            subtitle = "Checks Laplacian sharpness and offers a quick Retake",
            checked = settings.warnOnBlur,
            onCheckedChange = { checked -> onUpdate { it.copy(warnOnBlur = checked) } },
        )
        TgDivider()
        TgSwitchRow(
            iconColor = Color(0xFF00897B),
            iconKind = IconKind.RESET,
            title = "Auto-rotate sideways prints",
            subtitle = "Conservative check — only rotates clearly sideways shots",
            checked = settings.autoRotateSideways,
            onCheckedChange = { checked -> onUpdate { it.copy(autoRotateSideways = checked) } },
        )
    }
}

@Composable
private fun FoldersAndStorageTab(
    settings: AppSettings,
    stagedPhotosCount: Int,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onOpenCustomFolder: () -> Unit,
    onClearBatch: () -> Unit,
    onReset: () -> Unit,
) {
    val c = SopTheme.colors
    val root = settings.storageRelativeRoot()

    TgSectionLabel("SCAN FOLDERS")
    TgGroupedCard {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MiniIconBadge(color = Color(0xFF2FA37D), kind = IconKind.FOLDER)
                Column {
                    Text("Base folder under Pictures/", color = c.textPrimary, fontSize = 17.sp)
                    Text("Active: $root/", color = c.sageMint, fontSize = 14.sp)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AppSettings.FOLDER_PRESETS.forEach { folder ->
                    TgChoiceChip(
                        label = folder,
                        selected = settings.storageFolderName == folder,
                        onClick = { onUpdate { it.copy(storageFolderName = folder) } },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            TgChoiceChip(
                label = if (settings.storageFolderName !in AppSettings.FOLDER_PRESETS) "Custom: ${settings.storageFolderName}" else "Set custom folder name…",
                selected = settings.storageFolderName !in AppSettings.FOLDER_PRESETS,
                onClick = onOpenCustomFolder,
                modifier = Modifier.fillMaxWidth(),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.surfaceMuted)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text("$root/enhanced/<Album>/", color = c.sageMint, fontSize = 14.sp)
                Text("$root/originals/<Album>/", color = c.textMuted, fontSize = 14.sp)
                Text("$root/originals/pages/<Album>/", color = c.textMuted, fontSize = 14.sp)
            }
            Text(
                text = "Applies to newly saved batches. Existing scans stay in their previous folder.",
                color = c.textMuted,
                fontSize = 14.sp,
            )
        }
    }

    TgSectionLabel("EXPORT QUALITY")
    TgGroupedCard {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MiniIconBadge(color = Color(0xFF4F8FF7), kind = IconKind.IMAGE)
                Column {
                    Text("JPEG save quality", color = c.textPrimary, fontSize = 17.sp)
                    Text(
                        when (settings.jpegQuality) {
                            85 -> "Compact files, slightly softer edges"
                            92 -> "Balanced size & crisp prints"
                            95 -> "Recommended default (PRD §8.6)"
                            else -> "Maximum detail, largest files"
                        },
                        color = c.textMuted,
                        fontSize = 14.sp,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AppSettings.QUALITY_PRESETS.forEach { q ->
                    val label = if (q == 95) "95 ★" else "$q"
                    TgChoiceChip(
                        label = label,
                        selected = settings.jpegQuality == q,
                        onClick = { onUpdate { it.copy(jpegQuality = q) } },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    TgSectionLabel("MAINTENANCE")
    TgGroupedCard {
        TgActionRow(
            iconColor = Color(0xFFE04848),
            iconKind = IconKind.TRASH,
            title = if (stagedPhotosCount > 0) "Clear unsaved batch ($stagedPhotosCount photos)" else "Unsaved batch is empty",
            subtitle = "Saved photos in Pictures/ are never touched",
            titleColor = if (stagedPhotosCount > 0) c.dangerText else c.textMuted,
            enabled = stagedPhotosCount > 0,
            onClick = onClearBatch,
        )
        TgDivider()
        TgActionRow(
            iconColor = Color(0xFF607D8B),
            iconKind = IconKind.RESET,
            title = "Reset all settings to default",
            subtitle = "System theme • Pictures/myCLIPS • JPEG 95",
            titleColor = c.textPrimary,
            enabled = true,
            onClick = onReset,
        )
    }
}

@Composable
private fun SecurityAndPrivacyTab(
    settings: AppSettings,
) {
    val c = SopTheme.colors

    TgSectionLabel("PRIVACY GUARANTEES")
    TgGroupedCard {
        TgStatusRow(
            iconColor = Color(0xFF2E9A54),
            iconKind = IconKind.SHIELD,
            title = "100% offline processing",
            subtitle = "Zero INTERNET & zero ACCESS_NETWORK_STATE permissions in APK.",
            badge = "VERIFIED",
        )
        TgDivider()
        TgStatusRow(
            iconColor = Color(0xFF3E8ED0),
            iconKind = IconKind.LOCK,
            title = "Strip GPS & EXIF metadata",
            subtitle = "All saved JPEGs are re-encoded cleanly without location tags.",
            badge = "LOCKED ON",
        )
        TgDivider()
        TgStatusRow(
            iconColor = Color(0xFF7E57C2),
            iconKind = IconKind.CAMERA,
            title = "Runtime permissions",
            subtitle = "Requests CAMERA only. Photo import uses zero-permission system picker.",
            badge = "CAMERA",
        )
        TgDivider()
        TgStatusRow(
            iconColor = Color(0xFFE4572E),
            iconKind = IconKind.SPARKLES,
            title = "Deterministic restoration only",
            subtitle = "No AI face redrawing, no cloud APIs, nothing invented.",
            badge = "LOCAL",
        )
    }

    TgSectionLabel("BACKUP & TRANSFER")
    TgGroupedCard {
        TgStatusRow(
            iconColor = Color(0xFF546E7A),
            iconKind = IconKind.INFO,
            title = "Android cloud backup disabled",
            subtitle = "android:allowBackup=\"false\" keeps staged scans on this phone.",
            badge = "OFF",
        )
        TgDivider()
        TgStatusRow(
            iconColor = Color(0xFF2FA37D),
            iconKind = IconKind.FOLDER,
            title = "Gallery backup reminder",
            subtitle = "Check Google Photos / Gallery app to exclude ${settings.storageRelativeRoot()}/.",
            badge = "CHECK",
        )
    }
}

@Composable
private fun TgSectionLabel(text: String) {
    Text(
        text = text,
        color = SopTheme.colors.sageMint,
        fontSize = 14.sp,
        letterSpacing = 0.9.sp,
        modifier = Modifier.padding(start = 6.dp, top = 2.dp),
    )
}

@Composable
private fun TgGroupedCard(content: @Composable () -> Unit) {
    val c = SopTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.surfaceCard)
            .border(BorderStroke(1.dp, c.borderSubtle), RoundedCornerShape(16.dp)),
    ) {
        content()
    }
}

@Composable
private fun TgDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 56.dp),
        color = SopTheme.colors.divider,
    )
}

@Composable
private fun TgChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = SopTheme.colors
    Text(
        text = label,
        color = if (selected) Color.White else c.textPrimary,
        fontSize = 15.sp,
        maxLines = 1,
        textAlign = TextAlign.Center,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) c.accentOrange else c.chipBg)
            .border(
                BorderStroke(1.dp, if (selected) c.accentOrange else c.borderSubtle),
                RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 6.dp),
    )
}

@Composable
private fun TgSwitchRow(
    iconColor: Color,
    iconKind: IconKind,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val c = SopTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MiniIconBadge(color = iconColor, kind = iconKind)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = c.textPrimary, fontSize = 17.sp)
            Text(subtitle, color = c.textMuted, fontSize = 14.sp, lineHeight = 17.sp)
        }
        Spacer(modifier = Modifier.width(6.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = c.accentOrange,
                uncheckedThumbColor = if (c.isDark) Color.LightGray else Color.White,
                uncheckedTrackColor = if (c.isDark) Color(0x33FFFFFF) else Color(0xFFCFD4E0),
            ),
        )
    }
}

@Composable
private fun TgActionRow(
    iconColor: Color,
    iconKind: IconKind,
    title: String,
    subtitle: String,
    titleColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val c = SopTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MiniIconBadge(color = if (enabled) iconColor else Color(0xFF7B8092), kind = iconKind)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = titleColor, fontSize = 17.sp)
            Text(subtitle, color = c.textMuted, fontSize = 14.sp)
        }
        if (enabled) Text("›", color = c.textMuted, fontSize = 20.sp)
    }
}

@Composable
private fun TgStatusRow(
    iconColor: Color,
    iconKind: IconKind,
    title: String,
    subtitle: String,
    badge: String,
) {
    val c = SopTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MiniIconBadge(color = iconColor, kind = iconKind)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = c.textPrimary, fontSize = 17.sp)
            Text(subtitle, color = c.textMuted, fontSize = 14.sp, lineHeight = 17.sp)
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(c.sageMint.copy(alpha = 0.16f))
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Text(badge, color = c.sageMint, fontSize = 12.sp)
        }
    }
}
