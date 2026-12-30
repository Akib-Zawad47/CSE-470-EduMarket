# CSE-470-EduMarket

Unified EduMarket full-stack platform consolidating all team features into a single Spring Boot + React/Vite project.

## Screenshots

![Growth & Funnel Analytics Image](<Resources/screenshots/Growth & Funnel Analytics.png>)
![Ad Campaign Tracking & Audit Reports](<Resources/screenshots/Ad Campaign Tracking & Audit Reports.png>)
![EduMarket AI Chatbot](Resources/screenshots/chatbot.jpg)
![EduMarket Course Recommendation](Resources/screenshots/CourseRecommendation.jpg)

## Project Structure

```text
EduMarket/
├── backend-main/       # Spring Boot 4.1.2 (Java 21) API under com.team.edumarket.*
├── frontend/           # React 19 / Vite 8 portal (all routes & unified navigation)
├── ai-microservice/    # FastAPI microservice scaffold (Python)
├── database/           # PostgreSQL schema.sql, data.sql, upgrade_existing_db.sql, and migrations/
├── docs/               # Feature READMEs, EER/class diagrams, and project PDF
├── Resources/          # Project screenshots
├── .env.example        # Environment variable template (no real credentials)
└── LICENSE
```

## Quick Start

1. Copy values from `.env.example` into your environment (or `frontend/.env` for `VITE_API_BASE_URL`). Never commit `.env` files or secrets.
2. Create or upgrade the PostgreSQL database using `database/schema.sql` (new DB) or the safe, non-destructive versioned migrations in `database/migrations/` (`V1__phase1_auth_security_foundation.sql`, `V2__phase2_admin_portal_and_approvals.sql`).
3. **Backend**: `cd backend-main` → configure environment variables (`DB_PASSWORD`, `APP_SECURITY_TOKEN_SECRET`, `APP_ADMIN_INITIAL_EMAIL`, `APP_ADMIN_INITIAL_PASSWORD`, `GOOGLE_API_KEY`) → `./mvnw spring-boot:run`.
4. **Frontend**: `cd frontend` → `npm install` → `npm run dev`.

## Initial Administrator Provisioning & Admin Portal

Public self-registration as `ADMIN` is disabled on both the backend and frontend. Instead, provision the initial administrator account securely via environment variables before starting Spring Boot:

```bash
export APP_SECURITY_TOKEN_SECRET="<generate-at-least-32-random-characters>"
export APP_ADMIN_INITIAL_NAME="System Administrator"
export APP_ADMIN_INITIAL_EMAIL="admin@yourdomain.com"
export APP_ADMIN_INITIAL_PASSWORD="<strong-password-min-8-chars>"
export APP_ADMIN_INITIAL_PHONE="01700000001"
```

How provisioning works (`AdminProvisioningService` / `InitialAdminProvisioningRunner`):
- Runs automatically and idempotently on backend startup.
- Hashes `APP_ADMIN_INITIAL_PASSWORD` with BCrypt and inserts both the `users` row (`role='ADMIN'`, `approval_status='APPROVED'`, `account_status='ACTIVE'`) and the `admins` subtype row.
- **Never overwrites** an existing administrator's password on subsequent restarts.
- **Never promotes** an existing Student, Instructor, or Affiliate account to `ADMIN`.
- Records an `ADMIN_PROVISIONED` entry in `admin_audit_logs`.

### Signing In as Administrator
1. Open the standard sign-in page (`/login`) and click **Admin Login**, or navigate directly to `/admin/login`.
2. Sign in with your provisioned administrator email and password (`POST /api/auth/admin/login`).
3. Successful administrators are redirected to the **Admin Portal** (`/admin`) to review pending Student, Instructor, Affiliate, and Course applications, manage user accounts, monitor payments and enrollments, and inspect administrative audit logs.

### Database Migrations (Existing Databases)
Always back up PostgreSQL before applying migrations (`pg_dump -Fc edumarket > edumarket_backup.dump`), then apply non-destructive migrations in order:

```bash
psql -d edumarket -f database/migrations/V1__phase1_auth_security_foundation.sql
psql -d edumarket -f database/migrations/V2__phase2_admin_portal_and_approvals.sql
```

*(If upgrading a legacy database seeded with non-BCrypt placeholder hashes in `database/data.sql`, set `APP_AUTH_MIGRATE_LEGACY_HASHES=true` for a single startup to convert legacy hashes to BCrypt, then unset it.)*
