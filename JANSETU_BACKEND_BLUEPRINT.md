# JanSetu — backend contract and security blueprint

This document describes a safe path from the in-memory demo to a real service. It is a design specification only: no server, database, government integration, or live submission is currently connected.

## 1. Proposed architecture

- **Citizen web/mobile client:** submits a minimum-data report and checks it with a random tracking token.
- **API service:** validates input, enforces rate limits, authorizes every request, and owns all status transitions.
- **Relational database:** stores reports, status events, staff accounts, and audit records.
- **Private staff console:** available only to authenticated, role-authorized staff.
- **Notification worker (later):** sends optional status updates without exposing report details in public URLs.

Never put database credentials, signing secrets, or privileged API keys in a browser or Android app.

## 2. Roles and access rules

| Role | Allowed actions |
|---|---|
| Citizen | Create a report; read only a report associated with their high-entropy tracking token |
| Staff | Read assigned reports; request permitted status changes |
| Supervisor | Assign/reassign work and review escalations |
| Administrator | Manage staff roles and configuration; cannot silently erase audit history |

Authorization must be enforced by the API on every request. Hiding a button in the UI is not access control.

## 3. Minimal data model

### reports
- `id`: internal UUID, never used as the public tracking secret
- `tracking_token_hash`: hash of a cryptographically random token; never store the raw token
- `category`, `priority`, `area_label`, `description`
- `status`, `created_at`, `updated_at`
- `assigned_team_id`: nullable internal assignment

### status_events
- `id`, `report_id`, `from_status`, `to_status`
- `actor_staff_id`, `created_at`, `public_message`
- append-only; corrections create a new event rather than rewriting history

### staff_users
- `id`, `identity_provider_subject`, `role`, `team_id`, `active`

Do not collect citizen name, phone, exact home address, identity documents, or photographs by default. Add a contact channel only if a documented service requirement exists, with explicit notice, access restrictions, and retention limits.

## 4. API outline (versioned)

| Method | Route | Purpose |
|---|---|---|
| POST | `/api/v1/reports` | Validate and create a report; return one-time tracking token |
| GET | `/api/v1/reports/track` | Read public-safe status using token in an authorization header |
| GET | `/api/v1/staff/reports` | Staff-only paginated list with server-side filters |
| PATCH | `/api/v1/staff/reports/{id}/status` | Staff-only validated status transition |
| POST | `/api/v1/staff/reports/{id}/assign` | Supervisor assignment action |

The tracking token should be high entropy, shown once, stored only as a secure hash, and rate-limited on lookup. Avoid putting it in query strings, analytics, referrer headers, or application logs.

## 5. Validation and workflow

Allowed transitions:
- Submitted → Under review
- Under review → In progress
- Under review → Resolved (with a resolution note)
- In progress → Resolved
- In progress → Under review (reopened with a reason)
- Resolved → Under review (reopened by an authorized supervisor with a reason)

Reject unknown states, empty descriptions, oversized input, invalid categories, and repeated requests with the same idempotency key. Use database transactions so the report status and audit event are written together.

## 6. Privacy and security gates before any pilot

- HTTPS everywhere; secure, short-lived staff sessions and multi-factor authentication where supported.
- Server-side role and assignment checks; least-privilege database account.
- Rate limits and abuse controls for report creation and tracking lookup.
- CSRF protection for cookie-authenticated staff actions; secure cookie flags.
- Input length limits, output escaping, safe error messages, and request size limits.
- Encrypt backups and restrict operational access; keep secrets outside source control.
- No sensitive report text in analytics, crash logs, or routine application logs.
- Publish purpose, data collected, retention period, grievance/contact route, and deletion/correction process before accepting real data.
- Security review, accessibility review, and an authorized limited pilot before public launch.

## 7. Minimum automated tests

1. Citizen cannot read a report with a wrong or expired token.
2. Tracking endpoint returns only public-safe fields.
3. Citizen cannot access staff routes.
4. Staff cannot update reports outside their authorized scope.
5. Invalid status transitions are rejected.
6. Each accepted transition creates exactly one immutable status event.
7. Duplicate create requests with the same idempotency key do not create duplicate reports.
8. Rate limits apply to report creation and token lookup.
9. Input is safely rendered; stored text cannot inject markup or script.
10. Backup restore and retention/deletion procedures are tested.

## Current release boundary

The current `jan-setu-prototype/index.html` remains a local in-memory demonstration. Do not use it for real complaints or personal information. Implement and independently review the API, database, identity, privacy, and operational controls before connecting a client.
