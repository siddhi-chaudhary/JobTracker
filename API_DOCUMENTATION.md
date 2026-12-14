# API Documentation
All endpoints are under `/api`, JSON, session-cookie authenticated (`JSESSIONID`, HttpOnly). Mutating requests must send header `X-XSRF-TOKEN` = value of the `XSRF-TOKEN` cookie. The acting user always comes from the session; user ids are never accepted from clients. Records of other users return **404**. Errors: `{"error":"…","fields":{…}?,"data":{…}?}`.

## Auth (`/api/auth`, public)
| Method | Path | Body | Notes |
|---|---|---|---|
| POST | /register | fullName, email, password, confirmPassword | password ≥10 chars with letter+digit; sends 6-digit OTP (5 min, single-use, 5 attempts) |
| POST | /verify-email | email, code | activates account and signs in |
| POST | /resend-otp | email | 60 s cooldown, rate-limited |
| POST | /login | email, password | `{mfaRequired:boolean}`; 6 tries / 15 min per IP+email |
| POST | /mfa/verify | code | TOTP or recovery code; completes a pending login (5 min window) |
| POST | /logout | – | invalidates session |
| POST | /forgot-password | email | always 200 |
| POST | /reset-password | token, newPassword, confirmPassword | token single-use, 30 min |

## User & settings
GET/PATCH `/me` · GET `/settings` · PATCH `/settings/preferences` · POST `/settings/change-password` · POST `/settings/email-change` + `/settings/email-change/confirm` · POST `/settings/mfa/setup` → `{secret, otpauthUri, qrCode}` · POST `/settings/mfa/enable {code}` → `{recoveryCodes}` · POST `/settings/mfa/disable {password, code}` · POST `/settings/mfa/recovery-codes {password, code}` · POST `/settings/export` (JSON download) · DELETE `/settings/account {password, code, confirm:"DELETE"}`.

## Applications
GET `/applications?q&status&group(submitted|pending|offers)&from&to&archived&sort&dir&page&size` → `{items,page,size,total,totalPages}` · POST · GET `/{id}` → `{application,events,interviews,emails,calendarEvents}` · PUT/PATCH `/{id}` (non-null fields applied) · DELETE `/{id}` (permanent) · POST `/{id}/notes {text}`. Archive = PATCH `{archived:true}`.

## Interviews
GET `/interviews?upcoming&status&applicationId` · POST `/applications/{id}/interviews` · GET/PATCH/DELETE `/interviews/{id}`. Body: roundName, interviewDate, interviewTime, timezone, mode, meetingLink, location, status, outcome, notes. Same (application,start) is idempotent.

## Calendar
GET `/calendar/events?from&to` (ISO instants) · POST/PATCH/DELETE `/calendar/events[/{id}]` (personal reminders only; interview/follow-up/deadline entries are managed through their records).

## Email detections
GET `/email-detections?category(confirmations|assessments|interviews|rejections|offers|other)&status&q&from&to&page&size` · GET `/{id}` (adds `excerpt`, `candidates`) · PATCH `/{id}/review` (save corrections, no side-effects) · POST `/{id}/confirm` (body = corrections + `linkedApplicationId` or `createNewApplication:true`; **409 + candidates when the match is ambiguous**) · POST `/{id}/reject` · POST `/{id}/ignore` · POST `/{id}/link {applicationId}`.

## Gmail
GET `/integrations/google/connect` → `{url}` · GET `/callback` (Google redirect) · GET `/status` · POST `/sync` · DELETE `/integrations/google` (stop sync, delete credentials, revoke at Google) · DELETE `/integrations/google/imported-data`.

## Dashboard / analytics
GET `/dashboard/summary?from&to` · GET `/dashboard/activity` · GET `/analytics?from&to`.
