-- 원장용 앱 새 기능 소식(원장 지시 2026-12-24): 이 휴대폰에 마지막으로 알린 소식과, 그 글을 알림에 보여 준 시각.
ALTER TABLE teacher_app_push
  ADD COLUMN news_id VARCHAR(40) NULL,
  ADD COLUMN news_shown_at DATETIME(6) NULL;
