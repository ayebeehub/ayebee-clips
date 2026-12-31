# Changelog

All notable changes to **AyeBee CLIPS** (`me.ayebee.sop`) are documented in this file.

## [1.0.0] — 2026-12-31 *(versionCode 10 — Official Launch)*

Official launch build locking the current UI/UX (Milestone 4 liquid-glass/3D styling skipped by user choice; `C8` auto-shutter excluded), expanding compatibility across **Android 13–17** handsets, enabling R8 shrinking, and completing a full codebase bug hunt.

### Fixed
- **Rotated-photo crop mismatch:** Added `NormalizedCropRect.toDisplaySpace` / `fromDisplaySpace` so cropping after rotating (`90°`/`180°`/`270°` or `S3` auto-rotate) crops the exact visible region.
- **Double EXIF rotation:** Skipped manual `applyExifOrientation` when `ImageDecoder` succeeds (it applies EXIF automatically).
- **Post-save `Rotate` + `Restore` rotation loss:** Persisted `rotationDeg` on `LibraryPhoto` and re-applied it when toggling Restore ON/OFF from `_orig.jpg`.
- **Live-outline overlay alignment:** Mapped `C6` green detection quads into the exact `FIT_CENTER` preview rect in `ScanScreen`.
- **Share sheet URI grants:** Attached explicit `ClipData` containing all shared URIs on both inner and chooser `ACTION_SEND` / `ACTION_SEND_MULTIPLE` intents; added single-photo `"Include originals (_orig)"` option.
- **Concurrency & persistence races:** Re-read latest photo snapshot inside `workerScope` on edits; added `batchEpoch` cancellation on `clearStagedBatch` / `commitBatch`; serialized JSON writes on `persistScope` with locked unique temp files; surfaced failed rotate/restore/delete errors + busy overlay.
- **Storage & filename safety:** Blocked `.` / `..` traversal and clamped folder (`48`) / album (`64`) lengths in `MediaStorePhotoStore`; added `"rwt"` → `"wt"` overwrite fallback; scoped sibling `_orig.jpg` linking by album with case-insensitive `.jpg`/`.jpeg` matching.
- **URI fallback decoder:** Reopened `FileDescriptor` between bounds and pixel passes in Stage 3 and applied 8-tag EXIF orientation in Stages 3 & 4.
- **Scrollable Album Picker:** Added scroll + max height to `AlbumPickerDialog` so large album lists never hide the new-album input box.
- **Memory & cleanup:** Released native `MatOfByte` buffers, added `maxDecodeEdge` caps on recrops/post-save edits, guarded empty YUV planes and tiny Mats, added MIME-aware import extensions, partial-import cleanup, startup orphan sweep, and `last_saved_previews` cleanup.
- **Cleanup:** Removed unused `AlbumsPreviewDialog` and legacy `PrintSplitter` v2 helpers.

### Added / Changed
- Universal **`arm64-v8a` + `armeabi-v7a`** ABI support (all 5 `arm64-v8a` `.so` libs verified 16 KB / `0x4000` ELF aligned).
- Release build type with **R8 minification + resource shrinking** (`46 MB` universal release APK) and external PKCS12 signing support.
- `rememberSaveable` route/splash/mode/glare persistence across foldables, tablets, rotation, and OS theme toggles.
- `DEFAULT_FRONT_CAMERA` fallback, `targetRotation` sync, `ProcessCameraProvider` dispose guards, `camera.flash`/`camera.autofocus` marked optional, `resizeableActivity="true"`.
- Photo Picker `ActivityNotFoundException` guard and Camera permission `"Open app settings"` recovery + `ON_RESUME` re-check.
- Added `docs/LAUNCH.md`, `docs/TECHNICAL.md`, and GitHub community/CI files.
- Expanded unit test suite to **22/22 passing**.

## [0.4.0] — 2026-12-31 *(versionCode 9)*
- Bumped `minSdk` to `33` (Android 13+), enabled predictive back (`enableOnBackInvokedCallback="true"`), dynamic RAM-based decode caps, `ImageDecoder` (`ALLOCATOR_SOFTWARE`), all 8 EXIF orientations, `zoomState.observe(lifecycleOwner)`.
- Decoupled `Settings → General` capture toggles into independent `ModeSettings` for **Album page** and **Single** modes with zero-dependency `MiniJson` persistence and legacy key migration.
- Upgraded `rememberDecodedUriBitmap` to a 4-stage Android 13+ decoder chain with `IS_PENDING = 0` filtering and sibling `_orig.jpg` linking.
- Added **Flash** (`Off / Auto / On`) and **Countdown timer** (`Off / 3s / 5s / 10s`) controls on `ScanScreen`.
- Added M4 functional features: `C6` live outlines + `"N photos detected"`, `C7` blur warning + one-tap `Retake`, `S3` conservative sideways auto-rotate, `T2` multi-select Share/Delete, and post-save in-place Rotate 90° & Restore toggle.

## [0.3.2-md] — 2026-12-31
- Built zero-duplicate `MediaStore` **Albums & Gallery** screens (`SavedLibraryStore`, `AlbumsScreen`, `AlbumDetailScreen`).
- Added Album-mode-only 5-shot glare guide, clickable **Review →** nudge banner, pinch-to-zoom, and `"Keep original copies by default"` setting.

## [0.3.1-md] — 2026-12-31
- Added per-photo and batch-wide **Keep / Replace** controls for originals (`_orig.jpg`, `_page.jpg`).
- Removed bottom navigation bar across all screens (top-left hamburger dropdown only).
- Renamed Settings tab `"Chat & UI"` → `"General"`.
- Added in-app scrollable **Privacy Policy** popup in `AboutScreen`.

## [0.3.0-md] — 2026-12-31
- Switched default storage folder to `Pictures/myCLIPS/`.
- Added **System / Dark / Light** theme toggle and bundled offline **Medula One** typography (keeping bold sans-serif `AyeBee CLIPS` wordmark).
- Redesigned Settings into Telegram-inspired grouped cards (**Chat & UI | Folders | Security**).
- Upgraded `FixPhotoScreen` with inline **Crop**, **Perspective**, and **8 deterministic preset filters**.
- Fixed `CornersScreen` corner-jumping bug via stable `uid`s, synchronous drag lock, ray-cast tap selection, and convexity checks.
- Upgraded `PrintSplitter` to **v3** (`PrintSplitterMath.kt`) with multi-modal Lab background clustering and texture-energy contrast.

## [0.2.3-m2] — 2026-12-31
- Added 3-second splash screen, wordmark header, Settings, and About screens.

## [0.2.2-m2] — 2026-12-31
- `PrintSplitter` v2: fixed dark-wood 5-photo split, added inverted container rejection, 12-photo cap, and `SplitNoticeDialog` popups.

## [0.2.1-m2] — 2026-12-28
- Rebranded to **AyeBee CLIPS** (*Cloud Loathing Image Processing Suite*) with twilight app icon variant.

## [0.2.0-m2] — 2026-12-28
- 1-shot default in both modes, zero-permission Photo Picker `Import`, persistent batching, Review, Fix Photo with before/after slider, and Corners view.

## [0.1.0-m1] — 2026-12-28
- Initial offline slice: CameraX capture, glare merge, print split, deterministic restoration, `MediaStore` save, and zero-`INTERNET` APK audit.
