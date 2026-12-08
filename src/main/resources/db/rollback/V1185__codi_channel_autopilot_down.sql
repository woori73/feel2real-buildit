-- V1185 되돌리기(수동 실행용, Flyway 경로 밖). 코디 채널 관리 테이블 5개만 지운다.
DROP TABLE IF EXISTS codi_channel_reports;
DROP TABLE IF EXISTS codi_channel_comment_replies;
DROP TABLE IF EXISTS codi_channel_posts;
DROP TABLE IF EXISTS codi_channel_schedules;
DROP TABLE IF EXISTS codi_channel_accounts;
