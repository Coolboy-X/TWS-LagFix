# TWS LagFix — Memory

## Project

TWS LagFix is an Android application whose product is **Low latency mode**
(renamed from "Call mode" on 2026-12-19): one manual Start/Stop action that
asks Android to move audio onto the earbuds' low-latency communication link
(Bluetooth SCO / LE Audio call route) and holds it open with a live, discarded
`VOICE_COMMUNICATION` capture in a foreground service. A Quick Settings tile
offers the same manual control. It is local-only: no account, no network
permission, no stored audio or history. Built with Kotlin and Jetpack Compose
in `Latency_Remover`.

On 2026-12-19 the owner confirmed call mode is the main part of the app and
decided to delete the earlier diagnostics / latency-measurement /
recommendation / test-history / catalogue product entirely.

## Locked environment facts

- The project directory is `/storage/emulated/0/AndroidIDEProjects/Latency_Remover`.
- The application id and namespace are `com.latencyremover`. The user facing
  name is "TWS LagFix".
- **There is no JDK and no Android SDK in this environment.** `java` is not
  installed, `ANDROID_HOME` is empty, and there is no `sdkmanager`. Gradle
  builds and Android test runs cannot be executed here and are run by the
  project owner.
- The original scaffold was pinned to Gradle 9.0.0, AGP 8.13.0 and Kotlin
  2.1.0, with `targetSdk = 34` and a View based `MainActivity`.
- The scaffold had never completed a build: there is no `build` directory and
  no Gradle wrapper distribution on this machine.
- Python 3 is available and was used to write an independent reference
  implementation of the signal analysis.
- **The installed IDE is Android Code Studio** (package `com.tom.rv2ide`,
  version v1.0.0+gh.r05, the official GitHub release APK: same 124,954,407
  bytes). While its LogWire feature is enabled (**Preferences → Developer
  options → Debugging → Enable LogWire**), its `GradleBuildService` passes
  `--init-script ide-logger-init.gradle`, which adds in `afterEvaluate`:
  `implementation files('.../plugins/logger/logger-runtime.aar')` and
  `coreLibraryDesugaring 'com.android.tools:desugar_jdk_libs:2.0.4'`.
  **That release APK does not contain `assets/data/common/logger-runtime.aar`**
  (checked every zip entry of the installed base APK; only `android.jar`,
  `androidide.init.gradle`, `idesetup` and `tooling-api-all.jar` exist under
  `assets/data/common`). The IDE's `getLoggerRuntimeAar()` fails to extract it
  and still writes the path into the init script, so the path never exists.
  A missing local AAR is what makes AGP 8.13's `VariantDependencies` model
  fail with `Null extracted folder for artifact`; reading it fails with
  `No such file or directory`. With LogWire off the init script is not
  passed and the owner confirmed that sync succeeds.
- **The IDE's LogWire runtime, even when supplied, would break the project's
  privacy rule.** The runtime source at the same tag
  (`logging/logsender`, GPL-3.0) declares `android.permission.INTERNET`,
  `FOREGROUND_SERVICE` and a packaged `LogSenderInstaller` content provider
  plus `LogSenderService`, and streams `logcat` over a localhost socket to
  the IDE. `project_docs/Rules.md` says "Never declare the `INTERNET`
  permission", and `Architecture.md` and `Design.md` state the app declares
  no `INTERNET` permission. Bundling it would change the app's security
  model. No public Maven artifact for `logsender` exists under
  `io.github.mohammed-baqer-null` on Maven Central.
- **`settings.gradle.kts` neutralises the IDE's broken injection.** See
  decisions 20 and 21.

## Verified API decisions

Each of these was checked against platform documentation or platform source
during implementation, not assumed.

1. **`AudioManager.getProperty` is public** and accepts exactly five keys:
   `PROPERTY_OUTPUT_SAMPLE_RATE`, `PROPERTY_OUTPUT_FRAMES_PER_BUFFER`,
   `PROPERTY_SUPPORT_MIC_NEAR_ULTRASOUND`, `PROPERTY_SUPPORT_SPEAKER_NEAR_ULTRASOUND`
   and `PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED`. There is no codec key.
2. **The active Bluetooth codec cannot be read by an ordinary app.**
   `BluetoothA2dp.getSupportedCodecTypes()` is API 35 but requires
   `BLUETOOTH_PRIVILEGED`, and `BluetoothCodecConfig` is hidden. The codec
   fact therefore always reads as unavailable.
3. **`AudioRecord.getTimestamp(AudioTimestamp, int timebase)` exists from API
   24** and returns an `int` status, `AudioRecord.SUCCESS` on success. This was
   confirmed in the `android14-release` and `android16-release` branches of the
   platform source and in the API reference.
4. **`AudioTimestamp.TIMEBASE_BOOTTIME` and `TIMEBASE_MONOTONIC` are API 24.**
   `AudioTrack.getTimestamp(AudioTimestamp)` is API 19 and always uses the
   monotonic timebase. Both sides of the measurement therefore share one clock,
   which is what makes an end to end delay measurable at all.
5. **`AudioDeviceInfo` types**: `TYPE_BLUETOOTH_A2DP` is 8, `TYPE_BLUETOOTH_SCO`
   is 7, `TYPE_BLE_HEADSET` is 26, `TYPE_USB_HEADSET` is 22,
   `TYPE_BLE_BROADCAST` is 30. A Bluetooth LE headset is reported as LE, but
   the platform does not tell apps whether it is LE Audio with LC3 or classic
   Bluetooth LE, so the app does not claim that it is LE Audio.
6. **`AudioTrack.PERFORMANCE_MODE_LOW_LATENCY` is API 26**, which is exactly
   this project's minimum. Google's Oboe documentation states that Bluetooth
   devices do not support low latency streams, so the refusal is reported as
   expected behaviour rather than a fault.
7. **`MediaRecorder.AudioSource.UNPROCESSED` is API 24** and
   `VOICE_PERFORMANCE` is API 29. `VOICE_PERFORMANCE` is preferred when it is
   available because it minimises the coupling between the capture and
   playback paths.
8. **There is no public API for the active media Bluetooth device.**
   `AudioManager.getActiveBluetoothDevices()` is not part of the public SDK;
   the Kotlin compiler rejected it in `AudioRouteReader` with `Unresolved
   reference 'activeBluetoothDevices'`. `AudioManager.getDevices(GET_DEVICES_OUTPUTS)`
   (API 23) lists connected output devices. `AudioManager.getCommunicationDevice()`
   is API 31 and reports only the active call route, not media. `AudioDeviceCallback`
   has only `onAudioDevicesAdded` and `onAudioDevicesRemoved`; there is no
   `onAudioDevicesConfigured`, which the compiler also rejected. Routes are
   therefore reported as present on the output list and never as the confirmed
   media route.
