# Phase 2 Report — Admin Portal, Secure Provisioning, Approvals & Monitoring

- **Branch:** `final-merged-v2` (base commit `9e637fe`, no branch switch/commit/push performed)
- **Preserved Uncommitted Files:** `backend-main/src/main/resources/application.properties` (pre-existing local lines 8 & 18 intact) and `frontend/package-lock.json`
- **Phase 1 Integrity:** All 18 Phase 1 security tests continue to pass without regression.

---

## 1. Database Migration Analysis & Details (Task 1)

### Migration Mechanism Check
- Inspected `backend-main/pom.xml`: Flyway is not a dependency in the Maven POM (and offline builds are used), so EduMarket uses versioned SQL migrations in `database/migrations/` using Flyway-compatible naming (`V1__...`, `V2__...`) synced with `database/upgrade_existing_db.sql` and `database/schema.sql`.

### Pre-Execution Migration Checklist
1. **Changes:** `database/migrations/V2__phase2_admin_portal_and_approvals.sql` adds approval/status audit metadata to `users` and `courses`, creates `admin_audit_logs` and `course_review_history`, and adds operational indexes.
2. **Affected Tables:**
   - `users` (non-destructive `ADD COLUMN IF NOT EXISTS`: `approved_by`, `approved_at`, `rejection_reason`, `status_reason`, `status_updated_by`, `status_updated_at`)
   - `courses` (non-destructive `ADD COLUMN IF NOT EXISTS`: `approval_status DEFAULT 'APPROVED'`, `approved_by`, `approved_at`, `rejection_reason`, `updated_at`, plus `chk_courses_approval_status` constraint)
   - `admin_audit_logs` (new table with `FK admin_user_id -> users(user_id) ON DELETE SET NULL`)
   - `course_review_history` (new table with `FK course_id -> courses(course_id) ON DELETE CASCADE`, `FK reviewer_user_id -> users(user_id) ON DELETE SET NULL`)
3. **Backup Requirement:** Operators must take a full logical backup before applying to any live PostgreSQL database:
   `pg_dump -Fc edumarket > edumarket_pre_v2.dump`
4. **Compatibility with Existing Records:**
   - All existing `users` retain their existing `approval_status = 'APPROVED'` and `account_status = 'ACTIVE'` values from `V1`.
   - All existing `courses` default to `approval_status = 'APPROVED'` so existing enrollments, payments, invoices, reviews, and catalog entries remain 100% intact.
   - Zero `DROP TABLE`, `TRUNCATE`, or `DELETE` statements exist anywhere in `V1` or `V2` (verified by automated test `AdminProvisioningAndPortalServiceTest.databaseMigrationFilesAreNonDestructiveAndCompatible`).

---

## 2. Initial Administrator Provisioning (Task 2)

- **Implementation:** `AdminProvisioningService.java` + `InitialAdminProvisioningRunner.java`
- **Environment Variables:**
  - `APP_ADMIN_INITIAL_NAME` (default: `System Administrator`)
  - `APP_ADMIN_INITIAL_EMAIL` (required to trigger provisioning)
  - `APP_ADMIN_INITIAL_PASSWORD` (required, minimum 8 characters, BCrypt hashed)
  - `APP_ADMIN_INITIAL_PHONE` (optional)
- **Safety Guarantees:**
  - Skips cleanly if email/password env vars are blank or password is < 8 chars (never hardcodes credentials).
  - Never overwrites an existing administrator's password hash on restart; ensures `admins` subtype row and `APPROVED`/`ACTIVE` state remain intact so admin is never locked out.
  - Refuses to promote an existing `STUDENT`, `INSTRUCTOR`, or `AFFILIATE` account to `ADMIN`.
  - Skips creating duplicate admins if any `ADMIN` row already exists under another email.
  - Logs `ADMIN_PROVISIONED` to `admin_audit_logs`.
- **Setup Procedure:** Documented in `README.md` and `.env.example`.

---

## 3. Separate Admin Login & User Approval Workflow (Tasks 3 & 5)

- **Backend Admin Login:** `POST /api/auth/admin/login` (`AuthAndWorkspaceController` → `RbacAuthService.adminLogin`)
  - Rate-limited by `RateLimitingFilter` (`15 req/min/IP`).
  - Validates BCrypt hash + `APPROVED`/`ACTIVE` status + `ROLE_ADMIN`.
  - Returns `401` on invalid credentials and `403 FORBIDDEN` if an ordinary `STUDENT`, `INSTRUCTOR`, or `AFFILIATE` attempts to sign in at `/api/auth/admin/login`.
