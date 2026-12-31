# AyeBee CLIPS — Technical Documentation (`v1.0.0`)

Full name: **AyeBee CLIPS - Cloud Loathing Image Processing Suite**  
Launcher / UI branding: **AyeBee CLIPS**  
Package ID: `me.ayebee.sop`  
Version: `1.0.0` (`versionCode = 10`)  
Target OS: **Android 13+ (`minSdk = 33`, `targetSdk = 36`, `compileSdk = 37.1`)**  
Supported CPU ABIs: **`arm64-v8a` + `armeabi-v7a`** (universal APK)

---

## 1. Architecture Overview

AyeBee CLIPS is a single-module, 100% offline Android application written in **Kotlin + Jetpack Compose** using **CameraX**, **OpenCV 4.14.0**, and Android **MediaStore** scoped storage. No backend, cloud SDK, analytics library, or network permission exists anywhere in the app.

```text
app/src/main/java/me/ayebee/sop/
├── SopApp.kt                 # Application singleton: initializes OpenCV native lib, SettingsStore, BatchManager
├── MainActivity.kt           # Single-activity Compose host, edge-to-edge polarity, rememberSaveable routing, permissions, Photo Picker
├── model/
│   └── ScanModels.kt         # Enums (ThemeMode, ScanMode, PhotoFilter), geometry (NormalizedQuad, NormalizedCropRect), staged/saved models
├── state/
│   └── BatchManager.kt       # App-scoped reactive state + serialized worker/persistence queues + batchEpoch cancellation
├── pipeline/
│   ├── ScanPipeline.kt       # Orchestrator: import, decode, EXIF, glare merge, blur check, split, auto-rotate, crop/filter, MediaStore commit, post-save edits
│   ├── GlareMerger.kt        # ORB + RANSAC homography alignment + strip-wise masked median composite (2–5 shots)
│   ├── PrintSplitter.kt      # Multi-strategy OpenCV contour detector, scoring, NMS, inverted container drop, perspective warp
│   ├── PrintSplitterMath.kt  # Pure-Kotlin multi-modal Lab background clustering, foreground masking, parallelism scoring
│   ├── BlurDetector.kt       # Variance of Laplacian sharpness check on downsampled grayscale frames
│   ├── AutoRotator.kt        # Conservative horizon/sky-luminance sideways print detector (0°/90°/270°)
│   ├── PhotoRestorer.kt      # Deterministic grey-world WB, Lab L-channel dynamic-range stretch, CLAHE, bilateral denoise, unsharp mask
│   └── PhotoFilters.kt       # Crop + 8 deterministic OpenCV preset filters (Original + Auto, Warm, Cool, Vivid, Crisp, Fade, B&W, Sepia)
├── storage/
│   ├── SettingsStore.kt      # Pure-Kotlin MiniJson persistence for AppSettings + decoupled Album/Single ModeSettings
│   ├── BatchStore.kt         # Synchronized atomic JSON persistence for staged batches (C5) & album names
│   ├── MediaStorePhotoStore.kt # Path/filename sanitizer & scoped MediaStore insert/in-place overwrite
│   └── SavedLibraryStore.kt  # Zero-duplicate content:// URI index synced directly against app-owned MediaStore rows
└── ui/
    ├── SopTheme.kt           # Bundled Medula One typography + System/Dark/Light palettes + wordmark styling
    ├── UiHelpers.kt          # WordmarkHeader, TopMenuBar, hamburger dropdown, SplitNoticeDialog, bitmap & 4-stage URI decoders
    ├── SplashScreen.kt       # 3-second twilight splash screen (toggleable)
    ├── ScanScreen.kt         # CameraX preview, flash, timer, pinch-zoom, live outlines (C6), glare 5-dot guide, Review nudge
    ├── ReviewBatchScreen.kt  # Staged batch grid, batch Keep/Replace originals, scrollable album picker, save trigger
    ├── FixPhotoScreen.kt     # Before/after wipe slider, rotation-aware inline crop, perspective link, 8-filter strip, Keep/Replace
    ├── CornersScreen.kt      # Synchronous-locked 4-corner perspective warp editor with convexity/ray-cast guards
    ├── SavedScreen.kt        # Post-save summary card (resolution, processing time, USB folder paths)
    ├── AlbumsScreen.kt       # Zero-duplicate album cover cards loaded straight from MediaStore URIs
    ├── AlbumDetailScreen.kt  # Multi-select Share/Delete (T2), ClipData URI grants, full-screen viewer, post-save Rotate/Restore
    ├── SettingsScreen.kt     # Telegram-style grouped tabs: General | Folders | Security
    └── AboutScreen.kt        # Portfolio links (ACTION_VIEW) + scrollable in-app Privacy Policy popup
```

---

