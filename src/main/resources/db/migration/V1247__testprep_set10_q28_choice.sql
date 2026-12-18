-- iBT Practice Set 10, 28번(어휘 waive): 정답 선택지 cancel → not charge (뜻이 더 정확하게 맞도록)
UPDATE tp_questions q
JOIN tp_exams e ON e.exam_id = q.exam_id
SET q.choices_json = '["lower slightly", "double", "not charge", "announce"]',
    q.explanation = '정답 (C) not charge\n근거: "Membership costs $30 for the season, but we waive the fee for students" — but으로 대조되므로 학생에게는 회비를 ''면제한다, 받지 않는다''는 뜻이다. not charge(돈을 받지 않다)가 가장 가깝다.\n오답 풀이\n(A) 조금 깎는다는 뜻이 아니라 아예 받지 않는다는 뜻이다.\n(B) 두 배로 올린다는 것은 반대 방향이다.\n(D) 알린다는 뜻이 아니다.'
WHERE e.exam_code = 'TP-PRACTICE-2026-SET10'
  AND q.order_no = 28
  AND q.answer_key = 'C';
