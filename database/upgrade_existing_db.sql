-- EduMarket: Safe idempotent upgrade script for existing PostgreSQL / Supabase databases
-- Run: psql -d edumarket -f database/upgrade_existing_db.sql

BEGIN;

-- 1. Ensure social_posts supports the Feature 3 Multi-Channel Auto-Poster columns
CREATE TABLE IF NOT EXISTS social_posts (
    post_id         BIGSERIAL PRIMARY KEY,
    campaign_id     BIGINT REFERENCES campaigns (campaign_id) ON DELETE SET NULL,
    course_title    VARCHAR(200),
    platform        VARCHAR(30) NOT NULL,
    content         TEXT NOT NULL DEFAULT '',
    hashtags        VARCHAR(255),
    scheduled_time  TIMESTAMP,
    status          VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED',
    published_time  TIMESTAMP
);

ALTER TABLE social_posts ADD COLUMN IF NOT EXISTS course_title   VARCHAR(200);
ALTER TABLE social_posts ADD COLUMN IF NOT EXISTS content        TEXT NOT NULL DEFAULT '';
ALTER TABLE social_posts ADD COLUMN IF NOT EXISTS hashtags       VARCHAR(255);
ALTER TABLE social_posts ADD COLUMN IF NOT EXISTS scheduled_time TIMESTAMP;
ALTER TABLE social_posts ADD COLUMN IF NOT EXISTS status         VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED';
ALTER TABLE social_posts ADD COLUMN IF NOT EXISTS published_time TIMESTAMP;
ALTER TABLE social_posts ALTER COLUMN campaign_id DROP NOT NULL;

-- 2. Ensure wishlists table exists (Feature 13)
CREATE TABLE IF NOT EXISTS wishlists (
    wishlist_id  BIGSERIAL PRIMARY KEY,
    student_id   BIGINT NOT NULL REFERENCES students (user_id) ON DELETE CASCADE,
    course_id    BIGINT NOT NULL REFERENCES courses (course_id) ON DELETE CASCADE,
    added_at     TIMESTAMP NOT NULL DEFAULT now(),
    UNIQUE (student_id, course_id)
);

