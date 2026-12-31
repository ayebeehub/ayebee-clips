# Contributing to AyeBee CLIPS

Thank you for contributing to **AyeBee CLIPS**! Before opening a pull request, please review our non-negotiable rules.

## Non-Negotiable Constraints
1. **100% offline, on-device processing:** Never add `INTERNET`, `ACCESS_NETWORK_STATE`, analytics, crash reporting, remote font fetching, or cloud SDKs.
2. **Minimal permissions:** `CAMERA` is the only runtime permission requested. Imports must use Android's zero-permission Photo Picker; sharing must use Android's share sheet.
3. **Deterministic OpenCV imaging only:** Do not add generative AI face restoration, redrawing, or hallucinated pixels.
4. **Keep `PRD.md` §16 updated:** Record any behavior deviation, design decision, or architectural change with its date and reason.
5. **Privacy in git:** Never commit real photos, test scans, APKs, keystores, signing keys, or `local.properties`.

## Local Development Checks
Run all three checks before submitting a PR:

```bash
# Unit tests
./gradlew testDebugUnitTest

# Debug APK build
./gradlew assembleDebug

# Permission audit (must print CAMERA + DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION ONLY)
$ANDROID_HOME/build-tools/37.0.0/aapt2 dump permissions \
  app/build/outputs/apk/debug/app-debug.apk
```

## Pull Request Checklist
- Clear description of the bug/feature and why it's needed.
- Unit tests added for pure-Kotlin logic changes (`model/`, `pipeline/*Math`, `storage/`).
- Verified on Android 13+ (note device model and Android version in PR description).
- No unused dependencies added (prefer pure Kotlin helpers like `MiniJson` where appropriate).
