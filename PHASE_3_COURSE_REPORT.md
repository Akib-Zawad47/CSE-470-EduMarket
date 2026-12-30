# Phase 3 Report — Course Management, Staged Revisions & Marketplace Approval Enforcement

- **Branch:** `final-merged-v2` (base commit `9e637fe`, no branch switch, reset, commit, or push performed)
- **Preserved Uncommitted Files:** `backend-main/src/main/resources/application.properties` (lines 8 & 18 preserved) and `frontend/package-lock.json` (untouched)
- **Database Backup Reminder:** Before applying migrations `V1`, `V2`, and `V3` to a live PostgreSQL instance, run:
  ```bash
  pg_dump -Fc edumarket > edumarket_pre_v2.dump
  ```

---

## 1. Phase 2 Spot-Check Findings & Hardening

Before implementing Phase 3, the requested read-only checks and Phase 2 spot-checks were performed:

1. **Git & Preserved Files:** Verified clean tracking on `final-merged-v2` with `application.properties` lines 8 (`DB_PASSWORD:12345`) and 18 (`GOOGLE_API_KEY:`) and `frontend/package-lock.json` preserved.
2. **`course_review_history` Foreign Keys:** Phase 2 `V2` initially used `ON DELETE CASCADE` on `course_review_history.course_id`. Updated `V2`, `schema.sql`, `upgrade_existing_db.sql`, and `V3` to use non-destructive `ON DELETE RESTRICT` so course review/revision audit history is never silently cascaded.
3. **`/api/auth/login` vs `/api/auth/admin/login`:** Verified `/api/auth/admin/login` enforces `ROLE_ADMIN` (returning `403` for non-admin accounts) and is rate-limited by `RateLimitingFilter`.
4. **Last-Active-Admin Guard:** Verified `AdminPortalService.guardAdminSelfOrPeer` prevents suspending, deactivating, rejecting, or removing any `ADMIN` account (self or peer) via user management, preventing lockout of the last active administrator.
5. **`admin_audit_logs` Columns:** Verified all columns (`audit_id`, `admin_user_id`, `action`, `target_type`, `target_id`, `previous_state`, `new_state`, `reason`, `created_at`) and `ON DELETE SET NULL` FK match `AdminAuditLog.java`.

---

## 2. Non-Destructive Database Migration (`V3`)

- **New file:** `database/migrations/V3__phase3_course_lifecycle_and_reapproval.sql`
- **Synchronized:** `database/upgrade_existing_db.sql` and `database/schema.sql`
- **Changes (strictly idempotent & non-destructive; zero `DROP TABLE`, `TRUNCATE`, `DELETE FROM`, or `ON DELETE CASCADE`):**
  - Adds columns on `courses`: `is_active` (`DEFAULT TRUE`), `submitted_at`, `published_at` (backfilled from `COALESCE(approved_at, created_at)` for existing `APPROVED` courses), `deleted_at`, and `pending_revision_status`.
  - Expands `courses.approval_status` check to `('DRAFT', 'PENDING', 'APPROVED', 'REJECTED')`.
  - Switches `course_review_history.course_id` FK to `ON DELETE RESTRICT`, widens `decision` to `VARCHAR(30)`, and expands allowed decisions to cover revision & archive lifecycle events.
  - Creates `course_revisions` table (`revision_id`, `course_id` `ON DELETE RESTRICT`, `instructor_id` `ON DELETE RESTRICT`, `proposed_title`, `proposed_description`, `proposed_level`, `proposed_price`, `change_summary`, `status` `('PENDING_REVIEW','APPROVED','REJECTED','SUPERSEDED')`, `submitted_at`, `reviewed_by` `ON DELETE SET NULL`, `reviewed_at`, `review_notes`).
  - Creates indexes `idx_courses_public_catalog`, `idx_course_revisions_course_status`, and `idx_course_revisions_status`.

---

