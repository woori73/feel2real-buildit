-- 재원생 앱 「코디와 연습」: 학생이 낸 답과 본 도움을 차례로 적는다. 지금 단계·다음 문제·다시 풀 날은 이 기록에서 계산한다.
CREATE TABLE student_practice_tries (
  try_id      BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  business_id BIGINT      NOT NULL,
  student_id  BIGINT      NOT NULL,
  item_id     VARCHAR(30) NOT NULL,
  kind        VARCHAR(10) NOT NULL, -- ANSWER, CONCEPT, HELP
  help_step   INT         NOT NULL DEFAULT 0,
  answer      INT         NULL,
  correct     BOOLEAN     NULL,
  created_at  DATETIME(6) NOT NULL,
  KEY idx_student_practice_tries (business_id, student_id, try_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
