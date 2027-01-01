# AyeBee CLIPS — Launch Documentation (`v1.0.0`)

**Full name:** AyeBee CLIPS - Cloud Loathing Image Processing Suite  
**Branding / Launcher label:** `AyeBee CLIPS`  
**Package ID:** `me.ayebee.sop`  
**Launch version:** **`1.0.0`** (`versionCode = 10`)  
**Release date:** December 31, 2026  
**Compatibility:** **Android 13+ (`minSdk = 33`, `targetSdk = 36`, `compileSdk = 37.1`)** — universal **`arm64-v8a` + `armeabi-v7a`** APK (64-bit & 32-bit handsets, tablets, foldables, and 16 KB page-size Android 15–17 devices)

---

## 1. Build Artifacts & Verification

> **What is actually published:** only **`AyeBeeCLIPS-1.0.0-release.apk`**, as a release asset on the [GitHub Releases page](https://github.com/ayebeehub/ayebee-clips/releases/latest). The other rows below are local build outputs kept in the build bundle — they are **not** downloadable from GitHub.

| Artifact | Size | Signing | SHA-256 |
|---|---|---|---|
| `AyeBeeCLIPS-1.0.0-release.apk` *(recommended)* | **46 MB** | V2 Release (`CN=AyeBee CLIPS, O=AyeBee`) — R8 code & resource shrunk | `cadb7bab6f311c1b9fab2abbebbd1e9dac03765a05a177625d6d8c7a0985d1fb` |
| `AyeBeeCLIPS-1.0.0-debug.apk` | **86 MB** | V2 Android Debug | `50a0a29532995579680a5d05c6b07ef7376b8c1162b2393fd7c3aa4f77a09005` *(checksum retained for verification — this debug build is **not published**; download the release APK instead)* |
| `AyeBeeCLIPS-sop-1.0.0-src.tar.gz` | Source + `.git` | Clean repo at `v1.0.0` (no keystore / `local.properties` / APKs / photos) | — |
| `LAUNCH.md` | Docs | Copy of `docs/LAUNCH.md` | — |
| `TECHNICAL.md` | Docs | Copy of `docs/TECHNICAL.md` | — |
| `PRD.md` | Docs | Updated PRD v1.1 (`v1.0.0` launch) | — |

### Release Certificate Fingerprint (`AyeBeeCLIPS-1.0.0-release.apk`)
- **DN:** `CN=AyeBee CLIPS, OU=AyeBee Online, O=AyeBee, C=IN`
- **SHA-256:** `09383348f9a748d2f97b35d1f82f8f620461d05f2c2eec19688959ed4208cae7`
- **SHA-1:** `486db165f2031c1c4c59a55ce1ed5f815144bf40`

> **Signing key note:** The PKCS12 keystore (`ayebee-clips-release.jks`) and `local.properties` are kept strictly outside git and excluded from the source archive. Keep a private backup of the keystore + password if you plan to ship future `v1.1+` updates signed with the same identity.

---

## 2. Automated Verification Summary

| Check | Result |
|---|---|
| Unit tests (`./gradlew testDebugUnitTest`) | **22 / 22 passed** (`0 fail, 0 err, 0 skip`) across 6 suites |
| Release build (`./gradlew assembleRelease`) | **Passed** with R8 minification, resource shrinking & `lintVitalRelease` |
| Debug APK permissions (`aapt2 dump permissions`) | `CAMERA` + signature-only `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (**NO `INTERNET`, NO `ACCESS_NETWORK_STATE`**) |
| Release APK permissions (`aapt2 dump permissions`) | `CAMERA` + signature-only `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (**NO `INTERNET`, NO `ACCESS_NETWORK_STATE`**) |
| CPU ABIs (`native-code`) | `'arm64-v8a' 'armeabi-v7a'` (universal Android 13+ handset coverage) |
| 16 KB ELF page alignment (`arm64-v8a`) | **5 / 5 `.so` libs verified `0x4000`** (`libopencv_java4.so`, `libc++_shared.so`, `libandroidx.graphics.path.so`, `libimage_processing_util_jni.so`, `libsurface_util_jni.so`) |
| `zipalign -c -P 16 -v 4` | **`Verification successful`** |
| Optional hardware flags | `camera.flash` (`required=false`), `camera.autofocus` (`required=false`), `resizeableActivity=true` |

---

## 3. Installation & Upgrade Guide

### Fresh install or switch to `v1.0.0` Release APK *(recommended)*
1. Download **`AyeBeeCLIPS-1.0.0-release.apk`** from the [GitHub Releases page](https://github.com/ayebeehub/ayebee-clips/releases/latest) and check its SHA-256 against the table in section 1.
2. If you previously installed a debug-signed build (`v0.1.0`–`v0.4.0`), **uninstall the old app first** (Android blocks installing a release-signed APK over a debug-signed APK).
   - **Your saved photos in `Pictures/myCLIPS/` stay safely on your phone.** Uninstalling only clears app-private metadata (`settings.json`, unsaved staged batches, and `albums.json`). Finish/save any staged batch before uninstalling.
3. Open the downloaded APK and allow installation from your browser/Files app.
4. Launch **AyeBee CLIPS**, grant **Camera** permission (the only permission requested), and verify your storage folder under **Menu → Settings → Folders**.

### Notes on Debug APK *(not published)*
- **`AyeBeeCLIPS-1.0.0-debug.apk`** uses this build VM's Android Debug certificate (`SHA-256: d5ef0ecb...`). If your previous `v0.4.0` was built with a different debug keystore, Android will also ask you to uninstall `v0.4.0` once. For daily use, **`AyeBeeCLIPS-1.0.0-release.apk`** is strongly recommended (40 MB smaller, faster R8-optimized code, production-signed).

---

## 4. What Changed from `v0.4.0` → `v1.0.0`

Per user confirmation, the **current `v0.4.0` UI/UX is locked** (no liquid-glass / 3D redesign) and **`C8` (auto-fire shutter)** remains excluded. All changes focus on bug fixing, reliability, and universal Android 13–17 compatibility:

### Bug Fixes
1. **Rotated-photo crop mismatch (`FixPhotoScreen`, `ScanModels`):** Previously, cropping a rotated photo (`90°`/`180°`/`270°` or auto-rotated `S3`) applied rotated display coordinates to the unrotated `_orig.jpg` Mat, cutting the wrong area. Added `toDisplaySpace` / `fromDisplaySpace` coordinate transforms.
2. **Double EXIF rotation (`ScanPipeline`):** `ImageDecoder` automatically applies EXIF orientation; skipping the redundant manual `applyExifOrientation` call prevents HEIC/WebP/JPEG fallback decodes from being rotated twice.
3. **Post-save `Rotate` + `Restore` orientation loss (`SavedLibraryStore`, `ScanPipeline`, `BatchManager`):** Persisted `rotationDeg` on `LibraryPhoto` and re-applied it when toggling Restore ON/OFF from `_orig.jpg`.
4. **Live-outline overlay distortion (`ScanScreen`):** Mapped `C6` green detection quads into the exact `FIT_CENTER` preview display rect instead of stretching across letterbox bars.
5. **Share sheet read-permission grants (`AlbumDetailScreen`):** Attached explicit `ClipData` containing all shared URIs to both inner and chooser `ACTION_SEND` / `ACTION_SEND_MULTIPLE` intents for reliable Google Drive / Quick Share / Gmail grants on Android 13–17; added single-photo `"Include originals (_orig)"` option.
6. **Stale photo snapshot & persistence races (`BatchManager`, `BatchStore`, `SavedLibraryStore`, `SettingsStore`):**
   - Re-read latest `StagedPhoto` / `LibraryPhoto` inside `workerScope` so rapid Rotate/Crop/Filter edits never clobber each other.
   - Added `batchEpoch` cancellation so clearing/saving a batch discards stale in-flight jobs instead of resurrecting deleted pages.
   - Serialized all JSON writes on `persistScope` using locked, nanosecond-suffixed unique temp files.
   - Surfaced explicit errors + busy overlay for failed post-save Rotate/Restore/Delete.
7. **Album path traversal & length safety (`MediaStorePhotoStore`):** Stripped leading/trailing dots (blocking `.` / `..`), collapsed whitespace, and clamped folder (`48`) & album (`64`) lengths. Added `"rwt"` → `"wt"` fallback in `overwriteJpeg`.
8. **Album-scoped `_orig.jpg` linking (`SavedLibraryStore`):** Scoped sibling `_orig.jpg` matching by album name and handled `.jpg`/`.JPG`/`.jpeg` case-insensitively.
9. **URI fallback decoder hardening (`UiHelpers`):** Reopened `FileDescriptor` between bounds/pixel passes in Stage 3 (avoids FUSE EOF bugs) and applied 8-tag EXIF orientation in Stages 3 & 4.
10. **Scrollable Album Picker (`ReviewBatchScreen`):** Added scrolling to `AlbumPickerDialog` so large album lists never push the new-album input box off-screen.
11. **Native memory leaks & small-Mat crashes (`ScanPipeline`, `PhotoFilters`, `PhotoRestorer`, `PrintSplitter`):** Released `MatOfByte` buffers & empty `Mat`s, applied `maxDecodeEdge` caps on recrops and post-save edits, guarded empty YUV plane buffers and Mats `< 16 px` / `< 32 px`, and removed dead `AlbumsPreviewDialog` and unused `PrintSplitter` v2 helpers.
12. **Temp-file hygiene (`ScanPipeline`, `BatchManager`):** Added MIME-aware import extensions, partial-import cleanup on error, startup sweep of >1 h orphan files in `staged_shots/`, and cleanup of `last_saved_previews/` when leaving `SavedScreen`.

### Cross-Handset Android 13–17 Compatibility
- **Universal ABIs:** `arm64-v8a` + `armeabi-v7a` (64-bit & older 32-bit Android 13+ handsets).
- **Camera fallback:** Auto-falls back to `DEFAULT_FRONT_CAMERA` on rear-camera-less tablets; retains 2-use-case fallback for budget HALs; syncs `targetRotation`; guards `ProcessCameraProvider` callbacks against disposed state.
- **Configuration changes:** `rememberSaveable` preserves route, splash completion, scan mode, and glare toggle across fold/unfold, tablet rotation, and OS Dark/Light mode switches.
- **Permission recovery:** `PermissionScreen` shows `"Open app settings"` after denial and re-checks camera permission automatically on `ON_RESUME`.
- **Stripped-ROM safety:** Photo Picker launch wrapped in `runCatching` with a clear error banner if unavailable.

---

## 5. On-Device Acceptance Checklist (Airplane Mode ON)

- [ ] Install `AyeBeeCLIPS-1.0.0-release.apk` and grant Camera permission
- [ ] Turn **Airplane Mode ON**
- [ ] **Single mode:** capture a print, verify auto-restore, crop **after** rotating 90°, toggle filters, save
- [ ] **Album page mode:** capture a multi-print page with **Glare: ON** (2–5 shots) and **Glare: OFF** (1 shot); verify `C6` live outlines align with prints on screen
- [ ] **Corners & perspective:** adjust corners on a split print, add/delete a box, apply
- [ ] **Albums gallery:** verify thumbnails & full-screen view load, test post-save **Rotate 90°** followed by **Restore: OFF/ON** (confirm rotation stays intact!)
- [ ] **Multi-select Share & Delete (`T2`):** select 2+ photos, share to Drive/Files (confirm no permission errors), confirm upload completes after exiting Airplane Mode
- [ ] **USB transfer:** plug into laptop and confirm `Pictures/myCLIPS/enhanced/<Album>/` (+ `originals/` when kept) are visible and copy cleanly
- [ ] **Privacy check:** Settings → App info → Permissions shows **Camera** only (no network/storage permissions); exclude `Pictures/myCLIPS/` in Google Photos if keeping scans strictly local

---

## 6. Known Limitations
- **Android 13+ scoped ownership across reinstalls:** Photos created by an earlier debug-signed install remain readable in Gallery/USB, but a fresh release-signed install cannot delete those older rows directly from inside the app — delete old-install photos in your Gallery/Files app if needed.
- **Album rename scope:** Renaming an album updates the in-app label immediately; existing JPEG files stay in their original folder path on disk to avoid creating duplicate files.
- **Glare physics limit:** Specular glare hitting the exact same pixel in 3+ of 5 shots survives a median composite; tilting slightly between shots maximizes removal.
- **12-print page cap:** Automatic splitting caps detections at `12` prints/page (with a popup tip and jump to **Edit corners**).

---

## 7. Contact & Support
**An AyeBee Creation — AyeBee Online portfolio**  
- Website: `https://www.ayebee.online`  
- Telegram: `@ayebee20` (`https://t.me/ayebee20`)  
- X (Twitter): `https://x.com/AyeBee_me`
