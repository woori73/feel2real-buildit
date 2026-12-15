-- 원장 확정(2026-12-15): 확정한 적중 리포트를 원장이 고를 때만 홈페이지에 공개한다. null = 비공개(기본).
ALTER TABLE hit_reports ADD COLUMN published_at DATETIME(6) NULL;
CREATE INDEX ix_hit_reports_published ON hit_reports (published_at);
