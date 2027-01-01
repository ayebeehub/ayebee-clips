<p align="center">
  <img src="docs/assets/banner/social-preview.png" alt="AyeBee CLIPS — 100% offline Android photo print scanner" width="100%" />
</p>

<h1 align="center">AyeBee CLIPS</h1>

<p align="center">
  <strong>Cloud Loathing Image Processing Suite</strong><br/>
  <em>100% offline Android scanner for printed photos &amp; album pages — glare removal, auto-splitting, deterministic restoration, and zero-duplicate albums.</em>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/release-v1.0.0-E4572E?style=flat-square" alt="Release v1.0.0"/>
  <a href="https://github.com/ayebeehub/ayebee-clips/actions/workflows/android-ci.yml"><img src="https://github.com/ayebeehub/ayebee-clips/actions/workflows/android-ci.yml/badge.svg?branch=main" alt="Android CI &amp; Offline Permission Audit"/></a>
  <img src="https://img.shields.io/badge/Android-13%2B%20(API%2033–36)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 13+"/>
  <img src="https://img.shields.io/badge/INTERNET%20permission-NONE-2E9A54?style=flat-square" alt="Zero INTERNET permission"/>
  <img src="https://img.shields.io/badge/OpenCV-4.14.0-5C3EE8?style=flat-square&logo=opencv&logoColor=white" alt="OpenCV 4.14.0"/>
  <img src="https://img.shields.io/badge/Kotlin-2.2.20-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin 2.2.20"/>
  <img src="https://img.shields.io/badge/ABIs-arm64--v8a%20%7C%20armeabi--v7a-4F8FF7?style=flat-square" alt="Universal ABIs"/>
  <img src="https://img.shields.io/badge/tests-22%2F22%20passing-2FA37D?style=flat-square" alt="Tests passing"/>
  <img src="https://img.shields.io/badge/16%20KB%20pages-aligned-81B69D?style=flat-square" alt="16 KB page aligned"/>
</p>

---

## Why AyeBee CLIPS?

Digitizing shoeboxes of 30-year-old prints shouldn't require uploading family memories to a cloud server, paying a subscription, or letting AI redraw people's faces.

**AyeBee CLIPS** runs **100% locally on your Android phone** using deterministic OpenCV processing. There is **no `INTERNET` permission**, no `ACCESS_NETWORK_STATE`, no analytics, no accounts, and no AI hallucination — just sharp, color-balanced scans saved directly to `Pictures/myCLIPS/` for USB transfer or manual sharing via Android's share sheet.

---

## Key Features

- **Album Page & Single Capture Modes** — 1-shot default in both modes, plus an optional **2–5 shot glare-removal burst** using ORB + RANSAC homography alignment and masked median compositing (built for glossy prints, plastic sleeves, and cling-film album pages).
- **Automatic Multi-Print Splitting (`PrintSplitter v3`)** — Detects and perspective-warps up to **12 prints per page** across dark wood, checkered tiles, grass, and textured surfaces using multi-modal Lab background clustering, median-blur Canny, Sobel edge support, and inverted container rejection.
- **Live Camera Assists** — Real-time `C6` photo-border outlines (`"N photos detected"` mapped accurately to the `FIT_CENTER` preview rect), `C7` Laplacian blur warning with one-tap **Retake**, `S3` conservative sideways auto-rotation, flash (`Off / Auto / On`), countdown timer (`Off / 3s / 5s / 10s`), and pinch-to-zoom.
- **Deterministic Restoration & 8 Preset Filters** — Gentle grey-world white balance, Lab luminance stretch scaled to fade level (leaving well-exposed prints natural), mild CLAHE, bilateral denoise, and subtle unsharp mask — plus `Original`, `Auto`, `Warm`, `Cool`, `Vivid`, `Crisp`, `Fade`, `B&W`, and `Sepia`. Nothing invented, no AI face redrawing.
- **Full Non-Destructive Editing** — Live **Before / After wipe slider**, rotation-aware **inline Crop** (`Free / Orig / 3:2 / 4:3 / 1:1`), **4-corner Perspective editor** (convexity-locked, ray-cast tap selection), `Rotate 90°`, and **Keep / Replace originals** per photo, per batch, or per mode.
- **Zero-Duplicate Albums & Gallery** — Live `MediaStore` `content://` URI index (zero duplicate image files, zero storage permissions) backed by a 4-stage Android 13–17 bitmap loader, multi-select **Share / Delete (`T2`)**, `ClipData` share grants, album creation & rename, and post-save in-place **Rotate 90°** & **Restore ON/OFF** (orientation preserved).
- **Zero-Permission Import & Crash-Safe Batching** — Import existing photos via Android's system Photo Picker (`PickMultipleVisualMedia`). Staged pages persist across app restarts/process death.
- **Offline Design & Customization** — Bundled offline **Medula One** font, bold sans-serif `AyeBee CLIPS` wordmark, **System / Dark / Light** theme, top-only hamburger dropdown navigation, and Telegram-style Settings (**General | Folders | Security**) with independent `Album page` and `Single` defaults.

