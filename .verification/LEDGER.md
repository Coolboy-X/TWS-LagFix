# Verification ledger — TWS LagFix call mode

## Spec

- AC-01 Start requests microphone access if needed, starts the foreground
  service and posts the persistent notification with Stop.
- AC-02 Active is shown only after Android confirms the communication endpoint
  and the capture is running; otherwise a typed failure reason is shown.
- AC-03 Stop in the app or notification ends the session, stops the capture,
  clears the call route/mode and returns the UI to off.
- AC-04 Earbud disconnect while active stops call mode and says so.
- AC-05 Declining microphone permission leaves the app usable, explains why
  it is needed, and starts no service.
- AC-06 Declining notification permission on Android 13+ still allows call
  mode, and the UI warns the status-bar Stop button is hidden.
- AC-07 No microphone samples are written, stored, logged or sent; AudioRecord
  is released in `finally`.
- AC-08 No `INTERNET` permission is declared.
- AC-09 No measurement/diagnostic/recommendation/history/catalogue code
  remains.
- AC-10 Onboarding and Settings copy truthfully state mono call quality,
  microphone indicator and phone-dependent behaviour.
- AC-11 The app never claims codec, firmware or third-party-app changes.

## Critical paths

- P1 [happy] Start with earbuds connected → notification + Active → Stop.
- P2 [boundary] No earbuds connected → Start fails with NO_EARBUDS.
- P3 [error] Platform refuses or does not confirm communication route →
  ROUTING_REFUSED, notification removed, UI shows reason.
- P4 [error] Microphone permission denied / AudioRecord cannot open or fails
  while active.
- P5 [state] Earbuds disconnect while active → auto-stop, Idle with
  EARBUDS_DISCONNECTED notice.
- P6 [state] Stop/cancel while Starting → Stopping → Idle(USER), resources
  cleared.
- P7 [permission] Notification permission denied on Android 13+ → call mode
  still runs, warning card + settings shortcut.
- P8 [retry] Failure → retry Start → Starting.
- P9 [privacy] Source review: samples discarded, no INTERNET, no storage of
  audio/history.

## Commands

- build: `./gradlew :app:assembleDebug` — **not run here**, no JDK or Android SDK
- test: `./gradlew :app:testDebugUnitTest` — **not run here**, same reason
- lint: `./gradlew :app:lintDebug` — **not run here**, same reason
- static checks run here (Python): strings referenced by `R.string` all exist
  and no unused string remains (except `app_name` used from manifest); all XML
  files parse; internal imports/package paths resolve; no unused import; raw
  brace/paren counts balanced; no old-product symbol remains in `app/src`;
  `libs.versions.toml` parses and contains no serialization/coroutines-test.
- unit tests written: 28 total across 4 classes (state machine 14, endpoint
  selector 5, route status 4, route selector 5) — **none executed here**.

## Adversarial cases

