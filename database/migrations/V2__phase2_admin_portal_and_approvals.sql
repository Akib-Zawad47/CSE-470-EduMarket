-- EduMarket Phase 2 Migration: Admin Portal, User/Course Approval Metadata & Audit Logs (V2)
-- Safe, idempotent, non-destructive migration for existing PostgreSQL / Supabase databases.
-- Preserves all existing users, courses, enrollments, invoices, payments, and relationships.
--
-- Prerequisites:
--   1. Back up the database before applying: pg_dump -Fc edumarket > edumarket_pre_v2.dump
--   2. Ensure V1__phase1_auth_security_foundation.sql has been applied first.
--
-- Run: psql -d edumarket -f database/migrations/V2__phase2_admin_portal_and_approvals.sql

BEGIN;

-- ---------------------------------------------------------------------------
-- 1. User approval and account management metadata on users
-- ---------------------------------------------------------------------------
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS approved_by       BIGINT    NULL REFERENCES users (user_id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS approved_at       TIMESTAMP NULL,
    ADD COLUMN IF NOT EXISTS rejection_reason  TEXT      NULL,
    ADD COLUMN IF NOT EXISTS status_reason     TEXT      NULL,
    ADD COLUMN IF NOT EXISTS status_updated_by BIGINT    NULL REFERENCES users (user_id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS status_updated_at TIMESTAMP NULL;

-- ---------------------------------------------------------------------------
-- 2. Course approval metadata on courses
--    Existing courses default to 'APPROVED' so active marketplace/enrollment
--    records remain compatible until Phase 3 adds instructor draft/submission flow.
-- ---------------------------------------------------------------------------
ALTER TABLE courses
    ADD COLUMN IF NOT EXISTS approval_status  VARCHAR(20) NOT NULL DEFAULT 'APPROVED',
    ADD COLUMN IF NOT EXISTS approved_by      BIGINT      NULL REFERENCES users (user_id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS approved_at      TIMESTAMP   NULL,
    ADD COLUMN IF NOT EXISTS rejection_reason TEXT        NULL,
    ADD COLUMN IF NOT EXISTS updated_at       TIMESTAMP   NOT NULL DEFAULT now();

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_courses_approval_status'
    ) THEN
        ALTER TABLE courses
            ADD CONSTRAINT chk_courses_approval_status
            CHECK (approval_status IN ('PENDING', 'APPROVED', 'REJECTED'));
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 3. Administrator audit logs table
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS admin_audit_logs (
    audit_id       BIGSERIAL   PRIMARY KEY,
    admin_user_id  BIGINT      NULL REFERENCES users (user_id) ON DELETE SET NULL,
    action         VARCHAR(60) NOT NULL,
    target_type    VARCHAR(30) NOT NULL,
    target_id      BIGINT      NULL,
    previous_state VARCHAR(120) NULL,
    new_state      VARCHAR(120) NULL,
    reason         TEXT        NULL,
    created_at     TIMESTAMP   NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------------------------
-- 4. Course review history table (supports Phase 2 Admin review & Phase 3 reapproval)
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS course_review_history (
    review_history_id BIGSERIAL   PRIMARY KEY,
    course_id         BIGINT      NOT NULL REFERENCES courses (course_id) ON DELETE RESTRICT,
    reviewer_user_id  BIGINT      NULL REFERENCES users (user_id) ON DELETE SET NULL,
    decision          VARCHAR(20) NOT NULL CHECK (decision IN ('SUBMITTED', 'APPROVED', 'REJECTED', 'RESUBMITTED')),
    notes             TEXT        NULL,
    created_at        TIMESTAMP   NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------------------------
-- 5. Indexes for Admin Portal queues, filtering, and audit lookups
-- ---------------------------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_users_role_approval_account
    ON users (role, approval_status, account_status);

CREATE INDEX IF NOT EXISTS idx_courses_approval_status
    ON courses (approval_status, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_admin_audit_logs_created
    ON admin_audit_logs (created_at DESC);

CREATE INDEX IF NOT EXISTS idx_admin_audit_logs_target
    ON admin_audit_logs (target_type, target_id);

CREATE INDEX IF NOT EXISTS idx_course_review_history_course
    ON course_review_history (course_id, created_at DESC);

COMMIT;