## 2. Technology Stack & Dependencies

| Layer | Version / Choice | Notes |
|---|---|---|
| Gradle Wrapper | `9.6.0` | Reproducible CLI/IDE builds |
| AGP | `9.5.0` | Built-in Kotlin + Compose Compiler plugin |
| Kotlin | `2.2.20` | JVM target `11` |
| Compose BOM | `2026.11.01` | Material 3, Foundation, UI, Tooling |
| AndroidX | `core-ktx 1.19.1`, `activity-compose 1.13.1`, `lifecycle 2.11.1`, `exifinterface 1.4.2` | Predictive back, Photo Picker, full 8-tag EXIF |
| CameraX | `1.7.0` | `core`, `camera2`, `lifecycle`, `view`; strips transitive `ACCESS_NETWORK_STATE` from `media3-common` |
| OpenCV | `4.14.0` (`org.opencv:opencv:4.14.0`) | Bundled native libs for `arm64-v8a` + `armeabi-v7a` |
| Coroutines | `1.11.0` | `kotlinx-coroutines-android` |
| Testing | `junit:4.13.2` | Zero-Android-dependency JVM unit tests |
| Typography | `res/font/medula_one.ttf` | Bundled offline (zero Google Fonts network fetch) |
| Release shrinking | R8 (`isMinifyEnabled = true`, `isShrinkResources = true`) | Keep rules in `app/proguard-rules.pro` |

---

## 3. Image Processing Pipeline

1. **Capture / Import**
   - CameraX captures via `CAPTURE_MODE_MAXIMIZE_QUALITY` + `ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY` + `targetRotation` matched to display orientation.
   - If the device lacks a rear camera, CameraX automatically falls back to `DEFAULT_FRONT_CAMERA`.
   - Budget HALs that cannot bind `Preview + ImageCapture + ImageAnalysis` concurrently automatically fall back to 2-use-case binding (`Preview + ImageCapture`).
   - System Photo Picker (`PickMultipleVisualMedia(5)`) imports existing gallery images with zero storage permissions; MIME types map to accurate temp-file extensions (`.jpg`/`.png`/`.webp`/`.heic`/`.avif`), and partial failures clean up temp files immediately.
2. **Decoding & Memory Safety**
   - Dynamic RAM-class long-edge cap (`ScanPipeline.maxDecodeEdgeForMemoryClass`): `3200 px` (`<= 192 MB`), `4096 px` (`<= 256 MB`), `5120 px` (`> 256 MB`).
   - Decoder chain: `Imgcodecs.imread(IMREAD_IGNORE_ORIENTATION)` → `ImageDecoder` (`ALLOCATOR_SOFTWARE`, handles HEIC/WebP/AVIF/Ultra HDR gainmaps; skips redundant EXIF rotation since `ImageDecoder` applies it natively) → `BitmapFactory` (subsampled + manual 8-tag EXIF rotation).
   - App startup sweeps orphaned files older than 1 hour from `filesDir/staged_shots/`.
3. **Glare Removal Burst (`GlareMerger.kt`)**
   - Optional 2–5 shot manual burst; shot 0 is the reference frame.
   - ORB (2500 features) + Hamming `BFMatcher` + Lowe ratio test (`0.78`) + RANSAC homography (`4.5 px` threshold, convexity/area sanity check).
   - Strip-wise (`64 px`) masked median composite across aligned frames (`min` for 2 aligned shots to reject specular spikes).
   - Fails loudly if fewer than required frames align (`3` for 4–5 shots, `2` for 2–3 shots); never saves a ghosted merge silently.
4. **Sharpness / Blur Warning (`BlurDetector.kt`, PRD `C7`)**
   - Laplacian variance on a ~`512 px` downsampled grayscale frame (threshold `65.0`).
   - Offers one-tap `Retake` (discards staged page cleanly) or `Keep photo`.
5. **Print Splitting (`PrintSplitter.kt` + `PrintSplitterMath.kt`, PRD `S1`)**
   - 5 detection strategies: Gaussian Canny, median-blurred Canny (suppresses grass/fabric texture), Otsu + inverse, multi-modal Lab background distance (up to 6 border-ring color modes), high-luminance Lab chroma mask, plus local texture-energy contrast on busy backgrounds.
   - `RETR_LIST` + Sobel edge support + Lab border contrast + opposite-edge parallelism scoring + empty-tile interior match rejection + NMS + **inverted container rejection** (drops large blobs wrapping 2+ crisp inner prints) + standard containment dedupe.
   - Capped at `MAX_PRINTS_PER_PAGE = 12`, sorted in reading order, and perspective-warped with `INTER_CUBIC`.
   - Emits honest `SplitNotice` popups (0 detected, 12-cap, suspicious 1-print album-page split) with one-tap jump to **Edit corners**.