| id | path | category | attack | expected | test | result |
|----|------|----------|--------|----------|------|--------|
| A1 | P1 | basic | start from Idle | state Starting | `CallModeStateMachineTest.idle start request enters starting` | written, not executed |
| A2 | P1 | state | endpoint ready from Starting | state Active(name) | `active is only entered from starting once endpoint is ready` | written, not executed |
| A3 | P1 | error | endpoint ready/failed/stop while Idle | state stays Idle | `idle ignores endpoint ready failed and stop events` | written, not executed |
| A4 | P6 | state | stop from Active | Stopping then Idle(USER) | `manual stop goes through stopping before idle` | written, not executed |
| A5 | P6 | state | cancel while Starting | Stopping then Idle(USER) | `cancelling while starting ends idle as a user stop` | written, not executed |
| A6 | P5 | state | disconnect while Active | Idle(EARBUDS_DISCONNECTED) | `disconnect while active ends idle and records the cause` | written, not executed |
| A7 | P3 | error | platform refusal while Starting | Failed(ROUTING_REFUSED) | `failure while starting is reported with its reason` | written, not executed |
| A8 | P3 | state | teardown after failure | Failed kept, not overwritten by Idle | `session ended after a failure never erases the failure` | written, not executed |
| A9 | P4 | error | capture fails while Active | Failed(MIC_UNAVAILABLE) | `mid session failure moves active to failed` | written, not executed |
| A10 | P8 | state | retry after failure | Starting | `retry from failed enters starting and clears the failure` | written, not executed |
| A11 | P1 | boundary | start while Active/Stopping | ignored | `start request while active or stopping is ignored` | written, not executed |
| A12 | P6 | boundary | endpoint ready after cancel requested | stays Stopping | `endpoint ready is ignored once stopping` | written, not executed |
| A13 | P2 | boundary | no communication candidates | selector returns null | `no candidates gives no endpoint` | written, not executed |
| A14 | P3 | boundary | only phone speaker/wired/USB offered | selector returns null | `phone speaker earpiece wired and usb are never chosen` | written, not executed |
| A15 | P1 | basic | speaker + SCO earbuds | selects SCO earbuds | `bluetooth sco earbuds beat the phone speaker` | written, not executed |
| A16 | P1 | boundary | LE + classic both offered | LE preferred | `le audio is preferred over classic sco` | written, not executed |
| A17 | P1 | basic | two SCO candidates | first wins deterministically | `first matching bluetooth device of the preferred transport wins` | written, not executed |
| A18 | P2 | boundary | no routes | empty status flags | `RouteStatusTest.no devices gives an empty status` | written, not executed |
| A19 | P1 | basic | speaker + A2DP earbuds | earbuds shown as likely media route | `connected earbuds are reported as the likely media route` | written, not executed |
| A20 | P1 | basic | Bluetooth comm device | communicationIsBluetooth true | `bluetooth communication device is reported as bluetooth call link` | written, not executed |
| A21 | P3 | boundary | built-in earpiece comm device | communicationIsBluetooth false | `phone earpiece communication device is not bluetooth` | written, not executed |
| A22 | P9 | security | manifest permissions | no INTERNET; FGS mic permissions present | source review of `AndroidManifest.xml` | checked in source, not build-merged |
| A23 | P9 | privacy | capture samples | read into ShortArray and discarded; released in `finally` | source review `CallModeService` | checked in source, not device |
| A24 | AC-01..11 | UI | screen states and permission flow | copy/errors match spec | source review `CallModeScreen`, `OnboardingScreen`, `SettingsScreen` | source-reviewed; no render, on-device NOT VERIFIED |
| A25 | P4 | state | failure surfaces while already Stopping | Stopping replaced by Failed(reason) | `CallModeStateMachineTest.failure during stopping replaces stopping with the reason` | written, not executed |
| A26 | P1/P6 | state | duplicate start then stop then duplicate stop | returns true, false, true, false; ends Stopping | `CallModeStateMachineTest.requests are only accepted in states that allow them` | written, not executed |
| A27 | P3/P4 | lifecycle | retry while previous teardown runs, stale start after cancel, stop with no active session | controller ignores rejected requests; stale start ignored; failure only published after cleanup; stop finalizes pending state to Idle(USER); final publish NonCancellable | source review `CallModeController`, `CallModeService` | source-reviewed; no execution / device test |

## Checks actually run here (2026-12-19, after the pivot edits and review fixes)

- Python XML parse of all 13 XML files under `app/src`: passed (manifest,
  strings, backup rules, data extraction rules, icon vector, theme resources,
  launcher icons).
- Python extraction of `R.string.*` references vs `strings.xml`: zero missing,
  zero duplicate names; one intentionally manifest-used `app_name`; no other
  unused string.
- Python `R.drawable.*` check: `ic_call_mode` referenced and present.
- Manifest reviewed in source: no `INTERNET`; declared permissions exactly
  `MODIFY_AUDIO_SETTINGS`, `RECORD_AUDIO`, `FOREGROUND_SERVICE`,
  `FOREGROUND_SERVICE_MICROPHONE`, `POST_NOTIFICATIONS`; service declaration
  with `foregroundServiceType="microphone"` and `exported="false"`.
- Python internal-import/package-path/unused-import scan: passed; raw
  brace/paren counts balanced in every Kotlin file.
- Grep for old product symbols/paths under `app/src`: none remain.
- TOML parse: passed; serialization and unused coroutines-test entries removed.
- `ServiceCompat.startForeground/stopForeground` signatures checked against
  androidx `ServiceCompat.java` source; `setCommunicationDevice` docs checked
  against developer.android.com.

## Owner compiler feedback (2026-12-19)

