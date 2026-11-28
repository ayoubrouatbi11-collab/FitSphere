-- ==============================================================================
-- FitSphere — Database Schema Definition
-- Database: MySQL 8.0+ (Engine: InnoDB, Charset: utf8mb4)
-- Tables: users, trainers, membership_plans, subscriptions, gym_classes, bookings, payments
-- Reference: docs/DATABASE_SCHEMA.md  (Owner: Developer 3)
--
-- The script is idempotent (CREATE TABLE IF NOT EXISTS): running it again does
-- not change existing tables or data.
--
-- Run it against the database named in DB_URL, for example:
--   mysql -u your_mysql_username -p fitsphere < database/schema.sql
--
-- Hosted deployments can let the backend run it at startup instead
-- (DB_AUTO_INIT=true, see docs/DEPLOYMENT.md).
--
-- The trailing "AUTO_ID_CACHE" comment on each table is read only by TiDB Cloud
-- (the free MySQL-compatible host), where it keeps ids sequential. MySQL treats
-- it as an ordinary comment.
-- ==============================================================================

-- ------------------------------------------------------------------------------
-- 1. users — administrator and member accounts
-- ------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS users (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    full_name       VARCHAR(100)  NOT NULL,
    email           VARCHAR(150)  NOT NULL,
    password        VARCHAR(255)  NOT NULL,
    phone           VARCHAR(20)   NULL,
    role            ENUM('ADMIN', 'MEMBER') NOT NULL,
    account_status  ENUM('ACTIVE', 'INACTIVE') NOT NULL DEFAULT 'ACTIVE',
    created_at      TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uq_users_email (email),
    KEY idx_users_role (role)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci /*T![auto_id_cache] AUTO_ID_CACHE=1 */;

-- ------------------------------------------------------------------------------
-- 2. trainers
-- ------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS trainers (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    full_name       VARCHAR(100)  NOT NULL,
    specialization  VARCHAR(100)  NOT NULL,
    phone           VARCHAR(20)   NULL,
    email           VARCHAR(150)  NULL,
    is_active       BOOLEAN       NOT NULL DEFAULT TRUE,
    PRIMARY KEY (id),
    UNIQUE KEY uq_trainers_email (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci /*T![auto_id_cache] AUTO_ID_CACHE=1 */;

-- ------------------------------------------------------------------------------
-- 3. membership_plans
-- ------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS membership_plans (
    id               BIGINT         NOT NULL AUTO_INCREMENT,
    name             VARCHAR(100)   NOT NULL,
    duration_months  INT            NOT NULL,
    price            DECIMAL(10,2)  NOT NULL,
    description      TEXT           NULL,
    is_active        BOOLEAN        NOT NULL DEFAULT TRUE,
    PRIMARY KEY (id),
    UNIQUE KEY uq_plans_name (name),
    CONSTRAINT chk_plans_duration CHECK (duration_months > 0),
    CONSTRAINT chk_plans_price CHECK (price >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci /*T![auto_id_cache] AUTO_ID_CACHE=1 */;

-- ------------------------------------------------------------------------------
-- 4. subscriptions — a member can hold several over time (history preserved)
-- ------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS subscriptions (
    id          BIGINT     NOT NULL AUTO_INCREMENT,
    user_id     BIGINT     NOT NULL,
    plan_id     BIGINT     NOT NULL,
    start_date  DATE       NOT NULL,
    end_date    DATE       NOT NULL,
    status      ENUM('ACTIVE', 'EXPIRED', 'CANCELLED') NOT NULL DEFAULT 'ACTIVE',
    created_at  TIMESTAMP  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_subscriptions_user_id (user_id),
    KEY idx_subscriptions_plan_id (plan_id),
    KEY idx_subscriptions_status (status),
    CONSTRAINT fk_subscriptions_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_subscriptions_plan FOREIGN KEY (plan_id) REFERENCES membership_plans (id) ON DELETE RESTRICT,
    CONSTRAINT chk_subscriptions_dates CHECK (end_date >= start_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci /*T![auto_id_cache] AUTO_ID_CACHE=1 */;

-- ------------------------------------------------------------------------------
-- 5. gym_classes
-- ------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS gym_classes (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    name         VARCHAR(100)  NOT NULL,
    description  TEXT          NULL,
    trainer_id   BIGINT        NOT NULL,
    class_date   DATE          NOT NULL,
    start_time   TIME          NOT NULL,
    end_time     TIME          NOT NULL,
    capacity     INT           NOT NULL,
    status       ENUM('SCHEDULED', 'CANCELLED', 'COMPLETED') NOT NULL DEFAULT 'SCHEDULED',
    created_at   TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_gym_classes_trainer_id (trainer_id),
    KEY idx_gym_classes_class_date (class_date),
    CONSTRAINT fk_gym_classes_trainer FOREIGN KEY (trainer_id) REFERENCES trainers (id) ON DELETE RESTRICT,
    CONSTRAINT chk_gym_classes_capacity CHECK (capacity > 0),
    CONSTRAINT chk_gym_classes_times CHECK (end_time > start_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci /*T![auto_id_cache] AUTO_ID_CACHE=1 */;

-- ------------------------------------------------------------------------------
-- 6. bookings — deliberately NO unique key on (user_id, class_id): cancelled
--    bookings stay as history and a re-booking inserts a new row. The backend
--    prevents two active (BOOKED) rows per member and class inside a
--    transaction that locks the class row first (SELECT ... FOR UPDATE).
-- ------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS bookings (
    id            BIGINT     NOT NULL AUTO_INCREMENT,
    user_id       BIGINT     NOT NULL,
    class_id      BIGINT     NOT NULL,
    booking_date  TIMESTAMP  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    status        ENUM('BOOKED', 'CANCELLED') NOT NULL DEFAULT 'BOOKED',
    PRIMARY KEY (id),
    KEY idx_bookings_user_id (user_id),
    KEY idx_bookings_class_id (class_id),
    KEY idx_bookings_status (status),
    CONSTRAINT fk_bookings_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_bookings_class FOREIGN KEY (class_id) REFERENCES gym_classes (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci /*T![auto_id_cache] AUTO_ID_CACHE=1 */;

-- ------------------------------------------------------------------------------
-- 7. payments — manual, in-person payments. At most one per subscription.
-- ------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS payments (
    id               BIGINT         NOT NULL AUTO_INCREMENT,
    user_id          BIGINT         NOT NULL,
    subscription_id  BIGINT         NOT NULL,
    amount           DECIMAL(10,2)  NOT NULL,
    payment_date     DATE           NOT NULL,
    payment_status   ENUM('PAID', 'CANCELLED') NOT NULL DEFAULT 'PAID',
    created_at       TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uq_payments_subscription (subscription_id),
    KEY idx_payments_user_id (user_id),
    CONSTRAINT fk_payments_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_payments_subscription FOREIGN KEY (subscription_id) REFERENCES subscriptions (id) ON DELETE RESTRICT,
    CONSTRAINT chk_payments_amount CHECK (amount >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci /*T![auto_id_cache] AUTO_ID_CACHE=1 */;
