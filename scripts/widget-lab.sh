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
checks=0
failed=0

# Device tests uninstall their app on completion. Installing in the same Gradle
# invocation can race that cleanup, leaving the launcher instead of Target.
./gradlew --no-daemon :app:connectedDebugAndroidTest || exit 1
adb install -r -t app/build/outputs/apk/debug/app-debug.apk || exit 1
adb shell pm path "$PKG" | grep -q '^package:' || { echo "Target not installed"; exit 1; }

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
settime27() { adb shell "date ${1}2027.00" >/dev/null; echo "== Clock: $(adb shell date)"; }
# Types text into the focused field (spaces as %s).
typetext() { adb shell input text "$(echo "$1" | sed 's/ /%s/g')"; sleep 2; }
shot() { sleep 2; N=$((N + 1)); local f; f=$(printf "%s/%02d-%s.png" "$OUT" "$N" "$1"); adb exec-out screencap -p > "$f"; echo "Saved $f"; }
lab() { adb shell am start -S -W -n "$PKG/.lab.WidgetLabActivity" "$@" >/dev/null; sleep 5; }
app() { adb shell am start -S -W -n "$PKG/.MainActivity" --es target.screen "$1" >/dev/null; sleep 5; }
shade() { adb shell cmd statusbar expand-notifications; sleep 3; shot "$1"; adb shell cmd statusbar collapse; sleep 1; }
unlock() { adb shell input keyevent KEYCODE_SLEEP; sleep 2; adb shell input keyevent KEYCODE_WAKEUP; sleep 1; adb shell wm dismiss-keyguard || true; sleep 2; }
scroll() { adb shell input swipe 540 1700 540 600 400; sleep 2; }

