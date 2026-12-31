# Scan Old Photos (SOP): Product Requirements Document

Version 1.0, 28 December 2026. Scope and UI locked. This document is the single source of truth and replaces all earlier spec drafts. Visual reference: photo-scanner-mockup.html.

## 1. Summary
An offline Android app that digitises old photo prints using only a OnePlus 15: capture, remove glare, split multiple prints, restore, organise into albums, and hand off to a cloud drive or laptop.

## 2. Problem and goal
AB has about 120 hard-copy prints, many around 30 years old, in mixed storage. Existing tools were reviewed and rejected for feature limits or privacy.

Goal: get all 120 digitised, restored and backed up soon, with nothing processed off the phone. Priority is finishing the scans over building a broad app.

## 3. User and device
- One user (AB). Sideloaded APK, no store release, no accounts.
- OnePlus 15, Android 16 / OxygenOS 16. Phone only; no flatbed, lights or stand assumed.

## 4. Source material
- Loose or removable prints.
- Prints under plastic sleeves.
- Prints stuck under cling film. The app must work with them in place; peeling can tear them.

## 5. Core requirements (AB's words)
1. "The ability to scan single images and multiple images from a physical photo album. in case of multiple images being scanned in 1 shot/frame, the app should be able to separate them properly."
2. "To enhance them immediately after getting scanned and before getting stored."
3. "the ability to correct glossy images taken"
4. "For all scans to be completely offline and on my device only"
5. "the ability to share/transfer directly to my online drive and to be able to transfer over cable to laptop."

## 6. Scope
### In version 1
Single and album-page capture, 5-shot glare removal, automatic splitting with manual fix, automatic colour and clarity restoration, page-after-page batches, batch review, albums, before/after, share sheet, USB access, liquid glass and 3D interface.

### Out of version 1
Year, place and people fields. AI face restoration or any redrawing. Colorisation. Back-of-photo scans, voice notes, search, slideshows. Built-in cloud upload or backup. Negatives and slides. iOS.

## 7. User flow
1. Albums home: tap **Scan photos**.
2. Choose Album page or Single. Take the guided shots.
3. Turn the page and repeat. The tray counts pages. Tap **Done**.
4. Review the batch. Tap any photo to fix it.
5. Choose or create an album. Tap **Save N photos**.
6. Open the album to share to drive, or copy from the phone over USB.

## 8. Functional requirements
Priority: P0 needed before scanning the full set. P1 version 1, after P0. P2 only if cheap.

### 8.1 Capture
| ID | P | Requirement |
|---|---|---|
| C1 | P0 | Two modes: Album page (default) and Single |
| C2 | P0 | One-shot capture works in both Album page and Single modes (no forced 5-click requirement). Optional Glare removal burst captures up to 5 manual shots (centre, then offsets) and can be processed early |
| C3 | P0 | Request the highest still resolution the device offers to third-party apps |
| C4 | P0 | Page-after-page batch with page counter, last-page thumbnail and Done |
| C5 | P0 | Staged pages survive the app being closed or killed |
| C6 | P1 | Live outlines and "N photos detected" on the preview |
| C7 | P1 | Warn on a blurred shot and offer a retake |
| C8 | P2 | Auto-fire the shutter when the phone is over the next circle |

### 8.2 Glare removal
| ID | P | Requirement |
|---|---|---|
| G1 | P0 | Align the 5 frames by feature matching and homography, then median composite |
| G2 | P0 | If alignment fails, say so and ask for a retake. Never save a ghosted merge silently |

Known limit: glare on the same spot in 3 or more of 5 shots survives a median. Tilting between shots helps.

### 8.3 Splitting
| ID | P | Requirement |
|---|---|---|
| S1 | P0 | Detect every print on a page, perspective-correct and crop each |
| S2 | P0 | Corners view: drag corners, add a missed print, delete a false one, before saving |
| S3 | P1 | Auto-rotate sideways prints; manual 90 degree rotate is P0 |

The Corners view is not in the mockup. Build it in the same style: page image, draggable outlines, Add, Delete, Done.

### 8.4 Restoration
| ID | P | Requirement |
|---|---|---|
| R1 | P0 | Applied automatically to every photo before anything is saved |
| R2 | P0 | Colour-cast correction, contrast restore, mild denoise and sharpen. Nothing invented |
| R3 | P0 | Restore button switches restoration off or on for one photo |
| R4 | P1 | Before/after slider |
| R5 | P0 | Already well-exposed prints must not be visibly over-processed |