## 3. Instructor Course Authoring & Staged Revision APIs

Protected by `SecurityConfig` and `@PreAuthorize("hasRole('INSTRUCTOR')")`, with strict ownership check `course.instructorId.equals(claims.userId())` inside `CourseService`:

| Method | Endpoint | Behavior |
| --- | --- | --- |
| `GET` | `/api/courses` | Public enriched catalog returning **only** `APPROVED`, `is_active = TRUE`, `deleted_at IS NULL` courses (`title`, `description`, `level`, `price`, `instructorId`, `instructorName`, `avgRating`, `reviewCount`, `studentCount`) |
| `GET` | `/api/courses/mine` | Returns all non-deleted courses owned by the signed-in instructor across `DRAFT`/`PENDING`/`APPROVED`/`REJECTED`, plus any pending/latest staged revision |
| `POST` | `/api/courses` | Creates a new course owned by `claims.userId()` starting in `PENDING` (or `DRAFT` when `submitForReview=false`), never `APPROVED`; logs `SUBMITTED` in `course_review_history` |
| `PUT` | `/api/courses/{id}` | Updates `DRAFT`/`PENDING`/`REJECTED` courses in place. For already-`APPROVED` courses, stages substantive edits (`title`, `description`, `level`, `price`) in `course_revisions` (`PENDING_REVIEW`) without mutating the live published course row; supersedes prior pending revisions and logs `REVISION_SUBMITTED` |
| `POST` | `/api/courses/{id}/submit` | Submits/resubmits a `DRAFT` or `REJECTED` course to `PENDING` |
| `POST` | `/api/courses/{id}/archive` | Deactivates (`is_active = FALSE`) a course to hide it from public discovery and new checkouts while preserving existing student enrollments, payments, and invoices |
| `POST` | `/api/courses/{id}/restore` | Restores an archived course to `is_active = TRUE` |

---

## 4. Admin Staged Revision Review APIs

Protected by `/api/admin/** -> hasRole("ADMIN")` and `@PreAuthorize("hasRole('ADMIN')")`:

| Method | Endpoint | Behavior |
| --- | --- | --- |
| `GET` | `/api/admin/course-revisions` | Lists staged revisions (filterable by `status=PENDING_REVIEW`) with side-by-side live (`current*`) vs proposed (`proposed*`) fields |
| `POST` | `/api/admin/course-revisions/{revisionId}/approve` | Atomically promotes proposed fields onto `courses`, sets revision & `pending_revision_status` to `APPROVED`, writes `REVISION_APPROVED` to `course_review_history` and `COURSE_REVISION_APPROVED` to `admin_audit_logs` |
| `POST` | `/api/admin/course-revisions/{revisionId}/reject` | Keeps live published `courses` fields untouched, marks revision & `pending_revision_status` as `REJECTED` with feedback notes, writes `REVISION_REJECTED` and `COURSE_REVISION_REJECTED` |

---

## 5. Marketplace-Wide Approval & Visibility Enforcement

Verified enforcement of `approval_status = 'APPROVED' AND is_active = TRUE AND deleted_at IS NULL` across all discovery, recommendation, promotion, broadcast, and checkout paths:

- `CourseService.listCourses()` & `CourseRepository.findAllCatalogCourses()`
- `StudentWishlistController.listAllCourses()` & `addToWishlist(...)` (rejects bookmarking unapproved/inactive courses)
- `PortfolioRepository.findCourses(...)` & `PROFILE_SELECT` `course_count` (`PortfolioService`)
- `RecommendationService.getRecommendationsForStudent(...)`
- `DiscountCalculationService.calculate(...)` (throws `IllegalArgumentException` if any requested course is unapproved/inactive/deleted)
- `AutoBroadcastScanner` (`NEW_COURSES_SQL` uses `approval_status = 'APPROVED' AND is_active = TRUE AND deleted_at IS NULL AND COALESCE(c.published_at, c.approved_at) > now() - interval '24 hours'`; `NEW_PROMOTIONS_SQL` also enforces approved/active/non-deleted course)
- `CheckoutService.previewCart(...)` (invoked by both `createPaymentIntent` and `processCheckout`) hard-rejects unapproved, archived, or soft-deleted courses while leaving already-enrolled students' existing enrollments and invoices intact.

