-- 실증 기록(원장 지시 2026-12-29 「서버에서 실증 기록을 잘 해놓게」). 하루가 끝나면 그날 합계를 굳혀 둔다.
-- 회원이 대화를 지우거나 탈퇴해도, 원본 보관 기간이 지나도 지난 날의 숫자는 줄지 않는다. 사람을 알아볼 값은 없다.
CREATE TABLE pilot_daily_numbers (
  day      DATE        NOT NULL, -- 한국 날짜
  scope    VARCHAR(40) NOT NULL, -- MEMBER 소상공인 앱 / STUDENT:{사업체} 재원생 앱
  numbers  JSON        NOT NULL,
  saved_at DATETIME(6) NOT NULL, -- 한국 시간
  PRIMARY KEY (day, scope)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
