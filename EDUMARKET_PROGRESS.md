# EduMarket Implementation Progress

- **Repository:** `EduMarket CSE470`
- **Active Branch:** `final-merged-v2` (base commit `9e637fe`, uncommitted local changes preserved)
- **Audit Baseline:** [EDUMARKET_AUDIT_REPORT.md](EDUMARKET_AUDIT_REPORT.md)
- **Current Status:** All 5 phases (Phases 0–5) complete — ready for final review, migration execution on backed-up PostgreSQL, and authorized Git commit/push.

---

## Phase Roadmap & Status

| Phase | Scope | Priority | Status | Report |
| --- | --- | --- | --- | --- |
| **Phase 0** | Full Technical & Functional Audit | — | **DONE** | [EDUMARKET_AUDIT_REPORT.md](EDUMARKET_AUDIT_REPORT.md) |
| **Phase 1** | Emergency Security & Auth Foundation | P0 | **DONE** | [PHASE_1_SECURITY_REPORT.md](PHASE_1_SECURITY_REPORT.md) |
| **Phase 2** | Admin Portal, Secure Provisioning, User Approvals & Account Management | P1 | **DONE** | [PHASE_2_ADMIN_REPORT.md](PHASE_2_ADMIN_REPORT.md) |
| **Phase 3** | Course Management, Staged Revisions & Marketplace Approval Enforcement | P1 | **DONE** | [PHASE_3_COURSE_REPORT.md](PHASE_3_COURSE_REPORT.md) |
| **Phase 4** | Verified Payment Gateway Webhooks/IPN, Checkout Atomicity & Referral/Affiliate Integrity | P2 | **DONE** | [PHASE_4_PAYMENT_REPORT.md](PHASE_4_PAYMENT_REPORT.md) |
| **Phase 5** | Analytics, Chatbot, UI Hardening, Refunds & Final Audit Fixes | P2/P3 | **DONE (Awaiting Review)** | [PHASE_5_HARDENING_REPORT.md](PHASE_5_HARDENING_REPORT.md) |

---

## Phase 1 Summary (Completed)
- Eliminated legacy `/api/student-portal/register` account takeover and public `ADMIN` self-registration.
- Upgraded `TokenService` to Jackson-backed HS256 JWTs with `token_version` and live DB checks in `BearerTokenAuthenticationFilter`.
- Enforced strict role separation (`STUDENT` commerce only; `ADMIN` blocked from purchasing) and JWT ownership checks (`SecurityUtils`) across controllers.
- Removed frontend gateway secret inputs and raw card/PIN handling; disabled unverified SSLCommerz flow.
- Standardized frontend services on `apiClient.js`, switched PDF downloads to authenticated fetch, centralized CORS, and added `RateLimitingFilter`.

## Phase 2 Summary (Completed)
- Added non-destructive `V2` migration (`users`/`courses` approval metadata, `admin_audit_logs`, `course_review_history`).
- Implemented idempotent environment-driven `AdminProvisioningService` + `InitialAdminProvisioningRunner` (BCrypt-only, never overwrites existing admin password, never promotes non-admins).
- Added dedicated `POST /api/auth/admin/login`, `/admin/login`, `/admin` Admin Portal, pending user registration workflow (`app.auth.require-approval-on-register=true`), user/course approval queues, account lifecycle controls with immediate token invalidation, monitoring tables, and audit logs.

## Phase 3 Summary (Completed)

1. **Non-Destructive Database Migration (`V3`)**
   - Created `database/migrations/V3__phase3_course_lifecycle_and_reapproval.sql` (synced into `database/upgrade_existing_db.sql` and `database/schema.sql`).
   - Added `is_active`, `submitted_at`, `published_at`, `deleted_at`, and `pending_revision_status` to `courses`; replaced destructive `ON DELETE CASCADE` on `course_review_history.course_id` with `ON DELETE RESTRICT`; created `course_revisions` table with `ON DELETE RESTRICT` FKs and indexes.

2. **Instructor Course Authoring & Staged Revision Workflow**
   - Implemented instructor-only endpoints (`GET /api/courses/mine`, `POST /api/courses`, `PUT /api/courses/{id}`, `POST /api/courses/{id}/submit`, `POST /api/courses/{id}/archive`, `POST /api/courses/{id}/restore`) strictly enforcing `instructorId == claims.userId()` (`ROLE_INSTRUCTOR`).
   - New courses start as `PENDING` (or `DRAFT` when requested) and never appear publicly until approved.
   - Editing substantive fields (`title`, `description`, `level`, `price`) on an already-`APPROVED` course stages a `PENDING_REVIEW` record in `course_revisions` while keeping the live published course intact in catalog, checkout, and enrolled views until an Admin promotes it.

