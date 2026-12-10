# Glass Finder

<p align="left">
  <img src="https://img.shields.io/badge/Version-3.6%20(Build%2018)-FF5A36?style=for-the-badge" alt="Version 3.6" />
  <img src="https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Android-Min%20SDK%2024%20%7C%20Target%2035-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android SDK" />
  <img src="https://img.shields.io/badge/Author-AAKIF-1A1A1A?style=for-the-badge" alt="Author AAKIF" />
</p>

> **Fast, offline-capable Tempered Glass & Screen Guard Compatibility Finder built for mobile repair technicians and accessories shops — crafted in Kotlin & Jetpack Compose by AAKIF.**

---

## Overview

**Glass Finder** helps mobile shop owners and technicians find exact, cross-compatible tempered glass and screen guard models in seconds. It combines synchronized dual-catalog lookup (**Meibo** & **NE-Minute**), an intelligent 7-step query fallback & twin-phone alias engine, hardware IMEI barcode scanning, Google Lens OCR redirection, voice search, and local ONNX on-device image tools inside a crisp **Neo-Brutalist Paper** interface.

---

## Key Features

- **Dual-Catalog Search (Meibo & NE-Minute):** Search synchronized tempered glass catalogs with instant tab switching, stale-while-revalidate caching, and cancellable keystroke debouncing.
- **Smart 7-Step Fallback & Twin-Phone Alias Engine (`SmartQueryEngine`):** Automatically strips network/region suffixes (`5G`, `LTE`, `India`, `Global`), toggles model spacing (`t2 pro` ↔ `t2pro`), tries brand-free lookups, and cross-matches identical screen sizes across Indian & global rebrands (e.g., *Vivo T2 Pro ↔ iQOO Z7 Pro*, *Redmi Note 13 ↔ POCO X6 Neo*, *Narzo ↔ Realme*) with transparent `AUTO-MATCHED` badges.
- **IMEI Barcode & OCR Scanner (`ImeiScanner`):** CameraX + ML Kit barcode and printed-text recognition with Luhn check validation and Phonecheck device model lookup.
- **1-Tap Google Lens Integration (`GoogleLensHelper`):** Capture a photo of a phone or box and route directly into Google Lens to extract the device model automatically.
- **Hands-Free Voice Search:** Spoken model recognition wired directly into the query normalization pipeline.
- **On-Device AI Photo Studio (`ONNX Runtime`):** Local, zero-API-key creative utilities in the Tools menu — **AI Photo Extender**, **Background Blur**, and **Image Upscaler** with MediaStore gallery export and sharing.
- **Neo-Brutalist Paper UI:** High-contrast 2.5dp borders, hard offset shadows, cached GPU paper-grain shader texture (`NeoGrainBackground`), **System / Light / Dark** themes, and **10 live accent colors**.
- **WhatsApp & Custom Share Formatting:** Copy or share clean compatibility lists with configurable separators and customer-ready formatting.
- **Privacy, Backup & Self-Updater:** Optional 4-digit PIN app lock, Room-backed search history, JSON settings export/import via DataStore, and an automated in-app GitHub Releases updater (`AppUpdateManager`).

---

## Tech Stack

| Layer | Technology / Library | Version |
| :--- | :--- | :--- |
| **Language** | Kotlin | `2.2.10` |
| **UI Framework** | Jetpack Compose BOM + Material 3 | `2024.09.00` |
| **Architecture** | MVVM (`StateFlow` + `collectAsStateWithLifecycle`) | Lifecycle `2.8.7` |
| **Networking** | OkHttp + Retrofit + Moshi + Jsoup | `4.10.0` / `2.12.0` / `1.15.2` / `1.16.1` |
| **Image Loading** | Coil Compose (50 MB Disk + Memory Cache) | `2.7.0` |
| **Local Persistence** | Room (KSP) + DataStore Preferences | `2.7.0` / `1.1.7` |
| **Vision & Camera** | CameraX + ML Kit Barcode Scanning & Text Recognition | `1.5.0` / `17.3.0` / `16.0.1` |
| **On-Device ML** | Microsoft ONNX Runtime Android | `1.20.0` |
| **Startup & Testing** | AndroidX ProfileInstaller, JUnit, Coroutines Test, Robolectric | `1.4.1` / `4.16.1` |
| **CI/CD** | GitHub Actions (`release-apk.yml`) | Automated Signed APK + SHA-256 |

---

## Project Structure

