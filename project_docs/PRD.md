# TWS LagFix — Product Requirements

Status: Low-latency-mode implementation written; awaiting owner build and on-device check
Version: 2.0
Platform: Android 8.0 (API 26) and later, target SDK 36
Language: Kotlin, Jetpack Compose with Material 3

## Problem

Bluetooth earbuds often add noticeable delay on the media link (A2DP or LE
Audio media), which hurts games and video. The earbuds' call link (Bluetooth
HFP/SCO or the LE Audio call profile) is built for quick two-way audio and
usually adds much less delay, but Android only uses it while a call or another
communication session is active.

## Goal

Give the user one manual, honest toggle that moves audio onto the earbuds'
low-latency call link before they open a game, video or call, and moves it back
when they stop — without pretending to change anything the platform refuses.

## Product

The app is low latency mode only.

- A single main screen with one Start / Stop action.
- A Quick Settings tile that shows the real state, stops a starting or active
  session on tap, and opens the app to start or retry.
- A persistent foreground notification with a Stop action while low latency mode is
  on.
- Automatic stop when the earbuds disconnect.
- A short first-run introduction and a minimal Settings screen (data, about,
  notification state, replay introduction).
- No diagnostics product, no latency measurements, no recommendations, no
  test history, no device catalogue.

## How low latency mode works

1. The user taps Start low latency mode (foreground UI only).
2. `RECORD_AUDIO` is requested at that moment if not already granted.
   `POST_NOTIFICATIONS` on Android 13+ is requested once per app process when
   the app opens; declining it does not block low latency mode.
3. A foreground service (`microphone` type) starts and shows the ongoing
   notification with a Stop action.
4. Android 12+: the service reads `AudioManager.availableCommunicationDevices`,
   selects a Bluetooth endpoint (LE preferred over SCO/A2DP), enters
   `MODE_IN_COMMUNICATION`, calls `setCommunicationDevice`, and waits for
   `getCommunicationDevice` to read back the same device.
   Android 8–11: legacy `startBluetoothSco` / `setBluetoothScoOn` with
   `MODE_IN_COMMUNICATION`, confirmed by waiting for Android to publish a
   Bluetooth SCO output device.
5. The service opens an `AudioRecord` with source `VOICE_COMMUNICATION` so the
   platform keeps the call link alive. Samples are read and immediately
   discarded: never written, stored, logged or sent.
6. Low latency mode reports **Active** only after the route was confirmed and the
   capture is running; any refusal or failure is shown with its real reason.
   "Active" means the communication route is selected and the capture is
   running; it does not claim that every app's media was moved by the phone.
7. Tapping Stop, the notification Stop action, or the earbuds disconnecting
   ends the session: capture is stopped and released, the communication device
   is cleared (or SCO stopped), audio mode returns to normal, the notification
   is removed and the service stops.
8. The Quick Settings tile offers the same manual control without automation:
   - While inactive and microphone access is present it shows **Off**.
   - Starting shows **Starting…** and Active shows **Active**; tapping either
     stops the session through the shared controller.
   - Stopping shows **Stopping…** and ignores taps.
   - A missing microphone permission or a typed failure shows its honest
     subtitle; tapping opens the app to grant access, retry, or see details.
   - Because Android 14+ restricts starting a `microphone` foreground service
     from a tile tap, tapping the tile while off or failed brings the app
     forward to start from the visible activity. If the app was in the
     background and the session becomes Active, it returns to the previous
     app; a failure stays on screen with its reason.

## Non-goals

These are product constraints, not deferred features.

- Removing Bluetooth latency entirely.
- Reading or setting the active Bluetooth codec.
- Modifying earbud firmware or other applications.
- Intercepting system audio.
- Automatic activation based on the foreground app.
- Latency measurement, diagnostics, recommendations, history or catalogues.
- Claiming success when the platform does not confirm the route.

## Users

Primary: Android owners with TWS earbuds who want lower audio delay in games,
video or calls without buying new hardware.

## Functional requirements