9. **`AudioManager.registerAudioDeviceCallback` needs no permission**, so the
   route signal keeps working when the user declines Bluetooth access.
10. **There is no public intent for the global Developer options screen.** The
    app offers the per application developer settings page and written
    navigation steps instead of a button that would not work.
11. **No official Google or Android source states that LE Audio is lower
    latency than A2DP.** The verified AOSP page describes a low latency mode
    for LE audio and notes that A2DP supports only the free and low latency
    modes. The app's wording stays inside what that page says.
12. **Toolchain matrix**: Kotlin 2.1.0 to 2.1.10 supports Gradle 7.6.3 to
    8.10, and Kotlin 2.1.20 to 2.1.21 supports Gradle up to 8.12.1. Gradle
    9.0.0 is outside that range. AGP 8.13.2 bundles R8 8.13.19, which is the
    first R8 that supports Kotlin 2.3. The project owner chose to leave the
    pinned versions untouched, so the app is built with Kotlin 2.1.0, AGP
    8.13.0 and Gradle 9.0.0. The Compose compiler plugin is therefore pinned to
    2.1.0, and the Compose BOM was set to 2025.03.01, which pins Compose 1.7.8
    and Material 3 1.3.1. Newer BOMs are compiled with Kotlin 2.2 metadata,
    which a 2.1.0 compiler refuses to read.
13. **Quick Settings tile APIs**: `TileService` and `Tile` are API 24;
    `Tile.setLabel`, `setIcon`, `setContentDescription`, `setState` and
    `updateTile` are API 24; `setSubtitle` is API 29; `setStateDescription` is
    API 30. `startActivityAndCollapse(PendingIntent)` is API 34, and the
    deprecated `Intent` overload throws `UnsupportedOperationException` on
    API 34+. `TOGGLEABLE_TILE` meta-data is API 30. On Android 14+ a tile tap
    is not a while-in-use exemption for a `microphone` foreground service, so
    the tile never starts `CallModeService` directly. These facts were checked
    against the `Tile` and `TileService` reference on developer.android.com
    and the foreground-service restriction guidance during implementation.

## Decision log

1. **2026-10-20 — Compose over Views.** The PRD requires Jetpack Compose with
   Material 3, so the scaffold's `AppCompatActivity`, its layout and the
   `appcompat`, `material` and `constraintlayout` dependencies were removed.
2. **2026-10-20 — Two DataStore files, not one.** The history store is a
   separate file so that it can be excluded from device backups by path while
   the app's own settings are still backed up.
3. **2026-10-20 — No internet permission.** Rather than promising that data
   stays local, the permission is simply absent, which makes uploading
   impossible.
4. **2026-10-20 — Permission optional core.** The whole diagnostic works with
   no permissions. Bluetooth access only adds the headset name, and the
   microphone is only needed for the acoustic method.
5. **2026-10-20 — Facts carry a machine readable code.** An early version of
   the recommendation engine compared a rule against a localised display
   string. That would have changed the advice when the interface was
   translated. Facts now carry both a display value and a stable code, and
   rules match on the code.
6. **2026-10-20 — The acoustic method uses two platform clocks.** The first
   design correlated the recording against a repeating burst train and hoped
   to recover the delay from the peak position. That cannot work, because the
   recording's timeline and the playback's timeline are not related. The
   measurement now compares the presentation clock with the capture clock.
7. **2026-10-20 — The onset detector was calibrated against a reference
   implementation.** The first conversion from an envelope index to a sample
   position was wrong by a factor of the window size, and the reference
   implementation exposed it. The correction was then swept over amplitude,
   noise level and phase, and the residual stayed inside three samples, 0.06
   ms.
8. **2026-10-20 — Onsets are no longer truncated to the expected count.** A
   stray sound in the room used to cause a real burst to be dropped. The
   detector now returns every onset and the alignment step works out which of
   them belong to the bursts.
9. **2026-10-20 — Only the baseline recommendation is app managed.** Nothing
   in the app can change Bluetooth behaviour, so the rules say so rather than
   offering a switch that does nothing.
10. **2026-10-20 — Catalogue entries must be citable.** A headset entry
    records the manufacturer page it came from and the date that page was
    read. Entries that cannot be cited are not shipped.
11. **2026-10-20 — The owner's headset was added to the catalogue.** The numBer
    Super Buds Pro GT 99 was verified against the manufacturer's product page
    and its own user manual. The manual documents a game mode on the earbud
    itself, and the manufacturer states 35 ms with that mode. The figure is
    labelled as the manufacturer's claim and is never mixed with the app's own
    measurements.
12. **2026-10-20 — The design system's light status colours were corrected.**
    The system's light mode success, warn and danger hues measure 2.90:1,
    2.15:1 and 3.83:1 on the light background. They are kept for fills, and
    three darker text-safe variants were added.
13. **2026-10-20 — Two adversarial reviews were run against the specification.**
    The first found three compile errors, a microphone leak, a seven second
    main thread block in the tap along method, a rule that matched headset
    features by a substring three of the six shipped headsets did not contain,
    thirteen collected facts that were never shown, and two monitors that were
    never started. The second pass found three further missing arguments, a
    broken test fixture and another timing fault. Every finding was fixed. The
    ledger is in `.verification/LEDGER.md`.
14. **2026-10-20 — The arrival alignment works from the burst period.**
    The first version walked a contiguous run of detected onsets, so a stray
    sound between two bursts destroyed the measurement. It now works from the
    known repeat distance, so a sound that is not a burst simply does not sit
    where a burst is expected. The step was moved into a pure object so it can
    be checked without a phone.
15. **2026-10-20 — The rate the platform really ran at is measured.**
    The requested format rate was being used to turn frame positions into
    times, which is wrong whenever the framework resamples. The rate is now
    derived from the platform clock itself, sampled during the run.
16. **2026-10-20 — The reference implementation lives in the repository.**
    `tools/reference_signal.py` is an independent implementation of the signal
    analysis. It is what the expected values in the Kotlin tests come from, and
    it can be run by anyone to check the numbers without a phone.
17. **2026-10-20 — The energy envelope can no longer produce NaN.**
    A running sum of squares, kept by adding and subtracting squares, can end
    a hair below zero through rounding. `Math.sqrt` of that is NaN, and one
    NaN was enough to make the whole threshold NaN and silently reject a
    recording. The sum is now floored at zero before the square root, in both
    the Kotlin detector and the reference implementation. `OnsetDetectorTest`
    has a regression case: a loud tone followed by a quiet one.