---

## Screenshots

> *Note: Previews below are rendered from the exact `v1.0.0` Compose palettes, bundled `Medula One` typeface, real app logo/icon, and layout using synthetic 1990s film sample scenes (no personal photos). See [docs/SCREENSHOTS.md](docs/SCREENSHOTS.md) to replace with live device captures.*

<table>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/01-splash.png" width="210" alt="Splash screen"/><br/><sub><b>Splash Screen</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/02-scan-album.png" width="210" alt="Live camera scanner"/><br/><sub><b>Scan (C6 outlines &amp; glare guide)</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/03-review-batch.png" width="210" alt="Review batch"/><br/><sub><b>Review Batch &amp; Originals</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/04-fix-photo.png" width="210" alt="Fix photo before/after"/><br/><sub><b>Before/After &amp; 8 Filters</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/05-corners.png" width="210" alt="Corners and perspective editor"/><br/><sub><b>Corners &amp; Perspective</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/06-albums.png" width="210" alt="Albums home"/><br/><sub><b>Zero-Duplicate Albums</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/07-album-detail.png" width="210" alt="Album detail multi-select"/><br/><sub><b>Multi-Select Share &amp; Delete</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/08-settings.png" width="210" alt="Telegram-style Settings"/><br/><sub><b>Settings (Decoupled Modes)</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/09-about-privacy.png" width="210" alt="About and Privacy Policy"/><br/><sub><b>About &amp; Privacy Policy</b></sub></td>
  </tr>
</table>

---

## Architecture & Pipeline

<p align="center">
  <img src="docs/assets/diagrams/pipeline-architecture.svg" alt="AyeBee CLIPS on-device processing pipeline diagram" width="100%" />
</p>

### Storage Layout (`Pictures/myCLIPS/` default)
```text
Pictures/myCLIPS/
├── enhanced/<Album>/<Album>_YYYYMMDD-HHMMSS-NN.jpg
├── originals/<Album>/<Album>_YYYYMMDD-HHMMSS-NN_orig.jpg      # optional (Keep originals)
└── originals/pages/<Album>/<Album>_YYYYMMDD-HHMMSS_page.jpg   # optional (Keep originals)
```
All saved JPEGs are re-encoded straight from OpenCV `Mat`s with **zero EXIF / GPS metadata**. Root folder presets (`myCLIPS`, `AyeBeeCLIPS`, `ScanOldPhotos`, or custom) and JPEG quality (`85 / 92 / 95 / 100`) are configurable in **Settings → Folders**.

---

## Privacy & Permissions Audit

Every built APK is verified with `aapt2 dump permissions`:

```text
package: me.ayebee.sop
uses-permission: name='android.permission.CAMERA'
permission: me.ayebee.sop.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION
uses-permission: name='me.ayebee.sop.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'
```

