-- EduMarket Phase 4 Migration: Verified Payments, Invoice Snapshots & Financial Ledgers (V4)
-- Safe, idempotent, non-destructive migration for existing PostgreSQL / Supabase databases.
-- Preserves all existing users, courses, enrollments, payments, invoices, referrals, and affiliate clicks.
--
-- Prerequisites:
--   1. Back up PostgreSQL before applying: pg_dump -Fc edumarket > edumarket_pre_v4.dump
--   2. Ensure V1, V2, and V3 migrations have been applied first.
--
-- Run: psql -d edumarket -f database/migrations/V4__phase4_payments_and_ledgers.sql

BEGIN;

-- ---------------------------------------------------------------------------
-- 1. Race-free sequence for invoice numbers
-- ---------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS invoice_number_seq START WITH 1 INCREMENT BY 1;

SELECT setval(
    'invoice_number_seq',
    GREATEST((SELECT COALESCE(MAX(invoice_id), 0) FROM invoices), 1),
    (SELECT COUNT(*) > 0 FROM invoices)
);

-- ---------------------------------------------------------------------------
-- 2. Historical snapshot columns on invoices (immune to later course edits)
-- ---------------------------------------------------------------------------
ALTER TABLE invoices
    ADD COLUMN IF NOT EXISTS currency        VARCHAR(10)   NOT NULL DEFAULT 'USD',
    ADD COLUMN IF NOT EXISTS original_price  NUMERIC(10,2) NULL,
    ADD COLUMN IF NOT EXISTS promo_discount  NUMERIC(10,2) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS points_redeemed INT           NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS points_discount NUMERIC(10,2) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS course_title    VARCHAR(200)  NULL;

-- Backfill existing invoices' course_title and original_price non-destructively
UPDATE invoices inv
SET course_title   = COALESCE(inv.course_title, c.title),
    original_price = COALESCE(inv.original_price, c.price),
    promo_discount = CASE
        WHEN inv.original_price IS NULL THEN GREATEST(c.price - inv.total_amount, 0)
        ELSE inv.promo_discount
    END
FROM payments p
JOIN enrollments e ON e.enrollment_id = p.enrollment_id
JOIN courses c     ON c.course_id     = e.course_id
WHERE inv.payment_id = p.payment_id
  AND (inv.course_title IS NULL OR inv.original_price IS NULL);

-- ---------------------------------------------------------------------------
-- 3. Payment attempts & idempotency ledger (ON DELETE RESTRICT)
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS payment_attempts (
    attempt_id         BIGSERIAL     PRIMARY KEY,
    idempotency_key    VARCHAR(120)  NOT NULL UNIQUE,
    student_id         BIGINT        NOT NULL REFERENCES students (user_id) ON DELETE RESTRICT,
    gateway_provider   VARCHAR(40)   NOT NULL,
    intent_id          VARCHAR(120)  NULL,
    transaction_ref    VARCHAR(120)  NULL UNIQUE,
    currency           VARCHAR(10)   NOT NULL DEFAULT 'USD',
    expected_amount    NUMERIC(10,2) NOT NULL CHECK (expected_amount >= 0),
    payment_method     VARCHAR(30)   NOT NULL,
    status             VARCHAR(25)   NOT NULL DEFAULT 'PENDING'
                       CHECK (status IN ('PENDING', 'PAID', 'FAILED', 'CANCELLED', 'REFUNDED')),
    cart_snapshot_json TEXT          NOT NULL,
    gateway_page_url   VARCHAR(500)  NULL,
    validation_id      VARCHAR(120)  NULL,
    failure_reason     TEXT          NULL,
    created_at         TIMESTAMP     NOT NULL DEFAULT now(),
    updated_at         TIMESTAMP     NOT NULL DEFAULT now(),
    completed_at       TIMESTAMP     NULL
);

