-- ==============================================================================
-- FitSphere — Initial Seed Data
-- Database: MySQL 8.0+
-- Provides baseline demo data: admin account, members, trainers, plans, classes,
-- subscriptions with their payments, and a few bookings.
-- Reference: docs/DATABASE_SCHEMA.md  (Owner: Developer 3)
--
-- Run ONCE, on an empty database, after schema.sql:
--   mysql -u your_mysql_username -p fitsphere < database/seed.sql
--
-- Demo accounts (passwords are stored as BCrypt hashes, cost 10):
--   Administrator  admin@fitsphere.com    Admin123!
--   Member         amira@fitsphere.com    Member123!   active subscription
--   Member         youssef@fitsphere.com  Member123!   active subscription
--   Member         salma@fitsphere.com    Member123!   expired subscription
--   Member         karim@fitsphere.com    Member123!   deactivated account
--
-- Class and subscription dates are relative to the day the script runs, so the
-- schedule always contains upcoming sessions.
-- ==============================================================================

START TRANSACTION;

-- ------------------------------------------------------------------------------
-- Users
-- ------------------------------------------------------------------------------
INSERT INTO users (full_name, email, password, phone, role, account_status) VALUES
    ('Gym Administrator', 'admin@fitsphere.com',   '$2a$10$XzgCDEsamv/TQCez1TVBDuEm6RtiELqv8GoU9EEYOxYmvLlYinZeO', '71000000', 'ADMIN',  'ACTIVE'),
    ('Amira Ben Salah',   'amira@fitsphere.com',   '$2a$10$.9N2HvYH9jpVwzDYKdPmZ.t4mRWFmbd3uD8u0nHxIeylBt9Ntyyxm', '22111222', 'MEMBER', 'ACTIVE'),
    ('Youssef Trabelsi',  'youssef@fitsphere.com', '$2a$10$.9N2HvYH9jpVwzDYKdPmZ.t4mRWFmbd3uD8u0nHxIeylBt9Ntyyxm', '55333444', 'MEMBER', 'ACTIVE'),
    ('Salma Gharbi',      'salma@fitsphere.com',   '$2a$10$.9N2HvYH9jpVwzDYKdPmZ.t4mRWFmbd3uD8u0nHxIeylBt9Ntyyxm', '98555666', 'MEMBER', 'ACTIVE'),
    ('Karim Jlassi',      'karim@fitsphere.com',   '$2a$10$.9N2HvYH9jpVwzDYKdPmZ.t4mRWFmbd3uD8u0nHxIeylBt9Ntyyxm', '20777888', 'MEMBER', 'INACTIVE');

-- ------------------------------------------------------------------------------
-- Trainers
-- ------------------------------------------------------------------------------
INSERT INTO trainers (full_name, specialization, phone, email, is_active) VALUES
    ('Mehdi Khelifi', 'Strength & Conditioning', '24100100', 'mehdi@fitsphere.com',   TRUE),
    ('Ines Bouazizi', 'Yoga & Mobility',         '24100101', 'ines@fitsphere.com',    TRUE),
    ('Oussama Riahi', 'HIIT & Cardio',           '24100102', 'oussama@fitsphere.com', TRUE),
    ('Nour Chaabane', 'Pilates & Core',          '24100103', 'nour@fitsphere.com',    TRUE),
    ('Bilel Hamdi',   'Boxing Fundamentals',     '24100104', 'bilel@fitsphere.com',   FALSE);

-- ------------------------------------------------------------------------------
-- Membership plans (prices in TND)
-- ------------------------------------------------------------------------------
INSERT INTO membership_plans (name, duration_months, price, description, is_active) VALUES
    ('Monthly',     1,  80.00, 'Full access to the gym floor and all scheduled classes for one month.', TRUE),
    ('Quarterly',   3, 210.00, 'Three months of full access. Includes one fitness assessment with a trainer.', TRUE),
    ('Semester',    6, 390.00, 'Six months of full access, aligned with the academic semester.', TRUE),
    ('Summer Pass', 2, 140.00, 'Two-month pass offered during the summer break.', FALSE);

-- ------------------------------------------------------------------------------
-- Subscriptions (end_date = start_date + duration - 1 day, inclusive range)
-- ------------------------------------------------------------------------------
-- Amira: Quarterly, started 20 days ago (currently valid)
INSERT INTO subscriptions (user_id, plan_id, start_date, end_date, status)
SELECT u.id, p.id,
       DATE_SUB(CURRENT_DATE, INTERVAL 20 DAY),
       DATE_SUB(DATE_ADD(DATE_SUB(CURRENT_DATE, INTERVAL 20 DAY), INTERVAL 3 MONTH), INTERVAL 1 DAY),
       'ACTIVE'
FROM users u JOIN membership_plans p ON p.name = 'Quarterly'
WHERE u.email = 'amira@fitsphere.com';

-- Youssef: Monthly, started 5 days ago (currently valid)
INSERT INTO subscriptions (user_id, plan_id, start_date, end_date, status)
SELECT u.id, p.id,
       DATE_SUB(CURRENT_DATE, INTERVAL 5 DAY),
       DATE_SUB(DATE_ADD(DATE_SUB(CURRENT_DATE, INTERVAL 5 DAY), INTERVAL 1 MONTH), INTERVAL 1 DAY),
       'ACTIVE'