| Id | Requirement | Priority | State |
|----|-------------|----------|-------|
| FR-01 | One-tap manual Start / Stop low latency mode on the main screen | P0 | Implemented |
| FR-02 | Persistent foreground notification with a Stop action while active | P0 | Implemented |
| FR-03 | Select the earbuds' communication endpoint via `setCommunicationDevice` on Android 12+ | P0 | Implemented, not on-device tested |
| FR-04 | Legacy Bluetooth SCO fallback on Android 8–11 | P1 | Implemented, not on-device tested |
| FR-05 | Hold the call link with a live discarded `VOICE_COMMUNICATION` capture | P0 | Implemented, not on-device tested |
| FR-06 | Report Active only after platform confirmation and running capture | P0 | Implemented |
| FR-07 | Show the actual media route, earbuds presence and communication device | P0 | Implemented |
| FR-08 | Stop automatically when the earbuds disconnect | P0 | Implemented |
| FR-09 | Release microphone, route, audio mode and notification on stop or failure | P0 | Implemented |
| FR-10 | Explain trade-offs up front (call quality, mic indicator, phone variance) | P0 | Implemented |
| FR-11 | Minimal Settings (notification state, data, about, replay intro) | P1 | Implemented |
| FR-12 | Quick Settings tile reflects the state, stops Starting/Active directly, and opens the app to start or retry | P1 | Implemented, not on-device tested |

## Acceptance criteria

- AC-01 Tapping Start requests microphone access if needed and starts the
  foreground service; the notification with Stop is posted.
- AC-02 Low latency mode shows Active only after Android confirms the communication
  endpoint and the capture is running; otherwise a typed failure reason is
  shown.
- AC-03 Tapping Stop in the app or in the notification ends the session, stops
  the capture and clears the call route; the UI returns to off.
- AC-04 Disconnecting the earbuds while active stops low latency mode and says so.
- AC-05 Declining microphone permission leaves the app usable, explains why
  the microphone is needed, and does not start the service.
- AC-06 On Android 13+, notification permission is asked once per process when
  the app opens; declining it still allows low latency mode, and the UI warns that the
  status-bar Stop button is hidden.
- AC-07 No microphone samples are ever written, stored, logged or sent;
  `AudioRecord` is released in a `finally` block.
- AC-08 No `INTERNET` permission is declared in the merged manifest.
- AC-09 No measurement, diagnostic, recommendation, history or catalogue code
  remains in the app.
- AC-10 The onboarding introduction and Settings copy describe low latency mode
  truthfully, including mono call quality, microphone indicator and
  phone-dependent behaviour.
- AC-11 Low latency mode never claims a codec, firmware or third-party-app change.
- AC-12 The Quick Settings tile shows the real shared state (Off, Mic access
  needed, Starting…, Active, Stopping…, or the typed failure reason); tapping
  while Starting/Active stops, while Stopping ignores, and while Off/Failed
  opens the visible app to start or retry. It never starts a microphone
  foreground service directly from the tile tap and adds no permission.

## Verified platform facts

Checked against Android documentation during implementation:

1. `AudioManager.getAvailableCommunicationDevices()`,
   `getCommunicationDevice()`, `setCommunicationDevice()` and
   `clearCommunicationDevice()` exist from API 31 (Android 12).
2. `setCommunicationDevice` requires the device to be in
   `availableCommunicationDevices`; priority among competing apps goes to the
   app holding `MODE_IN_COMMUNICATION`.
3. `startBluetoothSco()` / `stopBluetoothSco()` / `setBluetoothScoOn()` are
   deprecated from API 31 and remain the fallback path before it.
4. `AudioDeviceCallback` only exposes added/removed callbacks. No active
   media Bluetooth device list is public, so the media route card says it is
   the most likely route.
5. `AudioRecord` with source `VOICE_COMMUNICATION` is a normal app capture
   requiring `RECORD_AUDIO`; on Android 14+ it runs inside a `microphone`
   foreground service which requires `FOREGROUND_SERVICE_MICROPHONE`.
6. The active Bluetooth codec remains unavailable to ordinary apps.
7. Whether a given phone keeps game/video media on A2DP while a communication
   device is selected is device/vendor behaviour and is **not verified here**;
   the UI copy says so and on-device testing is required.
8. `TileService` and `Tile` exist from API 24. `Tile.setLabel`,
   `setIcon`, `setContentDescription` and `updateTile` are API 24;
   `setSubtitle` is API 29; `setStateDescription` is API 30.
   `startActivityAndCollapse(PendingIntent)` is API 34 and the `Intent`
   overload throws `UnsupportedOperationException` from API 34.
   `TOGGLEABLE_TILE` is API 30 meta-data. Android 14+ microphone foreground
   service while-in-use rules do not list a tile tap as an exemption, so the
   tile never starts the service directly. Verified against
   developer.android.com during implementation.

## Open questions

- Does the target phone route media to the call link while low latency mode is active
  and a game has audio focus? Needs on-device test.
- Does the target phone expose earbuds in `availableCommunicationDevices` and
  confirm `setCommunicationDevice` while no telephony call is active? Needs
  on-device test.
- Behaviour of the legacy SCO path on Android 8–11 hardware is unverified.
