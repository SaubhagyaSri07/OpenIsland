# Feature inventory & comparison

**Source of truth for the original app:** its public Google Play listing (developer: Sam Beckman, checked 10 Dec 2026). Nothing was decompiled, and no code or assets were taken from it.

**Limits of that research:** the listing doesn't say which features are free and which are paid. It only shows that a paid "lifetime" option exists and that some features are paywalled. So the "Original tier" column below says *unknown* instead of guessing. The listing also gives no exact behaviour for most features, so "Our behaviour" describes what OpenIsland does, not a verified copy of the original.

Status key: ✅ implemented · ⚠️ implemented with an Android or app limitation (explained) · ❌ not possible

## 1. Live cards & integrations

| Feature (from listing) | Original tier | OpenIsland | How it works / limitation |
|---|---|---|---|
| Media player (music, podcasts, audiobooks) with controls | unknown | ✅ | MediaSession API through notification access. Works with any app using Android media sessions: title, artist, artwork, seekable progress, prev / play-pause / next, opens the app. A paused session stays visible for 5 minutes. |
| Music visualiser | unknown | ⚠️ | Two modes. *Animated* needs no permission. *Real audio* uses `android.media.audiofx.Visualizer` on the output mix and needs the microphone permission. Some OEM ROMs refuse that; the app then falls back to animated bars and says so. |
| Clock: timers & stopwatches | unknown | ⚠️ | A **built-in** timer and stopwatch always work (pause, +1 min, laps, alarm sound + vibration). For **other apps**, any ongoing notification using Android's chronometer (count-up or count-down) is shown. Google Clock sometimes uses custom notification layouts with no public timer data; the original reads those through accessibility screen reading. OpenIsland deliberately doesn't read the screen, so it uses the notification's `when` timestamp as a fallback. That fallback is **unverified** on a real device. |
| Gravl workout rest timers | unknown | ⚠️ | Covered by the same chronometer and live-update handling, if Gravl publishes standard notification data. Not tested with Gravl. |
| Google Maps turn-by-turn | unknown | ✅⚠️ | Reads Maps' ongoing navigation notification: distance, instruction, ETA line and manoeuvre arrow. Also recognises Waze, HERE, OsmAnd, Sygic, Organic Maps and Mappls. The field layout is up to each app and may change. |
| Flashlight with brightness control | unknown | ✅ | `CameraManager` torch. Brightness levels on Android 13+ when the flash supports them. Shows a "torch on" activity. |
| Charging: level & status | unknown | ✅ | Plug-in animation, level, charger type, temperature, voltage, time to full (Android 9+), low-battery and fully-charged alerts. Can optionally stay visible while charging. |
| Google Sports live scores | unknown | ⚠️ | Shown as a **Live update** card, because the Google app is on the default live-update list. How the scores are laid out depends on Google's notification, which hasn't been verified. |
| Google Recorder status | unknown | ✅⚠️ | Recording indicator with pulsing dot and elapsed time, for Google Recorder and Samsung, Xiaomi, OnePlus, Oppo, Motorola and Nothing recorders. Needs the recorder to use a chronometer notification. |
| Progress: downloads, installs, copying, uploads | unknown | ✅ | Any notification with a progress bar: ring in the pill, bar and percentage in the card. |
| *Extra:* calls | — | ✅ | Ongoing calls with duration and the app's own action buttons (e.g. hang up). Incoming calls appear with Answer/Decline where the dialer provides them. |
| *Extra:* Android 16 Live Updates | — | ✅ | Notifications flagged as promoted ongoing appear automatically. |
| *Extra:* headphones & Bluetooth audio | — | ✅ | Connect/disconnect pill with device name. No permission needed. |
| *Extra:* sound-mode changes | — | ✅ | Ring / Vibrate / Silent pill. |
| *Extra:* volume indicator | — | ⚠️ | Optional. Uses a long-standing but undocumented system broadcast. The system volume slider still appears, because apps can't replace it. |

## 2. Notifications

| Feature | Original tier | OpenIsland | Notes |
|---|---|---|---|
| Show incoming notifications in the island | unknown | ✅ | App icon, contact photo, sender and message. |
| Minimised or expanded cards | unknown | ✅ | Global choice; tap a pill to expand it. |
| Pick which apps can trigger notifications | unknown | ✅ | Block-list or allow-list mode. |
| How long collapsed pills stay | unknown | ✅ | Separate durations for pill and card. Cards don't vanish while you're replying. |
| Test notification preview | unknown | ✅ | Sample conversation with working Reply and Mark-as-read. |
| Filter silent / low-importance | unknown | ✅ | Also respects Do Not Disturb. |
| *Extra:* interactive actions & inline reply | — | ✅ | Uses the notification's own `PendingIntent`s and `RemoteInput`, the same as the system shade. |
| *Extra:* group-chat names & senders | — | ✅ | Reads `MessagingStyle` data. The listing's reviews say the original lacks this. |
| *Extra:* privacy | — | ✅ | Hides content when the phone is locked if the notification is marked private. Can always hide content. |

## 3. Shortcuts & gestures

| Feature | Original tier | OpenIsland | Notes |
|---|---|---|---|
| Single-tap actions: screenshot, widget, launch app, assistant, flashlight, sound-mode cycle, volume card, brightness card | unknown | ✅⚠️ | All available, on **any** gesture. Screenshot needs the optional accessibility service (Android API rule). |
| Long-press options | unknown | ✅ | |
| Custom haptics & patterns | unknown | ✅ | Off, tick, click, heavy, double, long. |
| *Extra:* double-tap and 4 swipe directions | — | ✅ | Seven bindable gestures, 23 actions. |
| *Extra:* lock screen, notification shade, quick settings, recents | — | ⚠️ | Need accessibility. |
| *Extra:* hide temporarily, dismiss activity, timer card, quick panel | — | ✅ | |

