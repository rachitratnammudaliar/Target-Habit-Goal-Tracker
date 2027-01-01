# Target – Habit & Goal Tracker

## 4.1.0

Android · A new layout for regular days and exam weeks.

- Exam focus shows the next exam, study progress, timer and topic in one place. Tap anywhere on an essential task to mark or undo it.
- Add is in the top bar, clear of the task list. Settings now opens by topic, with history controls in a separate section.
- Open Study for a semester overview, Goals for yearly planning and Insights for the year so far. The six-area radar opens on demand.
- Mint replaces the old default dark and light palettes. For the previous colours choose Settings → Appearance → Rose dark or Rose light. Other saved palettes stay selected.


## 4.0.0

Android · Today puts the next action first. Full day & history keeps date navigation and detailed logging. Expand individual areas or see them all. Your targets, grades and history stay on this phone.

- Open Study for topics and the study timer. Set an annual course study goal and see the daily pace for your remaining hours. Weekly study goals also suggest a daily pace.
- See progress since January and a seven-day comparison in Insights. After a difficult day, start with one priority.
- Larger controls, labeled widget actions and fewer reminders for targets set aside by the daily plan.
- Four default tabs share one Today destination. Existing home and tab preferences are retained.


**An offline tracker for your daily targets, your long-term goals and your grades. Android first; the iPhone version is still 1.2.**

