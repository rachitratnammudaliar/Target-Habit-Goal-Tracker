# AGENTS.md — Target – Habit and Goal Tracker

Instructions for any AI coding agent (Codex, Claude Code, Copilot, Cursor and others) working in this repository.

## What this is
Target: an offline tracker for daily targets, long-term goals and grades (Android first; iPhone version behind at 1.2). Current release v3.5.0. Six life areas on a radar (Body, Routine, Study, Career, Faith, People); routine widget that shows "what to do now" and a night check at 23:00; Study tab with Kauno Kolegija 10-point grades and course projection (exam scores round up: above 9.0 shows 9.5, above 9.5 shows 10); exam/focus mode; rest-day mode; "Hold the line" streaks; Samsung Health auto-ticks for steps and workouts. App page: https://rachitratnammudaliar.github.io/Target-Habit-Goal-Tracker/

## Stack
- Android: Kotlin, Jetpack Compose, Room (`app/`). Gradle wrapper: `./gradlew`.
- iPhone: Swift, SwiftUI (`ios/`).
- Version in `version.txt`; history in `CHANGELOG.md`; privacy in `PRIVACY.md`.

## Rules for this app
- **Android first, then iOS.** Ship and verify Android, then bring the same change to the iPhone app.
- **Fully offline:** no internet permission, no accounts, no analytics. CI fails the build if the APK asks for `android.permission.INTERNET`. Data lives only on the phone; backups are files the user exports.
- Widgets must look like his Samsung widgets (dark see-through glass). He hates ticking things all day: auto-tick what can be auto-ticked and ask the rest at the night check.
- Discuss big feature changes with him first; build the final version only when he says "batch".
- Keep `README.md`, `CHANGELOG.md` and the in-app "What's new" in step with every release.
- No new libraries without a reason Rachit agrees with.

## Build, test, release
- Android tests and build (as CI runs them): `./gradlew --no-daemon :app:testDebugUnitTest :app:assembleRelease`. iOS: `ios/test.sh`, then `ios/build-ipa.sh` (needs `brew install xcodegen`).
- Work on a branch named `update/<version>`, open a pull request to `main`.
- `.github/workflows/release.yml` builds and tests every push and pull request. When `version.txt` on `main` holds a version that has no release yet, it publishes GitHub release `v<version>` with the Android APK (and the iOS build).
- Widget lab: `.github/workflows/widget-lab.yml` runs `scripts/widget-lab.sh` on pull requests that touch the app. It must pass before merging.
- Test like a real user across many real-life scenarios before releasing. Bundle changes into one good release, not many tiny ones.
- Rachit's standing permission: for a finished release whose tests pass, merge and publish without asking, then send him the release link and a short report (changes, tests, issues, suggestions).
- His phone updates apps from GitHub releases through Obtainium, so the APK file name and release tag pattern must not change.

## Working with Rachit (applies to every task in this repo)

- **Owner:** Rachit Ratnam Mudaliar, Software Systems student at Kauno Kolegija (Kaunas, Lithuania) and freelance developer. Works on a MacBook Air (macOS, Safari, Terminal) and a Samsung Galaxy A36 (Android).
- **Commits:** every commit is credited only to him: `git -c user.name="Rachit Ratnam Mudaliar" -c user.email="rachitratnam@gmail.com" commit ...`. Never add AI co-author lines, "Generated with" lines or bot committers. AI showing up in Contributors looks unprofessional to him.
- **Secrets:** never read, print, commit or ask for keystores, signing keys, passwords, tokens or `.env` files. If one is pasted, tell him to rotate it.
- **Costs:** zero. No paid services, plans or upgrades without his explicit yes.
- **Talking to him:** short, direct, step by step. Commands and drafts in copyable code blocks, one per step. Actionable advice over explanation.
- **Done means checked:** run the tests and look at the result before saying anything works. Report what changed, what was tested, issues found and suggestions.
- **Ask first** before anything irreversible, anything that sends messages or spends money, or anything outside this repo.
