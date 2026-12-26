-- F2R이 만든 영어 지문 해설(끊어읽기·구문·흐름·출제 포인트·어휘·확인 문제). 코디가 학생 질문에 근거로 찾아 쓴다.
CREATE TABLE study_passages (
    passage_id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    book VARCHAR(80) NOT NULL,
    source VARCHAR(120) NOT NULL,
    item_no VARCHAR(40) NOT NULL,
    title VARCHAR(200) NOT NULL,
    passage TEXT NOT NULL,
    body MEDIUMTEXT NOT NULL,
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT uq_study_passages_item UNIQUE (source, item_no)
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