---

## 6. Frontend UI Updates

- **New:** `frontend/src/pages/InstructorCoursesPage.jsx` (`/instructor/courses`) + `frontend/src/services/courseService.js` — Instructor Course Studio with course creation, edit/staged-revision modal, approval & revision status badges, admin rejection feedback, resubmit, and archive/restore controls.
- **Updated:** `frontend/src/pages/AdminDashboardPage.jsx` + `frontend/src/services/adminService.js` — Added **Staged Revisions** queue card and side-by-side live vs proposed diff table with **Approve & Promote** and **Reject** modals.
- **Updated:** `frontend/src/pages/CoursesPage.jsx` + `frontend/src/pages/CheckoutPage.jsx` — Displays enriched level, rating/review count, learner count, instructor link, working filters/sorting, and `/checkout?courseId=...` pre-selection handoff.
- **Updated:** `frontend/src/App.jsx` — Wired `/instructor/courses` (`INSTRUCTOR` only) into routes, sidebar navigation, and home cards.

---

## 7. Verification Results

### Backend Automated Tests
Command:
```powershell
Set-Location 'backend-main'; .\mvnw.cmd test "-Dtest=AffiliateTrackingServiceTest,CompetitorBenchmarkServiceTest,LeadKanbanServiceTest,ReportServiceTest,TokenServiceAndAuthTest,PaymentGatewaySecurityTest,Phase1SecurityFilterChainTest,AdminProvisioningAndPortalServiceTest,Phase2AdminSecurityMvcTest,CourseLifecycleAndRevisionTest,Phase3CourseSecurityMvcTest" -o
```
Actual Results (**46/46 PASSED — `BUILD SUCCESS`**):
- `CourseLifecycleAndRevisionTest`: **6 run, 0 failures, 0 errors** (pending initial status & public catalog filtering, instructor ownership denial, staged revision preserving live course until admin approval, admin revision rejection preserving live course, checkout/recommendation/discount/broadcast enforcement, non-destructive `V3` migration verification)
- `Phase3CourseSecurityMvcTest`: **2 run, 0 failures, 0 errors** (enriched public catalog, `401`/`403`/`200`/`201` role enforcement on `/api/courses/mine` & authoring writes, `403`/`200` on `/api/admin/course-revisions/**`)
- `Phase2AdminSecurityMvcTest`: **4 run, 0 failures, 0 errors**
- `AdminProvisioningAndPortalServiceTest`: **6 run, 0 failures, 0 errors**
- `Phase1SecurityFilterChainTest`: **7 run, 0 failures, 0 errors**
- `TokenServiceAndAuthTest`: **8 run, 0 failures, 0 errors**
- `PaymentGatewaySecurityTest`: **3 run, 0 failures, 0 errors**
- `AffiliateTrackingServiceTest`: **2 run, 0 failures, 0 errors**
- `CompetitorBenchmarkServiceTest`: **2 run, 0 failures, 0 errors**
- `LeadKanbanServiceTest`: **3 run, 0 failures, 0 errors**
- `ReportServiceTest`: **3 run, 0 failures, 0 errors**

*(Skipped DB integration test: `EdumarketApplicationTests` was not executed against a live PostgreSQL instance to avoid mutating the user's local database before manual backup and migration execution.)*

### Frontend Production Build & Lint
- `Set-Location 'frontend'; npm run build`: **PASS** (`688` modules transformed, `0` errors).
- `Set-Location 'frontend'; npm run lint` (`oxlint`): **PASS** (`0` errors, pre-existing React Compiler warnings only).
