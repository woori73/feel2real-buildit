-- 학생별 기능 스위치: 원장이 학생마다 켜고 끈 기능("+KEY,-KEY", 기본값과 다른 것만). NULL이면 모두 기본값.
ALTER TABLE student_codi_profiles ADD COLUMN feature_flags VARCHAR(200) NULL;
