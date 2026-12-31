# AyeBee CLIPS `v1.0.0` — Official Launch Release

**Cloud Loathing Image Processing Suite** (`me.ayebee.sop` • `versionCode = 10`)

The first official launch release of **AyeBee CLIPS** — a 100% offline Android scanner for printed photos and album pages, built with Kotlin, Jetpack Compose, CameraX `1.7.0`, and OpenCV `4.14.0`.

## Highlights
- **100% offline verified:** Zero `INTERNET` and zero `ACCESS_NETWORK_STATE` permissions (audited via `aapt2 dump permissions`). Requests `CAMERA` only.
- **Universal Android 13–17 support:** `minSdk = 33`, `targetSdk = 36`, `compileSdk = 37.1`, bundling both `arm64-v8a` and `armeabi-v7a` (all 5 `arm64-v8a` `.so` libs verified 16 KB / `0x4000` ELF aligned).
- **R8-shrunk release APK (`46 MB`):** Over 40 MB smaller than the debug build while supporting both 64-bit and 32-bit Android 13+ handsets.
- **Full print-scanning suite:** 1-shot & 2–5 shot glare-removal bursts, `PrintSplitter v3` (up to 12 prints/page), `C6` live outlines (exact `FIT_CENTER` alignment), `C7` blur warning + one-tap Retake, `S3` conservative sideways auto-rotate, deterministic restoration + 8 preset filters, before/after wipe slider, rotation-aware crop, 4-corner perspective editor, zero-duplicate `MediaStore` albums, multi-select Share/Delete (`T2`) with `ClipData` grants, and Telegram-style decoupled settings.

## Key Bug Fixes in `v1.0.0`
- Fixed rotated-photo inline crop cutting the wrong region (`toDisplaySpace` / `fromDisplaySpace`).
- Fixed `ImageDecoder` double-EXIF rotation on fallback decodes.
- Fixed post-save `Rotate 90°` + `Restore` toggle losing user rotation.
- Fixed `FIT_CENTER` live-outline overlay stretching on tall/foldable screens.
- Added `ClipData` URI read grants to all `ACTION_SEND` / `ACTION_SEND_MULTIPLE` share intents.
- Fixed stale edit snapshots, `clearStagedBatch()` races (`batchEpoch`), concurrent JSON write races, dot-traversal album names, FD reuse in URI fallback decoding, non-scrollable `AlbumPickerDialog`, and native `MatOfByte` leaks.
- Added `rememberSaveable` config-change state persistence, front-camera fallback, `targetRotation` sync, permanent Camera permission `"Open app settings"` recovery, and orphan temp-file cleanup.

## Assets & Checksums
| File | Size | SHA-256 |
|---|---|---|
| `AyeBeeCLIPS-1.0.0-release.apk` *(recommended)* | 46 MB | `cadb7bab6f311c1b9fab2abbebbd1e9dac03765a05a177625d6d8c7a0985d1fb` |
| `AyeBeeCLIPS-1.0.0-debug.apk` | 86 MB | `50a0a29532995579680a5d05c6b07ef7376b8c1162b2393fd7c3aa4f77a09005` *(checksum retained for verification — this debug build is **not published**; use the release APK)* |

## Upgrading from `v0.1.0`–`v0.4.0`
Save any staged batch first, uninstall the old debug-signed build once, then install **`AyeBeeCLIPS-1.0.0-release.apk`**. Your saved photos in `Pictures/myCLIPS/` remain safely on your device.

## Verification
- `22 / 22` JVM unit tests passing (`0 fail, 0 err, 0 skip`)
- `zipalign -c -P 16 -v 4` — `Verification successful`
- `aapt2 dump permissions` — `CAMERA` + signature-only `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`