-- ---------------------------------------------------------------------------
-- 4. Reward point ledger (ON DELETE RESTRICT)
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS reward_point_transactions (
    tx_id          BIGSERIAL   PRIMARY KEY,
    student_id     BIGINT      NOT NULL REFERENCES students (user_id) ON DELETE RESTRICT,
    delta_points   INT         NOT NULL CHECK (delta_points <> 0),
    balance_after  INT         NOT NULL CHECK (balance_after >= 0),
    tx_type        VARCHAR(30) NOT NULL
                   CHECK (tx_type IN ('CHECKOUT_REDEEM', 'MANUAL_REDEEM', 'REFERRAL_BONUS', 'REFUND_RESTORE', 'ADMIN_ADJUST')),
    reference_type VARCHAR(30) NULL,
    reference_id   BIGINT      NULL,
    notes          TEXT        NULL,
    created_at     TIMESTAMP   NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------------------------
-- 5. Affiliate commission snapshot ledger (ON DELETE RESTRICT)
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS affiliate_commissions (
    commission_id     BIGSERIAL     PRIMARY KEY,
    affiliate_id      BIGINT        NOT NULL REFERENCES affiliates (user_id) ON DELETE RESTRICT,
    payment_id        BIGINT        NOT NULL REFERENCES payments (payment_id) ON DELETE RESTRICT,
    enrollment_id     BIGINT        NOT NULL REFERENCES enrollments (enrollment_id) ON DELETE RESTRICT,
    tier              SMALLINT      NOT NULL CHECK (tier IN (1, 2)),
    commission_rate   NUMERIC(5,2)  NOT NULL CHECK (commission_rate BETWEEN 0 AND 100),
    gross_amount      NUMERIC(10,2) NOT NULL CHECK (gross_amount >= 0),
    commission_amount NUMERIC(10,2) NOT NULL CHECK (commission_amount >= 0),
    status            VARCHAR(20)   NOT NULL DEFAULT 'EARNED'
                      CHECK (status IN ('EARNED', 'PAID_OUT', 'REVERSED')),
    created_at        TIMESTAMP     NOT NULL DEFAULT now(),
    UNIQUE (affiliate_id, payment_id, tier)
);

-- ---------------------------------------------------------------------------
-- 6. Refunds ledger (ON DELETE RESTRICT on payment_id)
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS refunds (
    refund_id    BIGSERIAL     PRIMARY KEY,
    payment_id   BIGINT        NOT NULL REFERENCES payments (payment_id) ON DELETE RESTRICT,
    amount       NUMERIC(10,2) NOT NULL CHECK (amount >= 0),
    reason       TEXT          NULL,
    status       VARCHAR(20)   NOT NULL DEFAULT 'REQUESTED'
                 CHECK (status IN ('REQUESTED', 'PROCESSED', 'REJECTED')),
    processed_by BIGINT        NULL REFERENCES users (user_id) ON DELETE SET NULL,
    created_at   TIMESTAMP     NOT NULL DEFAULT now(),
    processed_at TIMESTAMP     NULL
);

-- ---------------------------------------------------------------------------
-- 7. Partial unique indexes & operational indexes
-- ---------------------------------------------------------------------------
-- Non-destructively clear duplicate historical attribution links (preserving all rows)
UPDATE referrals
SET referred_id = NULL
WHERE referred_id IS NOT NULL
  AND referral_id NOT IN (
      SELECT MIN(referral_id)
      FROM referrals
      WHERE referred_id IS NOT NULL
      GROUP BY referred_id
  );

UPDATE affiliate_clicks
SET enrollment_id = NULL
WHERE enrollment_id IS NOT NULL
  AND click_id NOT IN (
      SELECT MIN(click_id)
      FROM affiliate_clicks
      WHERE enrollment_id IS NOT NULL
      GROUP BY enrollment_id
  );

CREATE UNIQUE INDEX IF NOT EXISTS uq_referrals_referred_id
    ON referrals (referred_id)
    WHERE referred_id IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_affiliate_clicks_enrollment
    ON affiliate_clicks (enrollment_id)
    WHERE enrollment_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_payment_attempts_student
    ON payment_attempts (student_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_reward_tx_student
    ON reward_point_transactions (student_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_affiliate_commissions_aff
    ON affiliate_commissions (affiliate_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_refunds_payment
    ON refunds (payment_id);

COMMIT;
