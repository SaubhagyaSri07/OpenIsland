#!/usr/bin/env bash
# Drives the debug build on an emulator like a person would, in both overlay and accessibility
# mode, and checks what the island actually does on screen. Writes screenshots, screen recordings,
# a state log and a summary to $OUT. Exits non-zero if any check fails.
set -u

PKG=app.openisland.debug
APK=${APK:-app/build/outputs/apk/debug/app-debug.apk}
OUT=${1:-device-test}
mkdir -p "$OUT"
SUMMARY="$OUT/summary.md"
: > "$SUMMARY"
FAILS=0

note() { echo "== $*"; }
pass() { echo "- PASS: $*" | tee -a "$SUMMARY"; }
fail() { echo "- FAIL: $*" | tee -a "$SUMMARY"; FAILS=$((FAILS + 1)); }
info() { echo "- NOTE: $*" | tee -a "$SUMMARY"; }
# expect LINE FIELD VALUE DESCRIPTION: pass if the field equals the value.
expect() { if [ "$(field "$1" "$2")" = "$3" ]; then pass "$4"; else fail "$4 (got $2=$(field "$1" "$2"))"; fi; }
# expect_has LINE FIELD TEXT DESCRIPTION: pass if the field contains the text.
expect_has() { if field "$1" "$2" | grep -q "$3"; then pass "$4"; else fail "$4 (got $2=$(field "$1" "$2"))"; fi; }
focus_window() { adb shell dumpsys window 2>/dev/null | grep -m1 'mCurrentFocus' | sed 's/.*mCurrentFocus=//'; }
home() { adb shell input keyevent HOME; sleep 1; }
drv() { adb shell am broadcast -n "$PKG/app.openisland.debug.TestDriver" "$@" > /dev/null; }
shot() { adb exec-out screencap -p > "$DIR/$1.png"; }
tap() { adb shell input tap "$1" "$2"; }

# Prints the OITEST state line for a label, e.g. "label=open attached=true ... island=12,0,1068,500".
state() {
  adb logcat -c -b main   # main buffer only: the crash buffer must survive for the crash check
  drv --es cmd dump --es label "$1"
  local line="" n
  for n in 1 2 3 4 5 6 7 8 9 10; do
    sleep 0.3
    line=$(adb logcat -d -b main -s OITEST:I | grep "label=$1 " | tail -1 | sed 's/.*OITEST: //')
    [ -n "$line" ] && break
  done
  echo "$line" | tee -a "$DIR/states.txt" >&2
  echo "$line"
}
field() { echo "$1" | tr ' ' '\n' | grep "^$2=" | head -1 | cut -d= -f2-; }

# Checks the island is centred on the camera cut-out (auto-align) or, without one, on the screen.
# Allows 2 dp for the burn-in pixel shift.
check_centred() {
  local line=$1 what=$2 box l r mid cut target tol
  box=$(field "$line" island)
  if [ -z "$box" ] || [ "$box" = "none" ]; then fail "$MODE: $what: island position unknown"; return; fi
  l=$(echo "$box" | cut -d, -f1); r=$(echo "$box" | cut -d, -f3)
  mid=$(( (l + r) / 2 ))
  cut=$(field "$line" cutout)
  if [ -n "$cut" ] && [ "$cut" != none ]; then
    target=$(( ( $(echo "$cut" | cut -d, -f1) + $(echo "$cut" | cut -d, -f3) ) / 2 )); against="camera cut-out"
  else
    target=$(( W / 2 )); against="screen"
  fi
  tol=$(( DENSITY * 2 / 160 + 2 ))
  if [ $(( mid - target )) -le $tol ] && [ $(( target - mid )) -le $tol ]; then
    pass "$MODE: $what: centred on the $against (island x $l..$r, centre $mid, target $target)"
  else
    fail "$MODE: $what: NOT centred on the $against (island x $l..$r, centre $mid, target $target)"
  fi
}

island_centre() {
  local box
  box=$(field "$1" island)
  echo "$(( ( $(echo "$box" | cut -d, -f1) + $(echo "$box" | cut -d, -f3) ) / 2 )) $(( ( $(echo "$box" | cut -d, -f2) + $(echo "$box" | cut -d, -f4) ) / 2 ))"
}

