# FocusFlow

FocusFlow is an Android productivity app built with Kotlin and Jetpack Compose. It combines task planning, focus sessions, reminders, a calendar, and a small offline Brain Gym game.

## Current features

- **Home:** daily overview, reminder check, and priority-sorted upcoming tasks.
- **Tasks:** create, edit, complete, delete, search, and filter tasks by status or priority.
- **Reminders:** schedule task reminders and receive Android notifications (notification permission and device alarm settings may affect delivery).
- **Focus:** focus/break timer, custom durations up to 5 hours, quick presets, and session tracking.
- **Calendar:** inspect tasks and reminders by date.
- **Profile:** task completion and focus-session overview.
- **Brain Gym:** offline Memory Match game, available during break mode.

## AI assistant status

The assistant screen is currently a UI preview. Live AI responses are **not connected**. A future implementation must use a secure backend; provider API keys must never be embedded in the Android app or committed to this repository.

## Build and automated checks

GitHub Actions runs unit tests and builds a debug APK on pushes to `main` and on manual workflow dispatch.

1. Open the repository's **Actions** tab.
2. Select the latest successful **Build FocusFlow APK** run.
3. Download the `FocusFlow-APK` artifact.
4. Extract the ZIP to get `app-debug.apk`.

The current automated unit tests cover the shared task-priority ranking helper. A successful build confirms compilation and test execution; it does not replace testing on real Android devices.

## Before a public release

- Test task creation, editing, completion, deletion, search, and filters on multiple screen sizes.
- Test reminders with notifications allowed and denied, including after device restart and across date/time changes.
- Test timer pause/resume, app backgrounding, process recreation, and focus-to-break transitions.
- Check accessibility: readable contrast, text scaling, touch target sizes, and screen-reader labels.
- Check performance and battery use on a lower-end Android device.
- Add a privacy policy that accurately describes data handling before collecting or transmitting personal data.
- Configure a secure backend before enabling live AI.
- Prepare a signed release build and complete store listing and policy checks before distribution.

## Development notes

- Package: `com.focusflow.studentplanner`
- UI: Jetpack Compose / Material 3
- Local persistence: Android DataStore Preferences
- CI: GitHub Actions, JDK 17, Gradle 8.9
- The current workflow produces a **debug APK** for testing, not a signed production release.


## JanSetu prototype (separate planning branch)

The `jan-setu-mvp-planning` branch also contains an isolated, browser-based JanSetu concept at `jan-setu-prototype/index.html` and a backend/security design at `JANSETU_BACKEND_BLUEPRINT.md`.

- Submit a sample civic issue, choose Normal/High/Urgent priority, and receive a demo tracking reference.
- Look up the sample report with its creation time and timestamped status history.
- Officer demo dashboard includes status counters, report search/filtering, and simulated status updates.
- Demo references are checked for collisions within the current page session.
- All report data stays in page memory and is cleared on refresh; this prototype does not contact a government service or backend.
- Do not enter real personal or sensitive information. A production version needs verified staff authentication, server-side authorization, persistent storage, privacy controls, and end-to-end testing.

Open `jan-setu-prototype/index.html` locally in a browser to try the demo.
