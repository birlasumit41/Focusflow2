# JanSetu — MVP delivery plan

JanSetu is a citizen-service issue reporting and tracking prototype. This branch is kept separate from FocusFlow's `main` branch so the two products can evolve without mixing their release paths.

## Prototype scope already established

- Citizen complaint submission and tracking.
- Staff-side status updates.
- Issue Explorer with live search and category/status filters.
- Status history with timestamps, including an initial history entry when a report is created.

## Next implementation sequence

### 1. Citizen tracking and history
- Give each submitted report a stable, non-guessable public tracking reference.
- Add a citizen-facing report detail view with current status, category, submission time, and chronological status history.
- Provide clear empty, loading, not-found, and retry states.
- Keep staff-only notes and internal identifiers out of the citizen view.

### 2. Staff workflow and auditability
- Validate allowed status transitions rather than accepting arbitrary status text.
- Record who changed a status and when; keep the previous and new status in the audit event.
- Prevent accidental duplicate submissions and repeated status events.
- Make filters and search combine predictably, with a clear-filter action.

### 3. Privacy, security, and reliability
- Collect only the information needed to process a report.
- Do not expose personal contact details in public tracking views.
- Enforce staff permissions on the server; hiding staff controls in the UI is not authorization.
- Validate and normalize user input, limit attachment types and sizes if attachments are introduced, and avoid logging sensitive report content.
- Add clear consent and retention wording before collecting real citizen data.

## Acceptance checks

- A citizen can submit a report and receive a tracking reference.
- The citizen can reopen the tracking view and see the latest status and timestamped history.
- Staff can find reports by search, category, and status, then make a valid status change.
- Each status change produces one chronological audit event.
- A citizen cannot see staff-only information or another report's private details.
- Empty, invalid, offline, and retry states are understandable and do not silently lose a report.

## Release boundary

This remains an MVP prototype until authentication, server-side authorization, persistent backend storage, privacy/retention policy, and end-to-end tests are in place. Do not present a local prototype as a live government service or accept real sensitive citizen data before those controls exist.