# Inspect a fresh hierarchy for each action. Never reuse a previous screen.
locate() {
  adb shell rm -f /sdcard/ui.xml
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || return 1
  adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1 || return 1
  python3 - "$1" <<'FIND'
import re, sys, xml.etree.ElementTree as ET
want = sys.argv[1]
nodes = []
for node in ET.parse('/tmp/ui.xml').iter('node'):
    b = list(map(int, re.findall(r'-?[0-9]+', node.get('bounds',''))))
    if len(b)!=4 or b[2]<=b[0] or b[3]<=b[1]: continue
    for attr in ['text','content-desc']:
        t=node.get(attr,'')
        if want in t:
            nodes.append((0 if t==want else 1 if t.startswith(want) else 2,b))
if not nodes: sys.exit(1)
x,y,r,d=min(nodes,key=lambda n:n[0])[1]
print((x+r)//2,(y+d)//2)
FIND
}
check() {
  local xy
  checks=$((checks+1))
  if ! xy=$(locate "$2") && ! xy=$(locate "$2"); then
    echo "FAIL $1: $2"
    failed=$((failed+1))
    shot "failure-$checks"
    return 1
  fi
  if [[ $1 == tap ]]; then
    adb shell input tap $xy || { failed=$((failed+1)); return 1; }
    sleep 3
  fi
  echo "PASS $1: $2"
}
tap() { check tap "$1"; }
expect() { check visible "$1"; }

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
tap "Class cancelled" && lab && shot wed-1420-maths-cancelled

settime 12161700
lab; shot wed-1700-java-soon
tap "✓ Done" && shot wed-1700-java-attended-no-restart

settime 12161830
lab; shot wed-1830-during-java-after-answer

settime 12161940
lab; shot wed-1940-after-java
tap "✓ Done" && shot wed-1940-after-notes-done
tap "⏭" && shot wed-1940-skip-menu-for-gym
tap "Something important came up" && shot wed-1940-after-gym-excused
tap "✓ Done" && shot wed-1940-after-family-done

settime 12162240
lab; shot wed-2240-night-prayer
adb shell cmd uimode night no || true
lab; shot wed-2240-light-mode
adb shell cmd uimode night yes || true

app settings; shot settings-1
tap "Appearance"; expect "Mint dark"; expect "Rose dark"; shot appearance
adb shell input keyevent KEYCODE_BACK; sleep 2
tap "Reminders"; expect "Reliability check"; shot reminder-controls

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

# ---- Friday 18 December: a planned rest day (3.5) ----
settime 12180905
app focus; shot fri-0905-focus-rest-day
lab; shot fri-0905-widget-rest-pray
tap "Prayed" && shot fri-0905-widget-rest-free
app today; shot fri-0905-today-rest
settime 12181830
lab; shot fri-1830-widget-rest-family
tap "Called" && shot fri-1830-after-called
settime 12182240
lab; shot fri-2240-rest-night-prayer
settime 12182310
lab; shot fri-2310-rest-night-check-widget
shade fri-2310-rest-night-notification

# ---- Saturday 19 December: rest day, a bonus tick ----
settime 12191100
lab; shot sat-1100-widget-rest
tap "Prayed"; lab; tap "Bonus tick"; expect "Back to now"; sleep 4; shot sat-1100-bonus-opens-today

# ---- Sunday 20 December: exam focus starts ----
settime 12200750
unlock
app focus; shot sun-0750-focus-exam-focus
expect "Start studying"; shot sun-0750-focus-exam-top
tap "Choose today" && shot sun-0750-exam-home-topics && tap "Choose subject and topic" && shot sun-0750-topic-dialog && tap "Data Management Technology" && tap "Topic" && { typetext "SQL joins"; adb shell input keyevent KEYCODE_BACK; sleep 1; tap "Add"; expect "SQL joins"; shot sun-0750-topic-added; }
lab; shot sun-0750-widget-exam-wake
tap "✓ Done"; if locate "✓ Done" >/dev/null; then tap "✓ Done"; fi
expect "Study"; shot sun-0750-after-pray-study-with-topic
settime 12201000
lab; tap "▶" && shot sun-1000-study-started
settime 12201315
lab; shot sun-1315-study-running
tap "■" && shot sun-1315-study-stopped
app focus; shot sun-1315-exam-home-after-study
tap "Start studying" && shot sun-1315-exam-home-timer-on
tap "Stop" && shot sun-1315-exam-home-timer-off
settime 12201700
lab; shot sun-1700-study
tap "▶" && shot sun-1700-study-timer
settime 12201735
lab; tap "■" && shot sun-1735-study-stopped
settime 12201740
lab; shot sun-1740-next
tap "⏭" && shot sun-1740-skip-dialog
tap "Not needed, staying home" && shot sun-1740-swaps
tap "Not now"; sleep 2
lab; shot sun-1740-after-not-needed
settime 12201905
lab; shot sun-1905-family
expect "Call Mom"
tap "⏭" && shot sun-1905-family-skip-only-must-options
tap "Later" && lab && shot sun-1905-family-later
settime 12202015
lab; shot sun-2015-family-back
tap "✓ Done" && shot sun-2015-family-done
settime 12201805
app focus; shade sun-1805-notifications

# ---- Monday 25 January: a focus day ----
settime27 01250900
unlock
app focus; shot mon-0900-focus
tap "Focus on 1" && shot mon-0900-focus-picker
tap "Self-study, 4 h" && tap "Lithuanian (Mondly)" && shot mon-0900-picked-two
tap "Start focus" && shot mon-0900-focus-day
lab; shot mon-0900-widget-focus-day
app history; expect "Back to now"; shot mon-0900-today-focus-day
app focus; expect "Change focus"; tap "End focus" && shot mon-0900-focus-ended

# ---- Tuesday 22 December: make today a rest day from the widget, then take it back ----
settime 12221030
unlock
lab; shot tue-1030-widget
tap "✓ Done"; tap "⏭" && shot tue-1030-skip-menu
tap "Make today a rest day" && lab && shot tue-1030-widget-now-rest
app focus; shot tue-1030-focus-rest
tap "Undo rest day" && shot tue-1030-rest-undone
lab; shot tue-1030-widget-after-undo

# ---- Wednesday 23 December: a lesson weekday in exam focus, classes stay off ----
settime 12231445
unlock
lab; tap "✓ Done"; shot wed23-1445-no-maths-in-exam-focus

# ---- Tuesday 19 January 2027: exam focus is over ----
settime27 01190900
app focus; shot jan19-0900-focus-after-exams
tap "Full day & history"; expect "Back to now"; tap "Back to now"
app courses; tap "Topics & study timer"; expect "Study focus"
tap "Goals"; expect "Long-term"; expect "Set a yearly study goal"
tap "Insights"; expect "Life score"
adb shell settings put system font_scale 1.6
app focus; expect "Full day & history"; shot large-text
settime27 01030900
app focus; expect "Start studying"; shot exam-large-text
settime27 01190900
adb shell settings put system font_scale 1.0
lab; shot jan19-0900-widget-after-exams
settime 12201200

# ---- Every tab ----
for s in focus insights today courses goals; do app "$s"; shot "tab-$s"; done
app insights; expect "so far"; tap "Compare all six areas"; expect "Hide radar"; shot tab-radar
scroll; shot tab-insights-skips
app today; scroll; shot tab-today-scrolled

adb logcat -d | grep -B2 -A25 "FATAL EXCEPTION" > "$OUT/crashes.txt" || true
adb logcat -d -s AndroidRuntime:E > "$OUT/runtime-errors.txt" || true
echo "Crashes:"; cat "$OUT/crashes.txt" | head -60
ls -la "$OUT"


if [[ -s "$OUT/crashes.txt" || -s "$OUT/runtime-errors.txt" ]]; then
  echo "Android runtime errors"
  exit 1
fi
echo "Lab: $((checks-failed)) of $checks checks passed, $failed failed"
[[ $failed -eq 0 && $checks -ge 40 ]]
