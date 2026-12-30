# EduMarket Phase 4 Report — Verified Payments, Checkout Atomicity & Referral/Affiliate Integrity

- **Branch:** `final-merged-v2` (base commit `9e637fe`, no commits/pushes made; pre-existing uncommitted changes in `backend-main/src/main/resources/application.properties` lines 8 & 18 and `frontend/package-lock.json` preserved)
- **Date:** 2026-12-25
- **Status:** **COMPLETE** (awaiting review before Phase 5)

---

## 1. Database Backup Reminder & Non-Destructive `V4` Migration

> **Before applying `V4` to an existing PostgreSQL database, take a full binary backup first:**
> ```bash
> pg_dump -Fc edumarket > edumarket_pre_v4.dump
> psql -d edumarket -f database/migrations/V4__phase4_payments_and_ledgers.sql
> ```

### Changes in `database/migrations/V4__phase4_payments_and_ledgers.sql`
Synced identically into `database/upgrade_existing_db.sql` and `database/schema.sql`:
- **Race-free invoice sequence:** `CREATE SEQUENCE IF NOT EXISTS invoice_number_seq`, initialized via `setval(...)` to `GREATEST(MAX(invoice_id), 1)`.
- **Historical snapshot columns on `invoices`:** `currency` (`DEFAULT 'USD'`), `original_price`, `promo_discount`, `points_redeemed`, `points_discount`, and `course_title`, plus an idempotent non-destructive backfill for existing invoices.
- **Ledger tables (all using `ON DELETE RESTRICT` on financial/user foreign keys; zero `ON DELETE CASCADE`):**
  - `payment_attempts` — `UNIQUE (idempotency_key)`, `UNIQUE (transaction_ref)`, `cart_snapshot_json`, `gateway_page_url`, `validation_id`, `status` (`PENDING`, `PAID`, `FAILED`, `CANCELLED`, `REFUNDED`).
  - `reward_point_transactions` — audit trail for every point mutation (`CHECKOUT_REDEEM`, `MANUAL_REDEEM`, `REFERRAL_BONUS`, `REFUND_RESTORE`, `ADMIN_ADJUST`).
  - `affiliate_commissions` — immutable Tier-1 and Tier-2 commission snapshots with `UNIQUE (affiliate_id, payment_id, tier)`.
  - `refunds` — refund request/processing ledger linked to `payments(payment_id) ON DELETE RESTRICT`.
- **Partial unique & operational indexes:**
  - `uq_referrals_referred_id` on `referrals(referred_id) WHERE referred_id IS NOT NULL`
  - `uq_affiliate_clicks_enrollment` on `affiliate_clicks(enrollment_id) WHERE enrollment_id IS NOT NULL`
  - `idx_payment_attempts_student`, `idx_reward_tx_student`, `idx_affiliate_commissions_aff`, `idx_refunds_payment`

---

## 2. Verified SSLCommerz Flow, `$0` Checkout & Transaction Separation

- **`PaymentGatewayService.java`**
  - Preserves `payment.sslcommerz.enabled=false` default so SSLCommerz stays safely disabled unless explicitly enabled with server-side `SSLCOMMERZ_STORE_ID` and `SSLCOMMERZ_STORE_PASSWD`.
  - When enabled, `createSslCommerzRedirectSession(...)` initiates a hosted redirect session (`PENDING_REDIRECT` + `GatewayPageURL`) and **never marks a payment `PAID` on session creation**.
  - `verifySslCommerzValidation(...)` calls SSLCommerz's Order Validation API (`validator/api/validationserverAPI.php`) and strictly verifies `status IN ('VALID', 'VALIDATED')`, `tran_id`, `currency`, and exact 2-decimal `amount`.
  - Added `$0.00` zero-balance settlement (`Zero-Balance Settlement` / `ZERO_BALANCE_READY`) in `createPaymentIntent(...)` and `authorize(...)` so 100% discounted or reward-point-covered checkouts never trigger Stripe/SSLCommerz minimum-charge errors.
  - Added intent-level course price snapshots (`intentPriceSnapshots` + `verifyPriceSnapshot(...)`) to detect concurrent Admin staged-revision price changes between intent creation and checkout.
  - Confirmed zero self-loopback HTTP calls remain anywhere in the backend.
