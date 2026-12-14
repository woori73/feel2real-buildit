CREATE TABLE codi_absence_schedules (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  owner_id BIGINT NOT NULL,
  academy_id BIGINT NOT NULL,
  minute_of_day INT NOT NULL,
  next_run DATETIME NOT NULL,
  reported_at DATETIME NULL,
  absent_count INT NULL,
  UNIQUE KEY uq_codi_absence_owner (owner_id, academy_id),
  KEY ix_codi_absence_due (academy_id, next_run),
  FOREIGN KEY (owner_id) REFERENCES users(user_id) ON DELETE CASCADE,
  FOREIGN KEY (academy_id) REFERENCES academies(academy_id) ON DELETE CASCADE
);
