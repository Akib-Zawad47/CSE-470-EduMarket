# Phase 1 Security Report — Emergency Security & Auth Foundation (P0)

- **Branch:** `final-merged-v2` (base commit `9e637fe`, no commits or branch switches performed)
- **Preserved Uncommitted Files:** `backend-main/src/main/resources/application.properties` (lines 8 & 18 preserved intact) and `frontend/package-lock.json` (untouched)
- **Pre-modification Backup:** Created outside the Git working tree prior to edits (`scratch/phase1-backup`)

---

## 1. Security Vulnerabilities Addressed

| ID | Vulnerability (from Audit) | Fix Implemented | Verification |
| --- | --- | --- | --- |
| **SEC-01** | Account takeover via `POST /api/student-portal/register` (`ON CONFLICT (email) DO UPDATE SET password_hash`) & legacy `/login` | Removed both handler methods from `StudentWishlistController`, explicitly blocked both routes with `.denyAll()` in `SecurityConfig`, and removed all legacy portal login/register calls from `wishlistService.js`, `StudentPortalPage.jsx`, and `BuilderRoleGuard.jsx`. | `Phase1SecurityFilterChainTest.legacyAccountTakeoverEndpointsAreBlocked` (**PASS**) |
| **SEC-02** | Public self-registration as `ADMIN` | Removed `ADMIN` from `PUBLIC_REGISTRATION_ROLES` in `RbacAuthService` (returns `403 FORBIDDEN`) and removed `ADMIN` from `RegisterPage.jsx`, `RbacWorkspacePage.jsx`, and `App.jsx` copy. | `TokenServiceAndAuthTest.publicAdminRegistrationIsRejectedWithForbidden`, `Phase1SecurityFilterChainTest.publicAdminRegistrationIsDenied` (**PASS**) |
| **SEC-03** | Plaintext password comparison fallback & hardcoded demo passwords | Removed `rawPassword.equals(storedHash)` fallback from `RbacAuthService`; authentication now requires valid BCrypt hashes (`$2a$`/`$2b$`/`$2y$`). Added opt-in `LegacyPasswordMigrationRunner` (`APP_AUTH_MIGRATE_LEGACY_HASHES=false` by default). Removed `DEMO_ACCOUNTS` plaintext passwords from `LoginPage.jsx`. | `TokenServiceAndAuthTest.loginRejectsPlaintextLegacyPasswordHashWithoutFallback` (**PASS**) |
| **SEC-04** | Weak hardcoded default JWT secret & naive custom `parseFlatJson` | Removed `"change-me-in-production-edumarket-secret-key"`. `TokenService` rejects placeholder/short (<32 byte) secrets, generates an ephemeral `SecureRandom` 256-bit key if unset in dev (with startup warning), and uses Jackson `ObjectMapper` with standard 3-part HS256 JWTs validating `alg: HS256` and `typ: JWT`. | `TokenServiceAndAuthTest.tokenServiceRejectsWeakAndPlaceholderSecrets`, `tokenServiceGeneratesAndValidatesStandardJwtAndRejectsTampering` (**PASS**) |
| **SEC-05** | Stateless tokens not invalidated on logout, suspension, deactivation, or pending approval | Added `token_version`, `approval_status`, `account_status`, and `deleted_at` to `users` / `RbacUser`. `BearerTokenAuthenticationFilter` checks live DB user status and `token_version` on every request; `POST /api/auth/logout` increments `token_version` server-side. | `TokenServiceAndAuthTest.bearerFilterInvalidatesTokensAfterStatusChangeOrTokenVersionBump`, `Phase1SecurityFilterChainTest.authenticationRejectsInvalidTokenAndRevokedAccount` (**PASS**) |
| **SEC-06** | Admin allowed to access student purchasing, checkout, wishlist, referrals, rewards, and recommendations | Restricted `/api/v1/checkout/**` (except read-only `GET /students` and `GET /payments`), `/api/wishlist/**`, `/api/cart/**`, `/api/recommendations/**`, `/api/referrals/**`, and `/api/rewards/**` strictly to `ROLE_STUDENT`. Admin retains read-only monitoring on `/api/v1/checkout/students`, `/api/v1/checkout/payments`, and `/api/v1/invoices/**`. | `Phase1SecurityFilterChainTest.adminCannotPurchaseOrAccessStudentCommerce` (**PASS**) |
| **SEC-07** | Cross-user IDOR across checkout, invoices, messages, notifications, wishlists, referrals, rewards, recommendations, affiliates, instructor portfolios, and landing pages | Created `SecurityUtils` and enforced JWT-principal ownership checks in all affected controllers. Removed spoofable `X-User-Role` header in `LandingPageController` and `landingPageService.js`. Added `GET /api/v1/checkout/me` for signed-in student profile/enrollments and removed editable foreign-ID inputs from frontend pages. | `Phase1SecurityFilterChainTest.crossUserIdorRequestsAreDenied`, `authenticatedPdfDownloadEnforcesOwnership` (**PASS**) |
| **SEC-08** | Gateway secret keys accepted from frontend / GET query params; raw card PAN/CVC and wallet PIN sent through backend; SSLCommerz marked `PAID` on session creation | Removed `stripeSecretKey`, `sslStoreId`, `sslStorePasswd`, `cardNumber`, `expiry`, `cvc`, `walletPin` from `PaymentDetailsDto`, `PaymentIntentRequest`, `CheckoutController`, `PaymentGatewayService`, `checkoutService.js`, and `CheckoutPage.jsx`. Switched sandbox to in-process tokenized confirmation with amount & replay verification. Disabled SSLCommerz until verified server-side IPN/callback validation is implemented. | `PaymentGatewaySecurityTest` (3/3 **PASS**) |
| **SEC-09** | Unauthenticated `<a href>` PDF invoice downloads & inconsistent frontend API clients | Replaced bare PDF `<a href>` links in `InvoicesPage.jsx` and `CheckoutPage.jsx` with authenticated `apiClient.downloadFile(...)` calls. Standardized services (`checkoutService`, `portfolioService`, `leadScoringService`, `landingPageService`, `messageService`, `wishlistService`, `authService`, `NotificationCenterPage`, `ChatbotPage`, `CourseRecommendations*`) on `apiClient.js`. Fixed post-login/post-register role redirects. | `Phase1SecurityFilterChainTest.authenticatedPdfDownloadEnforcesOwnership` (**PASS**), `npm run build` (**PASS**) |
| **SEC-10** | Wildcard controller-level `@CrossOrigin` and missing rate limiting | Centralized CORS in `SecurityConfig` via `app.cors.allowed-origins` and removed all 22 controller-level `@CrossOrigin` annotations. Added `RateLimitingFilter` protecting `/api/auth/login`, `/api/auth/register`, `/api/chatbot/ask`, and `/api/affiliates/track-click` with HTTP `429` + `Retry-After`. | `TokenServiceAndAuthTest.rateLimitingFilterBlocksExcessiveRequestsWith429` (**PASS**) |

