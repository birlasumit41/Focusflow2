# AI Coding Agent Instructions — FocusFlow2

## Project boundaries
- This repository contains FocusFlow and the separate Jansetu civic project. Keep their code, product identity, documentation, and release workflows separate.
- FocusFlow is the primary product priority. Jansetu is secondary and must not be mixed into FocusFlow screens or branding unless explicitly requested.
- Do not use or revive the old SheruBhai game direction.

## Working method
- Before editing, inspect the current implementation, recent commits, open issues/PRs, and relevant GitHub Actions workflows.
- Prefer batches of 5–6 meaningful, related improvements where practical; avoid risky unrelated refactors.
- Preserve existing features and stored user data. Do not replace working implementations without evidence and tests.
- Use a dedicated branch and pull request for substantive changes. Never push unreviewed risky changes directly to main.
- Explain the user-visible outcome, changed files, tests run, and any remaining limitations in the PR.

## FocusFlow product direction
- General-purpose productivity app for students and working people.
- Five primary areas: Home, Tasks, Focus, Calendar, Profile.
- Maintain the approved premium workspace visual direction: polished purple accents/gradients, clear typography, balanced spacing, consistent cards.
- Improve swipe navigation and smoothness without breaking tab navigation or back behavior.
- Settings should support persistent English/Hindi language selection across screens and notifications.
- Preserve and test tasks, editing/deletion, priorities, focus/break timers, reminders, and notifications.
- Focus timer belongs in the Focus area, not duplicated on Home.
- Do not claim a feature is complete unless it exists in code and is verified.

## Jansetu
- Treat Jansetu as a separate civic project within this repository.
- Do not invent government integrations, official status, or data sources. Clearly distinguish prototypes from live services.

## Verification and releases
- Run the most relevant tests and Android build available in CI.
- Inspect failing workflow logs and fix only when the cause is understood.
- Do not claim an APK is ready unless a successful build and downloadable artifact are confirmed.
- Do not commit secrets, API keys, credentials, personal data, or generated private data.
- If an AI provider secret or external approval is required, stop and document the exact user action needed.
