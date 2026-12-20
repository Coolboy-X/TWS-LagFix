# TWS LagFix — Architecture

## Stack

| Part | Choice | Version |
|------|--------|---------|
| Language | Kotlin | 2.1.0 |
| UI | Jetpack Compose, Material 3 | BOM 2025.03.01 (Compose 1.7.8, Material 3 1.3.1) |
| Lifecycle | AndroidX Lifecycle | 2.8.7 |
| Async | Kotlin Coroutines and Flow | 1.10.1 |
| Storage | AndroidX DataStore Preferences | 1.2.1 |
| Build | Android Gradle Plugin / Gradle | 8.13.0 / 9.0.0 |
| Compile / target / min SDK | 36 / 36 / 26 | |
| Tests | JUnit 4 | 4.13.2 |

Toolchain versions are pinned by the project owner; see `Memory.md`.

Product-facing name: **Low latency mode**. Internal package, class, channel-id
and resource names keep `CallMode` / `call_mode` for compatibility; these are
not shown to users.

## Process model

One process. A single Activity and one foreground service. The service and
the UI share a process-wide `CallModeController` from `AppContainer`.

```
TwsLagFixApp (Application)
  └── AppContainer                    lazy object graph
        ├── AudioRouteReader          reads AudioManager devices + comm device
        ├── AudioRouteMonitor         AudioDeviceCallback, event driven
        ├── CallModeController        process-wide low-latency mode state + intents
        │     └── CallModeStateMachine  pure StateFlow state transitions
        └── PreferencesRepository     onboarding flag only (DataStore)

MainActivity (ComponentActivity)
  ├── TileStartRequest StateFlow      one-shot Quick Settings launch handoff
  └── LagFixApp (Composable)          asks POST_NOTIFICATIONS once on open (API 33+)
        ├── OnboardingScreen          3 steps, first run only
        ├── CallModeScreen            main screen, Start/Stop, route card, tile start
        └── SettingsScreen            overlay, opened from top bar

CallModeTileService (TileService, exported + BIND_QUICK_SETTINGS_TILE)
  ├── listens to CallModeController.state while Quick Settings is open
  ├── Starting/Active tap → controller.requestStop() (session already running)
  └── Idle/Failed tap → startActivityAndCollapse(MainActivity) to start/retry

CallModeService (foreground service, type microphone)
  ├── selects communication endpoint (API 31+ or legacy SCO)
  ├── opens AudioRecord(VOICE_COMMUNICATION) and discards samples
  ├── listens to AudioDeviceCallback for earbud disconnect
  └── updates CallModeController, releases resources in finally
```

## Module map

| Path | Responsibility |
|------|----------------|
| `MainActivity.kt` | Edge-to-edge Compose host; converts tile `EXTRA_TILE_START` intents into a one-shot `TileStartRequest` and restores a pending one across recreation |
| `TwsLagFixApp.kt` | Creates `AppContainer` |
| `callmode/CallModeState.kt` | State, stop cause and failure enums |
| `callmode/CallModeStateMachine.kt` | Pure synchronized state transitions |
| `callmode/CommunicationEndpointSelector.kt` | Pure Bluetooth endpoint choice |
| `callmode/CallModeController.kt` | Shared state owner; start/stop intents |
| `callmode/CallModeService.kt` | Foreground service, routing, capture, cleanup |
| `callmode/CallModeTile.kt` | Pure tile visual-state and tap-action mapping |
| `callmode/CallModeTileService.kt` | Quick Settings tile; refreshes from shared state, stops directly, opens app to start/retry |
| `core/model/AudioRoute.kt` | Route and transport model |
| `core/model/AudioRouteSelector.kt` | Most likely media route |
| `core/model/RouteStatus.kt` | UI snapshot of earbuds/media/call link |
| `core/permission/AppPermissions.kt` | Microphone and notification checks |
| `audio/AudioRouteReader.kt` | Reads output devices and communication device |
| `audio/AudioRouteMonitor.kt` | Device add/remove signal |
| `audio/SettingsIntents.kt` | Bluetooth and app-notification settings intents |
| `data/AppContainer.kt` | Lazy object graph |
| `data/DataStores.kt` | Single settings DataStore |
| `data/PreferencesRepository.kt` | Onboarding flag |
| `ui/LagFixViewModel.kt` | Onboarding, low-latency mode state, route status, notification-prompt progress |
| `ui/LagFixApp.kt` | Root switch: loading / onboarding / main / settings; one-time notification permission request on app open; gates a waiting tile start until that prompt settles |
| `ui/screens/OnboardingScreen.kt` | Three-step introduction |
| `ui/screens/CallModeScreen.kt` | Main low-latency mode screen and permission flow |
| `ui/screens/SettingsScreen.kt` | Notification state, data, about, reset |
| `ui/components/Components.kt` | Shared cards, chips, banners, steps |
| `ui/theme/Theme.kt` | Colour, type, shape and motion tokens |
| `res/drawable/ic_call_mode.xml` | Notification small icon (headphones glyph) |
| `res/drawable/ic_tile_low_latency.xml` | Quick Settings tile icon (bolt glyph, distinct from the call/headphones icon) |
| `res/drawable/ic_notification_stop.xml` | Stop action icon in the notification |

## Data flow

0. Once the onboarding flag has loaded, `LagFixApp` offers
   `POST_NOTIFICATIONS` once per process on Android 13+ when permission is not
   already granted. Declining does not block the app; the prompt is never
   repeated in the same process.
1. On Start tap, `CallModeScreen` checks `RECORD_AUDIO` (requesting it if
   needed) and then calls `LagFixViewModel.startCallMode()` →
   `CallModeController.requestStart()`. It does not ask for notification
   permission at this point.