---

## 2. Temporarily Blocked or Restricted Endpoints

The following endpoints are intentionally blocked or restricted in Phase 1 to eliminate critical security risks until their full replacement flows are implemented in later phases:

| Endpoint | Phase 1 Restriction | Reason | Planned Resolution |
| --- | --- | --- | --- |
| `POST /api/student-portal/login` | **Permanently removed & `.denyAll()`** | Legacy plaintext/unauthenticated session bypass | Replaced by `POST /api/auth/login` |
| `POST /api/student-portal/register` | **Permanently removed & `.denyAll()`** | Account takeover (`ON CONFLICT DO UPDATE password_hash`) | Replaced by `POST /api/auth/register` |
| `POST /api/v1/payment-gateway/intents` | **Blocked (`.denyAll()` + `403`)** | Allowed unverified direct client intent creation with arbitrary amounts | Replaced by in-process server-verified intents via `POST /api/v1/checkout/gateway/intent` |
| `POST /api/v1/payment-gateway/authorize` | **Blocked (`.denyAll()` + `403`)** | Accepted raw card PAN/CVC and wallet PIN directly | Replaced by server-side tokenized flow via `POST /api/v1/checkout/process` |
| SSLCommerz provider (`provider=SSLCOMMERZ`) | **Disabled (`DISABLED_PENDING_IPN`)** | Previously marked payments `PAID` immediately on session creation without IPN/callback verification | Phase 4: Implement verified SSLCommerz redirect + server-side IPN validation API |
| `POST /api/affiliates/attribute` | **Restricted to `ROLE_ADMIN`** | Previously `.authenticated()`, allowing any user to attribute arbitrary clicks/enrollments | Phase 4: Automate server-side attribution inside verified checkout completion |
| `GET /api/v1/checkout/students` | **Restricted to `ROLE_ADMIN`** | Previously exposed all students' PII and enrollments to any student | Students now use `GET /api/v1/checkout/me` |
| `GET /api/v1/invoices/**` (non-GET methods) | **`.denyAll()`** | Invoices are immutable financial records | Read-only for owning `STUDENT` and monitoring `ADMIN` |