- Compiler warning reported by the owner:
  `CallModeScreen.kt:521:38 'val Icons.Rounded.VolumeUp: ImageVector' is
  deprecated. Use the AutoMirrored version at
  Icons.AutoMirrored.Rounded.VolumeUp.`
- Fixed in source: `CallModeScreen.kt` now imports
  `androidx.compose.material.icons.automirrored.rounded.VolumeUp` and uses
  `Icons.AutoMirrored.Rounded.VolumeUp` on the Media output route row.
- Python re-scan: no `Icons.Rounded.VolumeUp` or
  `icons.rounded.VolumeUp` import remains; all Kotlin imports used; balanced
  delimiters; XML parses. Not re-built or re-run on device here; the owner
  should rebuild to confirm the warning is gone and report any further
  compiler output.

## Notification permission on app open (2026-12-19)

Scope: `LagFixApp.kt`, `CallModeScreen.kt` (remove notification prompt from
Start flow), docs. No ViewModel/controller/service/permission helper change.

### Acceptance criteria

- AC-N1: On Android 13+ with onboarding flag loaded, app open launches the
  system `POST_NOTIFICATIONS` prompt if permission is not granted and it has
  not been requested this process; it is marked requested before launch.
- AC-N2: Granting or denying that prompt never starts call mode and never
  blocks it. Start asks only for `RECORD_AUDIO` if needed, then calls
  `startCallMode()`.
- AC-N3: On API < 33 no notification permission request is launched.
- AC-N4: Within one process the prompt is not launched again after the first
  attempt (including after visiting Settings); a configuration change keeps
  the ViewModel flag; process restart resets it, matching the documented
  once-per-process rule.
- AC-N5: Existing call-mode behavior (mic denied card, Active warning banner
  when notification access is missing, Settings chip, routing) is unchanged.

### Traces (source-level; not compiled/executed)

| Path | Input | Branches taken | State / actual | Expected | Match |
|------|-------|----------------|----------------|----------|-------|
| P-N1 happy API 33 | first open, permission not granted, flag false, onboarding flag resolves | `onboardingComplete` null→true/false; effect re-runs; `!= null` true → runtime true → `!hasAccess` true → `!requested` true → markRequested, launch | flag=true, prompt launched, no call-mode start | AC-N1, AC-N2 | ✅ trace |
| P-N2 denial | user denies prompt on main screen | callback empty; `CallModeScreen` observer refreshes `hasNotificationAccess` on resume; prompt flag true prevents relaunch | banner only when Active; Start unaffected | AC-N2, AC-N5 | ✅ trace |
| P-N3 API 26–32 | app open | `notificationIsRuntimePermission` false → no launch | no prompt; notifications considered available | AC-N3 | ✅ trace |
| P-N4 re-entry | leave main to Settings and back; effect runs again | mark flag remains true → `!requested` false → no launch | still at most one prompt per process | AC-N4 | ✅ trace |
| P-N5 Start without grant | permission permanently denied; user taps Start | `beginStart`: mic granted → `startCallMode()`; mic missing → mic launcher only; callback grant → `startCallMode()` | no notification launcher in screen | AC-N2 | ✅ trace |
| P-N6 config change / process death | rotate activity / kill process | rotation keeps ViewModel flag true → no repeat; process death resets flag → prompt may appear again if still not granted | once per process | AC-N4 | ✅ trace |

### Checks

- Python XML parse (13 files): passed.
- Strings/imports/delimiters/package-path scan (28 Kotlin files): passed; 75
  strings unchanged, no unused imports, balanced delimiters.
- `CallModeScreen.kt` `notificationLauncher` occurrences: 0; `LagFixApp.kt`
  has the launcher, `markNotificationsRequested`, and guard. `beginStart`
  reduced to mic request or `startCallMode()`.
- Not run: Gradle build/compile/tests; on-device prompt, denial, re-open and
  Start flows. **NOT VERIFIED** until owner rebuilds and tests on a device.

## Low latency mode rename + notification refresh (2026-12-19)

Scope: `strings.xml`, `CallModeService.kt`, new
`res/drawable/ic_notification_stop.xml`, docs. Internal `CallMode*` names and
the `call_mode` channel id were not renamed.

### Acceptance criteria

- AC-R1: Every user-facing string says "Low latency mode" instead of
  "Call mode"; "call link" route wording remains.
