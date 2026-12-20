# TWS LagFix — Design

## Visual system

The interface uses the shared design system in `~/design_system/`. The colour
palette is that system's OKLCH set converted to sRGB and checked for WCAG 2.2
AA contrast (mapping documented in `Memory.md`; unchanged from the earlier
builds).

| Token | Light | Dark |
|-------|-------|------|
| background | `#F9FAFB` | `#090909` |
| surface | `#F4F5F7` | `#121212` |
| surface raised | `#E9EBEE` | `#1F1F1F` |
| foreground | `#181B1F` | `#DEDEDE` |
| muted | `#64686E` | `#929292` |
| primary | `#296CD8` | `#6FA4FC` |
| success text | `#137738` | `#60BB83` |
| warn text | `#8A5600` | `#F7B83D` |
| danger text | `#B02A2D` | `#EA6A64` |

Spacing uses the 4/8/12/16/20/24/32/40/48/64 grid, radii 4/8/14/22/30, and
weights 400/500/600. Type: Plus Jakarta Sans (headings), DM Sans (body),
JetBrains Mono (reserved in theme). Light muted text was corrected from
`#6E7278` to `#64686E`: the old value measured 4.43:1 on the card surface and
4.05:1 on the raised surface, while `#64686E` measures 5.14:1 and 4.69:1.
Every screen root paints `MaterialTheme.colorScheme.background` explicitly,
and cards use a 1dp `outline` border with `LocalHairlineColor` dividers.

## Screens

| Screen | Purpose | Primary action |
|--------|---------|----------------|
| Onboarding (3 steps) | What low latency mode does and its trade-off, connect earbuds, how to use it; step count, segmented progress, icon-led card and crossfaded steps | Continue / Done (Back outlined) |
| Low latency mode (main) | Status hero with Start/Stop; route card; trade-offs; usage steps | Start / Stop low latency mode |
| Settings (overlay) | Notification status chip + shortcut, data statement, about low latency mode, replay intro | Open notification settings / Replay introduction |
| Quick Settings tile (system) | Narrow label "Low latency mode" with the headphones icon, state subtitle and active tint; tap stops a session or opens the app to start/retry | Stop directly / Open app to start |

## Low latency mode screen layout

The main screen is a single scroll column ordered by user need:

1. **Status hero card** — a 48dp circular icon badge (or spinner while
   Starting/Stopping) beside a 24sp state title and optional endpoint name,
   followed by the state body. Idle sits on `surface` with a primary-container
   badge; Active tints the hero with `successContainer` + soft success border
   and keeps all text on `onSurface` (13.63:1 light, 10.72:1 dark — safer than
   successText on successContainer at 4.45:1); Failed uses `dangerContainer`,
   a surface badge with danger icon, and danger text (5.00:1 light, 5.07:1
   dark). The card is a polite live region; container and border colours
   animate over 220ms and states crossfade, snapping when the system animation
   scale is zero.
2. **Inline banners** — microphone-denied `ErrorState` with an "Open app
   settings" shortcut and the notification-off warning banner
   (`warningContainer` + `warningText`, 4.97:1 light / 7.32:1 dark) with its
   settings shortcut.
3. **Audio route card** — icon-led rows for Earbuds, Media output and Call
   link, separated by hairlines. Media output carries a "Likely" chip
   (primaryContainer) because Android does not confirm the media device; Call
   link carries a "Confirmed" chip with a check icon only when Android reads
   back a Bluetooth communication device. Chips always carry text.
4. **One filled action button** — 56dp tall, 14dp radius, 20dp icon (Play,
   Close, Stop), placed below the route card for thumb reach. Press feedback
   scales to 0.96 via `graphicsLayer` using the press/press-release springs
   (snaps with reduced motion). Start uses primary; Stop while Active uses
   error fill.