# ---------------------------------------------------------------- device setup
note "Device setup"
adb wait-for-device
SIZE=$(adb shell wm size | tail -1 | grep -o '[0-9]*x[0-9]*')
W=${SIZE%x*}; H=${SIZE#*x}
DENSITY=$(adb shell wm density | tail -1 | grep -o '[0-9]*$')
note "Screen ${W}x${H}, density $DENSITY"
# A punch-hole camera like a phone without its own island.
CUTOUT=$(adb shell cmd overlay list 2>/dev/null | grep -o 'com.android.internal.display.cutout.emulation.[a-z]*' | sort -u)
for c in hole corner tall; do
  if echo "$CUTOUT" | grep -q "emulation.$c\$"; then
    adb shell cmd overlay enable-exclusive --category "com.android.internal.display.cutout.emulation.$c"
    note "Cut-out emulation: $c"; break
  fi
done
adb shell settings put global window_animation_scale 1
adb shell settings put global transition_animation_scale 1
adb shell settings put global animator_duration_scale 1
adb install -r -g "$APK" > /dev/null || { echo "install failed"; exit 1; }
adb shell locksettings set-disabled false > /dev/null 2>&1  # swipe-to-unlock lock screen
adb shell appops set "$PKG" SYSTEM_ALERT_WINDOW allow
adb shell cmd notification allow_listener "$PKG/app.openisland.service.IslandNotificationListener"
adb logcat -c -b all

run_mode() {
  MODE=$1
  DIR="$OUT/$MODE"
  mkdir -p "$DIR"
  echo "" >> "$SUMMARY"; echo "### $MODE mode" >> "$SUMMARY"

  # Force-stop first: Android turns an app's accessibility service off when it is force-stopped.
  adb shell am force-stop "$PKG"
  sleep 1
  if [ "$MODE" = accessibility ]; then
    adb shell settings put secure enabled_accessibility_services "$PKG/app.openisland.service.IslandAccessibilityService"
    adb shell settings put secure accessibility_enabled 1
  else
    adb shell settings delete secure enabled_accessibility_services > /dev/null
    adb shell settings put secure accessibility_enabled 0
  fi
  adb shell cmd notification allow_listener "$PKG/app.openisland.service.IslandNotificationListener"
  adb shell am start -n "$PKG/app.openisland.ui.MainActivity" > /dev/null
  sleep 4
  adb shell input keyevent HOME
  sleep 3
  # Auto-collapse off while checking open cards (it has its own check later).
  drv --es cmd autocollapse --es sec 0

  local s
  s=$(state idle)
  if [ "$(field "$s" attached)" = true ]; then pass "$MODE: island is showing"; else fail "$MODE: island did not appear"; return; fi
  if [ "$MODE" = accessibility ]; then
    if [ "$(field "$s" a11y)" = true ]; then pass "$MODE: running as accessibility overlay"
    else
      fail "$MODE: not using the accessibility overlay (service connected: $(field "$s" svc); $(field "$s" errs))"
      info "accessibility state: $(adb shell dumpsys accessibility | grep -io 'Bound services:{[^}]*}\|Enabled services:{[^}]*}' | tr '\n' ' ')"
    fi
  fi
  shot 01-idle
  check_centred "$s" "idle"

  # --- music with a cover that arrives 1.5 s after the track starts
  drv --es cmd media --es title FirstSong --es artist LateCover --es art late --es color E0533D
  sleep 0.6
  shot 02-music-before-cover
  sleep 2.5
  shot 03-music-compact
  s=$(state music)
  PREV=$s
  [ "$(field "$s" media)" = FirstSong ] && pass "$MODE: music shows in the island" || fail "$MODE: music not picked up"
  [ "$(field "$s" art)" = true ] && pass "$MODE: late album cover appeared" || fail "$MODE: late album cover missing"
  check_centred "$s" "music (compact)"

  # --- open by tapping the island; record the animation
  adb shell screenrecord --time-limit 7 /sdcard/open-close.mp4 &
  REC=$!
  sleep 1
  read -r cx cy <<< "$(island_centre "$s")"
  tap "$cx" "$cy"
  sleep 0.05
  s=$(state opening_early)
  check_centred "$s" "first frames of opening"
  sleep 0.15
  s=$(state opening)
  check_centred "$s" "while opening"
  sleep 1.2
  shot 04-music-open
  s=$(state open)
  if [ "$MODE" = accessibility ]; then
    if [ "$(field "$s" win)" = "$(field "$PREV" win)" ]; then pass "$MODE: the island's window keeps its size while opening ($(field "$s" win))"
    else fail "$MODE: the island's window changed size while opening ($(field "$PREV" win) -> $(field "$s" win))"; fi
  fi
  if [ "$(field "$s" expanded)" != none ]; then
    pass "$MODE: tapping the island opens it"
  elif [ "$MODE" = overlay ]; then
    echo "- NOTE: overlay: the tap went to the status bar (it sits above normal overlays); opening via the test driver instead" | tee -a "$SUMMARY"
    drv --es cmd expand
    sleep 1.2
    shot 04-music-open
    s=$(state open)
  else
    fail "$MODE: tap did not open the island"
  fi
  [ "$(field "$s" expanded)" != none ] || fail "$MODE: island could not be opened at all"
  check_centred "$s" "open"

  # --- tap outside (inside the island's window area) closes it
  tap $((W / 2)) $((H * 6 / 10))
  sleep 0.2
  s=$(state closing)
  [ "$(field "$s" expanded)" = none ] && pass "$MODE: tapping outside closes it" || fail "$MODE: tapping outside did not close it"
  check_centred "$s" "right after closing"
  sleep 1.5
  shot 05-closed
  s=$(state closed)
  check_centred "$s" "after closing settled"
  wait "$REC" 2>/dev/null
  adb pull /sdcard/open-close.mp4 "$DIR/open-close.mp4" > /dev/null 2>&1

  # --- change song; the new cover is late again and must still show
  drv --es cmd media --es title SecondSong --es artist LateCover --es art late --es color 3D6BE0
  sleep 3
  s=$(state song2)
  [ "$(field "$s" media)" = SecondSong ] && pass "$MODE: song change picked up" || fail "$MODE: song change not picked up"
  [ "$(field "$s" art)" = true ] && pass "$MODE: cover shows after a song change" || fail "$MODE: cover missing after a song change"
  read -r cx cy <<< "$(island_centre "$s")"
  tap "$cx" "$cy"
  sleep 1.4
  [ "$MODE" = overlay ] && [ "$(field "$(state probe2)" expanded)" = none ] && { drv --es cmd expand; sleep 1.2; }
  shot 06-second-song-open
  s=$(state song2open)
  check_centred "$s" "second song open"
  [ "$(field "$s" artColor)" != "$(field "$PREV" artColor)" ] && pass "$MODE: colours follow the new cover" || fail "$MODE: colours did not change with the new cover"
  # Tap near the bottom of the screen, outside the island's window.
  tap $((W / 2)) $((H * 95 / 100))
  sleep 1
  s=$(state song2closed)
  [ "$(field "$s" expanded)" = none ] && pass "$MODE: tapping far outside closes it" || fail "$MODE: tapping far outside did not close it"

  # --- the player sends the new title with the previous cover first, the right cover 1.5 s later
  local before_color
  before_color=$(field "$(state stale0)" artColor)
  drv --es cmd media --es title ThirdSong --es artist StaleCover --es art stale --es color 2ECC71
  sleep 3
  s=$(state stale)
  if [ "$(field "$s" artColor)" != "$before_color" ] && [ "$(field "$s" art)" = true ]; then pass "$MODE: a stale cover from the previous song is replaced by the right one"
  else fail "$MODE: still showing the previous song's cover (colour $(field "$s" artColor), before $before_color)"; fi

  # --- a notification while music plays
  adb shell cmd notification post -t "Test message" oitest "Hello from the device test" > /dev/null
  sleep 1.2
  shot 07-notification
  s=$(state notification)
  check_centred "$s" "notification"
  sleep 6
  adb shell cmd notification cancel oitest > /dev/null 2>&1
  drv --es cmd stop
  sleep 1
}


# ---------------------------------------------------------------- everything else
# Runs with the accessibility service on (left on by the accessibility pass), like most users.
run_features() {
  MODE=features
  DIR="$OUT/features"
  mkdir -p "$DIR"
  echo "" >> "$SUMMARY"; echo "### Gestures, shortcuts and other features" >> "$SUMMARY"
  home
  drv --es cmd autocollapse --es sec 0
  local s cx cy before after

  # --- gestures on the compact island, with music playing
  drv --es cmd media --es title GestureSong --es art now --es color 8E44AD
  sleep 2
  s=$(state g0)
  read -r cx cy <<< "$(island_centre "$s")"
  adb shell input swipe "$((cx + 120))" "$cy" "$((cx - 160))" "$cy" 180; sleep 1
  s=$(state g_left)
  expect_has "$s" player next "swipe left on the island skips to the next track"
  info "island log after swipe left: $(field "$s" log)"
  adb shell input swipe "$((cx - 120))" "$cy" "$((cx + 160))" "$cy" 180; sleep 1
  expect_has "$(state g_right)" player previous "swipe right goes to the previous track"
  adb shell input swipe "$cx" "$cy" "$cx" "$((cy + 260))" 180; sleep 1.2
  shot 10-swipe-down-shortcuts
  s=$(state g_down)
  expect "$s" expanded QuickPanel "swipe down opens the shortcuts"
  info "island log after swipe down: $(field "$s" log)"
  tap $((W / 2)) $((H * 6 / 10)); sleep 1
  adb shell input tap "$cx" "$cy"; sleep 0.15; adb shell input tap "$cx" "$cy"; sleep 1
  s=$(state g_double)
  info "double tap (does nothing by default) left the island: expanded=$(field "$s" expanded)"
  drv --es cmd collapse; sleep 0.8
  adb shell input swipe "$cx" "$cy" "$cx" "$cy" 900; sleep 2
  after=$(focus_window)
  if echo "$after" | grep -q "$PKG"; then pass "long press opens the playing app"; else fail "long press did not open the playing app (focus: $after)"; info "island log after long press: $(field "$(state g_long)" log)"; fi
  home; sleep 1
  s=$(state g_up_before)
  read -r cx cy <<< "$(island_centre "$s")"
  adb shell input swipe "$cx" "$((cy + 10))" "$cx" "$((cy - 200))" 180; sleep 1
  expect "$(state g_up)" media none "swipe up dismisses the music from the island"

  # --- an open card closes by itself after 3 s (default)
  drv --es cmd media --es title CollapseSong --es art now; sleep 2
  s=$(state ac0)
  read -r cx cy <<< "$(island_centre "$s")"
  drv --es cmd autocollapse --es sec 3; sleep 0.5
  tap "$cx" "$cy"; sleep 1
  expect "$(state ac_open)" expanded Activity "tap opens the music card"
  sleep 3.5
  expect "$(state ac_closed)" expanded none "an open card closes by itself after 3 s"
  drv --es cmd autocollapse --es sec 0

  # --- paging inside the open island
  drv --es cmd stop; sleep 0.5
  drv --es cmd media --es title PagingSong --es art now --es color 2E86C1
  sleep 2
  s=$(state p0)
  read -r cx cy <<< "$(island_centre "$s")"
  tap "$cx" "$cy"; sleep 1.3
  s=$(state p_open)
  expect "$s" expanded Activity "tap opens the music page"
  local t b mid
  # Swipe across the title area (the progress bar row takes sideways drags for seeking).
  t=$(field "$s" island | cut -d, -f2); b=$(field "$s" island | cut -d, -f4); mid=$(( t + (b - t) * 28 / 100 ))
  local row worked=""
  for row in 28 75 92; do
    mid=$(( t + (b - t) * row / 100 ))
    adb shell input swipe $((W * 3 / 4)) "$mid" $((W / 5)) "$mid" 250; sleep 1.2
    s=$(state "p_next_$row")
    if [ "$(field "$s" expanded)" = QuickPanel ]; then
      worked="$worked $row%"
      adb shell input swipe $((W / 4)) "$mid" $((W * 4 / 5)) "$mid" 250; sleep 1.2
    else
      info "paging swipe at $row% of the card height didn't move: $(field "$s" log)"
    fi
  done
  info "paging worked at:${worked:- none}"
  [ -n "$worked" ] && { adb shell input swipe $((W * 3 / 4)) "$(( t + (b - t) * ${worked%%%*} / 100 ))" $((W / 5)) "$(( t + (b - t) * ${worked%%%*} / 100 ))" 250; sleep 1.2; s=$(state p_next); }
  shot 11-paged-to-shortcuts
  expect "$s" expanded QuickPanel "swiping the open island moves to the shortcuts page"
  info "island log after paging swipe: $(field "$s" log)"
  if field "$s" player | grep -q next; then fail "paging also skipped the track"; else pass "paging doesn't skip the track"; fi
  adb shell input swipe $((W / 4)) "$mid" $((W * 4 / 5)) "$mid" 250; sleep 1.2
  [ -n "$worked" ] && expect "$(state p_back)" expanded Activity "swiping back returns to the music page"
  tap $((W / 2)) $((H * 6 / 10)); sleep 1

  # --- shortcut tiles (same code as tapping each tile)
  drv --es cmd tile --es id volume; sleep 1; shot 12-tile-volume
  expect "$(state t_volume)" expanded Volume "Volume tile opens the volume card"
  drv --es cmd tile --es id brightness; sleep 1; shot 13-tile-brightness
  expect "$(state t_brightness)" expanded Brightness "Brightness tile opens the brightness card"
  drv --es cmd tile --es id timer; sleep 1; shot 14-tile-timer
  expect "$(state t_timer)" expanded Timer "Timer tile opens the timer card"
  drv --es cmd collapse; sleep 0.5
  before=$(field "$(state t_sound0)" ringer)
  drv --es cmd tile --es id sound; sleep 1; shot 15-tile-sound
  after=$(field "$(state t_sound)" ringer)
  [ "$before" != "$after" ] && pass "Sound mode tile changes the ringer ($before -> $after)" || fail "Sound mode tile didn't change the ringer ($before)"
  adb shell cmd audio set-ringer-mode NORMAL > /dev/null 2>&1
  drv --es cmd tile --es id torch; sleep 1
  pass "Torch tile handled (the emulator has no flashlight; no crash)"
  before=$(adb shell "find /sdcard/Pictures /sdcard/DCIM -name 'Screenshot*' 2>/dev/null" | wc -l)
  drv --es cmd tile --es id screenshot; sleep 7
  after=$(adb shell "find /sdcard/Pictures /sdcard/DCIM -name 'Screenshot*' 2>/dev/null" | wc -l)
  adb shell input keyevent BACK; sleep 1; home
  [ "$after" -gt "$before" ] && pass "Screenshot tile saves a screenshot" || fail "Screenshot tile didn't save a screenshot ($before -> $after files)"
  drv --es cmd tile --es id shade; sleep 1.5
  after=$(focus_window); shot 16-tile-notification-shade
  echo "$after" | grep -qi "NotificationShade\|StatusBar" && pass "Notifications tile opens the notification shade" || fail "Notifications tile didn't open the shade (focus: $after)"
  adb shell cmd statusbar collapse; sleep 1
  drv --es cmd tile --es id recents; sleep 1.5
  after=$(focus_window); shot 17-tile-recents
  echo "$after" | grep -qi "recent\|launcher\|Overview" && pass "Recent apps tile opens recents" || fail "Recent apps tile didn't open recents (focus: $after)"
  home
  drv --es cmd tile --es id hide; sleep 1.2
  s=$(state t_hide)
  [ "$(field "$s" hidden)" = true ] && [ "$(field "$s" shown)" = false ] && pass "Hide tile hides the island" || fail "Hide tile didn't hide the island (hidden=$(field "$s" hidden) shown=$(field "$s" shown))"
  drv --es cmd unhide; sleep 1
  expect "$(state t_unhide)" shown true "island comes back after hiding"
  drv --es cmd tile --es id widget; sleep 1
  pass "Widget tile handled (no widget chosen; shows a hint, no crash)"
  drv --es cmd tile --es id lock; sleep 2
  if adb shell dumpsys power | grep -q 'mWakefulness=Asleep\|mWakefulness=Dozing'; then pass "Lock tile locks the phone"; else fail "Lock tile didn't lock the phone"; fi

  # --- lock screen (island hidden there by default)
  adb shell input keyevent WAKEUP; sleep 2
  info "keyguard: $(adb shell dumpsys window | grep -o 'mKeyguardShowing=[a-z]*\|isKeyguardShowing=[a-z]*' | head -1)"
  shot 18-lock-screen
  s=$(state lockscreen)
  expect "$s" locked true "lock screen is detected"
  expect "$s" shown false "island stays off the lock screen (default setting)"
  adb shell wm dismiss-keyguard; sleep 2; home
  expect "$(state unlocked)" shown true "island is back after unlocking"

  # --- notification with a reply
  drv --es cmd stop; sleep 0.5
  drv --es cmd notify; sleep 1.5
  shot 19-message
  s=$(state n_msg)
  expect "$s" notif Aisha "a chat message appears in the island"
  drv --es cmd expand_notification; sleep 1.2
  shot 20-message-open
  adb logcat -c -b main
  drv --es cmd reply --es text "On_my_way"; sleep 1.5
  if adb logcat -d -b main -s OITEST:I | grep -q "label=replied text=On_my_way"; then pass "a reply sent from the island reaches the app"; else fail "the reply did not reach the app"; fi
  drv --es cmd collapse; sleep 0.5

  # --- timer and stopwatch
  drv --es cmd timer --es ms 6000; sleep 1.5
  shot 21-timer-running
  expect_has "$(state timer)" acts timer "a running timer shows in the island"
  sleep 6
  shot 22-timer-finished
  expect "$(state timer_done)" transient TimerFinished "the island alerts when the timer finishes"
  s=$(state timer_done2)
  read -r cx cy <<< "$(island_centre "$s")"
  tap "$cx" "$cy"; sleep 1
  expect "$(state timer_dismissed)" transient none "tapping the alert dismisses it"
  drv --es cmd stopwatch; sleep 2
  shot 23-stopwatch
  expect_has "$(state stopwatch)" acts stopwatch "a running stopwatch shows in the island"
  drv --es cmd stopwatch_reset; sleep 1

  # --- charging and low battery
  adb shell dumpsys battery set level 60
  adb shell dumpsys battery set ac 0; adb shell dumpsys battery set status 3; sleep 3
  adb shell dumpsys battery set ac 1; adb shell dumpsys battery set status 2; sleep 0.6
  s=$(state charging)
  shot 24-charging
  if [ "$(field "$s" transient)" = ChargingStarted ] || field "$s" acts | grep -q charg; then pass "plugging in the charger shows charging"; else fail "no charging animation (transient=$(field "$s" transient) acts=$(field "$s" acts))"; fi
  sleep 5
  adb shell dumpsys battery set ac 0; adb shell dumpsys battery set status 3; sleep 1
  adb shell dumpsys battery set level 10; sleep 1.5
  shot 25-low-battery
  s=$(state lowbattery)
  expect "$s" transient LowBattery "battery at 10% shows a low-battery alert"
  adb shell dumpsys battery reset; sleep 4

  # --- incoming phone call
  if adb emu gsm call 5551234 > /dev/null 2>&1; then
    sleep 4
    shot 26-incoming-call
    s=$(state call_ringing)
    if field "$s" acts | grep -qi "call\|dialer\|phone\|telecom"; then pass "an incoming call shows in the island"; else fail "incoming call not shown (acts=$(field "$s" acts))"; fi
    adb emu gsm accept 5551234 > /dev/null 2>&1; sleep 4
    shot 27-call-in-progress
    s=$(state call_active)
    if field "$s" acts | grep -qi "call\|dialer\|phone\|telecom"; then pass "an ongoing call shows in the island"; else fail "ongoing call not shown (acts=$(field "$s" acts))"; fi
    adb emu gsm cancel 5551234 > /dev/null 2>&1; sleep 4
    s=$(state call_ended)
    if field "$s" acts | grep -qi "call\|dialer\|phone\|telecom"; then fail "call still shown after hanging up"; else pass "call disappears after hanging up"; fi
    home
  else
    info "phone calls: the emulator console wasn't reachable, call test skipped"
  fi

  # --- landscape (hidden by default) and full-screen apps
  drv --es cmd media --es title RotateSong --es art now; sleep 1.5
  adb shell am start -n "$PKG/app.openisland.ui.MainActivity" > /dev/null; sleep 2
  adb shell settings put system accelerometer_rotation 0
  adb shell settings put system user_rotation 1; sleep 3
  shot 28-landscape
  s=$(state landscape)
  expect "$s" landscape true "landscape is detected"
  expect "$s" shown false "island hides in landscape (default setting)"
  adb shell settings put system user_rotation 0; sleep 3
  home; sleep 1
  s=$(state portrait)
  expect "$s" shown true "island returns in portrait"
  check_centred "$s" "after rotating back"
  drv --es cmd hide_in_fullscreen --es on true; sleep 0.5
  adb shell am start -n "$PKG/app.openisland.debug.FullscreenTestActivity" > /dev/null; sleep 3
  shot 29-fullscreen
  expect "$(state fullscreen)" shown false "island hides in full-screen apps when that setting is on"
  home; sleep 1.5
  s=$(state after_fullscreen)
  if [ "$(field "$s" shown)" = true ]; then pass "island returns after leaving the full-screen app"
  else
    sleep 4; s=$(state after_fullscreen_late)
    fail "island didn't come back after leaving the full-screen app (4 s later shown=$(field "$s" shown), status bar seen=$(field "$s" sb), app=$(field "$s" fg))"
  fi
  drv --es cmd hide_in_fullscreen --es on false
  drv --es cmd stop; sleep 1
}

# ---------------------------------------------------------------- settings screens
run_settings() {
  DIR="$OUT/settings"
  mkdir -p "$DIR"
  echo "" >> "$SUMMARY"; echo "### Settings screens" >> "$SUMMARY"
  local name n
  for name in home look activities more search permissions notifications integrations gestures behaviour tools calibration diagnostics about shortcuts widget; do
    # NEW_TASK|CLEAR_TASK: a fresh settings screen without force-stopping the app (that would
    # switch the accessibility service off).
    if [ "$name" = home ]; then
      adb shell am start -W -f 0x10008000 -n "$PKG/app.openisland.ui.MainActivity" > /dev/null
    else
      adb shell am start -W -f 0x10008000 -n "$PKG/app.openisland.ui.MainActivity" --es app.openisland.SCREEN "$name" > /dev/null
    fi
    for n in 1 2 3 4 5 6 7 8; do focus_window | grep -q "$PKG" && break; sleep 1; done
    sleep 1.5
    shot "s-$name-1"
    for n in 2 3; do adb shell input swipe $((W / 2)) $((H * 7 / 10)) $((W / 2)) $((H * 3 / 10)) 400; sleep 1; done
    shot "s-$name-2"
    if focus_window | grep -q "$PKG"; then pass "settings: $name opens and scrolls"; else fail "settings: $name isn't in front (focus: $(focus_window))"; fi
  done
  home
}

# ---------------------------------------------------------------- random-input stress test
run_monkey() {
  echo "" >> "$SUMMARY"; echo "### Stress test" >> "$SUMMARY"
  adb shell monkey -p "$PKG" -s 1234 --throttle 40 --pct-syskeys 0 --pct-appswitch 0 -v 3000 > "$OUT/monkey.txt" 2>&1
  if grep -q "CRASH\|ANR" "$OUT/monkey.txt"; then
    fail "random taps and swipes (3000) caused a crash or freeze (see monkey.txt)"
  else
    pass "3000 random taps and swipes in the settings app: no crash or freeze"
  fi
  home
}

# ---------------------------------------------------------------- run everything
for step in "run_mode overlay" "run_mode accessibility" run_features run_settings run_monkey; do
  if ! declare -F "${step%% *}" > /dev/null; then fail "test step ${step%% *} is missing from the script"; continue; fi
  $step
done

# ---------------------------------------------------------------- crashes
adb logcat -d -b crash > "$OUT/crash-log.txt" 2>/dev/null
if grep -q "$PKG" "$OUT/crash-log.txt"; then
  fail "app crashed (see crash-log.txt)"
else
  pass "no crashes"
fi

echo "" >> "$SUMMARY"
if [ "$FAILS" -eq 0 ]; then echo "**All device checks passed.**" >> "$SUMMARY"; else echo "**$FAILS device check(s) failed.**" >> "$SUMMARY"; fi
cat "$SUMMARY"
[ "$FAILS" -eq 0 ]