3. **Admin Revision Review & Atomic Promotion**
   - Added `GET /api/admin/course-revisions`, `POST /api/admin/course-revisions/{revisionId}/approve`, and `POST /api/admin/course-revisions/{revisionId}/reject` in `AdminController` / `AdminPortalService`, recording both `course_review_history` and `admin_audit_logs`.
   - Extended `AdminDashboardPage.jsx` with a **Staged Revisions** approval queue displaying side-by-side **Current Live** vs **Proposed Changes** diffs.

4. **Marketplace-Wide Approval Enforcement**
   - Enforced `approval_status = 'APPROVED' AND is_active = TRUE AND deleted_at IS NULL` across `CourseService`, `CourseRepository.findAllCatalogCourses`, `StudentWishlistController`, `PortfolioRepository` (`PortfolioService`), `RecommendationService`, `DiscountCalculationService`, `AutoBroadcastScanner` (using `COALESCE(published_at, approved_at)`), and hard-rejected unapproved/inactive/deleted courses in `CheckoutService`.

5. **Frontend Course Studio & Enriched Catalog**
   - Built `InstructorCoursesPage.jsx` (`/instructor/courses`) + `courseService.js` with create/edit forms, staged-revision status badges, rejection feedback, resubmit, and archive/restore controls.
   - Enriched `GET /api/courses` (`CourseSummaryDto`) and updated `CoursesPage.jsx` + `CheckoutPage.jsx` with level filtering, live ratings/review/student counts, instructor links, and `/checkout?courseId=...` handoff.

6. **Verification**
   - Backend tests: **46/46 passing** (`0` failures, `0` errors) across all 11 test suites (original + Phase 1 + Phase 2 + Phase 3).
   - Frontend build (`npm run build`): **PASS** (`688` modules transformed).
   - Frontend lint (`npm run lint` / `oxlint`): **PASS** (`0` errors).

## Phase 4 Summary (Completed)

1. **Non-Destructive Database Migration (`V4`)**
   - Created `database/migrations/V4__phase4_payments_and_ledgers.sql` (synced into `database/upgrade_existing_db.sql` and `database/schema.sql`).
   - Added `invoice_number_seq`, historical snapshot columns on `invoices` (`currency`, `original_price`, `promo_discount`, `points_redeemed`, `points_discount`, `course_title`), ledger tables with `ON DELETE RESTRICT` FKs (`payment_attempts` with `UNIQUE idempotency_key`, `reward_point_transactions`, `affiliate_commissions` with `UNIQUE (affiliate_id, payment_id, tier)`, `refunds`), and partial unique indexes (`uq_referrals_referred_id`, `uq_affiliate_clicks_enrollment`).

2. **Verified SSLCommerz Flow, `$0` Checkout & Transaction Separation**
   - Implemented hosted SSLCommerz redirect (`PENDING_REDIRECT`) + server-side Order Validation API (`val_id` / `tran_id` / `currency` / exact `amount` verification); payments never transition to `PAID` on session creation.
   - Separated external gateway HTTP calls (in `CheckoutService` / `PaymentGatewayService`, outside `@Transactional`) from atomic DB persistence (`CheckoutSettlementService`, `@Transactional`), with zero self-loopback HTTP calls.
   - Added `Zero-Balance Settlement` for `$0.00` checkouts without triggering Stripe/SSLCommerz minimum charges, plus course price-snapshot verification against payment intents.

3. **Checkout Atomicity, Ledgers & Discount Consolidation**
   - Enforced `idempotencyKey` deduplication via `payment_attempts`, race-free invoice numbering via `invoice_number_seq`, historical invoice snapshots in `InvoiceRepository`, atomic conditional reward-point deduction (`StudentRepository.deductPoints`) + `reward_point_transactions` ledger, and single-source-of-truth discount calculation (`DiscountCalculationService` -> `CheckoutDiscountService`).

4. **Automatic Referral & Affiliate Integrity**
   - Protected referral completion with atomic conditional `PENDING -> SUCCESSFUL` updates (`ReferralRepository.markCompletedIfPending`) and `REFERRAL_BONUS` ledger entries, invoked automatically on verified checkout settlement.
   - Automated affiliate click attribution and Tier-1/Tier-2 commission snapshotting into `affiliate_commissions` with self-referral and 2-node parent cycle (`A -> B -> A`) protection, and updated `AffiliateClickRepository` queries to enforce `e.status IN ('ACTIVE', 'COMPLETED')`.