---

## 3. Database Changes & Migrations

No destructive SQL was executed and no existing records were altered or dropped.

- **New versioned migration:** `database/migrations/V1__phase1_auth_security_foundation.sql`
  - Adds idempotently (`ADD COLUMN IF NOT EXISTS`) to `users`:
    - `approval_status VARCHAR(20) NOT NULL DEFAULT 'APPROVED'` (`CHECK IN ('PENDING','APPROVED','REJECTED')`)
    - `account_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'` (`CHECK IN ('ACTIVE','SUSPENDED','DEACTIVATED')`)
    - `token_version INT NOT NULL DEFAULT 0` (`CHECK >= 0`)
    - `deleted_at TIMESTAMP NULL`
  - Syncs existing `affiliates.status` (`SUSPENDED` / `PENDING`) non-destructively into `users`.
  - Adds `idx_users_lower_email` and `idx_users_approval_account` indexes.
  - Includes a read-only audit query to identify legacy non-BCrypt `password_hash` rows prior to running the opt-in BCrypt migration (`APP_AUTH_MIGRATE_LEGACY_HASHES=true`).
- **Synchronized schema files:** `database/upgrade_existing_db.sql` and `database/schema.sql`.

---

## 4. Modified & Added Files

### Backend (New Files)
- `backend-main/src/main/java/com/team/edumarket/security/SecurityUtils.java`
- `backend-main/src/main/java/com/team/edumarket/security/RateLimitingFilter.java`
- `backend-main/src/main/java/com/team/edumarket/service/LegacyPasswordMigrationRunner.java`
- `backend-main/src/test/java/com/team/edumarket/security/TokenServiceAndAuthTest.java`
- `backend-main/src/test/java/com/team/edumarket/security/Phase1SecurityFilterChainTest.java`
- `backend-main/src/test/java/com/team/edumarket/service/PaymentGatewaySecurityTest.java`

