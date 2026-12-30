# EduMarket — Complete Technical & Functional Audit Report

- **Project:** EduMarket — EdTech Course Marketing & Student Acquisition Platform
- **Repository Root:** `d:\EduMarket CSE470`
- **Active Git Branch:** `final-merged-v2` (tracking `origin/final-merged-v2`)
- **HEAD Commit:** `9e637fe` — *"Finalize RBAC, campaign delete, profile cleanup, and auth fetch wrapper"*
- **Uncommitted Working Tree Files (observed, not modified):**
  - `backend-main/src/main/resources/application.properties` (local edits introducing weak DB password fallback `12345` and renaming `GOOGLE_GEMINI_API_KEY` to `GOOGLE_API_KEY`)
  - `frontend/package-lock.json`
- **Audit Mode:** Strictly read-only static code, configuration, and schema inspection. No source, config, or database files were modified, moved, deleted, committed, or pushed.

> **Verification Honesty Note:** Every finding below is grounded in direct inspection of source files, SQL scripts, and configuration. No live PostgreSQL database, live Spring Boot server, live Stripe/SSLCommerz sandbox, live Brevo SMTP/API, or live Google Gemini API calls were executed during this audit; runtime-dependent behaviors are marked **`NOT TESTED`** (or qualified accordingly) where static analysis alone cannot prove end-to-end execution.

---

## 1. Project Architecture Overview

EduMarket is a four-part monorepo integrating 20 team features into one unified Spring Boot + React application:

| Layer | Technology & Version | Location | Summary |
|---|---|---|---|
| **Backend API** | Java 21, Spring Boot 4.1.2, Spring Security, Spring Data JPA, Spring JDBC, Spring AI 1.1.6 (`google-genai`), Jackson 3 (`tools.jackson.*`) | `backend-main/` (`com.team.edumarket.*`) | 170 main Java files (2 config, 24 controllers, 57 DTOs, 25 models, 27 repositories, 3 security classes, 31 services, 1 main class) + 5 test files (`10` unit tests across 4 mocked service suites + context load test). |
| **Frontend SPA** | React 19, Vite 8, React Router 7, Recharts, plain CSS (no Tailwind installed) | `frontend/src/` | 23 pages, 12 components, 1 context (`AuthContext`), 14 API services, 11 stylesheets, 1 utility. |
| **Database** | PostgreSQL (local or Supabase) | `database/` | `schema.sql` (32 tables + 3 reporting views), `data.sql` (sample seed data), `upgrade_existing_db.sql` (idempotent patch), and outdated duplicate `database_creation_query.sql`. |
| **AI Microservice** | Python FastAPI (stub) | `ai-microservice/` | `main.py` (19 lines) + `requirements.txt`. **Not wired to Spring Boot** — returns hardcoded `[101, 105, 203]` with `# TODO: Implement Scikit-learn KNN`. |

### Communication & Authentication Architecture
1. **Primary Auth (`RBAC Bearer Token`):**
   - `LoginPage.jsx` / `RegisterPage.jsx` / `RbacWorkspacePage.jsx` → `AuthContext.jsx` → `authService.js` → `POST /api/auth/login` or `POST /api/auth/register` (`AuthAndWorkspaceController.java`).
   - `RbacAuthService.java` verifies credentials via `BCryptPasswordEncoder` (with an unsafe plaintext fallback) and issues a custom 2-part HMAC-SHA256 token via `TokenService.java` (`base64url(flatJson).base64url(sig)`, TTL `86400s`, hardcoded fallback secret `"change-me-in-production-edumarket-secret-key"`).
   - `AuthContext.jsx` stores the token in `localStorage['edumarket_auth_token']`.
   - `frontend/src/main.jsx:8-36` globally monkey-patches `window.fetch` to inject `Authorization: Bearer <token>` on requests matching `API_BASE_URL` (except `/api/auth/login` and `/api/auth/register`).
   - `BearerTokenAuthenticationFilter.java` validates the token signature/expiry and sets `SecurityContextHolder` to `TokenClaims` + `ROLE_<role>` **without querying the database** (no revocation/status check).
   - `SecurityConfig.java:59-145` uses stateless sessions, JSON 401/403 handlers, role-based URL matchers, and ends with `.anyRequest().authenticated()`.
   - `WorkspaceAccessInterceptor.java` enforces `{ownerUserId} == claims.userId()` on `/api/workspaces/**` (bypassed for `ADMIN`).
2. **Parallel Legacy Auth (`Student Portal` / `BuilderRoleGuard`):**
   - `StudentPortalPage.jsx` and `BuilderRoleGuard.jsx` still contain a second, un-tokenized auth flow calling `POST /api/student-portal/login` and `/api/student-portal/register` (`StudentWishlistController.java`) and storing raw unsigned JSON in `localStorage['edumarket_student']` and `localStorage['edumarket_student_user']`.
   - `landingPageService.js` reads `edumarket_student_user.role` and sends a spoofable `X-User-Role` header to `LandingPageController.java`.

### Key Architectural Conflicts & Duplications
- **Two parallel auth/session systems** (`edumarket_auth_token` vs. `edumarket_student` + `edumarket_student_user`).
- **Two JPA entities per table** for both `users` (`RbacUser` + `UserAccount`) and `students` (`Student` `@Immutable` + `StudentAccount`).
- **Three incompatible Course Catalog endpoints** (`/api/courses` returning 3 fields, `/api/v1/checkout/catalog`, `/api/student-portal/courses`).
- **Two competing Discount engines** (`DiscountCalculationService` for `/pricing` vs. `CheckoutDiscountService` for `/checkout`) with subtly diverging behavior.
- **Two competing Lead services** writing conflicting values into `leads.score` (`LeadScoringService` vs. `LeadKanbanService`).
- **Two funnel-event ingestion endpoints** (`POST /api/v1/analytics/events` allowing 6 types vs. `POST /api/v1/checkout/funnel-event` allowing 8 types) and two JS trackers (`analyticsTracker.js` dead vs. `checkoutService.trackFunnelEvent`).
- **Two frontend API env vars** (`VITE_API_BASE_URL` with `/api` inconsistency in `leadScoringService.js`, vs. `VITE_API_URL` in `portfolioService.js`).
- **Inconsistent currency** across backend, PDFs, and UI (`$`/`USD` vs. `৳`/`BDT` on `4000–6000` seed prices).

---

## 2. Existing Feature Inventory

| # | Feature / Module | Frontend Route & Page | JS Service | Backend Controller & Base Path | Service Layer | Primary DB Tables / Views |
|---|---|---|---|---|---|---|
| F1 | RBAC, Auth & Workspaces | `/login`, `/register`, `/profile`, `/workspace` (`LoginPage`, `RegisterPage`, `ProfilePage`, `RbacWorkspacePage`) | `authService.js`, `AuthContext.jsx` | `AuthAndWorkspaceController` (`/api/auth/*`, `/api/workspaces/*`) | `RbacAuthService`, `TokenService` | `users`, `students`, `instructors`, `admins`, `affiliates` |
| F2 | Ad Tracking & Campaign Dashboard | `/analytics` (`AnalyticsDashboardPage` → `AdCampaignSection`) | `apiClient.js` | `AdAnalyticsController` (`/api/v1/analytics/campaigns`) | *(Direct JDBC in controller)* | `campaigns`, `ad_metrics`, `campaign_audit_logs`, `v_campaign_performance` |
| F3 | Multi-Channel Social Auto-Poster | `/analytics` (`SocialAutoPosterSection`) | `apiClient.js` | `SocialPostController` (`/api/v1/social-posts`) | `SocialPostService` (`@Scheduled`) | `social_posts` |
| F4 | Course Recommendation Engine | `/recommendations` (`CourseRecommendationsPage`; unused `CourseRecommendations`) | Bare `fetch` | `RecommendationController` (`/api/recommendations`) | `RecommendationService` | `recommendations`, `courses` (+ unintegrated `ai-microservice/main.py`) |
| F5 | Custom Instructor Portfolios | `/instructors`, `/instructors/:id` (`InstructorListPage`, `InstructorPortfolioPage`) | `portfolioService.js` | `PortfolioController` (`/api/public/instructors`) | `PortfolioService` | `instructors`, `users`, `courses`, `reviews`, `enrollments` |
| F6 | Course Advisor ChatBot (EduBot) | `/chatbot` (`ChatbotPage`), static `/chatbot.html`, popup in `StudentPortalPage` | Bare `fetch` | `ChatbotController` (`/api/chatbot/ask`) | `ChatbotService` (Spring AI Gemini) | `chat_sessions`, `chat_messages` |
| F7 | Direct Messaging System | `/messages` (`MessagesPage`) | `messageService.js` | `DirectMessageController` (`/api/messages`) | `DirectMessagingService` | `message_threads`, `messages`, `users` |
| F8 | Dynamic Landing Page Builder | `/builder`, `/builder/new`, `/builder/:id`, `/builder/view/:slug` (`LandingPage*Page`) | `landingPageService.js`, `portfolioService.js` | `LandingPageController` (`/api/landing-pages`, `/api/public/landing-pages`) | `LandingPageService`, `LandingPageValidator` | `landing_pages`, `instructors`, `courses` |
| F9 | Student Acquisition Kanban | `/leads/kanban` (`LeadKanbanPage`) | `leadKanbanApi.js` | `LeadKanbanController` (`/api/leads/kanban`) | `LeadKanbanService` | `leads`, `landing_pages` |
| F10 | Targeted Discount & Promotion Engine | `/pricing` (`PricePreviewPage`) | `pricingApi.js` | `PricingController` (`/api/cart/price-preview`) | `DiscountCalculationService` | `courses`, `promotions` |
| F11 | Lead Scoring & Prioritization | `/leads/scoring` (`LeadScoringPage`) | `leadScoringService.js` | `LeadScoringController` (`/api/leads`) | `LeadScoringService` | `leads`, `funnel_events`, `users`, `landing_pages` |
| F12 | Integrated Checkout, Payments & Invoicing | `/checkout`, `/invoices` (`CheckoutPage`, `InvoicesPage`) | `checkoutService.js` | `CheckoutController`, `InvoiceController`, `PaymentGatewayController` | `CheckoutService`, `CheckoutDiscountService`, `PaymentGatewayService`, `InvoiceService`, `PdfInvoiceGenerator` | `courses`, `promotions`, `students`, `enrollments`, `payments`, `invoices`, `funnel_events` |
| F13 | Student Portal & Wishlist | `/student-portal` (`StudentPortalPage`) | `wishlistService.js` | `StudentWishlistController` (`/api/wishlist`, `/api/student-portal`) | *(Direct JDBC in controller)* | `wishlists`, `courses`, `users`, `students`, `reviews` |
| F14 | Automated Notification Broadcaster | `/notifications` (`NotificationCenterPage`) | Inline `httpJson` | `NotificationController` (`/api/v1/notifications`) | `BroadcastService`, `AutoBroadcastScanner`, `AudienceService`, `SegmentService`, `EmailService`, `NotificationLookupService` | `notification_broadcasts`, `notifications`, `segments`, `segment_members`, `courses`, `promotions`, `students`, `users` |
| F15 | Student Referral & Reward Program | `/referrals` (`ReferralRewardsPage`) | `referralApi.js` | `ReferralController`, `RewardController` (`/api/referrals`, `/api/rewards`) | `ReferralService`, `RewardService` | `referrals`, `students`, `payments`, `enrollments` |
| F16 | Affiliate & Influencer Tracking | `/affiliates` (`AffiliateTrackingPage`) | `affiliateApi.js` | `AffiliateController` (`/api/affiliates`) | `AffiliateTrackingService` | `affiliates`, `affiliate_clicks`, `courses`, `enrollments`, `payments` |
| F17 | Trending Course Analytics | `/analytics` (`AnalyticsDashboardPage`) | `apiClient.js` | `AnalyticsController` (`/api/v1/analytics/trending`) | `AnalyticsService` | `v_trending_courses`, `courses`, `funnel_events` |
| F18 | Course Performance & Drop-off Funnel | `/analytics` (`AnalyticsDashboardPage`) | `apiClient.js`, `checkoutService.js` (dead `analyticsTracker.js`) | `AnalyticsController` (`/api/v1/analytics/funnel/{id}`, `/events`) | `AnalyticsService` | `v_course_funnel`, `funnel_events` |
| F19 | Exportable Campaign Audit Reports | `/analytics` (`AdCampaignSection`) | `apiClient.downloadFile` | `ReportController` (`/api/v1/reports/campaign/{id}/export[ /pdf ]`) | `ReportService`, `PdfCampaignReportGenerator` | `v_campaign_performance`, `campaign_audit_logs` |
| F20 | Competitor Price Benchmarking | `/benchmarks` (`CompetitorBenchmarkPage`) | `benchmarkApi.js` | `CompetitorBenchmarkController` (`/api/benchmarks`) | `CompetitorBenchmarkService` | `competitor_prices`, `courses` |
| Core | Course Catalog & Course Management | `/courses` (`CoursesPage`) | `apiClient.js` | `CourseController` (`GET /api/courses`) | `CourseService` | `courses` |
| Core | Role Dashboards (Admin / Teacher / Student / Affiliate) | `/workspace`, `/student-portal` *(No Admin or Teacher dashboards)* | — | `AuthAndWorkspaceController` | `RbacAuthService.getWorkspaceSummary` | *(Static lists only)* |

