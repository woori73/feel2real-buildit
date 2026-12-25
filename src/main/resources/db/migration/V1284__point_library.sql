-- 자료실(원장 지시 2026-12-26): 포인트로 받는 자료에 분류·첫 쪽 미리보기·정답지를 붙이고, 학생용과 원장·강사용을 나눈다.
ALTER TABLE point_products
  ADD COLUMN audience VARCHAR(10) NOT NULL DEFAULT 'STUDENT', -- STUDENT 학생용 / TEACHER 원장·강사용
  ADD COLUMN kind     VARCHAR(20) NOT NULL DEFAULT '변형 문제',
  ADD COLUMN grade    TINYINT     NULL, -- 7~12 (중1=7, 고1=10)
  ADD COLUMN subject  VARCHAR(20) NULL,
  ADD COLUMN book     VARCHAR(60) NULL, -- 교과서·교재
  ADD COLUMN unit     VARCHAR(40) NULL, -- 과·단원
  ADD COLUMN preview  MEDIUMBLOB  NULL, -- 첫 쪽 그림(JPEG)
  ADD COLUMN answer   LONGBLOB    NULL; -- 정답지를 따로 줄 때
