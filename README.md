# Device test for ee9e4ea

Run: https://github.com/SaubhagyaSri07/OpenIsland/actions/runs/48640733665

- Unit checks: success
- Emulator checks: success


### overlay mode
- PASS: overlay: island is showing
- PASS: overlay: idle: centred on the camera cut-out (island x 288..813, centre 550, target 551)
- PASS: overlay: music shows in the island
- PASS: overlay: late album cover appeared
- PASS: overlay: music (compact): centred on the camera cut-out (island x 288..813, centre 550, target 551)
- PASS: overlay: first frames of opening: centred on the camera cut-out (island x 288..813, centre 550, target 551)
- PASS: overlay: while opening: centred on the camera cut-out (island x 288..813, centre 550, target 551)
- NOTE: overlay: the tap went to the status bar (it sits above normal overlays); opening via the test driver instead
- PASS: overlay: open: centred on the camera cut-out (island x 78..1023, centre 550, target 551)
- PASS: overlay: tapping outside closes it
- PASS: overlay: right after closing: centred on the camera cut-out (island x 288..813, centre 550, target 551)
- PASS: overlay: after closing settled: centred on the camera cut-out (island x 288..813, centre 550, target 551)
- PASS: overlay: song change picked up
- PASS: overlay: cover shows after a song change
- PASS: overlay: second song open: centred on the camera cut-out (island x 78..1023, centre 550, target 551)
- PASS: overlay: colours follow the new cover
- PASS: overlay: tapping far outside closes it
- PASS: overlay: a stale cover from the previous song is replaced by the right one
- PASS: overlay: notification: centred on the camera cut-out (island x 131..971, centre 551, target 551)

### accessibility mode
- PASS: accessibility: island is showing
- PASS: accessibility: running as accessibility overlay
- PASS: accessibility: idle: centred on the camera cut-out (island x 393..708, centre 550, target 551)
- PASS: accessibility: music shows in the island
- PASS: accessibility: late album cover appeared
- PASS: accessibility: music (compact): centred on the camera cut-out (island x 288..813, centre 550, target 551)
- PASS: accessibility: first frames of opening: centred on the camera cut-out (island x 158..943, centre 550, target 551)
- PASS: accessibility: while opening: centred on the camera cut-out (island x 78..1023, centre 550, target 551)
- PASS: accessibility: the island's window keeps its size while opening (1080x2040)
- PASS: accessibility: tapping the island opens it
- PASS: accessibility: open: centred on the camera cut-out (island x 78..1023, centre 550, target 551)
- PASS: accessibility: tapping outside closes it
- PASS: accessibility: right after closing: centred on the camera cut-out (island x 288..813, centre 550, target 551)
- PASS: accessibility: after closing settled: centred on the camera cut-out (island x 288..813, centre 550, target 551)
- PASS: accessibility: song change picked up
- PASS: accessibility: cover shows after a song change
- PASS: accessibility: second song open: centred on the camera cut-out (island x 78..1023, centre 550, target 551)
- PASS: accessibility: colours follow the new cover
- PASS: accessibility: tapping far outside closes it
- PASS: accessibility: a stale cover from the previous song is replaced by the right one
- PASS: accessibility: notification: centred on the camera cut-out (island x 104..997, centre 550, target 551)