- **Transaction Separation (`CheckoutService.java` + `CheckoutSettlementService.java`)**
  - Removed `@Transactional` from `CheckoutService.processCheckout(...)` and kept `handleSslCommerzIpn(...)` / `verifySslCommerzPayment(...)` non-transactional so external gateway HTTP calls never hold open database connections.
  - Isolated all DB writes into short atomic `@Transactional` methods in `CheckoutSettlementService.java`.
- **SSLCommerz Endpoints (`CheckoutController.java` + `SecurityConfig.java`)**
  - `POST /api/v1/checkout/sslcommerz/ipn` (supports both standard `application/x-www-form-urlencoded` gateway callbacks and JSON test harnesses; publicly reachable in `SecurityConfig` and strictly authenticated via SSLCommerz's server-side Order Validation API).
  - `POST /api/v1/checkout/sslcommerz/verify` (`ROLE_STUDENT` only, verifies attempt ownership before invoking the same server-side Order Validation API).

---

## 3. Checkout Atomicity, Invoice Snapshots & Discount Consolidation

- **Idempotency enforcement:** `CheckoutRequest.idempotencyKey` is checked against `payment_attempts`. Re-submitting an already-`PAID` key returns the existing settled `CheckoutResponse` and invoices without charging or deducting reward points again; cross-student key reuse is rejected with `403 FORBIDDEN`.
- **Race-free invoice numbers & historical snapshots:** `CheckoutSettlementService` allocates numbers from `invoiceRepository.nextInvoiceSequence()` (`SELECT nextval('invoice_number_seq')`) and stores `currency`, `originalPrice`, `promoDiscount`, `pointsRedeemed`, `pointsDiscount`, and `courseTitle` on every `Invoice`. `InvoiceRepository.findInvoiceDetail*` queries prefer snapshot columns via `COALESCE(...)` so later course edits never alter past invoices.
- **Atomic reward-point deduction:** Replaced read-modify-write point deduction with `StudentRepository.deductPoints(studentId, pointsRedeemed)`. If concurrent activity reduces the balance below `pointsRedeemed` (`0` rows updated), settlement fails atomically with `409 CONFLICT`. Every deduction/credit writes to `reward_point_transactions`.
- **Discount consolidation:** `DiscountCalculationService` now delegates directly to `CheckoutDiscountService.evaluateCart(...)`, ensuring `/pricing` and `/checkout` share identical coupon trimming, promotion eligibility, and 2-decimal `HALF_UP` rounding.

---

## 4. Automatic Referral Completion & Affiliate Attribution

- **Referral double-credit protection (`ReferralService.java` + `ReferralRepository.java`):**
  - Added atomic conditional update `ReferralRepository.markCompletedIfPending(referralId, rewardAmount)` (`WHERE referral_id = :id AND status = 'PENDING'`).
  - Referrer reward points and `reward_point_transactions` (`REFERRAL_BONUS`) are credited **only** when `updated == 1`.
  - Automatically invoked inside `CheckoutSettlementService.settleVerifiedPayment(...)`.
- **Affiliate attribution & commission snapshotting (`AffiliateTrackingService.java` + `AffiliateClickRepository.java`):**
  - Updated `AffiliateClickRepository.sumPaidRevenueForAffiliate` and `countPaidConversionsForAffiliate` to require `e.status IN ('ACTIVE', 'COMPLETED')` in addition to `p.payment_status = 'PAID'`.
  - Added `attributeAndSnapshotCommissions(...)` invoked automatically during verified checkout settlement when `affiliateClickId` is present:
    - Verifies click/course match, unattributed click/enrollment, and `APPROVED` affiliate status.
    - Blocks self-referrals (`affiliateId == studentId`).
    - Snapshots Tier-1 and Tier-2 commissions into `affiliate_commissions` (`UNIQUE (affiliate_id, payment_id, tier)`).
    - Blocks self-parenting (`A -> A`) and 2-node parent cycles (`A -> B -> A`) in both commission snapshotting and `buildSummary(...)`.

---

## 5. Frontend Updates

- **`frontend/src/services/checkoutService.js`**: Added `verifySslCommerzPayment(...)`.
- **`frontend/src/pages/CheckoutPage.jsx`**:
  - Generates a compact per-checkout `idempotencyKey` (`<= 115` chars) sent on `POST /api/v1/checkout/process` and rotated on cart/coupon/points/method change or completion.
  - Forwards optional `?clickId=...` URL parameter as `affiliateClickId`.
  - Clean `$0.00` checkout UX (hides payment token fields and submits directly to `Zero-Balance Settlement`).
  - Supports server-managed `SSLCOMMERZ` redirect option, displays `GatewayPageURL` redirect link on `PENDING` responses, and handles return-URL verification (`?sslStatus=...&tran_id=...&val_id=...`).

---

## 6. Files Created & Modified

### Created
- `database/migrations/V4__phase4_payments_and_ledgers.sql`
- `backend-main/src/main/java/com/team/edumarket/model/PaymentAttempt.java`
- `backend-main/src/main/java/com/team/edumarket/model/RewardPointTransaction.java`
- `backend-main/src/main/java/com/team/edumarket/model/AffiliateCommission.java`
- `backend-main/src/main/java/com/team/edumarket/model/Refund.java`
- `backend-main/src/main/java/com/team/edumarket/repository/PaymentAttemptRepository.java`
- `backend-main/src/main/java/com/team/edumarket/repository/RewardPointTransactionRepository.java`
- `backend-main/src/main/java/com/team/edumarket/repository/AffiliateCommissionRepository.java`
- `backend-main/src/main/java/com/team/edumarket/repository/RefundRepository.java`
- `backend-main/src/main/java/com/team/edumarket/service/CheckoutSettlementService.java`
- `backend-main/src/test/java/com/team/edumarket/service/Phase4PaymentAndLedgerTest.java`
- `backend-main/src/test/java/com/team/edumarket/security/Phase4PaymentMvcTest.java`
- `PHASE_4_PAYMENT_REPORT.md`

### Modified
- `database/schema.sql`, `database/upgrade_existing_db.sql`
- `backend-main/src/main/resources/application.properties` (appended SSLCommerz URLs/sandbox flags only; preserved lines 8 & 18)
- `.env.example`
- `backend-main/src/main/java/com/team/edumarket/model/Invoice.java`
- `backend-main/src/main/java/com/team/edumarket/repository/InvoiceRepository.java`
- `backend-main/src/main/java/com/team/edumarket/repository/ReferralRepository.java`
- `backend-main/src/main/java/com/team/edumarket/repository/AffiliateClickRepository.java`
- `backend-main/src/main/java/com/team/edumarket/dto/CheckoutRequest.java`
- `backend-main/src/main/java/com/team/edumarket/dto/CheckoutResponse.java`
- `backend-main/src/main/java/com/team/edumarket/service/PaymentGatewayService.java`
- `backend-main/src/main/java/com/team/edumarket/service/CheckoutService.java`
- `backend-main/src/main/java/com/team/edumarket/service/DiscountCalculationService.java`
- `backend-main/src/main/java/com/team/edumarket/service/ReferralService.java`
- `backend-main/src/main/java/com/team/edumarket/service/RewardService.java`
- `backend-main/src/main/java/com/team/edumarket/service/AffiliateTrackingService.java`
- `backend-main/src/main/java/com/team/edumarket/controller/CheckoutController.java`
- `backend-main/src/main/java/com/team/edumarket/config/SecurityConfig.java`
- `frontend/src/services/checkoutService.js`
- `frontend/src/pages/CheckoutPage.jsx`
- `EDUMARKET_PROGRESS.md`

---

## 7. Verification Results

| Suite / Check | Result | Exact Counts |
| --- | --- | --- |
| Backend unit & MVC tests (all 13 suites) | **PASS** | **57 run, 0 failures, 0 errors, 0 skipped** |
| — Existing suites (11 classes: Phases 0–3) | **PASS** | 46/46 passing |
| — `Phase4PaymentAndLedgerTest` | **PASS** | 10/10 passing |
| — `Phase4PaymentMvcTest` | **PASS** | 1/1 passing |
| — Skipped DB integration test (`EdumarketApplicationTests`) | **NOT RUN (requires live PostgreSQL)** | Excluded from unit/MVC filter |
| Frontend production build (`npm run build`) | **PASS** | 688 modules transformed in 612ms, 0 errors |
| Frontend linter (`npm run lint` / `oxlint`) | **PASS** | 0 errors (38 pre-existing warnings, 0 new warnings) |

---

## 8. Remaining Items for Phase 5
- Refund execution workflow UI/API on top of the new `refunds` ledger table (reversing enrollments, restoring points via `REFUND_RESTORE`, reversing `affiliate_commissions`).
- Live PostgreSQL end-to-end integration test execution after running `V4` on a backed-up database.
- Analytics, Chatbot, and remaining Phase 5 UI/audit hardening items.
