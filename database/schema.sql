-- EduMarket: PostgreSQL schema
-- Derived from the EER diagram + UML class diagram.
-- Run:  createdb edumarket && psql -d edumarket -f schema.sql

BEGIN;

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- ---------------------------------------------------------------
-- 1. USERS (RBAC) : joined-table inheritance, disjoint specialization
-- ---------------------------------------------------------------
CREATE TABLE users (
    user_id         BIGSERIAL PRIMARY KEY,
    name            VARCHAR(120) NOT NULL,
    email           VARCHAR(255) NOT NULL UNIQUE,
    password_hash   VARCHAR(255) NOT NULL,
    phone           VARCHAR(30),
    role            VARCHAR(15)  NOT NULL
                    CHECK (role IN ('ADMIN','INSTRUCTOR','STUDENT','AFFILIATE')),
    approval_status VARCHAR(20)  NOT NULL DEFAULT 'APPROVED'
                    CHECK (approval_status IN ('PENDING','APPROVED','REJECTED')),
    account_status  VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE'
                    CHECK (account_status IN ('ACTIVE','SUSPENDED','DEACTIVATED')),
    token_version   INT          NOT NULL DEFAULT 0 CHECK (token_version >= 0),
    deleted_at      TIMESTAMP    NULL,
    approved_by     BIGINT       NULL REFERENCES users (user_id) ON DELETE SET NULL,
    approved_at     TIMESTAMP    NULL,
    rejection_reason TEXT        NULL,
    status_reason   TEXT         NULL,
    status_updated_by BIGINT     NULL REFERENCES users (user_id) ON DELETE SET NULL,
    status_updated_at TIMESTAMP  NULL,
    created_at      TIMESTAMP    NOT NULL DEFAULT now(),
    UNIQUE (user_id, role)               -- lets subtype tables enforce the role
);

CREATE TABLE students (
    user_id        BIGINT PRIMARY KEY,
    role           VARCHAR(15) NOT NULL DEFAULT 'STUDENT' CHECK (role = 'STUDENT'),
    major          VARCHAR(100),
    level          VARCHAR(30),
    reward_points  INT NOT NULL DEFAULT 0 CHECK (reward_points >= 0),
    FOREIGN KEY (user_id, role) REFERENCES users (user_id, role) ON DELETE CASCADE
);

CREATE TABLE instructors (
    user_id     BIGINT PRIMARY KEY,
    role        VARCHAR(15) NOT NULL DEFAULT 'INSTRUCTOR' CHECK (role = 'INSTRUCTOR'),
    bio         TEXT,
    avg_rating  NUMERIC(3,2) NOT NULL DEFAULT 0,
    FOREIGN KEY (user_id, role) REFERENCES users (user_id, role) ON DELETE CASCADE
);

CREATE TABLE admins (
    user_id  BIGINT PRIMARY KEY,
    role     VARCHAR(15) NOT NULL DEFAULT 'ADMIN' CHECK (role = 'ADMIN'),
    FOREIGN KEY (user_id, role) REFERENCES users (user_id, role) ON DELETE CASCADE
);

CREATE TABLE affiliates (
    user_id            BIGINT PRIMARY KEY,
    role               VARCHAR(15) NOT NULL DEFAULT 'AFFILIATE' CHECK (role = 'AFFILIATE'),
    referral_code      VARCHAR(40) NOT NULL UNIQUE,
    commission_rate    NUMERIC(5,2) NOT NULL CHECK (commission_rate BETWEEN 0 AND 100),
    status             VARCHAR(15) NOT NULL DEFAULT 'PENDING'
                       CHECK (status IN ('PENDING','APPROVED','SUSPENDED')),
    parent_affiliate_id BIGINT REFERENCES affiliates (user_id) ON DELETE SET NULL,  -- multi-tier
    FOREIGN KEY (user_id, role) REFERENCES users (user_id, role) ON DELETE CASCADE,
    CHECK (parent_affiliate_id IS NULL OR parent_affiliate_id <> user_id)
);

