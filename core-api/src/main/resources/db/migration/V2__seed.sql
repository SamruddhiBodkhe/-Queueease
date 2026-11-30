INSERT INTO organizations (id, name, type, address, timezone, open_time, close_time, working_days, is_queue_open)
VALUES (1, 'Greenview Community Clinic', 'CLINIC', '12 Lake Road, Pune', 'Asia/Kolkata', '07:00:00', '22:00:00', 'MON,TUE,WED,THU,FRI,SAT', 1);

INSERT INTO settings (org_id, alert_before_n, max_missed_calls, recall_interval_seconds, grace_period_seconds, priority_ratio, reset_time)
VALUES (1, 3, 3, 60, 600, 3, '00:00:00');

INSERT INTO users (id, org_id, name, email, phone, password_hash, role) VALUES
(1, 1, 'Asha Menon', 'admin@greenview.example', '9810000001', '$2b$10$mn9fIxF/uY3nx5TpdhEbkeDcUqH06tfkaaMFf5E9QY9H/38/js8Re', 'ADMIN'),
(2, 1, 'Rahul Deshmukh', 'staff1@greenview.example', '9810000002', '$2b$10$r8VD0qSWnJUPb0vLGvQj0.7isdS1hdYvHGauESj.iariWMkPzAFGm', 'STAFF'),
(3, 1, 'Neha Kulkarni', 'staff2@greenview.example', '9810000003', '$2b$10$r8VD0qSWnJUPb0vLGvQj0.7isdS1hdYvHGauESj.iariWMkPzAFGm', 'STAFF');

INSERT INTO services (id, org_id, name, code_prefix, avg_service_seconds, max_queue_size, is_active) VALUES
(1, 1, 'General Medicine', 'A', 480, 100, 1),
(2, 1, 'Laboratory', 'B', 360, 100, 1),
(3, 1, 'Pharmacy', 'C', 240, 100, 1);

INSERT INTO counters (id, org_id, name, status, staff_user_id) VALUES
(1, 1, 'Counter 1', 'ACTIVE', 2),
(2, 1, 'Counter 2', 'ACTIVE', 3),
(3, 1, 'Counter 3', 'PAUSED', NULL);

INSERT INTO counter_services (counter_id, service_id) VALUES
(1, 1),
(2, 2),
(2, 3),
(3, 1);

INSERT INTO tokens (
  org_id, service_id, counter_id, customer_name, customer_phone, token_number, display_code,
  priority_level, type, status, missed_calls, created_at, called_at, started_at, completed_at,
  service_date, alert_sent, notify_channel
) VALUES
(1, 1, 1, 'Historical One', '9811000001', 1, 'A-001', 'NORMAL', 'NORMAL', 'COMPLETED', 0,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 5 HOUR),
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 5 HOUR) + INTERVAL 4 MINUTE,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 5 HOUR) + INTERVAL 5 MINUTE,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 5 HOUR) + INTERVAL 13 MINUTE,
 CURDATE(), 1, 'SMS'),
(1, 1, 1, 'Historical Two', '9811000002', 2, 'A-002', 'NORMAL', 'NORMAL', 'COMPLETED', 0,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 4 HOUR),
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 4 HOUR) + INTERVAL 6 MINUTE,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 4 HOUR) + INTERVAL 7 MINUTE,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 4 HOUR) + INTERVAL 16 MINUTE,
 CURDATE(), 1, 'SMS'),
(1, 1, 1, 'Historical Three', '9811000003', 3, 'A-003', 'SENIOR', 'PRIORITY', 'COMPLETED', 0,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 3 HOUR),
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 3 HOUR) + INTERVAL 3 MINUTE,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 3 HOUR) + INTERVAL 4 MINUTE,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 3 HOUR) + INTERVAL 12 MINUTE,
 CURDATE(), 1, 'SMS'),
(1, 1, 1, 'Missed Visitor', '9811000004', 4, 'A-004', 'NORMAL', 'NORMAL', 'NO_SHOW', 3,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 3 HOUR),
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 2 HOUR),
 NULL, NULL, CURDATE(), 1, 'SMS'),
(1, 1, NULL, 'Cancelled Visit', '9811000005', 5, 'A-005', 'NORMAL', 'NORMAL', 'CANCELLED', 0,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 2 HOUR), NULL, NULL, NULL, CURDATE(), 0, 'EMAIL'),
(1, 1, 1, 'Anita Rao', '9811000006', 6, 'A-006', 'NORMAL', 'NORMAL', 'COMPLETED', 0,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 90 MINUTE),
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 70 MINUTE),
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 68 MINUTE),
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 60 MINUTE),
 CURDATE(), 1, 'SMS'),