- AC-R2: Notification title "Low latency mode"; collapsed/expanded text shows
  "Connecting…" during Starting and call-link active + mono audio after
  confirmation.
- AC-R3: Notification refresh after endpoint confirmation is posted only for
  a live session with notification access and no pending stop; it never
  starts/stops a session.
- AC-R4: Notification has one Stop action with a stop icon, uses `ds_primary`
  accent, is silent, local-only, public visibility, no timestamp, ongoing and
  alert-once; channel remains low importance with no sound/vibration.
- AC-R5: Call-mode routing, cleanup, permission request and state machine are
  unchanged.

### Traces (source-level; not compiled/executed)

| Path | Input | Branches | Actual | Expected | Match |
|------|-------|----------|--------|----------|-------|
| P-R1 Starting | Start tap, permissions ok, foreground promotion | `promoteToForeground` → `buildNotification()` default `active=false` → starting text/big text | notification shows Connecting… | AC-R2 | ✅ trace |
| P-R2 Active | Android confirms endpoint, capture running, notifications allowed, no stop | `runSession` after capture → main thread `updateNotification(true)`: `sessionActive` true, `stopRequested` false, `hasNotificationAccess` true → `notify` active notification; then `onEndpointReady` | collapsed "Earbuds' call link active · Mono audio", expanded big text | AC-R2, AC-R3 | ✅ trace |
| P-R3 Stop race | Stop requested before `updateNotification(true)` runs | `stopRequested` true → return; teardown later removes notification | no active refresh posted | AC-R3 | ✅ trace |
| P-R4 Notification denied | API 33+ permission denied, session Active | `hasNotificationAccess` false → update returns; foreground service still runs | no refresh crash; app warning remains | AC-R3, AC-R5 | ✅ trace |
| P-R5 API < 33 / channel | O+ device, existing `call_mode` channel from an older install | `createNotificationChannel` called unconditionally with same ID updates channel name/description; channel low importance, no sound/vibration; `getColor(ds_primary)` resolves light/dark values | notification builds; channel renamed | AC-R4 | ✅ trace |
| P-R6 rename scan | all strings | no "call mode"/"call-mode" case-insensitive; `R.string` refs intact | 78 strings, no missing/unused | AC-R1 | ✅ scan |

### Checks

- Python XML parse (14 files): passed; new stop vector valid.
- Strings: 78, no duplicates/missing/unused; zero user-facing "call mode"
  mentions.
- Drawables: `ic_notification_stop` referenced; no missing/unused drawables.
- Imports/package paths/delimiters (28 Kotlin files): passed.
- Better Design `check-comprehension` main screen: `revise` (141 words,
  4-word Start label, jargon "latency"); kept because the product name and
  disclosures are required.
- Not run: Gradle build/compile, unit tests, rendered notification review,
  device run. **NOT VERIFIED** until owner rebuilds and checks compact and
  expanded notification, Starting→Active text update, Stop action, and rename
  on device.

## UI improvement pass (2026-12-19, static + MCP checks only)

Scope: `Theme.kt`, `colors.xml`, `Components.kt`, `CallModeScreen.kt`,
`OnboardingScreen.kt`, `SettingsScreen.kt`, `strings.xml`. Call-mode state
machine, controller, service, permissions and ViewModel logic were not
changed.

- Python XML parse of all 13 XML files: passed.
- Strings: 75, zero duplicates, zero missing refs, zero unused except
  manifest-only `app_name`; new refs `call_route_chip_likely`,
  `call_route_chip_confirmed`, `settings_notifications_chip_on/off` present.
- Import/package/brace/paren check across 28 Kotlin files: passed; removed
  unused `size` import in `CallModeScreen.kt`; all 32 rounded icon references
  imported; no `Modifier.scale()`/`alpha()`, no hardcoded `Color(0x…)` in the
  four changed UI files.
- Contrast (derived from sRGB token pairs, WCAG 2.2 AA body text ≥4.5:1):
  onSurface on successContainer 13.63:1 light / 10.72:1 dark; dangerText on
  dangerContainer 5.00:1 / 5.07:1; warningText on warningContainer 4.97:1 /
  7.32:1; onPrimary on primary 4.84:1 / 7.87:1; onPrimary on error 6.37:1 /
  6.32:1; onPrimaryContainer on primaryContainer 13.24:1 / 11.28:1;
  onSurfaceVariant on surfaceVariant 4.69:1 / 5.30:1; muted #64686E on
  surface 5.14:1 and background 5.36:1. The old #6E7278 was 4.43:1 on surface
  and 4.05:1 on raised surface; the old Active chip successText on
  successContainer was 4.45:1 and was replaced with onSurface text.