-- ---------------------------------------------------------------
-- 2. COURSES, ENROLLMENT, CHECKOUT
-- ---------------------------------------------------------------
CREATE TABLE courses (
    course_id               BIGSERIAL PRIMARY KEY,
    instructor_id           BIGINT NOT NULL REFERENCES instructors (user_id),
    title                   VARCHAR(200) NOT NULL,
    description             TEXT,
    level                   VARCHAR(30),
    price                   NUMERIC(10,2) NOT NULL CHECK (price >= 0),
    approval_status         VARCHAR(20) NOT NULL DEFAULT 'APPROVED'
                            CHECK (approval_status IN ('DRAFT','PENDING','APPROVED','REJECTED')),
    approved_by             BIGINT NULL REFERENCES users (user_id) ON DELETE SET NULL,
    approved_at             TIMESTAMP NULL,
    rejection_reason        TEXT NULL,
    is_active               BOOLEAN NOT NULL DEFAULT TRUE,
    submitted_at            TIMESTAMP NULL,
    published_at            TIMESTAMP NULL,
    deleted_at              TIMESTAMP NULL,
    pending_revision_status VARCHAR(20) NULL
                            CHECK (pending_revision_status IS NULL
                                   OR pending_revision_status IN ('PENDING_REVIEW','APPROVED','REJECTED')),
    updated_at              TIMESTAMP NOT NULL DEFAULT now(),
    created_at              TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE admin_audit_logs (
    audit_id       BIGSERIAL PRIMARY KEY,
    admin_user_id  BIGINT NULL REFERENCES users (user_id) ON DELETE SET NULL,
    action         VARCHAR(60) NOT NULL,
    target_type    VARCHAR(30) NOT NULL,
    target_id      BIGINT NULL,
    previous_state VARCHAR(120) NULL,
    new_state      VARCHAR(120) NULL,
    reason         TEXT NULL,
    created_at     TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE course_review_history (
    review_history_id BIGSERIAL PRIMARY KEY,
    course_id         BIGINT NOT NULL REFERENCES courses (course_id) ON DELETE RESTRICT,
    reviewer_user_id  BIGINT NULL REFERENCES users (user_id) ON DELETE SET NULL,
    decision          VARCHAR(30) NOT NULL CHECK (decision IN (
                          'SUBMITTED','APPROVED','REJECTED','RESUBMITTED',
                          'REVISION_SUBMITTED','REVISION_APPROVED','REVISION_REJECTED',
                          'ARCHIVED','RESTORED'
                      )),
    notes             TEXT NULL,
    created_at        TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE course_revisions (
    revision_id          BIGSERIAL PRIMARY KEY,
    course_id            BIGINT NOT NULL REFERENCES courses (course_id) ON DELETE RESTRICT,
    instructor_id        BIGINT NOT NULL REFERENCES instructors (user_id) ON DELETE RESTRICT,
    proposed_title       VARCHAR(200) NOT NULL,
    proposed_description TEXT NULL,
    proposed_level       VARCHAR(30) NULL,
    proposed_price       NUMERIC(10,2) NOT NULL CHECK (proposed_price >= 0),
    change_summary       TEXT NULL,
    status               VARCHAR(20) NOT NULL DEFAULT 'PENDING_REVIEW'
                         CHECK (status IN ('PENDING_REVIEW','APPROVED','REJECTED','SUPERSEDED')),
    submitted_at         TIMESTAMP NOT NULL DEFAULT now(),
    reviewed_by          BIGINT NULL REFERENCES users (user_id) ON DELETE SET NULL,
    reviewed_at          TIMESTAMP NULL,
    review_notes         TEXT NULL
);

CREATE TABLE promotions (
    promotion_id    BIGSERIAL PRIMARY KEY,
    course_id       BIGINT NOT NULL REFERENCES courses (course_id) ON DELETE CASCADE,
    coupon_code     VARCHAR(40) NOT NULL UNIQUE,
    type            VARCHAR(20) NOT NULL
                    CHECK (type IN ('EARLY_BIRD','COUPON','BUNDLE','TIME_LIMITED')),
    discount_value  NUMERIC(10,2) NOT NULL CHECK (discount_value > 0),
    status          VARCHAR(15) NOT NULL DEFAULT 'ACTIVE'
                    CHECK (status IN ('ACTIVE','EXPIRED','DISABLED')),
    start_date      DATE NOT NULL,
    expiry_date     DATE NOT NULL,
    CHECK (expiry_date >= start_date)
);

CREATE TABLE enrollments (
    enrollment_id  BIGSERIAL PRIMARY KEY,
    student_id     BIGINT NOT NULL REFERENCES students (user_id),
    course_id      BIGINT NOT NULL REFERENCES courses (course_id),
    status         VARCHAR(15) NOT NULL DEFAULT 'PENDING'
                   CHECK (status IN ('PENDING','ACTIVE','CANCELLED','COMPLETED')),
    enrolled_date  DATE NOT NULL DEFAULT CURRENT_DATE,
    UNIQUE (student_id, course_id)          -- the M:N "Enrolls in"
);

CREATE TABLE payments (
    payment_id        BIGSERIAL PRIMARY KEY,
    enrollment_id     BIGINT NOT NULL REFERENCES enrollments (enrollment_id) ON DELETE CASCADE,
    promotion_id      BIGINT REFERENCES promotions (promotion_id),
    amount            NUMERIC(10,2) NOT NULL CHECK (amount >= 0),
    payment_method    VARCHAR(30) NOT NULL,
    payment_status    VARCHAR(15) NOT NULL DEFAULT 'PENDING'
                      CHECK (payment_status IN ('PENDING','PAID','FAILED','REFUNDED')),
    transaction_date  TIMESTAMP NOT NULL DEFAULT now()
);

CREATE SEQUENCE invoice_number_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE invoices (
    invoice_id      BIGSERIAL PRIMARY KEY,
    payment_id      BIGINT NOT NULL UNIQUE REFERENCES payments (payment_id) ON DELETE RESTRICT,
    invoice_number  VARCHAR(40) NOT NULL UNIQUE,
    total_amount    NUMERIC(10,2) NOT NULL CHECK (total_amount >= 0),
    currency        VARCHAR(10) NOT NULL DEFAULT 'BDT',
    original_price  NUMERIC(10,2) NULL,
    promo_discount  NUMERIC(10,2) NOT NULL DEFAULT 0,
    points_redeemed INT NOT NULL DEFAULT 0,
    points_discount NUMERIC(10,2) NOT NULL DEFAULT 0,
    course_title    VARCHAR(200) NULL,
    issue_date      DATE NOT NULL DEFAULT CURRENT_DATE
);

CREATE TABLE payment_attempts (
    attempt_id         BIGSERIAL PRIMARY KEY,
    idempotency_key    VARCHAR(120) NOT NULL UNIQUE,
    student_id         BIGINT NOT NULL REFERENCES students (user_id) ON DELETE RESTRICT,
    gateway_provider   VARCHAR(40) NOT NULL,
    intent_id          VARCHAR(120) NULL,
    transaction_ref    VARCHAR(120) NULL UNIQUE,
    currency           VARCHAR(10) NOT NULL DEFAULT 'BDT',
    expected_amount    NUMERIC(10,2) NOT NULL CHECK (expected_amount >= 0),
    payment_method     VARCHAR(30) NOT NULL,
    status             VARCHAR(25) NOT NULL DEFAULT 'PENDING'
                       CHECK (status IN ('PENDING','PAID','FAILED','CANCELLED','REFUNDED')),
    cart_snapshot_json TEXT NOT NULL,
    gateway_page_url   VARCHAR(500) NULL,
    validation_id      VARCHAR(120) NULL,
    failure_reason     TEXT NULL,
    created_at         TIMESTAMP NOT NULL DEFAULT now(),
    updated_at         TIMESTAMP NOT NULL DEFAULT now(),
    completed_at       TIMESTAMP NULL
);

CREATE TABLE reward_point_transactions (
    tx_id          BIGSERIAL PRIMARY KEY,
    student_id     BIGINT NOT NULL REFERENCES students (user_id) ON DELETE RESTRICT,
    delta_points   INT NOT NULL CHECK (delta_points <> 0),
    balance_after  INT NOT NULL CHECK (balance_after >= 0),
    tx_type        VARCHAR(30) NOT NULL
                   CHECK (tx_type IN ('CHECKOUT_REDEEM','MANUAL_REDEEM','REFERRAL_BONUS','REFUND_RESTORE','ADMIN_ADJUST')),
    reference_type VARCHAR(30) NULL,
    reference_id   BIGINT NULL,
    notes          TEXT NULL,
    created_at     TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE affiliate_commissions (
    commission_id     BIGSERIAL PRIMARY KEY,
    affiliate_id      BIGINT NOT NULL REFERENCES affiliates (user_id) ON DELETE RESTRICT,
    payment_id        BIGINT NOT NULL REFERENCES payments (payment_id) ON DELETE RESTRICT,
    enrollment_id     BIGINT NOT NULL REFERENCES enrollments (enrollment_id) ON DELETE RESTRICT,
    tier              SMALLINT NOT NULL CHECK (tier IN (1, 2)),
    commission_rate   NUMERIC(5,2) NOT NULL CHECK (commission_rate BETWEEN 0 AND 100),
    gross_amount      NUMERIC(10,2) NOT NULL CHECK (gross_amount >= 0),
    commission_amount NUMERIC(10,2) NOT NULL CHECK (commission_amount >= 0),
    status            VARCHAR(20) NOT NULL DEFAULT 'EARNED'
                      CHECK (status IN ('EARNED','PAID_OUT','REVERSED')),
    created_at        TIMESTAMP NOT NULL DEFAULT now(),
    UNIQUE (affiliate_id, payment_id, tier)
);

CREATE TABLE refunds (
    refund_id    BIGSERIAL PRIMARY KEY,
    payment_id   BIGINT NOT NULL REFERENCES payments (payment_id) ON DELETE RESTRICT,
    amount       NUMERIC(10,2) NOT NULL CHECK (amount >= 0),
    reason       TEXT NULL,
    status       VARCHAR(20) NOT NULL DEFAULT 'REQUESTED'
                 CHECK (status IN ('REQUESTED','PROCESSED','REJECTED')),
    processed_by BIGINT NULL REFERENCES users (user_id) ON DELETE SET NULL,
    created_at   TIMESTAMP NOT NULL DEFAULT now(),
    processed_at TIMESTAMP NULL
);

CREATE TABLE reviews (
    review_id    BIGSERIAL PRIMARY KEY,
    student_id   BIGINT NOT NULL REFERENCES students (user_id) ON DELETE CASCADE,
    course_id    BIGINT NOT NULL REFERENCES courses (course_id) ON DELETE CASCADE,
    rating       SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment      TEXT,
    review_date  DATE NOT NULL DEFAULT CURRENT_DATE,
    UNIQUE (student_id, course_id)
);

-- ---------------------------------------------------------------
-- 3. LANDING PAGES, LEADS, FUNNEL
-- ---------------------------------------------------------------
CREATE TABLE landing_pages (
    page_id        BIGSERIAL PRIMARY KEY,
    instructor_id  BIGINT NOT NULL REFERENCES instructors (user_id),
    course_id      BIGINT NOT NULL REFERENCES courses (course_id) ON DELETE CASCADE,
    title          VARCHAR(200) NOT NULL,
    slug           VARCHAR(200) NOT NULL UNIQUE,
    content        JSONB NOT NULL DEFAULT '[]',     -- ordered list of UI blocks
    created_at     TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE leads (
    lead_id    BIGSERIAL PRIMARY KEY,
    page_id    BIGINT REFERENCES landing_pages (page_id) ON DELETE SET NULL,
    name       VARCHAR(120) NOT NULL,
    email      VARCHAR(255) NOT NULL,
    phone      VARCHAR(30),
    stage      VARCHAR(20) NOT NULL DEFAULT 'LEAD'
               CHECK (stage IN ('LEAD','ATTENDED_DEMO','ENROLLED','LOST')),
    score      INT NOT NULL DEFAULT 0,              -- derived; refreshed by lead-scoring job
    created_at TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE funnel_events (
    event_id    BIGSERIAL PRIMARY KEY,
    user_id     BIGINT REFERENCES users (user_id) ON DELETE SET NULL,
    course_id   BIGINT NOT NULL REFERENCES courses (course_id) ON DELETE CASCADE,
    event_type  VARCHAR(30) NOT NULL
                CHECK (event_type IN ('PAGE_VIEW','SEARCH','INQUIRY','WEBINAR','ADD_TO_CART','CHECKOUT_START','PURCHASE','ABANDON')),
    event_time  TIMESTAMP NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------------
-- 4. REFERRAL + AFFILIATE
-- ---------------------------------------------------------------
CREATE TABLE referrals (
    referral_id    BIGSERIAL PRIMARY KEY,
    referrer_id    BIGINT NOT NULL REFERENCES students (user_id) ON DELETE CASCADE,
    referred_id    BIGINT REFERENCES students (user_id) ON DELETE SET NULL,
    referral_code  VARCHAR(40) NOT NULL UNIQUE,
    status         VARCHAR(15) NOT NULL DEFAULT 'PENDING'
                   CHECK (status IN ('PENDING','SUCCESSFUL','EXPIRED')),
    reward_amount  NUMERIC(10,2) NOT NULL DEFAULT 0,
    referral_date  DATE NOT NULL DEFAULT CURRENT_DATE,
    CHECK (referred_id IS NULL OR referred_id <> referrer_id)
);

CREATE TABLE affiliate_clicks (
    click_id       BIGSERIAL PRIMARY KEY,
    affiliate_id   BIGINT NOT NULL REFERENCES affiliates (user_id) ON DELETE CASCADE,
    course_id      BIGINT NOT NULL REFERENCES courses (course_id) ON DELETE CASCADE,
    enrollment_id  BIGINT REFERENCES enrollments (enrollment_id) ON DELETE SET NULL,  -- attribution
    source         VARCHAR(50),
    clicked_at     TIMESTAMP NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------------
-- 5. CAMPAIGNS, AUTO-POSTER, AD TRACKING, AUDIT
-- ---------------------------------------------------------------
CREATE TABLE campaigns (
    campaign_id    BIGSERIAL PRIMARY KEY,
    admin_id       BIGINT NOT NULL REFERENCES admins (user_id),
    campaign_name  VARCHAR(150) NOT NULL,
    objective      TEXT,
    budget         NUMERIC(12,2) NOT NULL DEFAULT 0 CHECK (budget >= 0),
    start_date     DATE NOT NULL,
    end_date       DATE NOT NULL,
    CHECK (end_date >= start_date)
);

CREATE TABLE social_posts (
    post_id         BIGSERIAL PRIMARY KEY,
    campaign_id     BIGINT REFERENCES campaigns (campaign_id) ON DELETE SET NULL,
    course_title    VARCHAR(200),
    platform        VARCHAR(30) NOT NULL,
    content         TEXT NOT NULL,
    hashtags        VARCHAR(255),
    scheduled_time  TIMESTAMP,
    status          VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED',
    published_time  TIMESTAMP
);

-- Multivalued attribute "Content" from the EER (text / image / link ...)
CREATE TABLE social_post_contents (
    content_id    BIGSERIAL PRIMARY KEY,
    post_id       BIGINT NOT NULL REFERENCES social_posts (post_id) ON DELETE CASCADE,
    content_type  VARCHAR(15) NOT NULL DEFAULT 'TEXT' CHECK (content_type IN ('TEXT','IMAGE','LINK')),
    content       TEXT NOT NULL
);

CREATE TABLE ad_metrics (
    metric_id    BIGSERIAL PRIMARY KEY,
    campaign_id  BIGINT NOT NULL REFERENCES campaigns (campaign_id) ON DELETE CASCADE,
    impressions  INT NOT NULL DEFAULT 0,
    clicks       INT NOT NULL DEFAULT 0,
    conversions  INT NOT NULL DEFAULT 0,
    ad_spend     NUMERIC(12,2) NOT NULL DEFAULT 0,
    revenue      NUMERIC(12,2) NOT NULL DEFAULT 0,
    recorded_at  TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE campaign_audit_logs (
    audit_id     BIGSERIAL PRIMARY KEY,
    campaign_id  BIGINT NOT NULL REFERENCES campaigns (campaign_id) ON DELETE CASCADE,
    user_id      BIGINT REFERENCES users (user_id) ON DELETE SET NULL,
    action       VARCHAR(60) NOT NULL,
    description  TEXT,
    action_date  TIMESTAMP NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------------
-- 6. SEGMENTATION + NOTIFICATIONS
-- ---------------------------------------------------------------
CREATE TABLE segments (
    segment_id  BIGSERIAL PRIMARY KEY,
    admin_id    BIGINT NOT NULL REFERENCES admins (user_id),
    name        VARCHAR(120) NOT NULL,
    criteria    JSONB NOT NULL DEFAULT '{}',    -- interests, budget, location, engagement
    created_at  TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE segment_members (
    segment_id  BIGINT NOT NULL REFERENCES segments (segment_id) ON DELETE CASCADE,
    student_id  BIGINT NOT NULL REFERENCES students (user_id) ON DELETE CASCADE,
    joined_at   TIMESTAMP NOT NULL DEFAULT now(),
    PRIMARY KEY (segment_id, student_id)
);

CREATE TABLE notifications (
    notification_id  BIGSERIAL PRIMARY KEY,
    user_id          BIGINT NOT NULL REFERENCES users (user_id) ON DELETE CASCADE,
    segment_id       BIGINT REFERENCES segments (segment_id) ON DELETE SET NULL,
    title            VARCHAR(200) NOT NULL,
    message          TEXT NOT NULL,
    is_read          BOOLEAN NOT NULL DEFAULT FALSE,
    created_at       TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE notification_broadcasts (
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

CREATE UNIQUE INDEX uq_notification_broadcasts_source
    ON notification_broadcasts (source_type, source_id)
    WHERE source_type IS NOT NULL AND source_id IS NOT NULL;

CREATE TABLE wishlists (
    wishlist_id  BIGSERIAL PRIMARY KEY,
    student_id   BIGINT NOT NULL REFERENCES students (user_id) ON DELETE CASCADE,
    course_id    BIGINT NOT NULL REFERENCES courses (course_id) ON DELETE CASCADE,
    added_at     TIMESTAMP NOT NULL DEFAULT now(),
    UNIQUE (student_id, course_id)
);

-- ---------------------------------------------------------------
-- 7. DIRECT MESSAGING + COURSE ADVISOR CHATBOT
-- ---------------------------------------------------------------
CREATE TABLE message_threads (
    thread_id     BIGSERIAL PRIMARY KEY,
    started_by    BIGINT NOT NULL REFERENCES users (user_id) ON DELETE CASCADE,
    recipient_id  BIGINT NOT NULL REFERENCES users (user_id) ON DELETE CASCADE,
    created_at    TIMESTAMP NOT NULL DEFAULT now(),
    CHECK (started_by <> recipient_id)
);

CREATE TABLE messages (
    message_id  BIGSERIAL PRIMARY KEY,
    thread_id   BIGINT NOT NULL REFERENCES message_threads (thread_id) ON DELETE CASCADE,
    sender_id   BIGINT NOT NULL REFERENCES users (user_id),
    content     TEXT NOT NULL,
    sent_at     TIMESTAMP NOT NULL DEFAULT now(),
    is_read     BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE chat_sessions (
    session_id  BIGSERIAL PRIMARY KEY,
    user_id     BIGINT NOT NULL REFERENCES users (user_id) ON DELETE CASCADE,
    title       VARCHAR(200),
    started_at  TIMESTAMP NOT NULL DEFAULT now(),
    ended_at    TIMESTAMP
);

CREATE TABLE chat_messages (
    message_id   BIGSERIAL PRIMARY KEY,
    session_id   BIGINT NOT NULL REFERENCES chat_sessions (session_id) ON DELETE CASCADE,
    sender_type  VARCHAR(10) NOT NULL CHECK (sender_type IN ('USER','BOT')),
    content      TEXT NOT NULL,
    sent_at      TIMESTAMP NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------------
-- 8. AI RECOMMENDATIONS + COMPETITOR BENCHMARKING
-- ---------------------------------------------------------------
CREATE TABLE recommendations (
    recommendation_id  BIGSERIAL PRIMARY KEY,
    student_id         BIGINT NOT NULL REFERENCES students (user_id) ON DELETE CASCADE,
    course_id          BIGINT NOT NULL REFERENCES courses (course_id) ON DELETE CASCADE,
    score              REAL NOT NULL,
    generated_at       TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE competitor_prices (
    record_id         BIGSERIAL PRIMARY KEY,
    course_id         BIGINT NOT NULL REFERENCES courses (course_id) ON DELETE CASCADE,
    competitor_name   VARCHAR(120) NOT NULL,
    competitor_price  NUMERIC(10,2) NOT NULL CHECK (competitor_price >= 0),
    competition_url   VARCHAR(500),
    recorded_at       TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE interest_categories (
    interest_id    BIGSERIAL PRIMARY KEY,
    interest_name  VARCHAR(100) NOT NULL UNIQUE,
    description    TEXT,
    is_active      BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE student_interests (
    student_id   BIGINT NOT NULL REFERENCES students (user_id) ON DELETE CASCADE,
    interest_id  BIGINT NOT NULL REFERENCES interest_categories (interest_id) ON DELETE CASCADE,
    selected_at  TIMESTAMP NOT NULL DEFAULT now(),
    PRIMARY KEY (student_id, interest_id)
);

-- ---------------------------------------------------------------
-- INDEXES (foreign keys, uniqueness + reporting queries)
-- ---------------------------------------------------------------
CREATE INDEX idx_users_lower_email             ON users (LOWER(email));
CREATE INDEX idx_users_approval_account        ON users (approval_status, account_status);
CREATE INDEX idx_users_role_approval_account   ON users (role, approval_status, account_status);
CREATE INDEX idx_courses_instructor            ON courses (instructor_id);
CREATE INDEX idx_courses_approval_status       ON courses (approval_status, created_at DESC);
CREATE INDEX idx_courses_public_catalog        ON courses (approval_status, is_active, deleted_at, created_at DESC);
CREATE INDEX idx_admin_audit_logs_created      ON admin_audit_logs (created_at DESC);
CREATE INDEX idx_admin_audit_logs_target       ON admin_audit_logs (target_type, target_id);
CREATE INDEX idx_course_review_history_course  ON course_review_history (course_id, created_at DESC);
CREATE INDEX idx_course_revisions_course_status ON course_revisions (course_id, status, submitted_at DESC);
CREATE INDEX idx_course_revisions_status       ON course_revisions (status, submitted_at DESC);
CREATE INDEX idx_promotions_course             ON promotions (course_id);
CREATE INDEX idx_enrollments_course            ON enrollments (course_id);
CREATE INDEX idx_payments_enrollment           ON payments (enrollment_id);
CREATE INDEX idx_reviews_course                ON reviews (course_id);
CREATE INDEX idx_wishlists_student             ON wishlists (student_id, added_at DESC);
CREATE INDEX idx_leads_stage                   ON leads (stage, score DESC);
CREATE INDEX idx_funnel_course_time            ON funnel_events (course_id, event_time);
CREATE INDEX idx_funnel_type                   ON funnel_events (event_type);
CREATE INDEX idx_clicks_affiliate              ON affiliate_clicks (affiliate_id, clicked_at);
CREATE INDEX idx_social_posts_status           ON social_posts (status, scheduled_time);
CREATE INDEX idx_ad_metrics_campaign           ON ad_metrics (campaign_id, recorded_at);
CREATE INDEX idx_audit_campaign                ON campaign_audit_logs (campaign_id, action_date);
CREATE INDEX idx_notifications_user            ON notifications (user_id, is_read);
CREATE INDEX idx_messages_thread               ON messages (thread_id, sent_at);
CREATE INDEX idx_chat_messages_session         ON chat_messages (session_id, sent_at);
CREATE INDEX idx_recommendations_student       ON recommendations (student_id, score DESC);
CREATE INDEX idx_competitor_course             ON competitor_prices (course_id, recorded_at);
CREATE UNIQUE INDEX uq_referrals_referred_id       ON referrals (referred_id) WHERE referred_id IS NOT NULL;
CREATE UNIQUE INDEX uq_affiliate_clicks_enrollment ON affiliate_clicks (enrollment_id) WHERE enrollment_id IS NOT NULL;
CREATE INDEX idx_payment_attempts_student      ON payment_attempts (student_id, created_at DESC);
CREATE INDEX idx_reward_tx_student             ON reward_point_transactions (student_id, created_at DESC);
CREATE INDEX idx_affiliate_commissions_aff     ON affiliate_commissions (affiliate_id, created_at DESC);
CREATE INDEX idx_refunds_payment               ON refunds (payment_id);

-- ---------------------------------------------------------------
-- REPORTING VIEWS (features 2, 17, 18, 19)
-- ---------------------------------------------------------------
CREATE VIEW v_campaign_performance AS
SELECT c.campaign_id, c.campaign_name, c.budget,
       COALESCE(SUM(m.ad_spend),0)   AS total_spend,
       COALESCE(SUM(m.revenue),0)    AS total_revenue,
       COALESCE(SUM(m.impressions),0) AS impressions,
       COALESCE(SUM(m.clicks),0)     AS clicks,
       COALESCE(SUM(m.conversions),0) AS conversions
FROM campaigns c LEFT JOIN ad_metrics m USING (campaign_id)
GROUP BY c.campaign_id;

CREATE VIEW v_course_funnel AS
SELECT course_id, event_type, COUNT(*) AS events
FROM funnel_events GROUP BY course_id, event_type;

CREATE VIEW v_trending_courses AS
SELECT course_id,
       COUNT(*) FILTER (WHERE event_type = 'SEARCH'   AND event_time > now() - interval '7 days') AS searches_7d,
       COUNT(*) FILTER (WHERE event_type = 'PURCHASE' AND event_time > now() - interval '7 days') AS purchases_7d
FROM funnel_events GROUP BY course_id;

COMMIT;