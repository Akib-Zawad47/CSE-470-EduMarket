# EduMarket Phase 5 Report — Analytics, Chatbot, UI Hardening & Final Audit Fixes

- **Branch:** `final-merged-v2` (base commit `9e637fe`, no commits/pushes performed; pre-existing uncommitted changes in `backend-main/src/main/resources/application.properties` lines 8 & 18 and `frontend/package-lock.json` preserved)
- **Date:** 2026-12-25
- **Status:** **COMPLETE** (all 5 audit remediation phases finished)

---

## 1. Security & Export Hardening

- **CSV Formula Injection & Locale (`ReportService.java`)**
  - Neutralized OWASP spreadsheet formula injection by prefixing cells beginning with `=`, `+`, `-`, `@`, `\t`, or `\r` (including after leading whitespace) with `'`, collapsing embedded CR/LF, and doubling quotes.
  - Enforced `Locale.US` across all `String.format(...)` calls and updated CSV currency headers to `BDT`.
- **Typed DTOs for Analytics (`AdAnalyticsController.java`, `AnalyticsController.java`)**
  - Replaced raw `Map<String, Object>` parsing with typed request DTOs (`CreateCampaignRequest`, `LogAdMetricsRequest`, `RecordFunnelEventRequest`), strict field/range validation, and JWT-derived `userId`/`adminId` (eliminating hardcoded `userId: 3L`).
- **Accurate HTTP Error Handling (`GlobalExceptionHandler.java`)**
  - Returns `404 NOT_FOUND` for `NoSuchElementException`, `EntityNotFoundException`, and `"not found"` `IllegalArgumentException`s; `400 BAD_REQUEST` for `NumberFormatException`, `MethodArgumentTypeMismatchException`, `HttpMessageNotReadableException`, `MissingServletRequestParameterException`, and `MethodArgumentNotValidException`; `409 CONFLICT` for `IllegalStateException`; and preserves exact status codes for `ResponseStatusException`.
- **Competitor Benchmarking Ownership & N+1 Fix (`CompetitorBenchmarkController.java`, `CompetitorBenchmarkService.java`)**
  - Scoped `INSTRUCTOR` reads and mutations strictly to courses owned by `claims.userId()` (`403 FORBIDDEN` on foreign courses), while `ADMIN` retains full oversight.
  - Eliminated N+1 queries in `getAllBenchmarks()` / `getBenchmarksForInstructor()` via a single `competitorPriceRepository.findAll()` grouped by `courseId`.
  - Added strict name length, finite price bounds, and `http(s)://` URL validation (blocking `//` protocol-relative URLs).
- **Social Auto-Poster Hardening (`SocialPostService.java`)**
  - Standardized timestamps onto the configured `edumarket.notifications.timezone` (`Asia/Dhaka`), rejected past `scheduledTime` values when `publishNow == false`, and wrapped writes in `@Transactional`.

---

## 2. Chatbot, Recommendations & Notifications

- **Chatbot Session Persistence & Context (`ChatbotService.java`, `ChatbotController.java`)**
  - `processMessage(...)` now returns `ChatResponse` containing the **actual created `sessionId`** (fixing the `null` session ID returned on first message).
  - Feeds up to 12 prior conversation turns (`ChatMessageRepository`) plus the live approved course catalog (with BDT prices) into the Gemini prompt.
  - Replaced raw exception leakage (`"AI Error: " + e.getMessage()`) and `e.printStackTrace()` with SLF4J logging and a safe user-facing fallback.
  - Aligned `.env.example` and runtime guidance to `GOOGLE_API_KEY` (matching `application.properties` line 18).
- **Live Interest/Enrollment Recommendations (`RecommendationService.java`)**
  - Filters out unapproved, inactive, deleted, and already-enrolled courses, and dynamically ranks approved courses using `student_interests` / `interest_categories`, `students.major`, and instructor affinity when stored recommendations are absent or sparse.
- **Broadcast Atomicity, 3-Letter Majors & Student Inbox (`BroadcastService.java`, `NotificationBroadcastRepository.java`, `AudienceService.java`, `NotificationCenterPage.jsx`, `App.jsx`)**
  - Replaced read-check-save in `BroadcastService.sendNow(...)` with atomic conditional `NotificationBroadcastRepository.scheduleNowIfScheduled(...)` (`WHERE status = 'SCHEDULED'`).
  - Lowered `AudienceService.RELATED_TO_COURSE_SQL` token length from `>= 4` to `>= 3` (excluding common stop words) so 3-letter majors (`CSE`, `EEE`, `BBA`) match properly.
  - Opened `/notifications` to all authenticated users: non-admins see a scoped **Personal Notifications Inbox** (`GET /api/v1/notifications/inbox/{userId}` with mark-read / mark-all-read), while admins retain the Broadcast Manager and cross-student inspector.

