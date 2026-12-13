# Contributing to SongFlip 🎵

Thank you for your interest in contributing to SongFlip! Whether you are reporting an issue, proposing new features, adding a translation, or fixing a bug, your help is warmly welcomed.

---

## 🏗️ Architecture Overview

SongFlip is built as a Kotlin Multiplatform (KMP) project:
- **`app/`**: Native Android app (Jetpack Compose, MVVM architecture, Material 3, Quick Settings Tiles, Android 13+ Themed Icons).
- **`iosApp/`**: Native iOS app (SwiftUI, Share Extension, App Intents for Siri Shortcuts & Action Button).
- **`extension/`**: Desktop browser extension (Chrome, Firefox & Edge Manifest V3) for desktop link conversion & universal share pages.
- **`shared/`**: Shared KMP core engine (`SongLinkEngine`, platform resolvers, `UrlUtils`, SQLDelight `LinkCache`, `AptabaseClient`).
- **`functions/`** *(Private / Closed Source)*: Proprietary hosted cloud backend (Firebase Cloud Functions by Daniel Notthoff) powering token verification, SSR web-share landing pages, playlist batch scrapers, and global L2 link caching. The client applications (Android, iOS & shared KMP core) are 100% autonomous and compile/run completely without this backend.

---

## 🚀 Getting Started

### Prerequisites
- **JDK 17** (Temurin or OpenJDK)
- **Android Studio** (Koala / Ladybug or newer) with Android SDK 26–36
- **Xcode 16+** (for building the iOS target on macOS)

> 💡 **Backend Notice**: The `functions/` folder (git-ignored in this public repository) points to a separate private backend project. You do **not** need this backend to build, test, or contribute to SongFlip. A standard clone (`git clone https://github.com/thefraggle/songflip.git`) builds both Android and iOS targets out of the box.

### Local Setup
1. Clone the repository:
   ```bash
   git clone https://github.com/thefraggle/songflip.git
   cd songflip
   ```

2. Optional Configuration (`local.properties`):
   Copy `local.properties.example` to `local.properties` if you wish to configure custom test keys:
   ```bash
   cp local.properties.example local.properties
   ```
   If omitted, safe defaults are used automatically.

3. Run Tests:
   ```bash
   ./gradlew test
   ```

4. Build Debug APK:
   ```bash
   ./gradlew :app:assembleDebug
   ```

5. Build iOS Framework:
   ```bash
   ./gradlew :shared:assembleSongFlipKitReleaseXCFramework
   ```

### 🎵 Apple ShazamKit Android SDK (Dual-Mode & Open Source Builds)

SongFlip uses a **zero-friction dual-mode setup** for Apple ShazamKit on Android:
- **Open-Source Mode (Default):** Out-of-the-box, the repository builds and runs completely free of proprietary binaries. When `app/libs/shazamkit-android-release.aar` is absent, Gradle automatically compiles against mock stubs in `app/src/stub/java`. All core link conversions, playlists, and UI features work 100% identically.
- **Production Mode:** Official releases download the vendor SDK from a private backend repository during CI (`SONGFLIP_API_READ_TOKEN`). If you have your own Apple Developer ShazamKit SDK license, you can drop `shazamkit-android-release.aar` into `app/libs/` (automatically gitignored) to enable live acoustic recognition on device.

---

## 🌍 Adding or Updating Translations

SongFlip supports 34+ in-app languages!
- **Android**: Add or update strings in `app/src/main/res/values-<lang>/strings.xml`.
- **iOS**: Add or update entries in `iosApp/SongFlip/SongFlip/Localizable.xcstrings` (and keep `iosApp/SongFlip/SongFlipShareExtension/Localizable.xcstrings` in sync).

Please ensure all string keys present in `app/src/main/res/values/strings.xml` are maintained.

---

## 📜 Pull Request Guidelines

1. **Commit Messages**: Follow [Conventional Commits](https://www.conventionalcommits.org/):
   - `feat(core): add tidal album resolver`
   - `fix(android): resolve orientation glitch on tablet`
   - `docs: update translation guide`
2. **Clean Commits**: Run `git diff` before submitting to ensure no temporary logs or keys are committed.
3. **Tests**: Ensure `./gradlew test` passes cleanly.

---

## ⚖️ License, Trademarks & Contributions

SongFlip's source code is licensed under the **GNU General Public License v3.0 (GPLv3)** with an **Additional Permission under Section 7** allowing linking with Apple ShazamKit and RevenueCat SDKs and distribution through official digital distribution platforms (App Store, Google Play), and a **Section 7(e) Trademark & Brand Assets Notice** (see **[TRADEMARK.md](TRADEMARK.md)**).

By submitting a pull request or contribution to SongFlip, you agree that:
1. Your contributions are licensed under the **GPLv3** including the Section 7 Linking Exception described in `LICENSE`.
2. You grant the project maintainer (**Daniel Notthoff**) a perpetual, worldwide, non-exclusive, royalty-free, irrevocable license to use, modify, sublicense, and distribute your contribution under the GPLv3 as well as under any future open-source or commercial/App-Store license required to distribute SongFlip across platforms.
3. You certify that you wrote the code or have the right to submit it under these terms (Developer Certificate of Origin, DCO 1.1).