-- 3. Ensure notification_broadcasts table exists (Feature 14)
CREATE TABLE IF NOT EXISTS notification_broadcasts (
    broadcast_id      BIGSERIAL PRIMARY KEY,
    type              VARCHAR(30) NOT NULL,
    title             VARCHAR(200) NOT NULL,
    message           TEXT NOT NULL,
    course_id         BIGINT REFERENCES courses (course_id) ON DELETE SET NULL,
    promotion_id      BIGINT REFERENCES promotions (promotion_id) ON DELETE SET NULL,
    segment_id        BIGINT REFERENCES segments (segment_id) ON DELETE SET NULL,
    interest_field    VARCHAR(100),
    session_time      TIMESTAMP,
    send_email        BOOLEAN NOT NULL DEFAULT TRUE,
    status            VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED',
    scheduled_at      TIMESTAMP NOT NULL DEFAULT now(),
    sent_at           TIMESTAMP,
    recipients_count  INT NOT NULL DEFAULT 0,
    emails_sent       INT NOT NULL DEFAULT 0,
    emails_failed     INT NOT NULL DEFAULT 0,
    source_type       VARCHAR(30),
    source_id         BIGINT,
    created_by        BIGINT REFERENCES users (user_id) ON DELETE SET NULL,
    created_at        TIMESTAMP NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_notification_broadcasts_source
    ON notification_broadcasts (source_type, source_id)
    WHERE source_type IS NOT NULL AND source_id IS NOT NULL;

-- 4. Phase 1 Auth & Security Foundation columns on users (matches migrations/V1__phase1_auth_security_foundation.sql)
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS approval_status VARCHAR(20) NOT NULL DEFAULT 'APPROVED',
    ADD COLUMN IF NOT EXISTS account_status  VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN IF NOT EXISTS token_version   INT         NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS deleted_at      TIMESTAMP   NULL;

-- Backfill NULLs in case Hibernate ddl-auto=update created columns as nullable on pre-existing rows
UPDATE users
SET approval_status = COALESCE(approval_status, 'APPROVED'),
    account_status  = COALESCE(account_status, 'ACTIVE'),
    token_version   = COALESCE(token_version, 0)
WHERE approval_status IS NULL OR account_status IS NULL OR token_version IS NULL;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_approval_status') THEN
        ALTER TABLE users
            ADD CONSTRAINT chk_users_approval_status
            CHECK (approval_status IN ('PENDING', 'APPROVED', 'REJECTED'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_account_status') THEN
        ALTER TABLE users
            ADD CONSTRAINT chk_users_account_status
            CHECK (account_status IN ('ACTIVE', 'SUSPENDED', 'DEACTIVATED'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_token_version') THEN
        ALTER TABLE users
            ADD CONSTRAINT chk_users_token_version
            CHECK (token_version >= 0);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_users_lower_email ON users (LOWER(email));
CREATE INDEX IF NOT EXISTS idx_users_approval_account ON users (approval_status, account_status);

-- 5. Phase 2 Admin Portal, Approval Metadata, Course Review History & Audit Logs
--    (matches database/migrations/V2__phase2_admin_portal_and_approvals.sql)
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS approved_by       BIGINT    NULL REFERENCES users (user_id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS approved_at       TIMESTAMP NULL,
    ADD COLUMN IF NOT EXISTS rejection_reason  TEXT      NULL,
    ADD COLUMN IF NOT EXISTS status_reason     TEXT      NULL,
    ADD COLUMN IF NOT EXISTS status_updated_by BIGINT    NULL REFERENCES users (user_id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS status_updated_at TIMESTAMP NULL;

ALTER TABLE courses
    ADD COLUMN IF NOT EXISTS approval_status  VARCHAR(20) NOT NULL DEFAULT 'APPROVED',
    ADD COLUMN IF NOT EXISTS approved_by      BIGINT      NULL REFERENCES users (user_id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS approved_at      TIMESTAMP   NULL,
    ADD COLUMN IF NOT EXISTS rejection_reason TEXT        NULL,
    ADD COLUMN IF NOT EXISTS updated_at       TIMESTAMP   NOT NULL DEFAULT now();

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_courses_approval_status') THEN
        ALTER TABLE courses
            ADD CONSTRAINT chk_courses_approval_status
            CHECK (approval_status IN ('PENDING', 'APPROVED', 'REJECTED'));
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS admin_audit_logs (
    audit_id       BIGSERIAL    PRIMARY KEY,
    admin_user_id  BIGINT       NULL REFERENCES users (user_id) ON DELETE SET NULL,
    action         VARCHAR(60)  NOT NULL,
    target_type    VARCHAR(30)  NOT NULL,
    target_id      BIGINT       NULL,
    previous_state VARCHAR(120) NULL,
    new_state      VARCHAR(120) NULL,
    reason         TEXT         NULL,
    created_at     TIMESTAMP    NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS course_review_history (
    review_history_id BIGSERIAL   PRIMARY KEY,
    course_id         BIGINT      NOT NULL REFERENCES courses (course_id) ON DELETE RESTRICT,
    reviewer_user_id  BIGINT      NULL REFERENCES users (user_id) ON DELETE SET NULL,
    decision          VARCHAR(30) NOT NULL CHECK (decision IN (
                          'SUBMITTED', 'APPROVED', 'REJECTED', 'RESUBMITTED',
                          'REVISION_SUBMITTED', 'REVISION_APPROVED', 'REVISION_REJECTED',
                          'ARCHIVED', 'RESTORED'
                      )),
    notes             TEXT        NULL,
    created_at        TIMESTAMP   NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_users_role_approval_account ON users (role, approval_status, account_status);
CREATE INDEX IF NOT EXISTS idx_courses_approval_status ON courses (approval_status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_admin_audit_logs_created ON admin_audit_logs (created_at DESC);
CREATE INDEX IF NOT EXISTS idx_admin_audit_logs_target ON admin_audit_logs (target_type, target_id);
CREATE INDEX IF NOT EXISTS idx_course_review_history_course ON course_review_history (course_id, created_at DESC);

-- 6. Phase 3 Course Lifecycle, Staged Revisions & Approval Enforcement
--    (matches database/migrations/V3__phase3_course_lifecycle_and_reapproval.sql)
ALTER TABLE courses
    ADD COLUMN IF NOT EXISTS is_active               BOOLEAN     NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS submitted_at            TIMESTAMP   NULL,
    ADD COLUMN IF NOT EXISTS published_at            TIMESTAMP   NULL,
    ADD COLUMN IF NOT EXISTS deleted_at              TIMESTAMP   NULL,
    ADD COLUMN IF NOT EXISTS pending_revision_status VARCHAR(20) NULL;

UPDATE courses
SET published_at = COALESCE(approved_at, created_at)
WHERE approval_status = 'APPROVED'
  AND published_at IS NULL;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_courses_approval_status') THEN
        ALTER TABLE courses DROP CONSTRAINT chk_courses_approval_status;
    END IF;
    ALTER TABLE courses
        ADD CONSTRAINT chk_courses_approval_status
        CHECK (approval_status IN ('DRAFT', 'PENDING', 'APPROVED', 'REJECTED'));

    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_courses_pending_revision_status') THEN
        ALTER TABLE courses
            ADD CONSTRAINT chk_courses_pending_revision_status
            CHECK (pending_revision_status IS NULL
                   OR pending_revision_status IN ('PENDING_REVIEW', 'APPROVED', 'REJECTED'));
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS course_revisions (
    revision_id          BIGSERIAL     PRIMARY KEY,
    course_id            BIGINT        NOT NULL REFERENCES courses (course_id) ON DELETE RESTRICT,
    instructor_id        BIGINT        NOT NULL REFERENCES instructors (user_id) ON DELETE RESTRICT,
    proposed_title       VARCHAR(200)  NOT NULL,
    proposed_description TEXT          NULL,
    proposed_level       VARCHAR(30)   NULL,
    proposed_price       NUMERIC(10,2) NOT NULL CHECK (proposed_price >= 0),
    change_summary       TEXT          NULL,
    status               VARCHAR(20)   NOT NULL DEFAULT 'PENDING_REVIEW'
                         CHECK (status IN ('PENDING_REVIEW', 'APPROVED', 'REJECTED', 'SUPERSEDED')),
    submitted_at         TIMESTAMP     NOT NULL DEFAULT now(),
    reviewed_by          BIGINT        NULL REFERENCES users (user_id) ON DELETE SET NULL,
    reviewed_at          TIMESTAMP     NULL,
    review_notes         TEXT          NULL
);

CREATE INDEX IF NOT EXISTS idx_courses_public_catalog ON courses (approval_status, is_active, deleted_at, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_course_revisions_course_status ON course_revisions (course_id, status, submitted_at DESC);
CREATE INDEX IF NOT EXISTS idx_course_revisions_status ON course_revisions (status, submitted_at DESC);

-- 7. Phase 4 Verified Payments, Invoice Snapshots & Financial Ledgers
--    (matches database/migrations/V4__phase4_payments_and_ledgers.sql)
CREATE SEQUENCE IF NOT EXISTS invoice_number_seq START WITH 1 INCREMENT BY 1;
SELECT setval(
    'invoice_number_seq',
    GREATEST((SELECT COALESCE(MAX(invoice_id), 0) FROM invoices), 1),
    (SELECT COUNT(*) > 0 FROM invoices)
);

ALTER TABLE invoices
    ADD COLUMN IF NOT EXISTS currency        VARCHAR(10)   NOT NULL DEFAULT 'BDT',
    ADD COLUMN IF NOT EXISTS original_price  NUMERIC(10,2) NULL,
    ADD COLUMN IF NOT EXISTS promo_discount  NUMERIC(10,2) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS points_redeemed INT           NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS points_discount NUMERIC(10,2) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS course_title    VARCHAR(200)  NULL;

CREATE TABLE IF NOT EXISTS payment_attempts (
    attempt_id         BIGSERIAL     PRIMARY KEY,
    idempotency_key    VARCHAR(120)  NOT NULL UNIQUE,
    student_id         BIGINT        NOT NULL REFERENCES students (user_id) ON DELETE RESTRICT,
    gateway_provider   VARCHAR(40)   NOT NULL,
    intent_id          VARCHAR(120)  NULL,
    transaction_ref    VARCHAR(120)  NULL UNIQUE,
    currency           VARCHAR(10)   NOT NULL DEFAULT 'BDT',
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

CREATE UNIQUE INDEX IF NOT EXISTS uq_referrals_referred_id ON referrals (referred_id) WHERE referred_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_affiliate_clicks_enrollment ON affiliate_clicks (enrollment_id) WHERE enrollment_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_payment_attempts_student ON payment_attempts (student_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_reward_tx_student ON reward_point_transactions (student_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_affiliate_commissions_aff ON affiliate_commissions (affiliate_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_refunds_payment ON refunds (payment_id);

COMMIT;
