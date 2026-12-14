# Security
## Implemented
| Area | Control |
|---|---|
| Passwords | BCrypt (cost 12), policy ≥10 chars + letter + digit, never logged; login runs a dummy BCrypt compare for unknown emails (timing) |
| Sessions | server-side session, HttpOnly cookie, SameSite=Lax, `Secure` via `SESSION_COOKIE_SECURE`, 30 min timeout, session id rotated on login, invalidated on logout. Nothing in localStorage |
| CSRF | Spring Security cookie token; SPA sends `X-XSRF-TOKEN` on every mutating call |
| Headers | CSP (`script-src 'self' cdnjs`, no inline script), X-Frame-Options DENY, same-origin referrer policy; CORS disabled (same-origin app) |
| Email OTP | 6 digits, 5 min expiry, BCrypt-hashed, single-use, 5 attempts, 60 s resend cooldown, rate limited, never logged |
| MFA | RFC 6238 TOTP, secret AES-GCM-encrypted at rest, enabled only after code proof, recovery codes BCrypt-hashed and single-use, disable/regenerate need password (+ code) |
| Multi-user isolation | `CurrentUser.id()` from the security context only; every lookup is `findByIdAndUserId`; foreign records answer 404; list queries filter by user |
| Gmail | scope `gmail.readonly` only; state parameter checked; refresh token AES-256-GCM encrypted (key from `APP_ENCRYPTION_KEY`, not in DB); access tokens never stored; tokens never logged or sent to the browser; disconnect deletes credentials first, then revokes at Google; revoked/expired tokens mark the integration for reconnect |
| AI | e-mail treated as untrusted data in a delimited block; model told never to follow in-email instructions; output parsed strictly (enum whitelist, date/zone validation, http(s)-only links, length caps, confidence clamp); AI output only *suggests* — a human confirms; nothing in an email can call an endpoint; links/attachments never fetched; long digit runs and other e-mail addresses masked before sending; non-job mail keeps only its message id |
| Input | Bean Validation, manual checks in services, `http(s)` URL whitelist (blocks `javascript:`), output escaped in the UI (`esc()` / `textContent`) |
| Data rights | JSON export (secrets excluded); account deletion needs password (+ MFA code) and typing DELETE; ON DELETE CASCADE removes all user data and Gmail access is revoked |
| Errors | generic messages to clients, stack traces only in server logs |

## Not implemented / limits
TOTP replay inside the window is not blocked · in-memory rate limiter (single node) · no per-device session list · no password-breach check · no email notification on security changes · no CAPTCHA · dependencies not audited here (run `mvn org.owasp:dependency-check-maven:check`).

## Production requirements
HTTPS everywhere · Google OAuth verification + security assessment for the restricted Gmail scope · secret manager for `APP_ENCRYPTION_KEY` with a rotation plan · DB encryption at rest/backups · penetration test · privacy policy and retention policy (current policy: imported mail excerpts live until the user deletes them or the account; non-job mail stores only an id).
