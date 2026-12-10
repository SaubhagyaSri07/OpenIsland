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
drv() { adb shell am broadcast -n "$PKG/app.openisland.debug.TestDriver" "$@" > /dev/null; }
shot() { adb exec-out screencap -p > "$DIR/$1.png"; }
tap() { adb shell input tap "$1" "$2"; }

# Prints the OITEST state line for a label, e.g. "label=open attached=true ... island=12,0,1068,500".
state() {
  adb logcat -c
  drv --es cmd dump --es label "$1"
  sleep 0.4
  local line
  line=$(adb logcat -d -s OITEST:I | grep "label=$1 " | tail -1 | sed 's/.*OITEST: //')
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
adb shell appops set "$PKG" SYSTEM_ALERT_WINDOW allow
adb shell cmd notification allow_listener "$PKG/app.openisland.service.IslandNotificationListener"
adb logcat -c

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

  local s
  s=$(state idle)
  if [ "$(field "$s" attached)" = true ]; then pass "$MODE: island is showing"; else fail "$MODE: island did not appear"; return; fi
  [ "$MODE" = accessibility ] && { [ "$(field "$s" a11y)" = true ] && pass "$MODE: running as accessibility overlay" || fail "$MODE: not using the accessibility overlay"; }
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
  sleep 0.25
  s=$(state opening)
  check_centred "$s" "while opening"
  sleep 1.2
  shot 04-music-open
  s=$(state open)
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

run_mode overlay
run_mode accessibility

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