### Backend (Modified Files)
- `backend-main/src/main/java/com/team/edumarket/config/SecurityConfig.java`
- `backend-main/src/main/java/com/team/edumarket/security/TokenService.java`
- `backend-main/src/main/java/com/team/edumarket/security/BearerTokenAuthenticationFilter.java`
- `backend-main/src/main/java/com/team/edumarket/model/RbacUser.java`
- `backend-main/src/main/java/com/team/edumarket/repository/RbacUserRepository.java`
- `backend-main/src/main/java/com/team/edumarket/service/RbacAuthService.java`
- `backend-main/src/main/java/com/team/edumarket/service/CheckoutService.java`
- `backend-main/src/main/java/com/team/edumarket/service/InvoiceService.java`
- `backend-main/src/main/java/com/team/edumarket/service/PaymentGatewayService.java`
- `backend-main/src/main/java/com/team/edumarket/dto/PaymentDetailsDto.java`
- `backend-main/src/main/java/com/team/edumarket/dto/PaymentIntentRequest.java`
- `backend-main/src/main/java/com/team/edumarket/controller/AuthAndWorkspaceController.java`
- `backend-main/src/main/java/com/team/edumarket/controller/StudentWishlistController.java`
- `backend-main/src/main/java/com/team/edumarket/controller/CheckoutController.java`
- `backend-main/src/main/java/com/team/edumarket/controller/InvoiceController.java`
- `backend-main/src/main/java/com/team/edumarket/controller/PaymentGatewayController.java`
- `backend-main/src/main/java/com/team/edumarket/controller/DirectMessageController.java`
- `backend-main/src/main/java/com/team/edumarket/controller/NotificationController.java`
- `backend-main/src/main/java/com/team/edumarket/controller/ReferralController.java`
- `backend-main/src/main/java/com/team/edumarket/controller/RewardController.java`
- `backend-main/src/main/java/com/team/edumarket/controller/RecommendationController.java`
- `backend-main/src/main/java/com/team/edumarket/controller/AffiliateController.java`
- `backend-main/src/main/java/com/team/edumarket/controller/PortfolioController.java`
- `backend-main/src/main/java/com/team/edumarket/controller/LandingPageController.java`
- `backend-main/src/main/java/com/team/edumarket/controller/PricingController.java`
- `backend-main/src/main/java/com/team/edumarket/controller/AdAnalyticsController.java` (removed `@CrossOrigin`)
- `backend-main/src/main/java/com/team/edumarket/controller/AnalyticsController.java` (removed `@CrossOrigin`)
- `backend-main/src/main/java/com/team/edumarket/controller/ChatbotController.java` (removed `@CrossOrigin`)
- `backend-main/src/main/java/com/team/edumarket/controller/CompetitorBenchmarkController.java` (removed `@CrossOrigin`)
- `backend-main/src/main/java/com/team/edumarket/controller/CourseController.java` (removed `@CrossOrigin`)
- `backend-main/src/main/java/com/team/edumarket/controller/LeadKanbanController.java` (removed `@CrossOrigin`)
- `backend-main/src/main/java/com/team/edumarket/controller/LeadScoringController.java` (removed `@CrossOrigin`)
- `backend-main/src/main/java/com/team/edumarket/controller/ReportController.java` (removed `@CrossOrigin`)
- `backend-main/src/main/java/com/team/edumarket/controller/SocialPostController.java` (removed `@CrossOrigin`)
- `backend-main/src/main/resources/application.properties` (appended Phase 1 security properties; preserved existing local lines 8 & 18)

### Database & Config
- `database/migrations/V1__phase1_auth_security_foundation.sql` (new)
- `database/upgrade_existing_db.sql`
- `database/schema.sql`
- `.env.example`

### Frontend (Modified Files)
- `frontend/src/App.jsx`
- `frontend/src/context/AuthContext.jsx`
- `frontend/src/services/apiClient.js`
- `frontend/src/services/authService.js`
- `frontend/src/services/checkoutService.js`
- `frontend/src/services/portfolioService.js`
- `frontend/src/services/leadScoringService.js`
- `frontend/src/services/landingPageService.js`
- `frontend/src/services/messageService.js`
- `frontend/src/services/wishlistService.js`
- `frontend/src/pages/LoginPage.jsx`
- `frontend/src/pages/RegisterPage.jsx`
- `frontend/src/pages/RbacWorkspacePage.jsx`
- `frontend/src/pages/CheckoutPage.jsx`
- `frontend/src/pages/InvoicesPage.jsx`
- `frontend/src/pages/MessagesPage.jsx`
- `frontend/src/pages/ReferralRewardsPage.jsx`
- `frontend/src/pages/PricePreviewPage.jsx`
- `frontend/src/pages/StudentPortalPage.jsx`
- `frontend/src/pages/NotificationCenterPage.jsx`
- `frontend/src/pages/AffiliateTrackingPage.jsx`
- `frontend/src/pages/InstructorPortfolioPage.jsx`
- `frontend/src/pages/LandingPageBuilderPage.jsx`
- `frontend/src/pages/ChatbotPage.jsx`
- `frontend/src/components/BuilderRoleGuard.jsx`
- `frontend/src/components/CourseRecommendationsPage.jsx`
- `frontend/src/components/CourseRecommendations.jsx`

