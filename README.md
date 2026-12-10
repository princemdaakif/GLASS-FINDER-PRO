# Glass Finder

<p align="left">
  <a href="https://github.com/princemdaakif/GLASS-FINDER-PRO/releases/latest">
    <img src="https://img.shields.io/github/v/release/princemdaakif/GLASS-FINDER-PRO?style=for-the-badge&label=Latest%20Release&color=FF5A36" alt="Latest Release" />
  </a>
  <img src="https://img.shields.io/badge/Platform-Android-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Platform Android" />
  <img src="https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Min%20SDK-24-22C55E?style=for-the-badge" alt="Min SDK 24" />
  <img src="https://img.shields.io/badge/Target%20SDK-35-0EA5E9?style=for-the-badge" alt="Target SDK 35" />
</p>

> **Fast, offline-capable Tempered Glass & Screen Guard Compatibility Finder built for mobile repair technicians and accessories shops — crafted in Kotlin & Jetpack Compose by AAKIF.**

---

## Overview

**Glass Finder** helps mobile shop owners and technicians identify exact and cross-compatible tempered glass and screen guard models in seconds. It combines synchronized dual-catalog lookup (**Meibo** & **NE-Minute**), a 7-stage progressive fallback & twin-phone alias engine, hardware IMEI barcode scanning, Google Lens OCR redirection, voice search, local ONNX image utilities, and an automated GitHub Releases self-updater inside a tactile **Neo-Brutalist Paper** UI.

---

## Key Features

- **Dual-Server Compatibility Finder (Meibo & NE-Minute):** Search synchronized tempered glass catalogs with instant tab switching, stale-while-revalidate caching, bounded `LruCache`, and cancellable keystroke search jobs.
- **Smart 5G/Suffix Fallback & Twin-Phone Alias Engine (`SmartQueryEngine` + `assets/model_aliases.json`):** Automatically strips network/edition suffixes (`5G`, `4G`, `LTE`, `India`, `Global`), toggles spacing (`t2 pro` ↔ `t2pro`), strips brand prefixes, and cross-matches 80+ Indian & global twin-display rebrands (e.g., *Vivo T2 Pro ↔ iQOO Z7 Pro*, *Redmi Note 13 ↔ POCO X6 Neo*, *Narzo ↔ Realme*) with transparent `AUTO-MATCHED` badges and 1-tap twin chips.
- **IMEI Barcode, Google Lens & Voice Search:** CameraX + ML Kit barcode & OCR scanning with Luhn check validation + Phonecheck device lookup, 1-tap photo redirection to Google Lens, and spoken model search cleanup.
- **Offline ONNX AI Photo Studio:** Zero-API-key on-device creative utilities in the Tools drawer — **AI Photo Extender**, **Background Blur**, and **Image Upscaler** with MediaStore gallery export and sharing.
- **Neo-Brutalist Customizable UI:** Thick 2.5dp borders, hard offset shadows, cached `128x128` GPU paper-grain shader texture (`NeoGrainBackground`), **System / Light / Dark** themes, 10 live accent colors, Room search history, PIN app lock, and JSON settings backup.
- **Automatic GitHub Self-Updater (`AppUpdateManager` & `UpdateDialog`):** Checks `princemdaakif/GLASS-FINDER-PRO` releases in the background or on demand, renders Markdown update logs, streams APK downloads with a segmented progress bar, and launches the Android 8+ package installer via `FileProvider`.

---

## Tech Stack

| Layer | Technology / Library | Version |
| :--- | :--- | :--- |
| **Language** | Kotlin | `2.2.10` |
| **UI Framework** | Jetpack Compose BOM + Material 3 | `2024.09.00` |
| **Architecture** | MVVM (`StateFlow` + `collectAsStateWithLifecycle`) | Lifecycle `2.8.7` |
| **Networking** | OkHttp (20 MB Disk Cache) + Retrofit + Moshi + Jsoup | `4.10.0` / `2.12.0` / `1.15.2` / `1.16.1` |
| **Image Loading** | Coil Compose (25% RAM + 50 MB Disk Cache) | `2.7.0` |
| **Local Storage** | Room (KSP) + DataStore Preferences | `2.7.0` / `1.1.7` |
| **Camera & Vision** | CameraX + ML Kit Barcode Scanning & Text Recognition | `1.5.0` / `17.3.0` / `16.0.1` |
| **On-Device ML** | Microsoft ONNX Runtime Android | `1.20.0` |
| **Testing & CI/CD** | JUnit, Coroutines Test, Robolectric, GitHub Actions | `4.13.2` / `4.16.1` |

---

## Project Structure

