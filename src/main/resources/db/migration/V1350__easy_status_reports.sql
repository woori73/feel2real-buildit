-- 면세사업자 사업장현황신고 준비(원장 2026-12-30): 장부에 없어 원장이 직접 적는 숫자(시설·직원 등)만 연도별로 둔다.
CREATE TABLE easy_status_reports (
  business_id  BIGINT      NOT NULL,
  report_year  INT         NOT NULL,
  answers_json TEXT        NOT NULL,
  updated_at   DATETIME(6) NOT NULL,
  PRIMARY KEY (business_id, report_year),
  CONSTRAINT fk_easy_status_reports_business FOREIGN KEY (business_id) REFERENCES easy_businesses (business_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
