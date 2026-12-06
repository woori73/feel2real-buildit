CREATE TABLE codi_lesson_consents (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, academy_id BIGINT NOT NULL, student_id BIGINT NOT NULL,
 operator_id BIGINT NOT NULL, signer VARCHAR(12) NOT NULL, adult_student_age BOOLEAN NOT NULL,
 granted BOOLEAN NOT NULL, recorded_at DATETIME(6) NOT NULL, INDEX consent_latest(academy_id,student_id,id)
);
CREATE TABLE codi_lesson_sessions (
 id VARCHAR(36) PRIMARY KEY, academy_id BIGINT NOT NULL, business_id BIGINT NOT NULL, student_id BIGINT NOT NULL,
 owner_id BIGINT NOT NULL, consent_id BIGINT NOT NULL, state VARCHAR(20) NOT NULL, started_at DATETIME(6) NOT NULL,
 finished_at DATETIME(6), confirmed_at DATETIME(6), record_id BIGINT, draft TEXT, chunk_count INT NOT NULL,
 INDEX lesson_work(state,started_at), INDEX lesson_owner(academy_id,owner_id,started_at)
);
CREATE TABLE codi_lesson_chunks (
 id VARCHAR(48) PRIMARY KEY, session_id VARCHAR(36) NOT NULL, seq_no INT NOT NULL, sha256 CHAR(64) NOT NULL,
 received_at DATETIME(6) NOT NULL, stage VARCHAR(16) NOT NULL, transcript MEDIUMTEXT,
 UNIQUE KEY lesson_sequence(session_id,seq_no), INDEX lesson_chunk_work(stage,received_at),
 FOREIGN KEY (session_id) REFERENCES codi_lesson_sessions(id)
);