### Gestures, shortcuts and other features
- PASS: swipe left on the island skips to the next track
- NOTE: island log after swipe left: activity_-_MEDIA_app.openisland.debug|activity_+_MEDIA_app.openisland.debug|touch_down_397,59|touch_up_after_2_moves_at_117,59|swipe_-280,0_px|gesture_SWIPE_LEFT_->_NEXT_TRACK
- PASS: swipe right goes to the previous track
- PASS: swipe down opens the shortcuts
- NOTE: island log after swipe down: gesture_SWIPE_RIGHT_->_PREVIOUS_TRACK|touch_down_277,59|gesture_SWIPE_DOWN_->_QUICK_PANEL_(taken_by_system)|touch_CANCEL_after_1_moves|pages_stopped_at_1_(0.00)|page_1_of_2
- NOTE: double tap (does nothing by default) left the island: expanded=none
- PASS: long press opens the playing app
- PASS: swipe up dismisses the music from the island
- PASS: tap opens the music card
- PASS: an open card closes by itself after 3 s
- PASS: tap opens the music page
- NOTE: paging swipe at 28% of the card height didn't move: pages_stopped_at_0_(0.00)|page_0_of_2|touch_down_810,147|touch_up_after_5_moves_at_216,147|pages_touch:_5_moves,_claimed_above_0,_claimed_inside_4|swipe_-594,0_px_left_to_the_card
- NOTE: paging swipe at 92% of the card height didn't move: swipe_594,0_px_left_to_the_card|page_0_of_2|pages_stopped_at_0_(0.00)|touch_down_810,438|touch_up_after_15_moves_at_216,438|swipe_-594,0_px_(open)
- NOTE: paging worked at: 75%
- PASS: swiping the open island moves to the shortcuts page
- NOTE: island log after paging swipe: pages_scrolling|touch_up_after_7_moves_at_216,361|pages_touch:_7_moves,_claimed_above_0,_claimed_inside_7|swipe_-594,0_px_left_to_the_card|page_1_of_2|pages_stopped_at_1_(0.00)
- PASS: paging doesn't skip the track
- PASS: swiping back returns to the music page
- PASS: Volume tile opens the volume card
- PASS: Brightness tile opens the brightness card
- PASS: Timer tile opens the timer card
- PASS: Sound mode tile changes the ringer (2 -> 1)
- PASS: Torch tile handled (the emulator has no flashlight; no crash)
- PASS: Screenshot tile saves a screenshot
- PASS: Notifications tile opens the notification shade
- PASS: Recent apps tile opens recents
- PASS: Hide tile hides the island
- PASS: island comes back after hiding
- PASS: Widget tile handled (no widget chosen; shows a hint, no crash)
- PASS: Lock tile locks the phone
- NOTE: keyguard: isKeyguardShowing=true
- PASS: lock screen is detected
- PASS: island stays off the lock screen (default setting)
- PASS: island is back after unlocking
- PASS: a chat message appears in the island
- PASS: a reply sent from the island reaches the app
- PASS: a running timer shows in the island
- PASS: the island alerts when the timer finishes
- PASS: tapping the alert dismisses it
- PASS: a running stopwatch shows in the island
- PASS: plugging in the charger shows charging
- PASS: battery at 10% shows a low-battery alert
- PASS: an incoming call shows in the island
- PASS: an ongoing call shows in the island
- PASS: call disappears after hanging up
- PASS: landscape is detected
- PASS: island hides in landscape (default setting)
- PASS: island returns in portrait
- PASS: features: after rotating back: centred on the camera cut-out (island x 290..815, centre 552, target 551)
- PASS: island hides in full-screen apps when that setting is on
- PASS: island returns after leaving the full-screen app

### Settings screens
- PASS: settings: home opens and scrolls
- PASS: settings: look opens and scrolls
- PASS: settings: activities opens and scrolls
- PASS: settings: more opens and scrolls
- PASS: settings: search opens and scrolls
- PASS: settings: permissions opens and scrolls
- PASS: settings: notifications opens and scrolls
- PASS: settings: integrations opens and scrolls
- PASS: settings: gestures opens and scrolls
- PASS: settings: behaviour opens and scrolls
- PASS: settings: tools opens and scrolls
- PASS: settings: calibration opens and scrolls
- PASS: settings: diagnostics opens and scrolls
- PASS: settings: about opens and scrolls
- PASS: settings: shortcuts opens and scrolls
- PASS: settings: widget opens and scrolls

### Stress test
- PASS: 3000 random taps and swipes in the settings app: no crash or freeze
- PASS: no crashes

**All device checks passed.**

## overlay

**01-idle.png**

<img src="overlay/01-idle.png" width="280">

**02-music-before-cover.png**

<img src="overlay/02-music-before-cover.png" width="280">

**03-music-compact.png**

<img src="overlay/03-music-compact.png" width="280">

**04-music-open.png**

<img src="overlay/04-music-open.png" width="280">

**05-closed.png**

<img src="overlay/05-closed.png" width="280">

**06-second-song-open.png**

<img src="overlay/06-second-song-open.png" width="280">

**07-notification.png**

<img src="overlay/07-notification.png" width="280">

Recording: [overlay/open-close.mp4](overlay/open-close.mp4)

## accessibility

**01-idle.png**

<img src="accessibility/01-idle.png" width="280">

**02-music-before-cover.png**

<img src="accessibility/02-music-before-cover.png" width="280">

**03-music-compact.png**

<img src="accessibility/03-music-compact.png" width="280">

**04-music-open.png**

<img src="accessibility/04-music-open.png" width="280">

**05-closed.png**

<img src="accessibility/05-closed.png" width="280">

**06-second-song-open.png**

<img src="accessibility/06-second-song-open.png" width="280">

