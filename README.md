# TWS LagFix

A lightweight, offline-first Android utility that reduces Bluetooth TWS earbud audio latency by keeping a communication (call) audio link active via a foreground service—with zero internet permissions and a ~1.2 MB minified release APK.

## Features

- **Low Latency Call Mode:** Switches your earbuds to the communication audio route using a foreground microphone service (captured audio samples are immediately discarded and never recorded or stored).
- **Quick Settings Tile:** Toggle Low Latency mode directly from your Android Quick Settings shade.
- **No Internet Permission:** Works entirely on-device. No `INTERNET` permission is declared in the manifest, so nothing can be uploaded.
- **Compact & Fast:** Built with Jetpack Compose and Material 3, minified with R8 full mode (`proguard-android-optimize.txt`), resource shrinking, English locale filtering, and unused asset cleanup.

## Download

Grab the latest signed release APK (~1.2 MB) from [Releases](https://github.com/Coolboy-X/TWS-LagFix/releases/tag/v1.0).

## Requirements

- Android 8.0 Oreo (`minSdk 26`) or higher
- Bluetooth TWS earbuds

## Permissions

| Permission | Purpose |
| --- | --- |
| `MODIFY_AUDIO_SETTINGS` | Switches the earbuds' communication route and audio mode (install-time permission). |
| `RECORD_AUDIO` | Required by Android to hold an active call audio link; samples are discarded on-device. Requested only when starting Call mode. |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MICROPHONE` | Keeps Call mode active while you use other apps. |
| `POST_NOTIFICATIONS` *(optional, Android 13+)* | Displays the persistent Stop notification in the status bar. |

*No `INTERNET` permission is requested.*

## Build from Source

1. Clone the repository:
   ```bash
   git clone https://github.com/Coolboy-X/TWS-LagFix.git
   cd TWS-LagFix
   ```
2. *(Optional for signed release builds)* Create a `keystore.properties` file in the project root (ignored by git):
   ```properties
   storeFile=your-keystore.jks
   storePassword=your-store-password
   keyAlias=your-key-alias
   keyPassword=your-key-password
   ```
3. Build the release APK:
   ```bash
   ./gradlew :app:assembleRelease
   ```
   The output APK will be at `app/build/outputs/apk/release/app-release.apk`.

## Project Structure

- `app/` — Kotlin / Jetpack Compose Android application (`com.latencyremover`)
- `app/src/main/java` or `kotlin` — UI screens, theme, `CallModeService`, and `CallModeTileService`
- `project_docs/` — Architecture, PRD, Design, Rules, Phases, and Memory documentation