18. **2026-10-20 — The alignment test's clock model and edit positions were
    corrected.** The first version offset the capture clock by the delay *and*
    shifted the audio by the same amount, which counted the delay twice, and
    it also applied the capture clock offset a second time wrongly by a factor
    of 48 000. Two edits (the stray tone between bursts and the missing burst)
    were written at source positions instead of recording positions. All three
    are fixed; the test model now matches the way `AcousticProbe` builds its
    `FrameClock`s from the platform timestamps.
19. **2026-10-20 — Statistics moved into `SignalStats`.** The three summary
    functions lived in `AcousticProbe`'s companion object, which made pure
    analysis code depend on a class that imports `android.media`. They now live
    in a pure object so the JVM tests touch no framework class.
20. **2026-12-19 — The IDE's LogWire AAR stays usable via a local Maven
    republish in `settings.gradle.kts`.** The first sync failed in AGP's
    `VariantDependencies` model builder on the IDE-injected local file
    dependency `logger-runtime.aar`, not on project code. Turning LogWire off
    unblocked sync but removes the IDE's log view. Instead, `settings.gradle.kts`
    registers `gradle.beforeProject { afterEvaluate { ... } }`, which runs
    after the IDE init script's own `afterEvaluate`. For each configuration
    holding a `FileCollectionDependency` named `logger-runtime.aar`, it copies
    the exact AAR bytes into `.gradle/ide-logger-repo` as
    `com.tom.rv2ide.logwire:logger-runtime:<sha256>` with a minimal POM,
    removes the file dependency, and adds the module coordinate. The local
    repository is declared in `dependencyResolutionManagement.repositories`.
    AGP 8.13 consumes the AAR as a normal module. The code is a no-op when
    LogWire is off. Not executed here (no JDK or SDK); the owner must
    re-enable LogWire and sync to confirm.
21. **2026-12-19 — The LogWire workaround now tolerates a missing AAR.** The
    first version read the injected AAR to hash and publish it; with the
    installed IDE that file never exists, so configuration failed with
    `.../logger-runtime.aar (No such file or directory)`. The settings script
    now always removes the injected file dependency first. If the file exists
    it republishes it as `com.tom.rv2ide.logwire:logger-runtime:<sha256>`; if
    it does not exist it logs a warning (`LogWire: the IDE injected ... but
    that file does not exist ...`) and leaves the build without a sender.
    Sync and builds therefore work with Enable LogWire on; the IDE's App Logs
    view stays empty until the IDE ships or is given a working runtime.
    The local repository URL is wrapped in `java.net.URI` with a guaranteed
    trailing slash (a plain `String` failed script compilation at
    `settings.gradle.kts:48`, reported by the owner).
    Not executed in full here (no JDK or SDK); the owner must re-sync.
22. **2026-12-19 — First compiler run after the IDE sync succeeded fixed two
    invented platform APIs and one smart-cast miss.**
    - `settings.gradle.kts` first failed script compilation because the local
      repository `url` was assigned a `String` where Gradle expects `URI`.
      The value is now wrapped in `java.net.URI(...)`; the owner's next sync
      reached `:app:compileDebugKotlin`, confirming the settings workaround
      compiles and configures.
    - `AudioRouteMonitor` overrode `AudioDeviceCallback.onAudioDevicesConfigured`,
      which does not exist; the override was removed (only added/removed exist).
    - `AudioRouteReader` called `AudioManager.activeBluetoothDevices`, which
      does not exist. The two helper methods were removed, and
      `RoutePresence.ACTIVE` plus the "confirmed" explanation string were
      removed. `DiagnosticCollector`'s connection fact now reports a connected
      Bluetooth output from `GET_DEVICES_OUTPUTS` with `DETECTED` evidence and
      the inferred-route explanation; the onboarding Bluetooth copy now says
      why access is requested (connect/disconnect events).
    - `ResultScreen.nextStep` read `isFaster`/`isSlower` on the
      `ComparisonResult` interface; branches now narrow to
      `ComparisonResult.Comparable` before reading them.
    Not re-compiled yet here (no JDK or SDK); the owner must build again.
23. **2026-12-19 — Bottom tabs are local state, not navigation destinations.**
    The owner built the debug APK successfully and reported that tapping the
    "TWS LagFix" bottom tab while on another tab moved back to the latency
    tab. Rather than diagnosing Navigation Compose's saved-state restore in a
    build that cannot be run here, `MainScaffold` now keeps the selected tab
    in `rememberSaveable` state and renders the selected screen directly.
    `DashboardScreen`'s shortcuts switch that state; Settings and a result
    are overlays on top of the selected tab, with `BackHandler` support and
    a back arrow on `SettingsScreen`. The `navigation-compose` dependency was
    removed from `app/build.gradle.kts` and `gradle/libs.versions.toml`.
    Awaiting the owner's rebuild and tab check.


