#!/usr/bin/env bash
# Store screenshots of Weft, run on an emulator by .github/workflows/screenshots.yml:
#   bash .github/scripts/screenshots.sh path/to/app.apk
# Turns Weft on as the keyboard (and the emulator's other keyboards off), types into the "Try it
# out" field in its settings, and saves the keyboard (suggestions, emoji, symbols, long-press
# alternates) and the settings screens as PNGs in $RUNNER_TEMP/shots. The keyboard window isn't
# in the accessibility dump, so its keys are tapped by position, worked out from the key sizes in
# layout/KeyboardSize.kt and ui/KeyFeel.kt. Steps that don't work are skipped with a warning.
set -u
APK=$1
OUT=${RUNNER_TEMP:-/tmp}/shots
mkdir -p "$OUT"
DUMP=/sdcard/ui.xml
N=0

# Prints the centre of an on-screen element as "x y". Ways to name it:
#   find_node TEXT                    text or description is exactly TEXT (the first one)
#   find_node containing TEXT         text contains TEXT
#   find_node last TEXT               the last element that is exactly TEXT
#   find_node below ANCHOR TEXT       the first TEXT lower on screen than ANCHOR
# A screen that is still animating can make the dump fail, so it tries three times.
find_node() {
  local try
  for try in 1 2 3; do
    if adb shell uiautomator dump "$DUMP" > /dev/null 2>&1 && adb exec-out cat "$DUMP" > "$OUT/ui.xml" 2> /dev/null; then
      python3 - "$OUT/ui.xml" "$@" <<'PY' && return 0
import re, sys, xml.etree.ElementTree as ET
args = sys.argv[2:]
mode = args[0] if args[0] in ("containing", "last", "below") and len(args) > 1 else "exact"
if mode != "exact":
    args = args[1:]
try:
    nodes = list(ET.parse(sys.argv[1]).iter("node"))
except ET.ParseError:
    sys.exit(1)
def box(n):
    m = re.findall(r"\d+", n.get("bounds", ""))
    return tuple(map(int, m)) if len(m) == 4 else None
def named(n, t):
    return t in (n.get("text"), n.get("content-desc"))
hits = []
floor = -1
if mode == "below":
    anchor = next((box(n) for n in nodes if named(n, args[0]) and box(n)), None)
    if anchor is None:
        sys.exit(1)
    floor, args = anchor[3], args[1:]
for n in nodes:
    b = box(n)
    if not b or b[1] < floor:
        continue
    if (args[0] in (n.get("text") or "")) if mode == "containing" else named(n, args[0]):
        hits.append(b)
if not hits:
    sys.exit(1)
x1, y1, x2, y2 = hits[-1] if mode == "last" else hits[0]
print((x1 + x2) // 2, (y1 + y2) // 2)
PY
    fi
    sleep 1
  done
  return 1
}

# Scrolls down until find_node's arguments are on screen (up to eight swipes).
scroll_to() {
  local i
  for i in 1 2 3 4 5 6 7 8; do
    find_node "$@" > /dev/null && return 0
    adb shell input swipe 540 1700 540 900 400
    sleep 1
  done
  echo "::warning title=Screenshots::Couldn't find \"$*\" after scrolling."
  return 1
}

# Taps what find_node finds; says so either way.
tap() {
  local at
  if at=$(find_node "$@"); then
    adb shell input tap $at
    echo "Tapped: $*"
    return 0
  fi
  echo "::warning title=Screenshots::Couldn't find \"$*\" on screen; skipped that step."
  return 1
}

# Saves the screen as the next numbered picture, named after what it shows.
shot() {
  demo_mode # again each time: once at the start doesn't always stick
  sleep 1
  N=$((N + 1))
  local file
  file=$(printf '%s/%02d-%s.png' "$OUT" "$N" "$1")
  adb exec-out screencap -p > "$file"
  echo "Saved $(basename "$file")"
}

# A tidy status bar, as in store pictures: full battery and signal, no notification icons. The
# clock is left real, so it agrees with any time the app shows.
demo_mode() {
  adb shell settings put global sysui_demo_allowed 1
  adb shell am broadcast -a com.android.systemui.demo -e command enter > /dev/null
  adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false > /dev/null
  adb shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4 > /dev/null
  adb shell am broadcast -a com.android.systemui.demo -e command network -e mobile show -e datatype none -e level 4 > /dev/null
  adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false > /dev/null
}

# Grants every runtime permission the app asks for, so no permission prompts get in the way.
grant_all() {
  for p in $(adb shell dumpsys package "$1" | sed -n '/requested permissions:/,/install permissions:/p' | grep -o 'android\.permission\.[A-Z_]*\|com\.android\.voicemail\.permission\.[A-Z_]*' | sort -u); do
    adb shell pm grant "$1" "$p" > /dev/null 2>&1 || true
  done
}
PKG=app.weft.keyboard
IME="$PKG/.ime.WeftKeyboardService"

adb install "$APK" || { echo "::error::Couldn't install the APK."; exit 1; }
grant_all "$PKG"
# The emulator reports a hardware keyboard, and then Android hides on-screen keyboards unless
# "Show on-screen keyboard" is on, as it is on a phone.
adb shell settings put secure show_ime_with_hard_keyboard 1
# Every other keyboard is turned off for the run (the emulator has Google's keyboard and voice
# typing), so Android can't swap one in for Weft.
use_weft() {
  adb shell ime enable "$IME" > /dev/null
  adb shell ime set "$IME" > /dev/null
  for other in $(adb shell ime list -s | tr -d '\r' | grep -v "^$IME$"); do
    adb shell ime disable "$other" > /dev/null
  done
}
use_weft

# Screen size in pixels and density, for finding keys by position.
read -r W H < <(adb shell wm size | tail -1 | sed 's/.*: //; s/x/ /' | tr -d '\r')
DENSITY=$(adb shell wm density | tail -1 | sed 's/.*: //' | tr -d '\r')
dp() { python3 -c "print(round($1 * $DENSITY / 160))"; }
NAV=$(dp 24)
ROW=$(dp 66)           # a key row at the Normal height
CLEAR=$(dp 18)         # the space below the bottom row
BOTTOM_Y=$(( H - NAV - CLEAR - ROW / 2 ))
row_y() { echo $(( BOTTOM_Y - (3 - $1) * ROW )); }  # rows 0 (top letters) to 3 (bottom)
key_x() { python3 -c "print(round($1 * $W))"; }      # a fraction of the width
echo "Screen ${W}x${H} at $DENSITY dpi; bottom row at y=$BOTTOM_Y"

# Starts over in the settings screen's "Try it out" field, with the keyboard up. The screen is
# reopened rather than the app stopped: stopping the app would stop the keyboard too, and Android
# then picks another one.
open_field() {
  adb shell input keyevent KEYCODE_BACK
  adb shell am start -W --activity-clear-task -n "$PKG/.settings.SettingsActivity" > /dev/null
  sleep 4
  for i in 1 2 3; do find_node "Type here" > /dev/null && break; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/4)) 300; sleep 1; done
  tap "Type here" && sleep 3
}

