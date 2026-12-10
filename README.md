<p align="center">
  <img src="docs/assets/banner.svg" alt="OpenIsland — a Dynamic Island for every Android phone" width="100%">
</p>

<p align="center">
  <a href="https://github.com/SaubhagyaSri07/OpenIsland/releases/latest/download/OpenIsland.apk">
    <img src="https://img.shields.io/badge/Download-OpenIsland.apk-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Download OpenIsland.apk" height="44">
  </a>
</p>

<p align="center">
  <a href="https://github.com/SaubhagyaSri07/OpenIsland/releases/latest"><img src="https://img.shields.io/github/v/release/SaubhagyaSri07/OpenIsland?style=flat-square&label=latest&color=8AA4FF" alt="Latest release"></a>
  <a href="https://github.com/SaubhagyaSri07/OpenIsland/actions/workflows/build.yml"><img src="https://img.shields.io/github/actions/workflow/status/SaubhagyaSri07/OpenIsland/build.yml?branch=main&style=flat-square&label=build" alt="Build status"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/internet%20permission-none-success?style=flat-square" alt="No internet permission">
  <a href="LICENSE"><img src="https://img.shields.io/github/license/SaubhagyaSri07/OpenIsland?style=flat-square" alt="License"></a>
</p>

<p align="center">
  <b>Music, timers, navigation, charging and notifications in a smooth floating pill at the top of your screen.</b><br>
  Every feature is free. No account, no ads, no tracking, and the app can't even go online.
</p>

---

## What it does

| | |
|---|---|
| **Music** | Album art, a visualiser, a seek bar and play/pause/skip for Spotify, YouTube Music, podcasts, audiobooks and any other player |
| **Notifications** | Pop-up pills or cards with the sender's photo and **reply right from the island** |
| **Timer & stopwatch** | Built in, plus countdowns from Clock and workout apps |
| **Navigation** | Turn-by-turn arrows from Google Maps, Waze and more |
| **Charging** | Plug-in animation, battery level, temperature and time to full |
| **Calls & recording** | Call timer and a recording indicator |
| **Progress** | Downloads, installs and uploads |
| **Live updates** | Sports scores, food delivery, rides |
| **Quick controls** | Flashlight with brightness levels, volume, brightness and sound mode, plus any home-screen widget |
| **Gestures** | Tap, double-tap, long-press and four swipe directions, each set to any of 23 actions |
| **Make it yours** | Themes (including Material You), five shapes, colours, borders, size, position and animation speed |
| **OLED-friendly** | Burn-in protection that slowly dims content that doesn't change |