5. **Compact trade-off banner** — a single `InfoBanner` carrying the concise
   mono/mic-indicator notice (`Mono audio and mic indicator while on.`). Full
   trade-off explanations and 3-step usage instructions stay in Onboarding and
   Settings.

## Low latency mode screen states

| State | Hero | Main button |
|-------|------|-------------|
| Idle | Primary-container badge + "Low latency mode is off" + guidance; info banner if earbuds disconnected last time | Start low latency mode |
| Starting | Spinner badge + "Starting low latency mode…" | Cancel |
| Active | Success-tinted hero, surface badge with success check, "Low latency mode is on", endpoint name, body instructions; warning banner if notification permission missing | Stop low latency mode (error fill) |
| Stopping | Spinner badge + "Stopping…" | Disabled, "Stopping…" |
| Failed | Danger-tinted hero, surface badge with error icon + real failure reason | Start low latency mode (retry) |
| Mic denied | Inline danger card explaining why the mic is needed, with an "Open app settings" shortcut when resolvable; cleared on resume once access is granted | Start low latency mode (re-requests) |

## Onboarding and Settings

- Onboarding header shows "Step X of 3" and three 4dp progress segments filled
  up to the current step. Each step is one card with a 48dp primary-container
  icon badge, a 24sp title, body text, and step-specific content: the
  trade-off in a warning-tinted banner, an "Open settings" button for
  Bluetooth, or three numbered steps plus the auto-stop note. Steps crossfade
  over 220ms (snap with reduced motion). System Back returns to the previous
  step. Bottom actions are a 56dp outlined Back and filled Continue/Done.
- Settings uses the same background-matched top bar, a notifications card
  with icon badge, heading and On/Off status chip (On: successContainer +
  onSurface + check icon; Off: warningContainer + warningText), the
  notification-settings shortcut when needed, Your data and About cards with
  heading icons, and a 52dp outlined "Replay introduction" button.
- The onboarding trade-off and settings About copy were split into shorter
  sentences after a Better Design comprehension pass.

## Component and craft rules applied

- Status is always carried by text and an icon, never colour alone. Tinted
  pills and heroes pair colour with a label and icon.
- Section headings and onboarding titles use `semantics { heading() }`; the
  status hero uses `liveRegion = LiveRegionMode.Polite` for state changes.
- Touch targets are at least 48dp for buttons, shortcuts and the top-bar icon
  buttons; the main action and onboarding buttons are 56dp tall.
- Motion is limited to transform/opacity and colour crossfades (220ms colour
  and opacity, 900/1500 press spring inside `graphicsLayer`), and every path
  snaps when the system animation scale is zero. No layout properties are
  animated.
- Round icons are tonal badges (`IconBadge`); route rows pair a muted label
  with a louder value and optional hint/pill (`RouteRow`).
- No emoji, sentence-case labels, Material rounded icons only.
- Error copy tells the user what happened and what to try next.
- The notification permission is requested once per process when the app
  opens on Android 13+ (`LagFixApp`), not on Start. If it is declined, the
  Active state shows a warning banner and a shortcut to notification settings
  instead of blocking low latency mode.

## Notification

The ongoing low-latency-mode notification uses the native system container
with a compact, honest status:

- Channel name "Low latency mode"; importance low, no sound or vibration.
- Title "Low latency mode". Collapsed text is "Connecting to earbuds' call
  link…" while Starting and "Earbuds' call link active · Mono audio" once
  confirmed. Expanded `BigTextStyle` copy explains that the microphone
  capture keeps the link open, audio is mono, and Stop is available.
- Accent colour `ds_primary` (resolves per light/dark), no timestamp,
  silent, local-only, public visibility, category service, ongoing and
  alert-once.
- One Stop action with a dedicated stop-square icon; tapping the body opens
  the app.
- The service refreshes the notification after Android confirms the endpoint;
  it skips the refresh if a stop is already underway or notifications are not
  permitted, and removes it on teardown as before.