- **No `INTERNET` permission**
- **No `ACCESS_NETWORK_STATE` permission** (explicitly stripped from CameraX's transitive `media3-common` via `tools:node="remove"`)
- **No storage permissions** (uses scoped `MediaStore` + Android's zero-permission Photo Picker)
- **`android:allowBackup="false"`**
- Read the full policy in [PRIVACY.md](PRIVACY.md) and threat model in [SECURITY.md](SECURITY.md).

---

## Installation (`v1.0.0`)

1. Download **`AyeBeeCLIPS-1.0.0-release.apk`** (46 MB, universal `arm64-v8a` + `armeabi-v7a`, R8 shrunk) from the [Releases page](https://github.com/ayebeehub/ayebee-clips/releases/latest).
2. If upgrading from an older debug-signed build (`v0.1.0`–`v0.4.0`), save any staged batch first and uninstall the old build once. Your saved photos in `Pictures/myCLIPS/` remain untouched.
3. Sideload the APK on any **Android 13+ (API 33+)** device and grant **Camera** permission.
4. *(Optional)* In your gallery/cloud backup app (e.g., Google Photos), exclude `Pictures/myCLIPS/` if you want scans strictly local.

---

## Building from Source

### Requirements
- JDK **21**
- Android SDK with `platforms;android-37.1` and `build-tools;37.0.0`
- Gradle wrapper **9.6.0** (included)

### Steps
```bash
# 1. Configure SDK (and optional release keystore)
cp local.properties.example local.properties
# Edit local.properties to set sdk.dir=/path/to/android-sdk

# 2. Run JVM unit tests (22 tests across 6 suites)
./gradlew testDebugUnitTest

# 3. Build debug APK
./gradlew assembleDebug

# 4. Build R8-shrunk release APK
./gradlew assembleRelease

# 5. Mandatory offline permission audit
$ANDROID_HOME/build-tools/37.0.0/aapt2 dump permissions \
  app/build/outputs/apk/release/app-release.apk
```

Release signing reads credentials from `local.properties` or environment variables (`AYEBEE_KEYSTORE_PATH`, `AYEBEE_KEYSTORE_PASS`, `AYEBEE_KEY_ALIAS`, `AYEBEE_KEY_PASS`). Never commit `local.properties`, keystores, APKs, or real scans.

---

## Documentation

| Document | Contents |
|---|---|
| [PRD.md](PRD.md) | Full Product Requirements Document (`v1.1` / launched `v1.0.0`) & §16 change log |
| [docs/LAUNCH.md](docs/LAUNCH.md) | Release artifacts, SHA-256 checksums, install/upgrade guide, airplane-mode checklist |
| [docs/TECHNICAL.md](docs/TECHNICAL.md) | Architecture, imaging algorithms, concurrency, persistence, OEM compatibility |
| [docs/SCREENSHOTS.md](docs/SCREENSHOTS.md) | Screenshot catalog & instructions for dropping in live device captures |
| [CHANGELOG.md](CHANGELOG.md) | Version-by-version release history (`v0.1.0-m1` → `v1.0.0`) |
| [PRIVACY.md](PRIVACY.md) | Offline privacy commitment & contact info |
| [SECURITY.md](SECURITY.md) | Security guarantees, permission audit, and disclosure policy |
| [CONTRIBUTING.md](CONTRIBUTING.md) | Contribution rules (preserving offline-only invariants) |
| [CLAUDE.md](CLAUDE.md) | Quick reference of locked engineering rules for developers & coding agents |

---

## Tech Stack

- **UI & Language:** Kotlin `2.2.20`, Jetpack Compose BOM `2026.11.01`, Material 3, bundled `Medula One`
- **Build:** Gradle `9.6.0`, AGP `9.5.0`, R8 minification & resource shrinking, `compileSdk 37.1`, `minSdk 33`, `targetSdk 36`
- **Camera & Imaging:** CameraX `1.7.0`, OpenCV `4.14.0` (`arm64-v8a` + `armeabi-v7a`, 16 KB ELF aligned)
- **Persistence & Storage:** Android `MediaStore`, app-private atomic JSON (`MiniJson` + `org.json`)
- **Testing:** JUnit `4.13.2` (22/22 passing)

---

## License & Credits

**An AyeBee Creation** — Part of the **AyeBee Online** portfolio.

- **Co-developed with Gemini Helium** — Google DeepMind's model, used as the pair-programming partner across the `v1.0.0` build (design, pipeline algorithms, hardening and docs). It is a development-time collaborator only: the app itself has no model, no SDK and no `INTERNET` permission.
- Website: [www.Ayebee.online](https://www.ayebee.online)
- Telegram: [@ayebee20](https://t.me/ayebee20)
- X (Twitter): [@AyeBee_me](https://x.com/AyeBee_me)

Released under the [MIT License](LICENSE) — free to download, build, fork, redistribute and use, commercially or otherwise.