- **Pending Approval Registration Flow:**
  - `app.auth.require-approval-on-register` now defaults to `true`.
  - New `STUDENT`, `INSTRUCTOR`, and `AFFILIATE` registrations are persisted with `approval_status = 'PENDING'`, `account_status = 'ACTIVE'`, and return `token = null` with a clear status message.
  - Pending users are blocked at `POST /api/auth/login` (`403 FORBIDDEN`) and rejected by `BearerTokenAuthenticationFilter` (`401 UNAUTHORIZED`).
  - Rejected users receive their recorded `rejection_reason` when attempting to sign in.
  - Approving an `AFFILIATE` automatically synchronizes `affiliates.status = 'APPROVED'`; rejecting/suspending/deactivating/removing synchronizes `affiliates.status = 'SUSPENDED'`.

---

## 4. Admin Backend API Endpoints (Tasks 6, 7 & 8)

All `/api/admin/**` routes require `ROLE_ADMIN` in both `SecurityConfig` and `@PreAuthorize("hasRole('ADMIN')")` on `AdminController`:

| Method | Endpoint | Description |
| --- | --- | --- |
| `GET` | `/api/admin/dashboard` | Live system metrics (users by role/approval/account status, courses, enrollments, paid revenue, payment statuses, recent audit activity) |
| `GET` | `/api/admin/users` | Filterable user directory (`role`, `approvalStatus`, `accountStatus`, `search`, `includeDeleted`) with subtype & activity counts |
| `GET` | `/api/admin/users/{id}` | Full account, approval, status, and subtype details for a single user |
| `POST` | `/api/admin/users/{id}/approve` | Approve pending/rejected user, record `approved_by`/`approved_at`, sync affiliate status, write audit log |
| `POST` | `/api/admin/users/{id}/reject` | Reject user with reason, bump `token_version`, sync affiliate status, write audit log |
| `POST` | `/api/admin/users/{id}/suspend` | Suspend user with reason, bump `token_version` (immediate session revocation), sync affiliate status, write audit log |
| `POST` | `/api/admin/users/{id}/deactivate` | Deactivate user with reason, bump `token_version`, sync affiliate status, write audit log |
| `POST` | `/api/admin/users/{id}/restore` | Restore suspended/deactivated/soft-removed user back to `ACTIVE`, write audit log |
| `DELETE` | `/api/admin/users/{id}` | Safely soft-remove user (`deleted_at = now()`, `account_status = 'DEACTIVATED'`, `token_version++`) preserving financial/academic records |
| `GET` | `/api/admin/courses` | List/filter courses (`approvalStatus`, `search`) with instructor info and enrollment counts |
| `POST` | `/api/admin/courses/{id}/approve` | Approve course submission, record `course_review_history` and `admin_audit_logs` |
| `POST` | `/api/admin/courses/{id}/reject` | Reject course submission with feedback, record `course_review_history` and `admin_audit_logs` |
| `GET` | `/api/admin/enrollments` | Live read-only enrollment monitoring (`status` filter) |
| `GET` | `/api/admin/payments` | Live read-only payment & transaction monitoring (`status` filter) |
| `GET` | `/api/admin/audit-logs` | Live administrative audit trail (`action`, `targetType`, `limit`) |

*(Administrators are blocked from suspending, deactivating, rejecting, or removing themselves or peer admin accounts.)*

---

## 5. Frontend Pages & Services Added/Updated (Tasks 3 & 4)

- **New:** `frontend/src/pages/AdminLoginPage.jsx` (`/admin/login`) — dedicated administrator sign-in page validating `ADMIN` role and redirecting to `/admin` (blocks/redirects ordinary signed-in users).
- **New:** `frontend/src/pages/AdminDashboardPage.jsx` (`/admin`) + `frontend/src/styles/adminPortal.css` — full live-data Admin Portal featuring:
  1. Overview & live system statistics + recent activity feed
  2. Approval Queues (Pending Students, Pending Teachers, Pending Affiliates, Pending Courses)
  3. User Management (search, filters, detail inspection modal, Approve/Reject/Suspend/Deactivate/Restore/Safe Remove with reason modal)
  4. Course Management (search, approval filter, Approve/Reject)
  5. Payment & Transaction Monitoring (read-only + authenticated PDF invoice download)
  6. Enrollment Monitoring (read-only + status filter)
  7. System Activity & Audit Logs
