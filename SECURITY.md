# Security Policy

## Core Security & Privacy Invariants

AyeBee CLIPS is built to guarantee complete offline isolation:

1. **No network access:** Neither `INTERNET` nor `ACCESS_NETWORK_STATE` is present in debug or release APKs (automatically audited via `aapt2 dump permissions` in CI).
2. **Minimal permission surface:** Only `android.permission.CAMERA` is requested at runtime (+ AndroidX signature-only `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`).
3. **No backup leakage:** `android:allowBackup="false"` prevents Android Auto Backup / cloud device transfer from copying staged scans off-device.
4. **Metadata stripping:** All exported JPEGs are re-encoded from OpenCV BGR `Mat` buffers with no EXIF/GPS tags.
5. **Path-traversal protection:** Folder and album names strip unsafe characters (`/ \ : * ? " < > |`), reject `.` / `..`, collapse whitespace, and clamp lengths.
6. **Zero third-party telemetry:** No crash reporting, analytics, ad SDKs, remote font fetches, or cloud APIs.

## Supported Versions

| Version | Supported |
|---|---|
| `1.0.x` | Yes |
| `< 1.0.0` | No (upgrade to `1.0.0`) |

## Reporting a Vulnerability

Please report security issues (especially any regression introducing network permissions, unintended metadata leakage, path traversal, or permission escalation) privately to **AyeBee**:

- Telegram: [@ayebee20](https://t.me/ayebee20)
- X (Twitter): [@AyeBee_me](https://x.com/AyeBee_me)

Include the app version, Android version/device model, and steps to reproduce. Do **not** include personal photographs in reports.
