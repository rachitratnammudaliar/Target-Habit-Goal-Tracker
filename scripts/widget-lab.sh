#!/usr/bin/env bash
# Emulator check before a release: uses Target the way a person would across a few real days. The widgets sit
# on a test home screen; the clock is moved through the day; Done, Skip, Later, Rest day, the study timer, the
# night check, settings and every tab are used; notifications are opened. Each step is screenshotted to lab/,
# and any crash is written to lab/crashes.txt. Run by .github/workflows/widget-lab.yml.
set -uo pipefail

PKG=com.rachitratnammudaliar.target
OUT=lab
mkdir -p "$OUT"
N=0

./gradlew --no-daemon installDebug || exit 1

adb root >/dev/null 2>&1 || true
sleep 3
adb logcat -c || true
adb shell settings put global auto_time 0 || true
adb shell setprop persist.sys.timezone Europe/Vilnius || true
adb shell settings put global hide_error_dialogs 1 || true
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb shell appops set "$PKG" GET_USAGE_STATS allow || true
adb shell appwidget grantbind --package "$PKG" --user 0 || true
adb shell cmd uimode night yes || true
adb shell am force-stop com.google.android.apps.nexuslauncher || true

# settime MMDDhhmm, local time, 2026.
settime() { adb shell "date ${1}2026.00" >/dev/null; echo "== Clock: $(adb shell date)"; }
shot() { sleep 3; N=$((N + 1)); local f; f=$(printf "%s/%02d-%s.png" "$OUT" "$N" "$1"); adb exec-out screencap -p > "$f"; echo "Saved $f"; }
lab() { adb shell am start -S -W -n "$PKG/.lab.WidgetLabActivity" "$@" >/dev/null; sleep 8; }
app() { adb shell am start -S -W -n "$PKG/.MainActivity" --es target.screen "$1" >/dev/null; sleep 8; }
shade() { adb shell cmd statusbar expand-notifications; sleep 3; shot "$1"; adb shell cmd statusbar collapse; sleep 1; }
unlock() { adb shell input keyevent KEYCODE_SLEEP; sleep 2; adb shell input keyevent KEYCODE_WAKEUP; sleep 1; adb shell wm dismiss-keyguard || true; sleep 2; }
scroll() { adb shell input swipe 540 1700 540 600 400; sleep 2; }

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
  if [ -z "$xy" ]; then echo "!! Not found on screen: $1"; return 1; fi
  adb shell input tap $xy
  echo "Tapped $1 at $xy"
  sleep 4
}

# ---- Wednesday 16 December: a lesson day (Maths 14:30, Java 17:05) ----
settime 12160650
adb shell am start -S -W -n "$PKG/.MainActivity" --ez target.demo true >/dev/null
sleep 10
lab --ez lab.seed true; shot wed-0650-before-wake

settime 12160742
unlock
app focus; shot wed-0742-focus-after-first-unlock
lab; shot wed-0742-widget-after-unlock
tap "✓ Done" && shot wed-0742-after-done-no-restart

settime 12160900
lab; shot wed-0900-morning-lecture
settime 12161015
lab; shot wed-1015-gap-before-maths
tap "▶" && shot wed-1015-study-started
settime 12161145
lab; shot wed-1145-study-running-1h30
tap "■" && shot wed-1145-study-stopped

settime 12161200
lab; shot wed-1200-noon
tap "⏭" && shot wed-1200-skip-dialog
tap "Later" && lab && shot wed-1200-after-later

settime 12161420
lab; shot wed-1420-maths-soon
tap "⏭" && shot wed-1420-skip-dialog-class
tap "Cancelled or skipped" && lab && shot wed-1420-maths-cancelled

settime 12161700
lab; shot wed-1700-java-soon
tap "✓ Done" && shot wed-1700-java-attended-no-restart

settime 12161830
lab; shot wed-1830-during-java-after-answer

settime 12161940
lab; shot wed-1940-after-java
tap "✓ Done" && shot wed-1940-after-notes-done
tap "⏭" && shot wed-1940-skip-menu-for-gym
tap "Rest day" && shot wed-1940-after-rest-day
tap "✓ Done" && shot wed-1940-after-family-done

settime 12162240
lab; shot wed-2240-night-prayer
adb shell cmd uimode night no || true
lab; shot wed-2240-light-mode
adb shell cmd uimode night yes || true

app settings; shot settings-1
for i in 1 2 3 4 5 6 7 8; do scroll; shot "settings-$((i + 1))"; done

settime 12162310
lab; shot wed-2310-night-widget
shade wed-2310-notifications
adb shell am start -W -n "$PKG/.routine.NightCheckActivity" >/dev/null
sleep 5; shot night-check-start
adb shell input swipe 200 1000 1000 1000 300; sleep 2; shot night-check-swiped-right
adb shell input swipe 1000 1000 100 1000 300; sleep 2; shot night-check-swiped-left
adb shell input swipe 540 1300 540 300 300; sleep 2; shot night-check-swiped-up
tap "Missed" && shot night-check-tapped-missed
for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14; do adb shell input swipe 200 1000 1000 1000 300; sleep 2; done
shot night-check-end

settime 12170130
lab; shot thu-0130-still-last-night

# ---- Thursday 17 December: the morning after ----
settime 12170750
unlock
app focus; shot thu-0750-focus
shade thu-0750-notifications-bedtime
lab; shot thu-0750-widget

# ---- Friday 18 December: no lessons ----
settime 12180905
app focus; shade fri-0905-notifications-self-study
lab; shot fri-0905-widget-free-day

# ---- Sunday 20 December evening: timetable check, exam question ----
settime 12201805
app focus; shade sun-1805-notifications
lab; shot sun-1805-widget-weekend

# ---- Every tab ----
for s in focus insights today courses goals; do app "$s"; shot "tab-$s"; done
app today; scroll; shot tab-today-scrolled

adb logcat -d | grep -B2 -A25 "FATAL EXCEPTION" > "$OUT/crashes.txt" || true
adb logcat -d -s AndroidRuntime:E > "$OUT/runtime-errors.txt" || true
echo "Crashes:"; cat "$OUT/crashes.txt" | head -60
ls -la "$OUT"
