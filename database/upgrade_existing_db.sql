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

COMMIT;
