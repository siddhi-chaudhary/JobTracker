# JobTracker – AI-Powered Job Application Tracker

A full-stack job application management platform built with **Java, Spring Boot, MySQL, and Vanilla JavaScript**.

JobTracker helps job seekers organize their entire job search in one place. From tracking applications and interview rounds to managing follow-ups, reviewing Gmail activity, and analyzing application progress, everything is connected through a centralized workflow.

The application supports both manual job tracking and optional Gmail integration with AI-assisted email classification, allowing users to stay organized without depending on external integrations.

---

## Features

### 1. Authentication & Security
- Email OTP registration, login, logout, and password recovery.
- Session management, expiration, and rate limiting.
- TOTP-based two-factor authentication with QR enrollment and hashed recovery codes.

### 2. Job Application Management
- Create, edit, archive, delete, and manage job applications.
- Track application statuses, company details, notes, tags, follow-ups, and offer deadlines.
- Search, filter, sort, and paginate application records.

### 3. Interview & Calendar Management
- Manage multiple interview rounds, including scheduling, rescheduling, and cancellation.
- Calendar views for monthly, weekly, and upcoming events.
- Track interviews, personal reminders, follow-ups, and offer deadlines through linked calendar entries.

### 4. Gmail Integration
- Connect Gmail securely using Google OAuth 2.0 with read-only access.
- Scheduled and manual email synchronization with sync history.
- Encrypted refresh-token storage and account disconnection with token revocation.

### 5. AI-Assisted Email Classification
- Classify job-related emails using configurable AI providers.
- Extract potential application updates and interview information.
- Validate AI results and require user confirmation before saving changes.

### 6. Email Activity Management
- Review detected email activity and extracted information.
- Confirm, correct, reject, or ignore detections.
- Link detected emails to existing job applications.

### 7. Dashboard & Analytics
- Centralized dashboard with application statistics and job search progress.
- Live analytics based on application and interview data.
- Overview of upcoming interviews and important events.

### 8. Settings & Data Management
- Account and preference management.
- Privacy, security, and integration settings.
- Data export and account deletion.

---

## Technology Stack

| Category | Technologies |
|---|---|
| Backend | Java 21, Spring Boot 3.3 |
| Backend Frameworks | Spring Web, Spring Security, Spring Data JPA |
| Database | MySQL 8 |
| ORM | Hibernate |
| Database Migrations | Flyway |
| Frontend | HTML5, CSS3, JavaScript |
| API Communication | REST APIs, Fetch API |
| Authentication | Spring Security, Session-based Authentication |
| Gmail Integration | Google OAuth 2.0, Gmail API |
| AI Integration | OpenAI-compatible APIs / Anthropic |
| QR Code Generation | ZXing |
| Build Tool | Maven |
| Testing | JUnit 5, Mockito, MockMvc, H2 |
| Charts | Chart.js |

---

## Architecture & Design

JobTracker follows a layered Spring Boot architecture with a clear separation of responsibilities.

```text
Frontend (HTML, CSS, JavaScript)
              |
              v
       REST Controllers
              |
              v
       Service Layer
              |
     +--------+---------+
     |                  |
     v                  v
 Repositories      Integration Services
     |              (Gmail / AI)
     v
   MySQL
```

### Centralized Application Workflow

A key architectural decision is the use of a centralized `ApplicationWorkflowService` for application-related business operations.

Instead of maintaining separate business logic for manual updates and Gmail-detected updates, both workflows use the same underlying service.

For example, when an interview is added:
- The interview record is saved.
- The application timeline is updated.
- The application status is updated when appropriate.
- The corresponding calendar event is created or updated.

This approach helps maintain consistency across different parts of the application.

### Database Management
- Spring Data JPA and Hibernate for database operations.
- Flyway for version-controlled database migrations.
- Relational database design with connected application, interview, user, and calendar records.
- Transaction management for related business operations.

### Security
- Password-based authentication with Spring Security.
- Session-based authentication.
- CSRF protection.
- Encrypted Gmail refresh-token storage using AES-256-GCM.
- TOTP-based two-factor authentication.
- Recovery codes stored as hashes.
- Input validation and rate limiting.

---

## Screenshots

Screenshots of the running application will help demonstrate its interface and functionality.

| Screenshot | Description |
|---|---|
| Dashboard | Application overview and analytics |
| Applications | Job application management |
| Interviews | Interview rounds and scheduling |
| Calendar | Upcoming interviews and reminders |
| Email Activity | Gmail synchronization and detected emails |
| Settings | Account, security, and integration settings |

---

## Getting Started

### Prerequisites

Make sure you have installed:

- Java 21
- Maven
- MySQL 8
- Git

### 1. Clone the Repository

```bash
git clone https://github.com/YOUR_USERNAME/JobTracker.git
cd JobTracker
```

### 2. Create the Database

```sql
CREATE DATABASE jobtracker
CHARACTER SET utf8mb4
COLLATE utf8mb4_unicode_ci;
```

### 3. Configure Environment Variables

Create a `.env` file or configure the required environment variables.

Example:

```env
DB_USERNAME=root
DB_PASSWORD=your_mysql_password

APP_ENCRYPTION_KEY=your_base64_encoded_32_byte_key

APP_DEV_AUTO_VERIFY_EMAIL=true
```

For Gmail integration, configure the Google OAuth credentials and callback URL.

For AI-assisted email classification, configure the credentials for your selected AI provider.

Refer to the setup documentation for the complete configuration.

**Security note:** Never commit your `.env` file, API keys, OAuth client secrets, encryption keys, or database credentials to GitHub.

### 4. Run the Application

Run the tests and start the Spring Boot application:

```bash
mvn clean test
mvn spring-boot:run
```

Open the application:

```text
http://localhost:8080
```

---

## Project Structure

```text
JobTracker/
├── src/
│   ├── main/
│   │   ├── java/com/jobtracker/
│   │   │   ├── domain/
│   │   │   ├── repository/
│   │   │   ├── service/
│   │   │   ├── ai/
│   │   │   ├── web/
│   │   │   ├── security/
│   │   │   ├── config/
│   │   │   └── common/
│   │   │
│   │   └── resources/
│   │       ├── db/migration/
│   │       ├── static/
│   │       └── application.yml
│   │
│   └── test/
│
├── docs/
├── scripts/
├── tools/
├── pom.xml
├── Dockerfile
├── docker-compose.yml
├── .env.example
├── README.md
├── SETUP_GUIDE.md
├── API_DOCUMENTATION.md
├── ARCHITECTURE.md
└── SECURITY.md
```

---

## Documentation

Additional project documentation:

- `SETUP_GUIDE.md` – Detailed installation and configuration instructions.
- `API_DOCUMENTATION.md` – REST API endpoints and request/response details.
- `ARCHITECTURE.md` – Application architecture and design decisions.
- `SECURITY.md` – Authentication, encryption, and security implementation details.