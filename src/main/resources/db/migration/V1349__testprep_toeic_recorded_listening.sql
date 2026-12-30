-- 토익 1회 듣기를 브라우저 음성에서 녹음 파일로 바꾼 데 맞춰 세트 설명을 고친다(2026-12-30).
UPDATE tp_exams
SET description = REPLACE(REPLACE(description,
    'Listening scripts are read aloud by the browser in practice mode.',
    'Listening uses computer-generated voices, with American, Canadian, British and Australian accents.'),
    '듣기는 브라우저 음성으로 읽어 줍니다.',
    '듣기는 컴퓨터로 만든 음성이며, 미국·캐나다·영국·호주 발음이 섞여 나옵니다.')
WHERE exam_code = 'TP-TOEIC-FULL-01';
