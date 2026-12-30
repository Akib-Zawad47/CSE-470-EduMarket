-- EduMarket Phase 3 Migration: Course Lifecycle, Staged Revisions & Approval Enforcement (V3)
-- Safe, idempotent, non-destructive migration for existing PostgreSQL / Supabase databases.
-- Preserves all existing users, courses, enrollments, invoices, payments, and review history.
--
-- Prerequisites:
--   1. Back up PostgreSQL before applying: pg_dump -Fc edumarket > edumarket_pre_v3.dump
--   2. Ensure V1 and V2 migrations have been applied first.
--
-- Run: psql -d edumarket -f database/migrations/V3__phase3_course_lifecycle_and_reapproval.sql

BEGIN;

-- ---------------------------------------------------------------------------
-- 1. Add non-destructive lifecycle & staged-revision tracking columns on courses
-- ---------------------------------------------------------------------------
ALTER TABLE courses
    ADD COLUMN IF NOT EXISTS is_active               BOOLEAN     NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS submitted_at            TIMESTAMP   NULL,
    ADD COLUMN IF NOT EXISTS published_at            TIMESTAMP   NULL,
    ADD COLUMN IF NOT EXISTS deleted_at              TIMESTAMP   NULL,
    ADD COLUMN IF NOT EXISTS pending_revision_status VARCHAR(20) NULL;

-- Backfill published_at for already-approved courses without touching existing timestamps
UPDATE courses
SET published_at = COALESCE(approved_at, created_at)
WHERE approval_status = 'APPROVED'
  AND published_at IS NULL;

-- Expand courses.approval_status CHECK constraint to support DRAFT -> PENDING -> APPROVED / REJECTED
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

-- ---------------------------------------------------------------------------
-- 2. Harden course_review_history FK (ON DELETE RESTRICT, never destructive CASCADE)
--    and expand allowed decision labels for staged revision & archive events
-- ---------------------------------------------------------------------------
DO $$
DECLARE
    fk_name TEXT;
    chk_name TEXT;
BEGIN
    SELECT conname INTO fk_name
    FROM pg_constraint
    WHERE conrelid = 'course_review_history'::regclass
      AND contype = 'f'
      AND confrelid = 'courses'::regclass
    LIMIT 1;

    IF fk_name IS NOT NULL THEN
        EXECUTE format('ALTER TABLE course_review_history DROP CONSTRAINT %I', fk_name);
    END IF;

    ALTER TABLE course_review_history
        ADD CONSTRAINT fk_course_review_history_course
        FOREIGN KEY (course_id) REFERENCES courses (course_id) ON DELETE RESTRICT;

    SELECT conname INTO chk_name
    FROM pg_constraint
    WHERE conrelid = 'course_review_history'::regclass
      AND contype = 'c'
    LIMIT 1;

    IF chk_name IS NOT NULL THEN
        EXECUTE format('ALTER TABLE course_review_history DROP CONSTRAINT %I', chk_name);
    END IF;

    ALTER TABLE course_review_history
        ALTER COLUMN decision TYPE VARCHAR(30);

    ALTER TABLE course_review_history
        ADD CONSTRAINT chk_course_review_history_decision
        CHECK (decision IN (
            'SUBMITTED', 'APPROVED', 'REJECTED', 'RESUBMITTED',
            'REVISION_SUBMITTED', 'REVISION_APPROVED', 'REVISION_REJECTED',
            'ARCHIVED', 'RESTORED'
        ));
END $$;

-- ---------------------------------------------------------------------------
-- 3. Create staged course_revisions table (safe ON DELETE RESTRICT FKs)
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS course_revisions (
    revision_id          BIGSERIAL      PRIMARY KEY,
    course_id            BIGINT         NOT NULL REFERENCES courses (course_id) ON DELETE RESTRICT,
    instructor_id        BIGINT         NOT NULL REFERENCES instructors (user_id) ON DELETE RESTRICT,
    proposed_title       VARCHAR(200)   NOT NULL,
    proposed_description TEXT           NULL,
    proposed_level       VARCHAR(30)    NULL,
    proposed_price       NUMERIC(10,2)  NOT NULL CHECK (proposed_price >= 0),
    change_summary       TEXT           NULL,
    status               VARCHAR(20)    NOT NULL DEFAULT 'PENDING_REVIEW'
                         CHECK (status IN ('PENDING_REVIEW', 'APPROVED', 'REJECTED', 'SUPERSEDED')),
    submitted_at         TIMESTAMP      NOT NULL DEFAULT now(),
    reviewed_by          BIGINT         NULL REFERENCES users (user_id) ON DELETE SET NULL,
    reviewed_at          TIMESTAMP      NULL,
    review_notes         TEXT           NULL
);

-- ---------------------------------------------------------------------------
-- 4. Indexes for public marketplace catalog & staged revision queues
-- ---------------------------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_courses_public_catalog
    ON courses (approval_status, is_active, deleted_at, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_course_revisions_course_status
    ON course_revisions (course_id, status, submitted_at DESC);

CREATE INDEX IF NOT EXISTS idx_course_revisions_status
    ON course_revisions (status, submitted_at DESC);

COMMIT;
