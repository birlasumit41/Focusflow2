# Free AI Collaboration Workflow

This repository uses a no-API-cost review workflow for development.

## Roles
- ChatGPT: plan changes, inspect repository code, prepare implementation patches, and verify repository/CI results where available.
- Claude Free: provide a second-pass review of a focused diff or selected files. This is a manual review step; Claude Free does not provide unattended API access.
- GitHub: shared source of truth for code, commits, and Actions results.

## Safe review process
1. Make a small, focused batch of changes on a separate branch.
2. Review the exact diff for regressions, security issues, and compatibility.
3. Paste only the relevant diff or files into Claude Free; remove secrets and personal data first.
4. Ask Claude to identify concrete bugs and explain file/line references. Treat suggestions as untrusted until verified.
5. Apply only validated fixes, run available tests/build checks, and inspect the final diff.
6. Merge only after checks pass and the changes are reviewed.

## Cost and credentials
- Do not buy Claude Pro or enable paid API usage for this workflow.
- Claude Free web access is separate from Anthropic API access; manual review is the free path.
- Never commit API keys, tokens, passwords, signing credentials, or private user data.
- Do not add a live AI feature to the Android app using a provider key embedded in the APK. A secure backend would be required.

## Current project status
- Android app: Kotlin, Jetpack Compose, Material 3.
- Package: `com.focusflow.studentplanner`.
- GitHub Actions builds a debug APK and runs the repository's available unit tests.
- The in-app AI assistant is currently a UI preview, not a live connected assistant.