- Better Design `check-comprehension` (`surface: "phone"`): main screen,
  onboarding steps 1–3 and Settings. All five returned `revise`. Fixed:
  unexplained "TWS" onboarding header removed, 26-word trade-off sentence
  split, 34-word About sentence split (then final 27-word sentence split),
  reset button renamed to "Replay introduction". Remaining serious findings
  are the ~40-word phone static-copy budget (main 133, onboarding 86/37/94,
  Settings 135): these words are the product-mandated honest disclosures
  (trade-offs, confirmed-vs-inferred route hints, microphone/data/privacy
  statement) and were kept. Minor findings remaining: 15-second test on main,
  onboarding and Settings; "Continue"/"Done" step labels are intentionally
  flow navigation; "Start call mode" is 3 words by product requirement.
- 21st `check` on the `PrimaryActionButton` snippet: 0 errors, 0 warnings,
  0 suggestions (snippet only).
- No `inspect-spacing` with `nativeStates` / `get-jig-guide` run: no built
  APK, device render or `uiautomator dump` available here.
- Not compiled or rendered: `Crossfade`, `animateColorAsState`,
  `collectIsPressedAsState`, `graphicsLayer`, `HorizontalDivider`,
  `TopAppBarDefaults.topAppBarColors`, `BackHandler`, and the new rounded
  icon imports are unverified against the pinned Compose 1.7.8 / Material3
  1.3.1 artifacts until the owner builds.

## Quick Settings tile (2026-12-19)

Scope: new `callmode/CallModeTile.kt` and `callmode/CallModeTileService.kt`,
`MainActivity.kt`, `ui/LagFixApp.kt`, `ui/LagFixViewModel.kt`,
`ui/screens/CallModeScreen.kt`, `AndroidManifest.xml`, `strings.xml`, new
`CallModeTileTest.kt`, and docs. No change to routing, capture, cleanup,
`CallModeStateMachine` transitions, `CallModeController` logic,
`CallModeService`, `AppPermissions`, Gradle dependencies or declared
permissions.

### Acceptance criteria

- AC-T1: The tile shows the real shared state: label "Low latency mode" and
  bolt icon `ic_tile_low_latency` (changed from `ic_call_mode` in the icon
  follow-up); active tile state only for Starting and Active;
  subtitles Off, Mic access needed, Starting…, Active, Stopping…, No earbuds,
  Route refused, Mic unavailable, Unavailable mapped from
  `CallModeState` + microphone permission; version-gated API 29 subtitle and
  API 30 state description; combined content description below API 30.
- AC-T2: Tap while Starting or Active calls `controller.requestStop()`
  directly; tap while Stopping is ignored; tap while Idle or Failed opens the
  visible app to start/retry and never starts the microphone foreground
  service from the tile.
- AC-T3: Tile starts use `startActivityAndCollapse` with the `PendingIntent`
  overload on API 34+ and the deprecated `Intent` overload below 34; the
  launch carries a one-shot `TileStartRequest` that is consumed, restored
  across recreation, returns to the main screen if Settings was open, waits
  for the open-time notification prompt to settle, requests microphone
  permission if needed, and auto-returns to the previous app only once Active
  when the app was not visible.
- AC-T4: No new permissions, no `INTERNET`, no direct background start; manifest
  declares the tile service exported with
  `android.permission.BIND_QUICK_SETTINGS_TILE`, `QS_TILE` action and
  `TOGGLEABLE_TILE` meta-data, label ≤ 18 characters.
- AC-T5: Existing state machine, controller, service routing/capture/cleanup,
  notification, permission flow and no-automation behavior are unchanged.

### Critical paths

- PT1 [happy] Starting/Active tile tap → direct Stop → Stopping → Off.
- PT2 [happy] Off tile tap with app in background → open app → wait prompt →
  start → Active → auto-return to previous app.
- PT3 [boundary] Starting/Active still highlighted? Starting highlighted;
  Stopping tap ignored; permission-missing Idle shows Mic access needed.
