#!/usr/bin/env bash
# Store screenshots of Weft, run on an emulator by .github/workflows/screenshots.yml:
#   bash .github/scripts/screenshots.sh path/to/app.apk
# Turns Weft on as the keyboard, types into the "Try it out" field in its settings, and saves
# the keyboard (suggestions, emoji, symbols, long-press alternates) and the settings screens as
# PNGs in $RUNNER_TEMP/shots. The keyboard window isn't in the accessibility dump, so its keys
# are tapped by position, worked out from the key sizes in layout/KeyboardSize.kt and
# ui/KeyFeel.kt. Steps that don't work are skipped with a warning.
set -u
APK=$1
OUT=${RUNNER_TEMP:-/tmp}/shots
mkdir -p "$OUT"
DUMP=/sdcard/ui.xml
N=0

# Prints the centre of the first on-screen element whose text or description is exactly $1 (or,
# with "containing TEXT", whose text contains TEXT), as "x y".
find_node() {
  adb shell uiautomator dump "$DUMP" > /dev/null 2>&1 || return 1
  adb exec-out cat "$DUMP" > "$OUT/ui.xml" 2> /dev/null || return 1
  python3 - "$OUT/ui.xml" "$@" <<'PY'
import re, sys, xml.etree.ElementTree as ET
path, mode = sys.argv[1], sys.argv[2]
try:
    nodes = list(ET.parse(path).iter("node"))
except ET.ParseError:
    sys.exit(1)
for n in nodes:
    m = re.findall(r"\d+", n.get("bounds", ""))
    if len(m) != 4:
        continue
    x1, y1, x2, y2 = map(int, m)
    hit = (sys.argv[3] in (n.get("text") or "")) if mode == "containing" else mode in (n.get("text"), n.get("content-desc"))
    if hit:
        print((x1 + x2) // 2, (y1 + y2) // 2); sys.exit(0)
sys.exit(1)
PY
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
adb shell ime enable "$IME"
adb shell ime set "$IME"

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

# Starts over in the settings screen's "Try it out" field, with the keyboard up.
open_field() {
  adb shell am force-stop "$PKG"
  adb shell am start -W -n "$PKG/.settings.SettingsActivity" > /dev/null
  sleep 4
  for i in 1 2 3; do find_node "Type here" > /dev/null && break; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/4)) 300; sleep 1; done
  tap "Type here" && sleep 3
}

demo_mode
adb shell am start -W -n "$PKG/.settings.SettingsActivity" > /dev/null
sleep 5
shot settings

if open_field; then
  shot keyboard
  adb shell input text "See%syou%slat"
  sleep 3
  shot suggestions
  adb shell input keyevent KEYCODE_MOVE_END
  for i in $(seq 1 20); do adb shell input keyevent KEYCODE_DEL; done
  adb shell input text "Pizza%stonight%s"
  sleep 1
  adb shell input keyevent KEYCODE_DEL
  sleep 3
  shot emoji-suggestion
  # Long-press "e" (third key of the top row) for its accented letters.
  adb shell input swipe "$(key_x 0.25)" "$(row_y 0)" "$(key_x 0.25)" "$(row_y 0)" 1200 &
  sleep 0.9
  shot alternates
  wait
  sleep 1
  # The emoji key: the bottom row is ?123 (1.5), comma, emoji, space (4), period, enter (1.5).
  adb shell input tap "$(key_x 0.30)" "$(row_y 3)"
  sleep 3
  shot emoji
  adb shell input tap "$(key_x 0.30)" "$(row_y 3)"
  sleep 2
  adb shell input tap "$(key_x 0.075)" "$(row_y 3)"
  sleep 2
  shot symbols
fi

adb shell am force-stop "$PKG"
adb shell am start -W -n "$PKG/.settings.SettingsActivity" > /dev/null
sleep 4
if tap Typing; then
  sleep 3
  shot settings-typing
  adb shell input keyevent KEYCODE_BACK
  sleep 2
fi
if tap "Keys and feel"; then
  sleep 3
  shot settings-keys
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