## 4. Quick controls

| Feature | Original tier | OpenIsland | Notes |
|---|---|---|---|
| Volume card | unknown | ✅ | Media, ring, notification and alarm sliders. |
| Sound profiles | unknown | ⚠️ | Switching to Silent needs Do Not Disturb access (Android rule). Without it the app skips Silent and tells you. |
| Brightness & adaptive brightness | unknown | ⚠️ | Needs "Modify system settings" special access. Uses a gamma curve so the slider feels like the system one. |
| Flashlight card | unknown | ✅ | |
| *Extra:* quick panel | — | ✅ | Clock, battery, torch, sound mode, volume, brightness, timer, screenshot, widget, assistant. |
| *Extra:* timer & stopwatch card | — | ✅ | Presets, custom minutes, laps. |
| *Extra:* any home-screen widget | — | ✅ | Real `AppWidgetHost`; works with widgets that need configuration. |

## 5. Customisation

| Feature | Original tier | OpenIsland | Notes |
|---|---|---|---|
| Enable/disable each integration | unknown | ✅ | |
| Reorder cards | unknown | ✅ | The priority order decides what fills the pill; the next activity shows as a bubble beside it. |
| Collapsed capsule events & duration | unknown | ✅ | Event duration, charging animation length, notification durations. |
| Position & alignment | unknown | ✅ | Auto-centre on the camera cut-out, or left/centre/right with X/Y offsets. |
| Which apps trigger features | unknown | ✅ | Notification apps, live-update apps, ignored media apps. |
| *Extra:* themes | — | ✅ | Dark, pure black, light, Material You (Android 12+), fully custom colours, opacity. |
| *Extra:* styles | — | ✅ | Pill, rounded rectangle, notch, floating with shadow, outlined; optional border. The listing's reviews ask for border options. |
| *Extra:* sizes, corner radii, animation speed, bounciness | — | ✅ | |
| *Extra:* idle look | — | ✅ | Small pill, hidden, clock, battery, clock + battery. |
| *Extra:* hide rules | — | ✅⚠️ | Landscape; full-screen (Android 11+, best-effort); chosen apps (needs accessibility). The listing's reviews ask for per-app hiding. |
| *Extra:* backup / restore settings | — | ✅ | JSON file. |
| *Extra:* crash log | — | ✅ | On-device only. |

## 5b. From the original's settings screens (screenshots you sent)

The Pro banner says **"Unlimited integrations and more"**, so the free tier evidently caps how many integrations can be on at once. OpenIsland has no cap.

| Feature | Original tier | OpenIsland | Notes |
|---|---|---|---|
| App theme: System / Light / Dark | free (shown unlocked) | ✅ | Settings-app theme; system bars follow it. |
| Pure black surfaces | free (shown unlocked) | ✅ | |
| Position calibration | unknown | ✅ | Dedicated screen with a D-pad (0.5 / 1 / 5 dp steps). While it's open the real island stays visible and outlined, and moves instantly. |
| Show on lock screen and Always-On Display | unknown | ⚠️ | Lock screen works with the accessibility overlay; an app overlay is hidden by Android there anyway. Always-On Display isn't possible for third-party apps (see section 6). |
| Collapse delay for an inactive media pill | unknown | ✅ | 10 s / 30 s / 1 min / 5 min / until the app ends its session. |
| Adaptive burn-in protection: Subtle / Balanced / Enhanced | unknown | ✅ | Dims unchanged collapsed content over time (the black background stays black). Balanced and Enhanced also freeze decorative animations. Plus a 1 dp drift every 90 s. Resets on touch or new content. |
| Service status | unknown | ✅ | Overlay host, permissions, listener and accessibility connection, battery mode, live activities, device. |
| Crash reports | unknown | ✅ | |
| Share diagnostic report | unknown | ✅ | Status, recent events (types and package names only, no message text), settings and crash log. Goes out only through the share sheet when you choose. |
| Clear diagnostic data | unknown | ✅ | |

## 6. Not possible, and why

| Feature | Reason |
|---|---|
| Showing on Always-On Display (any brand) | Android doesn't let third-party overlays draw on the AOD. The listing's reviews report the same gap in the original. |
| Reading Google Clock timers drawn in custom layouts | Needs screen reading through accessibility, which this app deliberately avoids. The built-in timer is the supported alternative. |
| Replacing the system volume panel | Not allowed for third-party apps. The optional indicator shows alongside it. |
| Team logos in sports scores | Only possible if the Google app includes them as the notification's large icon. When it does, OpenIsland shows it. |

## 7. Permissions

| Permission | Why | Required? |
|---|---|---|
| Display over other apps | Draws the island | Yes (or accessibility) |
| Notification access | Notifications, media, navigation, timers, calls, progress, live updates | Strongly recommended |
| Post notifications (Android 13+) | Foreground-service status notification | Recommended |
| Accessibility service | Draws above the status bar; screenshot, lock and shade shortcuts; per-app hiding. Only window-change events, no screen content | Optional |
| Modify system settings | Brightness card | Optional |
| Do Not Disturb access | Silent mode | Optional |
| Microphone | Real visualiser (output-mix levels only, nothing recorded) | Optional |
| Ignore battery optimisation | Reliability on aggressive ROMs | Optional |
| Foreground service, boot, vibrate | Stays running, restarts after reboot, haptics | Automatic |
| **Internet** | **Not requested.** The app can't send anything anywhere. | — |