- PT4 [error] Failure states show their honest subtitle; tap opens app;
  microphone denial stays in app with reason.
- PT5 [state] Activity recreation during pending tile request or notification
  prompt does not duplicate the request or open two dialogs.
- PT6 [security] Tile service protected by BIND permission, no INTERNET, no
  direct `requestStart` from tile.

### Adversarial cases

| id | path | category | attacks | expected (AC) | test id | result |
|----|------|----------|---------|---------------|---------|--------|
| AT1 | PT3 | boundary | Idle with mic granted vs missing | OFF vs MIC_NEEDED | `CallModeTileTest.idle tile asks for microphone access only when it is missing` | written, not executed |
| AT2 | PT4 | error | every CallModeFailure with mic granted and denied | each typed failure label kept regardless of permission | `CallModeTileTest.failed states keep their honest reason on the tile regardless of permission state` | written, not executed |
| AT3 | PT1/PT2 | state | tap Starting, Active, Stopping, Idle and all Failed | STOP, STOP, IGNORE, OPEN_APP, OPEN_APP | `CallModeTileTest.starting and active stop on tap while stopping ignores taps` | written, not executed |
| AT4 | PT3 | boundary | active flag for every state | only Starting and Active active | `CallModeTileTest.only starting and active are shown as active on the tile` | written, not executed |
| AT5 | PT1–PT4 | property/fuzz | 200 seeded random state-machine walks × 20 events, random permission | tile active flag iff STOP action iff Starting/Active with one consistent action | `CallModeTileTest.every state reachable from the state machine has one consistent tile action` | written, not executed |
| AT6 | PT2/PT5 | concurrency/state | rotation while tile start pending, rotation while notification prompt SHOWING | pending request restored once; prompt stays SHOWING until result; mic dialog not opened over notification dialog | source trace only (no Android test) | source-reviewed, not executed |
| AT7 | PT6 | security | manifest/tile source review | BIND permission, exported true, no INTERNET, no `requestStart` in tile service, API-gated calls | static scan | passed static scan, not built |

### Traces (source-level; not compiled/executed)

| Path | Input | Branches | State / actual | Expected | Match |
|------|-------|----------|----------------|----------|-------|
| PT1 | state Active, tap tile | `onClick`: `tileTapActionFor(Active)` → STOP → `controller.requestStop()` → `onStopRequested()` returns true → state Stopping → refresh Stopping inactive; service stop intent; ends Idle(USER) | service stops, tile shows Stopping then Off | AC-T2 | ✅ trace |
| PT1b | state Starting, tap tile | action STOP → `requestStop()` accepted from Starting → Stopping → service cancels start and returns Idle(USER) | no stuck Starting | AC-T2 | ✅ trace |
| PT2 | state Idle, mic granted, app background, tap tile | action OPEN_APP → intent extra + autoMinimize true → API34 PendingIntent / legacy Intent → collapse QS → MainActivity consume extra (id++), remove extras → CallModeScreen waits prompt DONE (already DONE if no prompt) → Idle branch sets autoMinimize true → `beginStart()` mic present → `startCallMode()` → Active → effect sees Active & autoMinimize → `moveTaskToBack(true)` | starts once, returns to previous app after Active | AC-T3 | ✅ trace |
| PT2b | state Idle, mic missing, tap tile | action OPEN_APP → MainActivity → wait prompt DONE → Idle branch autoMinimize true → `beginStart()` → mic launcher → grant → callback `startCallMode()` → Active → auto-return; deny → callback clears autoMinimize, sets micDenied, stays in app | permission asked, denial leaves app open | AC-T3 | ✅ trace |
| PT2c | state Failed(NO_EARBUDS), tap | action OPEN_APP → app starts → controller state machine accepts start from Failed → Starting → service fails again with NO_EARBUDS → Failed; autoMinimize cleared on Failed | stays open with real reason | AC-T2/AC-T4 | ✅ trace |
| PT3 | state Stopping, tap | action IGNORE → refresh Stopping; no stop intent | no-op | AC-T2 | ✅ trace |
| PT3b | state Idle, no mic permission | `tileVisualStateFor` → MIC_NEEDED, inactive; subtitle Mic access needed; tap OPEN_APP | honest label, opens app | AC-T1/AC-T2 | ✅ trace |
| PT4 | state Failed(ROUTING_REFUSED/MIC_UNAVAILABLE/SERVICE_UNAVAILABLE), tap | tile inactive + typed subtitle; tap OPEN_APP → app retry via controller; if Failed again stays open | honest failure, retry path | AC-T1/AC-T2 | ✅ trace |
| PT5 | rotation while `_tileStartRequest` pending | onCreate saved != null reads counter + pending + autoMinimize; restores request same id; effect handles once and clears; extras already removed | one start | AC-T3 | ✅ trace |
| PT5b | rotation while notification prompt SHOWING | VM survives with requested=true, prompt=SHOWING; LagFixApp effect sees requested & SHOWING → returns without DONE; re-registered launcher callback later sets DONE; waiting tile effect runs then | no overlapping mic dialog | AC-T3 | ✅ trace |
| PT6 | any tile refresh on API 26–28 / 29 / 30+ / 34+ | API 29 gate skips subtitle; API 30 gate skips stateDescription + uses combined contentDescription; API 34 gate picks PendingIntent overload; legacy Intent below 34 | no missing-method or UnsupportedOperationException | AC-T1/AC-T3 | ✅ trace |

