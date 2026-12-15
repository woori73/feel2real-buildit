-- 「비서들에게 묻기」 답 확인과 단계 기록(원장 지시 2026-12-15 「넣기」).
-- checks: 코디가 답을 확인한 표지(off_topic 질문과 맞지 않는 답 · retried 같은 질문 한 번 더 물음 · no_source 출처 없음 ·
--   handed 다른 비서에게 넘김). 쉼표로 잇는 낱말만 두고 글은 담지 않는다.
-- stages: 코디가 대신 묻는 비서(RELAY)의 단계별 시각(보내기 시작부터 초). found 앱·대화방 찾음 · sent 보낸 글이 대화에 보임 ·
--   answer 답 받음 · posted 묻기 카드(비서방)에 올림. 실패한 단계는 x, 보냈지만 대화에서 글을 확인하지 못하면 ?. 예: found=7;sent=12;answer=41;posted=43
-- 기존 행은 NULL(확인·단계 기록 없음)이라 그대로 둔다.
ALTER TABLE codi_ask_answers
  ADD COLUMN checks VARCHAR(100) NULL,
  ADD COLUMN stages VARCHAR(200) NULL;