adb shell am start -W -n "$PKG/.settings.SettingsActivity" > /dev/null
sleep 5

# Check that the keyboard on screen really is Weft's before taking any pictures of it; if not,
# show why and stop.
if open_field; then
  if ! adb shell dumpsys input_method | grep -E "mCurId=" | grep -q "$PKG" ||
     ! adb shell dumpsys input_method | grep -q "mInputShown=true\|isInputViewShown=true\|mIsInputViewShown=true"; then
    echo "::error title=Screenshots::Weft isn't the keyboard on screen."
    adb shell dumpsys input_method | grep -E "mCurMethodId|mCurId|mEnabled|Shown" | head -20
    adb logcat -d -b crash | tail -60
    adb shell settings get secure default_input_method
    adb shell settings get secure enabled_input_methods
    adb logcat -d | grep -i -E "weft|InputMethodManager|InputMethodUtils|ImeTracker|AndroidRuntime" | grep -v AccessibilityNodeInfoDumper | tail -120
    exit 1
  fi
  shot keyboard
  adb shell input text "See%syou%slat"
  sleep 3
  shot suggestions
  adb shell input keyevent KEYCODE_MOVE_END
  for i in $(seq 1 20); do adb shell input keyevent KEYCODE_DEL; done
  adb shell input text "Want%sto%sget%spizza"
  sleep 3
  shot emoji-suggestion
  # The bottom row is ?123 (1.5), comma, emoji, space (4), period, enter (1.5); on the emoji and
  # symbol pages the first key goes back to the letters.
  adb shell input tap "$(key_x 0.30)" "$(row_y 3)"
  sleep 8
  shot emoji
  adb shell input tap "$(key_x 0.075)" "$(row_y 3)"
  sleep 2
  adb shell input tap "$(key_x 0.075)" "$(row_y 3)"
  sleep 2
  shot symbols
  adb shell input tap "$(key_x 0.075)" "$(row_y 3)"
  sleep 2
  # Long-press "e" (third key of the top row) for its accented letters.
  adb shell input swipe "$(key_x 0.25)" "$(row_y 0)" "$(key_x 0.25)" "$(row_y 0)" 4000 &
  sleep 2
  shot alternates
  wait
fi

adb shell input keyevent KEYCODE_BACK
adb shell am start -W --activity-clear-task -n "$PKG/.settings.SettingsActivity" > /dev/null
sleep 4
if tap Typing; then
  sleep 3
  shot settings-typing
fi

adb shell cmd uimode night yes
sleep 2
if open_field; then
  adb shell input text "On%smy%sway,%ssee%syou%s"
  sleep 3
  shot keyboard-dark
fi
adb shell cmd uimode night no

ls -la "$OUT"/*.png