2. The controller asks the state machine to accept the start (only Idle or
   Failed accept it), checks microphone permission again, and calls
   `startForegroundService(ACTION_START)`. Stop requests are likewise accepted
   only from Starting/Active before a stop intent is sent.
3. `CallModeService` ignores stale start intents (still satisfying the
   `startForegroundService` promotion requirement before immediately stopping),
   verifies the microphone permission, posts the ongoing notification with a
   Stop action through `ServiceCompat.startForeground` (type `microphone`),
   and runs the session on `Dispatchers.IO`.
4. Endpoint selection:
   - API 31+: `availableCommunicationDevices` → `CommunicationEndpointSelector`
     picks a Bluetooth endpoint (LE, then SCO, then A2DP) → set
     `MODE_IN_COMMUNICATION` → `setCommunicationDevice` → wait up to 1.2 s for
     `getCommunicationDevice().id` to match.
   - API 26–30: confirm a Bluetooth output exists → set
     `MODE_IN_COMMUNICATION` → `startBluetoothSco` / `setBluetoothScoOn` →
     wait up to 2 s for a `TYPE_BLUETOOTH_SCO` output route.
5. Open `AudioRecord(VOICE_COMMUNICATION, 16 kHz, mono, PCM16)`, start it,
   register `AudioDeviceCallback`, update the ongoing notification from its
   "Connecting…" state to the confirmed active copy, call
   `controller.onEndpointReady(name)` → state `Active(name)`.
6. Read loop: `AudioRecord.read` into a reusable `ShortArray`; samples are
   discarded. No buffer is persisted or logged.
7. Stop paths: UI/notification Stop → `onStopRequested()` → state `Stopping`
   and `AudioRecord.stop()` unblocks the loop. Earbud removal callback →
   verifies the endpoint is gone → `onStopRequested()` and stop cause
   `EARBUDS_DISCONNECTED`. If the service is stopped with no active session,
   it finalizes any pending Starting/Stopping state to Idle.
8. `finally`: stop/release `AudioRecord`; clear communication device or stop
   SCO; reset mode to `MODE_NORMAL`; then, via
   `withContext(NonCancellable + Dispatchers.Main)`, unregister device
   callback, set the session inactive, publish `Failed(reason)` if the worker
   recorded a failure or `Idle(cause)` otherwise, remove notification and
   `stopSelf()`. Publishing failures only after cleanup prevents a retry from
   racing teardown; `onFailed` from Stopping replaces Stopping with the reason.
9. `AudioRouteMonitor` and low-latency mode state changes trigger the ViewModel to
   re-read routes and communication device for the Audio route card.
10. Quick Settings tile: while Quick Settings is listening,
    `CallModeTileService` collects `CallModeController.state` and refreshes the
    tile label/icon, active/inactive state, subtitle (API 29+) and state
    description (API 30+). On a tap:
    - `Starting` or `Active` → `controller.requestStop()`, so Stop goes
      straight to the running service; `Stopping` ignores the tap.
    - `Idle` or `Failed` → `startActivityAndCollapse(MainActivity)` with
      `EXTRA_TILE_START` and an auto-minimize hint (the `PendingIntent`
      overload on API 34+, the deprecated `Intent` overload below 34). The
      tile never calls `requestStart()` directly, because Android 14+ does not
      treat a tile tap as a while-in-use exemption for a `microphone`
      foreground service. `MainActivity` turns the intent extra into a
      one-shot `TileStartRequest` (consuming the extra and restoring a
      pending request across recreation). `CallModeScreen` waits until the
      open-time notification prompt has settled, opens onto the main screen
      even if Settings was showing, asks for `RECORD_AUDIO` if needed, then
      calls the same `CallModeController.requestStart()` path. If the app was
      not already visible and the session reaches `Active`, the activity
      returns to the previous app; a failure leaves the app open with the
      reason. If the activity is recreated while the open-time notification
      prompt is in flight, the prompt stays pending until the re-registered
      launcher delivers its result, so a tile start cannot open a second
      permission dialog.

## Permission and security model

- No `INTERNET` permission declared.
- `MODIFY_AUDIO_SETTINGS` normal permission for audio mode and routing.
- `RECORD_AUDIO` runtime permission requested only on Start tap.
- `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MICROPHONE` for the microphone
  foreground service; service is `exported="false"` and started only from the
  foreground UI.
- `POST_NOTIFICATIONS` (Android 13+, runtime, optional), requested once per
  process when the app opens (`LagFixApp`) rather than on Start. If denied,
  the service still runs and the UI states that the status-bar Stop action is
  hidden and links to app notification settings.
- Quick Settings tile: `CallModeTileService` is `exported="true"` because the
  system binds it, but is protected by
  `android.permission.BIND_QUICK_SETTINGS_TILE`; it adds no permission. It can
  stop a session directly through the same controller, while starts and
  retries open `MainActivity` so the microphone foreground service is created
  from a visible activity.
- No Bluetooth permission is requested; `AudioManager` device queries do not
  need one.
- Capture runs only while the service is active; released in `finally` on all
  paths including failures, stop and system destroy.
- No history, audio or measurement storage; only the onboarding flag is kept.
- Release build minification/shrinking stays enabled; no custom keep rules
  are required because the service is declared in the manifest.

## Remote transport

None.

## Dependencies

Runtime: core-ktx, activity-compose, lifecycle runtime/viewmodel compose,
datastore-preferences, kotlinx-coroutines-android, Compose BOM with ui,
graphics, tooling-preview and material3, material-icons-extended.
kotlinx-serialization and the serialization plugin were removed with the
device catalogue.
