# Setup Guide

## 1. Prerequisites
JDK 21, Maven 3.9+, MySQL 8, (optional) Docker, a Google Cloud project, an SMTP account, an AI API key.

## 2. MySQL
```sql
CREATE DATABASE jobtracker CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'jobtracker'@'localhost' IDENTIFIED BY 'change-me';
GRANT ALL PRIVILEGES ON jobtracker.* TO 'jobtracker'@'localhost';
```
Flyway creates all tables on first start (`V1__init.sql`). Hibernate never changes the schema (`ddl-auto: none`).

## 3. Environment variables
Copy `.env.example`; every variable is explained there. **Required:** `DB_*`, `APP_ENCRYPTION_KEY` (`openssl rand -base64 32`; the app refuses to start without a valid 32-byte key — losing it makes stored Gmail tokens unreadable, users would simply reconnect).

## 4. Run in IntelliJ IDEA
1. *File → Open* the `JobTracker` folder (pom.xml) → trust the Maven project, wait for indexing, JDK 21 as project SDK.
2. Install/enable the **Lombok** plugin and *Settings → Build → Compiler → Annotation Processors → Enable annotation processing*.
3. Open `JobTrackerApplication` → *Edit Configurations* → paste variables into **Environment variables** (`DB_USERNAME=…;DB_PASSWORD=…;APP_ENCRYPTION_KEY=…;APP_DEV_AUTO_VERIFY_EMAIL=true`).
4. Run. Browse http://localhost:8080. Run tests: right-click `src/test` → *Run All Tests* (or `mvn test`).

## 5. Email delivery (OTP, reset links, interview reminders)
Set `APP_MAIL_ENABLED=true`, `MAIL_HOST/PORT/USERNAME/PASSWORD`, `APP_MAIL_FROM`. For Gmail SMTP use an **App Password** (needs 2-step verification on that Google account). Without mail, set `APP_DEV_AUTO_VERIFY_EMAIL=true` for local development only — OTPs are never written to logs.

## 6. Google OAuth (Gmail, read-only)
1. Google Cloud Console → new project → *APIs & Services → Library* → enable **Gmail API**.
2. *OAuth consent screen*: External, app name JobTracker, add scope `https://www.googleapis.com/auth/gmail.readonly`, add yourself under **Test users**.
3. *Credentials → Create OAuth client ID → Web application*. Authorised redirect URI: `http://localhost:8080/api/integrations/google/callback` (add your production URL later).
4. Set `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `GOOGLE_REDIRECT_URI` (must match exactly).
5. In the app: Settings → Integrations → Connect Gmail. In Testing mode Google shows an "unverified app" warning and refresh tokens expire after 7 days — expected until verification.

## 6b. AI provider
- OpenAI-compatible (OpenAI, Azure-compatible gateways, Ollama/vLLM endpoints): `AI_PROVIDER=openai-compatible`, `AI_API_KEY`, `AI_BASE_URL`, `AI_MODEL`.
- Anthropic: `AI_PROVIDER=anthropic`, `AI_API_KEY`, `AI_MODEL=<a current Claude model id>` (leave `AI_BASE_URL` unchanged or set `https://api.anthropic.com/v1`).
- None: `AI_PROVIDER=heuristic` (default). To add another provider implement `ai/EmailClassifier` and select it in `AiClassificationService`.

## 7. Docker
```bash
cp .env.example .env   # set DB_PASSWORD, DB_ROOT_PASSWORD, APP_ENCRYPTION_KEY …
docker compose up --build
```

## 8. Deployment checklist
Terminate TLS in front of the app (nginx/Caddy/cloud LB) · `SESSION_COOKIE_SECURE=true` · `APP_BASE_URL=https://…` and matching Google redirect URI · never enable `APP_DEV_AUTO_VERIFY_EMAIL` · secrets from a secret manager · MySQL backups · replace the in-memory rate limiter if running >1 instance (also needs sticky sessions or Spring Session).