**07-notification.png**

<img src="accessibility/07-notification.png" width="280">

Recording: [accessibility/open-close.mp4](accessibility/open-close.mp4)

## features

**10-swipe-down-shortcuts.png**

<img src="features/10-swipe-down-shortcuts.png" width="280">

**11-paged-to-shortcuts.png**

<img src="features/11-paged-to-shortcuts.png" width="280">

**12-tile-volume.png**

<img src="features/12-tile-volume.png" width="280">

**13-tile-brightness.png**

<img src="features/13-tile-brightness.png" width="280">

**14-tile-timer.png**

<img src="features/14-tile-timer.png" width="280">

**15-tile-sound.png**

<img src="features/15-tile-sound.png" width="280">

**16-tile-notification-shade.png**

<img src="features/16-tile-notification-shade.png" width="280">

**17-tile-recents.png**

<img src="features/17-tile-recents.png" width="280">

**18-lock-screen.png**

<img src="features/18-lock-screen.png" width="280">

**19-message.png**

<img src="features/19-message.png" width="280">

**20-message-open.png**

<img src="features/20-message-open.png" width="280">

**21-timer-running.png**

<img src="features/21-timer-running.png" width="280">

**22-timer-finished.png**

<img src="features/22-timer-finished.png" width="280">

**23-stopwatch.png**

<img src="features/23-stopwatch.png" width="280">

**24-charging.png**

<img src="features/24-charging.png" width="280">

**25-low-battery.png**

<img src="features/25-low-battery.png" width="280">

**26-incoming-call.png**

<img src="features/26-incoming-call.png" width="280">

**27-call-in-progress.png**

<img src="features/27-call-in-progress.png" width="280">

**28-landscape.png**

<img src="features/28-landscape.png" width="280">

**29-fullscreen.png**

<img src="features/29-fullscreen.png" width="280">

## settings

**s-about-1.png**

<img src="settings/s-about-1.png" width="280">

**s-about-2.png**

<img src="settings/s-about-2.png" width="280">

**s-activities-1.png**

<img src="settings/s-activities-1.png" width="280">

**s-activities-2.png**

<img src="settings/s-activities-2.png" width="280">

**s-behaviour-1.png**

<img src="settings/s-behaviour-1.png" width="280">

**s-behaviour-2.png**

<img src="settings/s-behaviour-2.png" width="280">

**s-calibration-1.png**

<img src="settings/s-calibration-1.png" width="280">

**s-calibration-2.png**

<img src="settings/s-calibration-2.png" width="280">

**s-diagnostics-1.png**

<img src="settings/s-diagnostics-1.png" width="280">

**s-diagnostics-2.png**

<img src="settings/s-diagnostics-2.png" width="280">

**s-gestures-1.png**

<img src="settings/s-gestures-1.png" width="280">

**s-gestures-2.png**

<img src="settings/s-gestures-2.png" width="280">

**s-home-1.png**

<img src="settings/s-home-1.png" width="280">

**s-home-2.png**

<img src="settings/s-home-2.png" width="280">

**s-integrations-1.png**

<img src="settings/s-integrations-1.png" width="280">

**s-integrations-2.png**

<img src="settings/s-integrations-2.png" width="280">

**s-look-1.png**

<img src="settings/s-look-1.png" width="280">

**s-look-2.png**

<img src="settings/s-look-2.png" width="280">

**s-more-1.png**

<img src="settings/s-more-1.png" width="280">

**s-more-2.png**

<img src="settings/s-more-2.png" width="280">

**s-notifications-1.png**

<img src="settings/s-notifications-1.png" width="280">

**s-notifications-2.png**

<img src="settings/s-notifications-2.png" width="280">

**s-permissions-1.png**

<img src="settings/s-permissions-1.png" width="280">

**s-permissions-2.png**

<img src="settings/s-permissions-2.png" width="280">

**s-search-1.png**

<img src="settings/s-search-1.png" width="280">

**s-search-2.png**

<img src="settings/s-search-2.png" width="280">

**s-shortcuts-1.png**

<img src="settings/s-shortcuts-1.png" width="280">

**s-shortcuts-2.png**

<img src="settings/s-shortcuts-2.png" width="280">

**s-tools-1.png**

<img src="settings/s-tools-1.png" width="280">

**s-tools-2.png**

<img src="settings/s-tools-2.png" width="280">

**s-widget-1.png**

<img src="settings/s-widget-1.png" width="280">

**s-widget-2.png**

<img src="settings/s-widget-2.png" width="280">
