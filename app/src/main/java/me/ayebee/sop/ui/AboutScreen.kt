package me.ayebee.sop.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.ayebee.sop.BuildConfig
import me.ayebee.sop.R

@Composable
fun AboutScreen(
    onBack: () -> Unit,
    onOpenMenu: () -> Unit,
    menuExpanded: Boolean,
    onDismissMenu: () -> Unit,
    menuCallbacks: TopMenuCallbacks,
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val c = SopTheme.colors
    var showPrivacyPolicy by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.screenGradient)
            .statusBarsPadding()
            .navigationBarsPadding()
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
            title = "About",
            subtitle = "Version ${BuildConfig.VERSION_NAME}",
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Hero branding card with full original logo
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(SopColors.Twilight)
                    .border(BorderStroke(1.dp, Color(0x33FFFFFF)), RoundedCornerShape(20.dp))
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ayebee_clips_logo),
                    contentDescription = "AyeBee CLIPS logo",
                    modifier = Modifier
                        .size(136.dp)
                        .clip(RoundedCornerShape(20.dp)),
                    contentScale = ContentScale.Fit,
                )
                WordmarkTitle(fontSize = 24.sp)
                Text(
                    text = "Cloud Loathing Image Processing Suite",
                    color = SopColors.TextMuted,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                )
            }

            // What it does card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surfaceCard)
                    .border(BorderStroke(1.dp, c.borderSubtle), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "WHAT IT DOES",
                    color = c.sageMint,
                    fontSize = 14.sp,
                    letterSpacing = 0.8.sp,
                )
                Text(
                    text = "AyeBee CLIPS turns old printed photos and album pages into crisp digital copies entirely on your phone. It captures single shots or multi-photo pages, reduces glossy and cling-film glare across bursts, automatically splits and straightens prints with manual corner & perspective editing, offers cropping and 8 deterministic preset filters, and lets you keep or replace originals on save.",
                    color = c.textPrimary,
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                )
            }

            // Creator & portfolio link card (external Intent.ACTION_VIEW — zero INTERNET permission)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surfaceCard)
                    .border(BorderStroke(1.dp, c.borderSubtle), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "An AyeBee Creation",
                    color = c.textPrimary,
                    fontSize = 19.sp,
                )
                Text(
                    text = "Part of the AyeBee Online portfolio",
                    color = c.textMuted,
                    fontSize = 15.sp,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "www.Ayebee.online",
                    color = c.accentOrangeLight,
                    fontSize = 19.sp,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.ayebee.online"))
                            runCatching { context.startActivity(intent) }
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            // Privacy policy popup row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surfaceCard)
                    .border(BorderStroke(1.dp, c.borderSubtle), RoundedCornerShape(16.dp))
                    .clickable { showPrivacyPolicy = true }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MiniIconBadge(color = Color(0xFF2E9A54), kind = IconKind.SHIELD)
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Privacy Policy", color = c.textPrimary, fontSize = 18.sp)
                    Text(text = "View offline privacy commitment & contact channels", color = c.textMuted, fontSize = 14.sp)
                }
                Text(text = "›", color = c.textMuted, fontSize = 22.sp)
            }

            // Privacy & technical snapshot
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surfaceCard)
                    .border(BorderStroke(1.dp, c.borderSubtle), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "PRIVACY & BUILD",
                    color = c.sageMint,
                    fontSize = 14.sp,
                    letterSpacing = 0.8.sp,
                )
                Text("• 100% offline processing — no INTERNET permission", color = c.textMuted, fontSize = 15.sp)
                Text("• Only runtime permission requested: CAMERA", color = c.textMuted, fontSize = 15.sp)
                Text("• No AI face restoration, no redrawing, no GPS metadata", color = c.textMuted, fontSize = 15.sp)
                Text("• Package: me.ayebee.sop • Version ${BuildConfig.VERSION_NAME}", color = c.textMuted, fontSize = 15.sp)
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    if (showPrivacyPolicy) {
        PrivacyPolicyDialog(
            onDismiss = { showPrivacyPolicy = false },
            onOpenUrl = { url ->
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                runCatching { context.startActivity(intent) }
            },
        )
    }
}

@Composable
private fun PrivacyPolicyDialog(
    onDismiss: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val c = SopTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.dialogBg,
        titleContentColor = c.textPrimary,
        textContentColor = c.textPrimary,
        title = {
            Text(text = "Privacy Policy", fontSize = 23.sp)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "AyeBee CLIPS  •  Effective December 31, 2026",
                    color = c.sageMint,
                    fontSize = 14.sp,
                )

                PolicySection(
                    title = "1. Zero Data Collection",
                    body = "AyeBee CLIPS operates 100% offline on your device. We do not collect, store, sell, or transmit your photos, personal information, usage analytics, crash logs, or device identifiers to any server or third party. There are no accounts, ads, or cloud SDKs.",
                )
                PolicySection(
                    title = "2. Permissions Used",
                    body = "The app requests only the CAMERA permission to scan printed photographs. INTERNET and ACCESS_NETWORK_STATE permissions are explicitly excluded from the built APK. Importing existing photos uses Android's zero-permission system Photo Picker.",
                )
                PolicySection(
                    title = "3. On-Device Storage & Metadata",
                    body = "All image alignment, splitting, cropping, filtering, and restoration run locally on your phone using deterministic OpenCV processing (no AI redrawing). Saved JPEGs are stripped of GPS/location EXIF metadata and saved to your chosen folder under Pictures/. Android cloud backup is disabled (allowBackup=\"false\"). You may choose during review whether to keep or replace _orig and _page copies.",
                )
                PolicySection(
                    title = "4. Third-Party Apps & Links",
                    body = "Uploading or sharing scans happens only when you explicitly pick another app via Android's share sheet. Gallery or cloud backup apps installed on your phone operate under their own policies — exclude your scan folder there if you want scans strictly local. Tapping external links (portfolio or contact links) hands off to your phone's external app or browser via standard Android intents.",
                )
                PolicySection(
                    title = "5. Data Deletion",
                    body = "Unsaved staged scans can be cleared anytime in Settings → Folders. Saved scans remain in your Pictures/ folder until you delete them from your phone's gallery or file manager.",
                )

                HorizontalDivider(color = c.divider)

                Text(
                    text = "6. Contact Person",
                    color = c.sageMint,
                    fontSize = 16.sp,
                )
                Text(
                    text = "For questions, feedback, or privacy concerns regarding AyeBee CLIPS, contact AyeBee:",
                    color = c.textPrimary,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surfaceMuted)
                        .clickable { onOpenUrl("https://t.me/ayebee20") }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = "Telegram", color = c.textMuted, fontSize = 15.sp)
                    Text(
                        text = "@ayebee20",
                        color = c.accentOrangeLight,
                        fontSize = 16.sp,
                        textDecoration = TextDecoration.Underline,
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surfaceMuted)
                        .clickable { onOpenUrl("https://x.com/AyeBee_me") }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = "X (Twitter)", color = c.textMuted, fontSize = 15.sp)
                    Text(
                        text = "x.com/AyeBee_me",
                        color = c.accentOrangeLight,
                        fontSize = 16.sp,
                        textDecoration = TextDecoration.Underline,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = c.accentOrangeLight, fontSize = 17.sp)
            }
        },
    )
}

@Composable
private fun PolicySection(title: String, body: String) {
    val c = SopTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = title, color = c.sageMint, fontSize = 16.sp)
        Text(text = body, color = c.textPrimary, fontSize = 15.sp, lineHeight = 19.sp)
    }
}
