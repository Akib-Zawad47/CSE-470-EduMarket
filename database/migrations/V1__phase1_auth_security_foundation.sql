-- EduMarket Phase 1 Migration: Auth & Security Foundation (V1)
-- Safe, idempotent, non-destructive migration for existing PostgreSQL / Supabase databases.
-- Preserves all existing records, foreign keys, and relationships.
--
-- Run: psql -d edumarket -f database/migrations/V1__phase1_auth_security_foundation.sql

BEGIN;

-- 1. Add token invalidation, approval status, account status, and soft-delete columns to users.
--    Existing users default to APPROVED / ACTIVE / token_version = 0 so existing accounts remain
--    accessible until Phase 2 introduces the Admin Approval Queue workflow.
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS approval_status VARCHAR(20) NOT NULL DEFAULT 'APPROVED',
    ADD COLUMN IF NOT EXISTS account_status  VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN IF NOT EXISTS token_version   INT         NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS deleted_at      TIMESTAMP   NULL;

-- 2. Add non-destructive CHECK constraints idempotently.
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_approval_status'
    ) THEN
        ALTER TABLE users
            ADD CONSTRAINT chk_users_approval_status
            CHECK (approval_status IN ('PENDING', 'APPROVED', 'REJECTED'));
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_account_status'
    ) THEN
        ALTER TABLE users
            ADD CONSTRAINT chk_users_account_status
            CHECK (account_status IN ('ACTIVE', 'SUSPENDED', 'DEACTIVATED'));
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_token_version'
    ) THEN
        ALTER TABLE users
            ADD CONSTRAINT chk_users_token_version
            CHECK (token_version >= 0);
    END IF;
END $$;

-- 3. Synchronize suspended/pending affiliates into users status columns without deleting data.
UPDATE users u
SET account_status = 'SUSPENDED'
FROM affiliates a
WHERE a.user_id = u.user_id
  AND a.status = 'SUSPENDED'
  AND u.account_status = 'ACTIVE';

UPDATE users u
SET approval_status = 'PENDING'
FROM affiliates a
WHERE a.user_id = u.user_id
  AND a.status = 'PENDING'
  AND u.approval_status = 'APPROVED';

-- 4. Indexes for case-insensitive email lookup and status/revocation checks.
CREATE INDEX IF NOT EXISTS idx_users_lower_email
    ON users (LOWER(email));

CREATE INDEX IF NOT EXISTS idx_users_approval_account
    ON users (approval_status, account_status);

-- NOTE ON LEGACY NON-BCRYPT PASSWORD HASHES:
-- Phase 1 removes plaintext password comparison from authentication.
-- To inspect accounts with non-BCrypt password_hash values before running the one-time
-- BCrypt migration (APP_AUTH_MIGRATE_LEGACY_HASHES=true) or triggering password resets:
--   SELECT user_id, email, role
--   FROM users
--   WHERE password_hash !~ '^\$2[aby]\$[0-9]{2}\$';

COMMIT;
