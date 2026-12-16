#!/usr/bin/env bash
# Emulator check before a release: places the widgets on a test home screen, sets the clock to moments in a
# day, taps Done, Skip and Start like a person would, opens the night check, and screenshots every step.
# Run by .github/workflows/widget-lab.yml while an emulator is booted. Pictures go to lab/.
set -uo pipefail

PKG=com.rachitratnammudaliar.target
OUT=lab
mkdir -p "$OUT"

./gradlew --no-daemon installDebug || exit 1

adb root >/dev/null 2>&1 || true
sleep 3
adb shell settings put global auto_time 0 || true
adb shell setprop persist.sys.timezone Europe/Vilnius || true
adb shell settings put global hide_error_dialogs 1 || true
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb shell appwidget grantbind --package "$PKG" --user 0 || true
adb shell cmd uimode night yes || true
adb shell am force-stop com.google.android.apps.nexuslauncher || true

# Wednesday 16 December 2026, local time.
settime() { adb shell "date 1216${1}2026.00" >/dev/null; echo "Clock: $(adb shell date)"; }

shot() { sleep 3; adb exec-out screencap -p > "$OUT/$1.png"; echo "Saved $OUT/$1.png"; }

lab() {
  adb shell am start -S -W -n "$PKG/.lab.WidgetLabActivity" >/dev/null
  sleep 7
}

# Taps the first thing on screen whose text is $1 (or starts with it).
tap() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  local xy
  xy=$(python3 - "$1" <<'PY'
import re, sys
want = sys.argv[1]
xml = open('/tmp/ui.xml', encoding='utf-8').read()
for m in re.finditer(r'<node [^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml):
    t = m.group(1).replace('&amp;', '&')
    if t == want or t.startswith(want):
        x1, y1, x2, y2 = map(int, m.groups()[1:])
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
)
  if [ -z "$xy" ]; then echo "Not found on screen: $1"; return 1; fi
  adb shell input tap $xy
  echo "Tapped $1 at $xy"
  sleep 4
}

# Sample data, the way the screenshots are taken.
settime 0700
adb shell am start -S -W -n "$PKG/.MainActivity" --ez target.demo true >/dev/null
sleep 10

settime 0745; lab; shot 01-wake
tap "✓ Done" && shot 02-after-done
tap "⏭" && shot 03-skip-dialog
tap "Later" && lab && shot 04-after-later

settime 1000; lab; shot 05-study
tap "▶ Start" && shot 06-study-running

adb shell cmd uimode night no || true
lab; shot 07-light-mode
adb shell cmd uimode night yes || true

settime 2310; lab; shot 08-night-widget
adb shell am start -W -n "$PKG/.routine.NightCheckActivity" >/dev/null
sleep 5; shot 09-night-check
adb shell input swipe 250 1300 1000 1300 300
shot 10-after-swipe-right

ls -la "$OUT"