FROM users u JOIN membership_plans p ON p.name = 'Monthly'
WHERE u.email = 'youssef@fitsphere.com';

-- Salma: Monthly that started 40 days ago. Stored status stays ACTIVE, but the
-- end date has passed, so the backend treats it as expired (dynamic validity).
INSERT INTO subscriptions (user_id, plan_id, start_date, end_date, status)
SELECT u.id, p.id,
       DATE_SUB(CURRENT_DATE, INTERVAL 40 DAY),
       DATE_SUB(DATE_ADD(DATE_SUB(CURRENT_DATE, INTERVAL 40 DAY), INTERVAL 1 MONTH), INTERVAL 1 DAY),
       'ACTIVE'
FROM users u JOIN membership_plans p ON p.name = 'Monthly'
WHERE u.email = 'salma@fitsphere.com';

-- Karim: Semester started 120 days ago, cancelled by the administrator
INSERT INTO subscriptions (user_id, plan_id, start_date, end_date, status)
SELECT u.id, p.id,
       DATE_SUB(CURRENT_DATE, INTERVAL 120 DAY),
       DATE_SUB(DATE_ADD(DATE_SUB(CURRENT_DATE, INTERVAL 120 DAY), INTERVAL 6 MONTH), INTERVAL 1 DAY),
       'CANCELLED'
FROM users u JOIN membership_plans p ON p.name = 'Semester'
WHERE u.email = 'karim@fitsphere.com';

-- ------------------------------------------------------------------------------
-- Payments: exactly one per subscription, paid on the subscription start date
-- ------------------------------------------------------------------------------
INSERT INTO payments (user_id, subscription_id, amount, payment_date, payment_status)
SELECT s.user_id, s.id, p.price, s.start_date, 'PAID'
FROM subscriptions s JOIN membership_plans p ON p.id = s.plan_id;

-- ------------------------------------------------------------------------------
-- Gym classes (dates relative to today)
-- ------------------------------------------------------------------------------
INSERT INTO gym_classes (name, description, trainer_id, class_date, start_time, end_time, capacity, status)
SELECT 'Morning HIIT', 'High-intensity intervals to start the day. All levels welcome.', t.id,
       DATE_ADD(CURRENT_DATE, INTERVAL 1 DAY), '07:30:00', '08:30:00', 20, 'SCHEDULED'
FROM trainers t WHERE t.email = 'oussama@fitsphere.com';

INSERT INTO gym_classes (name, description, trainer_id, class_date, start_time, end_time, capacity, status)
SELECT 'Sunrise Yoga', 'Slow flow and breathing to loosen up before lectures.', t.id,
       DATE_ADD(CURRENT_DATE, INTERVAL 1 DAY), '08:45:00', '09:45:00', 18, 'SCHEDULED'
FROM trainers t WHERE t.email = 'ines@fitsphere.com';

INSERT INTO gym_classes (name, description, trainer_id, class_date, start_time, end_time, capacity, status)
SELECT 'Strength Basics', 'Barbell fundamentals: squat, hinge, press. Technique first.', t.id,
       DATE_ADD(CURRENT_DATE, INTERVAL 2 DAY), '17:00:00', '18:00:00', 12, 'SCHEDULED'
FROM trainers t WHERE t.email = 'mehdi@fitsphere.com';

INSERT INTO gym_classes (name, description, trainer_id, class_date, start_time, end_time, capacity, status)
SELECT 'Core & Pilates', 'Mat work focused on posture, stability and deep core strength.', t.id,
       DATE_ADD(CURRENT_DATE, INTERVAL 2 DAY), '18:15:00', '19:15:00', 16, 'SCHEDULED'
FROM trainers t WHERE t.email = 'nour@fitsphere.com';

INSERT INTO gym_classes (name, description, trainer_id, class_date, start_time, end_time, capacity, status)
SELECT 'Lunch Express HIIT', '30 minutes of work, no equipment, back at your desk by one.', t.id,
       DATE_ADD(CURRENT_DATE, INTERVAL 3 DAY), '12:30:00', '13:00:00', 15, 'SCHEDULED'
FROM trainers t WHERE t.email = 'oussama@fitsphere.com';

INSERT INTO gym_classes (name, description, trainer_id, class_date, start_time, end_time, capacity, status)
SELECT 'Evening Power Yoga', 'Vinyasa flow focusing on balance and mobility.', t.id,
       DATE_ADD(CURRENT_DATE, INTERVAL 3 DAY), '18:00:00', '19:00:00', 18, 'SCHEDULED'
FROM trainers t WHERE t.email = 'ines@fitsphere.com';

INSERT INTO gym_classes (name, description, trainer_id, class_date, start_time, end_time, capacity, status)
SELECT 'Olympic Lifting', 'Clean and snatch progressions. Prior strength experience recommended.', t.id,
       DATE_ADD(CURRENT_DATE, INTERVAL 4 DAY), '17:30:00', '19:00:00', 8, 'SCHEDULED'