(1, 1, 1, 'Vikram Shah', '9811000007', 7, 'A-007', 'NORMAL', 'NORMAL', 'SERVING', 0,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 25 MINUTE),
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 8 MINUTE),
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 6 MINUTE),
 NULL, CURDATE(), 1, 'SMS'),
(1, 1, NULL, 'Sana Qureshi', '9811000008', 8, 'A-008', 'NORMAL', 'NORMAL', 'WAITING', 0,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 20 MINUTE), NULL, NULL, NULL, CURDATE(), 0, 'SMS'),
(1, 1, NULL, 'Harish Patel', '9811000009', 9, 'A-009', 'SENIOR', 'PRIORITY', 'WAITING', 0,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 18 MINUTE), NULL, NULL, NULL, CURDATE(), 0, 'SMS'),
(1, 1, NULL, 'Lata Iyer', '9811000010', 10, 'A-010', 'NORMAL', 'NORMAL', 'WAITING', 0,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 15 MINUTE), NULL, NULL, NULL, CURDATE(), 0, 'SMS'),
(1, 1, NULL, 'Emergency Desk', '9811000011', 11, 'A-011', 'EMERGENCY', 'PRIORITY', 'WAITING', 0,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 4 MINUTE), NULL, NULL, NULL, CURDATE(), 0, 'SMS'),
(1, 1, NULL, 'Omar Sheikh', '9811000012', 12, 'A-012', 'NORMAL', 'NORMAL', 'WAITING', 0,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 3 MINUTE), NULL, NULL, NULL, CURDATE(), 0, 'SMS'),
(1, 2, 2, 'Lab Done', '9811000021', 1, 'B-001', 'NORMAL', 'NORMAL', 'COMPLETED', 0,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 2 HOUR),
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 110 MINUTE),
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 108 MINUTE),
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 100 MINUTE),
 CURDATE(), 1, 'SMS'),
(1, 2, 2, 'Kiran Das', '9811000022', 2, 'B-002', 'NORMAL', 'NORMAL', 'CALLED', 0,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 12 MINUTE),
 UTC_TIMESTAMP(6), NULL, NULL, CURDATE(), 1, 'SMS'),
(1, 2, NULL, 'Priya Nair', '9811000023', 3, 'B-003', 'NORMAL', 'NORMAL', 'WAITING', 0,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 9 MINUTE), NULL, NULL, NULL, CURDATE(), 0, 'EMAIL'),
(1, 2, NULL, 'Senior Lab', '9811000024', 4, 'B-004', 'SENIOR', 'PRIORITY', 'WAITING', 0,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 7 MINUTE), NULL, NULL, NULL, CURDATE(), 0, 'SMS'),
(1, 3, NULL, 'Pharmacy Guest', '9811000031', 1, 'C-001', 'NORMAL', 'NORMAL', 'WAITING', 0,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 6 MINUTE), NULL, NULL, NULL, CURDATE(), 0, 'SMS');

INSERT INTO tokens (
  org_id, service_id, counter_id, customer_name, customer_phone, token_number, display_code,
  priority_level, type, status, missed_calls, created_at, called_at, started_at, completed_at,
  service_date, alert_sent, notify_channel
) VALUES
(1, 1, 1, 'Prior Day', '9811000101', 1, 'A-001', 'NORMAL', 'NORMAL', 'COMPLETED', 0,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 26 HOUR),
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 26 HOUR) + INTERVAL 8 MINUTE,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 26 HOUR) + INTERVAL 9 MINUTE,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 26 HOUR) + INTERVAL 18 MINUTE,
 CURDATE() - INTERVAL 1 DAY, 1, 'SMS'),
(1, 1, 1, 'Prior Day Two', '9811000102', 2, 'A-002', 'NORMAL', 'NORMAL', 'COMPLETED', 0,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 20 HOUR),
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 20 HOUR) + INTERVAL 5 MINUTE,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 20 HOUR) + INTERVAL 6 MINUTE,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 20 HOUR) + INTERVAL 15 MINUTE,
 CURDATE() - INTERVAL 1 DAY, 1, 'SMS'),
(1, 2, 2, 'Prior Lab', '9811000103', 1, 'B-001', 'NORMAL', 'NORMAL', 'NO_SHOW', 3,
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 22 HOUR),
 DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 21 HOUR),
 NULL, NULL, CURDATE() - INTERVAL 1 DAY, 1, 'SMS');

INSERT INTO appointments (org_id, service_id, customer_name, customer_phone, slot_start, status)
VALUES (1, 1, 'Meera Shah', '9810000099', DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 30 MINUTE), 'BOOKED');