- **New:** `frontend/src/services/adminService.js` — authenticated `apiClient.js` client for all `/api/admin/**` endpoints.
- **Updated:** `LoginPage.jsx` (added **Admin Login** button), `RegisterPage.jsx` (displays Pending Administrator Approval confirmation screen), `AuthContext.jsx` & `authService.js` (added `adminLogin`, default `ADMIN` route `/admin`), `App.jsx` (wired `/admin/login`, `/admin` protected by `ProtectedWorkspace` for `ADMIN` only, sidebar & home dashboard links).

---

## 6. Testing & Verification Results (Task 9)

### Backend Automated Test Suite
Command:
```powershell
Set-Location 'backend-main'; .\mvnw.cmd test "-Dtest=AffiliateTrackingServiceTest,CompetitorBenchmarkServiceTest,LeadKanbanServiceTest,ReportServiceTest,TokenServiceAndAuthTest,PaymentGatewaySecurityTest,Phase1SecurityFilterChainTest,AdminProvisioningAndPortalServiceTest,Phase2AdminSecurityMvcTest" -o
```
Actual Results (**38/38 PASSED — `BUILD SUCCESS`**):
- `AdminProvisioningAndPortalServiceTest`: **6 run, 0 failures, 0 errors** (provisioning creation, existing password preservation, non-admin promotion refusal, pending registration restriction, student/teacher/affiliate approve & reject + affiliate sync + audit logs, suspend/restore/safe-remove + admin self-protection, non-destructive migration SQL verification)
- `Phase2AdminSecurityMvcTest`: **4 run, 0 failures, 0 errors** (admin login success, invalid admin password `401`, ordinary user attempting admin login `403`, pending user login `403` & token `401`, `/api/admin/**` `401`/`403`/`200` enforcement, immediate token invalidation after suspension)
- `Phase1SecurityFilterChainTest`: **7 run, 0 failures, 0 errors**
- `TokenServiceAndAuthTest`: **8 run, 0 failures, 0 errors**
- `PaymentGatewaySecurityTest`: **3 run, 0 failures, 0 errors**
- `AffiliateTrackingServiceTest`: **2 run, 0 failures, 0 errors**
- `CompetitorBenchmarkServiceTest`: **2 run, 0 failures, 0 errors**
- `LeadKanbanServiceTest`: **3 run, 0 failures, 0 errors**
- `ReportServiceTest`: **3 run, 0 failures, 0 errors**

*(Live PostgreSQL integration test `EdumarketApplicationTests` was intentionally not executed because Phase 2 forbids mutating the user's live DB instance without explicit migration execution.)*

### Frontend Build & Lint
- `Set-Location 'frontend'; npm run build`: **PASS** (`686 modules transformed`, built in `1.20s`).
- `Set-Location 'frontend'; npm run lint` (`oxlint`): **PASS** (`0 errors`, `37` pre-existing React Compiler warnings across `57` files).

---

## 7. Remaining Issues & Phase 3 Scope

- **Phase 3 (Course Creation, Submission & Marketplace Approval Enforcement):**
  - While Phase 2 added `courses.approval_status`, `course_review_history`, and Admin approve/reject controls, instructors do not yet have dedicated `POST /api/courses` / `PUT /api/courses/{id}` submission & reapproval workflows.
  - Public course queries (`CourseService`, `CourseRepository.findAllCatalogCourses`, `StudentWishlistController.listAllCourses`, `PortfolioService`, `CheckoutService`) must be updated in Phase 3 to filter strictly to `approval_status = 'APPROVED'` so unapproved courses never appear publicly or become purchasable.
- **Phase 4 (Payment & Attribution Integrity):**
  - SSLCommerz remains disabled pending verified server-side IPN/Order Validation API integration.
  - Checkout idempotency keys, row-level reward-point locking, and automatic referral/affiliate completion during checkout remain scheduled for Phase 4.
- **Operational Note:** Before running the upgraded app against an existing local PostgreSQL database, back up the DB and apply `V1` and `V2` from `database/migrations/`, then set `APP_ADMIN_INITIAL_EMAIL` and `APP_ADMIN_INITIAL_PASSWORD` in your environment.