24. **2026-12-19 — Product pivoted to call mode only; old diagnostics product
    deleted.** Owner confirmed the Instagram-call trick (moving audio onto the
    earbuds' call link) is the main part of the app, not an experimental
    feature, chose "Delete all of it" for Optimizations, Latency test, Result
    and Test history, and chose manual one-tap Start/Stop (no automatic
    foreground-app detection / Usage Access).
    - Deleted: `measurement/*`, `optimization/*`, `device/*`,
      `diagnostics/DiagnosticCollector`, `bluetooth/BluetoothObserver`,
      `audio/LatencyPathProbe`, `data/TestHistoryRepository`,
      `core/model/{DiagnosticReport,Evidence,Measurement,OutputProfile,Recommendation,Result,TestResult,UseCase}.kt`,
      `core/util/{CopyProvider,Formatters}.kt`, old screens
      (`DashboardScreen, OptimizeScreen, LatencyTestScreen, HistoryScreen,
      ResultScreen`), old tests, `tools/reference_signal.py`,
      `assets/device_profiles.json`.
    - Removed kotlinx-serialization dependency/plugin from
      `app/build.gradle.kts` and `gradle/libs.versions.toml` (versions of the
      remaining dependencies unchanged and still pinned).
    - `PreferencesRepository` keeps only `onboardingComplete`;
      `DataStores.kt` keeps only `settingsDataStore`. Backup rules no longer
      reference history.
    - Manifest now declares `MODIFY_AUDIO_SETTINGS`, `RECORD_AUDIO`,
      `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`,
      `POST_NOTIFICATIONS` and no Bluetooth permissions (device queries via
      `AudioManager` need none). Still no `INTERNET`. Service
      `.callmode.CallModeService` with `foregroundServiceType="microphone"`,
      `exported="false"`.
    - New call-mode state machine (`CallModeStateMachine`, pure, synchronized,
      StateFlow) and `CallModeController` shared by UI and service through
      `AppContainer`; `CallModeService` implements the platform side; UI adds
      `CallModeScreen` (main), rewritten `OnboardingScreen` (3 steps) and
      `SettingsScreen` (notifications/data/about/reset). `LagFixApp` is now
      onboarding → main / Settings overlay, no tabs.
    - `AudioRouteReader` simplified to output routes + communication device;
      `RouteStatus` added for the route card; `AppPermissions` now microphone
      and notification checks only; `SettingsIntents` keeps Bluetooth settings
      and app notification settings.
    - Docs (`PRD, Rules, Architecture, Design, Phases`) rewritten for call
      mode. Verification ledger reset for the new spec and marked NOT VERIFIED
      pending the owner's build, unit tests and on-device checks.

25. **2026-12-19 — API details used by the call-mode service (checked against
    developer.android.com during design).**
    - `AudioManager.getAvailableCommunicationDevices()`,
      `getCommunicationDevice()`, `setCommunicationDevice(AudioDeviceInfo)`,
      `clearCommunicationDevice()` exist from API 31. `setCommunicationDevice`
      returns a boolean, requires the device be in the available list, and
      priority among competing apps goes to the app holding
      `MODE_IN_COMMUNICATION` — so the service sets `MODE_IN_COMMUNICATION`
      on API 31+ as well as legacy.
    - The doc states a selection lasts while the requesting process lives,
      until cleared or the device disconnects; service clears it on every stop
      path.
    - Legacy path (API 26–30): `startBluetoothSco` / `stopBluetoothSco` /
      `isBluetoothScoOn` / `MODE_IN_COMMUNICATION`; active confirmation waits
      up to 2 s for a `TYPE_BLUETOOTH_SCO` output route to appear. API 31+
      confirms by reading `getCommunicationDevice()?.id` up to 1.2 s after
      `setCommunicationDevice`.
    - `ServiceCompat.startForeground(service, id, notification, type)` and
      `ServiceCompat.stopForeground(service, STOP_FOREGROUND_REMOVE)` verified
      against androidx `ServiceCompat.java` source; below API 29 the type is
      ignored by the compat call.
    - `POST_NOTIFICATIONS` runtime permission on API 33+: declining it does not
      block a foreground service, but the notification is not shown in the
      status bar; the UI warns and links to app notification settings.
    - Unverified on hardware: whether a given phone moves game/video media onto
      the call route while call mode holds the communication device, and legacy
      SCO behaviour. Owner must test on device.

26. **2026-12-19 — Call-mode teardown and request guards hardened during
    self-review.** State machine `onStartRequested` / `onStopRequested` return
    whether the request was accepted; `CallModeController` only launches
    service intents for accepted changes. `CallModeService` records a failure
    reason on the worker and publishes `Failed` from `completeSession` on the
    main thread only after `finally` has released `AudioRecord`, cleared the
    communication device / SCO and restored audio mode, so a retry from Failed
    can never race a previous teardown. `onFailed` is accepted from Stopping
    as well as Starting/Active, and stale start intents are ignored (they
    still satisfy the `startForegroundService` promotion contract before
    immediately leaving the foreground and stopping). A stop with no active
    session finalizes Starting/Stopping to Idle. The final state publication
    uses `NonCancellable + Dispatchers.Main`.
    `CallModeScreen` keeps the one-time notification prompt flag in the
    ViewModel, clears a stale microphone denial on resume, and offers an app
    settings shortcut when microphone access is denied. Active/notification
    copy now says Android confirmed the call link and capture, rather than
    claiming all audio moved. Unused `AudioRoute.signature`,
    `mediaRoutes` and their tests were removed with stale measurement wording.

27. **2026-12-19 — UI/UX improvement pass guided by Better Design and
    21st.dev MCP references (Compose source only).** Inspiration came from
    21st.dev component previews of in-call control bars, live status pills,
    onboarding progress cards and voice status rows (web React/shadcn
    references only; no code copied). Better Design Android principles
    (Material colour roles paired with "on" colours, 48dp interactive sizes,
    heading/live-region semantics, permission prompts at point of use,
    bottom-up hierarchy, no bottom nav for a single main screen) shaped the
    following changes:
    - `Theme.kt` / `colors.xml`: light muted text corrected from `#6E7278` to
      `#64686E` (5.14:1 on `surface`, 5.30:1 on background; old value failed
      AA at 4.43:1 / 4.05:1), `LocalHairlineColor` and soft status border
      helpers added, `surfaceTint` and `inverse*` roles set on both schemes,
      and the actual system animation scale read into `LocalMotionScale`.
    - `Components.kt`: added `IconBadge`, `PrimaryActionButton` (56dp,
      graphicsLayer 0.96 press scale with press/press-release springs, snap
      when motion scale is zero), `RouteRow`; `SectionHeader` takes an icon
      and carries `heading()`; `StatusChip` is a compact pill; `InfoBanner`
      accepts warning/info tones; `ErrorState` has an error icon and
      `titleMedium`; `NumberedStep` uses 26dp circles; removed unused
      `LabelledValue`.
    - `CallModeScreen.kt`: status is now a hero `Card` with an
      icon/spinner badge and 24sp title. Idle = surface + primary-container
      badge; Active = `successContainer` fill with success border, onSurface
      text (13.63:1 light / 10.72:1 dark; avoids the 4.45:1 successText on
      successContainer pair) and endpoint name; Failed = `dangerContainer`
      with danger text (5.00:1 / 5.07:1). Container/border colours animate
      220ms and states crossfade; the hero is a polite live region. The
      action is one filled 56dp `PrimaryActionButton` with Play/Close/Stop
      icon and error fill while Active. Route card uses icon-led `RouteRow`s
      with hairline dividers and "Likely"/"Confirmed" chips (text + icon).
      Background-matched top app bar; screen root paints background. All
      permission, state-machine and service logic is unchanged.
    - `OnboardingScreen.kt`: step label + 3-segment progress bar, icon-badge
      step cards with 24sp titles, warning-toned trade-off banner, 56dp
      Continue/Done and Back buttons, 220ms step crossfade (snap with reduced
      motion), BackHandler for previous step; removed the app-name header that
      the comprehension check flagged as an unexplained acronym.
    - `SettingsScreen.kt`: background-matched top bar, notification card with
      icon badge + On/Off status chip + shortcut, heading icons on data and
      about cards, 52dp Replay introduction button (renamed from "Show the
      introduction again").
    - `strings.xml`: added `call_route_chip_likely`, `call_route_chip_confirmed`,
      `settings_notifications_chip_on/off`; split the long onboarding
      trade-off and settings About sentences; renamed the reset button label.
    - Better Design `check-comprehension` (phone surface) was run on the main
      screen, three onboarding steps and Settings. Fixed: unexplained "TWS"
      header, a 26-word trade-off sentence and a 34-word About sentence, and
      the long reset-button label. Remaining serious findings are the
      phone-surface ~40-word budget on every screen (main 133 words,
      onboarding step 1 86, step 3 94, Settings 135); those words are the
      mandated honest disclosures (trade-offs, microphone/data statement,
      confirmed-vs-inferred route hints), so they were kept rather than cut to
      satisfy the heuristic. `inspect-spacing` with nativeStates and
      `get-jig-guide` were not run because there is no build or device dump
      here. 21st `check` on the `PrimaryActionButton` snippet returned zero
      findings (snippet only, not a full Compose review).

    - The owner's compiler run reported one deprecation warning:
      `CallModeScreen.kt:521 'Icons.Rounded.VolumeUp' is deprecated. Use the
      AutoMirrored version`. Fixed by switching to
      `Icons.AutoMirrored.Rounded.VolumeUp` (and its import). No other icon in
      `app/src` is a deprecated non-mirrored variant. Not re-built here.

28. **2026-12-19 — Notification permission now requested when the app opens.**
    Owner request: "when opening the app it should ask for notification
    permission". Previously `POST_NOTIFICATIONS` was offered only on the first
    Start tap, after microphone permission. Now `LagFixApp` owns a
    permission launcher and a `LaunchedEffect(onboardingComplete)`: once the
    onboarding flag has loaded (`null` → `false`/`true`), on API 33+ it
    launches the system `POST_NOTIFICATIONS` request if permission is not
    granted and `LagFixViewModel.notificationsRequested` is false, marking the
    flag first so it is asked at most once per process (configuration changes
    keep the ViewModel; process restart resets it, matching the documented
    once-per-process rule). The prompt also appears over the intro on first
    install rather than waiting for onboarding to finish. The launcher
    callback is a no-op: granting/denying never starts call mode. `CallModeScreen`
    no longer has a notification launcher or any notification request in
    `beginStart` / microphone result; Start only asks for `RECORD_AUDIO` and
    then calls `startCallMode()`. `hasNotificationAccess` still refreshes on
    resume for the Active warning banner and on entering Settings. ViewModel,
    controller, service and `AppPermissions` logic unchanged. Docs updated in
    `Architecture.md`, `PRD.md`, `Design.md`, `Phases.md`; no new strings or
    dependencies. Not compiled or run on device here; owner must rebuild and
    verify the prompt appears on open and Start no longer asks for
    notifications.

29. **2026-12-19 — Stereo loss while call mode is active is confirmed as the
    expected call-link trade-off.** Owner reported "I'm losing stereo" after
    a successful on-device run and clarified it happens only while call mode
    is on. This is inherent: the earbuds' HFP/SCO call link is mono, while
    normal media playback uses stereo A2DP with higher latency. Public Android
    APIs expose no low-latency stereo route, codec choice or firmware control,
    so the app cannot offer stereo and the lower call-link latency at the same
    time. Teardown was reviewed and already releases the capture, calls
    `clearCommunicationDevice()` (or stops legacy SCO) and restores
    `MODE_NORMAL`, so stereo returns after Stop. No code change was made for
    this report; the existing trade-off copy already says sound becomes mono
    call quality. Recommendation recorded: use call mode for games/calls where
    timing matters and leave it off for music/video where stereo matters. Any
    future "stereo mode" would simply be call mode off and must not be
    presented as low latency.

30. **2026-12-19 — Product renamed to "Low latency mode" and notification
    refreshed.** Owner request: "make the notification more premium and change
    the call mode name to low latency mode". All user-facing English in
    `strings.xml` now says "Low latency mode" (sentence case) instead of
    "Call mode", including onboarding, main hero/actions, warnings, Settings
    and notification channel/title; call-link route labels and technical
    "call link"/"call connection" wording are unchanged. Internal identifiers
    (`CallMode*`, `callmode`, `CHANNEL_ID = "call_mode"`, `call_*` string keys
    and `ic_call_mode`) were deliberately kept to avoid a risky rename of
    state/controller/service symbols and to preserve the existing
    notification channel. Notification in `CallModeService` now:
    - has title "Low latency mode", starting text "Connecting to earbuds'
      call link…" and active text "Earbuds' call link active · Mono audio",
      with `BigTextStyle` expanded copy for both phases;
    - re-creates the existing `call_mode` channel each service start so an
      already-installed app gets the new "Low latency mode" channel
      name/description while keeping user channel settings;
    - refreshes after the endpoint is confirmed via a main-thread
      `updateNotification(active = true)`, skipped when a stop is already
      requested, the session is inactive, or notification permission is
      missing;
    - uses `ds_primary` as the notification colour, hides the timestamp,
      is silent, local-only, public-visibility, ongoing, alert-once, with the
      existing low-importance channel and `FOREGROUND_SERVICE_IMMEDIATE`;
    - has a new `res/drawable/ic_notification_stop.xml` stop-square action
      icon instead of reusing the headphones small icon.
    Docs `Architecture.md`, `PRD.md`, `Design.md`, `Rules.md` and `Phases.md`
    use the product name "Low latency mode" with an internal-name note in
    `Architecture.md`. `Phases.md` records the pass. Not compiled or run on
    device here; owner must rebuild and check notification layout in light and
    dark mode (including expanded view), the Starting → Active text update,
    the Stop action, and that every screen/notification says "Low latency
    mode".

31. **2026-12-19 — Quick Settings tile added for low latency mode.** Owner
    request: "add an quick tile". Implementation:
    - `callmode/CallModeTile.kt` holds pure mapping: `TileVisualState`
      (OFF, MIC_NEEDED, STARTING, ACTIVE, STOPPING and the five typed failure
      labels), `tileVisualStateFor(state, hasMicrophoneAccess)` and
      `tileTapActionFor(state)`. Only Starting and Active set `isActive` and
      map to a direct Stop tap; Stopping ignores taps; Idle and Failed open
      the app.
    - `callmode/CallModeTileService.kt` extends `TileService`. While listening
      it collects `CallModeController.state` and refreshes label
      "Low latency mode" (16 chars), the white-on-alpha
      `ic_tile_low_latency` bolt icon (changed from the headphones
      `ic_call_mode` icon by follow-up decision 32), system active/inactive
      state, subtitle (API 29+), state description (API 30+) and a combined
      content description below API 30. It has no custom colours; the system
      Quick Settings container styles the tile.
    - Tap behavior: Starting/Active calls `controller.requestStop()` directly
      because the service is already running; Stopping ignores; Idle/Failed
      opens `MainActivity` through `startActivityAndCollapse` (the
      `PendingIntent` overload on API 34+, the deprecated `Intent` overload
      below 34) with `EXTRA_TILE_START` and an auto-minimize hint. It never
      calls `requestStart()` from the tile because a background microphone
      foreground-service start is not exempt on Android 14+. The tile shows
      the microphone-missing and failure subtitles honestly and never claims
      Active without the shared controller confirming it.
    - `MainActivity` converts the tile intent extra into a one-shot
      `TileStartRequest` `StateFlow`: extras are consumed after reading,
      pending requests and the request counter survive recreation, and the
      extra is not replayed. If Settings was open, a tile start returns to the
      main screen.
    - `LagFixViewModel` adds `NotificationPromptState` (PENDING/SHOWING/DONE);
      `LagFixApp` records when the open-time notification prompt launches and
      settles it when the launcher returns or no prompt is needed. If the
      activity is recreated while the prompt is in flight, it stays SHOWING
      until the re-registered launcher delivers its result so a waiting tile
      start cannot open two permission dialogs.
    - `CallModeScreen` consumes the tile request once the notification prompt
      is DONE: it requests `RECORD_AUDIO` if missing via the existing launcher
      and otherwise starts through the existing controller path. If the app
      was not already the visible foreground UI and the session reaches
      Active, the activity calls `moveTaskToBack(true)` to return to the
      previous app; failures and denial keep the app open with the real
      reason, and leaving the screen clears the pending auto-return.
    - Manifest declares `CallModeTileService` `exported="true"` with
      `android.permission.BIND_QUICK_SETTINGS_TILE`, label/icon, action
      `android.service.quicksettings.action.QS_TILE` and `TOGGLEABLE_TILE`
      meta-data. No new permission, dependency, storage or automation was
      added. 11 tile strings were added (89 strings total, no duplicates or
      unused refs); onboarding/usage Stop steps now mention the tile.
    - Added `CallModeTileTest` (5 JVM tests: permission-dependent idle label,
      all failure labels regardless of permission, tap action for every state,
      active flag only for Starting/Active, seeded random 200×20 state-machine
      walk asserting active/action consistency). 33 tests across 5 classes.
    - Docs updated: `Architecture.md`, `PRD.md`, `Design.md`, `Rules.md`,
      `Phases.md`, `Memory.md`, `.verification/LEDGER.md`. Not compiled,
      unit-tested or run on a device here; owner must rebuild and add the tile
      from Quick Settings to verify label, icon, subtitles, Stop and
      start/return flows.

32. **2026-12-19 — Quick Settings tile uses its own bolt icon.** Owner
    request: "use different icon then call". The tile previously reused
    `ic_call_mode` (the headphones glyph also used by the notification), which
    read as a call/audio-device shortcut. Added
    `res/drawable/ic_tile_low_latency.xml`, a 24dp white-on-alpha bolt vector
    indicating speed/low latency, and pointed both the manifest
    `android:icon` and `CallModeTileService`'s `Icon.createWithResource` at
    it. `ic_call_mode` remains only the notification small icon, and
    `ic_notification_stop` remains the Stop action icon. No code logic,
    strings or permissions changed. Updated
    `Architecture.md`, `Design.md`, `Memory.md`, `.verification/LEDGER.md`.
    Not compiled or viewed on device here; owner must rebuild and confirm the
    bolt renders and tints correctly in Quick Settings.

## Verification

### Run on 2026-12-19 (Quick Settings tile, static checks only)

| Check | Result |
|-------|--------|
| Python XML parse of all `app/src/**/*.xml` files (14 files) | Passed, zero errors. |
| Manifest check | Passed: `.callmode.CallModeTileService` is exported with `BIND_QUICK_SETTINGS_TILE`, label `@string/tile_label`, icon `@drawable/ic_tile_low_latency`, action `QS_TILE`, `TOGGLEABLE_TILE=true`; foreground service remains exported=false, type microphone; exactly the same 5 permissions, no `INTERNET`. |
| Strings | Passed: 89 strings, zero duplicates, zero missing `R.string` refs, zero unused (manifest-only `app_name` excepted), no "call mode" text. Tile label is 16 characters. |
| Drawables | Passed: all drawable refs resolve; `ic_call_mode`, `ic_tile_low_latency` and `ic_notification_stop` are all referenced; no missing or unused drawables. |
| Imports / package paths / delimiters | Passed across 26 main + 5 test Kotlin files: no unused imports, no unresolved internal imports, no package mismatch, balanced delimiters. |
| Tile source checks | Passed: API 29 subtitle, API 30 state description and API 34 `PendingIntent` collapse are version-gated; deprecated `Intent` collapse only below 34; direct Stop calls `controller.requestStop()`; no `requestStart` in tile service; `tile.updateTile()` called; shared state collected while listening. |
| Tests written | 33 JVM `@Test` methods across 5 classes including new `CallModeTileTest` (5 tests with seeded random state-machine walk). Not executed here. |
| Not run | No Gradle build/compile/lint/typecheck, no JUnit execution, no device or rendered-system-tile check. Tile behavior and all tile tests remain **NOT VERIFIED** until the owner builds and tests on device. |

### Run on 2026-12-19 (call-mode pivot, static checks only)

| Check | Result |
|-------|--------|
| Python XML parse of every `app/src/**/*.xml` file (13 files) | Passed, zero errors. |
| `R.string` references against `res/values/strings.xml` | Passed: zero missing, zero duplicate names; only `app_name` is unused by code and is used by the manifest. |
| `R.drawable` references | Passed: only `ic_call_mode.xml` referenced, file present. |
| Manifest review (`AndroidManifest.xml`) | Passed: no `INTERNET`; declares `MODIFY_AUDIO_SETTINGS`, `RECORD_AUDIO`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`, `POST_NOTIFICATIONS`; declares `.callmode.CallModeService` with `foregroundServiceType="microphone"` and `exported="false"`. |
| Internal imports, package paths, unused imports and raw brace/paren balance across all Kotlin files | Passed: every internal import resolves to a declared source symbol or `R`; no package/path mismatch; no unused import; balanced delimiters. |
| Old-product residue scan in `app/src` | Passed: no measurement, optimization, diagnostics, device-profile, recommendation, history, serialization or old-screen symbols or files remain. |
| `gradle/libs.versions.toml` parse and dependency cleanup | Passed: TOML valid; `kotlinx-serialization` plugin/artifact and unused `kotlinx-coroutines-test` removed; remaining versions pinned and unchanged. |
| Platform API checks against Android documentation / androidx `ServiceCompat.java` | Passed: communication-device methods exist from API 31 and require the device to be offered; `MODE_IN_COMMUNICATION` gives routing priority; legacy SCO methods available before 31; `ServiceCompat.startForeground/stopForeground` signatures confirmed. |
| Self-review hardening after the first draft | Fixed: state machine accepts start/stop only when valid and returns whether accepted; controller only sends service intents for accepted changes; failure is published only after `finally` cleanup so a retry cannot race teardown, and a failure during `Stopping` replaces it; stale start intents are ignored; stop with no active session finalizes pending state; handler always publishes final state via `NonCancellable`; unrestricted notification permission prompt stored per ViewModel rather than screen-local saveable state; microphone denial now links to app settings; Active/notification copy no longer overclaims that all media moved. |

### Run on 2026-12-19 (UI improvement pass, static and MCP checks only)

| Check | Result |
|-------|--------|
| Python XML parse of every `app/src/**/*.xml` file (13 files) | Passed, zero errors. |
| `R.string` references against `res/values/strings.xml` | Passed: 75 strings, zero duplicates, zero missing refs, zero unused except manifest-only `app_name`; the four new UI strings are referenced. |
| Internal imports, package paths, unused imports and raw brace/paren balance in all 28 Kotlin files | Passed for the changed UI files after removing one unused `size` import; no unresolved internal imports; balanced delimiters. |
| Static UI checks | Passed: no `Modifier.scale()`/`Modifier.alpha()`, no hardcoded `Color(0x…)` in the four changed UI files; all 32 referenced rounded icons are imported; every screen root paints the background token; icon-only buttons have content descriptions. |
| Contrast of new colour pairings (Derived from sRGB tokens) | Passed AA body text (4.5:1) for every pairing used: onSurface on successContainer 13.63:1 light / 10.72:1 dark; dangerText on dangerContainer 5.00:1 / 5.07:1; warningText on warningContainer 4.97:1 / 7.32:1; onPrimary on primary 4.84:1 / 7.87:1; onPrimary on error 6.37:1 / 6.32:1; onPrimaryContainer on primaryContainer 13.24:1 / 11.28:1; onSurfaceVariant on surfaceVariant 4.69:1 / 5.30:1; muted #64686E on surface 5.14:1 and on background 5.36:1. |
| Better Design `check-comprehension` (`surface: "phone"`, 5 screens) | Verdict `revise` on all; fixed the 3 serious copy issues that could be fixed without dropping disclosures (unexplained "TWS" header, 26-word trade-off sentence, 34-word About sentence) and the minor long reset-button label. Remaining serious: word budget (~40 words) on main 133, onboarding 86/37/94, settings 135; these are the mandated honest disclosures and were intentionally kept. |
| 21st `check` | Ran on the `PrimaryActionButton` snippet only: 0 errors, 0 warnings, 0 suggestions. Not a full-app review. |
| Better Design `inspect-spacing` with `nativeStates`, `get-jig-guide` | Not run: requires a built APK and `uiautomator dump` / rendered captures, unavailable here. |

### Run on 2026-12-19 (notification permission on app open, static checks only)

| Check | Result |
|-------|--------|
| Python XML parse of all 13 XML files | Passed, zero errors. |
| Strings / imports / delimiters across 28 Kotlin files | Passed: 75 strings unchanged, no missing/duplicate/unused refs; no unused imports; balanced delimiters; package paths match. |
| Source trace of permission flow | `LagFixApp` has the only notification launcher and `LaunchedEffect(onboardingComplete)`; it guards on `onboardingComplete != null`, `notificationIsRuntimePermission`, `!hasNotificationAccess`, `!notificationsRequested`, marks requested, then launches. `CallModeScreen` has zero `notificationLauncher` references; `beginStart` launches only the microphone request or calls `startCallMode()`; microphone callback starts call mode only on grant. |
| Not run | No build/compile/tests/device. Prompt on open, denial path, and Start no longer prompting are unverified until the owner rebuilds and tests on Android 13+. |

### Run on 2026-12-19 (Low latency mode rename + notification refresh, static checks only)

| Check | Result |
|-------|--------|
| Python XML parse of all `app/src/**/*.xml` files (14 files) | Passed, zero errors; new `ic_notification_stop.xml` parses. |
| `R.string` references | Passed: 78 strings, zero duplicates, zero missing refs, zero unused except manifest-only `app_name`; no user-facing string contains "call mode" or "call-mode". |
| `R.drawable` references | Passed: new `ic_notification_stop` referenced by `CallModeService`; no missing or unused drawables. |
| Imports / package paths / delimiters across 28 Kotlin files | Passed, no issues. |
| Final static re-scan after channel-update edit | XML 14 files parse; 78 strings valid; drawables all used/referenced; imports/balance clean. |
| Notification source review | `buildNotification(active = false)` posts on foreground promotion; `buildNotification(active = true)` is posted via `updateNotification` only after endpoint confirmation; guard checks `sessionActive`, `stopRequested`, and `hasNotificationAccess`. New icon, `ds_primary` accent, `BigTextStyle`, silent/local-only/public visibility, no timestamp, stop action present. Channel is recreated each service start so existing installs pick up the new "Low latency mode" channel name/description. |
| Better Design `check-comprehension` on main screen with new name | `revise` as expected: 141 words vs ~40-word phone heuristic, "Start low latency mode" over 2-word button heuristic, and jargon "latency". These are mandated copy/product-name constraints; not cut. |
| Not run | No Gradle build/compile, unit tests, rendered notification/screenshot review, or device run. Notification layout, Starting→Active refresh, accent/icon rendering and Stop action remain NOT VERIFIED until the owner rebuilds. |

### Not run here

- **No Gradle build, compile, lint, type check or unit test run.** There is no
  JDK and no Android SDK in this environment. The owner must run
  `./gradlew :app:assembleDebug` and `./gradlew :app:testDebugUnitTest` in
  Android Code Studio. The last owner-built APK (2026-12-19 16:40) predates
  the tab fix, the entire call-mode pivot and this UI improvement pass.
- **No on-device test.** Real routing (whether game/video audio moves to the
  call link), OEM refusals, notification behaviour, auto-stop on disconnect,
  and the legacy Android 8–11 SCO path are unverified until tested on the
  owner's phone.
- **No rendered UI/screenshot review or native spacing measurement.** The
  interface was reviewed against the design system and MCP guidance by
  reading source and derived contrast only; `Crossfade`/`animateColorAsState`
  and the new icons have not been compiled or seen running.

## Status

The product is now low latency mode only. Implemented: pure low-latency mode
state machine, communication endpoint selector and route status (with JVM unit
tests written), foreground service (`microphone` type) with persistent Stop
notification, API 31+ `setCommunicationDevice` routing with read-back
confirmation, legacy Bluetooth SCO fallback for API 26–30,
`VOICE_COMMUNICATION` capture whose samples are discarded and released in
`finally`, auto-stop on earbud disconnect via `AudioDeviceCallback`,
microphone and optional notification permission flow, rewritten onboarding,
low-latency mode main screen, minimal Settings, Quick Settings tile with
direct Stop and start/retry through the app, manifest and icons. All old
diagnostics/measurement/recommendation/history code, assets, tests,
dependencies and docs were removed.

Nothing in this pivot or the tile addition has been compiled, unit-tested or
run on a device yet: this environment still has no JDK and no Android SDK.
Only static checks, derived contrast calculations and MCP copy/code checks
were run (see Verification). The last owner-built APK (2026-12-19 16:40)
predates the tab fix, the entire call-mode pivot, the UI improvement pass and
the Quick Settings tile.

## Next steps

1. In Android Code Studio, let Gradle sync after the manifest/dependency
   changes and run `./gradlew :app:assembleDebug`. Fix any compiler errors the
   owner reports. LogWire workaround in `settings.gradle.kts` is unchanged.
2. Run `./gradlew :app:testDebugUnitTest` (unit tests: low-latency mode
   state machine, communication endpoint selector, route status, route
   selector, tile state/action mapping).
3. On the phone with earbuds connected: open the app on Android 13+. Expected
   immediately: the notification permission prompt (once per app process;
   also shown over onboarding on first run). Finish onboarding if shown, then
   tap Start call mode. Expected: RECORD_AUDIO prompt only (no notification
   prompt here), ongoing notification with Stop, state becomes Active with the
   earbuds endpoint name only if Android confirms the route; otherwise a
   specific failure reason is shown.
4. While Active, open a game or video and check whether audio actually moved
   to the call link (sound becomes mono call quality, microphone indicator
   appears, delay drops). If the phone refuses or keeps media on A2DP, note it
   as a device limitation; the app will show the real state from Android.
5. Tap Stop in the app and again from the notification Stop action: audio
   should return to normal media quality and the notification should vanish.
6. While Active, turn the earbuds off / disconnect: call mode should stop by
   itself and the UI should show "Earbuds disconnected, so call mode stopped."
7. Deny microphone permission: screen should stay usable with the inline
   explanation, an "Open app settings" shortcut, and no service/notification.
   Granting microphone access in settings and returning should clear the
   denial notice. Deny notifications on Android 13+ at the open prompt: call
   mode should still start and show the warning card with the settings
   shortcut; the prompt should not reappear later in the same process. Start
   should never ask for notification permission again.
8. While on the main screen, check the UI improvement pass in both light and
   dark mode: hero icon badge and tinted Active/Failed cards, 24sp hero title
   wrapping on a narrow screen, Stop button error fill, press-scale feedback
   (and no animation with system animation scale set to 0), route "Likely" /
   "Confirmed" chips, onboarding progress bar and step crossfade, and system
   Back on onboarding steps 2–3. With TalkBack on, confirm state changes are
   announced (polite live region) and section headings are navigable. Check
   the notification card On/Off chip in Settings. Check the new "Low latency
   mode" naming on every screen, and check the refreshed notification in both
   light and dark mode: compact "Connecting…" then active "Earbuds' call link
   active · Mono audio", expanded big text, accent colour, stop-square action
   icon, no timestamp, and Stop working from the notification. Capture
   `uiautomator dump` if a native spacing measurement is wanted.
9. Quick Settings tile: edit the Quick Settings panel and add "Low latency
   mode". With microphone access granted, the tile should show "Off" and be
   inactive; tap it and expect the app to come forward, start, and return to
   the previous app once Active. While Active, open Quick Settings again: the
   tile should be highlighted with "Active"; tap it and expect the session to
   stop and the tile to go inactive. While Starting, tap should stop too; while
   Stopping, taps should do nothing. Remove microphone permission and check the
   tile shows "Mic access needed"; tap should open the app into the permission
   flow. Check a failure state (for example no earbuds connected) shows its
   subtitle and tapping opens the app to retry. Verify the tile label/icon on
   Android 8–10 (no subtitle) and 11+ (subtitle), and that a tile start while
   Settings was open returns to the main screen. Note lock-screen behavior if
   tested.
10. Record all results (pass/fail, device model, Android version) in
    `Memory.md` and `.verification/LEDGER.md`.

## 2026-12-20 — Main-screen layout modernization, shorter labels, and cleanup

- **Bug fixes already applied in source:** `CallModeService.kt` (`delay()`
  instead of `Thread.sleep()`, `legacyScoRequested` moved after
  `startBluetoothSco()`, `stopRequested` guard before registering device
  callback, legacy SCO availability check relaxed to `scoPresent`),
  `CallModeScreen.kt` (tile-start `LaunchedEffect` keyed on `state` and waits
  during `Stopping`), and `Theme.kt` (`remember(context)` around
  `readMotionScale()`).
- **Adaptive launcher icon updated:** `ic_launcher_background.xml`,
  `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml` (added), and both
  `mipmap-anydpi-v26/ic_launcher*.xml` files wired with `<monochrome>`.
- **Comprehension-pass copy update:** `res/values/strings.xml` tightened the
  main screen labels (`Off`, `On`, `Start mode`, `Stop mode`, `Likely route.`,
  `Confirmed when on.`, `Mono audio and mic indicator while on.`). Full
  explanations remain in Onboarding and Settings.
- **Main screen layout (`CallModeScreen.kt`):** Moved `CallModeAction` below
  `RouteSection` for thumb reach, replaced the two static guidance
  `SectionCard` blocks with one compact `InfoBanner`, and removed the unused
  `NumberedStep` import.
- **Docs updated:** `project_docs/Design.md` and `project_docs/Memory.md`.
- **Verification:** Not compiled, unit-tested, or rendered on a device here
  (no JDK/Android SDK or emulator). Owner must run
  `./gradlew :app:assembleDebug` and `./gradlew :app:testDebugUnitTest` and
  inspect the updated layout, icon, and strings on device.
