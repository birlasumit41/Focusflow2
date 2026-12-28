# Gemini Review Workflow (Phone-Friendly)

This is a manual, no-API-key review workflow for FocusFlow2. It does not create a live connection between Gemini and ChatGPT.

## Run a review from an Android phone

1. Open the repository on GitHub and open the pull request (PR) you want reviewed.
2. Open the **Files changed** tab and copy the relevant diff. For a large PR, review a few files at a time.
3. Open Google AI Studio in your browser: https://aistudio.google.com/
4. Paste the diff and the review prompt below. Do not paste secrets, signing files, API keys, tokens, passwords, or private user data.
5. Bring Gemini's findings back to the PR or ChatGPT. Treat every suggestion as untrusted until checked against the source code and build.
6. Run the repository's GitHub Actions checks. Merge only after reviewing the diff and passing checks.

## Prompt for Gemini

You are the independent code reviewer for FocusFlow2, an Android app built with Kotlin, Jetpack Compose and Material 3.

Review only the code/diff supplied below. Do not rewrite files or invent APIs. Focus on:
- compile errors and incorrect Kotlin/Compose usage;
- crashes, lifecycle and coroutine problems;
- regressions to existing app features and navigation;
- Android permission, notification and alarm compatibility;
- accessibility, UI state and performance;
- security and accidental exposure of credentials.

For every finding, provide severity (Critical/High/Medium/Low), exact file and line or code excerpt, why it is a real issue, and a minimal safe fix. Separate confirmed bugs from questions or suggestions. If no issue is found, say so and mention what could not be verified. Do not claim tests were run unless test output is supplied.

Project constraints:
- Preserve existing functionality.
- FocusFlow is a general productivity app, not student-only.
- Keep the five-tab experience and existing navigation behavior intact.
- Do not add paid services or API keys to the Android client.
- Do not make unrelated refactors.

## Important limitations

- This guide supports manual Gemini review in a browser; it is not an automatic Gemini-to-GitHub integration.
- Google AI Studio availability, account eligibility and free-tier limits are controlled by Google and may change.
- Never place a Gemini API key in source code, an APK, a commit, or a chat message.
