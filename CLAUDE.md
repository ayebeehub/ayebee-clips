# CLAUDE.md — AyeBee CLIPS (`v1.0.0`)

Full name: **AyeBee CLIPS - Cloud Loathing Image Processing Suite**. Branding / launcher label: **AyeBee CLIPS** only. Package ID remains `me.ayebee.sop`. Default USB storage path is **`Pictures/myCLIPS/`** (presets also include `AyeBeeCLIPS` and `ScanOldPhotos`).

Summary of locked decisions and constraints. Source of truth: [PRD.md](PRD.md). Technical deep-dive: [docs/TECHNICAL.md](docs/TECHNICAL.md). Launch guide: [docs/LAUNCH.md](docs/LAUNCH.md).

## Non-negotiable rules
- **100% offline, on-device processing.** No `INTERNET` permission (and no `ACCESS_NETWORK_STATE`) in the merged manifest or built APK. Verify every built APK with `aapt2 dump permissions`.
- **Only runtime permission requested:** `CAMERA`. (AndroidX/Compose adds a signature-only `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`; `androidx.media3:media3-common` via CameraX `1.7.0` tries to merge `ACCESS_NETWORK_STATE`, which is stripped with `tools:node="remove"`.)
- **Zero-permission import:** Existing phone photos may be imported via Android's system Photo Picker (`PickMultipleVisualMedia`), which requires no storage permission.
- **`android:allowBackup="false"`.** No analytics, crash reporting, cloud SDKs, or network libraries.
- **Cloud drive transfer** happens only via the Android share sheet (`ACTION_SEND` / `ACTION_SEND_MULTIPLE` with `ClipData` URI grants).
- **Deterministic processing only:** Restoration, crop, and the 8 preset filters use deterministic OpenCV adjustments (`PhotoRestorer.kt`, `PhotoFilters.kt`). No AI face restoration, no redrawing, nothing invented.
- **Keep originals next to enhanced copies** under `Pictures/myCLIPS/` by default (opt-in Replace per photo/batch or per mode in Settings):
  - `enhanced/<Album>/<Album>_YYYYMMDD-HHMMSS-NN.jpg`
  - `originals/<Album>/<Album>_YYYYMMDD-HHMMSS-NN_orig.jpg`
  - `originals/pages/<Album>/<Album>_YYYYMMDD-HHMMSS_page.jpg`
  - Default JPEG quality 95 (configurable 85/92/95/100), no GPS metadata, page-capture timestamp shared across crops from the same page (`-01`, `-02`, ...).
- **Privacy in git:** Never commit real photos, test scans, APKs, keystores, signing keys, or `local.properties`. This repository is **public and MIT-licensed**: anyone may download, build, fork and use the app freely. Keep the code shareable — the thing that stays private is your own data (photos, scans, keys, `local.properties`), never the source.

## Technical stack (PRD §11)
- **Language & UI:** Kotlin (`2.2.20` via AGP `9.5.0` built-in Kotlin + Compose Compiler plugin), Jetpack Compose BOM `2026.11.01` (`compileSdk 37.1`, `minSdk 33` [Android 13+], `targetSdk 36`), Gradle `9.6.0`.
- **Font & Theme:** Bundled offline **Medula One** (`res/font/medula_one.ttf`) via `SopTheme.kt` (`AyeBeeTheme`), with **System / Dark / Light** modes (defaults to System). The `AyeBee CLIPS` wordmark keeps its original bold sans-serif styling (`#F8F0D2` + `#81B69D`).
- **Navigation:** No bottom navigation bar; top-left hamburger dropdown only (+ `ScanScreen` shutter bar tray/`Done`).
- **Camera:** CameraX `1.7.0`, requesting highest available still resolution (`ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY` + `CAPTURE_MODE_MAXIMIZE_QUALITY`), `ImageAnalysis` for live outlines (`C6`) mapped to exact `FIT_CENTER` preview rect, safe 2-use-case fallback, front-camera fallback, `targetRotation` sync.
- **Imaging:** OpenCV `4.14.0` (`org.opencv:opencv:4.14.0`), universal APK bundling **`arm64-v8a` + `armeabi-v7a`** (all `arm64-v8a` `.so` libs 16 KB ELF aligned).
- **Storage:** `MediaStore` for photos (incl. in-place overwrite via `"rwt"`/`"wt"` fallback); app-private storage (`filesDir/batch/`, `batch_state.json`, `albums.json`, `saved_library.json`, `settings.json`).
- **Release build:** R8 shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`), external PKCS12 keystore configured via `local.properties` or env vars (`AYEBEE_KEYSTORE_PATH`, `AYEBEE_KEYSTORE_PASS`, `AYEBEE_KEY_ALIAS`, `AYEBEE_KEY_PASS`).

## Launch release (`v1.0.0`, `versionCode = 10`)
- Locked current UI/UX (Milestone 4 liquid-glass / 3D redesign skipped by user preference).
- `C8` (P2 auto-fire shutter) intentionally excluded from v1.0.
- Full bug-hunt & Android 13–17 cross-handset hardening complete: rotated-photo crop transforms, `ImageDecoder` double-EXIF fix, post-save `Rotate` + `Restore` rotation preservation, `FIT_CENTER` live quad alignment, `ClipData` share grants, `batchEpoch` & serialized persistence races, stale edit snapshot fix, orphan temp-file sweep, scrollable album picker, `rememberSaveable` config-change state, permanent camera permission recovery, `sanitizeAlbumName` dot-traversal/length guards, dead code removed.

## Build & verify commands
- Unit tests: `./gradlew testDebugUnitTest`
- Debug APK (in-place upgrade over `v0.1.0–v0.4.0`): `./gradlew assembleDebug`
- Release APK (R8 shrunk, release-signed): `./gradlew assembleRelease`
- Verify APK permissions (must contain NO `INTERNET` or `ACCESS_NETWORK_STATE`):
  `$ANDROID_HOME/build-tools/37.0.0/aapt2 dump permissions app/build/outputs/apk/release/app-release.apk`