FROM trainers t WHERE t.email = 'mehdi@fitsphere.com';

INSERT INTO gym_classes (name, description, trainer_id, class_date, start_time, end_time, capacity, status)
SELECT 'Spin Class', 'Cancelled: bike maintenance.', t.id,
       DATE_ADD(CURRENT_DATE, INTERVAL 5 DAY), '19:00:00', '20:00:00', 10, 'CANCELLED'
FROM trainers t WHERE t.email = 'oussama@fitsphere.com';

INSERT INTO gym_classes (name, description, trainer_id, class_date, start_time, end_time, capacity, status)
SELECT 'Weekend Bootcamp', 'Outdoor-style circuit on the track. Bring water.', t.id,
       DATE_ADD(CURRENT_DATE, INTERVAL 6 DAY), '10:00:00', '11:15:00', 25, 'SCHEDULED'
FROM trainers t WHERE t.email = 'oussama@fitsphere.com';

INSERT INTO gym_classes (name, description, trainer_id, class_date, start_time, end_time, capacity, status)
SELECT 'Mobility Reset', 'Full-body stretching and foam rolling for recovery.', t.id,
       DATE_ADD(CURRENT_DATE, INTERVAL 7 DAY), '11:30:00', '12:15:00', 20, 'SCHEDULED'
FROM trainers t WHERE t.email = 'nour@fitsphere.com';

INSERT INTO gym_classes (name, description, trainer_id, class_date, start_time, end_time, capacity, status)
SELECT 'Morning HIIT', 'High-intensity intervals to start the day. All levels welcome.', t.id,
       DATE_ADD(CURRENT_DATE, INTERVAL 8 DAY), '07:30:00', '08:30:00', 20, 'SCHEDULED'
FROM trainers t WHERE t.email = 'oussama@fitsphere.com';

INSERT INTO gym_classes (name, description, trainer_id, class_date, start_time, end_time, capacity, status)
SELECT 'Strength Basics', 'Barbell fundamentals: squat, hinge, press. Technique first.', t.id,
       DATE_ADD(CURRENT_DATE, INTERVAL 9 DAY), '17:00:00', '18:00:00', 12, 'SCHEDULED'
FROM trainers t WHERE t.email = 'mehdi@fitsphere.com';

INSERT INTO gym_classes (name, description, trainer_id, class_date, start_time, end_time, capacity, status)
SELECT 'Boxing Conditioning', 'Pad work and footwork drills.', t.id,
       DATE_SUB(CURRENT_DATE, INTERVAL 3 DAY), '18:00:00', '19:00:00', 14, 'COMPLETED'
FROM trainers t WHERE t.email = 'bilel@fitsphere.com';

INSERT INTO gym_classes (name, description, trainer_id, class_date, start_time, end_time, capacity, status)
SELECT 'Sunrise Yoga', 'Slow flow and breathing to loosen up before lectures.', t.id,
       DATE_SUB(CURRENT_DATE, INTERVAL 1 DAY), '08:45:00', '09:45:00', 18, 'COMPLETED'
FROM trainers t WHERE t.email = 'ines@fitsphere.com';

-- ------------------------------------------------------------------------------
-- Bookings (one cancelled and two for past classes, to populate the history)
-- ------------------------------------------------------------------------------
INSERT INTO bookings (user_id, class_id, status)
SELECT u.id, c.id, 'BOOKED'
FROM users u JOIN gym_classes c ON c.name = 'Morning HIIT' AND c.class_date = DATE_ADD(CURRENT_DATE, INTERVAL 1 DAY)
WHERE u.email = 'amira@fitsphere.com';

INSERT INTO bookings (user_id, class_id, status)
SELECT u.id, c.id, 'BOOKED'
FROM users u JOIN gym_classes c ON c.name = 'Core & Pilates'
WHERE u.email = 'amira@fitsphere.com';

INSERT INTO bookings (user_id, class_id, status)
SELECT u.id, c.id, 'CANCELLED'
FROM users u JOIN gym_classes c ON c.name = 'Evening Power Yoga'
WHERE u.email = 'amira@fitsphere.com';

INSERT INTO bookings (user_id, class_id, status)
SELECT u.id, c.id, 'BOOKED'
FROM users u JOIN gym_classes c ON c.name = 'Strength Basics' AND c.class_date = DATE_ADD(CURRENT_DATE, INTERVAL 2 DAY)
WHERE u.email = 'youssef@fitsphere.com';

INSERT INTO bookings (user_id, class_id, status)
SELECT u.id, c.id, 'BOOKED'
FROM users u JOIN gym_classes c ON c.name = 'Sunrise Yoga' AND c.class_date = DATE_SUB(CURRENT_DATE, INTERVAL 1 DAY)
WHERE u.email = 'youssef@fitsphere.com';

INSERT INTO bookings (user_id, class_id, status)
SELECT u.id, c.id, 'BOOKED'
FROM users u JOIN gym_classes c ON c.name = 'Boxing Conditioning'
WHERE u.email = 'salma@fitsphere.com';

COMMIT;