---

## 5. Verification & Build Results

### Backend Compilation & Automated Tests
Command:
```powershell
Set-Location 'backend-main'; .\mvnw.cmd test "-Dtest=AffiliateTrackingServiceTest,CompetitorBenchmarkServiceTest,LeadKanbanServiceTest,ReportServiceTest,TokenServiceAndAuthTest,PaymentGatewaySecurityTest,Phase1SecurityFilterChainTest" -o
```
Actual Output Summary:
- `Phase1SecurityFilterChainTest`: **7 run, 0 failures, 0 errors, 0 skipped**
- `TokenServiceAndAuthTest`: **8 run, 0 failures, 0 errors, 0 skipped**
- `PaymentGatewaySecurityTest`: **3 run, 0 failures, 0 errors, 0 skipped**
- `AffiliateTrackingServiceTest`: **2 run, 0 failures, 0 errors, 0 skipped**
- `CompetitorBenchmarkServiceTest`: **2 run, 0 failures, 0 errors, 0 skipped**
- `LeadKanbanServiceTest`: **3 run, 0 failures, 0 errors, 0 skipped**
- `ReportServiceTest`: **3 run, 0 failures, 0 errors, 0 skipped**
- **Total: 28 tests run, 0 failures, 0 errors, 0 skipped — `BUILD SUCCESS`**

*(Note: `EdumarketApplicationTests` was not executed against a live PostgreSQL instance because Phase 1 explicitly forbade modifying/resetting the live database.)*

### Frontend Production Build & Lint
- `Set-Location 'frontend'; npm run build` (Vite v8.3.8): **PASS** — `682 modules transformed`, built in `1.41s`.
- `Set-Location 'frontend'; npm run lint` (`oxlint`): **PASS** — `0 errors`, `35` pre-existing React Compiler warnings across `54` files.

---

## 6. Remaining Security & Functional Items for Subsequent Phases

### Phase 2 — Admin Provisioning, Separate Admin Login, User Approval Queue & Account Management
- Provision the initial `ADMIN` account securely via environment-driven startup provisioning (hashed with BCrypt, never hardcoded in source or frontend).
- Build the dedicated **Admin Login** option on `/login` leading to a separate Admin Login page and Admin Dashboard.
- Flip `app.auth.require-approval-on-register=true` once the Admin User Approval Queue UI/API (`GET/POST /api/admin/users`, approve/reject/suspend/deactivate/remove) is implemented so new `STUDENT`, `INSTRUCTOR`, and `AFFILIATE` accounts start in `PENDING` state.
- Add admin audit logging table and user-management action trails.

### Phase 3 — Course Management & Course Approval Workflow
- Add `courses.approval_status` (`PENDING`, `APPROVED`, `REJECTED`), instructor course creation/editing endpoints, Admin course approval queue, and re-approval triggers on substantive course edits.
- Restrict public course catalog, wishlist, recommendations, and checkout strictly to `APPROVED` courses.
- Scope instructor-level analytics, benchmarks, and leads so instructors can only manage/view their own courses' operational data where applicable.

### Phase 4 & Beyond — Remaining Hardening
- Implement verified SSLCommerz redirect + server-side IPN/Order Validation API before re-enabling SSLCommerz.
- Add checkout idempotency keys, DB row-level locking on reward-point redemption, and automatic server-side referral/affiliate completion inside checkout.
- Migrate JWT storage from `localStorage` to `HttpOnly; Secure; SameSite` cookies if XSS threat model requires cookie-based sessions.
- Address `ChatbotController` session ownership (currently public for guest EduBot usage; rate-limited in Phase 1) and remove remaining placeholder preview tabs in `StudentPortalPage.jsx` / `InstructorPortfolioPage.jsx`.
- Set `APP_SECURITY_REQUIRE_CONFIGURED_SECRET=true` and provide a strong 32+ byte `APP_SECURITY_TOKEN_SECRET` in production deployments.
