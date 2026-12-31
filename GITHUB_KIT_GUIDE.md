# GitHub Repository Setup Kit Guide

Everything in this archive is ready to push directly to a **new GitHub repository** — zero secrets, zero keystores, zero `local.properties`, zero APKs, and zero personal photos are included.

> **Privacy reminder (`PRD.md` §10):** The published repository is **public and MIT-licensed** — anyone may download, build, fork and use it. What stays private is your own data: real scans, keystores, `local.properties` and VM-specific paths are excluded from this kit and must never be committed.

---

## 1. Recommended Repository Settings

- **Repository name:** `AyeBee-CLIPS`
- **Description:** `100% offline Android photo print & album-page scanner — glare removal, auto-splitting, deterministic OpenCV restoration, and zero-duplicate albums. Zero INTERNET permission.`
- **Website:** `https://www.ayebee.online`
- **Topics / Tags:**
  `android`, `kotlin`, `jetpack-compose`, `camerax`, `opencv`, `offline-first`, `privacy`, `photo-scanner`, `glare-removal`, `document-scanner`, `mediastore`, `android-13`, `no-internet`
- **Social Preview Image (Repo Settings → General → Social preview):**
  Upload `docs/assets/banner/social-preview.png` (`1280 × 640`).

---

## 2. Publishing Steps

### Option A — Quick upload / new git repo (clean initial commit)
1. Create a new repository on GitHub named **`AyeBee-CLIPS`** (leave "Add a README / .gitignore / license" **unchecked** — they are already included here).
2. Extract this zip, open a terminal inside `AyeBee-CLIPS/`, and run:
   ```bash
   git init -b main
   git add .
   git commit -m "Initial launch release: AyeBee CLIPS v1.0.0"
   git tag v1.0.0
   git remote add origin https://github.com/<your-username>/AyeBee-CLIPS.git
   git push -u origin main --tags
   ```

### Option B — Keep full `v0.1.0 → v1.0.0` commit history
If you want all 10 historical commits from development, clone/extract `AyeBeeCLIPS-sop-1.0.0-src.tar.gz` (from Drive `Antigravity/`), copy the new kit files (`README.md`, `LICENSE`, `CHANGELOG.md`, `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, `PRIVACY.md`, `SECURITY.md`, `RELEASE_NOTES_v1.0.0.md`, `local.properties.example`, `.github/`, and `docs/assets/` + `docs/SCREENSHOTS.md`) into it, commit, and push to GitHub.

---

## 3. Creating the `v1.0.0` GitHub Release
1. On GitHub, go to **Releases → Draft a new release**.
2. Choose tag **`v1.0.0`**, title: **`AyeBee CLIPS v1.0.0 — Official Launch`**.
3. Copy-paste the contents of **`RELEASE_NOTES_v1.0.0.md`** into the release description.
4. Attach **`AyeBeeCLIPS-1.0.0-release.apk`** (46 MB) to the **GitHub Release** as an asset — never to the repo tree. *(APKs are intentionally excluded from git/this zip so the repo stays lightweight; the debug build is not published.)*
5. Click **Publish release**.

---

## 4. Optional Customization Before Pushing
- **License:** Included `LICENSE` is **MIT**. Replace it with GPLv3, Apache-2.0, or a proprietary notice if preferred.
- **Screenshots:** `docs/assets/screenshots/*.png` are faithful 2× Retina UI previews built with the real logo, icon, Medula One font, and synthetic 1990s film scenes. Swap in live OnePlus 15 captures anytime by overwriting the same filenames (see `docs/SCREENSHOTS.md`).
- **Delete this guide before pushing** (or keep it — it doesn't hurt either way!).

---

## 5. What's Inside This Consolidated Zip
```text
AyeBee-CLIPS/
├── .github/
│   ├── ISSUE_TEMPLATE/ (bug_report.yml, feature_request.yml, config.yml)
│   ├── workflows/android-ci.yml      # Runs tests, builds APK & enforces zero-INTERNET audit
│   └── PULL_REQUEST_TEMPLATE.md
├── app/                              # Complete Android source (Kotlin, Compose, OpenCV, tests, res)
├── gradle/                           # Gradle 9.6.0 wrapper & version catalog
├── docs/
│   ├── LAUNCH.md                     # Launch & verification guide (paths sanitized)
│   ├── TECHNICAL.md                  # Full architecture & imaging pipeline reference
│   ├── SCREENSHOTS.md                # Visual asset catalog
│   └── assets/
│       ├── banner/social-preview.png # 1280×640 GitHub social preview / README hero
│       ├── branding/                 # ayebee_clips_logo.webp & app_icon.png
│       ├── diagrams/pipeline-architecture.svg
│       └── screenshots/              # 9 Retina UI preview screenshots (01..09)
├── README.md                         # Polished GitHub landing page
├── PRD.md                            # Updated Product Requirements Document
├── CHANGELOG.md                      # Full release history (v0.1.0-m1 → v1.0.0)
├── PRIVACY.md                        # Standalone offline privacy policy
├── SECURITY.md                       # Threat model & disclosure contact
├── CONTRIBUTING.md                   # Contribution rules & local audit steps
├── CODE_OF_CONDUCT.md                # Community standards
├── LICENSE                           # MIT License (customizable)
├── RELEASE_NOTES_v1.0.0.md           # Copy-paste GitHub Release body
├── CLAUDE.md                         # Engineering invariants quick reference
├── GITHUB_KIT_GUIDE.md               # This setup guide
├── local.properties.example          # Safe SDK & signing template (no secrets)
├── photo-scanner-mockup.html         # Original locked design reference
├── .gitignore
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradlew
└── gradlew.bat
```