All of the above is a source-level design record. The Compose UI has not been
compiled, rendered, screenshot-reviewed or measured with a UI Automator dump
in this environment; those checks remain NOT VERIFIED.

## Quick Settings tile

The tile lives inside the system Quick Settings container, so it uses system
layout, tinting and typography rather than custom Compose styling. The
service contributes only:

- Label **Low latency mode** (16 characters, within the 18-character tile
  label limit) and the white-on-alpha `ic_tile_low_latency` bolt glyph, which
  the system tints. It is deliberately different from the headphones
  `ic_call_mode` notification icon, so the tile reads as speed/low latency
  rather than a call.
- Tile state **Active** while Starting or Active and **Inactive** for every
  other state, so the system highlights only a live session.
- Subtitle (API 29+) and state description (API 30+) mapped honestly from the
  shared controller state and microphone permission:

| State | Subtitle | Tap |
|-------|----------|-----|
| Idle, microphone granted | Off | Open the app to start |
| Idle, microphone missing | Mic access needed | Open the app to request access |
| Starting | Starting… | Stop directly |
| Active | Active | Stop directly |
| Stopping | Stopping… | Ignored |
| Failed(NO_EARBUDS) | No earbuds | Open the app to retry |
| Failed(ROUTING_REFUSED) | Route refused | Open the app to retry |
| Failed(MIC_PERMISSION) | Mic access needed | Open the app to request access |
| Failed(MIC_UNAVAILABLE) | Mic unavailable | Open the app to retry |
| Failed(SERVICE_UNAVAILABLE) | Unavailable | Open the app to retry |

- On API 26–29 the accessibility content description combines label and
  subtitle ("Low latency mode, Active"); on API 30+ the label is the content
  description and the subtitle is the state description.
- Starting from the tile is deliberately indirect: tapping Off or a failed
  state collapses Quick Settings and opens `MainActivity` (through the
  `PendingIntent` overload on API 34+). The app waits for the open-time
  notification prompt, requests microphone permission if needed, and starts
  from the visible activity. If the app was not visible and the session
  reaches Active it moves back to the previous app; failures stay on screen.
  The tile itself only ever stops an existing session.

The tile has not been rendered or exercised on a device here; system-tile
appearance, subtitles, tap behavior and lock-screen behavior remain
NOT VERIFIED.

## Security and privacy summary

- No `INTERNET` permission.
- Microphone is opened only after the user taps Start and only while the
  foreground service runs; it is released in a `finally` block.
- Samples are discarded; nothing is recorded, written to disk, logged or sent.
- Notification permission is optional; its denial does not block low latency mode.
- The Quick Settings tile service is protected by
  `BIND_QUICK_SETTINGS_TILE`; it adds no permission and cannot start the
  microphone service from the background.

## Locked tradeoffs

1. **Manual Start/Stop, no automation.** The user decides when the call link
   is wanted; there is no Usage Access or foreground-app detection.
2. **Call-quality audio is the price.** Moving to the call link means mono
   call quality and a microphone indicator while active; the UI says so before
   and while low latency mode is used.
3. **"Active" requires platform confirmation.** If Android does not confirm
   the communication device (or publish a SCO route on Android 8–11), the
   screen shows a failure reason instead of claiming success.
4. **Phone-dependent media routing is admitted.** Some devices may keep game
   or video audio on the media route even while the call link is selected;
   this cannot be forced by an ordinary app and is listed as an on-device
   check.
5. **No stored history.** Nothing is persisted except the onboarding flag.
6. **One shared controller.** UI and service read one process-wide state flow
   so a recreated activity still reflects an active session.
7. **Tile starts through the visible app, not directly.** Android 14+ does not
   treat a Quick Settings tile tap as a while-in-use exemption for a
   `microphone` foreground service, so the tile opens `MainActivity` to start
   or retry and auto-returns once Active. Stopping a session the service
   already runs goes directly through the controller.