5. **Verification**
   - Backend tests: **57/57 passing** (`0` failures, `0` errors, `0` skipped) across all 13 unit/MVC test suites (`EdumarketApplicationTests` DB integration test skipped as it requires a live PostgreSQL server).
   - Frontend build (`npm run build`): **PASS** (`688` modules transformed, `0` errors).
   - Frontend lint (`npm run lint` / `oxlint`): **PASS** (`0` errors, `38` pre-existing warnings).

## Phase 5 Summary (Completed)

1. **Security & Export Hardening**
   - Neutralized CSV formula injection (`=`, `+`, `-`, `@`, `\t`, `\r`) and enforced `Locale.US` + `BDT` headers in `ReportService.java`.
   - Replaced raw `Map<String, Object>` request bodies with typed DTOs (`CreateCampaignRequest`, `LogAdMetricsRequest`, `RecordFunnelEventRequest`) and JWT-derived actor IDs in `AdAnalyticsController.java` and `AnalyticsController.java`.
   - Upgraded `GlobalExceptionHandler.java` to return accurate `404`, `400`, and `409` JSON error payloads for missing entities, `NumberFormatException`, type mismatches, malformed JSON, validation errors, and state conflicts.
   - Added instructor/owner scoping, URL/price validation, and single-query batch loading (N+1 fix) in `CompetitorBenchmarkController` / `CompetitorBenchmarkService`.
   - Hardened `SocialPostService.java` with configured `ZoneId` timezone, past-schedule rejection, and `@Transactional` writes.

2. **Chatbot, Recommendations & Notifications**
   - Updated `ChatbotService.java` & `ChatbotController.java` to return the actual created `sessionId`, pass prior conversation history and approved catalog context to Gemini, hide raw exception details, and align `GOOGLE_API_KEY` documentation.
   - Enhanced `RecommendationService.java` with live interest-category, student-major, and instructor-affinity scoring strictly over approved, active, non-deleted, non-enrolled courses.
   - Made `BroadcastService.sendNow(...)` race-free via atomic `NotificationBroadcastRepository.scheduleNowIfScheduled(...)`, fixed `AudienceService.java` 3-letter major matching (`CSE`, `EEE`, `BBA`), and added a student-facing notification inbox in `NotificationCenterPage.jsx`, `StudentPortalPage.jsx`, and `App.jsx`.

3. **Lead Scoring, URLs, Currency & Refunds**
   - Reconciled `LeadScoringService` and `LeadKanbanService` onto a unified scoring formula (`calculateScoreForLead`) and enabled engagement signals for unregistered prospect leads without throwing `400`.
   - Hardened `LandingPageValidator` and `blockUtils.js` (`safeUrl`) to reject protocol-relative `//` and `javascript:`/`data:` URLs.
   - Standardized currency display to `BDT` / `৳` across checkout, invoices, PDFs, catalog, recommendations, analytics, admin portal, and instructor studio.
   - Wired Admin refund execution (`AdminRefundController`, `AdminRefundService`, `RefundResponseDto`, Admin Dashboard Refund button) backed by the Phase 4 `refunds`, `reward_point_transactions` (`REFUND_RESTORE`), `affiliate_commissions` (`REVERSED`), and `admin_audit_logs` tables.

4. **Frontend Cleanup & Verification**
   - Removed fake canned chatbot, fake progress bars, hardcoded unread counts, and static preview tabs from `StudentPortalPage.jsx`; removed hardcoded `userId: 3` from `AnalyticsDashboardPage.jsx`; scoped admin-only affiliate controls in `AffiliateTrackingPage.jsx`.
   - Backend tests: **67/67 passing** (`0` failures, `0` errors, `0` skipped) across all 15 unit/MVC test suites (`EdumarketApplicationTests` DB integration test skipped as it requires a live PostgreSQL instance).
   - Frontend build (`npm run build`): **PASS** (`688` modules transformed, `0` errors).
   - Frontend lint (`npm run lint` / `oxlint`): **PASS** (`0` errors, `39` pre-existing warnings).
   - Handover refreshed in [ANTIGRAVITY_HANDOVER.md](ANTIGRAVITY_HANDOVER.md).