6. **Auto-Rotate Sideways Prints (`AutoRotator.kt`, PRD `S3`)**
   - Conservative rule: rotates `90°`/`270°` CW only when vertical Sobel horizon energy ≥ `60%`, left-vs-right luminance gap ≥ `18`, and `|L-R| >= 1.45 * |T-B|`.
7. **Deterministic Restoration & Filters (`PhotoRestorer.kt`, `PhotoFilters.kt`, PRD `R1–R5`)**
   - No AI, no face redrawing, nothing invented.
   - `AUTO_RESTORE`: 45%-blended clamped grey-world white balance → Lab `L` percentile stretch scaled by `fadeFactor` (leaves well-exposed prints natural) → mild CLAHE → subtle chroma lift → light bilateral denoise → `0.30` unsharp mask.
   - 8 presets: `Auto`, `Warm`, `Cool`, `Vivid`, `Crisp`, `Fade`, `B&W`, `Sepia` (plus `Original`).
   - Always rendered from untouched `_orig.jpg` crop so edits are non-destructive and reversible.
8. **Rotation-Aware Inline Crop (`NormalizedCropRect`, `FixPhotoScreen.kt`)**
   - Stored in unrotated `_orig.jpg` coordinates; `toDisplaySpace(rotationDeg)` / `fromDisplaySpace(rotationDeg)` convert losslessly between rotated screen display coordinates and unrotated OpenCV Mat coordinates across `0°/90°/180°/270°`.
9. **Corners & Perspective View (`CornersScreen.kt`, PRD `S2`)**
   - Stable `DraftQuad.uid`s, synchronous local drag lock inside `onDragStart` (eliminating cross-quad jumping), ray-cast polygon tap selection, convexity/minimum-area validation, zero-dimension guards.

---

## 4. Concurrency & Persistence Architecture

`BatchManager` uses three dedicated coroutine dispatchers to keep the UI thread smooth and eliminate write races:
- `workerScope` (`Dispatchers.Default.limitedParallelism(1)`): serializes OpenCV heavy jobs (`stagePage`, `importAndEnqueue`, `setPhotoFilter`, `applyPhotoCrop`, `applyCornerEdits`, `rotateSavedPhoto`, `toggleRestoreSavedPhoto`). All edit jobs re-read the **latest** state snapshot inside `workerScope` so rapid taps never clobber prior edits.
- `persistScope` (`Dispatchers.IO.limitedParallelism(1)`): serializes all JSON writes (`batch_state.json`, `albums.json`, `saved_library.json`).
- `ioScope` (`Dispatchers.IO`): parallel lightweight deletions, MediaStore sync, orphan sweep, and batch commits.
- **`batchEpoch` (`AtomicLong`):** incremented on `clearStagedBatch()` and `commitBatch()` so in-flight jobs started before a reset are cleanly dropped instead of resurrecting stale pages.
- **Atomic writes:** `BatchStore`, `SavedLibraryStore`, and `SettingsStore` write to unique nanosecond-suffixed temp files under a lock before atomic rename, deleting temp files in `finally`.

### App-private files (`context.filesDir`)
- `settings.json`: serialized via zero-dependency `MiniJson` (RFC 8259 subset with NaN/Infinity and truncated-escape guards); migrates legacy pre-0.4 flat keys to decoupled `albumSettings` / `singleSettings`.
- `batch_state.json` + `batch/<pageId>/`: persistent staged batch surviving process death (`PRD C5`).
- `albums.json`: user-created album names (always includes `Unsorted`).
- `saved_library.json`: metadata-only index of MediaStore `content://` URIs (including `rotationDeg` and `restoredActive` so post-save Rotate + Restore preserves orientation).
- `staged_shots/`: temporary camera/import buffers (deleted after staging; >1 h orphans swept at launch).
- `last_saved_previews/`: temporary preview copies displayed on `SavedScreen`, deleted when returning to scanner.

---

## 5. Storage, Zero-Duplicate Gallery & Sharing

### USB-visible `MediaStore` layout (default root: `Pictures/myCLIPS/`)
```text
Pictures/<root>/
├── enhanced/<Album>/<Album>_YYYYMMDD-HHMMSS-NN.jpg
├── originals/<Album>/<Album>_YYYYMMDD-HHMMSS-NN_orig.jpg      (optional when Keep originals is ON)
└── originals/pages/<Album>/<Album>_YYYYMMDD-HHMMSS_page.jpg   (optional when Keep originals is ON)
```
- `sanitizeFolderName` strips `/ \ : * ? " < > | .`, collapses whitespace, caps length at `48` chars, falls back to `myCLIPS`.
- `sanitizeAlbumName` strips `/ \ : * ? " < > |`, trims leading/trailing dots (blocks `.` and `..`), collapses whitespace, caps length at `64` chars, falls back to `Unsorted`.
- Every saved JPEG is encoded directly from OpenCV BGR `Mat`s (zero EXIF/GPS metadata), written with `IS_PENDING = 1` → flushed → published with `IS_PENDING = 0`, `SIZE`, `DATE_TAKEN`, `DATE_MODIFIED`, `WIDTH`, and `HEIGHT`.
- Post-save in-place edits (`Rotate 90°`, `Restore ON/OFF`) call `MediaStorePhotoStore.overwriteJpeg` using `"rwt"` with `"wt"` fallback for OEM `ContentProvider` compatibility, creating **zero duplicate files**.

