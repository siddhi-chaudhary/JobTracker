# ER diagram (generated from tools/gen.py)

```mermaid
erDiagram
  users {
    bigint id PK
    string email UK
    string password_hash
    string full_name
    string phone
    string headline
    string location
    string status
    boolean mfa_enabled
    string mfa_secret_enc
    datetime created_at
    datetime last_login_at
  }
  user_preferences {
    bigint id PK
    bigint user_id FK
    string timezone
    string preferred_roles
    string preferred_locations
    string preferred_job_types
    string experience_level
    boolean notify_interview_reminders
    boolean notify_email_detections
    int default_range_days
    boolean onboarding_completed
  }
  recovery_codes {
    bigint id PK
    bigint user_id FK
    string code_hash
    boolean used
    datetime created_at
  }
  email_verification_codes {
    bigint id PK
    bigint user_id FK
    string purpose
    string new_email
    string code_hash
    datetime expires_at
    int attempts
    boolean used
    datetime last_sent_at
    datetime created_at
  }
  password_reset_tokens {
    bigint id PK
    bigint user_id FK
    string token_hash UK
    datetime expires_at
    boolean used
    datetime created_at
  }
  job_applications {
    bigint id PK
    bigint user_id FK
    string company
    string role
    date application_date
    string job_link
    string status
    string location
    string job_type
    string source
    string salary
    string currency
    string job_description
    string notes
    date follow_up_date
    string offer_details
    date offer_deadline
    string tags
    boolean archived
    datetime created_at
    datetime updated_at
  }
  application_events {
    bigint id PK
    bigint user_id FK
    bigint application_id FK
    string event_type
    string title
    string description
    bigint detection_id FK
    datetime occurred_at
    datetime created_at
  }
  interviews {
    bigint id PK
    bigint user_id FK
    bigint application_id FK
    string round_name
    date interview_date
    time interview_time
    string timezone
    datetime starts_at
    string mode
    string meeting_link
    string location
    string status
    string outcome
    string notes
    bigint source_detection_id FK
    boolean reminder_sent
    datetime created_at
    datetime updated_at
  }
  imported_emails {
    bigint id PK
    bigint user_id FK
    string gmail_message_id
    string thread_id
    string subject
    string sender
    datetime received_at
    string excerpt
    datetime created_at
  }
  email_detections {
    bigint id PK
    bigint user_id FK
    bigint imported_email_id FK
    boolean job_related
    string event_type
    string company
    string role
    date application_date
    date interview_date
    time interview_time
    string timezone
    string round_name
    string mode
    string meeting_link
    string location
    string offer_info
    date response_deadline
    date follow_up_date
    string interview_outcome
    double confidence
    string classifier
    string status
    bigint linked_application_id FK
    datetime created_at
    datetime reviewed_at
  }
  calendar_events {
    bigint id PK
    bigint user_id FK
    string type
    string title
    string description
    datetime starts_at
    datetime ends_at
    boolean all_day
    date event_date
    string timezone
    bigint application_id FK
    bigint interview_id FK
    string status
    datetime created_at
    datetime updated_at
  }
  gmail_integrations {
    bigint id PK
    bigint user_id FK
    string google_email
    string refresh_token_enc
    string status
    string scope
    datetime connected_at
    datetime last_sync_at
    string last_sync_status
    string last_sync_message
  }
  gmail_sync_runs {
    bigint id PK
    bigint user_id FK
    datetime started_at
    datetime finished_at
    string status
    int fetched
    int new_detections
    string message
  }
  users |o--|| user_preferences : "user_id (cascade)"
  users }o--|| recovery_codes : "user_id (cascade)"
  users }o--|| email_verification_codes : "user_id (cascade)"
  users }o--|| password_reset_tokens : "user_id (cascade)"
  users }o--|| job_applications : "user_id (cascade)"
  users }o--|| application_events : "user_id (cascade)"
  job_applications }o--|| application_events : "application_id (cascade)"
  email_detections }o--o| application_events : "detection_id (set_null)"
  users }o--|| interviews : "user_id (cascade)"
  job_applications }o--|| interviews : "application_id (cascade)"
  email_detections }o--o| interviews : "source_detection_id (set_null)"
  users }o--|| imported_emails : "user_id (cascade)"
  users }o--|| email_detections : "user_id (cascade)"
  imported_emails |o--|| email_detections : "imported_email_id (cascade)"
  job_applications }o--o| email_detections : "linked_application_id (set_null)"
  users }o--|| calendar_events : "user_id (cascade)"
  job_applications }o--o| calendar_events : "application_id (cascade)"
  interviews |o--o| calendar_events : "interview_id (cascade)"
  users |o--|| gmail_integrations : "user_id (cascade)"
  users }o--|| gmail_sync_runs : "user_id (cascade)"
```
