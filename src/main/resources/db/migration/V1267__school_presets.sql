-- 학교 기출에서 확인한 출제 방식과 시험지 모양. 학원마다 따로 저장하고 다음 시험지에 다시 쓴다.
CREATE TABLE school_presets (
  preset_id   CHAR(36)     NOT NULL PRIMARY KEY,
  academy_id  BIGINT       NOT NULL,
  user_id     BIGINT       NOT NULL,
  school      VARCHAR(100) NOT NULL,
  subject     VARCHAR(40)  NOT NULL,
  preset_json MEDIUMTEXT   NOT NULL,
  version     INT          NOT NULL,
  created_at  DATETIME(6)  NOT NULL,
  updated_at  DATETIME(6)  NOT NULL,
  removed_at  DATETIME(6)  NULL,
  UNIQUE KEY uk_school_presets_name (academy_id, school, subject)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 사용자가 고쳐 달라고 한 내용. 프리셋 위에 차례로 겹쳐 쓰므로 지우면 원래 모양으로 돌아간다.
CREATE TABLE school_preset_notes (
  note_id     BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  academy_id  BIGINT       NOT NULL,
  user_id     BIGINT       NOT NULL,
  preset_id   CHAR(36)     NULL, -- NULL이면 이 학원의 모든 학교
  note        VARCHAR(500) NOT NULL,
  change_json TEXT         NULL,
  created_at  DATETIME(6)  NOT NULL,
  removed_at  DATETIME(6)  NULL,
  KEY idx_school_preset_notes (academy_id, preset_id),
  CONSTRAINT fk_school_preset_notes FOREIGN KEY (preset_id) REFERENCES school_presets (preset_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
