# Material Island

A Material You–styled Android island for live activities: music, timers,
notifications and battery moments — an iPhone Dynamic Island experience built
with **Expo + React Native**, themed entirely by **Material 3 dynamic color**.

![banner](assets/icon.png)

## What it does

- **Now playing** — real media sessions from any app (via Android
  `MediaSessionManager`): artwork, title, artist, seek bar and
  play / pause / skip controls, live in the island.
- **Timers** — multiple in-app timers with progress rings, pause / resume,
  `+1 minute`, and system notifications when they finish in the background.
- **Notifications** — alerts are mirrored into the island as they arrive
  (via a `NotificationListenerService`), with quick dismiss / open.
- **Battery moments** — plug-in, unplug, full and low-battery animations.
- **Material You theming** — reads the Android 12+ wallpaper tonal palettes
  (`system_accent1/2/3`, `system_neutral1/2`) straight from the platform, or
  pick a custom seed color; a dependency-free Oklch engine builds the full
  Material 3 scheme (light + dark).
- **Style settings** — 6 shapes, 5 size presets, compact / expanded size
  sliders, corner softness, spring tuning, haptics, glow, per-activity
  toggles and a live preview of every island state.
- **Idle state** — a calm pulsing pill with quick actions when nothing is live.

## Try the states

Open the app and use the **Island** tab quick actions (timer, demo track,
test alert, simulate plug) or the **Style** tab preview chips — every island
state can be previewed live, no other apps required.

## Permissions

| Permission | Why |
| --- | --- |
| Notification access | Mirrors alerts + powers media session control |
| Notifications | Timer-finished alerts while the app is backgrounded |
| Battery optimization (optional) | Keeps the listener responsive on aggressive OEM builds |

Everything stays on-device; there is no network code.

## Samsung / One UI note

One UI owns the media chip in the status bar. With notification access,
Material Island can dismiss **clearable** media notifications (best effort —
paused tracks hide reliably, ongoing playback notifications are usually
protected by Android). A toggle lives in **Style → Samsung & One UI**, and
the Setup screen explains the system-level alternative (One UI Settings →
Notifications → Advanced settings → notification icons).

## Project layout

```
App.tsx                     root: fonts, hydration, safe area, tabs
app.json                    Expo config (package: dev.olen.materialisland)
modules/material-you/       local Expo module (Kotlin)
  android/.../MaterialYouModule.kt       native API + dynamic palettes
  android/.../IslandNotificationListener.kt  notifications, media, Samsung hide
src/
  island/                   island geometry, model, compact + expanded views
  screens/                  Island / Style (settings) / Setup screens
  theme/                    Oklch engine, Material 3 roles, typography
  state/                    zustand stores (settings persisted, activity, ui)
  services/                 notification scheduling helpers
  components/               Material 3 base UI (buttons, chips, sliders…)
```

## Build

```bash
npm install
npx expo prebuild --platform android
cd android && ./gradlew :app:assembleRelease
```

The release build is signed with `android/app/material-island-release.keystore`
(alias `material-island`, password `materialisland2026` — override with the
`MI_RELEASE_*` Gradle properties). Output:
`android/app/build/outputs/apk/release/app-release.apk`.

Unit tests (`oklch` color engine, time formatting, island geometry,
Material 3 roles):

```bash
npm test
```

## Requirements

- Android 8+ (dynamic wallpaper colors need Android 12+; every other feature
  falls back to a seeded Material You palette).
- Built with Expo SDK 58, React Native 0.88, Reanimated 4.
