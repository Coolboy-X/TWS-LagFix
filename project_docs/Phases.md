# TWS LagFix — Phases

Legend: `[x]` done · `[~]` in progress · `[ ]` not started · `[-]` deliberately
out of scope

## Phase 0 — Feasibility

- [x] Research how calls move audio to Bluetooth SCO/LE call link and how
      communication-device selection works on Android 12+ vs legacy SCO.
- [x] Confirm no public active-media Bluetooth API and codec remains private.
- [x] Document platform confirmation limits (bounded waits on API 31+ and
      legacy SCO).

## Phase 1 — Pivot to low latency mode

- [x] Remove the diagnostics, measurement, recommendation, history and
      catalogue product code, assets, tests and documentation.
- [x] Remove kotlinx-serialization dependency and plugin.
- [x] Simplify preferences to the onboarding flag and drop the history store.
- [x] Remove Bluetooth permissions and Bluetooth observer; no longer needed.

## Phase 2 — Low latency mode implementation

- [x] Pure low-latency mode state machine and unit tests.
- [x] Pure Bluetooth communication endpoint selector and unit tests.
- [x] Pure route status snapshot and unit tests.
- [x] Foreground service (type microphone) with persistent notification and
      Stop action.
- [x] API 31+ communication-device selection with confirmation; legacy SCO
      fallback on API 26–30.
- [x] `VOICE_COMMUNICATION` capture with discarded samples, released in
      `finally`.
- [x] Auto-stop on earbud disconnect via `AudioDeviceCallback`.
- [x] Permission flow for `RECORD_AUDIO` (on Start) and optional
      `POST_NOTIFICATIONS` (once on app open, Android 13+).
- [x] Manifest permissions, service declaration and notification icon.

## Phase 3 — Interface

- [x] Onboarding rewritten for low latency mode (3 steps).
- [x] Low latency mode main screen with Start/Stop, state feedback, route card,
      trade-offs and usage steps.
- [x] Minimal Settings screen with notification status, data, about and
      replay intro.
- [x] Back handling for Settings overlay and notification open intent.
- [x] Notification small icon.
- [x] UI improvement pass (hero status card, icon badges, press-scale action,
      route rows with honesty chips, onboarding progress and step crossfade,
      Settings chips, live-region/heading semantics) — source only, not
      rendered or compiled here.
- [x] Renamed user-facing product name to "Low latency mode" and refreshed the
      ongoing notification (starting/active copy, BigText, accent colour,
      stop icon, silent/local-only) — source only, not rendered or compiled
      here.
- [x] Quick Settings tile: manifest declaration with `BIND_QUICK_SETTINGS_TILE`
      and `TOGGLEABLE_TILE`, state/subtitle mapping, direct Stop while
      Starting/Active, start/retry through `MainActivity` with pending
      `TileStartRequest`, notification-prompt gating and auto-return once
      Active — source only, not compiled or run on device.
- [x] Pure tile state/action tests in `CallModeTileTest` (5 JVM tests) —
      written, not executed.

## Phase 4 — Verification

- [x] Static source review: string resources, XML well-formedness, imports and
      leftover old-product references.
- [ ] Owner build `./gradlew :app:assembleDebug` — **not run here (no JDK/
      Android SDK)**.
- [ ] Owner unit tests `./gradlew :app:testDebugUnitTest` — **not run here**.
- [ ] On-device: Start shows notification, Active only after confirmation.
- [ ] On-device: game/video audio actually moves to call link when Active.
- [ ] On-device: Stop from app and notification returns to A2DP.
- [ ] On-device: earbud disconnect auto-stops and clears UI state.
- [ ] On-device: mic denied and notification denied paths.
- [ ] On-device: add the Quick Settings tile; check label, icon and subtitle
      for Off, Mic access needed, Starting, Active, Stopping and failure
      states; tap Active/Starting to stop; tap Off/Failed to bring the app
      forward, start/retry, and return to the previous app once Active.
- [ ] On-device: legacy Android 8–11 SCO path on old hardware.

## Out of scope by decision

- [-] Latency measurement and test history.
- [-] Diagnostic reports, recommendations and device catalogue.
- [-] Automatic activation / Usage Access.
- [-] Root, codec switching, firmware modification, system audio capture.
- [-] Accounts, analytics, network access.
