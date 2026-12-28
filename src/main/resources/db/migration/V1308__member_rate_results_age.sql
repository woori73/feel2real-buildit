-- 회원이 남긴 감면율 결과에 나이대를 더한다(원장 지시 2026-12-28: 감면율은 나이대마다 다르다). 20, 30, 40, 50, 60, 70(70세 이상). 예전 줄은 비어 있다.
ALTER TABLE member_rate_results ADD COLUMN age INT NULL;
