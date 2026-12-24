# JanSetu — Civic Issue Reporting MVP

> Independent prototype only. This project is not affiliated with, endorsed by, or connected to any government department. Do not present reports as officially filed or resolved.

## Goal
Help residents organize and track local civic issues, while giving authorized public-service teams a clear, privacy-conscious dashboard.

## MVP scope (Phase 1)
1. **Report an issue** — category, short description, locality/ward, optional photo, and optional contact details.
2. **AI-assisted triage** — suggest a category, urgency band, and concise summary. A human must review priority; AI must never make enforcement or eligibility decisions.
3. **Reference number and status** — submitted, under review, assigned, action reported, closed.
4. **Public issue map/list** — show approximate area and category only; hide names, phone numbers, exact home locations, and photo metadata.
5. **Staff dashboard (demo)** — filter by ward, category, status, and age; role-based access for any real deployment.

## Initial categories
Roads, streetlights, water supply, drainage, waste collection, public sanitation, and other civic infrastructure.

## Privacy and trust requirements
- Collect the minimum information needed.
- Make contact details optional for the public demo.
- Never publish phone numbers, names, exact residential addresses, or unredacted uploads.
- Obtain clear consent before collecting or sharing a photo or contact details.
- Provide a way to withdraw a report or request correction.
- Keep an audit trail for staff actions; do not expose internal notes publicly.
- Use synthetic/demo data until a lawful, authorized pilot is agreed with a public body.
- Clearly label AI-generated suggestions and allow human correction.

## Prototype features currently implemented
- Fictional issue submission with a non-official demo reference ID.
- Inline validation rejects blank-only locality and issue descriptions, even when fields contain spaces.
- Clear submission confirmation displays the generated reference ID, with copy, status-tracking, and My Reports shortcuts; clipboard fallback selects the ID for manual copying.
- Privacy acknowledgement is required before a demo report can be submitted; it reminds users not to include faces, private documents, phone numbers, or exact home-address details.
- Optional JPG, PNG, or WebP photo selection checks file type and a 5 MB limit; the prototype only displays the selected filename/size and does not upload or retain the image.
- Issue explorer with live text search plus category and status filters.
- Direct report-detail access from each explorer result, including current status and timestamped history.
- Demo staff dashboard with status updates and a timestamped status history.
- Citizen tracking screen: look up a sample or newly created demo report by reference ID and view its current status and chronological history.
- My Reports screen: list only reports submitted by the current visitor during the open page session, with direct access to status and history.
- Tracking lookup works only with records available in the current open page session; it is not a permanent or official complaint-tracking service.
- User-entered locality and description are HTML-escaped before display.
- Demo records exist only in the current page session; refresh clears them.

## Phase 1 screens
- Welcome / choose locality
- New report form
- Submission confirmation + tracking ID
- Track a report by demo reference ID
- My reports
- Public issue explorer
- Demo staff dashboard

## Suggested technical direction
- Android-first citizen app and responsive web dashboard.
- Backend API with PostgreSQL; store media separately with access controls.
- AI triage as an optional service behind a review queue; core reporting must work without AI.
- Authentication and role-based access before any real staff data is used.

## Acceptance checks
- A resident can submit a report without providing a phone number.
- The app generates a non-sensitive tracking ID.
- Public views never reveal reporter identity or exact home location.
- Staff can update status and leave private internal notes.
- AI suggestions can be edited or rejected by a human.
- Demo mode uses fictional reports only.

## Next build milestone
Improve the citizen experience with a clear report-detail view, accessible status labels, and a privacy review. Keep the prototype fictional and session-only until a secure backend, retention policy, and authorized pilot are designed. Do not integrate real government portals or claim official complaint registration until written authorization and a verified integration path exist.
