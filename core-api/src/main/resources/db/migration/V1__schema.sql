CREATE TABLE organizations (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  name VARCHAR(160) NOT NULL,
  type VARCHAR(16) NOT NULL,
  address VARCHAR(255) NULL,
  timezone VARCHAR(64) NOT NULL,
  open_time TIME NOT NULL,
  close_time TIME NOT NULL,
  working_days VARCHAR(64) NOT NULL,
  is_queue_open TINYINT(1) NOT NULL DEFAULT 1
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE users (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  org_id BIGINT NULL,
  name VARCHAR(120) NOT NULL,
  email VARCHAR(180) NULL,
  phone VARCHAR(32) NULL,
  password_hash VARCHAR(255) NULL,
  role VARCHAR(16) NOT NULL,
  UNIQUE KEY uk_users_email (email),
  CONSTRAINT fk_users_org FOREIGN KEY (org_id) REFERENCES organizations (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE services (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  org_id BIGINT NOT NULL,
  name VARCHAR(120) NOT NULL,
  code_prefix VARCHAR(8) NOT NULL,
  avg_service_seconds INT NOT NULL DEFAULT 300,
  max_queue_size INT NOT NULL DEFAULT 100,
  is_active TINYINT(1) NOT NULL DEFAULT 1,
  UNIQUE KEY uk_service_prefix (org_id, code_prefix),
  CONSTRAINT fk_services_org FOREIGN KEY (org_id) REFERENCES organizations (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE counters (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  org_id BIGINT NOT NULL,
  name VARCHAR(80) NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  staff_user_id BIGINT NULL,
  CONSTRAINT fk_counters_org FOREIGN KEY (org_id) REFERENCES organizations (id),
  CONSTRAINT fk_counters_staff FOREIGN KEY (staff_user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE counter_services (
  counter_id BIGINT NOT NULL,
  service_id BIGINT NOT NULL,
  PRIMARY KEY (counter_id, service_id),
  CONSTRAINT fk_cs_counter FOREIGN KEY (counter_id) REFERENCES counters (id) ON DELETE CASCADE,
  CONSTRAINT fk_cs_service FOREIGN KEY (service_id) REFERENCES services (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE tokens (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  org_id BIGINT NOT NULL,
  service_id BIGINT NOT NULL,
  counter_id BIGINT NULL,
  customer_id BIGINT NULL,
  customer_name VARCHAR(120) NOT NULL,
  customer_phone VARCHAR(32) NOT NULL,
  customer_email VARCHAR(180) NULL,
  token_number INT NOT NULL,
  display_code VARCHAR(16) NOT NULL,
  priority_level VARCHAR(16) NOT NULL,
  type VARCHAR(16) NOT NULL,
  status VARCHAR(16) NOT NULL,
  missed_calls INT NOT NULL DEFAULT 0,
  created_at DATETIME(6) NOT NULL,
  called_at DATETIME(6) NULL,
  started_at DATETIME(6) NULL,
  completed_at DATETIME(6) NULL,
  service_date DATE NOT NULL,
  stepped_out_at DATETIME(6) NULL,
  alert_sent TINYINT(1) NOT NULL DEFAULT 0,
  notify_channel VARCHAR(16) NOT NULL DEFAULT 'SMS',
  slot_start DATETIME(6) NULL,
  appointment_id BIGINT NULL,
  UNIQUE KEY uk_token_number (org_id, service_id, service_date, token_number),
  KEY idx_token_queue (org_id, service_id, service_date, status),
  KEY idx_token_phone (customer_phone),
  CONSTRAINT fk_tokens_org FOREIGN KEY (org_id) REFERENCES organizations (id),
  CONSTRAINT fk_tokens_service FOREIGN KEY (service_id) REFERENCES services (id),
  CONSTRAINT fk_tokens_counter FOREIGN KEY (counter_id) REFERENCES counters (id),
  CONSTRAINT fk_tokens_customer FOREIGN KEY (customer_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE appointments (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  org_id BIGINT NOT NULL,
  service_id BIGINT NOT NULL,
  customer_id BIGINT NULL,
  customer_name VARCHAR(120) NOT NULL,
  customer_phone VARCHAR(32) NOT NULL,
  customer_email VARCHAR(180) NULL,
  slot_start DATETIME(6) NOT NULL,
  token_id BIGINT NULL,
  status VARCHAR(24) NOT NULL,
  CONSTRAINT fk_appt_org FOREIGN KEY (org_id) REFERENCES organizations (id),
  CONSTRAINT fk_appt_service FOREIGN KEY (service_id) REFERENCES services (id),
  CONSTRAINT fk_appt_customer FOREIGN KEY (customer_id) REFERENCES users (id),
  CONSTRAINT fk_appt_token FOREIGN KEY (token_id) REFERENCES tokens (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE notification_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  token_id BIGINT NULL,
  channel VARCHAR(16) NOT NULL,
  type VARCHAR(48) NOT NULL,
  status VARCHAR(16) NOT NULL,
  error VARCHAR(500) NULL,
  sent_at DATETIME(6) NULL,
  payload TEXT NULL,
  KEY idx_notif_token (token_id),
  CONSTRAINT fk_notif_token FOREIGN KEY (token_id) REFERENCES tokens (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE settings (
  org_id BIGINT PRIMARY KEY,
  alert_before_n INT NOT NULL DEFAULT 3,
  max_missed_calls INT NOT NULL DEFAULT 3,
  recall_interval_seconds INT NOT NULL DEFAULT 60,
  grace_period_seconds INT NOT NULL DEFAULT 600,
  priority_ratio INT NOT NULL DEFAULT 3,
  reset_time TIME NOT NULL DEFAULT '00:00:00',
  CONSTRAINT fk_settings_org FOREIGN KEY (org_id) REFERENCES organizations (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE refresh_tokens (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  token_hash CHAR(64) NOT NULL,
  expires_at DATETIME(6) NOT NULL,
  revoked TINYINT(1) NOT NULL DEFAULT 0,
  UNIQUE KEY uk_refresh_hash (token_hash),
  CONSTRAINT fk_refresh_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
