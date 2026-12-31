# Privacy Policy

**AyeBee CLIPS**  
*Effective: December 31, 2026*

## 1. Zero Data Collection
AyeBee CLIPS operates **100% offline** on your device. We do not collect, store, sell, or transmit your photos, personal information, usage analytics, crash logs, or device identifiers to any server or third party. There are no accounts, ads, or cloud SDKs.

## 2. Permissions Used
The app requests only the **`CAMERA`** runtime permission to scan printed photographs. `INTERNET` and `ACCESS_NETWORK_STATE` permissions are explicitly excluded from the built APK. Importing existing photos uses Android's zero-permission system Photo Picker (`PickMultipleVisualMedia`).

## 3. On-Device Storage & Metadata
All image alignment, splitting, cropping, filtering, and restoration run locally on your phone using deterministic OpenCV processing (no AI redrawing). Saved JPEGs are stripped of GPS/location EXIF metadata and saved to your chosen folder under `Pictures/` (default: `Pictures/myCLIPS/`). Android cloud backup is disabled (`android:allowBackup="false"`). You may choose during review whether to keep or replace `_orig` and `_page` copies.

## 4. Third-Party Apps & Links
Uploading or sharing scans happens only when you explicitly pick another app via Android's share sheet. Gallery or cloud backup apps installed on your phone operate under their own policies — exclude your scan folder there if you want scans strictly local. Tapping external links (portfolio or contact links) hands off to your phone's external app or browser via standard Android intents.

## 5. Data Deletion
Unsaved staged scans can be cleared anytime in **Settings → Folders**. Saved scans remain in your `Pictures/` folder until you delete them from inside the app or from your phone's gallery or file manager.

## 6. Contact Person
For questions, feedback, or privacy concerns regarding AyeBee CLIPS, contact **AyeBee**:

- Telegram: [@ayebee20](https://t.me/ayebee20)
- X (Twitter): [@AyeBee_me](https://x.com/AyeBee_me)
- Portfolio: [www.Ayebee.online](https://www.ayebee.online)
