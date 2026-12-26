# Dither Island

A "dynamic island" for Android. A small capsule wraps your front camera and pops out with one tiny animated symbol on each side of the lens, no words:

- **Notifications**: the app's icon and the sender's picture (or a ringing bell). Tap to open, swipe down or long-press to read it with its buttons, swipe up to dismiss.
- **Music**: album art and a live equalizer while something plays. Tap for play/pause, skip and a progress bar; long-press to open the player.
- **Charging** started or stopped: a battery filling to the current charge, and a pulsing bolt (or an unplugged plug).
- **Bluetooth** devices connecting or disconnecting: headphones or Bluetooth, and a check mark (or an X) drawing itself.
- **Unlocking** your phone: a padlock that clicks, then springs its shackle up and swings it open, and a check mark drawing itself.
- **Low battery**: a flashing, nearly empty battery and a pulsing "!".
- **Ring, vibrate or silent**: a swinging bell and sound waves, a buzzing phone and zigzags, or a muted bell and speaker.
- **Downloads and other progress**: the app's icon and a ring filling up, for as long as it runs. Tap to open the app.

With *Always visible* on, the resting island is also a launcher:

- **Quick controls** (tap): sliders for media volume, screen brightness and flashlight strength.
- **Quick launch** (long-press or double-tap): up to six apps of your choice.

Notifications with a reply button can be answered from a text field right in the island.

