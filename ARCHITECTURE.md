# Architecture
```
Browser (HTML/CSS/vanilla JS) ──fetch──► Controllers (thin, validate, CurrentUser) ──► Services ──► Repositories ──► MySQL (Flyway)
                                                    │                                   │
                                                    └──► ApplicationWorkflowService ◄───┘  single place for state changes
Gmail API ◄── GmailService ──► AiClassificationService ──► EmailDetection (NEEDS_REVIEW) ──► EmailReviewService.confirm ──► workflow
```
## Single source of truth
`users → job_applications → {application_events, interviews, calendar_events}`; `imported_emails → email_detections → (linked) job_applications`. Entities reference each other by plain id columns (no lazy JPA associations): simple, serialisable, and every query is visibly user-scoped. Foreign keys with cascade rules live in `V1__init.sql`.

## Workflow rules (ApplicationWorkflowService)
- `createApplication`: timeline event; follow-up date → one FOLLOW_UP calendar entry.
- `addInterview` (manual **and** from email): idempotent on (application, start instant); moves application to INTERVIEW from early statuses; timeline event; one calendar row per interview (`UNIQUE(interview_id)`).
- `updateInterview`: reschedule moves the *same* calendar row; cancel marks it CANCELLED (history kept, hidden from active views).
- `transition` / `recordOffer`: status changes with a typed timeline event, idempotent per detection (`application_events.detection_id`). Offer deadline → OFFER_DEADLINE entry. Rejections/confirmations create **no** calendar rows.
- All multi-record operations are `@Transactional`; failures roll back fully.

## Email review (EmailReviewService)
Save Corrections = edit only · Reject/Ignore = status only · Link = remember application only · **Confirm** = apply corrections, resolve application (explicit link → explicit "create new" → single exact company+role match → otherwise HTTP 409 with candidates), run the workflow for the event type, mark CONFIRMED. Confirming a CONFIRMED detection returns immediately.

## Dashboard / analytics definitions
Total applications = non-archived, non-SAVED. Interviews = distinct applications with ≥1 interview. Interview rounds = interview records. Rejected = status REJECTED. Pending = APPLIED/ASSESSMENT/INTERVIEW/AWAITING_RESPONSE. Offers = OFFER_RECEIVED/ACCEPTED/DECLINED. Rates = applications ÷ total; interview conversion = interviewed applications that reached an offer. Date filters use application date (fallback: created date).

## Timezones
Interview stores date + time + IANA zone and a computed UTC `starts_at`. The UI renders instants in the user's saved timezone (`Intl`, `timeZone` option). All-day entries store `event_date`.

## Frontend
Static pages, one script per page, shared `api.js` (CSRF fetch wrapper, escaping, modal/toast helpers) and `shell.js` (session check + sidebar + shared interview dialog). No inline scripts (CSP).

## Schema
See [docs/ER_DIAGRAM.md](docs/ER_DIAGRAM.md) (Mermaid, generated from the same spec as the entities).
