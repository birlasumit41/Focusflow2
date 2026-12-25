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
- **Navigation:** swipeable five-tab pager with lightweight page depth/fade motion; returning from another tab or an in-progress page swipe takes you back to Home; pressing Back twice from settled Home exits.
- **Interaction feedback:** haptic feedback is wired for bottom-tab changes, task actions, and selected Brain Gym interactions; vibration strength can vary by device settings.

## AI assistant status

The assistant screen is currently a UI preview. Live AI responses are **not connected**. A future implementation must use a secure backend; provider API keys must never be embedded in the Android app or committed to this repository.

## Build and automated checks

GitHub Actions runs unit tests and builds a debug APK on pushes to `main` and on manual workflow dispatch.

1. Open the repository's **Actions** tab.
2. Select the latest successful **Build FocusFlow APK** run.
3. Download the `FocusFlow-APK` artifact.
4. Extract the ZIP to get `app-debug.apk`.

The current automated unit tests cover the shared task-priority ranking helper. Latest verified successful workflow run: `51749978087` (25 Dec 2026). Unit tests, debug APK build, and artifact upload passed. A successful build confirms compilation and test execution; it does not replace testing on real Android devices.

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
