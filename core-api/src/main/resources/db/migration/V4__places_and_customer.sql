INSERT INTO organizations (id, name, type, address, timezone, open_time, close_time, working_days, is_queue_open)
VALUES
  (2, 'Harbourline Bank', 'BANK', '4 Station Road, Pune', 'Asia/Kolkata', '09:00:00', '22:00:00', 'MON,TUE,WED,THU,FRI,SAT', 1),
  (3, 'Civic Records Office', 'OFFICE', '18 Council Marg, Pune', 'Asia/Kolkata', '09:00:00', '22:00:00', 'MON,TUE,WED,THU,FRI', 1);

INSERT INTO settings (org_id, alert_before_n, max_missed_calls, recall_interval_seconds, grace_period_seconds, priority_ratio, reset_time)
VALUES
  (2, 3, 3, 60, 600, 3, '00:00:00'),
  (3, 3, 3, 60, 600, 3, '00:00:00');

INSERT INTO services (id, org_id, name, code_prefix, avg_service_seconds, max_queue_size, is_active) VALUES
  (4, 2, 'Teller', 'D', 300, 100, 1),
  (5, 2, 'Accounts', 'E', 480, 100, 1),
  (6, 3, 'Certificates', 'F', 420, 100, 1),
  (7, 3, 'Permits', 'G', 360, 100, 1);

INSERT INTO users (id, org_id, name, email, phone, password_hash, role) VALUES
  (4, NULL, 'Meera Shah', 'user@greenview.example', '9810000004', '$2b$10$Xj/2woGRK0zfM852qYV6uuRJq5OeHayPTa3lKB8o9peXnzTcmouNG', 'CUSTOMER');