### 8.5 Review, albums and library
| ID | P | Requirement |
|---|---|---|
| A1 | P0 | Batch grid with page and photo counts, Scan more, Save N photos |
| A2 | P0 | Fix one photo: Rotate, Corners, Restore, Delete |
| A3 | P0 | Save to an existing or new album; default is Unsorted |
| A4 | P1 | Albums home with cover, name and count |
| A5 | P1 | Album view with Scan into album and Share to drive |
| A6 | P1 | Rename album; delete saved photos with a confirmation that names what goes |

After saving, a photo can be rotated, have restoration switched, or be deleted. Corner editing is only available before saving.

### 8.6 Storage, sharing and transfer
| ID | P | Requirement |
|---|---|---|
| T1 | P0 | Write through MediaStore to the folders below so USB file transfer shows them |
| T2 | P1 | Share a selection or a whole album through the Android share sheet |
| T3 | P1 | Share enhanced copies by default, with an option to include originals |

```
Pictures/myCLIPS/
  enhanced/<Album>/<Album>_YYYYMMDD-HHMMSS-NN.jpg
  originals/<Album>/<Album>_YYYYMMDD-HHMMSS-NN_orig.jpg
  originals/pages/<Album>/<Album>_YYYYMMDD-HHMMSS_page.jpg
```
- "_orig" is the deskewed, glare-merged crop with no colour changes. "_page" is the untouched centre frame (or the single frame when glare removal is off). Default root folder is `myCLIPS`; `AyeBeeCLIPS`, `ScanOldPhotos`, and custom folder names are selectable in Settings.
- Default JPEG quality 95 (configurable 85/92/95/100). No GPS data. Rotation and restore changes rewrite the enhanced file only. Keeping originals is ON by default per mode and can be toggled to **Replace** per photo, per batch, or per mode in Settings.
- Default album: `Unsorted`. All crops from one page share the page-capture `YYYYMMDD-HHMMSS` timestamp (`-01`, `-02`, ...). Characters unsafe for filesystems (`/\:*?"<>|`) and leading/trailing dots (incl. `.` and `..`) are stripped from album names (clamped to 64 chars).
- The share sheet does not carry folders, which is why the album name is in every filename.

## 9. Interface
- Branding: **AyeBee CLIPS** (full name: *AyeBee CLIPS - Cloud Loathing Image Processing Suite*).
- Screens: 3s Splash, Scan, Review batch, Fix one photo, Corners & perspective, Saved, Albums, Album detail & share, Settings (`General | Folders | Security`), and About (with in-app Privacy Policy popup).
- Typography & theme: bundled offline **Medula One** body/UI font; bold sans-serif `AyeBee CLIPS` wordmark (`#F8F0D2` + `#81B69D`); **System / Dark / Light** theme (default **System**; camera, corners, and splash stay dark).
- Navigation: top-left hamburger dropdown menu only — no bottom navigation bar anywhere (plus `ScanScreen` shutter bar tray/`Done`).
- Current `v0.4.0` visual styling is locked for `v1.0.0` (Milestone 4 liquid-glass / 3D redesign skipped by user decision).
- Photos are never tinted or blurred by the interface.

