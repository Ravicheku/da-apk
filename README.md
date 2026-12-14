# TIU DC – Delivery Boy Android APK Project

This archive contains a complete native Android WebView wrapper around your `index.html`, including:
- **Native WhatsApp Image Sharing Bridge**: Intercepts `navigator.share({ files })` in Android WebView so the generated EOD report PNG shares directly via Android's share sheet / WhatsApp.
- **CSV & JSON Backup Export Bridge**: Exports files directly via Android `FileProvider`.
- **Persistent `localStorage`**: Keeps daily reports, delivery boy names, and Google Apps Script sync URL saved across app restarts.
- **Release Signing Config + GitHub Actions Workflow**:
  1. **Zero-setup cloud build (GitHub)**: Push this folder to a GitHub repository -> open **Actions** -> download `TIU-DC-Delivery-Signed-APK`.
  2. **Local Android Studio / CLI build**: Open this folder in Android Studio -> **Build > Generate Signed Bundle / APK**, or run `./gradlew assembleRelease`.