---

## 3. Lead Scoring, URL Validation, Currency Consistency & Admin Refunds

- **Lead Scoring + Kanban Reconciliation (`LeadScoringService.java`, `LeadKanbanService.java`)**
  - Exposed `LeadScoringService.calculateScoreForLead(Lead)` and wired `LeadKanbanService` to compute stage-move and creation scores with the exact same formula so the two modules no longer overwrite each other's scores.
  - Enabled `recordEngagementSignal(...)` for unregistered prospect leads (inserting anonymous `user_id = NULL` funnel events and applying weighted deltas directly instead of throwing `400`).
- **Landing Page URL Hardening (`LandingPageValidator.java`, `frontend/src/components/builder/blockUtils.js`)**
  - Added server-side URL validation across all block `props` (`url`, `buttonLink`, `link`, `href`) and updated frontend `safeUrl()` to block protocol-relative `//` URLs alongside `javascript:` / `data:` schemes.
- **Unified Currency (`BDT` / `৳`)**
  - Standardized currency across `CheckoutService`, `CheckoutSettlementService`, `PaymentGatewayService`, `Invoice`, `PaymentAttempt`, `PdfInvoiceGenerator`, `PdfCampaignReportGenerator`, `ReportService`, `CoursesPage.jsx`, `CheckoutPage.jsx`, `InvoicesPage.jsx`, `AnalyticsDashboardPage.jsx`, `AdCampaignSection.jsx`, `AdminDashboardPage.jsx`, `InstructorCoursesPage.jsx`, `CourseRecommendations.jsx`, and `CourseRecommendationsPage.jsx`.
- **Admin Refund Workflow (`AdminRefundController.java`, `AdminRefundService.java`, `RefundResponseDto.java`, `AdminDashboardPage.jsx`, `adminService.js`)**
  - Wired `POST /api/admin/payments/{paymentId}/refund` and `GET /api/admin/refunds` (`ROLE_ADMIN` only): transitions `PAID` -> `REFUNDED`, cancels the linked enrollment, records a `PROCESSED` entry in `refunds`, restores redeemed reward points via `REFUND_RESTORE` in `reward_point_transactions`, reverses `EARNED` rows in `affiliate_commissions`, and logs `PAYMENT_REFUNDED` in `admin_audit_logs`.

---

## 4. Frontend Cleanup

- **`StudentPortalPage.jsx`**: Removed canned keyword chatbot, fake `course.progress` bars, hardcoded `Unread Messages: 3`, fallback `120` points, and static preview tabs (`messages`/`payments`/`invoices`/`referrals`). Wired the floating chatbot popup to live `POST /api/chatbot/ask` (tracking `sessionId`), added a live **Notifications** tab with unread badge + mark-read controls, and linked sidebar items to real pages.
- **`AnalyticsDashboardPage.jsx`**: Removed hardcoded `userId: 3` in event recording (actor derived from JWT on backend).
- **`AffiliateTrackingPage.jsx`**: Hid admin-only approval/suspension controls and cross-affiliate click simulation form from non-admin affiliate accounts.

---

## 5. Verification Results

| Suite / Check | Result | Exact Counts |
| --- | --- | --- |
| Backend unit & MVC tests (all 15 suites) | **PASS** | **67 run, 0 failures, 0 errors, 0 skipped** |
| — Phases 0–3 suites (11 classes) | **PASS** | 46/46 passing |
| — Phase 4 suites (`Phase4PaymentAndLedgerTest`, `Phase4PaymentMvcTest`) | **PASS** | 11/11 passing |
| — Phase 5 suites (`Phase5HardeningServiceTest`, `Phase5HardeningMvcTest`) | **PASS** | 10/10 passing |
| — Skipped DB integration test (`EdumarketApplicationTests`) | **NOT RUN (requires live PostgreSQL)** | Excluded from unit/MVC filter |
| Frontend production build (`npm run build`) | **PASS** | 688 modules transformed in 1.23s, 0 errors |
| Frontend linter (`npm run lint` / `oxlint`) | **PASS** | 0 errors (39 pre-existing warnings) |