---

## 3. Feature-by-Feature Audit Results

Status legend:
- **`PASS`** — Works end-to-end per design with no blocking defects (minor hygiene items may still exist).
- **`PARTIALLY WORKING`** — Core path works, but suffers from bugs, missing auth/ownership checks, simulated pieces, or missing requirements.
- **`FAIL`** — Broken end-to-end, critically insecure, or completely missing core functionality.
- **`NOT TESTED`** — Dependent on external services or live DB runtime not executed in this read-only audit.

| Feature | Audit Status | Live Runtime | Evidence-Backed Summary |
|---|---|---|---|
| **User Registration & Login** | **FAIL** | NOT TESTED | (1) Anyone can self-register as `ADMIN` (`RbacAuthService.java:17`, `RegisterPage.jsx:6`). (2) Every non-admin (`STUDENT`, `INSTRUCTOR`, `AFFILIATE`) who logs in or registers is redirected to `/workspace` (`LoginPage.jsx:17`, `RegisterPage.jsx:47`), which is `ADMIN`-only (`App.jsx:865`) → immediate **403 Access Denied**. (3) `LoginPage.jsx:6-11` demo passwords (`EduMarket123!`) do not match `database/data.sql:8-17` (`hash_admin`, `hash_inst1`, etc.), and hardcode credentials in client JS. (4) No `PENDING` approval workflow. (5) Legacy `POST /api/student-portal/register` allows **account takeover of any user including Admin**. |
| **RBAC & Workspaces (F1)** | **PARTIALLY WORKING** | NOT TESTED | `SecurityConfig.java` locks routes by role and ends with `.anyRequest().authenticated()`, and `WorkspaceAccessInterceptor` enforces `{ownerUserId}` on `/api/workspaces/**`. However: (1) zero non-auth controllers derive actor ID from `TokenClaims` (systemic IDOR); (2) `ADMIN` is permitted on student checkout/wishlist/referral/reward endpoints (`SecurityConfig.java:126-135`); (3) `RbacWorkspacePage` returns static hardcoded text and even blocks Admin from previewing other role panels (`RbacWorkspacePage.jsx:235`); (4) token secret falls back to hardcoded string with no server-side revocation. |
| **Admin Dashboard & User Management** | **FAIL** | NOT TESTED | **Does not exist.** No `/admin/login`, no `/admin` dashboard, no pending user approval queue, no course approval queue, no user list/suspend/deactivate/remove endpoints. `ProfilePage.jsx:12` links Admins to `/invoices`, which throws a frontend 403 (`App.jsx:765`). |
| **Teacher / Instructor Dashboard** | **FAIL** | NOT TESTED | **Does not exist.** Instructors only have scattered individual pages (`/builder`, `/analytics`, `/benchmarks`, `/leads/*`, `/messages`). Cannot create, edit, or manage their own courses. |
| **Student Dashboard & Wishlist (F13)** | **PARTIALLY WORKING** | NOT TESTED | Wishlist CRUD against `wishlists` and real enrollment IDs work, **but** `StudentPortalPage.jsx` forces a broken second login (`localStorage` key mismatch `edumarket_student` vs. `edumarket_student_user`), calls legacy `/api/student-portal/login` (and `/register` with takeover bug), fabricates course progress (`72%`/`45%`), hardcodes unread count (`3`), reward points (`?? 120`), fake Messages/Payments/Invoices/Referrals tabs, a fake canned floating chatbot, and reads all students' PII via `GET /api/v1/checkout/students`. |
| **Course Catalog & Course Management** | **FAIL** | NOT TESTED | **No course creation, edit, delete, publish, or approval workflow exists** (`CourseController` has only `GET /api/courses`). Furthermore, commit `9e637fe` broke `CoursesPage.jsx`: it calls `/api/courses`, which returns only `{courseId, title, price}` (`CourseSummaryDto`), breaking level filters (0 results), rating sort (no-op), descriptions, instructor names, and displaying hardcoded `4.8` stars. |
| **Course Recommendations (F4)** | **FAIL** | NOT TESTED | No recommendation algorithm runs anywhere — `RecommendationService` only reads static rows from `recommendations`; `ai-microservice/main.py` is an uncalled FastAPI stub returning `[101, 105, 203]`; `InterestCategory` / `student_interests` tables are missing from `database/schema.sql` and unused in UI; `CourseRecommendationsPage.jsx` defaults to `studentId=1` (Admin!) with an editable IDOR input and drops course ID on `/checkout` link. |
| **Instructor Profiles (F5)** | **PARTIALLY WORKING** | NOT TESTED | Public directory, search, live-computed ratings/counts, and bio/name updates work. Broken/incomplete: `PUT /api/public/instructors/{id}` has no ownership check (any instructor can edit any user without `@Transactional` or role check); `avatarUrl` is silently dropped on save; "Edit Profile" button shows to anonymous users; "Message Instructor" and "Enroll Now" modals are toast-only stubs; `portfolioService.js` uses `VITE_API_URL` instead of `VITE_API_BASE_URL`; `avgRating=0` renders as `"5.0"`. |
| **Course Advisor ChatBot (F6)** | **PARTIALLY WORKING** | NOT TESTED (Gemini) | `ChatbotController.java:26` echoes `request.getSessionId()` instead of the newly created session ID → **every message creates a brand-new `chat_sessions` row**. No conversation history or DB course/discount data is passed to Gemini (generic replies only). Raw exception text leaks as `"AI Error: ..."`. Unauthenticated `permitAll` endpoint allows arbitrary `userId` (defaults to `1`, Admin). Env var mismatch (`GOOGLE_API_KEY` in `application.properties` vs `GOOGLE_GEMINI_API_KEY` in `ChatbotService` error & `.env.example`). StudentPortal popup is completely fake canned responses. |
| **Direct Messaging (F7)** | **PARTIALLY WORKING** | NOT TESTED | Thread listing, creation, message sending, and read-status schema work between `STUDENT` and `INSTRUCTOR`. **Critical flaw:** complete cross-user impersonation/IDOR (`userId`, `startedByUserId`, `senderId` come from client input + editable `Active User ID` input box). 4-second polling marks messages read even in background tabs. `App.jsx:726` allows `ADMIN`/`AFFILIATE`, while backend rejects them with 400. |
| **Dynamic Landing Page Builder (F8)** | **PARTIALLY WORKING** | NOT TESTED | Drag-and-drop block editor, JSONB persistence, slug uniqueness, and XSS-safe public rendering work. Broken/incomplete: zero instructor ownership enforcement (Instructor A can edit/delete Instructor B's pages); spoofable fail-open `X-User-Role` header; `AFFILIATE` role mismatch (`SecurityConfig`/`App.jsx` block it while controller/`BuilderRoleGuard` advertise it); **both seeded landing pages in `data.sql:74-78` render blank** due to flat JSON instead of `block.props`; no lead-capture form writing to `leads`; server lacks URL validation; `safeUrl()` allows `//evil.com`. |
| **Lead Kanban Pipeline (F9)** | **PARTIALLY WORKING** | Unit tests PASS (3/3); live DB NOT TESTED | Board grouping, drag-and-drop stage movement, conversion rate calculation, and regression guard from `ENROLLED` work. Flaws: overwrites `leads.score` with fixed floors/ceilings that **conflict directly with Feature 11 (`LeadScoringService`)**; no lead ownership scoping; missing resources return HTTP 400 instead of 404. |
| **Discount & Promotion Engine (F10)** | **PARTIALLY WORKING** | NOT TESTED | Early-bird, coupon, time-limited, and bundle flat discounts calculate properly without stacking. Missing/broken: no CRUD endpoints to create/manage promotions; no percentage discounts or usage limits (`PromotionRepository.countPaidUses` is dead code); diverges subtly from `CheckoutDiscountService` (missing `.trim()`, scale/rounding, diagnostics, ignores `studentId`); `PricePreviewPage` defaults `studentId=4`. |
| **Lead Scoring & Prioritization (F11)** | **PARTIALLY WORKING** | NOT TESTED | Weighted scoring logic works mathematically. Flaws: scoring weights are **in-memory only** (lost on restart); `recordEngagementSignal` fails with 400 for every unregistered prospect (including all 5 seeded leads!); conflicts with Kanban `moveStage` on `leads.score` and allows `ENROLLED` regression; `leadScoringService.js` breaks when `VITE_API_BASE_URL` omits `/api`. |
| **Checkout, Payments & Invoicing (F12)** | **FAIL** | NOT TESTED | Server-side pricing, duplicate-enrollment checks, and single-invoice PDF binary generation work. Critical failures: (1) **PDF invoice download links fail with HTTP 401** (bare `<a href>` sends no Bearer token); (2) **IDOR** allows any student to view/download all students' invoices/payments or check out as another student; (3) **Gateway secret keys (`stripeSecretKey`, `sslStorePasswd`) entered in browser and sent via GET query params**; (4) **SSLCommerz marks payment `PAID` immediately on session creation without actual payment/IPN validation (free-course bypass)**; (5) **TOCTOU reward-points double-spend**; (6) external HTTP + self-HTTP loopback inside `@Transactional`; (7) raw card PAN/CVC/PIN sent to backend, Stripe hardcodes `pm_card_visa`, bKash/Nagad/Rocket are mocks; (8) `$0` checkout overcharged `$1`/`10 BDT`; (9) invoice number race & historical prices recalculated from live `courses.price`; (10) `CheckoutService` never triggers referral completion or affiliate attribution; (11) `ADMIN` permitted on checkout endpoints. |
| **Notification Broadcaster (F14)** | **PARTIALLY WORKING** | NOT TESTED (Brevo email) | Scheduled dispatch, atomic `SCHEDULED → SENDING` claim, auto-broadcast dedup index, Brevo safe-off gating, and ILIKE escaping work. Flaws: (1) **CRITICAL IDOR on `/api/v1/notifications/inbox/{userId}`** (any authenticated user reads/modifies anyone's inbox); (2) `sendNow` has non-atomic save race (can resurrect `CANCELLED` or double-send); (3) `AudienceService` drops 3-letter majors (`CSE`, `EEE`, `BBA` — 4 of 5 seeded students!); (4) `AutoBroadcastScanner` would broadcast unapproved courses once course approval is added; (5) no student-facing inbox page in `App.jsx`; (6) `createdBy`/`adminId` ignore `TokenClaims`. |
| **Referrals & Rewards (F15)** | **PARTIALLY WORKING** | NOT TESTED | Unique code generation (`SecureRandom`), self-referral checks, and atomic `RewardService.redeem` deduction work. Flaws: IDOR (`studentId` from query param — any student can burn another's points); `completeReferral` has double-credit race condition; `referrals.referred_id` lacks DB `UNIQUE`; standalone `POST /api/rewards/redeem` destroys points with no voucher/order/ledger; checkout does not auto-complete referrals (relies on manual "Demo" button). |
| **Affiliate Tracking (F16)** | **PARTIALLY WORKING** | Unit tests PASS (2/2); live DB NOT TESTED | Tier-1/Tier-2 commission math and `PENDING`/`SUSPENDED` gating work (`AffiliateTrackingServiceTest` passes). Flaws: any affiliate can view all other affiliates' dashboards (IDOR); `POST /api/affiliates/attribute` is open to any authenticated role without course-match/payment/ownership checks; `track-click` has zero rate limiting or click-fraud dedup; 2-node parent cycles (`A→B→A`) are not blocked; no commission snapshot/payout ledger; `sumPaidRevenueForAffiliate` ignores `enrollments.status`; `AffiliateTrackingPage` shows admin `Approve`/`Suspend` buttons to affiliates. |
| **Ad Tracking (F2), Social Auto-Poster (F3), Trending (F17), Funnel (F18)** | **PARTIALLY WORKING** | NOT TESTED | Charts, queries, campaign delete, and `@Scheduled` social worker work against PostgreSQL. Flaws: F2 & F3 have **no real external social/ad APIs** (manual DB entry & DB status flip); `AdAnalyticsController` & `AnalyticsController` parse raw `Map<String, Object>` → unhandled NPE/500s; `AnalyticsDashboardPage` simulates events as hardcoded `userId: 3` (Instructor Farhana); `AnalyticsService` rejects valid DB funnel types (`INQUIRY`, `WEBINAR`); catalog `PAGE_VIEW`/`SEARCH` aren't auto-tracked (`analyticsTracker.js` is dead code); `SocialPostService` has timezone drift, no past-time validation, no `@Transactional` on multi-platform insert, and `DateTimeParseException` → 500. |
| **Campaign Audit Reports (F19)** | **PARTIALLY WORKING** | Unit tests PASS (3/3); live DB NOT TESTED | CSV and PDF endpoints work via `apiClient.downloadFile`. Flaws: **CSV formula injection** (`=`, `+`, `-`, `@` not neutralized); CSV `String.format` omits `Locale.US`; missing campaign returns HTTP 400 instead of 404; PDF caps at 16 rows with no pagination, strips non-ASCII (e.g., `৳`), and hardcodes `$`. |
| **Competitor Price Benchmarking (F20)** | **PARTIALLY WORKING** | Unit tests PASS (2/2); live DB NOT TESTED | Benchmark calculation, positioning bands (`+/-5%`), and URL regex validation work (`CompetitorBenchmarkServiceTest` passes). Manual entry only; missing max-length/range validation (causes 500 DB errors), duplicate checks, instructor course ownership checks, and N+1 query in `getAllBenchmarks`; missing resources return 400 instead of 404. |

---

## 4. Bugs & Incomplete Functionality

### Critical & High Functional Bugs
1. **Post-Login / Post-Registration 403 Redirect Loop (`CRITICAL`):** `LoginPage.jsx:17` (`redirectTo = location.state?.from || '/workspace'`) and `RegisterPage.jsx:47` (`navigate('/workspace')`) redirect every user to `/workspace`, which `App.jsx:865` restricts exclusively to `ADMIN_ROLES`. Every Student, Instructor, and Affiliate hits *"Workspace Access Denied (403)"* immediately after login or signup.
2. **Broken Demo Login Credentials (`HIGH`):** `LoginPage.jsx:6-11` auto-fills password `'EduMarket123!'`, whereas `database/data.sql:8-17` seeds `'hash_admin'`, `'hash_inst1'`, `'hash_stu1'`, `'hash_aff1'`. One-click demo logins fail with 401 on a fresh seeded database.
3. **Invoice & Receipt PDF Downloads Return 401 (`CRITICAL`):** `InvoicesPage.jsx:79-86,162,206` and `CheckoutPage.jsx:816,835` use plain `<a href=... target="_blank">` links. Browser navigations bypass `main.jsx`'s `window.fetch` Bearer interceptor, so `SecurityConfig.java:129` rejects every PDF download with `401 Unauthorized`.
4. **Courses Catalog Regression (`HIGH`):** `CoursesPage.jsx:29` calls `GET /api/courses` (`CourseSummaryDto`: only `courseId`, `title`, `price`). Level filters (`Beginner`/`Intermediate`/`Advanced`) return 0 matches, `Top Rated` sort does nothing, and every card renders fake `4.8` stars and `'All Levels'`.
5. **Chatbot Loses Every New Session (`HIGH`):** `ChatbotService.processMessage()` (`ChatbotService.java:49-56`) saves a new `ChatSession` when `sessionId` is null, but returns only `String aiReply`; `ChatbotController.java:26` echoes `request.getSessionId()` (`null`). Every message creates an orphaned session row and no conversation history is passed to Gemini.
6. **Seeded Landing Pages Render Blank (`MEDIUM`):** `database/data.sql:74-78` inserts flat block JSON (`{"type":"hero","text":"..."}`), while `BlockRenderer.jsx:6` reads `block.props`.
7. **Lead Score & Stage Conflict Between F9 and F11 (`HIGH`):** `LeadKanbanService.moveStage:121-128` overwrites `leads.score` with fixed values (`50`/`90`/`10`), while `LeadScoringService.getPrioritizedLeads:113-115` ignores DB `leads.score` and recomputes in-memory weights (lost on restart). `LeadScoringService.recordEngagementSignal:231-235` rejects all 5 seeded leads because their emails don't exist in `users`.
8. **3-Letter Student Majors Ignored by Auto-Targeting (`MEDIUM`):** `AudienceService.java:77` filters `length(w) >= 4`, silently dropping `CSE`, `EEE`, and `BBA` (4 of 5 seeded students).
9. **Broadcast `sendNow` Race Condition (`HIGH`):** `BroadcastService.java:134-143` loads and calls `broadcasts.save(b)` without an atomic `WHERE status = 'SCHEDULED'` update, capable of resurrecting `CANCELLED` broadcasts or double-sending.
10. **Free-Course Bypass on SSLCommerz & `$0` Checkout Overcharge (`CRITICAL` / `MEDIUM`):** `PaymentGatewayService.java:414-418` marks SSLCommerz payments `PAID` upon session creation without payment completion or IPN verification. Meanwhile, `finalTotal = 0.00` still triggers `max(BigDecimal.ONE)` (`$1`) on Stripe or `max(BigDecimal.TEN)` (`10 BDT`) on SSLCommerz (`PaymentGatewayService.java:196,244,348`).
11. **Concurrency Races on Reward Points, Referrals, and Invoice Numbers (`HIGH` / `MEDIUM`):**
    - `CheckoutService.java:324-328`: non-atomic read-modify-write on `reward_points` (double-spend race; ignores existing atomic `StudentRepository.deductPoints`).
    - `ReferralService.java:69-81`: non-atomic `PENDING → SUCCESSFUL` check before `addPoints` (double-credit race).
    - `CheckoutService.java:330,468-474`: `findMaxInvoiceId() + 1` invoice numbering race.
12. **External HTTP & Self-Loopback Inside `@Transactional` (`HIGH`):** `CheckoutService.processCheckout` (`@Transactional`) calls `PaymentGatewayService.authorize()`, holding a DB connection open across external HTTP calls and making a loopback HTTP POST to `http://localhost:${server.port}/api/v1/payment-gateway/authorize`.
13. **Raw Map Parsing & Missing Validation Causing HTTP 500s (`HIGH`):** `AdAnalyticsController.java:33-92`, `AnalyticsController.java:38-45`, `SocialPostService.java:49` (`DateTimeParseException`), `InvoiceController.java:38-39` (`NumberFormatException`), and `CompetitorBenchmarkService` (DB length/precision overflow). `GlobalExceptionHandler` only catches `IllegalArgumentException` (mapping even not-found errors to HTTP 400 instead of 404).
14. **Disconnected Marketplace Flows & Stubbed UIs (`MEDIUM`):**
    - `CheckoutService` never completes referrals or attributes affiliate clicks.
    - `CourseRecommendationsPage` drops course ID on `/checkout`; `InstructorPortfolioPage` Enroll/Message modals only show toasts; `StudentPortalPage` has hardcoded fake tabs & canned chatbot.
    - `Courses` CRUD, `Promotions` CRUD, `Admin` panel, `Teacher` dashboard, `Student` notification inbox page, and `Refund` flow do not exist.
    - `application.properties:18` uses `${GOOGLE_API_KEY:}` while `.env.example:9` and `ChatbotService.java:64` reference `GOOGLE_GEMINI_API_KEY`.
    - `leadScoringService.js:1` breaks if `VITE_API_BASE_URL` omits `/api`; `portfolioService.js:1-4` uses `VITE_API_URL` (diverging from `main.jsx`'s Bearer token check outside localhost).

---

## 5. Security Issues & Vulnerabilities

| ID | Severity | Category | Location | Vulnerability & Impact |
|---|---|---|---|---|
| **SEC-01** | **CRITICAL** | Privilege Escalation | `RbacAuthService.java:17,38-44,180`; `RegisterPage.jsx:6`; `RbacWorkspacePage.jsx:7` | **Public Admin Self-Registration:** Any unauthenticated attacker can register with `role: "ADMIN"` via `POST /api/auth/register` and immediately obtain a signed `ADMIN` Bearer token + `admins` row. |
| **SEC-02** | **CRITICAL** | Account Takeover | `StudentWishlistController.java:80-109`; `SecurityConfig.java:140-141` | **Any-User Password Overwrite via Legacy Endpoint:** Security comment says legacy routes are blocked, but `.anyRequest().authenticated()` lets any signed-in student call `POST /api/student-portal/register` with an admin's email. `ON CONFLICT (email) DO UPDATE SET password_hash = EXCLUDED.password_hash` commits (no `@Transactional`) even when the subsequent `INSERT INTO students` throws a 500 FK error — letting a student take over the Admin account. |
| **SEC-03** | **CRITICAL** | Broken Object-Level Auth (IDOR) | All non-auth controllers (`DirectMessageController`, `CheckoutController`, `InvoiceController`, `NotificationController`, `ReferralController`, `RewardController`, `RecommendationController`, `StudentWishlistController`, `AffiliateController`, `PortfolioController`, `LandingPageController`, `CompetitorBenchmarkController`) | **Systemic IDOR across the entire backend:** Zero non-auth controllers read `TokenClaims` from `SecurityContextHolder`. Any authenticated user can read/send/mark-read other users' DMs (`MessagesPage` even renders an editable `Active User ID` field), read/mark-read anyone's notification inbox, download all students' invoices/PII (`GET /api/v1/checkout/students`, `GET /api/v1/invoices`), burn another student's reward points, edit another instructor's profile or landing page, or view all affiliates' earnings. |
| **SEC-04** | **CRITICAL** | Secret Exposure / SSRF Oracle | `CheckoutPage.jsx:56-60,389-415`; `CheckoutController.java:44-58`; `PaymentDetailsDto.java:13-15` | **Payment Gateway Secret Keys Entered in Browser & Sent in GET Query Params:** `stripeSecretKey` (`sk_test_...`) and `sslStorePasswd` are submitted from client JS; `stripeSecretKey` travels in `GET /api/v1/checkout/gateway/status?stripeSecretKey=...`, leaking into server logs, proxies, and browser history. |
| **SEC-05** | **CRITICAL** | Payment Bypass | `PaymentGatewayService.java:410-418` | **SSLCommerz Instant Paid Bypass:** Approves payment and activates enrollment immediately on session creation without redirecting or verifying IPN/callback. |
| **SEC-06** | **HIGH** | Weak Credentials & Fallback | `RbacAuthService.java:98-106`; `StudentWishlistController.java:70-78`; `data.sql:8-17`; `LoginPage.jsx:6-11`; `application.properties:8` | **Plaintext Password Fallback & Hardcoded Creds:** `matchesPassword()` falls back to raw string equality for non-BCrypt hashes; `data.sql` seeds literal `'hash_admin'` etc.; `LoginPage.jsx` embeds demo credentials in client bundle; uncommitted `application.properties:8` defaults `DB_PASSWORD` to `12345`. |
| **SEC-07** | **HIGH** | Token Architecture | `TokenService.java:21-27,97-115`; `BearerTokenAuthenticationFilter.java:35-44`; `application.properties:23-24`; `AuthContext.jsx:30-34` | **Hardcoded Default Token Secret & No Revocation:** `app.security.token-secret` is unset in `application.properties` → uses hardcoded `"change-me-in-production-edumarket-secret-key"`. No `jti`/token version/DB check on requests → tokens remain valid 24h after logout, suspension, or deletion. Stored in XSS-accessible `localStorage`. Custom naive JSON splitter (`parseFlatJson`). |
| **SEC-08** | **HIGH** | Missing Approval Gate | `RbacAuthService.java:33-96`; `schema.sql:10-55` | **No Registration Approval Enforcement:** New users get immediate active tokens; even `affiliates.status = 'PENDING'` is ignored at login. |
| **SEC-09** | **HIGH** | Role Violation | `SecurityConfig.java:126-135` | **Admin Permitted on Student Commerce:** `ADMIN` is granted access to `/api/v1/checkout/**`, `/api/wishlist/**`, `/api/referrals/**`, `/api/rewards/**`, `/api/recommendations/**`, `/api/cart/**`. |
| **SEC-10** | **HIGH** | PCI / Data Handling | `CheckoutPage.jsx:34-38,234-240`; `PaymentGatewayController.java:33,46-210` | **Raw Card PAN/CVC & Wallet PIN Sent to Backend:** Sensitive payment credentials transit EduMarket's backend JSON/loopback instead of gateway tokenization/hosted pages. Direct `/api/v1/payment-gateway/intents` trusts client `amount` with unbounded in-memory `ConcurrentHashMap`. |
| **SEC-11** | **HIGH** | CSV Injection | `ReportService.java:32,49,68-71` | **CSV Formula Injection:** Unprefixed `=`, `+`, `-`, `@` payloads in campaign names or audit descriptions execute formulas when opened in Excel/Sheets. |
| **SEC-12** | **HIGH** | Fraud / Abuse | `SecurityConfig.java:78-79,88`; `AffiliateController.java:45-50` | **No Rate Limiting & Open Abuse Vectors:** Zero rate limiting on `/api/auth/login`, `/api/auth/register`, public `/api/chatbot/ask` (Gemini quota drain + arbitrary `userId`), and public `/api/affiliates/track-click` (click-spam fraud). `POST /api/affiliates/attribute` is open to any authenticated role without verifying course match or payment. |
| **SEC-13** | **MEDIUM** | Auth Bypass Pattern | `LandingPageController.java:51-62`; `BuilderRoleGuard.jsx:24-29`; `landingPageService.js:6-13` | **Spoofable Fail-Open `X-User-Role` Header & Unsigned `localStorage` Guard:** `enforceBuilderRole` returns silently when header is blank and trusts client role string; `BuilderRoleGuard` falls back to unsigned `localStorage['edumarket_student_user']`. |
| **SEC-14** | **MEDIUM** | CORS & Validation | `SecurityConfig.java:47-56`; 22 controllers with `@CrossOrigin`; `LandingPageValidator.java:70-73`; `blockUtils.js:148`; `RbacAuthService.java:35` | **Inconsistent Wildcard CORS, Weak Password Policy & Open Redirect/URL Bypass:** 6 controllers use `@CrossOrigin("*")` alongside `allowCredentials(true)`; `NotificationController` references undefined `${edumarket.site-url}`; backend accepts 1-char passwords; `LandingPageValidator` performs zero URL sanitization and `safeUrl()` allows `//evil.com`. |
| **SEC-15** | **LOW** | Information Disclosure | `ChatbotService.java:70`; `PaymentGatewayService.java:104,136,233` | Raw internal exception messages (`"AI Error: " + e.getMessage()`) returned to clients (and persisted as bot chat rows). |

---

## 6. Admin Authentication & Management Requirements

Comparing the current implementation against every required administrator behavior:

| Requirement | Current State | Required Architecture & Implementation |
|---|---|---|
| **One initially provisioned Admin account (hashed, no hardcoded credentials)** | `data.sql:8` uses plaintext `'hash_admin'`; `LoginPage.jsx:7` hardcodes `'EduMarket123!'` in client JS; no bootstrap runner exists. | Create an idempotent Spring `ApplicationRunner` (`AdminBootstrapRunner`) that reads `APP_INITIAL_ADMIN_NAME`, `APP_INITIAL_ADMIN_EMAIL`, and `APP_INITIAL_ADMIN_PASSWORD` (or pre-hashed `APP_INITIAL_ADMIN_PASSWORD_HASH`) from environment variables. If no `admins` row exists for that email, hash via `BCryptPasswordEncoder` and insert into `users` (`role='ADMIN'`, `approval_status='APPROVED'`, `account_status='ACTIVE'`) + `admins`. If env vars are absent, log a warning and skip — **never hardcode fallback passwords in Java, SQL, or JS**. Remove plaintext fallback in `RbacAuthService.matchesPassword()` and remove `DEMO_ACCOUNTS` passwords from `LoginPage.jsx`. |
| **Public registration must NOT expose Admin** | `RbacAuthService.java:17` allows `"ADMIN"`; `RegisterPage.jsx:6` & `RbacWorkspacePage.jsx:7` show `ADMIN` in dropdown. | Restrict `POST /api/auth/register` allowlist strictly to `STUDENT`, `INSTRUCTOR`, `AFFILIATE` (reject `ADMIN` with `403 FORBIDDEN`). Remove `ADMIN` from all frontend registration dropdowns and marketing copy. Delete/block legacy `/api/student-portal/register`. |
| **Separate "Admin Login" option & Admin Login page** | No Admin Login link or page exists; single `/login` form handles all roles. | Add an **"Admin Login"** button/link on `LoginPage.jsx` navigating to `/admin/login` (`AdminLoginPage.jsx`). Create dedicated backend endpoint `POST /api/auth/admin/login` (public, rate-limited) that validates email + password against `BCryptPasswordEncoder`, strictly requires `role == 'ADMIN'`, `approval_status == 'APPROVED'`, and `account_status == 'ACTIVE'` (returning uniform `401` on any failure to prevent enumeration), and returns a signed `ADMIN` Bearer token. Optionally reject `ADMIN` accounts on the standard `/api/auth/login` with a message directing them to Admin Login. Redirect `/admin/login` to `/admin`. |
| **Separate Admin Dashboard & permissions** | Only static `RbacWorkspacePage` (`/workspace`) and `NotificationCenterPage` (`/notifications`) exist. | Build `AdminDashboardPage.jsx` at `/admin` (guarded by `ProtectedWorkspace allowedRoles={['ADMIN']}`) backed by new `AdminController` (`/api/admin/**`, locked to `hasRole("ADMIN")` in `SecurityConfig` + `@PreAuthorize("hasRole('ADMIN')")`) with tabs for: Overview KPIs, Pending User Approvals, User Management, Course Approvals, and Read-Only Platform Monitoring (enrollments, payments, invoices, revenue). Fix `LoginPage.jsx:17` and `RegisterPage.jsx:47` to route each role to its proper landing page (`/admin`, `/student-portal`, `/instructors` or `/instructor/courses`, `/affiliates`). |
| **Admin monitors; must NOT purchase or enroll** | `SecurityConfig.java:126-135` grants `ADMIN` access to checkout, wishlist, referrals, rewards, recommendations, cart. `ProfilePage.jsx:12` links Admin to `/invoices` (frontend 403). | Restrict `/api/v1/checkout/**`, `/api/v1/payment-gateway/**` (non-health), `/api/wishlist/**`, `/api/referrals/**`, `/api/rewards/**`, `/api/recommendations/**`, and `/api/cart/**` to `hasRole("STUDENT")` only (binding `studentId` from `TokenClaims`). Expose read-only monitoring endpoints (`/api/admin/invoices`, `/api/admin/payments`, `/api/admin/enrollments`) for `ADMIN`. Update `ProfilePage.jsx` and `CoursesPage.jsx` so Admins have monitoring links only. |
| **Admin views & safely suspends / deactivates / removes students and teachers** | No user management or delete endpoints exist. Hard `DELETE FROM users` is blocked by 7 FKs without `ON DELETE` clauses (`enrollments`, `courses`, `landing_pages`, `messages.sender_id`, `campaigns`, `segments`) and would cascade-destroy `payments`, `invoices`, `reviews`, and `affiliate_clicks`. | Implement `GET /api/admin/users?role=&approvalStatus=&accountStatus=`, `PATCH /api/admin/users/{id}/account-status` (`ACTIVE`/`SUSPENDED`/`DEACTIVATED`), and `DELETE /api/admin/users/{id}` performing **soft removal** (`account_status = 'DEACTIVATED'`, `deleted_at = now()`, `deleted_by = adminId`, optional PII anonymization, and `token_version = token_version + 1` to instantly revoke active JWTs). Enforce guardrails: Admin cannot suspend/remove self or the last active `ADMIN`. Hide deactivated instructors' courses from **new** purchases while preserving access and invoice records for existing enrolled students. |

---

## 7. User & Course Approval Workflow Requirements

### A. User Approval Workflow (`approval_status` vs. `account_status`)
**Should `account_status` and `approval_status` be separate? YES — strongly recommended.**

| Dimension | Column | Allowed Values | Purpose |
|---|---|---|---|
| **Onboarding Review** | `users.approval_status` | `PENDING`, `APPROVED`, `REJECTED` | Tracks whether a new `STUDENT`, `INSTRUCTOR`, or `AFFILIATE` registration has been approved by an Admin (audited with `reviewed_by`, `reviewed_at`, `rejection_reason`). |
| **Operational Lifecycle** | `users.account_status` | `ACTIVE`, `SUSPENDED`, `DEACTIVATED` | Tracks whether an account is currently permitted to operate (reversible suspend/reactivate or soft-remove, audited with `status_changed_by`, `status_changed_at`, `status_reason`, `deleted_at`). |

**Why keeping them separate prevents business-logic bugs:**
1. Suspending an already-approved student/teacher does not erase their approval history; reactivating them restores `ACTIVE` without re-triggering onboarding or confusing them with `PENDING`/`REJECTED` applicants.
2. Admin queues stay cleanly separated: **Approval Queue** queries `approval_status = 'PENDING'`, **User Management** queries `approval_status = 'APPROVED'` filtered by `account_status`, and **Rejected Applications** stay auditable.
3. **Backend enforcement (not frontend-only):**
   - `POST /api/auth/register`: saves new `STUDENT`/`INSTRUCTOR`/`AFFILIATE` with `approval_status = 'PENDING'`, `account_status = 'ACTIVE'`, and returns a confirmation DTO **with NO Bearer token** (HTTP `202 Accepted` or `201 Created` without `token`).
   - `POST /api/auth/login`: rejects unless `approval_status == 'APPROVED' && account_status == 'ACTIVE'`, returning HTTP `403` with a distinct reason (`"Account is pending administrator approval"`, `"Registration was rejected"`, `"Account is suspended"`, or `"Account has been deactivated"`).
   - `BearerTokenAuthenticationFilter`: verifies DB `approval_status == 'APPROVED'`, `account_status == 'ACTIVE'`, and `token_version == claims.tokenVersion` (can be short-TTL cached and evicted on status change) so suspended/deactivated users are locked out immediately, not 24 hours later.
   - Sync `affiliates.status` with `users.(approval_status, account_status)` so affiliates have a single source of truth (eliminating split-brain with `AffiliateTrackingService`).

### B. Course Creation, Approval & Reapproval-on-Edit Workflow
1. **Current Gap:** No `POST /api/courses`, `PUT /api/courses/{id}`, or `DELETE /api/courses/{id}` exists, and `courses` has no approval status.
2. **Required Lifecycle:**
   - Add `approval_status` (`DRAFT`, `PENDING`, `APPROVED`, `REJECTED`), `is_active` (boolean for takedown/archival), `submitted_at`, `approved_by`, `approved_at`, `published_at`, `rejection_reason`, `updated_at`, `deleted_at` to `courses`.
   - Instructor submits via `POST /api/courses` (`hasRole("INSTRUCTOR")`, `instructorId = claims.userId()`, forced `approval_status = 'PENDING'`).
   - Admin reviews via `GET /api/admin/courses?status=PENDING` and `PATCH /api/admin/courses/{id}/approval` (`APPROVED` or `REJECTED` with reason).
3. **Every Read / Purchase / Broadcast Path That MUST Filter `approval_status = 'APPROVED' AND is_active = TRUE AND deleted_at IS NULL`:**
   - `CourseService.listCourses()` (`GET /api/courses`)
   - `CourseRepository.findAllCatalogCourses()` (`GET /api/v1/checkout/catalog`)
   - `CheckoutService.previewCart()` & `processCheckout()` (must **hard-reject** checkout for any unapproved/inactive course!)
   - `StudentWishlistController.listAllCourses()` & `addToWishlist()` (reject bookmarking unapproved courses)
   - `PortfolioRepository.findCourses()` & instructor course counts (public shows `APPROVED` only; owner/Admin can see all statuses)
   - `RecommendationService` & `DiscountCalculationService` (exclude unapproved courses)
   - **`AutoBroadcastScanner.java:29-48`** (critical catch: `NEW_COURSES_SQL` currently queries `created_at > now() - interval '24 hours'` with no status filter, which would broadcast unapproved courses! Must filter `c.approval_status = 'APPROVED'` and check `c.approved_at > now() - interval '24 hours'`).
4. **How Course Edits Should Trigger Reapproval Without Breaking Existing Students:**
   - **Substantive fields requiring reapproval:** `title`, `description`, `level`, `price` (all currently editable columns in `Course.java` — especially `price`, which impacts `promotions`, `competitor_prices`, and checkout; and `title`/`description`, which face students publicly).
   - **Recommended Production Pattern (Staged Revisions):** When an instructor edits an already-`APPROVED` course, store the proposed changes in a `course_revisions` table (or `pending_changes JSONB` + `has_pending_edit BOOLEAN`) with status `PENDING`. The previously approved version stays live for catalog & already-enrolled students until an Admin approves the revision, at which point changes atomically promote to `courses`.
   - **Simpler Academic Alternative (In-Place Reapproval):** If avoiding a revisions table, updating any substantive field flips `courses.approval_status` back to `PENDING` (hiding it from **new** public catalog listings and **new** checkouts) while continuing to show already-`ACTIVE`/`COMPLETED` enrollments in enrolled students' dashboards. *(Note: `uq_notification_broadcasts_source` on `(source_type, source_id)` already prevents `AutoBroadcastScanner` from re-announcing a re-approved course.)*

---

## 8. Database Audit & Required Changes

### Current Schema Summary (`database/schema.sql`)
- **32 tables + 3 views** (`v_campaign_performance`, `v_course_funnel`, `v_trending_courses`).
- **Strengths:** Clean disjoint-specialization role model (`UNIQUE (user_id, role)` on `users` + composite FKs on `students`, `instructors`, `admins`, `affiliates`), good `CHECK` constraints matching most Java constants, complete `setval(...)` coverage in `data.sql`, and idempotent `upgrade_existing_db.sql`.

### Database Problems Found

| Severity | Problem | Location / Tables | Impact |
|---|---|---|---|
| **HIGH** | **Missing tables referenced in Java** | `InterestCategory.java` (`interest_categories`), `InterestCategoryRepository.java` (`student_interests`) | Missing from `database/schema.sql`, `upgrade_existing_db.sql`, and `data.sql`; runtime SQL error if invoked with `ddl-auto=none`. |
| **HIGH** | **Dangerous `ddl-auto=update` default + View mapped as `@Entity` + Duplicate Entities** | `application.properties:13`; `TrendingCourseView.java` (`v_trending_courses`); `RbacUser` + `UserAccount` → `users`; `Student` + `StudentAccount` → `students` | On an empty DB, Hibernate can create `v_trending_courses` as a physical table instead of a SQL view; divergent duplicate entities risk conflicting schema alterations. |
| **HIGH** | **Dangerous `ON DELETE CASCADE` on financial/audit tables & asymmetric blocking FKs** | `payments.enrollment_id` (CASCADE), `invoices.payment_id` (CASCADE), `campaign_audit_logs.campaign_id` (CASCADE), `affiliate_clicks.affiliate_id` (CASCADE); vs. NO ACTION on `enrollments.student_id`, `courses.instructor_id`, `landing_pages.instructor_id`, `messages.sender_id` | Deleting a campaign wipes its compliance audit trail; deleting a user is blocked by 7 FKs or destroys financial/message records. |
| **HIGH** | **Missing approval, suspension, soft-delete, and token-revocation columns** | `users`, `courses`, `instructors`, `landing_pages`, `enrollments` | Cannot enforce pending approval, suspension, safe user removal, course moderation, or instant JWT invalidation. |
| **HIGH** | **Missing financial ledgers & platform audit log** | *(Missing tables)* | No `reward_point_transactions`, `affiliate_commissions`, `affiliate_payouts`, `payment_attempts`, `refunds`, `orders`/`order_items`, or `admin_audit_logs`; payment gateway refs & historical course prices are lost or recomputed from live `courses.price`. |
| **MEDIUM** | **Missing `UNIQUE` constraints** | `recommendations(student_id, course_id)`, `referrals(referred_id)` (partial), `affiliate_clicks(enrollment_id)` (partial), `message_threads` unordered pair | Race conditions can create duplicate recommendations, double-applied referrals, duplicate attributions, and duplicate DM threads. |
| **MEDIUM** | **Outdated duplicate schema script** | `database/database_creation_query.sql` | Lacks `wishlists`, `notification_broadcasts`, and updated `social_posts` columns. |
| **MEDIUM** | **Missing `CHECK` constraints & multi-node affiliate cycle guard** | `ad_metrics` (no `>= 0`), `social_posts.status`, `notification_broadcasts.type`/`status`, `affiliates.parent_affiliate_id` (only blocks self-cycle, not `A→B→A`) | Invalid negative metrics/statuses or mutual Tier-2 commission cycles can enter DB. |
| **MEDIUM** | **Missing indexes on foreign keys & hot queries** | `users(LOWER(email))`, `leads(LOWER(email))`, `social_posts(status, scheduled_time)`, `notification_broadcasts(status, scheduled_at)`, `messages(thread_id) WHERE is_read = FALSE`, plus 18 unindexed FK columns | Full table scans on case-insensitive logins, scheduled workers, unread counts, and FK delete checks. |
| **LOW** | **Minor entity/seed/data mismatches** | `FunnelEvent.java` (omits `event_time`), `Course.java` (missing getters for `instructorId`/`createdAt`), `data.sql` (plaintext passwords, flat landing-page blocks, `segments.criteria` format mismatch, stale Farhana `avg_rating = 4.00` vs actual `5.00`, `TRUNCATE` comment incomplete), `social_post_contents` unused table | Subtle bugs on fresh seeds or Hibernate schema validation. |

### Safe Non-Destructive Migration Strategy (Preserves All Existing Data)
Adopt **Flyway** (or versioned SQL scripts) and switch default `DB_DDL_AUTO` to `validate` or `none`. Existing records must default to `'APPROVED'` / `'ACTIVE'` so live data is not locked out:

```sql
BEGIN;

-- 1. User approval, operational account status, revocation & soft-delete
--    Existing rows default to APPROVED / ACTIVE so no current users are locked out.
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS approval_status   VARCHAR(15) NOT NULL DEFAULT 'APPROVED',
    ADD COLUMN IF NOT EXISTS account_status    VARCHAR(15) NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN IF NOT EXISTS token_version     INT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS reviewed_by       BIGINT REFERENCES admins (user_id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS reviewed_at       TIMESTAMP,
    ADD COLUMN IF NOT EXISTS rejection_reason  TEXT,
    ADD COLUMN IF NOT EXISTS status_changed_by BIGINT REFERENCES admins (user_id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS status_changed_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS status_reason     TEXT,
    ADD COLUMN IF NOT EXISTS deleted_at        TIMESTAMP;

-- Backfill pending/suspended affiliates into users for single source of truth:
UPDATE users u
SET approval_status = CASE WHEN a.status = 'PENDING' THEN 'PENDING' ELSE 'APPROVED' END,
    account_status  = CASE WHEN a.status = 'SUSPENDED' THEN 'SUSPENDED' ELSE 'ACTIVE' END
FROM affiliates a
WHERE a.user_id = u.user_id;

-- 2. Course approval & soft-delete (existing courses default to APPROVED)
ALTER TABLE courses
    ADD COLUMN IF NOT EXISTS approval_status   VARCHAR(15) NOT NULL DEFAULT 'APPROVED',
    ADD COLUMN IF NOT EXISTS is_active         BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS submitted_at      TIMESTAMP,
    ADD COLUMN IF NOT EXISTS approved_by       BIGINT REFERENCES admins (user_id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS approved_at       TIMESTAMP,
    ADD COLUMN IF NOT EXISTS published_at      TIMESTAMP,
    ADD COLUMN IF NOT EXISTS rejection_reason  TEXT,
    ADD COLUMN IF NOT EXISTS pending_changes   JSONB,
    ADD COLUMN IF NOT EXISTS updated_at        TIMESTAMP NOT NULL DEFAULT now(),
    ADD COLUMN IF NOT EXISTS deleted_at        TIMESTAMP;

UPDATE courses SET approved_at = created_at, published_at = created_at WHERE approved_at IS NULL;

-- 3. Instructor profile persistence & enrollment progress
ALTER TABLE instructors
    ADD COLUMN IF NOT EXISTS avatar_url  VARCHAR(500),
    ADD COLUMN IF NOT EXISTS headline    VARCHAR(200),
    ADD COLUMN IF NOT EXISTS specialties JSONB NOT NULL DEFAULT '[]';

ALTER TABLE enrollments
    ADD COLUMN IF NOT EXISTS progress_pct SMALLINT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS completed_at TIMESTAMP;

-- 4. Invoice snapshots + race-free sequence
CREATE SEQUENCE IF NOT EXISTS invoice_number_seq START WITH 1000;

ALTER TABLE invoices
    ADD COLUMN IF NOT EXISTS currency        VARCHAR(10) NOT NULL DEFAULT 'BDT',
    ADD COLUMN IF NOT EXISTS original_price  NUMERIC(10,2),
    ADD COLUMN IF NOT EXISTS promo_discount  NUMERIC(10,2) DEFAULT 0,
    ADD COLUMN IF NOT EXISTS points_redeemed INT DEFAULT 0,
    ADD COLUMN IF NOT EXISTS points_discount NUMERIC(10,2) DEFAULT 0,
    ADD COLUMN IF NOT EXISTS course_title    VARCHAR(200);

-- 5. Missing tables: ledgers, audit trail, interest categories, lead signals
CREATE TABLE IF NOT EXISTS admin_audit_logs (
    audit_id    BIGSERIAL PRIMARY KEY,
    actor_id    BIGINT REFERENCES users (user_id) ON DELETE SET NULL,
    action      VARCHAR(80) NOT NULL,
    entity_type VARCHAR(50) NOT NULL,
    entity_id   BIGINT,
    before_data JSONB,
    after_data  JSONB,
    reason      TEXT,
    created_at  TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS reward_point_transactions (
    tx_id         BIGSERIAL PRIMARY KEY,
    student_id    BIGINT NOT NULL REFERENCES students (user_id) ON DELETE RESTRICT,
    points_delta  INT NOT NULL,
    balance_after INT NOT NULL CHECK (balance_after >= 0),
    tx_type       VARCHAR(30) NOT NULL CHECK (tx_type IN ('EARN_REFERRAL','REDEEM_CHECKOUT','ADMIN_ADJUST','REFUND_REVERSAL','EXPIRE')),
    reference_id  BIGINT,
    reason        TEXT,
    created_by    BIGINT REFERENCES users (user_id) ON DELETE SET NULL,
    created_at    TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS payment_attempts (
    attempt_id      BIGSERIAL PRIMARY KEY,
    payment_id      BIGINT REFERENCES payments (payment_id) ON DELETE RESTRICT,
    student_id      BIGINT NOT NULL REFERENCES students (user_id) ON DELETE RESTRICT,
    provider        VARCHAR(30) NOT NULL,
    gateway_tx_id   VARCHAR(120),
    idempotency_key VARCHAR(120) UNIQUE,
    amount          NUMERIC(10,2) NOT NULL CHECK (amount >= 0),
    currency        VARCHAR(10) NOT NULL DEFAULT 'BDT',
    status          VARCHAR(20) NOT NULL,
    raw_response    JSONB,
    created_at      TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS affiliate_commissions (
    commission_id  BIGSERIAL PRIMARY KEY,
    affiliate_id   BIGINT NOT NULL REFERENCES affiliates (user_id) ON DELETE RESTRICT,
    click_id       BIGINT REFERENCES affiliate_clicks (click_id) ON DELETE SET NULL,
    payment_id     BIGINT NOT NULL REFERENCES payments (payment_id) ON DELETE RESTRICT,
    tier           SMALLINT NOT NULL CHECK (tier IN (1, 2)),
    rate_snapshot  NUMERIC(5,2) NOT NULL CHECK (rate_snapshot BETWEEN 0 AND 100),
    commission_amt NUMERIC(10,2) NOT NULL CHECK (commission_amt >= 0),
    status         VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','APPROVED','PAID','REVERSED')),
    created_at     TIMESTAMP NOT NULL DEFAULT now(),
    UNIQUE (affiliate_id, payment_id, tier)
);

CREATE TABLE IF NOT EXISTS refunds (
    refund_id    BIGSERIAL PRIMARY KEY,
    payment_id   BIGINT NOT NULL REFERENCES payments (payment_id) ON DELETE RESTRICT,
    amount       NUMERIC(10,2) NOT NULL CHECK (amount > 0),
    reason       TEXT,
    status       VARCHAR(20) NOT NULL DEFAULT 'REQUESTED' CHECK (status IN ('REQUESTED','APPROVED','PROCESSED','REJECTED')),
    requested_by BIGINT REFERENCES users (user_id) ON DELETE SET NULL,
    approved_by  BIGINT REFERENCES admins (user_id) ON DELETE SET NULL,
    created_at   TIMESTAMP NOT NULL DEFAULT now(),
    processed_at TIMESTAMP
);

CREATE TABLE IF NOT EXISTS interest_categories (
    interest_id   BIGSERIAL PRIMARY KEY,
    interest_name VARCHAR(100) NOT NULL UNIQUE,
    description   TEXT,
    is_active     BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS student_interests (
    student_id  BIGINT NOT NULL REFERENCES students (user_id) ON DELETE CASCADE,
    interest_id BIGINT NOT NULL REFERENCES interest_categories (interest_id) ON DELETE CASCADE,
    selected_at TIMESTAMP NOT NULL DEFAULT now(),
    PRIMARY KEY (student_id, interest_id)
);

-- 6. Uniqueness & performance indexes (deduplicate existing rows first if any)
CREATE UNIQUE INDEX IF NOT EXISTS uq_recommendations_student_course
    ON recommendations (student_id, course_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_affiliate_clicks_enrollment
    ON affiliate_clicks (enrollment_id) WHERE enrollment_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_referrals_referred_id
    ON referrals (referred_id) WHERE referred_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_message_threads_pair
    ON message_threads (LEAST(started_by, recipient_id), GREATEST(started_by, recipient_id));

CREATE INDEX IF NOT EXISTS idx_users_lower_email         ON users (LOWER(email));
CREATE INDEX IF NOT EXISTS idx_users_approval_account    ON users (approval_status, account_status);
CREATE INDEX IF NOT EXISTS idx_courses_approval_active   ON courses (approval_status, is_active);
CREATE INDEX IF NOT EXISTS idx_leads_lower_email         ON leads (LOWER(email));
CREATE INDEX IF NOT EXISTS idx_social_posts_due          ON social_posts (status, scheduled_time);
CREATE INDEX IF NOT EXISTS idx_nb_due                    ON notification_broadcasts (status, scheduled_at);
CREATE INDEX IF NOT EXISTS idx_messages_unread_thread    ON messages (thread_id) WHERE is_read = FALSE;
CREATE INDEX IF NOT EXISTS idx_admin_audit_entity        ON admin_audit_logs (entity_type, entity_id, created_at DESC);

COMMIT;
```

*(Before disabling plaintext login fallback, re-hash any legacy non-BCrypt passwords in `users.password_hash`. Note also: for new registrations after migration, set application-level default `approval_status = 'PENDING'`, while keeping DB column default `'APPROVED'` only during initial backfill, then alter default to `'PENDING'`.)*

---

## 9. Frontend & Backend Files Requiring Modification

### Database (`database/`)
- `database/schema.sql` — Add approval/account status columns, course approval columns, ledgers, `admin_audit_logs`, `interest_categories`, `student_interests`, missing unique constraints, `CHECK` constraints, and indexes.
- `database/data.sql` — Replace plaintext passwords with BCrypt hashes (or dev bootstrap), fix `landing_pages.content` block format (`props`), align `segments.criteria` to `{"interests":[...]}`, update Farhana's `avg_rating`.
- `database/upgrade_existing_db.sql` (or new Flyway `V2__...sql`) — Add non-destructive migration script above.
- `database/database_creation_query.sql` — Remove or mark deprecated.

### Backend (`backend-main/`)
- **Config & Security:**
  - `src/main/resources/application.properties` & `.env.example`: remove `DB_PASSWORD:12345` default; align `GOOGLE_GEMINI_API_KEY`; bind `app.security.token-secret=${APP_SECURITY_TOKEN_SECRET}`, `app.cors.allowed-origins`, `edumarket.site-url`, and `APP_INITIAL_ADMIN_*` env vars; default `DB_DDL_AUTO` to `validate`/`none`.
  - `config/SecurityConfig.java`: lock `/api/admin/**` to `ADMIN`; permit `/api/auth/admin/login`; explicitly `.denyAll()` `/api/student-portal/login` and `/register`; restrict student commerce/wishlist/referral/reward/recommendation endpoints to `hasRole("STUDENT")` only; centralize CORS and remove per-controller `@CrossOrigin` across 22 controllers.
  - `security/TokenService.java` & `security/BearerTokenAuthenticationFilter.java`: require env secret (no weak prod fallback), include `tokenVersion` claim, verify user exists & `approval_status='APPROVED'` & `account_status='ACTIVE'` & `token_version` matches, replace custom `parseFlatJson` with vetted JWT library.
  - **New:** `config/AdminBootstrapRunner.java` (secure env-driven initial admin provisioning).
  - `EdumarketApplication.java`: host `@EnableScheduling` centrally.
- **Auth & Admin Management:**
  - `service/RbacAuthService.java`, `controller/AuthAndWorkspaceController.java`, `model/RbacUser.java`, `repository/RbacUserRepository.java`, auth DTOs: block `ADMIN` public registration; set new users `PENDING` without issuing a token; enforce `APPROVED` + `ACTIVE` in `login()`; add `POST /api/auth/admin/login`; remove plaintext fallback; enforce password policy; consolidate `UserAccount` and `RbacUser`.
  - **New:** `controller/AdminController.java`, `service/AdminService.java`, `repository/AdminAuditLogRepository.java` (user approval queue, user suspend/deactivate/soft-remove, course approval queue, read-only platform monitoring).
- **Courses & Commerce:**
  - `model/Course.java`, `repository/CourseRepository.java`, `service/CourseService.java`, `controller/CourseController.java`: add approval fields + `POST/PUT/DELETE /api/courses` for instructors; enrich `GET /api/courses` DTO; filter public/checkout/portfolio/broadcast reads to `APPROVED`.
  - `controller/CheckoutController.java`, `service/CheckoutService.java`, `service/CheckoutDiscountService.java`, `service/DiscountCalculationService.java`, `controller/PricingController.java`: derive `studentId` from `TokenClaims`; reject unapproved courses; atomic `deductPoints`; move gateway HTTP outside `@Transactional`; eliminate self-loopback; sequence-based invoice numbers; handle `$0` checkout; wire referral completion & affiliate attribution; consolidate the two discount engines.
  - `service/PaymentGatewayService.java`, `controller/PaymentGatewayController.java`, `dto/PaymentDetailsDto.java`, `dto/PaymentIntentRequest.java`: strip browser-supplied `stripeSecretKey`/`sslStorePasswd`; fix SSLCommerz to require IPN/callback verification before `PAID`; stop sending raw PAN/CVC/PIN; replace deprecated Jackson 3 `.asText()` and Stripe `payment_method_types[]`.
  - `controller/InvoiceController.java`, `service/InvoiceService.java`, `repository/InvoiceRepository.java`, `service/PdfInvoiceGenerator.java`: enforce ownership, snapshot purchase prices, handle multi-page PDFs & `Locale.ROOT`, fix `NumberFormatException` → 400.
  - `controller/ReferralController.java`, `service/ReferralService.java`, `controller/RewardController.java`, `service/RewardService.java`, `model/Student.java` / `StudentAccount.java`: derive `studentId` from `TokenClaims`, atomic `PENDING → SUCCESSFUL` update, ledger entries, remove standalone point-burn endpoint, consolidate `Student`/`StudentAccount`.
  - `controller/AffiliateController.java`, `service/AffiliateTrackingService.java`, `repository/AffiliateClickRepository.java`: ownership checks, restrict `/attribute` + validate course/payment/status, cycle detection, rate-limit `track-click`, filter `enrollments.status`, snapshot commissions.
- **Learning, Communication, AI, Growth & Reports:**
  - `controller/PortfolioController.java`, `service/PortfolioService.java`, `repository/PortfolioRepository.java`, `dto/UpdateProfileRequest.java`: enforce owner/Admin check, verify `instructors` row inside `@Transactional`, persist `avatarUrl`.
  - `controller/DirectMessageController.java`, `service/DirectMessagingService.java`: derive actor ID exclusively from `TokenClaims`.
  - `controller/StudentWishlistController.java`: remove `/student-portal/login` & `/register`; enforce `claims.userId() == studentId` on `/wishlist/**`; filter `APPROVED` courses.
  - `controller/ChatbotController.java`, `service/ChatbotService.java`: return actual created `sessionId` in `ChatResponse`; pass conversation history + catalog context; stop leaking raw exceptions; fix env var message; derive `userId` from token when present.
  - `controller/RecommendationController.java`, `service/RecommendationService.java` (+ `ai-microservice/main.py`): enforce `studentId` ownership; implement actual interest/enrollment-based recommendation generation (or wire FastAPI).
  - `controller/LandingPageController.java`, `service/LandingPageService.java`, `service/LandingPageValidator.java`: remove `X-User-Role`; enforce owner/Admin check; add server-side URL sanitization; align `AFFILIATE` role policy; add public lead-capture endpoint.
  - `controller/LeadScoringController.java`, `service/LeadScoringService.java`, `controller/LeadKanbanController.java`, `service/LeadKanbanService.java`: unify score computation & stage transition rules; persist scoring config; support unregistered prospect signals.
  - `controller/NotificationController.java`, `service/BroadcastService.java`, `service/AutoBroadcastScanner.java`, `service/AudienceService.java`, `service/SegmentService.java`: fix inbox IDOR; atomic `sendNow`; fix 3-letter major filter; filter `courses.approval_status = 'APPROVED'` on `approved_at` in scanner; derive `adminId`/`createdBy` from `TokenClaims`.
  - `controller/AdAnalyticsController.java`, `controller/AnalyticsController.java`, `service/AnalyticsService.java`, `service/SocialPostService.java`, `service/ReportService.java`, `service/PdfCampaignReportGenerator.java`, `controller/CompetitorBenchmarkController.java`, `service/CompetitorBenchmarkService.java`, `controller/GlobalExceptionHandler.java`: typed DTOs + `@Valid`; CSV formula injection neutralization + `Locale.US`; proper 404/400 handlers; timezone & `@Transactional` fixes on social posts; ownership checks on benchmarks/campaigns; align funnel event types & drop hardcoded `userId: 3`.

### Frontend (`frontend/src/`)
- **Auth, Routing & Admin:**
  - `App.jsx`: add `/admin/login`, `/admin`, `/instructor/courses`, student `/inbox`; fix role guards (`/messages` to `STUDENT`/`INSTRUCTOR`, remove duplicate `/builder/view/:slug` at line 828); remove `ADMIN` from Register copy.
  - `pages/LoginPage.jsx`: add **"Admin Login"** button (`/admin/login`), remove hardcoded `DEMO_ACCOUNTS` passwords, redirect by role (not hardcoded `/workspace`).
  - `pages/RegisterPage.jsx`: remove `ADMIN` from `ROLES`, display *"Pending Admin Approval"* state instead of redirecting to `/workspace`.
  - **New:** `pages/AdminLoginPage.jsx`, `pages/AdminDashboardPage.jsx`, `services/adminService.js`, `pages/InstructorCoursesPage.jsx`, `pages/StudentInboxPage.jsx`.
  - `pages/ProfilePage.jsx`: fix Admin link (`/admin` instead of `/invoices`).
  - `pages/RbacWorkspacePage.jsx`: remove `ADMIN` signup option; fix Admin preview blocked by inner `ProtectedWorkspace`.
  - `context/AuthContext.jsx`: handle pending signup responses cleanly; clear any legacy keys on logout.
- **API Client & Broken Pages:**
  - `main.jsx` & `services/*.js`: migrate `checkoutService.js`, `portfolioService.js` (fix `VITE_API_URL`), `leadScoringService.js` (fix `/api` mismatch), `landingPageService.js` (remove `X-User-Role`), `messageService.js`, `wishlistService.js`, and `NotificationCenterPage.jsx` onto `apiClient.js`; remove dead `analyticsTracker.js`.
  - `pages/InvoicesPage.jsx` & `pages/CheckoutPage.jsx`: replace bare `<a href>` PDF links with `apiClient.downloadFile()`; remove gateway secret key inputs and hardcoded test card/PIN defaults in production; lock `studentId` to `user.userId`; unify currency (`৳`).
  - `pages/CoursesPage.jsx`: render full course metadata from unified catalog DTO; pass selected `courseId` to `/checkout`.
  - `pages/StudentPortalPage.jsx`: remove duplicate login screen, `edumarket_student` localStorage key, dead `STUDENT_CURRENT_COURSES`, fake tabs, and canned floating chatbot; bind to `AuthContext` and real APIs.
  - `components/BuilderRoleGuard.jsx`: remove legacy `/api/student-portal/login` fallback and unsigned localStorage role check.
  - `pages/MessagesPage.jsx`: remove editable `Active User ID` input; pause `markRead` when tab is hidden.
  - `pages/InstructorPortfolioPage.jsx`: hide Edit Profile for non-owners; wire Enroll/Message actions; handle 0-review rating cleanly.
  - `components/CourseRecommendationsPage.jsx`: remove editable `studentId` input (use `user.userId`), pass `courseId` to `/checkout`, unify currency, delete unused `CourseRecommendations.jsx`.
  - `pages/AffiliateTrackingPage.jsx`: hide Admin `Approve`/`Suspend` buttons from affiliates.
  - `pages/AnalyticsDashboardPage.jsx`, `components/AdCampaignSection.jsx`, `components/SocialAutoPosterSection.jsx`, `utils/blockUtils.js`: remove hardcoded `userId: 3`, surface UI errors, block `//` in `safeUrl()`, fix currency symbol.

---

## 10. Prioritized Master Issue List

### CRITICAL (Must Fix Immediately Before Any Live Use or Demo)
1. **Public Admin self-registration** (`RbacAuthService.java:17`, `RegisterPage.jsx:6`, `RbacWorkspacePage.jsx:7`).
2. **Account takeover via legacy `POST /api/student-portal/register`** (`StudentWishlistController.java:95-100`, `SecurityConfig.java:140-141`).
3. **Systemic IDOR across all non-auth endpoints** (DMs, notification inbox, checkout, invoices, students PII list, rewards redemption, referrals, wishlists, recommendations, affiliates, instructor profile edit, landing page edit/delete).
4. **Gateway secret keys (`stripeSecretKey`, `sslStorePasswd`) entered in browser and sent in GET query params** (`CheckoutPage.jsx`, `CheckoutController.java`).
5. **SSLCommerz free-course payment bypass** (marks `PAID` without payment/IPN verification — `PaymentGatewayService.java:410-418`).
6. **Post-login / post-register redirect to `ADMIN`-only `/workspace` → 403 for all Students, Instructors, and Affiliates** (`LoginPage.jsx:17`, `RegisterPage.jsx:47`, `App.jsx:865`).
7. **PDF Invoice & Batch Receipt downloads broken with 401** (`InvoicesPage.jsx:79-86,162,206`, `CheckoutPage.jsx:816,835`).
8. **Missing Admin System & Approval Workflows** (no secure env-provisioned admin, no `/admin/login`, no `/admin` dashboard, no `PENDING` user approval gate, no course creation/approval workflow, no safe user suspend/remove).

### HIGH
9. **Hardcoded default JWT signing secret, no server-side revocation/DB status check on requests, naive JSON token parser** (`TokenService.java`, `BearerTokenAuthenticationFilter.java`).
10. **Plaintext password fallback & hardcoded credentials** (`RbacAuthService.matchesPassword`, `data.sql`, `LoginPage.jsx` demo mismatch, uncommitted `application.properties:8` `DB_PASSWORD:12345`).
11. **Admin allowed on student checkout/wishlist/referral/reward endpoints** (`SecurityConfig.java:126-135`).
12. **Reward-points double-spend TOCTOU race & Referral double-credit race** (`CheckoutService.java:324-328`, `ReferralService.java:69-81`).
13. **External HTTP + self-loopback inside `@Transactional` in checkout** (`CheckoutService.java:244,273`, `PaymentGatewayService.java:503-508`).
14. **Raw PAN/CVC/wallet PIN sent to backend; Stripe hardcodes `pm_card_visa`; mocks for bKash/Nagad/Rocket** (`CheckoutPage.jsx`, `PaymentGatewayService.java`, `PaymentGatewayController.java`).
15. **Broken `CoursesPage.jsx` catalog (only 3 fields returned by `/api/courses`)** + no Course CRUD endpoints.
16. **Chatbot creates a new session on every message (`ChatbotController.java:26`)** + no history/catalog context.
17. **CSV formula injection in campaign audit exports** (`ReportService.java:68-71`).
18. **Broadcast `sendNow` non-atomic race condition** (`BroadcastService.java:134-143`).
19. **Conflicting lead score/stage rules between F9 and F11 + engagement tracking fails on unregistered leads** (`LeadKanbanService`, `LeadScoringService`).
20. **Database schema gaps**: missing `interest_categories`/`student_interests`, `ddl-auto=update` risk on `v_trending_courses`, dangerous `ON DELETE CASCADE` on financial/audit tables, missing approval/ledger/audit tables.
21. **Unhandled HTTP 500s on raw Map payloads** (`AdAnalyticsController`, `AnalyticsController`) & unguarded `POST /api/affiliates/attribute` + unthrottled `track-click`/auth/chatbot endpoints.
22. **Un-wired Recommendation Engine** (`ai-microservice/main.py` stub never called; no generation algorithm).

### MEDIUM
23. Parallel legacy auth (`edumarket_student` / `edumarket_student_user`), `BuilderRoleGuard` legacy login, spoofable `X-User-Role` header, and `AFFILIATE` role conflict on Builder.
24. Seeded landing pages (`data.sql:74-78`) render blank; missing lead capture from public pages; missing server-side URL validation (`//evil.com`).
25. `AudienceService` ignores 3-letter majors (`CSE`, `EEE`, `BBA`); `AutoBroadcastScanner` lacks course approval filter; no student-facing notification inbox page.
26. Currency inconsistency (`$`/`USD` vs. `৳`/`BDT`), `$0` checkout minimum-charge bug, historical invoice prices recomputed from live `courses.price`, 14-row batch PDF truncation, non-ASCII stripping, invoice number race.
27. Duplicate/diverging discount engines (`DiscountCalculationService` vs. `CheckoutDiscountService`), unused `countPaidUses`, no promotion CRUD/usage limits.
28. `CheckoutService` does not auto-trigger referral completion or affiliate attribution; standalone `/api/rewards/redeem` burns points with no ledger/value.
29. `StudentPortalPage` mocked tabs, fabricated progress (`72%`/`45%`), and fake floating chatbot; `InstructorPortfolioPage` unpersisted `avatarUrl` and toast-only Enroll/Message modals.
30. `portfolioService.js` (`VITE_API_URL`) and `leadScoringService.js` (`/api` mismatch) env var bugs; `application.properties` (`GOOGLE_API_KEY`) vs `.env.example` (`GOOGLE_GEMINI_API_KEY`).
31. Inconsistent `@CrossOrigin` annotations across 22 controllers; weak backend password policy; deprecated Jackson 3 `.asText()` and Stripe `payment_method_types[]`.
32. In-memory lead scoring weights; `SocialPostService` timezone/transactional/past-time issues; `AnalyticsService` hardcoded `userId: 3` and missing event types; `CompetitorBenchmarkService` validation & N+1 query; missing DB unique constraints & indexes.
33. `F2` (Ad Tracking) and `F3` (Social Auto-Poster) have no external API integrations (manual/simulated only).

### LOW
34. `GlobalExceptionHandler` maps not-found errors to 400 and lacks handlers for `NumberFormatException` / validation errors.
35. `ReportService` CSV `String.format` omits `Locale.US`; `PdfCampaignReportGenerator` hard-caps at 16 rows with ASCII-only font.
36. Dead code (`analyticsTracker.js`, `CourseRecommendations.jsx`, `STUDENT_CURRENT_COURSES`, `social_post_contents`, `database_creation_query.sql`, unreachable route `App.jsx:828`, unused controller/repo methods).
37. `ProfilePage.jsx:12` links Admin to `/invoices` (403); `AffiliateTrackingPage` shows admin buttons to affiliates; `RbacWorkspacePage` self-blocks Admin preview; `MessagesPage` marks read in background tabs.
38. Sparse automated test coverage (no tests for auth/RBAC/IDOR, checkout, payments, invoices, referrals, notifications, landing pages, analytics, messaging, or chatbot).

---

## 11. Recommended Implementation Order

Execute changes in 5 incremental, verifiable phases so nothing breaks existing records or working functionality:

### Phase 1 — Emergency Security & Auth Foundation (P0)
1. **Remove account takeover & admin self-registration:** Delete/block `/api/student-portal/login` and `/register`; remove `ADMIN` from public `RbacAuthService.register()`, `RegisterPage.jsx`, and `RbacWorkspacePage.jsx`; remove hardcoded `DB_PASSWORD:12345` and `LoginPage.jsx` demo passwords; remove plaintext fallback after hashing seed passwords.
2. **Harden tokens & security config:** Bind `APP_SECURITY_TOKEN_SECRET` (fail fast if missing in prod), add `token_version` + DB status check in `BearerTokenAuthenticationFilter`, centralize CORS in `SecurityConfig` (remove 22 `@CrossOrigin` annotations), restrict student commerce endpoints to `STUDENT` only, and add rate limiting on auth/public endpoints.
3. **Fix broken login/register UX & PDF downloads:** Role-based post-login redirect in `LoginPage.jsx`, switch `InvoicesPage.jsx`/`CheckoutPage.jsx` PDF links to `apiClient.downloadFile()`, remove browser-submitted gateway secret keys (`stripeSecretKey`/`sslStorePasswd`), and standardize all frontend services on `apiClient.js` (remove `VITE_API_URL` and `/api` mismatches).

### Phase 2 — Database Migration & Admin / Approval Workflows (P1)
4. **Apply non-destructive DB migration:** Add `users.(approval_status, account_status, token_version, review/status metadata, deleted_at)`, `courses.(approval_status, is_active, approval metadata, pending_changes, deleted_at)`, `admin_audit_logs`, financial ledgers (`reward_point_transactions`, `payment_attempts`, `affiliate_commissions`, `refunds`), `interest_categories`/`student_interests`, `invoice_number_seq`, unique indexes, and FK indexes. Switch `DB_DDL_AUTO` to `validate`/`none` with Flyway.
5. **Provision initial Admin & build Admin Portal:** Add `AdminBootstrapRunner` (env-driven BCrypt admin), `POST /api/auth/admin/login`, `AdminLoginPage.jsx` (`/admin/login`), `AdminController`/`AdminService` (`/api/admin/**`), and `AdminDashboardPage.jsx` (`/admin`) covering user approval queue, safe user suspend/deactivate/remove, course approval queue, and read-only platform monitoring.
6. **Enforce User & Course Approval end-to-end:** Return `PENDING` (no token) on public signup; enforce `APPROVED + ACTIVE` at login & filter; implement Instructor `POST/PUT /api/courses` + `InstructorCoursesPage.jsx` with reapproval on edits; filter all 7+ course read/checkout/wishlist/broadcast queries (including `AutoBroadcastScanner`) to `APPROVED` courses; fix `CoursesPage.jsx` catalog DTO.

### Phase 3 — Systemic IDOR & Commerce Integrity (P1/P2)
7. **Eliminate all IDORs:** Derive `userId`/`studentId`/`instructorId`/`affiliateId` from `TokenClaims` across `DirectMessageController`, `NotificationController` inbox, `CheckoutController`, `InvoiceController`, `ReferralController`, `RewardController`, `RecommendationController`, `StudentWishlistController`, `PortfolioController`, `LandingPageController` (drop `X-User-Role`), `AffiliateController`, and `CompetitorBenchmarkController`. Remove editable `Active User ID` / `Student ID` inputs for non-admin users.
8. **Fix Commerce, Payments & Financial Integrity:** Split `CheckoutService` transaction around gateway calls; eliminate local HTTP loopback; fix atomic `deductPoints`, atomic referral completion, sequence-based invoice numbers, `$0` checkout handling, and invoice price snapshots; fix SSLCommerz to require verified IPN/callback before `PAID`; consolidate `DiscountCalculationService` and `CheckoutDiscountService`; wire referral completion & affiliate attribution into checkout; standardize currency (`৳`/`BDT`).

### Phase 4 — Feature Completion & Consistency Fixes (P2)
9. **Fix Chatbot, Messaging, Recommendations & Student Portal:** Return created `sessionId` in `ChatbotController`, feed conversation history + catalog context to Gemini, unify env var `GOOGLE_GEMINI_API_KEY`; unify `StudentPortalPage` onto `AuthContext` (remove fake tabs, canned chatbot, and legacy localStorage keys); implement real interest/enrollment-based course recommendations (or integrate FastAPI service); add student notification inbox page; persist `instructors.avatar_url` and wire portfolio Enroll/Message actions.
10. **Fix Growth, Leads, Notifications & Reports:** Unify `LeadScoringService` and `LeadKanbanService` (persist scoring weights, support unregistered lead signals); neutralize CSV formula injection + add `Locale.US` in `ReportService`; fix `BroadcastService.sendNow` race and `AudienceService` 3-letter major filter; replace raw `Map` payloads in `AdAnalyticsController`/`AnalyticsController` with `@Valid` DTOs; fix seeded `landing_pages` JSON and add lead capture; fix `GlobalExceptionHandler` (404/400/validation).

### Phase 5 — Cleanup & Automated Test Suite (P3)
11. **Remove dead code & duplicate entities:** Consolidate `RbacUser`/`UserAccount` and `Student`/`StudentAccount`, remove unused `analyticsTracker.js`, `CourseRecommendations.jsx`, `database_creation_query.sql`, and unreachable route `App.jsx:828`; replace Jackson 3 `.asText()` and deprecated Stripe parameters.
12. **Expand automated verification:** Add JUnit/MockMvc integration tests covering auth, admin provisioning, pending-approval blocks, IDOR denials (403), course approval gating, checkout concurrency, and CSV/PDF report exports.
