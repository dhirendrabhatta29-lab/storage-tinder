# Storage Tinder

**Swipe through your storage like a music shuffle queue — keep what matters, stage clutter in a temporary recycle bin, and permanently reclaim space across Android, iOS, Windows, and macOS.**

Built with **Kotlin & Java** on **Kotlin Multiplatform (KMP)** and **Compose Multiplatform**, combining **Material 3 / Material You** with a **Microsoft Zune & Windows Phone Metro** design architecture and **Linux ricing** themes.

[![CI](https://github.com/dhirendrabhatta29-lab/storage-tinder/actions/workflows/ci.yml/badge.svg)](https://github.com/dhirendrabhatta29-lab/storage-tinder/actions/workflows/ci.yml)
[![Release](https://github.com/dhirendrabhatta29-lab/storage-tinder/actions/workflows/release.yml/badge.svg)](https://github.com/dhirendrabhatta29-lab/storage-tinder/actions/workflows/release.yml)

---

## Screenshots

### 1. Tinder Swipe Deck — Zune Magenta (Metro Pivot + Application Bar)
Swipe **right** to keep media or **left** to stage it in the temporary recycle bin. Every session shuffles media randomly like a music player queue (`ShuffleQueue`) with instant **Undo** (`Z` on Desktop) and **Reshuffle** (`R`).

![Swipe Deck in Zune Magenta](docs/screenshots/01-swipe-deck-zune.png)

### 2. Sources Pivot — Metro Cobalt Live Tiles & Full Device Access
Pick individual folders (`OpenDocumentTree` on Android, Swing native folder chooser on Desktop) or grant **Full File Access** (`MANAGE_EXTERNAL_STORAGE` on Android, PhotoKit on iOS, user media directories on Desktop) to shuffle images and videos across your entire device.

![Sources Pivot in Metro Cobalt](docs/screenshots/02-sources-metro-cobalt.png)

### 3. Temporary Staging Recycle Bin — Catppuccin Mocha
Left-swiped photos and videos stay safely in the temporary staging bin until the end of your session. Review thumbnails, **Restore** individual items (or **Restore All** back into the shuffled queue), or tap **Delete Forever** to permanently delete them from your device and reclaim storage.

![Staging Recycle Bin in Catppuccin Mocha](docs/screenshots/03-staging-bin-catppuccin.png)

### 4. Theme Engine — Material You, Zune / Windows Phone Metro & Linux Ricings
Switch live between **Material You** (dynamic wallpaper palette on Android 12+), **Metro Cobalt**, **Metro Crimson**, **Zune Magenta**, **Catppuccin Mocha**, **Nord**, **Gruvbox Dark**, **Tokyo Night**, and **Rosé Pine**.

![Theme Gallery](docs/screenshots/04-themes-gallery.png)

### 5. Linux Ricing Aesthetic — Nord with Monospace Telemetry
Linux ricing presets automatically switch metadata strips, badges, and progress telemetry to crisp monospace typography alongside curated terminal color palettes.

![Swipe Deck in Nord](docs/screenshots/05-swipe-deck-nord.png)

---

## Core Features

- **Folder & Full-Device Media Access:** Scan selected directories recursively or prompt for full storage access to index images (`jpg`, `jpeg`, `png`, `webp`, `gif`, `bmp`, `heic`, `heif`, `avif`) and videos (`mp4`, `mkv`, `mov`, `avi`, `webm`, `3gp`, `m4v`).
- **Music-Style Shuffling:** Uses Fisher-Yates shuffling (`ShuffleQueue`) so every swipe session surfaces unexpected memories from across your library instead of chronological duplicates.
- **Physics-Driven Tinder Swipe Deck:** Spring-animated 3-card stack with tilt rotation, dynamic `KEEP` / `TRASH` Metro stamps, external native video player launch, and keyboard shortcuts on Desktop.
- **Safe Staging Bin → Permanent Deletion:** Left swipes never delete immediately. At the end of a session, inspect staged items, restore mistakes, or permanently delete via:
  - **Android:** `MediaStore.createDeleteRequest` (API 30+), `DocumentsContract.deleteDocument`, or direct file deletion via `:mediaCoreJava`.
  - **iOS:** `PHAssetChangeRequest.deleteAssets` through PhotoKit.
  - **Windows / macOS / Linux:** Permanent unlinking via `MediaFileMetadataHelper.permanentlyDeleteFiles`.
- **Zune / Windows Phone Metro Architecture:** Ultra-light lowercase **Pivot** headers, uppercase condensed eyebrows, sharp `0.dp` Live Tiles, and a circular **Application Bar** at the bottom.

---

## Architecture

```mermaid
flowchart TB
    UI["composeApp/commonMain<br/>Metro Pivot UI · SwipeCardDeck · ThemeEngine"] --> Engine["SwipeSessionManager & ShuffleQueue"]
    Engine --> RepoExpect["expect PlatformMediaRepository"]

    RepoExpect --> Android["androidMain<br/>MediaStore · OpenDocumentTree<br/>MANAGE_EXTERNAL_STORAGE · Material You"]
    RepoExpect --> Desktop["desktopMain (Windows / macOS / Linux)<br/>Swing Folder Picker · Desktop Video Launch"]
    RepoExpect --> iOS["iosMain<br/>PhotoKit PHPhotoLibrary · SwiftUI Host"]

    Android --> JavaCore["mediaCoreJava (Java 17)<br/>MediaFileMetadataHelper.java<br/>Directory Walker · Extension Filter · Permanent Delete"]
    Desktop --> JavaCore
```

### Key Modules & Files

| Module / Path | Responsibility |
| :--- | :--- |
| [`mediaCoreJava/.../MediaFileMetadataHelper.java`](mediaCoreJava/src/main/java/com/storagetinder/media/MediaFileMetadataHelper.java) | Shared **Java** engine for recursive media scanning, extension detection, byte formatting, and permanent file deletion. |
| [`composeApp/src/commonMain/.../ShuffleQueue.kt`](composeApp/src/commonMain/kotlin/com/storagetinder/app/engine/ShuffleQueue.kt) | Music-player-style Fisher-Yates shuffle queue with front re-insertion for Undo. |
| [`composeApp/src/commonMain/.../SwipeSessionManager.kt`](composeApp/src/commonMain/kotlin/com/storagetinder/app/engine/SwipeSessionManager.kt) | Reactive `StateFlow` session state, staging bin, restore, reshuffle, and deletion coordinator. |
| [`composeApp/src/commonMain/.../AppTheme.kt`](composeApp/src/commonMain/kotlin/com/storagetinder/app/ui/theme/AppTheme.kt) | Material 3 + Metro/Zune + Linux ricing theme presets & dynamic color integration. |
| [`composeApp/src/commonMain/.../StorageTinderApp.kt`](composeApp/src/commonMain/kotlin/com/storagetinder/app/ui/StorageTinderApp.kt) | Root Zune/Metro Pivot shell and Windows Phone Application Bar. |
| [`composeApp/src/androidMain/.../PlatformMediaRepository.android.kt`](composeApp/src/androidMain/kotlin/com/storagetinder/app/platform/PlatformMediaRepository.android.kt) | Android `MediaStore`, `OpenDocumentTree`, `MANAGE_EXTERNAL_STORAGE`, and `createDeleteRequest`. |
| [`composeApp/src/desktopMain/.../PlatformMediaRepository.desktop.kt`](composeApp/src/desktopMain/kotlin/com/storagetinder/app/platform/PlatformMediaRepository.desktop.kt) | Windows/macOS/Linux folder picker, full user media scan, and permanent deletion. |
| [`composeApp/src/iosMain/.../PlatformMediaRepository.ios.kt`](composeApp/src/iosMain/kotlin/com/storagetinder/app/platform/PlatformMediaRepository.ios.kt) | iOS `PHPhotoLibrary` / `PHAsset` scanning and deletion, hosted via [`iosApp/`](iosApp/iosApp/ContentView.swift). |

---

## Download & Install Packages

Pre-built packages for **Android, Windows, macOS, and iOS** are published automatically to [**GitHub Releases**](https://github.com/dhirendrabhatta29-lab/storage-tinder/releases/latest):

| Platform | Package Artifact | How to Install |
| :--- | :--- | :--- |
| **Android** | `StorageTinder-android-release.apk` (signed) / `StorageTinder-android-debug.apk` | Download `.apk` on your Android device (API 26+) and install (enable *Install unknown apps* if prompted). |
| **Windows** | `StorageTinder-<version>.msi` & `StorageTinder-windows-portable.zip` | Run the `.msi` installer or extract the portable `.zip` and launch `StorageTinder.exe`. |
| **macOS** | `StorageTinder-<version>.dmg` | Open the `.dmg` and drag **StorageTinder** into `Applications`. |
| **iOS** | `StorageTinder-ios-xcframework.zip` | Extract `ComposeApp.xcframework` + `iosApp/`, open in Xcode on macOS, link `ComposeApp.xcframework`, and deploy to simulator or device. |

---

## Desktop Keyboard Shortcuts

| Key | Action |
| :--- | :--- |
| `←` or `A` | Swipe Left (move to temporary Staging Bin) |
| `→` or `D` | Swipe Right (Keep) |
| `Z` | Undo last swipe |
| `R` | Reshuffle remaining queue |

---

## Building from Source

### Prerequisites
- **JDK 21** (compiles Java 17 bytecode for `:mediaCoreJava` and Kotlin/Compose targets)
- **Android SDK** (compileSdk 35, minSdk 26)
- **Xcode on macOS** (required only for iOS `.xcframework` / `.ipa` builds)

### Commands

```bash
# Run unit tests & verify Desktop + Android builds
./gradlew :composeApp:desktopTest :composeApp:compileKotlinDesktop :composeApp:assembleDebug

# Run the Desktop app directly (Windows / macOS / Linux)
./gradlew :composeApp:run

# Package native Desktop installers
./gradlew :composeApp:packageMsi      # Windows MSI
./gradlew :composeApp:packageDmg      # macOS DMG
./gradlew :composeApp:packageDeb      # Linux DEB

# Build iOS Release XCFramework (macOS only)
./gradlew :composeApp:assembleComposeAppReleaseXCFramework
```
