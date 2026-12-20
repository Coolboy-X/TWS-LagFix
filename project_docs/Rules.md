# TWS LagFix — Engineering Rules

## Engineering rules

1. Public Android APIs only. A feature that needs a privileged permission is
   described to the user, never worked around.
2. Never show "Active" unless Android confirmed the communication route and
   the capture is running. A refusal or failure is shown with its real reason.
3. Every platform state read for display is labelled honestly: the
   communication device is confirmed from API 31; the media route is only the
   most likely route and says so.
4. Low latency mode is manual. No automatic activation, no background start, no
   foreground-app detection.
5. Platform work runs off the main thread. `AudioRecord`, the communication
   device and audio mode are released in a `finally` block on every path.
6. Bluetooth and audio signals are event driven (`AudioDeviceCallback`). The
   only waits are bounded confirmation waits during start (polling platform
   state for at most 1.2–2 seconds) and never continuous polling.
7. Pure logic (state machine, endpoint selection, route status) lives in
   classes with no Android dependency so it can be tested on a plain JVM.
8. Only one process-wide owner of low-latency mode state; the UI never invents state
   transitions and reads the shared `StateFlow`. Service intents are sent only
   for state transitions the machine accepted, stale start intents are
   ignored, and a failure is published only after resources are released.
9. The Quick Settings tile reads the same shared state and never starts the
   microphone foreground service directly from a tile tap. A tap may stop a
   Starting/Active session directly or open the visible app to start or retry;
   the tile service requires `BIND_QUICK_SETTINGS_TILE` and adds no permission.

## Security and privacy rules

- Never declare the `INTERNET` permission.
- Never write, store, log or transmit microphone samples. Samples read by
  low latency mode are discarded immediately.
- `RECORD_AUDIO` is requested only when the user taps Start; the foreground
  service checks it again before starting.
- `POST_NOTIFICATIONS` on Android 13+ is optional; declining it never blocks
  low latency mode and the UI states the consequence.
- Never log device names, audio data or permission state together with
  identifiers.
- Treat a refused permission or refused route as a supported state with
  guidance, not a crash.
- Persist only the onboarding-complete flag. No history, baseline or audio
  data is stored.

## Language and style rules

- Kotlin, official style, four space indent, no wildcard imports.
- User-facing strings live in `res/values/strings.xml`; code must not build
  user-facing sentences beyond name and transport composition.
- No emoji in the interface. Material icons only, never mixed icon sources.
- Sentence case labels. No spaced capitals.
- Copy must state the trade-offs: mono call quality, microphone indicator,
  and phone-dependent routing.

## Testing rules

- Pure logic is covered by JVM unit tests that need no device
  (`CallModeStateMachineTest`, `CommunicationEndpointSelectorTest`,
  `RouteStatusTest`, `AudioRouteSelectorTest`, `CallModeTileTest`).
- Tests are never weakened, skipped or edited to make them pass.
- An Android build or test run is executed by the project owner, because the
  development environment has no JDK and no Android SDK.
- On-device behaviour (routing, notification visibility, disconnect) is
  recorded by the owner in `Memory.md`; until then it is unverified.

## Change Completion Gate

Before any change is handed over:

1. Implement the approved change.
2. Update every affected document in `project_docs/`, including `Memory.md`.
3. Review the diff for consistency between the code and the documents.
4. Run only the verification the owner authorised.
5. Record the real result of that verification in `Memory.md` and
   `.verification/LEDGER.md`, including anything that was not run.
