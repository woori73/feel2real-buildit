-- 자료실(원장 지시 2026-12-26 「한글 받기 기능 만들기」): 원장·강사용 자료에 고쳐 쓸 수 있는 한글 파일을 함께 붙인다.
ALTER TABLE point_products
  ADD COLUMN hwpx LONGBLOB NULL; -- 문제와 정답·해설이 든 한글(HWPX) 파일
