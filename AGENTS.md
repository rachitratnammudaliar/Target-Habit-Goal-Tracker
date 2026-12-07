# Working rules for AI agents on Target

Target is a habit, goal and study tracker, for Android (Kotlin, Jetpack Compose, Room) and iPhone. These rules are for every AI agent that works here: Claude Code, Antigravity (`agy`) or any other. Read this file and `HANDOFF.md` before you start.

## Rules
1. **Work on a branch and open a pull request.** Never push straight to `main`.
2. **Commits are credited only to the owner, Rachit Ratnam Mudaliar.** No co-author or committer lines for any AI.
3. **Never read, create or print secrets.** That means keystores, passwords, API keys and anything in `signing/`. If you find one in a file, stop and tell the owner.
4. **Do not publish.** A release happens when `version.txt` names a new version and a pull request is merged into `main`. Only the owner, or an agent the owner told to publish in this session, may merge.
5. **Android first, iPhone later.** Release the Android version first. The iPhone version follows as a `.1` update.
6. **Keep it free and offline.** No paid services, no ads, no tracking, and no internet permission in the Android app (CI checks this).
7. **Do not claim anything untrue.** If something was not tested, say so.
8. **Do not change the database lightly.** A Room change needs a migration, a schema file in `app/schemas/` and a test.

## Every change
- Update `CHANGELOG.md` and `version.txt` together.
- Add or update tests next to what you changed.
- Wait for CI to pass before anything is merged. There is no Android SDK on most machines, so CI is the real check.

## Handoff
When you stop, update `HANDOFF.md`: what you did, what is left, and what the next agent should check first.