### Zero-duplicate URI decoding (`UiHelpers.decodeSampledUriBitmap`)
4-stage fallback chain for Android 13–17 OEM reliability:
1. `ImageDecoder` (`ALLOCATOR_SOFTWARE`) — single-pass native JPEG/HEIF/WebP/AVIF/Ultra HDR + auto-EXIF.
2. `ContentResolver.loadThumbnail` — fast OS cache for thumbnails ≤ `512 px`.
3. `ContentResolver.openFileDescriptor` + `BitmapFactory.decodeFileDescriptor` — reopens FD after `inJustDecodeBounds` pass to avoid FUSE EOF bugs + manual 8-tag EXIF rotation.
4. `ContentResolver.openInputStream` + `BitmapFactory.decodeByteArray` + manual 8-tag EXIF rotation.

### Share sheet compatibility
`AlbumDetailScreen.shareUris` constructs both `ACTION_SEND` (single) and `ACTION_SEND_MULTIPLE` (batch/selection) intents **with explicit `ClipData` containing every shared URI** on both the inner intent and chooser intent alongside `FLAG_GRANT_READ_URI_PERMISSION`, ensuring reliable access grants across Android 13–17 targets (Google Drive, Quick Share, Files, Gmail, etc.).

---

## 6. Privacy & Security Posture

- **Permissions:** Verified via `aapt2 dump permissions` on every build: ONLY `android.permission.CAMERA` (runtime) and `me.ayebee.sop.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (signature-only AndroidX internal).
- **Removed permissions:** `ACCESS_NETWORK_STATE` (transitively pulled by `androidx.media3:media3-common`) removed with `tools:node="remove"`. `INTERNET` is never declared.
- **Backup disabled:** `android:allowBackup="false"`.
- **Optional hardware features:** `camera.flash` and `camera.autofocus` marked `android:required="false"`.
- **External links:** `www.ayebee.online`, Telegram `@ayebee20`, and X `https://x.com/AyeBee_me` open only via explicit `Intent.ACTION_VIEW` wrapped in `runCatching`.
- **Build secrets:** Keystore and `local.properties` live outside git history and are excluded via `.gitignore`.

---

## 7. Cross-Device Android 13–17 Compatibility

- **ABIs:** Universal APK includes both `arm64-v8a` (64-bit) and `armeabi-v7a` (32-bit).
- **16 KB page-size readiness:** All `arm64-v8a` native `.so` files verified `0x4000` (16 KB) ELF `LOAD` segment aligned for Android 15/16/17 devices.
- **Foldables / tablets / config changes:** `android:resizeableActivity="true"`, `rememberSaveable` for route/splash/scan mode/glare state, CameraX `targetRotation` synced to display, and dynamic edge-to-edge status/nav bar polarity.
- **Permission recovery:** `PermissionScreen` detects denied requests and offers an `"Open app settings"` shortcut with automatic `ON_RESUME` re-check.
- **Stripped ROM safety:** Photo Picker launch wrapped in `runCatching` with a user-visible message if unavailable.
- **Predictive back:** `android:enableOnBackInvokedCallback="true"` with Compose `BackHandler` on every secondary route/overlay.

---

## 8. Verified Build & Audit Snapshot (`v1.0.0`)

- **Unit tests:** `22 / 22` passing (`0 fail, 0 err, 0 skip`):
  - `NormalizedQuadTest` (4)
  - `BlurAndRotateTest` (3)
  - `PrintSplitterMathTest` (6)
  - `MediaStorePhotoStoreTest` (4)
  - `SavedLibraryStoreTest` (3)
  - `SettingsStoreTest` (2)
- **Release APK:** `46 MB` (R8 minified + resource shrunk + V2 signed, `zipalign -c -P 16` passed)
- **Debug APK:** `86 MB` (V2 debug signed)
- **`aapt2 dump permissions` (debug & release):** `android.permission.CAMERA` + signature-only `me.ayebee.sop.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`
- **`arm64-v8a` ELF `LOAD` alignment:** all 5 `.so` libraries verified `0x4000` (16 KB)

