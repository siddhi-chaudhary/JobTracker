# Testing — honest status

## Environment limits of the build that produced this ZIP
JDK 21 runtime only: **no Maven, no network, no MySQL, no Google credentials, no SMTP, no AI key.** Consequently Spring never started, Flyway never ran, and no JUnit suite was executed.

## A. Actually executed (results observed)
| Check | How | Result |
|---|---|---|
| Java syntax of all 70+ source and test files | JDK compiler module, parse phase (only unresolved-dependency errors remained, as expected without Maven) | no syntax errors |
| JavaScript syntax of every `static/js/*.js` | `node --check` | all pass |
| TOTP against RFC 6238 vectors (t=59→287082, t=1111111109→081804), skew window, malformed codes | `scripts/standalone-verify/run.sh` | PASS |
| AES-256-GCM: round trip, random IV, ciphertext hides plaintext, **tampering rejected**, short key refused | same | PASS |
| Heuristic classifier on the brief's sample email (interview type, company, role, 2026-12-15, 11:00, meeting link, confidence < 0.85), rejection, non-job mail | same | PASS (22/22 checks) |
| Generated SQL / ER diagram produced from one spec; FK statements ordered after all tables | `tools/gen.py` | generated (not executed on a database) |

Re-run A yourself: `bash scripts/standalone-verify/run.sh` (JDK only).

## B. Written but NOT run (run `mvn test` — expect to fix small issues)
- `unit/TotpServiceTest`, `CryptoServiceTest`, `ClassificationTest` (parser hardening: bad enum, `javascript:` link, confidence clamp, garbage output).
- `integration/WorkflowIntegrationTest` (H2 in MySQL mode, rolled back per test): confirmed interview email → application/interview/calendar/timeline/dashboard/analytics; double confirmation creates no duplicates; manual + email duplicate prevention; reschedule moves same calendar row, cancel keeps history; rejection (no calendar row); offer + deadline + acceptance (no new application); ambiguous match → 409; exact match auto-links; reject/save-corrections have no side effects; SAVED jobs excluded; **User A cannot read/modify/delete/confirm User B's applications, interviews, detections**; cross-user link refused; deleting imported email data keeps applications/interviews; Gmail disconnect clears credentials, blocks sync, manual tracking continues; refresh token stored encrypted.
- `integration/SecurityApiTest` (MockMvc): 401 without session, 403 without CSRF, every user-B endpoint returns 404 for user A (GET/PUT/PATCH/DELETE, interviews, detections), scoped lists/dashboard, register → login → TOTP enrolment (wrong code rejected) → login requires MFA → password alone cannot reach `/api/me` → TOTP completes login → recovery code works once.
- Risk areas to watch on first run: H2 accepting `DATETIME(6)` in the Flyway script (switch to `TIMESTAMP(6)` in tests or use Testcontainers MySQL), Lombok annotation processing, Spring Security test CSRF with the cookie repository.

## C. Needs real credentials/services (never exercised)
Google OAuth consent + token exchange · Gmail API listing/parsing · token revocation endpoint · live LLM calls (OpenAI-compatible/Anthropic wire formats are written from API documentation, untested) · SMTP delivery of OTP/reset/reminders · MySQL 8 migration · browser/responsive UI checks · Chart.js rendering.

## D. Suggested manual smoke test (15 min)
1. Register (dev auto-verify) → onboarding → add an application with a follow-up date → see it in Calendar and Dashboard.
2. Add an interview → Interviews, Application timeline, Calendar, Dashboard "Interviews" all update; reschedule it → still one calendar entry.
3. Settings → Privacy & Security → enable 2FA, log out/in with the authenticator code; use a recovery code once.
4. (With Google test credentials) connect Gmail → send yourself "Interview for the Java Developer position at ABC … 15 December 2026 at 11:00 AM" → Sync → Email Activity → review → Confirm & Save → verify all pages; click Confirm twice → no duplicates.
5. Disconnect Gmail → manual data intact; Delete imported email data → applications intact.
6. Register a second user; paste user 1's `/application-detail.html?id=…` → "not found".
