-- 공용 앱 사용법(원장 2026-12-15 「휴대폰 사용과 모두의 AI 사용을 기억해 일반 사용자도 빠르게 돕게」).
-- 코디가 한 사용자의 휴대폰에서 앱(모두의 AI 등)을 끝까지 다룬 길을 모든 사용자가 함께 쓴다: 다음 작업은 이 길을 화면 표지로 확인하며
-- 따라 하고(걸음마다 두뇌를 부르지 않음), 표지가 다르면 그 자리에서 평소처럼 화면을 보고 이어 간다.
-- 담는 것: 앱 패키지·판, 단계(앱 열기·누르기·질문 넣기·전송·넘기기·뒤로), 단계마다 화면 표지(resource-id·짧은 단추 글·칸 안내 글).
-- 담지 않는 것: 넣은 글·답·화면 글·이름·번호·사용자 id(줄에 user_id가 없다). 넣은 글 자리는 「질문 글」 표시만 남긴다.
-- (V1235는 다른 작업 브랜치가 쓴다.)
CREATE TABLE phone_app_recipes (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  app_package VARCHAR(200) NOT NULL,
  feature_key VARCHAR(100) NOT NULL,
  device_family VARCHAR(60) NOT NULL DEFAULT '',
  app_version VARCHAR(60) NULL,
  steps_json TEXT NOT NULL,
  success_count INT NOT NULL DEFAULT 0,
  fail_count INT NOT NULL DEFAULT 0,
  last_success_at DATETIME(6) NULL,
  last_fail_at DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  UNIQUE KEY phone_app_recipe_key (app_package, feature_key, device_family),
  KEY phone_app_recipe_feature (feature_key, device_family)
);