### Checks run after final tile edits

- Python XML parse of 14 XML files: passed, zero errors.
- Strings: 89, zero duplicates, zero missing refs, zero unused except
  manifest-only `app_name`; no "call mode" text; tile label 16 chars.
- Drawables: 3 drawables, all referenced, none missing/unused; manifest and
  tile service use `ic_tile_low_latency`; notification keeps `ic_call_mode`.
- Icon follow-up (2026-12-19): tile icon is now the distinct
  `ic_tile_low_latency` bolt; static XML/drawable checks passed; not built or
  viewed on device.
- Manifest: tile service exported=true with `BIND_QUICK_SETTINGS_TILE`, label
  and icon; `QS_TILE` action; `TOGGLEABLE_TILE=true`; foreground service
  exported=false type microphone; exactly 5 permissions and no `INTERNET`.
- Imports/package paths/unused imports/delimiter balance across 26 main + 5
  test Kotlin files: passed, no issues; all internal imports resolve.
- Source checks: tile service calls `controller.requestStop()`, no
  `requestStart`; `tile.updateTile()`; version guards for API 29/30/34;
  `Tile.STATE_ACTIVE`/`INACTIVE`; `Icon.createWithResource`; PendingIntent and
  legacy collapse overloads present; MainActivity extra handoff; prompt gate
  in LagFixApp; `moveTaskToBack(true)` in CallModeScreen.
- Tests: 33 JVM `@Test` methods across 5 test files including 5 new
  `CallModeTileTest` tests; none executed here.
- API docs consulted: `Tile` and `TileService` on developer.android.com
  confirming API levels and collapse overload behavior.
- Not run: Gradle build/compile/lint/typecheck, JUnit execution, device test,
  rendered Quick Settings tile check. **NOT VERIFIED** until the owner builds
  and tests the tile on Android 8–16 devices/emulators (especially Android 14+
  for the visible-activity start rule).

- Icon update (decision 32): new `res/drawable/ic_tile_low_latency.xml` bolt
  icon referenced by the manifest tile declaration and `CallModeTileService`;
  `ic_call_mode` remains the notification small icon only.

## Not run

- No Gradle build, compile, lint or unit test execution: no JDK / Android SDK
  in this environment.
- No unit test execution (33 JVM tests written but not run).
- No on-device test of routing, notification visibility, permission dialogs,
  disconnect auto-stop, audio actually moving to the call link, the Quick
  Settings tile flows, or legacy SCO.
- No rendered UI/screenshot verification, native spacing measurement or
  rendered Quick Settings tile check.

## Verdict

**NOT VERIFIED.** The call-mode pivot, the UI improvement pass, the
open-time notification permission request, the "Low latency mode" rename
with notification refresh, and the Quick Settings tile have all been written
and statically reviewed (plus derived contrast and MCP copy checks), but
nothing has been compiled or executed. The owner must run Gradle sync,
`./gradlew :app:assembleDebug`, `./gradlew :app:testDebugUnitTest`, fix any
compiler findings (including new UI APIs/icons and the tile service), and
complete the on-device steps in `project_docs/Memory.md`. Do not claim the
call-mode routing, redesigned UI, notification refresh or Quick Settings tile
works until those pass.