The app and the island use [Dither](https://github.com/sifi11/dither-design), a flat, pixel-expressive design system: Geist type, one quiet accent, hairlines instead of shadows, and cards that develop in through an 8×8 Bayer dither. Pick from six palettes and six light/dark modes; the island itself always stays true black around the camera. The island follows the camera cutout wherever it is (centered punch-hole, notch or corner camera), or wherever you tell it your camera is, and also works on the lock screen.

| Notification | Music | Unlock |
| --- | --- | --- |
| ![Notification](docs/notification.png) | ![Music](docs/music.png) | ![Unlock](docs/unlock.png) |

| Quick controls | Quick launch |
| --- | --- |
| ![Quick controls](docs/controls.png) | ![Quick launch](docs/quick-launch.png) |

## Install

Download the APK from the latest [release](../../releases/latest), or a debug build (`dither-island-debug`) from the latest [Build workflow run](../../actions/workflows/build.yml), or build it yourself:

```sh
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

Once installed, the app checks GitHub for new releases each time you open it and can update itself from the **Updates** section (Android asks you to allow installing apps the first time, and to confirm each update).

With [Dither Launcher](https://github.com/sifi11/dither-launcher) installed, the launcher does that work instead, as it does for Dither Keyboard: updates show up in its *Settings → Updates* too, and **Install** here opens it to finish. A launcher too old to know about Dither Island is left alone, and the app updates itself as before.

The two also share a theme, as Dither Keyboard does: see *Look* below.

Requires Android 12 (API 31) or newer. Building needs JDK 17+ and the Android SDK (platform 37.2).

### It used to be Material Island

Versions up to 0.9.0 were called Material Island. They update to Dither Island like to any other version, with settings and permissions kept. For that to work, some things keep the old name: the app's ID (`dev.sifi11.materialisland`) and the signing key. The old repository address redirects here for as long as no new repository takes the name `Material-Island`. `versionCode` is the Release workflow's run number, which has to keep counting up, so that workflow must stay in `release.yml`.

### Making a release

Push a tag like `v0.2.0`, or run the [Release workflow](../../actions/workflows/release.yml) with a version. It builds a minified release APK, signs it, and publishes it as a GitHub release with generated notes. The tag sets `versionName`; the run number sets `versionCode`.

Every release is signed with the key in `signing/release.p12` (password and alias `material-island`), so each one installs over the last and the in-app updater works. That key is public on purpose, so builds need no setup. The catch is that anyone can sign an APK with it that Android would accept as an update to Dither Island, so only install APKs from this repo's releases.

To sign with a private key instead, set these repository secrets. Releases signed with a different key can't update ones signed with this key, so you'd need to uninstall once after switching.

| Secret | Value |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | The PKCS12 keystore, base64-encoded |
| `ANDROID_KEYSTORE_PASSWORD` | Its password (also the key's) |
| `ANDROID_KEY_ALIAS` | The key's alias |

## Setup

Open **Dither Island** and turn on:

1. **Show the island**: Settings › Accessibility › Dither Island. An accessibility overlay is the only kind of window an app can draw over the status bar and camera cutout, and over the lock screen. The service doesn't read any screen content.
   - Sideloaded apps on Android 13+ get a greyed-out switch at first. Go to *App info › ⋮ › Allow restricted settings*, then try again.
2. **Notifications & music**: notification access. This is what lets the island see new notifications and the active media session.
3. **Bluetooth device names** (optional): the Nearby devices permission, so the island can say *which* headphones connected.

Tap the gear icon for **Settings**:

- **Visibility**: *Always visible* keeps a small black capsule around the camera; *When needed* hides the island until something happens. To protect OLED screens from burn-in, the capsule drifts around the camera by a single pixel a minute, too little to notice. The preview at the top of the app behaves the same way in each mode.
- **Camera position**: *Automatic* uses the camera cutout Android reports. If the island isn't on your camera (or your phone reports no cutout), pick *Custom* and move it with the *Left to right*, *From the top* and *Camera size* sliders, or the *Left*, *Center* and *Right* shortcuts. While you adjust it, the island shows at your camera with an outline so you can line it up with the lens; *Reset* goes back to the detected spot.
- **Size**: *Small*, *Medium* or *Large*, for how big the symbols beside the camera are. Pick the largest that stays clear of your clock and status icons; changing it shows a sample at your camera.
- **Look**: the Dither palette (Slate, Graphite, Moss, Dune, Plum, Harbor), the app's theme (System, Light, Soft, White, Dark, Black), how strong the pixel layer is, and how quickly the island springs (*Relaxed*, *Normal*, *Brisk*). With Dither Launcher installed, *Match Dither Launcher* (on by default) shares the palette, theme and pixel layer with it: changing either one changes both. Turn it off to go back to the island's own.
- **Gestures**: what tapping, and long-pressing or double-tapping, the resting island opens: *Controls*, *Quick launch* or *Nothing*. Needs *Always visible*.
- **Quick launch**: pick up to six apps for the quick launch card.
- **Quick controls**: brightness needs Android's *Modify system settings* permission; the row opens it.
- **Pop out for**: switch each kind of event on or off: notifications, replies from the island, music, downloads and progress, charging, Bluetooth, unlocking, low battery (at 20%, 10% and 5% while unplugged) and switching between ring, vibrate and silent.
- **Hide Android's own pop-ups** (optional): while the island is on, new notifications pop out only from the island (they still go to the notification shade). Android only lets an app change this after a one-time command from a computer with USB debugging:

  ```sh
  adb shell pm grant dev.sifi11.materialisland android.permission.WRITE_SECURE_SETTINGS
  ```

  The pop-ups come back when the island is turned off, in landscape, or when the option is switched off.

Every animation can be tried from the preview card at the top of both screens.

### Gestures

- **Tap** a notification to open it, or tap one of its buttons (such as *Mark as read*) to use it without leaving what you're doing. **Reply** opens a text field in the island.
- **Swipe up** to put the island away; **swipe down** on the music island or a notification to open it.
- **Long-press** a notification to read it, with its text and buttons. Tap anywhere else to close it, also while replying.
- **Swipe left or right** on the music island to skip to the next or previous track.
- **Long-press** the music island to open the music app.
- **Tap**, **long-press** or **double-tap** the resting island for quick controls or quick launch (see *Gestures*); swipe up, long-press or tap anywhere else to close the card.

## How it works

| Piece | Role |
| --- | --- |
| `service/IslandAccessibilityService` | Owns the overlay window, positions it on the camera cutout, does what the island asks for on the phone, and listens for charging, battery level, ringer mode, Bluetooth ACL and `USER_PRESENT` broadcasts |
| `service/IslandNotificationListener` | Filters posted notifications (skips silent, ongoing, group-summary, media and DND-suppressed ones), follows ones with progress bars, finds reply actions and hosts the media tracker |
| `media/MediaTracker` | Follows active `MediaSession`s, publishes what's playing and runs transport controls |
| `island/IslandModel` | Events, settings (including the custom camera spot), how the island looks and `IslandBus`, the in-process flow between event sources and the overlay |
| `island/IslandBehavior` | Decides what the island shows and for how long: queues events, times cards, music and panels, and answers gestures. The overlay and the preview share it |
| `service/PixelShift` | The slow one-pixel drift that keeps a resting island from burning in |
| `service/QuickControlsController` | Reads and sets media volume, screen brightness and the flashlight for the quick controls card |
| `island/Island.kt` | The Compose UI in Dither: spring-animated capsule ↔ card morph, laid out around the camera, cards that dither in, and the animated compact symbols |
| `ui/` | Setup, settings, a live in-app preview and updates, in Dither |
| `update/Updater` | Checks GitHub's latest release and installs its APK through `PackageInstaller` |
| `update/LauncherLink` | Hands updates over to Dither Launcher when it is installed, and shares its theme |

## License

MIT