```text
.
├── .github/workflows/
│   └── release-apk.yml                  # Automated signed APK build & GitHub Release workflow
├── app/
│   ├── build.gradle.kts                 # App Gradle configuration (namespace, signing, KSP, R8)
│   ├── proguard-rules.pro               # R8 / ProGuard keep rules for release builds
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml      # Permissions, FileProvider (.provider), Activity config
│       │   ├── baseline-prof.txt        # Startup & UI Baseline Profile
│       │   ├── res/                     # Adaptive icons, fonts, strings.xml, file_paths.xml
│       │   └── java/com/glassfinderpro/aakif/
│       │       ├── GlassFinderApp.kt    # Application & resilient Coil ImageLoader setup
│       │       ├── MainActivity.kt      # Root Compose scaffold, tabs, scanner & update dialogs
│       │       ├── SmartQueryEngine.kt  # 7-step query normalization & twin-phone alias engine
│       │       ├── WeilitelRepository.kt & MeiboViewModel.kt / MeiboScreen.kt
│       │       ├── NEMinuteScraper.kt & NEMinuteViewModel.kt / NEMinuteScreen.kt
│       │       ├── NetworkHelper.kt     # Shared OkHttp pool, 20 MB HTTP cache & resilient SSL
│       │       ├── ImeiScanner.kt       # CameraX + ML Kit IMEI/OCR scanner & lookup
│       │       ├── GoogleLensHelper.kt  # FileProvider photo capture & Lens redirect
│       │       ├── VoiceSearchHelper.kt # Speech recognizer integration
│       │       ├── AiModelsManager.kt   # On-device ONNX model downloader & lifecycle manager
│       │       ├── MiganPhotoExtenderEngine.kt & AiPhotoExtenderScreen.kt
│       │       ├── BlurBackgroundEngine.kt & BlurBackgroundScreen.kt
│       │       ├── ImageUpscalerEngine.kt & ImageUpscalerScreen.kt
│       │       ├── AppUpdateManager.kt & UpdateDialog.kt
│       │       ├── AppDatabase.kt / RecentSearch.kt / SearchDao.kt
│       │       ├── ThemePreferences.kt  # DataStore theme, accent & feature settings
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

1. Open the **[Releases](https://github.com/YOUR_GITHUB_USERNAME/YOUR_REPO_NAME/releases/latest)** page on GitHub.
2. Download the latest signed APK asset: **`Glass-Finder-v3.6.apk`** (and verify its SHA-256 hash against `checksums.txt` if desired).
3. Tap the downloaded `.apk` on your Android device (**Android 7.0 Nougat / API 24+**).
4. If prompted, enable **"Install unknown apps"** for your browser or file manager, then tap **Install**.

> **Note for Maintainers:** Update `GITHUB_OWNER` and `GITHUB_REPO` inside `AppUpdateManager.kt` to point the built-in self-updater to your own GitHub repository.

---

## Building from Source

### Prerequisites
- **JDK 17** (Temurin or OpenJDK 17)
- **Android SDK** (`compileSdk = 35`, `minSdk = 24`)
- Gradle Wrapper (`./gradlew` included in repository)

### Debug Build & Unit Tests

```bash
# Clone the repository
git clone https://github.com/YOUR_GITHUB_USERNAME/YOUR_REPO_NAME.git
cd YOUR_REPO_NAME

# Run unit & Robolectric tests
./gradlew :app:testDebugUnitTest

# Assemble Debug APK
./gradlew :app:assembleDebug
```

### Signed Release APK (Local or CI/CD)

Provide your release keystore via environment variables (never commit `.jks` or `.keystore` files):

```bash
export KEYSTORE_PATH=/path/to/my-upload-key.jks
export STORE_PASSWORD=your_store_password
export KEY_PASSWORD=your_key_password

./gradlew :app:assembleRelease
```

For automated GitHub Releases on every `v*` tag push, configure these **Repository Secrets** under **Settings → Secrets and variables → Actions**:
- `KEYSTORE_BASE64` — Base64-encoded `.jks` keystore
- `KEYSTORE_PASSWORD` — Keystore password
- `KEY_ALIAS` — Signing key alias (e.g., `upload`)
- `KEY_PASSWORD` — Key password

---

## Author & Credits

- **Developer:** **AAKIF** (**Mohammed Aakif**)
- **Instagram:** [@princemdaakif](https://instagram.com/princemdaakif)
- **Catalog Sources:** Independent third-party compatibility lookups (**Meibo**, **NE-Minute**, **Phonecheck**). All device and catalog trademarks belong to their respective owners.