🌐 **[rachitratnammudaliar.github.io/Target-Habit-Goal-Tracker](https://rachitratnammudaliar.github.io/Target-Habit-Goal-Tracker/)**

Wake up by 7:00. At the library by 9:00. Run 10 km, at least 2. Get an 8 or better in every course. Target tracks **physical daily targets** and **academic progress** together: each day every target is done, partly done, missed or skipped; each course has its own grading table, and the app tells you exactly what you need on the rest. Your data never leaves your phone: no internet, no account, no cloud, no ads and no tracking.

<p>
  <img src="docs/screenshots/home.png" width="190" alt="Today: progress ring, last 7 days, targets with five status shapes">
  <img src="docs/screenshots/course.png" width="190" alt="A course: grade so far, what you need for 10 and for the floor, and the working">
  <img src="docs/screenshots/week.png" width="190" alt="Week: done per day, last 6 weeks, hit rate per target">
  <img src="docs/screenshots/goals.png" width="190" alt="Goals worked out from courses and targets">
</p>

## Install

Download from **[Releases](../../releases/latest)**. Target isn't in an app store yet, so your phone asks you to confirm the first time.

| Device | File | Requires |
|---|---|---|
| Android | `Target-x.y.z-Android.apk` | Android 8.0+ |
| iPhone, iPad | `Target-1.2.0-iOS.ipa` from [release 1.2.0](../../releases/tag/v1.2.0) | iOS 16+, installed with a sideloading tool. Versions after 1.2.0 aren't on iPhone yet |

<details>
<summary><b>Android</b></summary>

1. Download the APK on your phone and open it. If Android asks, allow your browser or Files app to **install unknown apps**.
2. If Play Protect warns about an unknown developer, tap **More details → Install anyway**.
3. **Samsung Galaxy (One UI 6+):** if the install is blocked, turn off **Settings → Security and privacy → Auto Blocker**, install, then turn it back on.

Updates install over the old version and keep your data: 2.0 updates 1.x's database in place.
</details>

<details>
<summary><b>iPhone and iPad</b></summary>

1. On a Windows PC or Mac, install **[Sideloadly](https://sideloadly.io)** or **[AltStore](https://altstore.io)**.
2. Connect your iPhone, drag in `Target-1.2.0-iOS.ipa`, and sign in with your Apple ID.
3. On the iPhone, open **Settings → General → VPN & Device Management**, tap your Apple ID and choose **Trust**. Also turn on **Settings → Privacy & Security → Developer Mode**.

With a free Apple ID the app must be refreshed every 7 days (AltStore does this automatically).
</details>

## Set up reminders so they arrive (Android)

Open **Settings → Reliability check**. It looks at three things and has a button to fix each:

| Check | Why |
|---|---|
| Notifications | Android 13+ asks once; without it there are no reminders or lesson prompts |
| Alarms at the exact minute | Android 12+ asks; without it reminders can come a few minutes late |
| Battery: Unrestricted | Otherwise Android may delay or drop reminders |

On Samsung phones also check **Settings → Battery → Background usage limits**: Target shouldn't be in *Sleeping apps*; add it to *Never sleeping apps*.

## Connect Samsung Health (Android)

Samsung Health shares your data with **Health Connect**, which is built into Android and works on the phone, without the internet. Target reads it from there.

1. In **Samsung Health**, open **Settings → Health Connect** and allow it to share steps, exercise, distance and calories.
2. In **Target**, open **Settings → Samsung Health → Connect** and allow the four items.
3. Create a target with an amount, like **Run 10 km**, and choose **Fill in from Samsung Health → Running distance**.

| Fills in | From |
|---|---|
| Steps | Daily step count |
| Walking and running distance | All distance for the day |
| Running distance | Distance during running workouts only |
| Active time | Minutes of workouts |
| Active calories | Calories burned by activity |

Target only **reads**; it never writes to Samsung Health or sends anything anywhere. If Health Connect is missing, needs an update or isn't connected, Today says so and you enter amounts by hand.

## Exam weeks (3.6)

During exam focus the home screen shows the next exam, **Study today** (hours out of 8, today's topic, one Start/Stop button) and only the basics: wake up, prayer, sleep and the call home. Everything else is paused without breaking streaks until the last exam.

## Features (Android 2.0)

**Today**
- "Are you at the lesson?" at the top during a lesson, with **Yes** and **No**
- A ring with today's targets done, and bars for the last 7 days. When every target is done, the ring and that day's bar turn green: **Perfect day**
- **To mark:** earlier days with no answer, one tap each. Nothing is ever marked missed for you
- **Targets:** one tap on the circle marks Done (a time target saves the time; after the time it's marked late), tap again to undo. Tap the row for Partly done (with a number), Missed, Skip, Enter amount, Pause, Edit
- Your courses with the average you need for 10 and for your floor
- ‹ › to go to any earlier day, with no limit

**Five statuses, by shape as well as colour:** done is a filled circle with a check, partly a half-filled ring, missed a ring with an X, skipped a dashed ring with a dash, pending an empty ring. Days a target isn't scheduled are neutral. Only Missed breaks a streak.

**Targets:** a time (optional), days (Weekdays, Weekend, Every day or your own, with a different time on weekdays and at the weekend), an amount (10 km, 8,000 steps) with an optional minimum (reaching it is Partly done), and a reminder.

**Courses**
- A grading table per course: name (As1, LW1, Exam), weight, deadline, status (not started, done, graded), score out of 10, provisional, and a green or red flag with a note
- **Paste from Moodle:** paste the "Evaluation System" text, check the rows, confirm
- **What you need:** earned = Σ score × weight ÷ 100; needed = (goal − earned) ÷ (remaining weight ÷ 100), for 10, your floor (8) and your target, exact and with the working shown. If a goal can't be reached it says so and shows the best grade still possible. Weights must total 100%: **Scale to 100%** fixes them keeping their proportions
- **Exam focus:** when everything but the exam is graded, the exact exam score you need
- **Semester average:** a plain average of courses, marked provisional when it should be
- **Study timer** per course, with a notification and Stop; time can also be added by hand

**Timetable:** lessons by weekday and time. At the start you get "Are you at the lesson?" with Yes (attended) and No (missed). No answer stays open.

**Goals:** long-term (semester average 8+, every course at its floor, a course grade, a target's hit rate, study hours a week, lessons attended) and daily (every target done, study today, every lesson attended, one target done). Progress is always computed, never typed in.

**Week:** targets done per day (weekend-schedule bars grey), the last 6 weeks, hit rate per target, study hours per course, and the **Sunday review**: what worked, what slipped, and one suggested change for next week, from your own data only.

**Reminders:** targets at their time, lesson prompts, deadlines the evening before, an optional evening summary, and a monthly backup reminder. Quiet hours, a daily limit and Snooze 15 min. Times are wall-clock times, so 07:00 stays 07:00 when you change time zone or the clocks change.

**Backup:** export everything to a file and import it on a new phone. No cloud backup; a direct phone-to-phone transfer on Android 12+ can also move it.

**Look:** dark burgundy by default, a light version, or follow the phone. Bricolage Grotesque and Figtree are bundled. Touch targets of 48 dp or more, TalkBack labels, text that scales to 200%, and no motion when the phone's animations are off.

## Privacy

| | |
|---|---|
| Internet | None. The Android build fails if the app ever asks for internet access |
| Storage | Only on your phone. No cloud backup; direct phone-to-phone transfer only |
| Health data | Read-only, through Health Connect on the phone, only to fill in your targets |

See [PRIVACY.md](PRIVACY.md).

## How it's built

| Platform | Built with |
|---|---|
| Android | Kotlin, Jetpack Compose, Material 3, Room (database version 4, migrated from every earlier version), Health Connect, AlarmManager |
| iPhone, iPad | Swift, SwiftUI and Swift Charts; still the 1.2 feature set |

On Android, unit tests cover the grade engine (exact fractions, rounding direction, impossible targets, exam focus), paste import, the day statuses and streaks, goal progress, the Sunday review, backups (v1 to v3), database migrations from 1.0, 1.1 and 1.2, notification planning across time zones and the EU clock changes, and the screens themselves through Robolectric and Roborazzi, with no emulator needed:

```sh
./gradlew :app:testDebugUnitTest
```

## Licence

MIT © 2026 Rachit Ratnam Mudaliar. Bricolage Grotesque and Figtree are under the SIL Open Font License (see `app/src/main/assets/licenses`).