## 10. Privacy and security
- No INTERNET permission in the merged manifest, verified on every built APK (debug and release).
- The only runtime permission requested is CAMERA. (AndroidX/Compose adds a signature-only `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, which is not a user/network permission.)
- `allowBackup` is `false`. No analytics, crash reporting or other network SDKs.
- Drive upload is done by the drive app after the user picks it in the share sheet (`ClipData` grants attached for Android 13–17).
- Outside the app's control: gallery backup apps can upload `Pictures` folders. Check they exclude `myCLIPS`.
- Real photos, test scans, APKs, keystores, and `local.properties` are never committed to git. The repository itself is **public and MIT-licensed** — anyone may download, build, fork and use it. The data stays private, never the source.

## 11. Technical design
| Layer | Choice |
|---|---|
| Language and UI | Kotlin (2.2.20 via AGP 9.5.0 built-in Kotlin + Compose Compiler plugin), Jetpack Compose (BOM 2026.11.01, compileSdk 37.1, minSdk 33 [Android 13+], targetSdk 36), Gradle 9.6.0 |
| Camera | CameraX 1.7.0 (max-res still, `ImageAnalysis` live outlines, 2-use-case HAL fallback, front-camera fallback, `targetRotation` sync) |
| Imaging | OpenCV 4.14.0 (`org.opencv:opencv:4.14.0`), universal APK bundling **`arm64-v8a` + `armeabi-v7a`** (R8 shrunk on release) |
| Typography | Bundled offline Medula One (`res/font/medula_one.ttf`) |
| Storage | MediaStore for photos (in-place `"rwt"`/`"wt"` overwrite); app-private storage for staged pages, settings (`MiniJson`), and zero-duplicate URI index |
| Package | `me.ayebee.sop` (`versionName = "1.0.0"`, `versionCode = 10`) |

Pipeline: capture/import, decode (RAM-capped + EXIF-safe), align/merge (optional), blur check, detect, perspective-correct, auto-rotate, restore/filter, review, save. Processing runs sequentially in the background so the next page can be shot immediately.

After an uninstall the photos stay on the phone; a fresh install auto-discovers app-owned JPEGs where MediaStore permits (note: Android 13+ scoped ownership prevents deleting files created by a differently signed/previous install).

## 12. Targets (proposed, not yet measured)
| Measure | Target |
|---|---|
| Long edge of a 6x4 print, four to a page | 1800 px or more (about 300 dpi) |
| Long edge of a 6x4 print, single mode | 3000 px or more |
| Prints detected without manual fixes | 8 in 10 or better |
| Processing one 5-shot page | 10 seconds or less, in the background |

If the phone cannot reach the resolution targets, record the measured figure here and decide before continuing.

## 13. Milestones
| # | Delivers | Status |
|---|---|---|
| 1 | One slice: capture a page, merge, split, minimal restore, save enhanced + originals, verify over USB | **Done** (`0.1.0-m1`) |
| 2 | Full restoration, batch capture, review, fix one photo, Corners view, save to album | **Done** (`0.2.0-m2`–`0.2.3-m2`) |
| 3 | Albums home, album view, share sheet, rename and delete (plus theme, font, decoupled Settings, crop/filters, zero-duplicate URI gallery) | **Done** (`0.3.0-md`–`0.4.0`) |
| 4 | Final bug hunt, Android 13–17 cross-handset hardening, P1 functional polish (`C6`, `C7`, `S3`, `T2`), release signing + R8, launch & technical docs *(liquid-glass/3D redesign skipped; `C8` excluded)* | **Done — Launched as `v1.0.0` (`versionCode = 10`)** |

## 14. Acceptance checklist (on the OnePlus 15, airplane mode on)
- [ ] Single and multi-print page scans work and prints are separated correctly
- [ ] Enhanced copy is produced before saving, on faded prints
- [ ] Glare removed on a glossy print, a sleeve page and a cling-film page
- [ ] Every scanning step works offline; the APK has no INTERNET permission *(build verified via `aapt2`)*
- [ ] Share sheet hands photos to the drive app (upload completes once back online)
- [ ] Folders copy to the laptop over cable

## 15. Risks
| Risk | Response |
|---|---|
| Median merge is not enough for cling film | Test first. Next options: more shots, or a per-pixel method that rejects bright outliers |
| Prints with white borders on white pages are missed | Manual corners; try edge detection tuned for low contrast |
| CameraX gets only a binned resolution | Measure in milestone 1; Single mode for important prints |
| Previous install ownership on Android 13+ | Switching from debug-signed to release-signed APK requires one-time uninstall; existing photos remain in `Pictures/` |

## 16. Change log
Any deviation found during the build is written into this document with the date and reason, not only fixed in code.

- **2026-12-28 (M1 scope & restoration):** Milestone 1 includes a minimal deterministic restoration pass and writes `enhanced/` alongside `originals/` and `originals/pages/` so the non-negotiable "restoration happens before saving" rule holds from day one (user confirmed).
- **2026-12-28 (M1 pass criterion):** "Or fixable" manual corner editing moved to Milestone 2 with the Corners view (`S2`). Milestone 1 verifies glare removal, automatic print separation, resolution, and USB visibility.
- **2026-12-28 (Remote build / delivery):** Builds run on a remote Linux VM without USB access to the OnePlus 15. Built APKs are verified for zero `INTERNET` permission and delivered via the connected Google Drive `Antigravity/` folder for sideloading.
- **2026-12-28 (Repo layout & §8.6):** Repo lives at `<repo-root>/` with `app/` (relative, not root `/app`). Default album in M1 is `Unsorted`; crops share the page-capture timestamp; single-shot mode writes that frame as `_page.jpg`; unsafe filename characters are stripped from album names.
- **2026-12-28 (§10 & §11 toolchain):** Noted AndroidX signature-only `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. Installed `platforms;android-37.1` and `build-tools;37.0.0`. Pinned AGP `9.5.0` (since `9.6.0` returned HTTP 404 on Google Maven), Gradle wrapper `9.6.0`, Kotlin `2.2.20` (built-in via AGP + Compose Compiler plugin), `minSdk 29` (scoped `MediaStore` relative paths), `targetSdk 36` (matches OnePlus 15 Android 16).
- **2026-12-28 (§10 APK permission audit):** Verified zero `INTERNET` permission. CameraX `1.7.0` transitively pulled in `androidx.media3:media3-common:1.9.0`, which merged `ACCESS_NETWORK_STATE`; explicitly stripped via `tools:node="remove"`. Packaged `arm64-v8a` only (for OnePlus 15) to keep OpenCV bundled APK smaller.
- **2026-12-28 (M1 phone test feedback & M2):** User confirmed single shots work cleanly. Per user request: (1) removed forced 5-click requirement — 1-shot capture now works by default for both `Album page` and `Single` modes, and `Glare removal` is an optional burst of up to 5 shots (stoppable early after 2–4 shots with `Use N`); (2) added zero-permission Android Photo Picker `Import` button + `BitmapFactory` decode fallback so existing camera shots/HEIF/OEM JPEGs are readable without storage permissions; (3) added top-left `← Back` button and Android Back handling on the save/results screen; (4) added border-color-distance detection strategy in `PrintSplitter` to better separate prints on album pages. Proceeded to Milestone 2 (all P0s + R4 before/after slider).
- **2026-12-28 (Rebrand & navigation):** Renamed app to **"AyeBee CLIPS - Cloud Loathing Image Processing Suite"**; launcher and in-app branding use **`AyeBee CLIPS`** only. Kept package `me.ayebee.sop` and storage folder `Pictures/ScanOldPhotos/` intact so existing installs and scans upgrade without loss. Added twilight-palette text-free app icon variant (with original full logo in Menu/About & Permission screens), top menu bar (`AyeBee CLIPS` + `☰` menu sheet), and bottom capability bar (`Scan`, `Import`, `Review`, `Albums`). Held Milestone 3 pending full Milestone 2 phone testing.
- **2026-12-31 (PrintSplitter v2 & limit popups):** Real 5-photo test on dark wood table caught two bugs: noisy dark-pixel HSV saturation created a giant 35%-area blob wrapping 3 prints, and standard containment dropped those 3 prints inside it (leaving only 2). Replaced HSV saturation with high-luminance Lab chroma, switched to `RETR_LIST` + Sobel edge-support & Lab border-contrast scoring + quantized background-mode Lab distance + inverted container rejection (drops any blob wrapping 2+ crisp inner prints), and capped automatic detections at 12 prints/page. Verified 5/5 clean detections with tight corners on the test image. Added `SplitNoticeDialog` popups (for 0 borders, 12-photo cap, or suspicious 1-print album-page split) with actionable tips and one-tap jump to **Edit corners**, plus explicit **Detection limits** info in the Menu sheet.
- **2026-12-31 (Branding, Menu, Settings & About):** Added 3-second launch screen with full `AyeBee CLIPS` logo (toggleable in Settings), prominent `AyeBee CLIPS` wordmark headline on non-camera screens (`Review`, `Fix photo`, `Saved`, `Settings`, `About`), 5-tab bottom bar including `Menu` (`Scan`, `Import`, `Review`, `Albums`, `Menu`), and full Menu entries (`Scan photos`, `Import photos`, `Review batch`, `Albums`, `Settings`, `About`). Added `SettingsStore` & `SettingsScreen` (JPEG quality 85/92/95/100, storage folder under `Pictures/`, default mode/glare/auto-restore/limit-popups/splash, locked-ON GPS strip, clear batch/reset). Added `AboutScreen` crediting **An AyeBee Creation • AyeBee Online portfolio** with external browser link to `www.Ayebee.online` (no `INTERNET` permission required).
- **2026-12-31 (v0.3.0-md — Theme, Medula One, Telegram Settings, Editor, Corners Fix & Splitter v3):** Per user feedback: (1) switched default storage folder from `Pictures/ScanOldPhotos` to `Pictures/myCLIPS` (keeping `AyeBeeCLIPS` and `ScanOldPhotos` as presets); (2) added **System / Dark / Light** theme toggle in Settings defaulting to **System** (camera/corners/splash stay dark); (3) bundled **Medula One** locally in `res/font/medula_one.ttf` (offline, zero network font fetch) as the primary typeface across the app, while keeping the `AyeBee CLIPS` wordmark in its original bold sans-serif styling as requested; (4) fixed blackish text in `OutlinedTextField` on the Save-to-album, Albums, and custom folder dialogs by wrapping the app in `MaterialTheme` with theme-aware `sopTextFieldColors()`; (5) removed `Menu` from the bottom bar (4 tabs: `Scan`, `Import`, `Review`, `Albums`) and replaced the modal menu dialog with an anchored top-left hamburger dropdown, redesigning `SettingsScreen` in a Telegram-inspired grouped-card style across **Chat & UI**, **Folders**, and **Security** tabs; (6) upgraded `FixPhotoScreen` with inline **Crop** (Free / Orig / 3:2 / 4:3 / 1:1), **Perspective** (launches 4-corner warp), and **8 preset filters** (`Auto`, `Warm`, `Cool`, `Vivid`, `Crisp`, `Fade`, `B&W`, `Sepia`) plus `Original` rendered deterministically in OpenCV (`PhotoFilters.kt`) while preserving untouched `_orig.jpg`; (7) fixed the `CornersScreen` corner-overlapping/jumping bug (caused by asynchronous `selectedIdx` vs `draggingCorner` mismatch during cross-quad grabs) via stable `uid`s, synchronous local drag state locked to the selected quad only, ray-cast tap selection, and convexity/non-self-intersection validation; (8) hardened `PrintSplitter` to v3 (`PrintSplitterMath.kt`) with multi-modal Lab background palettes (up to 6 modes), median-blur Canny, texture-energy contrast, empty-tile suppression, and opposite-edge parallelism scoring for grass, tiled floors, and multi-colored/textured backgrounds.
- **2026-12-31 (v0.3.1-md — Originals control, top-only navigation, General tab & Privacy Policy):** Per user request: (1) added per-photo (`FixPhotoScreen`) and batch-wide (`ReviewBatchScreen`) **Keep / Replace** controls for originals (`keepOriginal` / `keepPageCopy`) so users can export edited copies only without creating `_orig.jpg` or `_page.jpg` duplicates in their photo library (deviation from PRD §8.6's always-keep-originals default, opt-in per photo/batch); (2) removed the entire bottom navigation bar (`CapabilityBottomBar`) across all screens so navigation lives solely in the top-left hamburger dropdown (plus the shutter bar's tray/`Done` buttons on `ScanScreen`); (3) renamed Settings tab `"Chat & UI"` to `"General"`; (4) added an in-app scrollable **Privacy Policy** popup in `AboutScreen` listing AyeBee as contact person with Telegram `@ayebee20` and X `https://x.com/AyeBee_me` (external `Intent.ACTION_VIEW` links, zero `INTERNET` permission); (5) removed the `"Opens in your phone's browser..."` caption from `AboutScreen`.
- **2026-12-31 (v0.3.2-md — Zero-duplicate Albums/Gallery [M3], pinch zoom, Album guide, Review nudge & Settings original default):** Per user request: (1) added an **Album-mode-only** 5-shot glare instruction strip on `ScanScreen` (hidden in Single / 1-shot mode) plus a prominent clickable **Review →** nudge banner when captured photos are ready; (2) added **pinch-to-zoom** on the `ScanScreen` viewfinder via CameraX `setZoomRatio` with a tap-to-reset zoom pill; (3) added **"Keep original copies by default"** toggle under `Settings → General` (`keepOriginalsDefault`), applied to newly captured/imported pages while remaining overridable in Review; (4) built full **zero-duplicate Albums & Gallery** screens (`SavedLibraryStore`, `AlbumsScreen`, `AlbumDetailScreen`) reading app-owned `MediaStore` `content://` URIs directly into memory (0 duplicate image files, 0 storage permissions), with auto-discovery of older app-owned scans, cover cards, full-screen photo viewer, **Share to Drive** via Android share sheet (optional include originals), **Scan into album**, **Rename album**, and **Delete saved photo** with confirmation.
- **2026-12-31 (v0.4.0 — Android 13+, decoupled mode settings, Albums decoder fix, flash/timer, and M4 functional features):** (1) Bumped `minSdk` from `29` to **`33`** (Android 13+ only) and enabled predictive back (`enableOnBackInvokedCallback="true"`), dynamic RAM-based decode capping, `ImageDecoder` (`ALLOCATOR_SOFTWARE`), all 8 EXIF orientations, and `zoomState.observe(lifecycleOwner)` hardening; (2) **decoupled** `Settings → General` capture toggles into independent `ModeSettings` for **`Album page`** and **`Single`** (with smooth migration from old flat keys); (3) **fixed Albums blank thumbnails/full view** by upgrading `rememberDecodedUriBitmap` to a 4-stage Android 13+ chain (`ImageDecoder` → `loadThumbnail` → `openFileDescriptor` → `decodeByteArray`), adding loading/fallback states, explicit `IS_PENDING = 0` filtering, `SIZE`/`DATE_TAKEN` metadata on save, and sibling `_orig.jpg` URI linking; (4) added **Flash toggle** (`Off / Auto / On`, hides/disables if no flash unit) and **Countdown timer** (`Off / 3s / 5s / 10s` with large centered countdown & tap-to-cancel) in `ScanScreen`; (5) finished remaining **Milestone 4 non-UI features**: **`C6`** live outlines & `"N photos detected"` (`ImageAnalysis`, safe 2-use-case fallback on budget HALs), **`C7`** blur detection warning + one-tap `Retake` (`BlurDetector`), **`S3`** conservative auto-rotate sideways prints (`AutoRotator`), **`T2`** multi-select share/delete inside `AlbumDetailScreen`, and **post-save Rotate 90° & Restore toggle** via zero-duplicate in-place `MediaStore` overwrite. Kept **`C8` (P2 auto-fire shutter)** out to avoid flaky handheld false fires. Milestone 4 liquid-glass / 3D UI redesign held pending user review of mockups.
- **2026-12-31 (`v1.0.0`, `versionCode = 10` — Launch Finalization, Bug Hunt & Universal Android 13–17 Compatibility):** User approved current `v0.4.0` UI/UX as final and closed Milestone 4 without liquid-glass/3D styling (`C8` remains excluded; package ID `me.ayebee.sop` retained). Completed full codebase bug hunt and hardening: (1) fixed rotated-photo inline crop mismatch (`NormalizedCropRect.toDisplaySpace` / `fromDisplaySpace`); (2) fixed `ImageDecoder` double-EXIF rotation bug; (3) fixed post-save `Rotate` + `Restore` losing user rotation (`LibraryPhoto.rotationDeg`); (4) fixed `FIT_CENTER` live-outline overlay stretching in `ScanScreen`, added front-camera fallback, `targetRotation` sync, and dispose guards; (5) added `ClipData` URI permission grants on all `ACTION_SEND`/`ACTION_SEND_MULTIPLE` share intents + single-photo include-originals option; (6) fixed stale `photo` snapshot race in `BatchManager`, added `batchEpoch` cancellation on `clearStagedBatch`, serialized JSON persistence on `persistScope`, unique nanosecond temp files under locks, and surfaced failed rotate/restore/delete errors + busy overlay; (7) hardened `MediaStorePhotoStore` against `.`/`..` traversal, long album/folder names, and `"rwt"` OEM rejections (`"wt"` fallback); (8) scoped `_orig.jpg` linking by album + case-insensitive `.jpg`/`.jpeg` suffix; (9) fixed Stage 3 FD offset reuse + Stage 3/4 EXIF orientation fallback in `decodeSampledUriBitmap`; (10) preserved route/splash/mode/glare across config changes (foldables/tablets/theme) via `rememberSaveable`, added `ActivityNotFoundException` Photo Picker guard, permanent Camera permission `Open app settings` recovery + `ON_RESUME` re-check, scrollable `AlbumPickerDialog`, orphan temp-file sweep, and `last_saved_previews` cleanup; (11) fixed native `MatOfByte` leaks, `maxDecodeEdge` caps on post-save edits/recrops, tiny-Mat guards in `PhotoFilters`/`PhotoRestorer`/`PrintSplitter`, empty-YUV-buffer guard in `liveDetectFromImageProxy`, and removed dead `AlbumsPreviewDialog` & unused `PrintSplitter` v2 helpers; (12) expanded ABI support to universal **`arm64-v8a` + `armeabi-v7a`**, marked `flash`/`autofocus` optional and `resizeableActivity="true"`, enabled **R8 shrinking** (`isMinifyEnabled = true`, `isShrinkResources = true`), and built both **debug-signed** (in-place upgrade) and **release-signed** APKs. Published `docs/LAUNCH.md` and `docs/TECHNICAL.md`.