```text
.
├── .github/workflows/
│   └── release-apk.yml                  # Auto-build APK, CHANGELOG.md & publish Release on push
├── app/
│   ├── build.gradle.kts                 # App Gradle config (namespace, signing, KSP, R8 minify)
│   ├── proguard-rules.pro               # R8 / ProGuard keep rules for release builds
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml      # Permissions, single FileProvider (.provider), Activity
│       │   ├── assets/
│       │   │   └── model_aliases.json   # Bundled 80+ Indian & global twin-display alias groups
│       │   ├── baseline-prof.txt        # Startup & UI Baseline Profile
│       │   ├── res/                     # Adaptive icons, fonts, strings.xml, file_paths.xml
│       │   └── java/com/glassfinderpro/aakif/
│       │       ├── GlassFinderApp.kt    # Application & resilient Coil ImageLoader setup
│       │       ├── MainActivity.kt      # Root Compose scaffold, tabs, scanner & update dialogs
│       │       ├── SmartQueryEngine.kt  # 7-stage fallback pipeline & twin-phone alias engine
│       │       ├── WeilitelRepository.kt & MeiboViewModel.kt / MeiboScreen.kt
│       │       ├── NEMinuteScraper.kt & NEMinuteViewModel.kt / NEMinuteScreen.kt
│       │       ├── NetworkHelper.kt     # Shared OkHttp pool, 20 MB HTTP cache & resilient SSL
│       │       ├── ImeiScanner.kt       # CameraX + ML Kit IMEI/OCR scanner & lookup
│       │       ├── GoogleLensHelper.kt  # FileProvider photo capture & Lens redirect
│       │       ├── VoiceSearchHelper.kt # Speech recognizer cleanup & fuzzy matching
│       │       ├── AiModelsManager.kt   # On-device ONNX model downloader & lifecycle manager
│       │       ├── MiganPhotoExtenderEngine.kt & AiPhotoExtenderScreen.kt
│       │       ├── BlurBackgroundEngine.kt & BlurBackgroundScreen.kt
│       │       ├── ImageUpscalerEngine.kt & ImageUpscalerScreen.kt
│       │       ├── AppUpdateManager.kt & UpdateDialog.kt
│       │       ├── AppDatabase.kt / RecentSearch.kt / SearchDao.kt
│       │       ├── ThemePreferences.kt  # DataStore theme, accent, update & backup settings
│       │       ├── SettingsScreen.kt & SettingsSubPages.kt
│       │       └── ui/                  # Neo-Brutalist components & theme tokens
│       └── test/java/com/glassfinderpro/aakif/
│           ├── SmartQueryEngineTest.kt
│           ├── ExampleRobolectricTest.kt
│           └── ExampleUnitTest.kt
├── gradle/libs.versions.toml            # Centralized Gradle Version Catalog
├── build.gradle.kts                     # Root Gradle build script
└── settings.gradle.kts                  # Gradle plugin & repository configuration
```

---

## Download & Installation

1. Open **[Latest Releases](https://github.com/princemdaakif/GLASS-FINDER-PRO/releases/latest)** on GitHub.
2. Download the latest APK asset (`Glass-Finder-v*.apk`) and optionally verify its SHA-256 hash against `checksums.txt`.
3. Open the `.apk` file on your Android device (**Android 7.0+ / API 24+**).
4. Enable **"Install unknown apps"** if prompted, then tap **Install**.

---

## Building from Source

```bash
# Clone the repository
git clone https://github.com/princemdaakif/GLASS-FINDER-PRO.git
cd GLASS-FINDER-PRO

# Run unit tests
./gradlew :app:testDebugUnitTest

# Build Debug APK
./gradlew :app:assembleDebug
```

For automated signed Release APKs in GitHub Actions (`.github/workflows/release-apk.yml`), add these repository secrets under **Settings → Secrets and variables → Actions**:
- `KEYSTORE_BASE64` — Base64-encoded `.jks` keystore
- `KEYSTORE_PASSWORD` — Keystore password
- `KEY_ALIAS` — Signing key alias (`upload`)
- `KEY_PASSWORD` — Key password

If those secrets are omitted, the workflow automatically falls back to building and publishing `Glass-Finder-v<FULL_VER>-debug.apk` on every push to `main` or `master`.

---

## Author & Credits

- **Author:** **AAKIF** (**Mohammed Aakif** — [@princemdaakif](https://instagram.com/princemdaakif))
- **Repository:** [princemdaakif/GLASS-FINDER-PRO](https://github.com/princemdaakif/GLASS-FINDER-PRO)
- **Catalog Sources:** Independent third-party compatibility lookups (**Meibo**, **NE-Minute**, **Phonecheck**). All trademarks belong to their respective owners.