**See every screen:** the [screenshot gallery](https://github.com/SaubhagyaSri07/OpenIsland/tree/screenshots) is redrawn automatically with each update: every island state, every settings screen, small and large phones, dark and light.

<details>
<summary><b>Full feature list and comparison with Expressive Island</b></summary>

See **[docs/FEATURES.md](docs/FEATURES.md)**: every feature, how it works, and what Android doesn't allow.
</details>

---

## Install in 2 minutes

1. **Download** [OpenIsland.apk](https://github.com/SaubhagyaSri07/OpenIsland/releases/latest/download/OpenIsland.apk) on your phone.
2. **Open the file.** If Android asks, allow your browser or file manager to *install unknown apps*.
3. **Open OpenIsland → Permissions** and allow:
   - **Display over other apps**, which shows the island
   - **Notification access**, for music, notifications, timers and navigation
4. **Greyed-out switch?** Android 13+ protects these settings for apps installed from a file. Go to **App info → ⋮ (top right) → Allow restricted settings**, then try again. The Permissions screen has a shortcut.
5. On the home screen, tap **Test notification**. You should see it in the island.

> **Optional but recommended:** turn on the **accessibility service** so the island draws *above* the status bar and can take screenshots, show on the lock screen and hide in apps you pick. It only notices which app is open and never reads your screen.

### Updating

Download the newest [OpenIsland.apk](https://github.com/SaubhagyaSri07/OpenIsland/releases/latest/download/OpenIsland.apk) and install it over the old one. **Your settings are kept.** Every release is signed with the same key, so Android treats it as a normal update.

---

## Permissions, in plain words

| Permission | Why OpenIsland asks | Needed? |
|---|---|---|
| Display over other apps | To draw the island on top of other apps | Yes |
| Notification access | To read music info, notifications, timers, navigation and downloads | For most features |
| Accessibility service | Island above the status bar, screenshots, lock screen, per-app hiding | Optional |
| Modify system settings | Brightness slider | Optional |
| Do Not Disturb access | Switching to Silent | Optional |
| Microphone | The *real* music visualiser (reads sound levels only, records nothing) | Optional |
| Internet | **Not requested.** Nothing ever leaves your phone. | Never |

---

## Tips for the best experience

- **The island disappears after a while?** Your phone is closing it to save battery. Set OpenIsland to **Unrestricted** battery (Permissions → Unrestricted battery).
  - On Xiaomi, OnePlus, OPPO, realme and vivo, also lock it in the recent-apps screen.
- **Not lined up with your camera?** Use **Position calibration** to nudge it to the exact spot.
- **Your phone already has its own island** (OnePlus/OPPO *Live Alerts*, Xiaomi HyperOS)? OpenIsland is made for phones *without* one. If you use both, turn off the system one in your phone's notification settings so the two don't overlap.

---

## FAQ

<details>
<summary><b>Is it really free?</b></summary>
Yes. There's no paid tier, trial or locked feature, and there never will be.
</details>

<details>
<summary><b>Why isn't it on the Play Store?</b></summary>
It's an independent project, so it's shared directly here as an APK. Every APK is built automatically from this repository's source code by GitHub Actions. You can see each build on the <a href="https://github.com/SaubhagyaSri07/OpenIsland/actions">Actions tab</a>.
</details>

<details>
<summary><b>Is the accessibility permission safe?</b></summary>
OpenIsland's accessibility service only receives "which app is in front" events. It can't read what's on your screen (<code>canRetrieveWindowContent="false"</code>), and the app has no internet permission, so nothing could be sent anywhere anyway.
</details>

<details>
<summary><b>My banking app (e.g. SBI YONO) says "suspicious accessibility service" and won't open</b></summary>
Some banking and payment apps refuse to run while any accessibility service from outside the Play Store is switched on. Open <b>OpenIsland → Permissions</b> and tap <b>Turn off</b> next to <i>Accessibility service</i> (or switch it off in your phone's Accessibility settings), then open the banking app again. The island keeps working without it; only screenshots, lock screen, showing above the status bar and per-app hiding stop.
</details>

<details>
<summary><b>The island doesn't appear</b></summary>
Check that the switch on OpenIsland's home screen is on and that <i>Display over other apps</i> is allowed. Then open <b>Diagnostics & support → Service status</b> to see what's missing.
</details>

<details>
<summary><b>Something broke — how do I report it?</b></summary>
Open <b>OpenIsland → Diagnostics & support → Share diagnostic report</b>, then <a href="https://github.com/SaubhagyaSri07/OpenIsland/issues/new/choose">open an issue</a> and paste it in. The report holds settings, status and event types only. It contains no notification text.
</details>

---

<details>
<summary><b>For developers</b></summary>

**Stack:** Kotlin · Jetpack Compose · Material 3 · minSdk 26 · targetSdk 35

**Build locally** (Android Studio, or the SDK plus JDK 17):

```bash
./gradlew assembleRelease
```

**Automatic checks:** every push runs Robolectric tests that render every island state and settings screen (saved to the `screenshots` branch), sweep extreme and imported settings for crashes, and test settings storage and notification parsing. Nothing is released unless they all pass.

**CI:** every push to `main` builds a release APK once the checks pass. When the signing secrets are present, it publishes a GitHub release `v1.0.<run>`, and the newest one is always at `releases/latest/download/OpenIsland.apk`.

**Signing:** set the repo secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. Releases are only published when they're set, so every public APK can update the previous one.

**Architecture**

```
app/src/main/java/app/openisland/
├── settings/      One immutable settings model, stored as JSON, exposed as a StateFlow
├── core/          Live-activity models, IslandStore (single source of truth), IslandController (actions)
├── service/       Overlay service, optional accessibility service, notification listener, boot receiver
├── integrations/  Notification parsing, MediaSession, visualiser, battery/torch/audio monitors, timer
├── island/        Overlay window host and the Compose island (compact views, cards, controls)
└── ui/            The settings app
```

Data flows one way: integrations → `IslandStore` → Compose overlay. There's no polling; everything is driven by callbacks and broadcasts.
</details>

---

<p align="center">
  <sub>OpenIsland is an independent project. It isn't affiliated with Apple, Google, OnePlus or the makers of Expressive Island.<br>
  Released under the <a href="LICENSE">MIT License</a>.</sub>
</p>
