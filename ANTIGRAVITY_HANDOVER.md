# EduMarket — Antigravity Engineering Handover

- **Repository:** `EduMarket CSE470` (`d:\EduMarket CSE470`)
- **Git Branch:** `final-merged-v2` (base commit `9e637fe`, all Phase 1–5 remediation changes currently uncommitted for final review)
- **Preserved Local Files:**
  - `backend-main/src/main/resources/application.properties` (line 8 `${DB_PASSWORD:12345}` and line 18 `${GOOGLE_API_KEY:}` preserved intact)
  - `frontend/package-lock.json`
- **Stack:** Java 21 + Spring Boot 4.1.2 (`backend-main/`), React + Vite 8 (`frontend/`), PostgreSQL (`database/`)

---

## 1. Completed Remediation Roadmap (All 5 Phases Done)

| Phase | Scope | Status | Report |
| --- | --- | --- | --- |
| **Phase 0** | Full Technical & Functional Audit | **DONE** | [EDUMARKET_AUDIT_REPORT.md](EDUMARKET_AUDIT_REPORT.md) |
| **Phase 1** | Emergency Security & Auth Foundation (JWT, RBAC, IDOR containment, CORS, rate limiting, credential hardening) | **DONE** | [PHASE_1_SECURITY_REPORT.md](PHASE_1_SECURITY_REPORT.md) |
| **Phase 2** | Admin Portal, Idempotent Env-Driven Provisioning, `/admin/login`, User Approval Queues, Account Lifecycle & Audit Logs | **DONE** | [PHASE_2_ADMIN_REPORT.md](PHASE_2_ADMIN_REPORT.md) |
| **Phase 3** | Course Lifecycle, Instructor Studio, Staged Revisions on Approved Courses & Marketplace-Wide Approval Enforcement | **DONE** | [PHASE_3_COURSE_REPORT.md](PHASE_3_COURSE_REPORT.md) |
| **Phase 4** | Verified SSLCommerz IPN Validation, `$0` Checkout, Idempotency, Transaction Separation, Invoice Snapshots & Referral/Affiliate Ledgers | **DONE** | [PHASE_4_PAYMENT_REPORT.md](PHASE_4_PAYMENT_REPORT.md) |
| **Phase 5** | CSV Injection Neutralization, Typed Analytics DTOs, Exception Handling, Chatbot History/Sessions, Lead Scoring Sync, BDT Standardization, Admin Refunds & UI Cleanup | **DONE** | [PHASE_5_HARDENING_REPORT.md](PHASE_5_HARDENING_REPORT.md) |

---

## 2. Database Migration Runbook (PostgreSQL)

All migrations are **non-destructive** (`ADD COLUMN IF NOT EXISTS`, `CREATE TABLE IF NOT EXISTS`, `ON DELETE RESTRICT` on financial/governance ledgers, zero `DROP TABLE` / `TRUNCATE` / `DELETE FROM` / `ON DELETE CASCADE`).

### For an Existing Database
Always take a binary backup before applying migrations:
```bash
pg_dump -Fc edumarket > edumarket_backup_before_migrations.dump

psql -d edumarket -f database/migrations/V1__phase1_security_auth_hardening.sql
psql -d edumarket -f database/migrations/V2__phase2_admin_governance.sql
psql -d edumarket -f database/migrations/V3__phase3_course_lifecycle_and_reapproval.sql
psql -d edumarket -f database/migrations/V4__phase4_payments_and_ledgers.sql
```
(Or run the combined idempotent script: `psql -d edumarket -f database/upgrade_existing_db.sql`.)

### For a Fresh Database
```bash
createdb edumarket
psql -d edumarket -f database/schema.sql
```

---

## 3. Required & Optional Environment Variables

See `.env.example` for the complete template:
- **Database:** `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `DB_DDL_AUTO=none` (recommended when using SQL migrations)
- **Security & Auth:** `APP_SECURITY_TOKEN_SECRET` (32+ random bytes in production), `APP_SECURITY_TOKEN_TTL_SECONDS`, `APP_CORS_ALLOWED_ORIGINS`, `APP_AUTH_REQUIRE_APPROVAL_ON_REGISTER=true`
- **Initial Admin Provisioning (idempotent, BCrypt-hashed, never overwrites existing admin):**
  - `APP_ADMIN_INITIAL_NAME`, `APP_ADMIN_INITIAL_EMAIL`, `APP_ADMIN_INITIAL_PASSWORD`, `APP_ADMIN_INITIAL_PHONE`
- **Payment Gateways (server-managed only):**
  - `PAYMENT_GATEWAY_PROVIDER=AUTO`, `STRIPE_SECRET_KEY`
  - `PAYMENT_SSLCOMMERZ_ENABLED=false` (set `true` only with `SSLCOMMERZ_STORE_ID`, `SSLCOMMERZ_STORE_PASSWD`, `SSLCOMMERZ_IPN_URL`)
- **AI & Email (optional):**
  - `GOOGLE_API_KEY`, `GOOGLE_GEMINI_MODEL=gemini-2.5-flash`
  - `MAIL_ENABLED=false`, `BREVO_API_KEY`, `MAIL_FROM`, `APP_TIMEZONE=Asia/Dhaka`

---

## 4. Verification Snapshot

- **Backend unit & MVC tests (15 suites):** **67 / 67 PASS** (`0` failures, `0` errors, `0` skipped)
  ```powershell
  cd "d:\EduMarket CSE470\backend-main"
  .\mvnw.cmd test "-Dtest=AffiliateTrackingServiceTest,CompetitorBenchmarkServiceTest,LeadKanbanServiceTest,ReportServiceTest,TokenServiceAndAuthTest,PaymentGatewaySecurityTest,Phase1SecurityFilterChainTest,AdminProvisioningAndPortalServiceTest,Phase2AdminSecurityMvcTest,CourseLifecycleAndRevisionTest,Phase3CourseSecurityMvcTest,Phase4PaymentAndLedgerTest,Phase4PaymentMvcTest,Phase5HardeningServiceTest,Phase5HardeningMvcTest" -o
  ```
  *(Note: `EdumarketApplicationTests` requires a live PostgreSQL server and was excluded from the offline unit/MVC run.)*
- **Frontend build & lint:**
  ```powershell
  cd "d:\EduMarket CSE470\frontend"
  npm run build   # PASS: 688 modules transformed, 0 errors
  npm run lint    # PASS: 0 errors (39 pre-existing warnings)
  ```

---

## 5. Next Operational Steps (User Action)

1. Back up PostgreSQL (`pg_dump -Fc edumarket > edumarket_backup.dump`) and apply `V1`–`V4` migrations.
2. Start PostgreSQL, set `APP_ADMIN_INITIAL_EMAIL` + `APP_ADMIN_INITIAL_PASSWORD` (and `APP_SECURITY_TOKEN_SECRET`), and run `EdumarketApplicationTests` + smoke-test `/admin/login`, `/admin`, `/instructor/courses`, `/checkout`, `/notifications`, and `/chatbot`.
3. Review `git status` / `git diff` and commit/push when ready.
