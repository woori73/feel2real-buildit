-- 코디 연락처 맞추기 나이 기준(원장 결정 2026-12-10): 만 19세 이상만 맞추기에 쓴다.
-- 나이를 알 수 없는 계정이 연락처 화면에서 「만 19세 이상입니다」를 확인한 시각. 기존 행은 NULL(확인 전)로 둔다.
ALTER TABLE users ADD COLUMN codi_adult_confirmed_at DATETIME(6) NULL;
