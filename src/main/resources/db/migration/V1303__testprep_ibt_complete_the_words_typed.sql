-- 디지털 모의고사 iBT 1~14회 읽기 첫 유형 「Complete the Words」를 실전처럼 서답형으로 바꾼다(원장 지시 2026-12-27).
-- 실제 시험은 빈칸에 빠진 글자를 직접 쓰므로 보기(A~D)를 모두 지운다(choices_json = NULL).
-- answer_key는 「빠진 글자|완성 낱말」(예: ve|university) — 빠진 글자만 써도, 낱말 전체를 써도 맞다(대소문자·띄어쓰기·밑줄 무시).
-- 해설 첫 줄은 「정답: ve → university」, 보기별 오답 풀이는 「헷갈리기 쉬운 답」 목록으로 바꿨다. 근거·풀이·[어휘]는 그대로.
-- 문항 행은 지우지 않고(tp_attempt_answers FK RESTRICT) 같은 자리(exam_code + order_no)를 UPDATE한다. 스키마 변경 없음.
-- 지난 응시 기록의 점수는 제출 때 계산된 값이 그대로 남는다.

UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 've|university', q.explanation = '정답: ve → university
근거: 관사 a + 형용사 state 뒤에는 명사가 와야 합니다. "transferred to a state ____ to finish her degree"(학위를 마치려고 주립 ____로 편입했다)이므로 ‘대학교’라는 명사 university가 알맞습니다.
풀이: university는 universe(우주, 전체)와 같은 어근 uni-(하나) + vers-(돌다)에서 왔으므로 ver의 v-e 철자를 기억하면 됩니다. community college(2년제 대학)에서 편입(transfer)했다는 맥락도 정답을 뒷받침합니다.
헷갈리기 쉬운 답
- vi → univirsity — 철자 오류입니다. 둘째 음절이 약하게 [vər]로 발음되어 i로 쓰기 쉬운 함정이지만 영어 단어가 아닙니다.
- va → univarsity — 철자 오류입니다. 발음만 듣고 a를 넣는 실수를 노린 보기로, 사전에 없는 형태입니다.
- be → unibersity — v와 b를 헷갈리는 한국어 화자 특유의 실수를 노린 보기로, 영어 단어가 아닙니다.
[어휘] transfer 편입하다, 옮기다 · community college 2년제 지역 대학 · degree 학위 · state university 주립 대학' WHERE e.exam_code = 'TP-PRACTICE-2026-MINI' AND q.order_no = 1 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'no|economy', q.explanation = '정답: no → economy
근거: 소유격 the island''s 뒤 명사 자리이고, "the largest part of the island''s ____, providing nearly half of all local jobs"(그 섬 ____의 가장 큰 부분으로 지역 일자리의 거의 절반을 제공한다)이므로 ‘경제’라는 뜻의 economy가 알맞습니다.
풀이: 관광(tourism)이 일자리(jobs)를 만든다는 내용은 경제 이야기입니다. eco + no + my로 economy가 되며, 형용사 economic(경제의)·economical(절약하는)과 구별해 두세요.
헷갈리기 쉬운 답
- na → econamy — 철자 오류입니다. 강세가 없는 둘째 모음이 [ə]로 약하게 발음되어 a로 착각하기 쉽지만 영어 단어가 아닙니다.
- mo → ecomomy — m이 두 번 들어간 형태로, 뒤의 my와 소리가 섞여 생기는 철자 실수입니다. 영어 단어가 아닙니다.
- lo → ecolomy — 비슷하게 생긴 ecology(생태학)와 섞은 함정입니다. 이런 단어는 없고, 의미상으로도 일자리를 제공하는 것은 생태가 아니라 경제입니다.
[어휘] tourism 관광업 · economy 경제 · provide 제공하다 · local 지역의' WHERE e.exam_code = 'TP-PRACTICE-2026-MINI' AND q.order_no = 2 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'mi|determined', q.explanation = '정답: mi → determined
근거: be동사 was 뒤 보어(형용사) 자리이고 뒤에 to부정사(to find out)가 이어집니다. "be determined to ~"는 ‘~하기로 굳게 결심하다’라는 표현으로, 첫 실험이 실패했지만(Although) 원인을 찾겠다는 의지와 자연스럽게 이어집니다.
풀이: Although(비록 ~이지만)는 앞뒤 내용이 대조될 때 씁니다. 실패했지만 포기하지 않았다는 흐름이므로 의지를 나타내는 determined가 맞습니다. 동사 determine(결정하다) + -d의 형태이니 deter + mi + ned로 씁니다.
헷갈리기 쉬운 답
- ma → determaned — 철자 오류입니다. 영어 단어가 아니며, 동사 determine의 철자(-mine)를 그대로 살려야 합니다.
- me → determened — 철자 오류입니다. e를 넣으면 determine의 i가 사라져 사전에 없는 형태가 됩니다.
- ni → deternined — m 대신 n을 넣은 형태로, n이 연달아 들리는 발음 때문에 생기는 실수입니다. 영어 단어가 아닙니다.
[어휘] be determined to ~하기로 굳게 결심하다 · experiment 실험 · go wrong 잘못되다' WHERE e.exam_code = 'TP-PRACTICE-2026-MINI' AND q.order_no = 3 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'se|research', q.explanation = '정답: se → research
근거: 소유격 her 뒤 명사 자리이고 뒤에 on(~에 관한)이 이어집니다. "fund her ____ on deep ocean currents"(심해 해류에 관한 그녀의 ____에 자금을 대다)이므로 ‘연구’라는 명사 research가 알맞습니다.
풀이: grant(연구 보조금)로 돈을 대는 대상은 연구입니다. re + se + arch로 search(찾다) 앞에 re-가 붙은 구조라고 기억하면 철자가 쉽습니다.
헷갈리기 쉬운 답
- ce → recearch — 소리가 같은 c를 넣은 철자 오류입니다. research의 [s] 소리는 s로 씁니다. 영어 단어가 아닙니다.
- sh → reshearch — sh를 넣으면 [ʃ] 소리가 나는 형태가 되어 사전에 없는 단어입니다.
- sc → rescearch — science의 sc 철자와 섞은 함정으로, 영어 단어가 아닙니다.
[어휘] grant 연구비, 보조금 · fund 자금을 대다 · current 해류, 흐름' WHERE e.exam_code = 'TP-PRACTICE-2026-SET02' AND q.order_no = 1 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'or|theory', q.explanation = '정답: or → theory
근거: 소유격 Darwin''s 뒤 명사 자리이고 "____ of natural selection"(자연 선택 ____)이 종의 변화를 설명했다고 하므로 ‘이론’이라는 theory가 알맞습니다.
풀이: 무엇인가를 설명하는(explained) 체계적 생각은 이론입니다. the + or + y로 쓰며, 형용사 theoretical(이론적인)에서도 or 철자가 유지됩니다.
헷갈리기 쉬운 답
- ar → theary — 강세 없는 모음이 약하게 들려 a로 쓰기 쉬운 철자 오류입니다. 영어 단어가 아닙니다.
- re → therey — there(거기에)와 섞은 형태로, 사전에 없는 단어입니다.
- ur → theury — u를 넣은 철자 오류로 영어 단어가 아닙니다.
[어휘] theory 이론 · natural selection 자연 선택 · species 종(種)' WHERE e.exam_code = 'TP-PRACTICE-2026-SET02' AND q.order_no = 2 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'le|principle', q.explanation = '정답: le → principle
근거: 관사 The + 형용사 basic 뒤 명사 자리이고, 콜론 뒤 "heated gas expands"(가열된 기체는 팽창한다)가 그 내용을 설명합니다. 실험의 바탕이 되는 ‘원리’이므로 principle이 알맞습니다.
풀이: principle(원리)과 principal(교장; 주요한)은 발음이 같아 철자로만 구별합니다. 콜론 뒤가 과학적 법칙이므로 ‘원리’ 쪽입니다. 이처럼 소리가 같은 단어는 문맥으로 판단해야 합니다.
헷갈리기 쉬운 답
- al → principal — 실제 단어(교장, 주요한)이지만 의미가 맞지 않습니다. 실험의 기본 ‘원리’를 말하는 자리이므로 소리가 같은 다른 단어를 노린 함정입니다.
- el → principel — -el로 끝나는 철자 오류이며 영어 단어가 아닙니다.
- ls → principls — 모음이 빠진 형태로 영어 단어가 아닙니다.
[어휘] principle 원리, 원칙 · principal 교장; 주요한 · expand 팽창하다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET02' AND q.order_no = 3 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ar|stationary', q.explanation = '정답: ar → stationary
근거: 감각동사 looks 뒤에는 형용사 보어가 옵니다. 위성이 지구 자전과 같은 속도로 움직여서 하늘에서 ‘정지해 있는’ 것처럼 보인다는 뜻이므로 stationary(움직이지 않는)가 알맞습니다.
풀이: because 이하(지구가 도는 속도와 같은 속도로 움직임)가 ‘멈춰 보이는’ 이유를 설명합니다. stationary(정지한, 형용사)와 stationery(문구류, 명사)는 발음이 같으니 품사와 뜻으로 구별하세요.
헷갈리기 쉬운 답
- er → stationery — 실제 단어(문구류)이지만 명사라서 looks 뒤 형용사 보어 자리에 맞지 않고, 의미도 통하지 않습니다. 발음이 같은 단어를 노린 함정입니다.
- or → stationory — 철자 오류로 영어 단어가 아닙니다.
- ra → stationray — 글자 순서를 바꾼 형태로 영어 단어가 아닙니다.
[어휘] stationary 정지한, 움직이지 않는 · stationery 문구류 · satellite 위성' WHERE e.exam_code = 'TP-PRACTICE-2026-SET02' AND q.order_no = 4 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'of|professor', q.explanation = '정답: of → professor
근거: 소유격 Our 뒤 주어(명사) 자리이고, 강의 슬라이드를 올리는 사람이므로 ‘교수’ professor가 알맞습니다.
풀이: 동사 posts의 주어로 강의를 하는 사람이 필요합니다. pro + fess(공언하다) + or(사람)이므로 f는 한 번만 씁니다(proffessor는 흔한 오답).
헷갈리기 쉬운 답
- fo → prfoessor — 글자 순서를 바꾼 형태로 영어 단어가 아닙니다.
- af → prafessor — 첫 모음이 약하게 [ə]로 들려 a를 넣기 쉬운 철자 오류입니다. 영어 단어가 아닙니다.
- ov → provessor — f 대신 v를 넣은 형태로, f/v 발음 혼동을 노린 함정입니다. 영어 단어가 아닙니다.
[어휘] professor 교수 · post 게시하다 · lecture slides 강의 슬라이드' WHERE e.exam_code = 'TP-PRACTICE-2026-SET02' AND q.order_no = 5 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'em|complement', q.explanation = '정답: em → complement
근거: 관사 a + 형용사 useful 뒤 명사 자리이고 "to the printed map"이 이어집니다. 오디오 가이드가 인쇄된 지도를 ‘보완해 주는 것’이라는 뜻이므로 complement(보완물)가 알맞습니다.
풀이: complement는 complete(완성하다)와 어원이 같아 ‘부족한 부분을 채워 주는 것’이고, compliment는 ‘칭찬’입니다. 오디오 가이드가 지도에 대한 칭찬일 수는 없으므로 e 철자가 맞습니다.
헷갈리기 쉬운 답
- im → compliment — 실제 단어(칭찬)이지만 의미가 맞지 않습니다. 지도와 함께 쓰면 좋은 ‘보완물’을 말하는 자리이므로 발음이 비슷한 단어를 노린 함정입니다.
- am → complament — 철자 오류로 영어 단어가 아닙니다.
- om → comploment — 철자 오류로 영어 단어가 아닙니다.
[어휘] complement 보완물; 보완하다 · compliment 칭찬 · audio guide 음성 안내기' WHERE e.exam_code = 'TP-PRACTICE-2026-SET02' AND q.order_no = 6 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'no|knowledge', q.explanation = '정답: no → knowledge
근거: 형용사 general 뒤 명사 자리이고, 폭넓은 독서로 쌓는 것은 ‘지식’이므로 knowledge가 알맞습니다.
풀이: knowledge는 동사 know(알다)에 -ledge가 붙은 형태라 know의 철자(k-n-o-w)를 그대로 살립니다. k는 소리 나지 않는 묵음입니다.
헷갈리기 쉬운 답
- on → konwledge — know의 n과 o 순서를 바꾼 철자 오류입니다. 영어 단어가 아닙니다.
- ow → kowwledge — w가 두 번 들어간 형태로 영어 단어가 아닙니다.
- ne → knewledge — know의 과거형 knew와 섞은 함정으로, 사전에 없는 형태입니다.
[어휘] knowledge 지식 · general knowledge 일반 상식 · widely 폭넓게' WHERE e.exam_code = 'TP-PRACTICE-2026-SET02' AND q.order_no = 7 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'la|scholarship', q.explanation = '정답: la → scholarship
근거: 관사 a + 형용사 full 뒤 명사 자리이고, 그 결과(so) 등록금을 내지 않아도 된다고 하므로 ‘장학금’ scholarship이 알맞습니다.
풀이: scholar(학자) + ship이므로 scholar의 철자 a를 유지합니다. "won a full ____"와 "not pay any tuition"이 원인-결과로 이어지는 것이 단서입니다.
헷갈리기 쉬운 답
- lo → scholorship — a를 o로 쓴 흔한 철자 오류로 영어 단어가 아닙니다.
- al → schoalrship — 글자 순서가 뒤바뀐 형태로 영어 단어가 아닙니다.
- le → scholership — e를 넣은 철자 오류로 영어 단어가 아닙니다.
[어휘] scholarship 장학금 · tuition 등록금, 수업료 · scholar 학자' WHERE e.exam_code = 'TP-PRACTICE-2026-SET02' AND q.order_no = 8 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'pl|discipline', q.explanation = '정답: pl → discipline
근거: "a great deal of ____" 뒤에는 셀 수 없는 명사가 옵니다. 마라톤 훈련에 많이 필요한 것은 ‘자기 절제, 자제력’(self-discipline)이므로 discipline이 알맞습니다.
풀이: disciple(제자)과 같은 어원으로 disci + pl + ine로 씁니다. self-discipline은 스스로를 통제하는 힘이라는 뜻입니다.
헷갈리기 쉬운 답
- lp → discilpine — p와 l의 순서를 바꾼 형태로 영어 단어가 아닙니다.
- bl → discibline — p 대신 b를 넣은 형태로, p/b 발음 혼동을 노린 함정입니다. 영어 단어가 아닙니다.
- pr → disciprine — l과 r 발음 혼동을 노린 함정으로 영어 단어가 아닙니다.
[어휘] self-discipline 자기 절제, 자제력 · a great deal of 많은 · marathon 마라톤' WHERE e.exam_code = 'TP-PRACTICE-2026-SET02' AND q.order_no = 9 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'eri|experiment', q.explanation = '정답: eri → experiment
근거: 관사 the + 서수 second 뒤 명사 자리이고, 팀이 물을 더 높은 온도로 가열했다는 내용이므로 ‘실험’ experiment가 알맞습니다.
풀이: experience(경험)와 같은 어근 exper-를 씁니다. exp + eri + ment로 e-r-i 순서를 기억하세요.
헷갈리기 쉬운 답
- ire → expirement — 실제로 가장 흔한 철자 오류입니다. expire(만료되다)와 섞인 형태로 영어 단어가 아닙니다.
- ere → experement — i를 e로 쓴 철자 오류로 영어 단어가 아닙니다.
- rir → exprirment — 모음 자리가 어긋난 형태로 영어 단어가 아닙니다.
[어휘] experiment 실험 · temperature 온도 · heat 가열하다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET02' AND q.order_no = 10 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'se|observe', q.explanation = '정답: se → observe
근거: were asked to 뒤 동사원형 자리이고 목적어 the birds가 이어집니다. 새를 조용히 ‘관찰하고’ 행동을 기록하라는 뜻이므로 observe가 알맞습니다.
풀이: and record와 병렬을 이루는 동사입니다. observe는 [əbzə́ːrv]로 발음되지만 철자는 s이므로 ob + se + rve입니다.
헷갈리기 쉬운 답
- es → obesrve — s와 e의 순서를 바꾼 형태로 영어 단어가 아닙니다.
- ze → obzerve — [z] 소리가 나서 z를 쓰기 쉬운 함정입니다. 영어 철자는 s이므로 사전에 없는 형태입니다.
- er → oberrve — r이 겹친 형태로 영어 단어가 아닙니다.
[어휘] observe 관찰하다 · record 기록하다 · behavior 행동' WHERE e.exam_code = 'TP-PRACTICE-2026-SET02' AND q.order_no = 11 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'si|analysis', q.explanation = '정답: si → analysis
근거: 관사 A + 형용사 careful 뒤 명사 자리이고 동사 showed의 주어가 됩니다. 설문 자료에 대한 ‘분석’이 분명한 패턴을 보여 주었다는 뜻이므로 analysis가 알맞습니다.
풀이: 명사 analysis(분석)와 동사 analyze(분석하다)를 구별해야 합니다. 주어 자리이므로 명사이고, -sis로 끝나는 명사(basis, crisis)처럼 analy + si + s로 씁니다.
헷갈리기 쉬운 답
- sy → analysys — 앞의 analy-와 같은 y를 반복한 철자 오류로, 매우 그럴듯하지만 영어 단어가 아닙니다.
- is → analyiss — 글자 순서를 바꾼 형태로 영어 단어가 아닙니다.
- ze → analyzes — analyze(분석하다)의 3인칭 동사 형태가 됩니다. 관사 A + 형용사 careful 뒤에는 명사가 와야 하므로 품사가 맞지 않습니다.
[어휘] analysis 분석 · analyze 분석하다 · pattern 패턴, 경향' WHERE e.exam_code = 'TP-PRACTICE-2026-SET02' AND q.order_no = 12 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'he|hypothesis', q.explanation = '정답: he → hypothesis
근거: 소유격 Her 뒤 주어(명사) 자리이고 "was that ~"으로 내용이 이어집니다. 실험 전에 세운 예측(음악을 들은 식물이 더 빨리 자랄 것)이므로 ‘가설’ hypothesis가 알맞습니다.
풀이: that절의 would grow는 아직 확인되지 않은 예측을 나타냅니다. hypo(아래) + thesis(주장)로 나누면 hypot + he + sis 철자가 분명해집니다.
헷갈리기 쉬운 답
- eh → hypotehsis — h와 e의 순서를 바꾼 형태로 영어 단어가 아닙니다.
- ha → hypothasis — 강세 없는 모음을 a로 쓴 철자 오류로 영어 단어가 아닙니다.
- hi → hypothisis — i를 넣은 철자 오류로 영어 단어가 아닙니다.
[어휘] hypothesis 가설 · predict 예측하다 · grow 자라다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET02' AND q.order_no = 13 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ol|evolved', q.explanation = '정답: ol → evolved
근거: 주어 some land animals 뒤 동사 자리이고 "into whales"(고래로)가 이어집니다. 수백만 년에 걸쳐 고래로 ‘진화했다’는 뜻이므로 evolve의 과거형 evolved가 알맞습니다.
풀이: "evolve into ~"는 ‘~로 진화하다’입니다. Over millions of years라는 긴 시간 표현이 진화를 가리키는 단서이고, 명사 evolution(진화)과 같은 ol 철자를 씁니다.
헷갈리기 쉬운 답
- lo → evloved — o와 l의 순서를 바꾼 형태로 영어 단어가 아닙니다.
- ok → evokved — evoke(불러일으키다)와 섞은 형태로 사전에 없는 단어입니다.
- al → evalved — o를 a로 쓴 철자 오류로 영어 단어가 아닙니다.
[어휘] evolve into ~로 진화하다 · evolution 진화 · millions of 수백만의' WHERE e.exam_code = 'TP-PRACTICE-2026-SET02' AND q.order_no = 14 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ce|advice', q.explanation = '정답: ce → advice
근거: 동사 gave의 목적어로 some good 뒤 명사 자리입니다. 어떤 수업을 들을지에 관한 ‘조언’이므로 명사 advice가 알맞습니다.
풀이: advice(명사, [s] 발음)와 advise(동사, [z] 발음)는 철자 한 글자로 품사가 갈립니다. advice는 셀 수 없는 명사라 some good advice처럼 쓰고 -s를 붙이지 않습니다.
헷갈리기 쉬운 답
- se → advise — 실제 단어이지만 동사(조언하다)입니다. some good 뒤에는 명사가 와야 하므로 품사가 맞지 않는 함정입니다.
- ze → advize — advise의 철자를 z로 바꾼 형태로 영어 단어가 아닙니다.
- cs → advics — 셀 수 없는 명사 advice를 복수형처럼 만든 오류로 영어 단어가 아닙니다.
[어휘] advice 조언(명사) · advise 조언하다(동사) · adviser 지도 교수, 조언자' WHERE e.exam_code = 'TP-PRACTICE-2026-SET02' AND q.order_no = 15 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'lo|biology', q.explanation = '정답: lo → biology
근거: biology(명사, 생물학) = bio(생명) + -logy(학문). 학문 이름을 만드는 어미 -logy의 앞부분 lo가 빠져 있다.
풀이: 빈칸 뒤의 gy와 합쳐 -logy가 되어야 한다. geology, ecology처럼 학문 이름은 -logy로 끝난다는 규칙을 떠올리면 lo를 고를 수 있다.
헷갈리기 쉬운 답
- la → biolagy: -logy(~학)의 o를 a로 바꾼 틀린 철자다. 발음이 약하게 [ə]로 나서 헷갈리기 쉽지만 학문 이름 어미는 항상 -logy다.
- le → biolegy: 모음 e를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. 학문을 뜻하는 어미는 -logy로 고정되어 있다.
- lu → biolugy: u를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. -lugy라는 어미는 영어에 없다.
[어휘] biology 생물학 · -logy ~학 · ecology 생태학' WHERE e.exam_code = 'TP-PRACTICE-2026-SET03' AND q.order_no = 1 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ae|archaeology', q.explanation = '정답: ae → archaeology
근거: archaeology(명사, 고고학) = archae-(고대의) + -ology(학문). 어근 archae-의 ae가 빠져 있다.
풀이: arch 뒤에 ae를 넣어야 archae + ology가 된다. 미국식으로는 archeology도 쓰지만, 이 문제처럼 뒤에 ology가 이미 있으면 ae만 맞는다.
헷갈리기 쉬운 답
- ea → archeaology: a와 e의 순서를 뒤바꾼 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. 「고대」를 뜻하는 어근은 archae-(arkhaios)이다.
- ai → archaiology: 모음 ai를 넣은 틀린 철자다. 발음이 [아키]처럼 들려 고르기 쉽지만 표준 철자는 archae-이다.
- eo → archeoology: eo를 넣으면 o가 두 번 겹쳐 archeoology가 된다. 미국식 archeology와 영국식 archaeology를 섞은 틀린 형태다.
[어휘] archaeology 고고학 · ancient 고대의 · excavation 발굴' WHERE e.exam_code = 'TP-PRACTICE-2026-SET03' AND q.order_no = 2 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ti|politics', q.explanation = '정답: ti → politics
근거: politics(명사, 정치·정치학). 학문·분야 어미 -ics 앞에 t가 와서 poli + ti + cs가 된다.
풀이: political, politician처럼 같은 가족 단어에 모두 t가 들어간다. 빈칸 뒤 cs와 합쳐 -tics가 되는 ti가 정답이다.
헷갈리기 쉬운 답
- ci → policics: c를 넣으면 policics가 된다. police(경찰), policy(정책)의 c와 헷갈리게 만든 함정이며 실제 단어가 아니다.
- si → polisics: s를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. 형용사 political을 떠올리면 t가 들어가야 함을 알 수 있다.
- te → politecs: -ics 대신 -tecs가 되는 틀린 철자다. 학문·분야를 나타내는 어미는 -ics(physics, economics)이다.
[어휘] politics 정치 · political 정치적인 · policy 정책' WHERE e.exam_code = 'TP-PRACTICE-2026-SET03' AND q.order_no = 3 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'nm|government', q.explanation = '정답: nm → government
근거: government(명사, 정부) = govern(다스리다) + -ment(명사 어미). 발음에서 거의 들리지 않는 n과 어미의 m이 빠져 있다.
풀이: 동사 govern을 먼저 완성한 뒤 명사 어미 -ment를 붙이면 gover + nm + ent가 된다. 발음[거번먼트]만 믿으면 n을 빠뜨리기 쉬우니 어원으로 확인한다.
헷갈리기 쉬운 답
- mn → govermnent: n과 m의 순서를 바꾼 틀린 철자다. govern(다스리다) + -ment(명사 어미)이므로 n이 먼저 온다.
- nn → governnent: n을 두 번 쓴 틀린 철자다. -ment의 m이 빠져서 명사 어미가 만들어지지 않는다.
- rm → goverrment: r을 두 번 쓰고 n을 빠뜨린 틀린 철자다. govern의 n은 발음이 약해 자주 빠뜨리는 글자다.
[어휘] government 정부 · govern 다스리다 · -ment 명사 어미' WHERE e.exam_code = 'TP-PRACTICE-2026-SET03' AND q.order_no = 4 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'om|economic', q.explanation = '정답: om → economic
근거: economic(형용사, 경제의) = economy(경제)의 어근 econom- + -ic. 어근의 om이 빠져 있다.
풀이: 명사 economy를 떠올리면 econ 뒤에 om이 와야 한다는 것을 알 수 있다. 형용사 어미 -ic는 어근 철자를 바꾸지 않는다.
헷갈리기 쉬운 답
- am → econamic: o 대신 a를 쓴 틀린 철자다. 강세가 없는 모음이 [ə]로 약해져 헷갈리지만 economy의 o를 그대로 쓴다.
- em → econemic: e를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. 어근 econom-은 바뀌지 않는다.
- im → econimic: i를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. economy와 비교하면 o가 맞음을 알 수 있다.
[어휘] economic 경제의 · economy 경제 · economical 절약하는' WHERE e.exam_code = 'TP-PRACTICE-2026-SET03' AND q.order_no = 5 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ur|cultural', q.explanation = '정답: ur → cultural
근거: cultural(형용사, 문화의) = culture(문화) + -al. culture의 e가 빠지고 -ural이 된다.
풀이: culture → cultural, nature → natural처럼 -ure로 끝나는 명사는 -ural 형용사가 된다. 빈칸에는 ur가 들어간다.
헷갈리기 쉬운 답
- ar → cultaral: u 대신 a를 쓴 틀린 철자다. culture의 -ure가 형용사 -ural로 바뀌므로 u가 유지된다.
- er → culteral: e를 넣은 틀린 철자다. 발음 [컬처럴]의 약한 모음 때문에 고르기 쉽지만 실제 단어가 아니다.
- ru → cultrual: u와 r의 순서를 바꾼 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. natural, structural처럼 -ural 순서가 맞다.
[어휘] cultural 문화의 · culture 문화 · natural 자연의' WHERE e.exam_code = 'TP-PRACTICE-2026-SET03' AND q.order_no = 6 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'te|pattern', q.explanation = '정답: te → pattern
근거: pattern(명사, 무늬·양식·패턴). 겹자음 tt 뒤에 -ern이 오는 단어로 pat + te + rn이 된다.
풀이: pattern은 t를 두 번 쓰고 둘째 음절이 -tern이다. 앞의 pat에 t가 하나 있으므로 빈칸은 te가 된다.
헷갈리기 쉬운 답
- ta → pattarn: e 대신 a를 쓴 틀린 철자다. 강세 없는 둘째 음절이 약하게 발음되어 헷갈리지만 표준 철자는 -tern이다.
- to → pattorn: o를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. western, eastern처럼 -tern이 맞다.
- ti → pattirn: i를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. -tirn이라는 철자 조합은 영어에 거의 없다.
[어휘] pattern 패턴, 양식 · regular 규칙적인 · repeat 반복하다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET03' AND q.order_no = 7 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'en|science', q.explanation = '정답: en → science
근거: science(명사, 과학). 명사 어미 -ence가 붙은 단어로 sci + en + ce가 된다.
풀이: scientist, scientific에도 -en-이 들어간다. -ance와 -ence가 헷갈릴 때는 가족 단어로 확인하면 된다.
헷갈리기 쉬운 답
- an → sciance: a를 넣은 틀린 철자다. 발음이 [사이언스]여서 a로 착각하기 쉽지만 -ence 명사다.
- in → sciince: i가 두 번 겹치는 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. 형용사 scientific에서도 -en-이 유지된다.
- on → scionce: o를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. -ence/-ance 외의 명사 어미 -once는 없다.
[어휘] science 과학 · scientific 과학적인 · -ence 명사 어미' WHERE e.exam_code = 'TP-PRACTICE-2026-SET03' AND q.order_no = 8 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'no|technology', q.explanation = '정답: no → technology
근거: technology(명사, 기술) = techno-(기술) + -logy(학문). 연결 부분 no가 빠져 있다.
풀이: 그리스어에서 온 학문 이름은 대부분 연결 모음 o를 쓴다(bio-logy, techno-logy). 그래서 tech + no + logy가 된다.
헷갈리기 쉬운 답
- na → technalogy: o 대신 a를 쓴 틀린 철자다. 강세 없는 모음이 약하게 발음되어 생기는 대표적 철자 실수다.
- ni → technilogy: i를 넣은 틀린 철자다. technical의 i와 헷갈리게 만든 함정이지만 technology는 -no-이다.
- ne → technelogy: e를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. 연결 모음은 o(techno-)이다.
[어휘] technology 기술 · technical 기술적인 · techno- 기술의' WHERE e.exam_code = 'TP-PRACTICE-2026-SET03' AND q.order_no = 9 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'on|environment', q.explanation = '정답: on → environment
근거: environment(명사, 환경) = environ(둘러싸다) + -ment. environ의 on이 빠져 있다.
풀이: 발음에서 거의 들리지 않는 n까지 포함해 environ을 먼저 완성한 뒤 -ment를 붙인다. 빈칸 뒤에 이미 ment가 있으므로 on이 정답이다.
헷갈리기 쉬운 답
- en → envirenment: o 대신 e를 쓴 틀린 철자다. 발음 [인바이런먼트]의 약한 모음 때문에 생기는 대표 실수다.
- an → enviranment: a를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. 어근은 environ(둘러싸다)이다.
- un → envirunment: u를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. environ + -ment 구조를 기억하면 피할 수 있다.
[어휘] environment 환경 · environmental 환경의 · surround 둘러싸다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET03' AND q.order_no = 10 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'or|historical', q.explanation = '정답: or → historical
근거: historical(형용사, 역사의·역사적인) = history의 어근 histor- + -ical. 어근의 or이 빠져 있다.
풀이: 명사 history의 철자를 떠올리면 hist 뒤에 or이 온다. -ical은 어근 철자를 바꾸지 않는다.
헷갈리기 쉬운 답
- er → histerical: e를 넣은 틀린 철자다. 발음이 비슷한 hysterical(히스테리의)은 hy-로 시작하므로 이 철자는 어떤 단어도 아니다.
- ar → histarical: a를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. history의 o가 그대로 남는다.
- ir → histirical: i를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. 명사 history와 비교하면 o임을 알 수 있다.
[어휘] historical 역사의 · history 역사 · historic 역사적으로 중요한' WHERE e.exam_code = 'TP-PRACTICE-2026-SET03' AND q.order_no = 11 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'gr|photograph', q.explanation = '정답: gr → photograph
근거: photograph(명사, 사진) = photo-(빛) + -graph(쓰다·기록하다). -graph의 앞부분 gr이 빠져 있다.
풀이: telegraph, paragraph처럼 「쓰다」를 뜻하는 어미는 -graph이다. 빈칸 뒤 aph와 합쳐 graph가 되려면 gr이 필요하다.
헷갈리기 쉬운 답
- ph → photophaph: ph를 넣으면 photophaph가 된다. 단어 앞의 ph를 반복한 함정이며 「쓰다·그리다」를 뜻하는 -graph가 만들어지지 않는다.
- gh → photoghaph: gh를 넣은 틀린 철자다. 영어에서 gh는 laugh처럼 쓰이지만 이 자리에는 -graph의 gr이 와야 한다.
- rg → photorgaph: r과 g의 순서를 바꾼 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. -graph(쓰다)는 g가 먼저 온다.
[어휘] photograph 사진 · -graph 기록하다 · paragraph 문단' WHERE e.exam_code = 'TP-PRACTICE-2026-SET03' AND q.order_no = 12 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ul|calculate', q.explanation = '정답: ul → calculate
근거: calculate(동사, 계산하다). 라틴어 calculus(작은 돌, 계산)에서 와서 calc + ul + ate가 된다.
풀이: calculator, calculation 같은 가족 단어를 떠올리면 -cul-이 들어간다. 빈칸 뒤 ate와 합쳐 -ulate가 된다.
헷갈리기 쉬운 답
- ol → calcolate: o를 넣은 틀린 철자다. 강세 없는 모음이라 헷갈리지만 calculus(계산법)처럼 u를 쓴다.
- al → calcalate: a를 넣은 틀린 철자다. 앞의 cal을 반복한 함정이며 실제 단어가 아니다.
- il → calcilate: i를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. calculation, calculator에도 -cul-이 유지된다.
[어휘] calculate 계산하다 · calculation 계산 · estimate 추정하다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET03' AND q.order_no = 13 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ti|genetic', q.explanation = '정답: ti → genetic
근거: genetic(형용사, 유전의·유전적인) = gene(유전자) + -tic. 형용사 어미 -tic의 ti가 빠져 있다.
풀이: athletic, poetic처럼 -tic로 끝나는 형용사가 많다. 빈칸 뒤 c와 합쳐 -tic가 되려면 ti가 와야 한다.
헷갈리기 쉬운 답
- te → genetec: e를 넣어 -tec가 되는 틀린 철자다. 형용사 어미는 -ic이므로 -tic가 되어야 한다.
- to → genetoc: o를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. -oc 형태의 형용사 어미는 없다.
- ta → genetac: a를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. 형용사 어미 -ic를 기억해야 한다.
[어휘] genetic 유전의 · gene 유전자 · inherit 물려받다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET03' AND q.order_no = 14 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ur|structural', q.explanation = '정답: ur → structural
근거: structural(형용사, 구조의·구조적인) = structure(구조) + -al. -ure가 -ural로 바뀐다.
풀이: structure → structural은 culture → cultural과 같은 규칙이다. 그래서 struct 뒤에 ur가 와야 한다.
헷갈리기 쉬운 답
- er → structeral: e를 넣은 틀린 철자다. structure의 -ure가 형용사가 되면 -ural이 된다.
- or → structoral: o를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. 명사 structure와 비교하면 u가 맞다.
- ru → structrual: u와 r의 순서를 바꾼 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. cultural, natural처럼 -ural 순서다.
[어휘] structural 구조적인 · structure 구조 · framework 뼈대' WHERE e.exam_code = 'TP-PRACTICE-2026-SET03' AND q.order_no = 15 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'og|photography', q.explanation = '정답: og → photography
근거: photography(명사, 사진술·사진 촬영) = photo-(빛) + -graphy(기록 방법). photo의 o와 -graphy의 g가 빠져 있다.
풀이: photo + graphy를 붙이면 phot + og + raphy가 된다. 발음[퍼타그러피]에서 첫 o가 [ə]로 약해져 a로 착각하기 쉬우니 photo를 먼저 떠올린다.
헷갈리기 쉬운 답
- ag → photagraphy: o 대신 a를 쓴 틀린 철자다. 강세가 tog에 있어 앞뒤 모음이 약해지지만 photo-(빛)의 o는 그대로 쓴다.
- eg → photegraphy: e를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. 연결 모음은 photo-의 o이다.
- ig → photigraphy: i를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. photograph, photographer 모두 photo- 다음에 g가 온다.
[어휘] photography 사진술 · photograph 사진 · -graphy 기록·서술 방법' WHERE e.exam_code = 'TP-PRACTICE-2026-SET04' AND q.order_no = 1 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'os|atmosphere', q.explanation = '정답: os → atmosphere
근거: atmosphere(명사, 대기·분위기) = atmo-(증기) + sphere(구). atmo의 o와 sphere의 s가 빠져 있다.
풀이: 뒤에 phere가 있으므로 sphere를 완성하려면 s가 필요하고, 그 앞에 atmo의 o가 온다. 그래서 os가 정답이다.
헷갈리기 쉬운 답
- as → atmasphere: o 대신 a를 쓴 틀린 철자다. 강세 없는 모음이라 헷갈리지만 atmo-(증기)는 o를 쓴다.
- es → atmesphere: e를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. 「구(球)」를 뜻하는 sphere 앞에는 atmo-가 온다.
- us → atmusphere: u를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. atmospheric(대기의)에서도 o가 유지된다.
[어휘] atmosphere 대기 · sphere 구, 영역 · atmospheric 대기의' WHERE e.exam_code = 'TP-PRACTICE-2026-SET04' AND q.order_no = 2 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'eo|geography', q.explanation = '정답: eo → geography
근거: geography(명사, 지리학) = geo-(땅) + -graphy(서술). 어근 geo-의 eo가 빠져 있다.
풀이: geology(지질학), geometry(기하학)처럼 땅과 관련된 단어는 geo-로 시작한다. g 뒤에 eo를 넣어 geo + graphy를 만든다.
헷갈리기 쉬운 답
- ea → geagraphy: o 대신 a를 쓴 틀린 철자다. 「땅」을 뜻하는 어근은 geo-이다.
- io → giography: e 대신 i를 쓴 틀린 철자다. 발음 [지]에 끌린 함정이며 geology, geometry처럼 geo-가 맞다.
- ae → gaegraphy: a와 e를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. geo-의 순서는 g-e-o이다.
[어휘] geography 지리학 · geology 지질학 · geo- 땅의' WHERE e.exam_code = 'TP-PRACTICE-2026-SET04' AND q.order_no = 3 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'er|mineral', q.explanation = '정답: er → mineral
근거: mineral(명사, 광물·무기질). mine(광산)과 관련된 단어로 min + er + al이 된다.
풀이: mine → mineral → mineralogy(광물학)처럼 -er-이 유지된다. 빈칸 뒤 al과 합쳐 -eral이 된다.
헷갈리기 쉬운 답
- ir → miniral: i를 넣은 틀린 철자다. 앞의 min의 i를 반복하게 만든 함정이며 실제 단어가 아니다.
- ar → minaral: a를 넣은 틀린 철자다. 강세 없는 모음이라 헷갈리지만 mine(광산)에서 온 -er-이 맞다.
- or → minoral: o를 넣은 틀린 철자다. minor(작은)와 헷갈리게 만든 함정이며 minoral은 단어가 아니다.
[어휘] mineral 광물 · mine 광산 · ore 광석' WHERE e.exam_code = 'TP-PRACTICE-2026-SET04' AND q.order_no = 4 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'an|oceanography', q.explanation = '정답: an → oceanography
근거: oceanography(명사, 해양학) = ocean(바다) + -ography(학문·서술). ocean의 an이 빠져 있다.
풀이: ocean을 먼저 완성하면 oce + an이 되고, 그 뒤에 -ography가 붙는다. 긴 단어는 어근 + 어미로 나누어 확인한다.
헷갈리기 쉬운 답
- en → oceenography: a 대신 e를 쓴 틀린 철자다. ocean의 a는 바뀌지 않는다.
- in → oceinography: i를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. 어근은 ocean(바다)이다.
- on → oceonography: o를 넣은 틀린 철자다. 뒤의 ography의 o에 끌리게 만든 함정이며 ocean의 철자와 맞지 않는다.
[어휘] oceanography 해양학 · ocean 바다 · current 해류' WHERE e.exam_code = 'TP-PRACTICE-2026-SET04' AND q.order_no = 5 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'li|fertilizer', q.explanation = '정답: li → fertilizer
근거: fertilizer(명사, 비료) = fertile(비옥한) → fertilize(비옥하게 하다) + -er. -ize 앞의 l과 -ize의 i가 빠져 있다.
풀이: fertile의 e가 빠지고 동사 어미 -ize가 붙어 fertilize가 되므로, ferti 뒤에 l + i가 온다. 빈칸 뒤 zer와 합쳐 -lizer가 된다.
헷갈리기 쉬운 답
- le → fertilezer: e를 넣은 틀린 철자다. 동사 fertilize의 -ize 앞은 fertil-이므로 i가 와야 한다.
- la → fertilazer: a를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. 동사 어미는 -ize(만들다)이다.
- ly → fertilyzer: y를 넣은 틀린 철자다. analyze의 -yze와 헷갈리게 만든 함정이지만 fertilize는 -ize다.
[어휘] fertilizer 비료 · fertile 비옥한 · -ize ~하게 만들다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET04' AND q.order_no = 6 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'eo|meteorite', q.explanation = '정답: eo → meteorite
근거: meteorite(명사, 운석) = meteor(유성) + -ite(물질). meteor의 eo가 빠져 있다.
풀이: meteor를 먼저 떠올리면 met 뒤에 eo가 와야 한다. 땅에 떨어진 유성의 조각이 meteorite다.
헷갈리기 쉬운 답
- io → metiorite: e 대신 i를 쓴 틀린 철자다. 발음 [미티어]에 끌린 함정이며 meteor(유성)의 eo가 맞다.
- ea → metearite: o 대신 a를 쓴 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. meteor의 철자를 그대로 쓴다.
- ao → metaorite: ao를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. 어근은 meteor-이다.
[어휘] meteorite 운석 · meteor 유성 · crater 분화구' WHERE e.exam_code = 'TP-PRACTICE-2026-SET04' AND q.order_no = 7 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'si|erosion', q.explanation = '정답: si → erosion
근거: erosion(명사, 침식) = erode(침식시키다) + -sion. -de로 끝나는 동사는 -sion 명사가 된다(decide → decision).
풀이: erode → erosion은 decide → decision, explode → explosion과 같은 규칙이다. 그래서 ero 뒤에 si가 와서 -sion이 된다.
헷갈리기 쉬운 답
- ti → erotion: t를 넣은 틀린 철자다. -tion이 흔해서 끌리지만 동사 erode(침식시키다)의 d는 -sion으로 바뀐다.
- ci → erocion: c를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. -cion으로 끝나는 명사는 거의 없다.
- ss → erosson: s를 두 번 쓰고 i를 빠뜨린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. 명사 어미 -sion의 i가 필요하다.
[어휘] erosion 침식 · erode 침식시키다 · weathering 풍화' WHERE e.exam_code = 'TP-PRACTICE-2026-SET04' AND q.order_no = 8 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'im|sediment', q.explanation = '정답: im → sediment
근거: sediment(명사, 퇴적물·침전물). sed + im + ent로 쓰며 형용사는 sedimentary(퇴적의)이다.
풀이: sedimentary rock(퇴적암)을 떠올리면 -im-이 들어간다. 빈칸 뒤 ent와 합쳐 -iment가 된다.
헷갈리기 쉬운 답
- em → sedement: e를 넣은 틀린 철자다. 강세 없는 모음이라 헷갈리지만 라틴어 sedere(가라앉다)에서 온 -iment이다.
- am → sedament: a를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. sedimentary(퇴적의)에서도 -im-이 유지된다.
- um → sedument: u를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. document의 -ument와 헷갈리게 만든 함정이다.
[어휘] sediment 퇴적물 · sedimentary 퇴적의 · deposit 쌓다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET04' AND q.order_no = 9 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ie|glacier', q.explanation = '정답: ie → glacier
근거: glacier(명사, 빙하). glac(얼음) + ier로 쓰며 형용사는 glacial(빙하의)이다.
풀이: glacial의 i를 떠올리면 glac 뒤에 i가 먼저 온다. 빈칸 뒤 r과 합쳐 -ier가 된다.
헷갈리기 쉬운 답
- ei → glaceir: i와 e의 순서를 바꾼 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. glacial(빙하의)의 i가 먼저 온다.
- ia → glaciar: e 대신 a를 쓴 틀린 철자다. 스페인어 철자와 비슷하지만 영어 철자는 glacier이다.
- ee → glaceer: e를 두 번 쓴 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. 발음 [글레이셔]만 듣고 쓰면 생기는 실수다.
[어휘] glacier 빙하 · glacial 빙하의 · melt 녹다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET04' AND q.order_no = 10 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'os|microscope', q.explanation = '정답: os → microscope
근거: microscope(명사, 현미경) = micro-(작은) + scope(보는 기구). micro의 o와 scope의 s가 빠져 있다.
풀이: 빈칸 뒤 cope를 scope로 만들려면 s가 필요하고, 그 앞에 micro의 o가 온다. telescope(망원경)와 같은 구조다.
헷갈리기 쉬운 답
- as → micrascope: a를 넣은 틀린 철자다. 「작은」을 뜻하는 micro-는 o로 끝난다.
- es → micrescope: e를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. micro- + scope 구조다.
- is → micriscope: i를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. microbe, microphone처럼 micro-가 맞다.
[어휘] microscope 현미경 · micro- 작은 · telescope 망원경' WHERE e.exam_code = 'TP-PRACTICE-2026-SET04' AND q.order_no = 11 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'is|chemistry', q.explanation = '정답: is → chemistry
근거: chemistry(명사, 화학) = chemist(화학자) + -ry. chemist의 is가 빠져 있다.
풀이: chemist를 먼저 떠올리면 chem 뒤에 is가 온다. 발음이 약한 모음이라 e로 쓰기 쉬우니 chemist, chemical로 확인한다.
헷갈리기 쉬운 답
- es → chemestry: e를 넣은 틀린 철자다. 학생들이 가장 많이 하는 철자 실수지만 chemist(화학자) + -ry이므로 i가 맞다.
- as → chemastry: a를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. chemist의 i가 유지된다.
- us → chemustry: u를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. chemical(화학의)에서도 i가 보인다.
[어휘] chemistry 화학 · chemist 화학자 · chemical 화학의' WHERE e.exam_code = 'TP-PRACTICE-2026-SET04' AND q.order_no = 12 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ys|physics', q.explanation = '정답: ys → physics
근거: physics(명사, 물리학) = physi-(자연) + -ics(학문). 어근의 ys가 빠져 있다.
풀이: physical(신체의·물리적인), physician(의사)도 phys-로 시작한다. ph 뒤에 y와 s를 넣어 phys + ics가 된다.
헷갈리기 쉬운 답
- is → phisics: y 대신 i를 쓴 틀린 철자다. 발음은 같지만 그리스어에서 온 physi-(자연)는 y를 쓴다.
- iz → phizics: i와 z를 넣은 틀린 철자다. [z] 발음에 끌린 함정이며 physics는 s로 쓴다.
- yc → phycics: y는 맞지만 s 대신 c를 쓴 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다.
[어휘] physics 물리학 · physical 물리적인 · physician 의사' WHERE e.exam_code = 'TP-PRACTICE-2026-SET04' AND q.order_no = 13 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'og|biology', q.explanation = '정답: og → biology
근거: biology(명사, 생물학) = bio-(생명) + -logy(학문). -logy의 og가 빠져 있다.
풀이: biol 뒤에 og를 넣고 y로 끝나면 -logy가 완성된다. 학문 이름 어미 -logy를 기억하면 바로 고를 수 있다.
헷갈리기 쉬운 답
- ag → biolagy: o 대신 a를 쓴 틀린 철자다. 학문 이름 어미는 -logy이므로 o를 바꿀 수 없다.
- eg → biolegy: e를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. -logy의 o가 필요하다.
- ug → biolugy: u를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. -lugy라는 어미는 없다.
[어휘] biology 생물학 · organism 생물 · -logy ~학' WHERE e.exam_code = 'TP-PRACTICE-2026-SET04' AND q.order_no = 14 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'as|disaster', q.explanation = '정답: as → disaster
근거: disaster(명사, 재난) = dis-(나쁜) + aster(별). 「나쁜 별자리」에서 온 단어로 as가 빠져 있다.
풀이: disastrous(재난을 일으키는)를 떠올리면 dis 뒤에 as가 온다. 빈칸 뒤 ter와 합쳐 -aster가 된다.
헷갈리기 쉬운 답
- es → disester: e를 넣은 틀린 철자다. 강세가 둘째 음절[재스]에 있어 a가 분명히 들리는 단어다.
- os → disoster: o를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. 「별」을 뜻하는 astro-와 관련 있어 a를 쓴다.
- us → disuster: u를 넣은 틀린 철자다. 존재하지 않는 철자여서 단어가 되지 않는다. 형용사 disastrous에서도 a가 유지된다.
[어휘] disaster 재난 · disastrous 재난의 · astro- 별의' WHERE e.exam_code = 'TP-PRACTICE-2026-SET04' AND q.order_no = 15 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'si|fossil', q.explanation = '정답: si → fossil
근거: 빈칸은 an ancient fish(고대 물고기)의 무엇을 찾았는지 말하는 명사 자리다. 사막 바위 속에서 발견한 고대 생물의 흔적이므로 fossil(화석)이 맞다.
풀이: fos 뒤에 si를 넣으면 fos-sil로 s가 두 번 이어진다. 발음이 약해 모음을 헷갈리기 쉬우므로 철자를 통째로 기억해 두자.
헷갈리기 쉬운 답
- se → fossel: 철자 함정이다. 발음 [fɑ́səl]의 약한 모음 때문에 e로 쓰기 쉽지만 실제로 없는 철자다.
- ci → foscil: s 소리를 c로 착각한 철자로 실제로 없는 철자다. 이 단어는 s가 두 번(fos-sil) 들어간다.
- ti → fostil: -tile/-til처럼 보이게 만든 함정으로 실제로 없는 철자다.
[어휘] fossil 화석 · ancient 고대의 · rock 바위, 암석' WHERE e.exam_code = 'TP-PRACTICE-2026-SET05' AND q.order_no = 1 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'et|magnet', q.explanation = '정답: et → magnet
근거: 빈칸은 관사 A small 뒤 주어 명사 자리이고, 클립을 끌어당기는 물체이므로 magnet(자석)이다.
풀이: magnetic(자석의), magnetism(자성)의 어근이 magnet이라는 점을 떠올리면 et가 들어감을 알 수 있다.
헷갈리기 쉬운 답
- it → magnit: 발음 [mǽgnɪt]의 약한 모음 때문에 i로 쓰기 쉬운 철자 함정이며 실제로 없는 철자다.
- at → magnat: ‘거물’을 뜻하는 magnate와 헷갈리게 하는 함정이다. magnat는 실제로 없는 철자다.
- um → magnum: 실제 단어(큰 술병, 대형 권총)이지만 ‘클립을 끌어당기는’ 물건이라는 문맥에 맞지 않는다.
[어휘] magnet 자석 · pick up 집어 올리다 · paper clip 종이 클립' WHERE e.exam_code = 'TP-PRACTICE-2026-SET05' AND q.order_no = 2 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'or|evaporation', q.explanation = '정답: or → evaporation
근거: 빈칸은 the ~ of water(물의 ~) 구조의 명사 자리이고, 햇빛이 호수의 물을 줄이는 과정이므로 evaporation(증발)이다.
풀이: e(밖으로) + vapor(증기) + -ation(명사 어미)으로 분해하면 evap 뒤에 or을 넣어 vapor를 완성해야 함을 알 수 있다.
헷갈리기 쉬운 답
- er → evaperation: 약한 모음을 e로 착각한 철자로 실제로 없는 철자다. 어근은 vapor(증기)다.
- ar → evaparation: separation(분리)의 -par-와 헷갈리게 하는 함정이며 실제로 없는 철자다.
- ro → evaproation: 글자 순서를 뒤집은 함정이다. evap 다음에는 o-r 순서로 vapor를 완성해야 한다.
[어휘] evaporation 증발 · speed up 속도를 높이다 · vapor 증기' WHERE e.exam_code = 'TP-PRACTICE-2026-SET05' AND q.order_no = 3 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'er|bacteria', q.explanation = '정답: er → bacteria
근거: 빈칸은 Some 뒤 복수 주어 명사 자리이고, 흙 속에서 식물을 돕는 미생물이므로 bacteria(세균)이다.
풀이: bacterium의 복수형 bacteria는 bac-te-ri-a로 끊어 기억하면 er이 들어감을 알 수 있다. 동사 help가 복수형인 것도 복수 명사임을 보여 준다.
헷갈리기 쉬운 답
- ar → bactaria: 발음 [bæktí(ə)riə]의 모음을 a로 착각한 철자로 실제로 없는 철자다.
- or → bactoria: victoria 같은 단어의 철자와 헷갈리게 한 함정으로 실제로 없는 철자다.
- ir → bactiria: ‘티’ 소리를 i로 적은 함정이며 실제로 없는 철자다.
[어휘] bacteria 세균, 박테리아 · soil 흙, 토양 · nitrogen 질소' WHERE e.exam_code = 'TP-PRACTICE-2026-SET05' AND q.order_no = 4 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ul|molecule', q.explanation = '정답: ul → molecule
근거: 빈칸은 A single water 뒤 주어 명사 자리이고, 원자 세 개로 이루어진 물의 기본 단위이므로 molecule(분자)이다.
풀이: 형용사 molecular(분자의)에도 -cul-이 그대로 보이므로 molec 뒤에 ul이 들어간다.
헷갈리기 쉬운 답
- ol → molecole: 발음의 약한 모음을 o로 적은 함정으로 실제로 없는 철자다.
- al → molecale: -cal로 끝나는 형용사(chemical 등)와 헷갈리게 한 함정이며 실제로 없는 철자다.
- il → molecile: ‘큘’ 소리를 i로 적은 철자로 실제로 없는 철자다.
[어휘] molecule 분자 · atom 원자 · contain 포함하다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET05' AND q.order_no = 5 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'it|immunity', q.explanation = '정답: it → immunity
근거: 빈칸은 developed의 목적어 명사 자리이고, 병을 앓은 뒤 바이러스에 대해 생기는 것이므로 immunity(면역)이다.
풀이: 형용사 immune(면역이 있는)에 명사 어미 -ity가 붙은 형태이므로 immun 뒤에 it를 넣는다.
헷갈리기 쉬운 답
- at → immunaty: -ity 명사 어미를 -aty로 잘못 적은 함정이며 실제로 없는 철자다.
- et → immunety: variety(-ety)와 헷갈리게 한 철자로 실제로 없는 철자다.
- ic → immunicy: -icy(policy 등) 어미를 흉내 낸 함정이며 실제로 없는 철자다.
[어휘] immunity 면역(력) · immune 면역이 있는 · develop (병·능력을) 얻다, 키우다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET05' AND q.order_no = 6 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'sc|telescope', q.explanation = '정답: sc → telescope
근거: 빈칸은 Through the 뒤 명사 자리이고, 토성의 고리를 보는 도구이므로 telescope(망원경)이다.
풀이: tele(멀리) + scope(보는 기구)로 분해된다. microscope(현미경)과 같은 -scope이므로 sc가 들어간다.
헷갈리기 쉬운 답
- sk → teleskope: 발음 [k]를 그대로 k로 적은 함정으로 영어에서는 실제로 없는 철자다.
- st → telestope: stop과 섞어 만든 함정이며 실제로 없는 철자다.
- sp → telespope: 비슷한 자음 묶음으로 바꾼 함정이며 실제로 없는 철자다.
[어휘] telescope 망원경 · ring 고리 · Saturn 토성' WHERE e.exam_code = 'TP-PRACTICE-2026-SET05' AND q.order_no = 7 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ti|fraction', q.explanation = '정답: ti → fraction
근거: 빈칸은 a small ~ of the students(학생들 중 작은 ~) 구조의 명사 자리이므로 fraction(일부, 소수)이 맞다.
풀이: c 뒤의 [ʃən] 소리는 거의 항상 -tion(action, section)으로 쓴다. 따라서 frac 뒤에 ti를 넣는다.
헷갈리기 쉬운 답
- si → fracsion: [ʃən] 소리를 -sion으로 적은 함정이다. -sion 단어(decision 등)와 헷갈리지만 실제로 없는 철자다.
- ci → fraccion: 스페인어식 철자(fracción)와 비슷한 함정이며 영어에서는 실제로 없는 철자다.
- sh → fracshon: 소리 나는 대로 적은 철자로 실제로 없는 철자다.
[어휘] fraction 일부, 분수 · vote 투표하다 · election 선거' WHERE e.exam_code = 'TP-PRACTICE-2026-SET05' AND q.order_no = 8 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ie|glacier', q.explanation = '정답: ie → glacier
근거: 빈칸은 The 뒤 주어 명사 자리이고, 50년 동안 1킬로미터 가까이 줄어든 거대한 얼음덩어리이므로 glacier(빙하)다.
풀이: glacial(빙하의)과 같은 어근 glac-에 -ier가 붙어 gla-cier가 된다.
헷갈리기 쉬운 답
- ei → glaceir: ‘i before e’ 규칙을 거꾸로 적용한 함정으로 실제로 없는 철자다.
- ia → glaciar: 스페인어 철자(glaciar)와 같아 보이는 함정이며 영어에서는 실제로 없는 철자다.
- ea → glacear: clear 같은 -ear 철자와 헷갈리게 한 함정으로 실제로 없는 철자다.
[어휘] glacier 빙하 · shrink 줄어들다 (shrink-shrank-shrunk) · almost 거의' WHERE e.exam_code = 'TP-PRACTICE-2026-SET05' AND q.order_no = 9 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'iz|fertilizer', q.explanation = '정답: iz → fertilizer
근거: 빈칸은 spread의 목적어 명사 자리이고, 옥수수를 심기 전에 밭에 뿌리는 것이므로 fertilizer(비료)다.
풀이: fertile(비옥한) → fertilize(비옥하게 하다, -ize) → fertilizer(비료, -er)로 이어지므로 fertil 뒤에 iz를 넣는다.
헷갈리기 쉬운 답
- ez → fertilezer: -ize 동사 어미를 -eze로 잘못 적은 함정으로 실제로 없는 철자다.
- az → fertilazer: 모음을 a로 바꾼 함정이며 실제로 없는 철자다.
- ys → fertilyser: -yse(analyse) 어미를 흉내 낸 함정으로 실제로 없는 철자다.
[어휘] fertilizer 비료 · spread 뿌리다, 펴 바르다 · plant 심다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET05' AND q.order_no = 10 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ou|nervous', q.explanation = '정답: ou → nervous
근거: 빈칸은 felt 뒤 보어(형용사) 자리이고, 첫 영어 발표 전에 느끼는 감정이므로 nervous(긴장한)다.
풀이: nerve(신경) + 형용사 어미 -ous(famous, dangerous)이므로 nerv 뒤에 ou를 넣는다.
헷갈리기 쉬운 답
- io → nervios: 스페인어(nervios)와 비슷한 함정이며 영어에서는 실제로 없는 철자다.
- eu → nerveus: 프랑스어식 철자처럼 보이는 함정으로 실제로 없는 철자다.
- ue → nervues: 글자를 섞어 만든 철자로 실제로 없는 철자다.
[어휘] nervous 긴장한, 불안한 · nerve 신경 · speech 연설, 발표' WHERE e.exam_code = 'TP-PRACTICE-2026-SET05' AND q.order_no = 11 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'al|crystal', q.explanation = '정답: al → crystal
근거: 빈칸은 each 뒤 단수 주어 명사 자리이고, 소금이 물속에서 천천히 자라 정육면체를 이루는 것이므로 crystal(결정)이다.
풀이: 형용사 crystalline, 동사 crystallize에도 -al-이 보이므로 cryst 뒤에 al을 넣는다.
헷갈리기 쉬운 답
- el → crystel: 약한 모음을 e로 적은 함정으로 실제로 없는 철자다.
- le → crystle: -tle(little) 철자를 흉내 낸 함정이며 실제로 없는 철자다.
- il → crystil: 모음을 i로 바꾼 철자로 실제로 없는 철자다.
[어휘] crystal 결정(체), 수정 · cube 정육면체 · form 형성하다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET05' AND q.order_no = 12 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ag|voltage', q.explanation = '정답: ag → voltage
근거: 빈칸은 a low 뒤 명사 자리이고, 배터리가 공급하는 전기의 세기이므로 voltage(전압)다.
풀이: volt(볼트) + 명사 어미 -age(양·정도, 예: percentage)이므로 volt 뒤에 ag를 넣는다.
헷갈리기 쉬운 답
- ig → voltige: -age 어미를 -ige로 잘못 적은 함정으로 실제로 없는 철자다.
- eg → voltege: 모음을 e로 바꾼 함정이며 실제로 없는 철자다.
- ug → voltuge: 모음을 u로 바꾼 철자로 실제로 없는 철자다.
[어휘] voltage 전압 · supply 공급하다 · safe 안전한' WHERE e.exam_code = 'TP-PRACTICE-2026-SET05' AND q.order_no = 13 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'me|pigment', q.explanation = '정답: me → pigment
근거: 빈칸은 The red 뒤 주어 명사 자리이고, 물감에 붉은색을 내는 물질이므로 pigment(색소, 안료)다.
풀이: 명사 어미 -ment(movement, element)로 끝나므로 pig 뒤에 me를 넣는다.
헷갈리기 쉬운 답
- ma → pigmant: -ment 어미를 -mant로 잘못 적은 함정으로 실제로 없는 철자다.
- mi → pigmint: mint와 섞은 철자로 실제로 없는 철자다.
- ne → pignent: m을 n으로 바꾼 함정이며 실제로 없는 철자다.
[어휘] pigment 색소, 안료 · crushed 으깬 · insect 곤충' WHERE e.exam_code = 'TP-PRACTICE-2026-SET05' AND q.order_no = 14 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ro|electron', q.explanation = '정답: ro → electron
근거: 빈칸은 관사 An 뒤 주어 명사 자리이고, 음전하를 가진 입자이므로 electron(전자)이다.
풀이: electr(전기) + -on(입자 어미, proton·neutron과 같음)이므로 elect 뒤에 ro를 넣는다.
헷갈리기 쉬운 답
- ri → electrin: 모음을 i로 바꾼 함정으로 실제로 없는 철자다.
- re → electren: 모음을 e로 바꾼 함정이며 실제로 없는 철자다.
- ra → electran: 모음을 a로 바꾼 철자로 실제로 없는 철자다.
[어휘] electron 전자 · negative 음(−)의 · charge 전하' WHERE e.exam_code = 'TP-PRACTICE-2026-SET05' AND q.order_no = 15 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'an|mechanism', q.explanation = '정답: an → mechanism
근거: 빈칸은 the ~ that lets birds sense...(새가 ~을 감지하게 하는 ~) 구조의 명사 자리이므로 mechanism(작동 원리, 기제)이 맞다.
풀이: mechanic(정비공), mechanical(기계의)과 같은 어근 mechan-에 -ism이 붙은 형태이므로 mech 뒤에 an을 넣는다.
헷갈리기 쉬운 답
- en → mechenism: 약한 모음을 e로 적은 함정으로 실제로 없는 철자다.
- on → mechonism: 모음을 o로 바꾼 함정이며 실제로 없는 철자다.
- in → mechinism: machine의 i를 떠올리게 하는 함정으로 실제로 없는 철자다.
[어휘] mechanism 기제, 작동 원리 · sense 감지하다 · magnetic field 자기장' WHERE e.exam_code = 'TP-PRACTICE-2026-SET06' AND q.order_no = 1 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'un|communicate', q.explanation = '정답: un → communicate
근거: 빈칸은 to부정사(to ~) 뒤 동사원형 자리이고, 서로 소리를 주고받는 행동이므로 communicate(의사소통하다)다.
풀이: community(공동체), communication(의사소통)처럼 comm-un-이 이어지므로 comm 뒤에 un을 넣는다.
헷갈리기 쉬운 답
- um → commumicate: m을 한 번 더 쓴 함정으로 실제로 없는 철자다. comm 뒤에는 n이 온다.
- an → commanicate: command의 a와 헷갈리게 한 함정이며 실제로 없는 철자다.
- on → commonicate: common(흔한)과 섞은 철자로 실제로 없는 철자다.
[어휘] communicate 의사소통하다 · click 딸깍 소리 · whistle 휘파람 소리' WHERE e.exam_code = 'TP-PRACTICE-2026-SET06' AND q.order_no = 2 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'mi|similar', q.explanation = '정답: mi → similar
근거: 빈칸은 looked 뒤 보어(형용사) 자리이고, but 뒤의 different(다른)와 대조되므로 similar(비슷한)가 맞다.
풀이: similar는 si-mi-lar로 i가 두 번 반복된다. 명사 similarity에서도 같은 철자를 확인할 수 있다.
헷갈리기 쉬운 답
- me → simelar: 약한 모음을 e로 적은 함정으로 실제로 없는 철자다.
- mu → simular: simulate(모의 실험하다)와 헷갈리게 한 함정이며 실제로 없는 철자다.
- ni → sinilar: m을 n으로 바꾼 철자로 실제로 없는 철자다.
[어휘] similar 비슷한 · sample 표본 · chemical makeup 화학 구성' WHERE e.exam_code = 'TP-PRACTICE-2026-SET06' AND q.order_no = 3 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'en|essential', q.explanation = '정답: en → essential
근거: 빈칸은 be동사 is 뒤 보어(형용사) 자리이고, 건강에 꼭 필요하다는 뜻이므로 essential(필수적인)이다.
풀이: 명사 essence(본질)에 형용사 어미 -tial이 붙은 형태라 ess-en-tial로 en이 들어간다.
헷갈리기 쉬운 답
- an → essantial: 모음을 a로 적은 함정으로 실제로 없는 철자다.
- in → essintial: 모음을 i로 적은 함정이며 실제로 없는 철자다.
- un → essuntial: 모음을 u로 적은 철자로 실제로 없는 철자다.
[어휘] essential 필수적인 · essence 본질 · health 건강' WHERE e.exam_code = 'TP-PRACTICE-2026-SET06' AND q.order_no = 4 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'al|parallel', q.explanation = '정답: al → parallel
근거: 빈칸은 run 뒤에서 방향을 말하는 부사·형용사 자리이고 to each other(서로)와 함께 쓰여 parallel(평행하게)이 된다.
풀이: parallel은 par-al-lel로 a 다음에 l이 두 번, 다시 l이 한 번 온다. par 뒤에 al을 넣으면 된다.
헷갈리기 쉬운 답
- el → parellel: 첫 모음을 e로 적은 흔한 철자 실수로 실제로 없는 철자다.
- il → parillel: 모음을 i로 바꾼 함정이며 실제로 없는 철자다.
- ol → parollel: 모음을 o로 바꾼 철자로 실제로 없는 철자다.
[어휘] parallel 평행한, 평행하게 · run (길이) 뻗어 있다 · each other 서로' WHERE e.exam_code = 'TP-PRACTICE-2026-SET06' AND q.order_no = 5 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ur|occurrence', q.explanation = '정답: ur → occurrence
근거: 빈칸은 a rare 뒤 명사 자리이고, 4월의 폭설처럼 드물게 일어나는 일이므로 occurrence(발생, 일어나는 일)다.
풀이: 동사 occur(일어나다)에 -rence가 붙으면서 r이 두 번 겹친다(occur-rence). 그래서 occ 뒤에 ur을 넣는다.
헷갈리기 쉬운 답
- ar → occarence: 모음을 a로 바꾼 함정으로 실제로 없는 철자다.
- er → occerence: 약한 모음을 e로 적은 함정이며 실제로 없는 철자다.
- ou → occourence: ou로 적어 r이 하나 빠진 철자로 실제로 없는 철자다.
[어휘] occurrence 발생, 사건 · rare 드문 · region 지역' WHERE e.exam_code = 'TP-PRACTICE-2026-SET06' AND q.order_no = 6 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ic|identical', q.explanation = '정답: ic → identical
근거: 빈칸은 명사 jackets 앞 형용사 자리이고, 쌍둥이가 똑같은 옷을 입었다는 뜻이므로 identical(똑같은)이다.
풀이: identity(정체성), identify(확인하다)와 같은 어근 ident- 뒤에 형용사 어미 -ical이 붙는다.
헷갈리기 쉬운 답
- ec → identecal: 모음을 e로 적은 함정으로 실제로 없는 철자다.
- ac → identacal: 모음을 a로 적은 함정이며 실제로 없는 철자다.
- ik → identikal: c를 소리 나는 대로 k로 적은 철자로 실제로 없는 철자다.
[어휘] identical 똑같은 · twin 쌍둥이 · identity 정체성' WHERE e.exam_code = 'TP-PRACTICE-2026-SET06' AND q.order_no = 7 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'on|responsible', q.explanation = '정답: on → responsible
근거: 빈칸은 is 뒤 형용사 자리이고 be responsible for(~을 책임지다)라는 표현이 완성된다.
풀이: 동사 respond, 명사 response와 같은 어근 respon-이 들어가므로 resp 뒤에 on을 넣는다.
헷갈리기 쉬운 답
- an → respansible: 모음을 a로 적은 함정으로 실제로 없는 철자다.
- en → respensible: 모음을 e로 적은 함정이며 실제로 없는 철자다.
- un → respunsible: 모음을 u로 적은 철자로 실제로 없는 철자다.
[어휘] be responsible for ~을 책임지다 · bench 실험대 · after use 사용 후' WHERE e.exam_code = 'TP-PRACTICE-2026-SET06' AND q.order_no = 8 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ed|immediately', q.explanation = '정답: ed → immediately
근거: 빈칸은 takes effect를 꾸미는 부사 자리이고, 뒤에 from today(오늘부터)라고 했으므로 immediately(즉시)가 맞다.
풀이: im(아닌) + medi(중간) + -ate: 중간 단계 없이 곧바로라는 뜻이다. medium의 med를 떠올리면 ed가 들어감을 알 수 있다.
헷갈리기 쉬운 답
- id → immidiately: ‘미’ 소리를 i로 적은 흔한 철자 실수로 실제로 없는 철자다.
- ad → immadiately: 모음을 a로 바꾼 함정이며 실제로 없는 철자다.
- ud → immudiately: 모음을 u로 바꾼 철자로 실제로 없는 철자다.
[어휘] immediately 즉시 · take effect 효력이 생기다 · follow 따르다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET06' AND q.order_no = 9 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ic|typical', q.explanation = '정답: ic → typical
근거: 빈칸은 명사 day 앞 형용사 자리이고, 평소 하루를 말하므로 typical(전형적인, 보통의)이다.
풀이: type(유형)에서 e를 빼고 형용사 어미 -ical을 붙인 형태다. typ 뒤에 ic를 넣는다.
헷갈리기 쉬운 답
- ac → typacal: 모음을 a로 적은 함정으로 실제로 없는 철자다.
- ec → typecal: type의 e를 남긴 함정이며 실제로 없는 철자다.
- ik → typikal: c를 k로 적은 철자로 실제로 없는 철자다.
[어휘] typical 전형적인, 보통의 · visitor 방문객 · thousand 천' WHERE e.exam_code = 'TP-PRACTICE-2026-SET06' AND q.order_no = 10 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ic|significant', q.explanation = '정답: ic → significant
근거: 빈칸은 명사 difference 앞 형용사 자리이고 make a significant difference(상당한 차이를 만들다)라는 표현이 된다.
풀이: 동사 signify(의미하다)의 y가 i로 바뀌고 -cant가 붙어 signif-i-cant가 된다.
헷갈리기 쉬운 답
- ec → signifecant: 모음을 e로 적은 함정으로 실제로 없는 철자다.
- ac → signifacant: 모음을 a로 적은 함정이며 실제로 없는 철자다.
- is → signifisant: c를 소리 나는 대로 s로 적은 철자로 실제로 없는 철자다.
[어휘] significant 상당한, 중요한 · difference 차이 · signify 의미하다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET06' AND q.order_no = 11 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'er|numerous', q.explanation = '정답: er → numerous
근거: 빈칸은 복수 명사 articles 앞 형용사 자리이고, 많은 논문을 썼다는 뜻이므로 numerous(수많은)다.
풀이: number(수), numeral(숫자)과 같은 어근 numer-에 -ous가 붙은 형태이므로 num 뒤에 er을 넣는다.
헷갈리기 쉬운 답
- or → numorous: humorous(재미있는)의 철자와 헷갈리게 한 함정으로 실제로 없는 철자다.
- ar → numarous: 모음을 a로 적은 함정이며 실제로 없는 철자다.
- ur → numurous: 모음을 u로 적은 철자로 실제로 없는 철자다.
[어휘] numerous 수많은 · article 논문, 기사 · pollution 오염' WHERE e.exam_code = 'TP-PRACTICE-2026-SET06' AND q.order_no = 12 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'er|preference', q.explanation = '정답: er → preference
근거: 빈칸은 a clear 뒤 명사 자리이고 a preference for ~(~에 대한 선호)라는 표현이 된다.
풀이: 동사 prefer(선호하다)에 명사 어미 -ence가 붙은 형태다. prefer-ence이므로 pref 뒤에 er을 넣는다.
헷갈리기 쉬운 답
- ar → prefarence: 모음을 a로 적은 함정으로 실제로 없는 철자다.
- ir → prefirence: 모음을 i로 적은 함정이며 실제로 없는 철자다.
- re → prefreence: 글자 순서를 뒤집은 철자로 실제로 없는 철자다.
[어휘] preference 선호 · prefer 선호하다 · clear 분명한' WHERE e.exam_code = 'TP-PRACTICE-2026-SET06' AND q.order_no = 13 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ut|compute', q.explanation = '정답: ut → compute
근거: 빈칸은 조동사 can 뒤 동사원형 자리이고, 목적어 the area of any circle(원의 넓이)를 받으므로 compute(계산하다)다.
풀이: computer(컴퓨터)가 ‘계산하는 기계’라는 점을 떠올리면 comp 뒤에 ut가 들어감을 알 수 있다.
헷갈리기 쉬운 답
- os → compose: 실제 단어(작곡하다, 구성하다)지만 ‘원의 넓이를 ~하다’라는 문맥에 맞지 않는다. 진짜 단어를 이용한 함정이다.
- et → compete: 실제 단어(경쟁하다)지만 자동사라 목적어 the area를 바로 받을 수 없고 뜻도 맞지 않는다.
- ot → compote: 실제 단어(과일 조림)지만 명사라서 조동사 can 뒤 동사 자리에 올 수 없다.
[어휘] compute 계산하다 · area 넓이 · circle 원' WHERE e.exam_code = 'TP-PRACTICE-2026-SET06' AND q.order_no = 14 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'st|history', q.explanation = '정답: st → history
근거: 빈칸은 tells the ~ of the city(도시의 ~를 들려준다) 구조의 명사 자리이므로 history(역사)다.
풀이: story(이야기)가 그대로 들어 있는 단어다(hi-story). 그래서 hi 뒤에 st를 넣는다.
헷갈리기 쉬운 답
- ts → hitsory: 글자 순서를 뒤집은 함정으로 실제로 없는 철자다.
- sc → hiscory: st를 비슷한 자음 묶음으로 바꾼 함정이며 실제로 없는 철자다.
- ss → hissory: s를 두 번 쓴 철자로 실제로 없는 철자다.
[어휘] history 역사 · museum 박물관 · earliest 가장 이른' WHERE e.exam_code = 'TP-PRACTICE-2026-SET06' AND q.order_no = 15 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'du|pendulum', q.explanation = '정답: du → pendulum
근거: pendulum은 명사로 ''시계추, 진자''라는 뜻이다. pend(매달리다)에서 나온 말로 pending, suspend와 뿌리가 같다.
풀이: 발음은 [pén-dʒə-ləm]이라 가운데 모음이 약하게 들려 철자를 헷갈리기 쉽다. 정확한 철자는 pen-du-lum이며, u가 두 번 들어간다는 점을 기억하면 된다.
헷갈리기 쉬운 답
- de → pendelum: 약하게 들리는 모음을 e로 적은 흔한 철자 실수로, 실제 영어 단어가 아니다.
- da → pendalum: 가운데 모음을 a로 쓴 잘못된 철자다. 발음이 비슷해 고르기 쉬운 함정이다.
- do → pendolum: 이탈리아어 pendolo와 비슷해 보이지만 영어 철자는 pendulum이다.
[어휘] pendulum 시계추, 진자 · pending 미결의 · suspend 매달다, 중단하다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET07' AND q.order_no = 1 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'il|guild', q.explanation = '정답: il → guild
근거: guild는 명사로 ''(중세의) 동업 조합, 길드''라는 뜻이다. 발음은 [gɪld]로 gild(금박을 입히다)와 같다.
풀이: g 뒤에 소리 나지 않는 u가 붙고 그 뒤에 i가 오는 철자(gu-il-d)다. guitar, guide처럼 gu로 시작해 g 소리를 단단하게 만드는 철자 규칙을 떠올리면 된다.
헷갈리기 쉬운 답
- li → gulid: i와 l의 순서를 뒤바꾼 철자로, 실제 단어가 아니다.
- el → gueld: 모음을 e로 바꾼 잘못된 철자다. guild는 [ɪ] 소리이므로 i를 써야 한다.
- ie → guied: l이 빠지고 모음만 두 개 들어간 형태로, 영어 단어가 되지 않는다.
[어휘] guild 동업 조합, 길드 · gild 금박을 입히다 · craft 수공예' WHERE e.exam_code = 'TP-PRACTICE-2026-SET07' AND q.order_no = 2 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'gr|mangrove', q.explanation = '정답: gr → mangrove
근거: mangrove는 명사로 ''맹그로브(열대 해안의 소금물에 강한 나무)''라는 뜻이다. grove(작은 숲)가 들어 있는 단어다.
풀이: man + grove로 나누어 기억하면 쉽다. 가운데 빈칸에는 grove의 첫 두 글자 gr이 들어간다.
헷갈리기 쉬운 답
- gl → manglove: glove(장갑)를 떠올려 고르기 쉬운 함정이지만 실제 단어가 아니다.
- rg → manrgove: g와 r의 순서를 바꾼 철자로, 영어에 없는 형태다.
- dr → mandrove: 발음이 비슷한 dr을 넣은 잘못된 철자로, 실제 단어가 아니다.
[어휘] mangrove 맹그로브 · grove 작은 숲 · coastal 해안의' WHERE e.exam_code = 'TP-PRACTICE-2026-SET07' AND q.order_no = 3 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ci|decipher', q.explanation = '정답: ci → decipher
근거: decipher는 동사로 ''(암호·글씨를) 해독하다''라는 뜻이다. de(풀다) + cipher(암호)로 이루어져 있다.
풀이: [s] 소리가 나지만 철자는 s가 아니라 c다. cipher(암호)의 철자를 그대로 살려 de-ci-pher로 쓴다.
헷갈리기 쉬운 답
- si → desipher: 소리 나는 대로 s를 쓴 흔한 철자 실수로, 실제 단어가 아니다.
- sc → descpher: 모음 i가 빠져 발음할 수 없는 형태가 되며 영어 단어가 아니다.
- ce → decepher: 모음을 e로 바꾼 잘못된 철자다. cipher의 i를 유지해야 한다.
[어휘] decipher 해독하다 · cipher 암호 · script 문자, 글자' WHERE e.exam_code = 'TP-PRACTICE-2026-SET07' AND q.order_no = 4 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ca|circadian', q.explanation = '정답: ca → circadian
근거: circadian은 형용사로 ''약 24시간 주기의, 생체 리듬의''라는 뜻이다. 라틴어 circa(약) + dies(하루)에서 왔다.
풀이: [k] 소리지만 철자는 c다. circa(약, 대략)의 철자를 기억하면 cir-ca-dian이 바로 나온다.
헷갈리기 쉬운 답
- ka → cirkadian: 소리 나는 대로 k를 쓴 철자 실수다. 라틴어에서 온 이 단어는 c를 쓴다.
- ce → circedian: 모음을 e로 바꾼 형태로, 실제 단어가 아니다. ce는 [s] 소리가 나서 발음도 달라진다.
- co → circodian: 가운데 모음을 o로 쓴 잘못된 철자다. circa의 a를 살려야 한다.
[어휘] circadian 생체 리듬의 · rhythm 리듬, 주기 · cycle 주기' WHERE e.exam_code = 'TP-PRACTICE-2026-SET07' AND q.order_no = 5 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'th|rhythm', q.explanation = '정답: th → rhythm
근거: rhythm은 명사로 ''리듬, 주기''라는 뜻이다. 모음 글자 없이 th와 m으로 끝나는 특이한 철자다.
풀이: rhy-th-m으로, [ð] 소리를 내는 th가 들어간다. rh로 시작하고 y가 모음 역할을 한다는 점까지 함께 외워 두자.
헷갈리기 쉬운 답
- ht → rhyhtm: t와 h의 순서를 바꾼 흔한 철자 실수로, 실제 단어가 아니다.
- mt → rhymtm: m이 두 번 들어가 발음이 되지 않는 형태다. rhyme(운)과 헷갈린 함정이다.
- te → rhytem: 소리 나는 대로 모음 e를 넣은 형태로, 영어 단어가 아니다.
[어휘] rhythm 리듬, 주기 · rhyme 운, 각운 · circadian rhythm 생체 리듬' WHERE e.exam_code = 'TP-PRACTICE-2026-SET07' AND q.order_no = 6 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ri|barrier', q.explanation = '정답: ri → barrier
근거: barrier는 명사로 ''장벽, 장애물''이라는 뜻이다. bar(막대, 가로막다)에서 나온 말이다.
풀이: bar-ri-er로 r이 두 번(rr) 이어지고 그 뒤에 i가 온다. 동사 bar(가로막다) + -rier로 기억하면 된다.
헷갈리기 쉬운 답
- re → barreer: e가 두 번 들어간 잘못된 철자로, 실제 단어가 아니다.
- ie → barieer: r이 하나만 남고 모음이 셋 겹쳐 영어에 없는 형태가 된다.
- ry → barryer: i 대신 y를 쓴 철자로, 실제 단어가 아니다.
[어휘] barrier 장벽, 장애물 · bar 가로막다 · coastal barrier 해안 방벽' WHERE e.exam_code = 'TP-PRACTICE-2026-SET07' AND q.order_no = 7 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ev|medieval', q.explanation = '정답: ev → medieval
근거: medieval은 형용사로 ''중세의''라는 뜻이다. medi(중간) + ev(시대) + al로 이루어져 있다.
풀이: 발음 [mèd-i-í-vəl] 때문에 철자를 헷갈리기 쉽다. medi 다음에 e, v가 와서 medi-ev-al이 된다.
헷갈리기 쉬운 답
- ve → mediveal: e와 v의 순서가 뒤바뀐 철자로, 실제 영어 단어가 아니다.
- av → mediaval: 모음을 a로 쓴 철자 실수다. middle age를 떠올려 고르기 쉽지만 틀린 철자다.
- ei → medieial: 자음 v가 빠져 발음할 수 없는 형태가 되며 영어 단어가 아니다.
[어휘] medieval 중세의 · guild 동업 조합 · era 시대' WHERE e.exam_code = 'TP-PRACTICE-2026-SET07' AND q.order_no = 8 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'as|coastal', q.explanation = '정답: as → coastal
근거: coastal은 형용사로 ''해안의''라는 뜻이다. 명사 coast(해안)에 형용사 어미 -al이 붙었다.
풀이: coast의 철자(c-o-a-s-t)를 그대로 살린 뒤 -al을 붙이므로 co-as-tal이다. 기본 단어의 철자를 먼저 떠올리는 것이 요령이다.
헷갈리기 쉬운 답
- us → coustal: 모음을 u로 바꾼 잘못된 철자로, 실제 단어가 아니다.
- st → costtal: a가 빠지고 t가 두 번 들어간 형태다. cost(비용)와 헷갈린 함정이다.
- ss → cosstal: s를 두 번 쓴 철자 실수로, 영어 단어가 되지 않는다.
[어휘] coastal 해안의 · coast 해안 · shoreline 해안선' WHERE e.exam_code = 'TP-PRACTICE-2026-SET07' AND q.order_no = 9 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'nt|maintain', q.explanation = '정답: nt → maintain
근거: maintain은 동사로 ''유지하다; 주장하다''라는 뜻이다. 명사형은 maintenance(유지, 관리)다.
풀이: main + tain으로 나누면 쉽다. 빈칸에는 main의 끝 n과 tain의 첫 t가 이어진 nt가 들어간다.
헷갈리기 쉬운 답
- nn → mainnain: n을 두 번 쓴 형태로, 실제 단어가 아니다.
- nd → maindain: 발음이 비슷한 d를 넣은 철자 실수로, 영어 단어가 아니다.
- tn → maitnain: n과 t의 순서를 뒤바꾼 형태로, 발음조차 어렵다.
[어휘] maintain 유지하다 · maintenance 유지, 관리 · contain 포함하다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET07' AND q.order_no = 10 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'si|fossil', q.explanation = '정답: si → fossil
근거: fossil은 명사로 ''화석''이라는 뜻이다. 발음은 [fá-səl]로 둘째 모음이 약하게 들린다.
풀이: fos-si-l로 s가 두 번(ss) 이어지고 그 뒤에 i가 온다. 약한 모음 때문에 e나 a로 쓰기 쉬우니 주의한다.
헷갈리기 쉬운 답
- se → fossel: 약한 모음을 e로 쓴 흔한 철자 실수로, 실제 단어가 아니다.
- sa → fossal: 모음을 a로 쓴 잘못된 철자다. 발음이 비슷해 헷갈리는 함정이다.
- ci → foscil: 둘째 s를 c로 바꾼 형태로, 영어 단어가 아니다.
[어휘] fossil 화석 · fossil fuel 화석 연료 · sediment 퇴적물' WHERE e.exam_code = 'TP-PRACTICE-2026-SET07' AND q.order_no = 11 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'gi|register', q.explanation = '정답: gi → register
근거: register는 동사·명사로 ''등록하다; 등록부''라는 뜻이다. registrar(학적 담당관), registration(등록)과 같은 뿌리다.
풀이: [dʒ] 소리지만 철자는 g다. re-gi-ster로, registrar·registration에서도 똑같이 gi를 쓴다.
헷갈리기 쉬운 답
- ji → rejister: 소리 나는 대로 j를 쓴 철자 실수로, 실제 단어가 아니다.
- ge → regester: 모음을 e로 바꾼 잘못된 철자다. 발음이 비슷해 헷갈리기 쉽다.
- gy → regyster: i 대신 y를 쓴 형태로, 영어 단어가 아니다.
[어휘] register 등록하다 · registrar 학적 담당관 · registration 등록' WHERE e.exam_code = 'TP-PRACTICE-2026-SET07' AND q.order_no = 12 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'na|seminar', q.explanation = '정답: na → seminar
근거: seminar는 명사로 ''세미나, 토론식 수업''이라는 뜻이다. 끝이 -ar로 끝나는 명사다.
풀이: semi-na-r로, 마지막 음절의 모음은 a다. -er이나 -or로 끝나는 명사(teacher, actor)와 헷갈리지 않도록 주의한다.
헷갈리기 쉬운 답
- ne → seminer: -er로 끝나는 명사처럼 쓴 철자 실수로, 실제 단어가 아니다.
- no → seminor: -or로 끝나는 형태로, minor(부전공)와 헷갈린 함정이다.
- an → semianr: r 앞에 n이 끼어 발음할 수 없는 형태가 되며, 영어 단어가 아니다.
[어휘] seminar 세미나 · minor 부전공 · discussion 토론' WHERE e.exam_code = 'TP-PRACTICE-2026-SET07' AND q.order_no = 13 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'du|schedule', q.explanation = '정답: du → schedule
근거: schedule은 명사·동사로 ''일정; 일정을 잡다''라는 뜻이다. 발음은 [skédʒu:l]이다.
풀이: [dʒu] 소리가 나지만 철자는 du다. sche-du-le로, module·procedure처럼 du가 [dʒu]로 소리 나는 단어와 같다.
헷갈리기 쉬운 답
- de → schedele: 모음을 e로 쓴 잘못된 철자로, 실제 단어가 아니다.
- ju → schejule: 소리 나는 대로 j를 쓴 철자 실수다. 영어 단어가 아니다.
- da → schedale: 모음을 a로 바꾼 형태로, 실제 단어가 아니다.
[어휘] schedule 일정 · timetable 시간표 · reschedule 일정을 다시 잡다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET07' AND q.order_no = 14 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'lo|envelope', q.explanation = '정답: lo → envelope
근거: envelope는 명사로 ''봉투''라는 뜻이다. 동사 envelop(감싸다)에 e가 붙은 형태처럼 보이지만 별개의 단어다.
풀이: enve-lo-pe로, 가운데 모음은 o다. 동사 envelop의 철자(e-n-v-e-l-o-p)를 떠올리면 o가 들어간다는 것을 알 수 있다.
헷갈리기 쉬운 답
- la → envelape: 모음을 a로 쓴 잘못된 철자로, 실제 단어가 아니다.
- le → envelepe: e가 세 번 반복된 형태로, 영어 단어가 아니다.
- lu → envelupe: 모음을 u로 바꾼 철자 실수로, 실제 단어가 아니다.
[어휘] envelope 봉투 · envelop 감싸다 · mail 우편' WHERE e.exam_code = 'TP-PRACTICE-2026-SET07' AND q.order_no = 15 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'th|methylation', q.explanation = '정답: th → methylation
근거: methylation은 명사로 ''메틸화''(DNA에 메틸기라는 작은 화학 표지가 붙는 것)라는 뜻이다. methyl(메틸기) + -ation으로 이루어져 있다.
풀이: methyl의 철자(m-e-t-h-y-l)를 떠올리면 빈칸에 th가 들어간다는 것을 알 수 있다. [θ] 소리를 내는 th다.
헷갈리기 쉬운 답
- ht → mehtylation: t와 h의 순서를 뒤바꾼 철자로, 실제 단어가 아니다.
- tt → mettylation: t를 두 번 쓴 형태로, h가 빠져 영어 단어가 되지 않는다.
- dh → medhylation: [θ] 소리를 d로 착각한 철자 실수로, 실제 단어가 아니다.
[어휘] methylation 메틸화 · methyl group 메틸기 · gene 유전자' WHERE e.exam_code = 'TP-PRACTICE-2026-SET08' AND q.order_no = 1 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'rc|scarcity', q.explanation = '정답: rc → scarcity
근거: scarcity는 명사로 ''부족, 희소성''이라는 뜻이다. 형용사 scarce(부족한)에 -ity가 붙은 형태다.
풀이: scarce의 철자(s-c-a-r-c-e)에서 e를 빼고 -ity를 붙이므로 sca-rc-ity다. [s] 소리가 나지만 철자는 c라는 점이 핵심이다.
헷갈리기 쉬운 답
- rs → scarsity: 소리 나는 대로 s를 쓴 흔한 철자 실수다. scarce의 c를 살려야 한다.
- rk → scarkity: c를 k로 바꾼 형태로, 실제 단어가 아니다.
- ss → scassity: r이 빠지고 s가 두 번 들어간 형태로, 영어 단어가 아니다.
[어휘] scarcity 희소성, 부족 · scarce 부족한 · supply 공급' WHERE e.exam_code = 'TP-PRACTICE-2026-SET08' AND q.order_no = 2 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'no|monopoly', q.explanation = '정답: no → monopoly
근거: monopoly는 명사로 ''독점''이라는 뜻이다. mono(하나) + poly(팔다)에서 왔다.
풀이: mono-(하나의)라는 접두사를 그대로 살려 mo-no-poly로 쓴다. monotone, monologue처럼 mono-가 들어간 단어를 떠올리면 쉽다.
헷갈리기 쉬운 답
- na → monapoly: 약하게 들리는 모음을 a로 쓴 철자 실수로, 실제 단어가 아니다.
- ne → monepoly: 모음을 e로 바꾼 형태로, mono-라는 접두사의 철자가 깨진다.
- on → moonpoly: o가 두 번 이어져 moon(달)처럼 보이는 형태로, 영어 단어가 아니다.
[어휘] monopoly 독점 · syndicate 기업 연합 · competition 경쟁' WHERE e.exam_code = 'TP-PRACTICE-2026-SET08' AND q.order_no = 3 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ge|epigenetic', q.explanation = '정답: ge → epigenetic
근거: epigenetic은 형용사로 ''후성유전학의''(유전자 서열은 그대로 두고 유전자 작동을 조절하는)라는 뜻이다. epi(위에) + genetic(유전의)이다.
풀이: genetic(유전의)의 철자를 그대로 살려 epi-ge-netic으로 쓴다. [dʒ] 소리지만 철자는 g다.
헷갈리기 쉬운 답
- je → epijenetic: 소리 나는 대로 j를 쓴 철자 실수로, 실제 단어가 아니다.
- gi → epiginetic: 모음을 i로 바꾼 형태로, genetic의 철자가 깨진다.
- gh → epighnetic: 모음이 없어 발음할 수 없는 형태로, 영어 단어가 아니다.
[어휘] epigenetic 후성유전학의 · genetic 유전의 · regulation 조절' WHERE e.exam_code = 'TP-PRACTICE-2026-SET08' AND q.order_no = 4 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'it|sanitation', q.explanation = '정답: it → sanitation
근거: sanitation은 명사로 ''위생 (시설), 하수 처리''라는 뜻이다. sanitary(위생의)와 같은 뿌리다.
풀이: sanitary의 철자(s-a-n-i-t-a-r-y)를 떠올리면 san 다음에 i, t가 와서 san-it-ation이 된다.
헷갈리기 쉬운 답
- ti → santiation: i와 t의 순서를 바꾼 형태로, 실제 단어가 아니다.
- et → sanetation: 모음을 e로 쓴 철자 실수로, 영어 단어가 아니다.
- at → sanatation: 약한 모음을 a로 쓴 매우 흔한 철자 실수다. sanitary의 i를 기억해야 한다.
[어휘] sanitation 위생, 하수 처리 · sewer 하수도 · public health 공중 보건' WHERE e.exam_code = 'TP-PRACTICE-2026-SET08' AND q.order_no = 5 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ss|recession', q.explanation = '정답: ss → recession
근거: recession은 명사로 ''경기 후퇴, 불황''이라는 뜻이다. 동사 recede(물러나다)에서 나온 말이다.
풀이: recede → recess → recession으로, -ssion 형태가 된다. [ʃ] 소리를 내지만 철자는 ss + ion이다(discussion, profession과 같은 형태).
헷갈리기 쉬운 답
- sh → receshion: [ʃ] 소리를 그대로 sh로 쓴 철자 실수로, 실제 단어가 아니다.
- si → recesiion: i가 두 번 겹쳐 영어에 없는 형태가 된다.
- ti → recetiion: -tion과 헷갈린 형태로, i가 겹쳐 실제 단어가 아니다.
[어휘] recession 경기 후퇴 · recede 물러나다 · economy 경제' WHERE e.exam_code = 'TP-PRACTICE-2026-SET08' AND q.order_no = 6 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'bo|rebound', q.explanation = '정답: bo → rebound
근거: rebound는 동사·명사로 ''되튀다, 다시 회복하다; 반등''이라는 뜻이다. re(다시) + bound(튀다)다.
풀이: bound(튀어 오르다)의 철자를 살려 re-bo-und로 쓴다. 지문에 나오는 isostatic rebound(지각의 반발 융기)도 같은 단어다.
헷갈리기 쉬운 답
- ba → rebaund: ou를 au로 바꾼 철자 실수로, 실제 단어가 아니다.
- bu → rebuund: u가 두 번 겹쳐 영어에 없는 형태가 된다.
- po → repound: b를 p로 바꾼 형태로, 실제 단어가 아니다.
[어휘] rebound 반등, 되튀다 · bound 튀어 오르다 · recover 회복하다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET08' AND q.order_no = 7 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ci|glacier', q.explanation = '정답: ci → glacier
근거: glacier는 명사로 ''빙하''라는 뜻이다. glacial(빙하의)과 같은 뿌리다.
풀이: [ʃ] 또는 [s] 소리가 나지만 철자는 c다. glacial의 c를 떠올리면 gla-ci-er로 쓸 수 있다.
헷갈리기 쉬운 답
- si → glasier: 소리 나는 대로 s를 쓴 철자 실수로, 실제 단어가 아니다.
- ce → glaceer: e가 두 번 이어져 영어에 없는 형태가 된다.
- ze → glazeer: e가 겹친 형태로 실제 단어가 아니다. glaze(유약)를 떠올리게 하는 함정이다.
[어휘] glacier 빙하 · glacial 빙하의 · ice sheet 빙상' WHERE e.exam_code = 'TP-PRACTICE-2026-SET08' AND q.order_no = 8 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'sc|manuscript', q.explanation = '정답: sc → manuscript
근거: manuscript는 명사로 ''원고, 필사본''이라는 뜻이다. manu(손) + script(쓰다)로, 원래 ''손으로 쓴 것''이다.
풀이: script(대본, 문자)의 철자를 그대로 살려 manu-sc-ript로 쓴다. description, prescription도 같은 -script- 뿌리다.
헷갈리기 쉬운 답
- sk → manuskript: 독일어식 철자로, 영어에서는 c를 쓴다.
- cs → manucsript: s와 c의 순서를 바꾼 형태로, 실제 단어가 아니다.
- ss → manussript: s를 두 번 쓴 철자 실수로, 영어 단어가 아니다.
[어휘] manuscript 원고 · script 문자, 대본 · referee (논문) 심사자' WHERE e.exam_code = 'TP-PRACTICE-2026-SET08' AND q.order_no = 9 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'on|anonymous', q.explanation = '정답: on → anonymous
근거: anonymous는 형용사로 ''익명의, 이름을 밝히지 않은''이라는 뜻이다. an(없는) + onym(이름)에서 왔다.
풀이: an + onym + ous로 나누어 보면 빈칸에 on이 들어간다. synonym(동의어), antonym(반의어)의 -onym-과 같은 뿌리다.
헷갈리기 쉬운 답
- no → annoymous: n이 두 번 이어지는 형태로, annoy(짜증 나게 하다)를 떠올리게 하는 함정이다.
- an → ananymous: 모음을 a로 쓴 형태로, 실제 단어가 아니다.
- ni → anniymous: i가 겹쳐 발음이 어색한 형태로, 영어 단어가 아니다.
[어휘] anonymous 익명의 · synonym 동의어 · review 심사' WHERE e.exam_code = 'TP-PRACTICE-2026-SET08' AND q.order_no = 10 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'vi|revision', q.explanation = '정답: vi → revision
근거: revision은 명사로 ''수정, 개정''이라는 뜻이다. 동사 revise(수정하다)의 명사형이다.
풀이: revise의 e를 빼고 -ion을 붙여 re-vi-sion이 된다. division, vision처럼 -vision으로 끝나는 단어와 같은 형태다.
헷갈리기 쉬운 답
- va → revasion: 모음을 a로 바꾼 형태로, 실제 단어가 아니다.
- ve → revesion: 모음을 e로 쓴 철자 실수로, revise의 i가 사라진다.
- iv → reivsion: i와 v의 순서를 뒤바꾼 형태로, 영어 단어가 아니다.
[어휘] revision 수정 · revise 수정하다 · draft 초안' WHERE e.exam_code = 'TP-PRACTICE-2026-SET08' AND q.order_no = 11 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'pi|empirical', q.explanation = '정답: pi → empirical
근거: empirical은 형용사로 ''경험적인, 실증적인''(관찰과 실험에 근거한)이라는 뜻이다.
풀이: em-pi-rical로, p 다음 모음은 i다. 발음 [ɪm-pír-ɪ-kəl]의 강세 모음이 [í]라는 점을 떠올리면 된다.
헷갈리기 쉬운 답
- pe → emperical: 매우 흔한 철자 실수다. emperor(황제)를 떠올리게 하지만 empirical은 i를 쓴다.
- pa → emparical: 모음을 a로 쓴 형태로, 실제 단어가 아니다.
- pr → emprrical: r이 두 번 겹치고 모음이 없어 발음할 수 없는 형태다.
[어휘] empirical 경험적인 · evidence 증거 · data 자료' WHERE e.exam_code = 'TP-PRACTICE-2026-SET08' AND q.order_no = 12 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'pr|unprecedented', q.explanation = '정답: pr → unprecedented
근거: unprecedented는 형용사로 ''전례 없는''이라는 뜻이다. un(아닌) + precedent(전례) + ed다.
풀이: precedent(전례)의 철자를 살려 un-pr-ecedented로 쓴다. precede(앞서다)를 떠올리면 pr이 들어간다는 것을 알 수 있다.
헷갈리기 쉬운 답
- pe → unpeecedented: e가 겹쳐 precedent의 r이 사라진 형태로, 실제 단어가 아니다.
- rp → unrpecedented: p와 r의 순서를 뒤바꾼 형태로, 영어 단어가 아니다.
- br → unbrecedented: p를 b로 바꾼 철자 실수로, 실제 단어가 아니다.
[어휘] unprecedented 전례 없는 · precedent 전례 · precede 앞서다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET08' AND q.order_no = 13 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ra|arbitrage', q.explanation = '정답: ra → arbitrage
근거: arbitrage는 명사로 ''차익 거래''(같은 물건을 싼 곳에서 사서 비싼 곳에 파는 것)라는 뜻이다.
풀이: arbit 다음에 r, a가 와서 arbit-ra-ge가 된다. 끝이 -rage로 끝나므로 [rɑ:ʒ] 소리를 떠올리면 된다.
헷갈리기 쉬운 답
- ar → arbitarge: r과 a의 순서를 바꾼 형태로, 실제 단어가 아니다.
- re → arbitrege: 모음을 e로 쓴 철자 실수로, 영어 단어가 아니다.
- ri → arbitrige: 모음을 i로 쓴 형태로, 실제 단어가 아니다.
[어휘] arbitrage 차익 거래 · price 가격 · market 시장' WHERE e.exam_code = 'TP-PRACTICE-2026-SET08' AND q.order_no = 14 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'al|catalyst', q.explanation = '정답: al → catalyst
근거: catalyst는 명사로 ''촉매; (변화의) 계기''라는 뜻이다. 동사형은 catalyze(촉매 작용을 하다)다.
풀이: cat-al-yst로, 가운데 모음은 a다. catalog(목록)처럼 cata-로 시작하는 단어를 떠올리면 된다.
헷갈리기 쉬운 답
- el → catelyst: 약한 모음을 e로 쓴 철자 실수로, 실제 단어가 아니다.
- il → catilyst: 모음을 i로 바꾼 형태로, 영어 단어가 아니다.
- la → catlayst: a와 l의 순서를 바꾼 형태로, 실제 단어가 아니다.
[어휘] catalyst 촉매, 계기 · catalyze 촉매 작용을 하다 · reaction 반응' WHERE e.exam_code = 'TP-PRACTICE-2026-SET08' AND q.order_no = 15 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'nisms|organisms', q.explanation = '정답: nisms → organisms
근거: organisms — 형용사 Tiny 뒤, 동사 consume 앞의 주어 자리이므로 복수 명사가 필요하다. 당을 먹고 분해하는 ''작은 생물(유기체)''이라는 뜻이 발효 설명과 맞는다.
풀이: 빈칸 뒤 consume에 -s가 없으므로 주어는 복수 명사여야 한다. 복수 명사 후보는 organists와 organisms인데, 당을 먹어 산·가스로 바꾸는 것은 음악가가 아니라 미생물이므로 organisms가 맞다.
헷갈리기 쉬운 답
- organists(오르간 연주자들) — 복수 명사라 문법 자리는 맞지만, 당을 분해하는 주체가 음악가일 수는 없다. 형태만 맞고 의미가 틀린 함정이다.
- organized(조직된) — 형용사·과거분사라서 Tiny 뒤 주어 명사 자리를 채우지 못하고, 문장에 주어가 사라진다.
- organizes(조직하다) — 3인칭 단수 동사라서 주어 자리에 올 수 없고, 바로 뒤에 동사 consume이 이미 있다.
[어휘] fermentation 발효 · organism 생물, 유기체 · consume 먹다, 소비하다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET09' AND q.order_no = 1 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ural|natural', q.explanation = '정답: ural → natural
근거: natural — 명사 sugars 앞에서 그것을 꾸미는 형용사 자리다. natural sugars는 ''천연 당''이라는 뜻이다.
풀이: 빈칸 뒤에 명사 sugars가 바로 오므로 명사를 꾸미는 형용사가 필요하다. 보기 중 형용사는 natural뿐이다.
헷갈리기 쉬운 답
- nations(국가들) — 명사라서 "nations sugars"처럼 명사 두 개가 어색하게 붙고, 국가가 당을 꾸민다는 의미도 통하지 않는다.
- natives(원주민들, 토종 생물) — 명사 복수형이라 sugars 앞 형용사 자리에 맞지 않는다. native(형용사)라면 가능하겠지만 -s가 붙어 명사가 된다.
- natures(본성들) — 명사 복수형이라 sugars를 꾸밀 수 없고 ''본성 당''이라는 말도 성립하지 않는다.
[어휘] natural 천연의 · sugar 당, 설탕 · native 토종의, 원주민' WHERE e.exam_code = 'TP-PRACTICE-2026-SET09' AND q.order_no = 2 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'nd|and', q.explanation = '정답: nd → and
근거: and — consume ... sugars와 gradually decompose them을 이어 주는 접속사 자리다. 두 동사(consume, decompose)가 같은 주어 organisms를 공유한다.
풀이: 빈칸 뒤에 부사 gradually와 동사원형 decompose가 오므로, 앞의 동사 consume과 병렬로 연결하는 and가 필요하다.
헷갈리기 쉬운 답
- are — be동사 뒤에는 동사원형 decompose가 올 수 없다(are decomposed나 are decomposing이어야 함). 문법 함정이다.
- all(모두) — 넣으면 consume ... sugars 뒤에 동사 decompose가 접속사 없이 또 이어져 한 문장에 동사가 두 개인 비문이 된다.
- any — 한정사라서 뒤에 명사가 와야 하는데 부사 gradually가 와 문장이 이어지지 않는다.
[어휘] gradually 서서히 · decompose 분해하다 · parallel 병렬' WHERE e.exam_code = 'TP-PRACTICE-2026-SET09' AND q.order_no = 3 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'mpose|decompose', q.explanation = '정답: mpose → decompose
근거: decompose — consume과 and로 병렬된 현재형 동사 자리이며 목적어 them(당)을 받는다. ''당을 산·가스·알코올로 분해한다''는 발효의 핵심 과정이다.
풀이: 앞의 consume이 현재형이므로 병렬되는 동사도 현재형 원형이어야 한다. 뒤의 into acids와 이어져 ''~로 분해하다(decompose A into B)''가 된다.
헷갈리기 쉬운 답
- decorated(장식했다) — 과거형이라 현재형 consume과 시제가 어긋나고, ''당을 산으로 장식했다''는 의미도 통하지 않는다.
- decoupled(분리했다) — 과거형이라 병렬 구조와 시제가 맞지 않고, decouple A into B라는 표현도 쓰지 않는다.
- decoction(달인 즙) — 명사라서 부사 gradually 뒤 동사 자리에 올 수 없다.
[어휘] decompose 분해하다 · acid 산 · alcohol 알코올' WHERE e.exam_code = 'TP-PRACTICE-2026-SET09' AND q.order_no = 4 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'to|into', q.explanation = '정답: to → into
근거: into — decompose A into B(A를 B로 분해하다)에서 변화의 결과를 나타내는 전치사다. 뒤에 명사 acids, gases, or alcohol이 온다.
풀이: 분해한 결과물이 뒤에 나열되어 있으므로 ''~으로(변화)''를 뜻하는 into가 들어가야 한다.
헷갈리기 쉬운 답
- inch(인치) — 명사라서 them과 acids 사이에 놓이면 문장이 끊긴다.
- info(정보) — 명사이며 ''당을 정보 산으로 분해한다''는 말이 되지 않는다.
- inns(여관들) — 명사 복수형이라 전치사 자리를 채울 수 없고 의미도 무관하다.
[어휘] into ~으로(변화) · gas 기체 · edible 먹을 수 있는' WHERE e.exam_code = 'TP-PRACTICE-2026-SET09' AND q.order_no = 5 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ction|projection', q.explanation = '정답: ction → projection
근거: projection — 관사 A 뒤, 동사 is 앞의 단수 명사 자리다. 글 전체가 지도 ''투영법''을 다루므로 projection(투영, 도법)이 맞다.
풀이: A + 단수 명사 + is 구조이고, 뒤 문장의 "Some projections"가 같은 단어의 복수형이라 단서가 된다.
헷갈리기 쉬운 답
- projectile(발사체) — 단수 명사라 문법 자리는 맞지만, ''발사체는 지구 표면을 평면으로 바꾸는 수학적 방법이다''는 의미가 통하지 않는다.
- projectors(영사기들) — 복수형이라 A와 is와 수가 맞지 않고, 영사기는 수학적 방법이 아니다.
- projecting(투사하는) — -ing형이라 관사 A 뒤 주어 명사로 쓰기 어렵고, 뒤 문장의 projections와도 이어지지 않는다.
[어휘] projection 투영(법), 도법 · distort 왜곡하다 · globe 지구본' WHERE e.exam_code = 'TP-PRACTICE-2026-SET09' AND q.order_no = 6 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'he|the', q.explanation = '정답: he → the
근거: the — 형용사 mathematical과 명사 method 앞의 관사 자리다. 뒤에 that절이 붙어 ''~하는 바로 그 방법''으로 범위를 정해 주므로 정관사 the가 자연스럽다.
풀이: is 뒤 보어 명사구(mathematical method) 앞에 한정사가 필요하다. method가 단수이므로 two는 쓸 수 없고, the가 맞다.
헷갈리기 쉬운 답
- two(둘) — 뒤의 method가 단수라 수가 맞지 않는다. 숫자 함정이다.
- too(너무) — 부사이므로 "is too mathematical method"처럼 형용사 앞에 오면 명사 method가 문장에서 떠 버린다.
- try(시도하다) — 동사라서 이미 is가 있는 문장에 또 동사가 들어가 구조가 깨진다.
[어휘] mathematical 수학적인 · method 방법 · definite article 정관사' WHERE e.exam_code = 'TP-PRACTICE-2026-SET09' AND q.order_no = 7 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'hod|method', q.explanation = '정답: hod → method
근거: method — 형용사 mathematical 뒤의 단수 명사 자리이며, that converts ...(~을 바꾸는)의 수식을 받는다. ''수학적 방법''이라는 뜻이다.
풀이: 앞에 the와 형용사, 뒤에 관계대명사 that이 있으므로 명사 자리다. converts(단수 동사)가 이 명사를 주어로 받으므로 단수 명사 method가 맞다.
헷갈리기 쉬운 답
- metals(금속들) — 복수 명사라 뒤의 단수 동사 converts와 맞지 않고, ''수학적 금속''이라는 말도 이상하다.
- meteor(유성) — 단수 명사지만 ''수학적 유성이 지구 표면을 바꾼다''는 의미가 전혀 통하지 않는다.
- meters(미터, 계량기들) — 복수형이라 converts와 수가 맞지 않고 문맥과도 무관하다.
[어휘] method 방법 · convert 바꾸다 · relative pronoun 관계대명사' WHERE e.exam_code = 'TP-PRACTICE-2026-SET09' AND q.order_no = 8 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'erts|converts', q.explanation = '정답: erts → converts
근거: converts — 관계대명사 that의 동사 자리이며 선행사 method가 단수라 3인칭 단수 -s가 붙는다. convert A into B(A를 B로 바꾸다)의 형태로 뒤의 into a flat image와 이어진다.
풀이: 뒤에 목적어(the curved surface)와 into ~가 오므로 ''A를 B로 바꾸다''라는 타동사가 필요하다. convert A into B가 정확히 맞는다.
헷갈리기 쉬운 답
- convince(설득하다) — 단수 주어 method 뒤라면 -s가 있어야 하고, ''표면을 평면 이미지로 설득하다''는 의미도 성립하지 않는다.
- converge(한 점에 모이다) — 자동사라서 목적어 the surface를 받을 수 없고, 단수 주어인데 -s도 없다.
- convicts(유죄를 선고하다) — 형태는 3인칭 단수 동사로 맞지만 ''표면에 유죄를 선고한다''는 뜻이 되어 의미가 틀린 함정이다.
[어휘] convert A into B A를 B로 바꾸다 · converge 모이다 · flat 평평한' WHERE e.exam_code = 'TP-PRACTICE-2026-SET09' AND q.order_no = 9 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ved|curved', q.explanation = '정답: ved → curved
근거: curved — the와 명사 surface 사이의 형용사 자리다. 지구본의 ''곡면(굽은 표면)''을 평평한 이미지로 바꾼다는 내용과 맞는다.
풀이: 바로 뒤의 into a flat image(평평한 이미지로)와 대조되는 말이 와야 하므로 ''굽은''이라는 뜻의 curved가 알맞다.
헷갈리기 쉬운 답
- cursed(저주받은) — 형용사로 쓸 수는 있지만 ''저주받은 지구 표면''은 지도 설명과 맞지 않는다. 형태만 맞는 함정이다.
- curbed(억제된) — 과거분사로 surface를 꾸미면 ''억제된 표면''이 되어 뜻이 통하지 않는다.
- curfew(통행금지) — 명사라서 "the curfew surface"는 의미도 구조도 어색하다.
[어휘] curved 굽은 · surface 표면 · exaggerate 과장하다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET09' AND q.order_no = 10 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'at|that', q.explanation = '정답: at → that
근거: that — 동사 suggests의 목적어가 되는 명사절을 이끄는 접속사 자리다. 뒤에 완전한 절(this impression is mistaken)이 온다.
풀이: "Research suggests ____ 주어+동사" 구조이므로 명사절 접속사 that이 필요하다.
헷갈리기 쉬운 답
- than(~보다) — 비교급 뒤에서만 쓰이는데 앞에 비교급이 없다.
- they(그들) — 대명사 주어라서 "suggests they this impression is"처럼 주어가 겹쳐 문장이 깨진다.
- them(그들을) — 목적격 대명사라 뒤의 절과 연결되지 않고 this impression이 떠 버린다.
[어휘] suggest 시사하다 · impression 인상, 생각 · noun clause 명사절' WHERE e.exam_code = 'TP-PRACTICE-2026-SET09' AND q.order_no = 11 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ssion|impression', q.explanation = '정답: ssion → impression
근거: impression — 지시어 this 뒤, 동사 is 앞의 단수 명사 자리다. 앞 문장의 ''노트북 필기가 가장 효율적이라는 생각''을 this impression(이런 생각)으로 받는다.
풀이: 첫 문장에서 학생들이 가정하는(assume) 내용을 다시 가리키는 명사가 필요하다. ''인상, 생각''을 뜻하는 impression이 그 역할을 한다.
헷갈리기 쉬운 답
- impressive(인상적인) — 형용사라서 this 뒤 주어 명사 자리에 올 수 없다.
- impresario(공연 기획자) — 단수 명사라 문법상 들어갈 수는 있지만 ''이 공연 기획자는 틀렸다''가 되어 앞 문장과 연결되지 않는다. 형태만 맞는 함정이다.
- impressing(감명을 주는) — -ing형이라 this 뒤의 명사 자리에 자연스럽지 않고, 무엇을 가리키는지도 불분명하다.
[어휘] impression 인상, 생각 · assume 가정하다 · efficient 효율적인' WHERE e.exam_code = 'TP-PRACTICE-2026-SET09' AND q.order_no = 12 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'aken|mistaken', q.explanation = '정답: aken → mistaken
근거: mistaken — be동사 is 뒤의 보어 자리로 형용사가 필요하다. be mistaken은 ''틀렸다, 잘못 생각한 것이다''라는 뜻이다.
풀이: 앞에서 "Research suggests"라고 연구를 근거로 들고 뒤에 since로 이유를 설명하므로, 그 생각이 ''틀렸다''는 평가가 들어가야 흐름이 맞다.
헷갈리기 쉬운 답
- mistakes(실수들) — 복수 명사라 "this impression is mistakes"는 단수 주어와 복수 명사 보어가 어긋난다.
- mistrust(불신) — 명사·동사라서 ''이 생각은 불신이다''라는 어색한 문장이 된다.
- mistress(여주인) — 명사이며 문맥과 전혀 관계가 없다.
[어휘] mistaken 틀린, 잘못 생각한 · since ~ 때문에 · evaluate 평가하다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET09' AND q.order_no = 13 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'hand|longhand', q.explanation = '정답: hand → longhand
근거: longhand — 명사 writing 앞에서 그것을 꾸미는 자리다. longhand writing은 ''손으로 쓰는 필기''로, 노트북 타이핑과 대조된다.
풀이: 이 글은 노트북 타이핑과 손 필기를 비교한다. 뒤 문장의 Writers(손으로 쓰는 사람)와 Typists(타이핑하는 사람)가 대조되므로 ''손 글씨''를 뜻하는 longhand가 맞다.
헷갈리기 쉬운 답
- longhorn(긴 뿔 소) — 동물 이름이라 writing을 꾸미면 ''긴 뿔 소 글쓰기''라는 엉뚱한 말이 된다.
- longbows(장궁들) — 복수 명사이며 무기를 뜻해 필기 방식과 무관하다.
- longboat(큰 보트) — 명사로 배를 뜻해 writing과 어울리지 않는다.
[어휘] longhand 손으로 쓴 글씨 · word-for-word 한 단어씩 그대로 · typist 타이핑하는 사람' WHERE e.exam_code = 'TP-PRACTICE-2026-SET09' AND q.order_no = 14 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'es|does', q.explanation = '정답: es → does
근거: does — 주어 longhand writing(단수, 3인칭)에 맞는 조동사 자리다. 뒤의 not permit과 결합해 부정문을 만든다.
풀이: "주어 + ____ + not + 동사원형(permit)" 구조이므로 부정문을 만드는 조동사가 필요하다. 주어가 단수라 does가 맞다.
헷갈리기 쉬운 답
- done(끝난, do의 과거분사) — 과거분사 뒤에 not permit이 올 수 없다. 형태가 비슷한 동사 변형 함정이다.
- down(아래로) — 부사·전치사라서 not 앞 조동사 자리에 올 수 없다.
- door(문) — 명사라서 문장 구조와 의미 모두 맞지 않는다.
[어휘] permit 허용하다 · auxiliary verb 조동사 · mechanically 기계적으로' WHERE e.exam_code = 'TP-PRACTICE-2026-SET09' AND q.order_no = 15 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'all|small', q.explanation = '정답: all → small
근거: small — 관사 a와 명사 quantity 사이의 형용사 자리다. ''적은 양의 탄소''를 섞는다는 뜻이다.
풀이: "a ____ quantity of"는 양을 나타내는 표현으로, 빈칸에는 quantity를 꾸미는 형용사가 와야 한다. small만 형용사이며, 소량의 원소만 넣어도 강철이 된다는 내용과 맞는다.
헷갈리기 쉬운 답
- smell(냄새) — 명사·동사라서 quantity를 꾸밀 수 없고 ''냄새 양의 탄소''는 뜻이 통하지 않는다.
- smoke(연기) — 명사라 "a smoke quantity"는 어색하고, 금속 제조 설명에서 연기의 양은 문맥과 무관하다.
- smash(박살 내다) — 동사·명사라서 관사와 명사 사이 형용사 자리에 올 수 없다.
[어휘] quantity 양 · element 원소 · alloy 합금' WHERE e.exam_code = 'TP-PRACTICE-2026-SET10' AND q.order_no = 1 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'bon|carbon', q.explanation = '정답: bon → carbon
근거: carbon — "the element ____"는 원소 이름이 들어갈 자리다. 철에 탄소(carbon)를 섞으면 강철이 된다.
풀이: the element 바로 뒤에는 그 원소의 이름이 동격으로 온다. 보기 중 원소는 carbon뿐이며, 강철은 철과 탄소의 합금이라는 배경지식과도 맞는다.
헷갈리기 쉬운 답
- carpet(카펫) — 명사지만 원소가 아니라서 "the element carpet"은 성립하지 않는다.
- carrot(당근) — 명사지만 원소가 아니고, 녹인 철에 섞는다는 내용과 전혀 맞지 않는다.
- career(경력) — 명사지만 원소가 아니며 의미상 관계가 없다.
[어휘] carbon 탄소 · element 원소 · molten 녹은' WHERE e.exam_code = 'TP-PRACTICE-2026-SET10' AND q.order_no = 2 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ed|mixed', q.explanation = '정답: ed → mixed
근거: mixed — be동사 is 뒤에서 수동태를 만드는 과거분사 자리다. 탄소가 녹은 철에 ''섞인다''는 뜻이다.
풀이: 주어(a small quantity of carbon)는 스스로 섞는 것이 아니라 ''섞이는'' 대상이므로 is + 과거분사(mixed)의 수동태가 필요하다. 뒤의 into molten iron과도 자연스럽게 이어진다.
헷갈리기 쉬운 답
- mixer(믹서) — 명사라서 "is mixer into"처럼 뒤의 into와 연결되지 않는다.
- mixes(섞다) — 3인칭 단수 동사라 이미 is가 있는 자리에 또 동사가 들어가 "is mixes"라는 비문이 된다.
- mixup(혼동) — 명사라서 수동태 자리에 맞지 않고 ''혼동''이라는 뜻도 문맥과 다르다.
[어휘] mix A into B A를 B에 섞다 · passive 수동태 · steel 강철' WHERE e.exam_code = 'TP-PRACTICE-2026-SET10' AND q.order_no = 3 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'to|into', q.explanation = '정답: to → into
근거: into — mixed into molten iron에서 ''~ 안으로'' 섞여 들어가는 방향을 나타내는 전치사다.
풀이: mix A into B(A를 B에 섞다)는 정해진 짝 표현이다. 빈칸 뒤에 명사구 molten iron이 오므로 전치사 into가 알맞다.
헷갈리기 쉬운 답
- inch(인치) — 명사라서 과거분사 mixed와 명사구 molten iron 사이에 들어가면 문장이 끊긴다.
- inns(여관들) — 명사 복수형으로 전치사 자리를 채울 수 없고 의미도 무관하다.
- inks(잉크들) — 명사·동사이며 ''잉크 녹은 철''은 뜻이 통하지 않는다.
[어휘] into ~ 안으로 · molten 녹은 · iron 철' WHERE e.exam_code = 'TP-PRACTICE-2026-SET10' AND q.order_no = 4 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'he|the', q.explanation = '정답: he → the
근거: the — 단수 명사 result 앞의 정관사 자리다. the result is ~는 ''그 결과는 ~이다''라는 굳은 표현이다.
풀이: 앞의 When절이 원인을, 주절이 그 결과를 말한다. 앞에서 설명한 과정의 ''바로 그 결과''이므로 정관사 the가 필요하다.
헷갈리기 쉬운 답
- two(둘) — 뒤의 result가 단수이고 동사도 is라서 수가 맞지 않는다. 숫자 함정이다.
- tie(묶다; 동점) — 명사·동사라서 "tie result"는 성립하지 않는다.
- too(너무) — 부사라서 명사 result 앞의 한정사 자리에 올 수 없다.
[어휘] result 결과 · definite article 정관사 · alloy 합금' WHERE e.exam_code = 'TP-PRACTICE-2026-SET10' AND q.order_no = 5 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'in|brain', q.explanation = '정답: in → brain
근거: brain — 명사 cells 앞에서 그것을 꾸미는 명사 자리다. brain cells는 ''뇌세포''이며, 깨어 있는 동안 화학 물질을 내보내는 주체다.
풀이: 이 글은 졸림과 수면 압력을 다루므로 화학 물질을 내보내는 세포는 ''뇌''세포여야 한다.
헷갈리기 쉬운 답
- brand(상표) — 명사지만 ''상표 세포''는 의미가 통하지 않는다. 형태만 맞는 함정이다.
- brass(놋쇠) — 명사로 cells를 꾸밀 수는 있어도 ''놋쇠 세포''는 수면과 관계가 없다.
- braid(땋은 머리) — 명사이며 문맥과 전혀 관계가 없다.
[어휘] brain cell 뇌세포 · awake 깨어 있는 · release 방출하다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET10' AND q.order_no = 6 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'dily|steadily', q.explanation = '정답: dily → steadily
근거: steadily — 주어 brain cells와 동사 release 사이에서 동사를 꾸미는 부사 자리다. ''꾸준히, 계속'' 내보낸다는 뜻이다.
풀이: 주어와 동사 사이에 들어갈 수 있는 것은 부사다. 깨어 있는 동안 물질이 점점 쌓인다(builds up)는 내용과 ''꾸준히''가 잘 어울린다.
헷갈리기 쉬운 답
- stealthy(몰래 하는) — 형용사라서 동사 release를 꾸밀 수 없다. 부사가 필요한 자리에 형용사를 넣는 품사 함정이다.
- steaming(김이 나는) — 현재분사·형용사라서 주어와 동사 사이에 넣으면 ''김이 나는 뇌세포''처럼 어색해진다.
- steamers(증기선들) — 명사라서 brain cells 뒤에 붙으면 문장 구조가 무너진다.
[어휘] steadily 꾸준히 · release 내보내다 · build up 쌓이다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET10' AND q.order_no = 7 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'mical|chemical', q.explanation = '정답: mical → chemical
근거: chemical — 관사 a 뒤의 단수 명사 자리다. "a chemical called adenosine"은 ''아데노신이라 불리는 화학 물질''이라는 뜻이다.
풀이: release의 목적어로 ''내보내는 물질''이 와야 하고, 관사 a가 있으므로 단수 명사여야 한다. 뒤 문장에서 the substance(그 물질)로 다시 가리킨다.
헷갈리기 쉬운 답
- chemists(화학자들) — 복수 명사라 관사 a와 맞지 않고, 뇌세포가 화학자를 내보낼 수는 없다.
- cherish(소중히 여기다) — 동사라서 관사 a 뒤 명사 자리에 올 수 없다.
- checkers(체커 게임; 검사원들) — 복수 명사라 a와 수가 맞지 않고 뜻도 무관하다.
[어휘] chemical 화학 물질 · substance 물질 · receptor 수용체' WHERE e.exam_code = 'TP-PRACTICE-2026-SET10' AND q.order_no = 8 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ich|which', q.explanation = '정답: ich → which
근거: which — 쉼표 뒤에서 앞의 adenosine을 받아 builds up의 주어가 되는 관계대명사 자리다.
풀이: 빈칸 뒤에 주어 없이 바로 동사 builds up이 오므로, 앞 명사를 받으면서 주어 역할을 하는 주격 관계대명사 which가 필요하다.
헷갈리기 쉬운 답
- while(~하는 동안) — 접속사라서 뒤에 주어가 있어야 하는데 바로 동사 builds가 와 문장이 성립하지 않는다.
- whose(누구의) — 소유격이라 뒤에 명사가 와야 하는데 동사 builds가 온다.
- whole(전체의) — 형용사라서 뒤에 명사가 필요하고, ''전체가 쌓인다''는 의미도 앞 문장과 이어지지 않는다.
[어휘] relative pronoun 관계대명사 · build up 쌓이다 · pressure 압력' WHERE e.exam_code = 'TP-PRACTICE-2026-SET10' AND q.order_no = 9 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'dually|gradually', q.explanation = '정답: dually → gradually
근거: gradually — and로 builds up과 병렬된 동사 creates를 꾸미는 부사 자리다. 아데노신이 쌓이면서 ''서서히'' 수면 압력을 만든다는 뜻이다.
풀이: 빈칸 뒤에 동사 creates가 이어지므로 동사를 꾸미는 부사가 필요하다. 쌓인다(builds up)는 과정과 ''서서히''가 의미상 잘 맞는다.
헷갈리기 쉬운 답
- gratitude(감사) — 명사라서 and와 동사 creates 사이에 들어갈 수 없다.
- gravitate(끌리다) — 동사라서 이미 creates가 있는 자리에 또 동사가 들어가 구조가 깨진다.
- graphical(그래픽의) — 형용사라서 동사 creates를 꾸밀 수 없다.
[어휘] gradually 서서히 · sleep pressure 수면 압력 · wear off (효과가) 사라지다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET10' AND q.order_no = 10 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ch|each', q.explanation = '정답: ch → each
근거: each — 단수 명사 volcano 앞의 한정사 자리다. each volcano는 ''각각의 화산''으로, 뒤의 단수 동사 produces와 수가 맞는다.
풀이: 화산마다 미량 원소의 구성이 조금씩 다르다는 내용이므로 ''각각의''를 뜻하는 each가 필요하다. 그래야 칼날의 출처를 알아낼 수 있다는 결론과도 이어진다.
헷갈리기 쉬운 답
- east(동쪽) — 명사·형용사지만 관사 없이 "east volcano"라고 쓰지 않으며, 동쪽 화산 하나만 말하면 출처를 가린다는 논리가 성립하지 않는다.
- earn(벌다) — 동사라서 Because 뒤 주어 자리의 한정사로 쓸 수 없다.
- ease(편안함; 덜어 주다) — 명사·동사라서 volcano를 꾸밀 수 없다.
[어휘] each 각각의 · volcano 화산 · trace element 미량 원소' WHERE e.exam_code = 'TP-PRACTICE-2026-SET10' AND q.order_no = 11 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'uces|produces', q.explanation = '정답: uces → produces
근거: produces — 주어 each volcano(단수)의 동사 자리이며 목적어 glass를 받는다. ''화산이 유리를 만들어 낸다''는 뜻이다.
풀이: Because절에 동사가 필요하고 주어가 단수이므로 3인칭 단수 현재형 produces가 맞다. 일반적 사실을 말하므로 현재 시제다.
헷갈리기 쉬운 답
- producer(생산자) — 명사라서 동사 자리에 올 수 없고, 절에 동사가 없어진다.
- prodigal(낭비하는) — 형용사라서 동사 자리를 채울 수 없다.
- prodding(쿡 찌르는) — -ing형만으로는 동사가 될 수 없고 ''유리를 쿡 찌르다''는 뜻도 통하지 않는다.
[어휘] produce 만들어 내다 · obsidian 흑요석 · flake 얇게 떼어 내다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET10' AND q.order_no = 12 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'th|with', q.explanation = '정답: th → with
근거: with — 명사 glass 뒤에서 ''~을 지닌''이라는 뜻으로 특징을 덧붙이는 전치사 자리다. glass with a mixture는 ''(특정한) 혼합 성분을 지닌 유리''다.
풀이: 빈칸 뒤에 명사구 a slightly different mixture가 오므로 전치사가 필요하다. 유리가 어떤 성분을 ''가지고 있다''는 뜻의 with가 알맞다.
헷갈리기 쉬운 답
- wide(넓은) — 형용사라서 명사 glass 뒤에서 명사구를 이끌 수 없다.
- wish(바라다) — 동사·명사라서 이미 동사 produces가 있는 절에 들어갈 수 없다.
- wilt(시들다) — 동사라서 문장 구조가 깨지고 의미도 무관하다.
[어휘] with ~을 지닌 · mixture 혼합물 · originate 비롯되다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET10' AND q.order_no = 13 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ghtly|slightly', q.explanation = '정답: ghtly → slightly
근거: slightly — 형용사 different를 꾸미는 부사 자리다. slightly different는 ''약간 다른''이라는 뜻이다.
풀이: 관사 a와 형용사 different 사이에 들어가 형용사를 꾸밀 수 있는 것은 부사다. 화산마다 성분이 ''조금씩'' 다르다는 의미가 자연스럽다.
헷갈리기 쉬운 답
- slipping(미끄러지는) — 현재분사라서 형용사 different를 꾸미지 못하고 ''미끄러지는 다른 혼합''은 뜻이 통하지 않는다.
- slithers(스르르 기어가다) — 동사 3인칭 단수형이라 관사 뒤 수식어 자리에 올 수 없다.
- slippers(실내화) — 명사 복수형이라 관사 a와 수가 맞지 않고 문맥과 무관하다.
[어휘] slightly 약간 · different 다른 · identify 확인하다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET10' AND q.order_no = 14 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'xture|mixture', q.explanation = '정답: xture → mixture
근거: mixture — 형용사 different 뒤의 단수 명사 자리로, 뒤에 of trace elements가 이어진다. a mixture of는 ''~의 혼합(구성)''이다.
풀이: 유리마다 미량 원소의 ''섞인 비율''이 다르기 때문에 출처를 가릴 수 있다는 논리이므로 mixture가 맞다. 관사 a가 있어 단수 명사여야 한다.
헷갈리기 쉬운 답
- minutes(분) — 복수 명사라 a와 수가 맞지 않고, ''미량 원소의 분''은 뜻이 통하지 않는다.
- miracle(기적) — 단수 명사라 문법상 들어갈 수 있지만 ''미량 원소의 기적''은 과학적 설명과 맞지 않는다. 형태만 맞는 함정이다.
- mission(임무) — 단수 명사지만 ''미량 원소의 임무''는 의미가 통하지 않는다.
[어휘] mixture 혼합(물) · trace element 미량 원소 · archaeologist 고고학자' WHERE e.exam_code = 'TP-PRACTICE-2026-SET10' AND q.order_no = 15 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'le|pile', q.explanation = '정답: le → pile
근거: 주어 the layers(복수) 바로 뒤라 현재형 동사 자리다. 뒤의 up과 함께 ''pile up''(쌓이다)을 이룬다.
풀이: 앞 문장이 ''겨울에 녹는 양보다 더 많은 눈이 내린다''는 내용이므로, "As the layers pile up"(층이 쌓이면서)이 자연스럽다. 빈칸 뒤 up을 보고 구동사를 떠올리면 빨리 풀린다.
헷갈리기 쉬운 답
- ne → pine(애타게 그리워하다) — 동사이긴 하지만 ''pine up''이라는 표현이 없고, 눈 층이 쌓인다는 문맥과 전혀 맞지 않는다.
- ty → pity(불쌍히 여기다, 동정) — 사람에게 쓰는 말이라 ''층이 ~하다''의 주어-동사 관계가 성립하지 않는다.
- nt → pint(파인트, 부피 단위) — 명사라서 주어 the layers 뒤의 동사 자리에 올 수 없다.
[어휘] glacier 빙하 · layer 층 · pile up 쌓이다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET11' AND q.order_no = 1 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'sure|pressure', q.explanation = '정답: sure → pressure
근거: 정관사 the 뒤, of the snow above 앞이므로 명사 자리이고 이 명사가 문장의 주어다(동사 compresses).
풀이: 위에 쌓인 눈의 무게가 아래층을 누른다는 과학적 설명이므로 ''pressure(압력)''가 알맞다. 명사 후보가 여럿일 때는 의미까지 확인해야 한다.
헷갈리기 쉬운 답
- ents → presents(선물들; 제시하다) — 복수 명사로 읽어도 ''눈의 선물''은 뜻이 안 되고, 뒤 동사 compresses(단수형)와도 수가 맞지 않는다.
- ides → presides(주재하다) — 동사라서 the 뒤 명사 자리에 올 수 없다. 품사 함정이다.
- tige → prestige(명성, 위신) — 명사이긴 하지만 ''위에 쌓인 눈의 명성''은 의미가 통하지 않는다. 명사 자리만 보고 고르면 걸리는 함정이다.
[어휘] pressure 압력 · above 위의, 위에 있는' WHERE e.exam_code = 'TP-PRACTICE-2026-SET11' AND q.order_no = 2 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'presses|compresses', q.explanation = '정답: presses → compresses
근거: 주어 the pressure of the snow above(단수) 뒤에 동사가 필요하다. 뒤의 into와 함께 ''compress A into B''(A를 눌러 B로 만들다) 구조다.
풀이: 눈 층이 눌려 단단한 얼음이 되는 과정이므로 compresses(압축하다)가 의미와 수 일치를 모두 만족한다. 이 문장에서 동사가 될 수 있는 보기는 이것뿐이다.
헷갈리기 쉬운 답
- pensate → compensate(보상하다) — 동사지만 3인칭 단수 주어 the pressure에 -s가 없고, ''층을 보상하다''는 뜻도 맞지 않는다.
- ponents → components(구성 요소들) — 명사라서 문장의 동사 자리를 채울 수 없다. 이 문장에는 다른 동사가 없다.
- pletely → completely(완전히) — 부사라서 동사가 빠진 문장을 완성하지 못한다. 글자 수만 맞춘 함정이다.
[어휘] compress 압축하다 · dense 빽빽한, 밀도가 높은' WHERE e.exam_code = 'TP-PRACTICE-2026-SET11' AND q.order_no = 3 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ers|layers', q.explanation = '정답: ers → layers
근거: compresses의 목적어 자리이며 below(아래의)가 뒤에서 꾸민다. 앞 문장의 the layers와 같은 말이 반복된다.
풀이: ''위의 눈(the snow above)''과 대비되는 ''아래의 층(the layers below)''이므로 layers가 맞다. 글 안에서 이미 나온 단어가 다시 쓰이는 경우가 많다.
헷갈리기 쉬운 답
- ing → laying(놓기, 놓는) — ''the laying below''는 뜻이 성립하지 않고, 아래 ''층''이라는 대상이 필요하다는 문맥과 어긋난다.
- off → layoff(해고) — 명사지만 빙하 형성 문맥과 전혀 관계없는 단어다.
- out → layout(배치, 설계) — 명사 자리는 맞지만 ''아래에 있는 배치를 얼음으로 압축한다''는 의미가 되지 않는다.
[어휘] below 아래의 · layer 층' WHERE e.exam_code = 'TP-PRACTICE-2026-SET11' AND q.order_no = 4 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'to|into', q.explanation = '정답: to → into
근거: compress A into B(A를 눌러 B로 만들다) 구조의 전치사 자리다.
풀이: ''아래층을 눌러 빽빽한 얼음으로 만든다''는 변화의 결과를 나타내므로 into가 알맞다. 동사 compress와 짝을 이루는 전치사를 기억해 두자.
헷갈리기 쉬운 답
- ks → inks(잉크들) — 명사라 전치사 자리에 올 수 없고 ''잉크 빽빽한 얼음''은 뜻이 없다.
- ns → inns(여관들) — 명사로, 동사 compress 뒤 ''A를 B로'' 구조의 전치사 자리를 채우지 못한다.
- ch → inch(인치; 조금씩 움직이다) — ''inch dense ice''는 문법적으로도 의미상으로도 성립하지 않는다.
[어휘] compress A into B A를 눌러 B로 만들다 · dense 빽빽한' WHERE e.exam_code = 'TP-PRACTICE-2026-SET11' AND q.order_no = 5 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ny|many', q.explanation = '정답: ny → many
근거: Today, ___ of them + 동사(live) 구조로 주어 자리다. ''many of them''(그들 중 다수)이 들어가야 주어가 완성된다.
풀이: 예전에는 바다 절벽에 살았지만 지금은 그들 중 ''많은 수가'' 도시에 산다는 대조이므로 many가 맞다.
헷갈리기 쉬운 답
- de → made(만들었다) — ''made of''(~으로 만든)라는 익숙한 표현을 노린 함정이다. 그러나 ''Today, made of them live...''는 주어가 없는 비문이 된다.
- in → main(주요한) — 형용사라 뒤에 명사가 와야 하는데 of them이 이어져 ''main of them''이라는 표현이 성립하지 않는다.
- ps → maps(지도들) — ''지도들 중 다수가 도시에 산다''는 말이 되어 매에 대한 글의 흐름과 맞지 않는다.
[어휘] peregrine falcon 송골매 · exclusively 오로지 · remote 외딴' WHERE e.exam_code = 'TP-PRACTICE-2026-SET11' AND q.order_no = 6 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 've|live', q.explanation = '정답: ve → live
근거: 주어 many of them(복수) 뒤의 동사 자리이며, 뒤에 in large cities(장소)가 온다.
풀이: ''큰 도시에 산다''는 서식지 설명이므로 live가 맞다. 장소 전치사구와 가장 잘 어울리는 자동사를 고른다.
헷갈리기 쉬운 답
- ke → like(좋아하다; ~처럼) — ''like in large cities''는 목적어가 없어 문장이 완성되지 않는다.
- ne → line(줄; 줄을 세우다) — ''도시 안에서 줄을 세우다''는 뜻이 되어 매가 서식한다는 문맥과 맞지 않는다.
- on → lion(사자) — 명사라서 주어 many of them 뒤의 동사 자리에 올 수 없다.
[어휘] live 살다 · ledge 바위 턱, 선반 모양의 돌출부' WHERE e.exam_code = 'TP-PRACTICE-2026-SET11' AND q.order_no = 7 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ties|cities', q.explanation = '정답: ties → cities
근거: 형용사 large 뒤, 관사가 없으므로 복수 명사 자리다. 뒤의 where절이 이 장소를 설명한다.
풀이: 높은 탑(tall towers)이 있고 비둘기가 모이는 곳이므로 ''cities(도시들)''가 맞다. 관사 유무로 단수/복수를 먼저 판단하자.
헷갈리기 쉬운 답
- rcle → circle(원) — 단수 가산명사라 관사 없이 ''in large circle''로 쓸 수 없고, 뒤 ''where tall towers''와도 맞지 않는다.
- nema → cinema(영화관) — 단수형에 관사가 없어 문법이 틀리고, 매가 영화관에 산다는 것도 말이 되지 않는다.
- gars → cigars(시가들) — 복수 명사이긴 하지만 ''큰 시가 안에 산다''는 터무니없는 의미가 된다.
[어휘] urban 도시의 · prey 먹이' WHERE e.exam_code = 'TP-PRACTICE-2026-SET11' AND q.order_no = 8 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ers|towers', q.explanation = '정답: ers → towers
근거: where절의 주어 자리다. tall(높은)의 꾸밈을 받고 복수 동사 offer와 수가 맞는 복수 명사가 필요하다.
풀이: 절벽의 바위 턱과 닮은 턱(ledges)을 제공하는 것은 높은 건물이므로 towers가 알맞다.
헷갈리기 쉬운 답
- els → towels(수건들) — 복수 명사이지만 ''높은 수건이 둥지 터를 제공한다''는 의미가 되어 맞지 않는다.
- ing → towing(견인) — 형용사 tall 뒤 명사로 쓰기 어렵고, 뒤 동사 offer의 주어가 되지 못한다.
- ard → toward(~쪽으로) — 전치사라서 tall 뒤 명사 자리, offer의 주어 자리에 올 수 없다.
[어휘] tower 탑, 고층 건물 · ledge 바위 턱' WHERE e.exam_code = 'TP-PRACTICE-2026-SET11' AND q.order_no = 9 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'sely|closely', q.explanation = '정답: sely → closely
근거: 관계절 that ___ resemble에서 동사 resemble을 꾸미는 부사 자리다.
풀이: ''자연 둥지 터와 아주 비슷하다''는 뜻으로 closely(밀접하게, 아주)가 resemble을 꾸민다. 동사 앞 빈칸은 부사(-ly)를 먼저 의심하자.
헷갈리기 쉬운 답
- thes → clothes(옷) — 명사라서 that절의 동사 resemble 앞 부사 자리에 올 수 없다.
- sing → closing(닫는, 마지막의) — ''closing resemble''은 동사 앞에 분사가 오는 비문이 된다.
- wned → clowned(익살을 부렸다) — 과거형 동사가 resemble과 나란히 놓여 동사가 두 개인 문장이 된다.
[어휘] closely 아주 비슷하게, 밀접하게 · resemble ~을 닮다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET11' AND q.order_no = 10 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'gle|single', q.explanation = '정답: gle → single
근거: 관사 A와 명사 volume(책 한 권) 사이의 형용사 자리다.
풀이: ''책 단 한 권을 베끼는 데도 몇 달이 걸렸다''는 강조이므로 single(단 하나의)이 맞다.
헷갈리기 쉬운 답
- ger → singer(가수) — 명사라 a와 volume 사이 형용사 자리에 오면 명사가 두 개 겹친다.
- ews → sinews(힘줄들) — 복수 명사라 관사 a와 함께 쓸 수 없고 뜻도 맞지 않는다.
- ned → sinned(죄를 지었다) — 동사 과거형이라 a와 명사 사이에 들어갈 수 없다.
[어휘] volume (책의) 권 · costly 값비싼' WHERE e.exam_code = 'TP-PRACTICE-2026-SET11' AND q.order_no = 11 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'uld|could', q.explanation = '정답: uld → could
근거: 주어 A single volume 뒤, 동사원형 take 앞이므로 조동사 자리다.
풀이: 과거의 일을 설명하는 글이므로 ''~할 수 있었다/걸리곤 했다''의 could가 맞다. 동사원형 앞 빈칸은 조동사 후보부터 확인한다.
헷갈리기 쉬운 답
- ins → coins(동전들) — 명사라 뒤의 동사원형 take를 이끌 수 없다.
- mes → comes(오다) — 3인칭 동사이지만 바로 뒤에 동사원형 take가 이어져 동사가 두 개인 비문이 된다.
- pes → copes(대처하다) — 역시 동사라 take와 나란히 올 수 없고, ''책이 대처하다''는 뜻도 어색하다.
[어휘] could ~할 수 있었다 · take (시간이) 걸리다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET11' AND q.order_no = 12 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ibe|scribe', q.explanation = '정답: ibe → scribe
근거: take + 사람 + 시간 + to do(누가 ~하는 데 …가 걸리다) 구조에서 사람이 들어갈 자리다(관사 a).
풀이: 인쇄술 이전에 손으로 책을 베끼던 사람인 ''scribe(필경사)''가 알맞다. 첫 문장의 ''copied by hand''가 단서다.
헷갈리기 쉬운 답
- ews → screws(나사들) — 복수 명사라 관사 a와 함께 쓸 수 없고, 사람이 필요한 문맥과도 맞지 않는다.
- eam → scream(비명) — ''비명이 책을 완성하는 데 몇 달 걸린다''는 의미가 되어 맞지 않는다.
- ape → scrape(긁기; 찰과상) — 명사로 쓸 수는 있지만 책을 베끼는 사람이라는 문맥과 무관하다.
[어휘] scribe 필경사(손으로 책을 베끼는 사람) · copy 베끼다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET11' AND q.order_no = 13 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ths|months', q.explanation = '정답: ths → months
근거: several(몇몇의) 뒤에는 복수 가산명사가 오며, take의 ''걸리는 시간'' 자리다.
풀이: 책 한 권을 베끼는 데 ''몇 달''이 걸렸다는 뜻이므로 months가 맞다.
헷갈리기 쉬운 답
- key → monkey(원숭이) — 단수 명사이고 ''원숭이 몇 마리''는 시간 표현이 되지 못한다.
- day → Monday(월요일) — several 뒤에는 복수 명사가 와야 하는데 단수이고, 기간 표현으로도 어색하다.
- eys → moneys(자금들) — 복수형이지만 돈은 ''시간이 걸리다''의 기간이 될 수 없다.
[어휘] several 몇몇의 · month 달, 개월' WHERE e.exam_code = 'TP-PRACTICE-2026-SET11' AND q.order_no = 14 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'plete|complete', q.explanation = '정답: plete → complete
근거: take ... to ___ 의 to 부정사 자리이므로 동사원형이 와야 한다.
풀이: 필경사가 책 한 권을 ''완성하는'' 데 몇 달이 걸렸다는 뜻이므로 complete가 맞다.
헷갈리기 쉬운 답
- pound → compound(혼합물; 악화시키다) — 동사로 쓰면 ''상황을 악화시키다''라는 뜻이라 책을 끝낸다는 문맥과 맞지 않는다.
- pared → compared(비교된) — 과거분사라 to 부정사의 동사원형 자리에 올 수 없다.
- bined → combined(결합된) — 과거형/과거분사라 to 뒤에 올 수 없다. 뒤 문장의 combined를 이용한 단어 반복 함정이다.
[어휘] complete 완성하다 · rare 드문' WHERE e.exam_code = 'TP-PRACTICE-2026-SET11' AND q.order_no = 15 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'not|cannot', q.explanation = '정답: not → cannot
근거: cannot(~할 수 없다) — 뒤에 동사원형 escape가 바로 오므로 조동사 자리다. 마그마가 끈적하면 가스가 ''쉽게 빠져나갈 수 없다''는 뜻이 되어야 뒤의 so it builds up(그래서 쌓인다)과 인과 관계가 맞는다.
풀이: 끈적한 마그마 → 가스가 못 빠져나감 → 가스가 쌓임 → 폭발이라는 흐름을 잡으면 부정의 뜻인 cannot이 필요하다는 것을 알 수 있다.
헷갈리기 쉬운 답
- dle — candle(양초) — 명사라서 주어 gas 뒤 조동사 자리(뒤에 동사원형 escape가 옴)에 들어갈 수 없다.
- ned — canned(통조림으로 만든) — 형용사·과거분사라 뒤의 동사원형 escape를 이끌 수 없고 ''통조림 가스''는 의미도 없다.
- yon — canyon(협곡) — 명사라서 동사원형 escape 앞의 조동사 자리에 올 수 없다.
[어휘] sticky 끈적한 · escape 빠져나가다 · erupt 분출하다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET12' AND q.order_no = 1 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ilds|builds', q.explanation = '정답: ilds → builds
근거: builds((build up) 쌓이다) — 주어 it(= gas, 단수) 뒤의 동사 자리이므로 3인칭 단수 현재형이 필요하다. build up은 ''점점 쌓이다''라는 뜻으로 빠져나가지 못한 가스가 쌓인다는 흐름에 맞는다.
풀이: 빈칸 뒤 up과 짝을 이루는 동사를 찾는다. ''build up(쌓이다)''은 압력·가스·긴장 등이 점점 커질 때 자주 쓰는 표현이다.
헷갈리기 쉬운 답
- ries — buries(묻다) — 동사지만 ''bury up''이라는 표현은 없고, ''가스가 묻는다''는 의미도 문맥에 맞지 않는다.
- shes — bushes(덤불들) — 명사 복수형이라 주어 it 뒤 동사 자리에 올 수 없다.
- tter — butter(버터) — 명사라서 동사 자리에 맞지 않고 화산 내용과도 무관하다.
[어휘] build up 쌓이다 · until ~할 때까지 · shatter 산산조각 나다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET12' AND q.order_no = 2 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 've|above', q.explanation = '정답: ve → above
근거: above(위에 있는) — the rock 뒤에서 명사를 꾸미는 말이 필요하다. ''the rock above''는 ''(쌓인 가스) 위에 있는 바위''라는 뜻으로, 아래에서 쌓인 가스 때문에 위의 바위가 부서진다는 내용이다.
풀이: 위치 부사 above가 명사 뒤에서 수식하는 구조(the layers below, the rock above)를 알고 있으면 쉽게 고를 수 있다.
헷갈리기 쉬운 답
- ut — about(~에 대해; 대략) — the rock about shatters는 어순이 맞지 않는 비문이며 ''위에 있는 바위''라는 위치 정보를 줄 수 없다.
- de — abode(거처, 집) — 명사가 명사 rock 뒤에 붙으면 문장 구조가 깨지고 의미도 통하지 않는다.
- rt — abort(중단하다) — 동사라서 동사 shatters와 겹쳐 비문이 된다.
[어휘] above 위의 · violent 격렬한 · rock 바위' WHERE e.exam_code = 'TP-PRACTICE-2026-SET12' AND q.order_no = 3 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'osion|explosion', q.explanation = '정답: osion → explosion
근거: explosion(폭발) — 관사 a + 형용사 violent 뒤이므로 명사 자리다. 바위가 산산조각 나는 ''격렬한 폭발''이 문맥에 맞는다.
풀이: ''a + 형용사 + 명사'' 구조를 확인하면 명사형 explosion만 남는다. 뒤의 Explosive volcanoes(폭발성 화산)도 같은 어근이라 힌트가 된다.
헷갈리기 쉬운 답
- oring — exploring(탐험하기) — 동명사로 보더라도 ''격렬한 탐험''은 화산 분출의 결과로 의미가 맞지 않는다.
- ained — explained(설명했다) — 과거형 동사라 관사 a와 형용사 violent 뒤 명사 자리에 올 수 없다.
- oited — exploited(이용했다) — 과거형 동사라 ''a violent ___'' 명사 자리에 들어갈 수 없다.
[어휘] explosion 폭발 · explosive 폭발성의 · violent 격렬한' WHERE e.exam_code = 'TP-PRACTICE-2026-SET12' AND q.order_no = 4 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'trast|contrast', q.explanation = '정답: trast → contrast
근거: contrast(대조) — ''in contrast''는 ''대조적으로''라는 연결어다. 앞 문장의 끈적한(thick and sticky) 마그마와 이 문장의 묽은(thin, runny) 마그마를 대비시킨다.
풀이: 형용사가 thick ↔ thin으로 반대가 되고 결과도 violent ↔ gently로 반대이므로 대조 연결어가 들어가야 한다.
헷갈리기 쉬운 답
- tract — contract(계약) — ''in contract''는 ''계약 중인''이라는 뜻이라 묽은 마그마를 앞 문장과 대비하는 문맥에 맞지 않는다.
- gress — congress(의회) — ''in congress''는 ''의회에서''라는 뜻이 되어 화산 이야기와 전혀 관계가 없다.
- flict — conflict(갈등) — ''in conflict''는 문법적으로 가능하지만 ''갈등 중인 마그마''는 의미가 통하지 않는다. 필요한 것은 앞 내용과의 대조다.
[어휘] in contrast 대조적으로 · runny 묽은 · release 내보내다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET12' AND q.order_no = 5 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'sed|used', q.explanation = '정답: sed → used
근거: used(사용된) — was 뒤에 과거분사가 와서 수동태를 만든다. ''be used to + 동사원형''은 ''~하는 데 사용되다''라는 뜻으로, 초기 문자가 거래를 기록하는 데 쓰였다는 내용이다.
풀이: 주어 it은 writing(문자)이므로 ''사용되었다''는 수동의 의미가 자연스럽다. ''be used to do(~하는 데 쓰이다)''와 ''be used to -ing(~에 익숙하다)''를 구별해 둔다.
헷갈리기 쉬운 답
- nit — unit(단위) — 명사라서 ''it was unit mainly to ~''는 비문이고, 뒤의 to 부정사와도 연결되지 않는다.
- rge — urge(촉구하다) — 동사원형이라 be동사 was 뒤에 바로 올 수 없다.
- pon — upon(~위에) — 전치사라서 ''was upon mainly to''는 문장 구조가 깨진다.
[어휘] be used to do ~하는 데 쓰이다 · mainly 주로 · business deal 거래' WHERE e.exam_code = 'TP-PRACTICE-2026-SET12' AND q.order_no = 6 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ord|record', q.explanation = '정답: ord → record
근거: record(기록하다) — to 뒤이므로 동사원형 자리이고, 목적어 simple business deals(간단한 거래)를 받는 타동사가 필요하다. ''거래를 기록하다''가 문자의 첫 용도라는 내용과 맞는다.
풀이: to + 동사원형 구조를 먼저 확인하고, 뒤의 예시(양·곡식 항아리의 수)가 ''기록''의 대상임을 연결하면 record가 정답이다.
헷갈리기 쉬운 답
- ipe — recipe(요리법) — 명사라서 to 부정사의 동사원형 자리에 올 수 없다.
- ent — recent(최근의) — 형용사라서 to 뒤 동사 자리에 맞지 않는다.
- ess — recess(휴회, 쉬는 시간) — 명사로 주로 쓰이며 ''거래를 휴회하다''는 의미도 통하지 않는다.
[어휘] record 기록하다 · deal 거래 · jar 항아리' WHERE e.exam_code = 'TP-PRACTICE-2026-SET12' AND q.order_no = 7 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ber|number', q.explanation = '정답: ber → number
근거: number(수, 숫자) — the 뒤, of 앞이므로 명사 자리다. ''the number of sheep(양의 수)''는 거래 기록에서 가장 기본적인 정보다.
풀이: ''the number of + 복수 명사(~의 수)'' 표현을 떠올리면 된다. 문자가 처음에 ''숫자 기록''에 쓰였다는 내용과도 맞는다.
헷갈리기 쉬운 답
- bly — numbly(멍하게) — 부사라서 정관사 the 뒤 명사 자리에 올 수 없다.
- bat — numbat(주머니개미핥기(동물)) — 명사이지만 ''양의 주머니개미핥기''는 의미가 전혀 통하지 않는다.
- bed — numbed(마비시켰다) — 동사 과거형이라 the 뒤 명사 자리에 맞지 않는다.
[어휘] the number of ~의 수 · grain 곡식 · sheep 양' WHERE e.exam_code = 'TP-PRACTICE-2026-SET12' AND q.order_no = 8 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'wed|owed', q.explanation = '정답: wed → owed
근거: owed(빚지고 있었다) — that a farmer ___ to a temple은 sheep or jars of grain을 꾸미는 관계절이고, 빈칸은 그 동사 자리다. ''owe A to B(B에게 A를 빚지다)'' 구조로 ''농부가 사원에 갚아야 할 양과 곡식''이라는 뜻이 된다.
풀이: 관계절 안에 동사가 없으므로 동사를 찾아야 하고, 과거 이야기이므로 과거형 owed가 자연스럽다.
헷갈리기 쉬운 답
- pen — open(열다) — 주어 a farmer(단수, 과거 이야기) 뒤에 원형 open은 맞지 않고, ''사원에 열다''는 의미도 없다.
- ven — oven(오븐) — 명사라서 관계절의 동사 자리에 올 수 없다.
- dor — odor(냄새) — 명사라서 동사 자리에 맞지 않는다.
[어휘] owe 빚지다 · temple 사원 · farmer 농부' WHERE e.exam_code = 'TP-PRACTICE-2026-SET12' AND q.order_no = 9 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'rp|sharp', q.explanation = '정답: rp → sharp
근거: sharp(날카로운) — 동사 pressed의 목적어 reeds(갈대) 앞의 형용사 자리다. 끝이 ''날카로운'' 갈대를 진흙에 눌러 쐐기 모양 자국을 냈다는 내용이다.
풀이: 쐐기 모양(wedge-shaped) 자국을 내려면 도구 끝이 뾰족해야 한다. 명사를 꾸미는 형용사 sharp가 맞다.
헷갈리기 쉬운 답
- ll — shall(~할 것이다(조동사)) — 조동사라서 명사 reeds 앞의 형용사 자리에 올 수 없다.
- ft — shaft(손잡이, 축) — 명사라서 ''shaft reeds''는 어색하고 갈대의 성질을 설명하지 못한다.
- me — shame(수치심) — 명사로 ''수치심 갈대''는 의미가 통하지 않는다.
[어휘] reed 갈대 · clay 진흙 · wedge-shaped 쐐기 모양의' WHERE e.exam_code = 'TP-PRACTICE-2026-SET12' AND q.order_no = 10 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'kers|workers', q.explanation = '정답: kers → workers
근거: workers(일벌들) — the other 뒤의 명사 자리이며, 춤을 보는 대상은 같은 벌집의 다른 ''일벌들''이다. 뒤 문장 The bees around her follow the dancer와도 이어진다.
풀이: 춤을 ''누구를 위해'' 추는지 생각하면 꿀벌 동료, 즉 workers가 들어가야 한다.
헷갈리기 쉬운 답
- ries — worries(걱정들) — 명사 복수형이지만 ''다른 걱정들을 위해 춤춘다''는 말은 벌집 상황에 맞지 않는다.
- ship — worship(예배, 숭배) — 단수 명사라 ''the other'' 뒤에서 어색하고 의미도 통하지 않는다.
- ding — wording(말씨, 표현) — 명사지만 ''다른 표현을 위해 춤춘다''는 의미가 되지 않는다.
[어휘] hive 벌집 · patch 작은 구역 · perform 수행하다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET12' AND q.order_no = 11 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'le|angle', q.explanation = '정답: le → angle
근거: angle(각도) — The 뒤 명사 자리로, 동사 shows의 주어다. 벌이 벌집 위를 달리는 ''각도''가 먹이의 방향을 나타낸다는 내용이다.
풀이: 방향(direction)을 나타낼 수 있는 것은 각도다. 뒤의 length(길이)가 거리를 나타내는 것과 짝을 이룬다.
헷갈리기 쉬운 답
- er — anger(분노) — 명사지만 ''달리기의 분노''가 방향을 보여 준다는 말은 의미가 없다.
- st — angst(불안) — 명사지만 감정 단어라 방향을 나타내는 문맥에 맞지 않는다.
- el — angel(천사) — 명사로 ''달리기의 천사''는 의미가 통하지 않는다.
[어휘] angle 각도 · comb 벌집(밀랍판) · direction 방향' WHERE e.exam_code = 'TP-PRACTICE-2026-SET12' AND q.order_no = 12 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ws|shows', q.explanation = '정답: ws → shows
근거: shows(보여 준다) — 주어 The angle of her run(단수) 뒤의 동사 자리이므로 3인칭 단수 현재형이 필요하다. ''각도가 먹이의 방향을 보여 준다''가 된다.
풀이: 문장에 동사가 없으므로 동사를 찾고, 목적어 the direction과 어울리는 shows를 고른다. 뒤 절의 indicates와 의미가 비슷하다.
헷갈리기 쉬운 답
- es — shoes(신발들) — 명사라서 동사 자리에 올 수 없다.
- ps — shops(쇼핑하다; 가게들) — 동사로 보아도 ''방향을 쇼핑하다''는 의미가 통하지 않는다.
- ts — shots(발사, 사진) — 명사라서 주어 The angle 뒤의 동사 자리에 맞지 않는다.
[어휘] show 보여 주다 · indicate 나타내다 · run 달리기, 이동' WHERE e.exam_code = 'TP-PRACTICE-2026-SET12' AND q.order_no = 13 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ative|relative', q.explanation = '정답: ative → relative
근거: relative((relative to) ~을 기준으로) — ''relative to ~''는 ''~을 기준으로 한''이라는 뜻이다. 먹이의 방향을 태양의 위치를 기준으로 나타낸다는 내용이다.
풀이: 마지막 문장에서 해가 움직이면 춤도 바뀐다고 했으므로 방향의 기준이 태양이라는 것을 알 수 있다.
헷갈리기 쉬운 답
- ieved — relieved(안도한) — ''태양에 안도한 먹이''는 의미가 통하지 않는다.
- axing — relaxing(편안한) — ''relaxing to the sun''은 방향의 기준을 나타내지 못한다.
- igion — religion(종교) — 명사라서 food 뒤에서 to the sun과 연결될 수 없다.
[어휘] relative to ~을 기준으로 · adjust 조정하다 · indicate 나타내다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET12' AND q.order_no = 14 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'gth|length', q.explanation = '정답: gth → length
근거: length(길이) — the 뒤 명사 자리이며 indicates의 주어다. 각 달리기의 ''길이''가 먹이까지의 거리를 알려 준다는 뜻으로 앞의 angle(방향)과 짝을 이룬다.
풀이: ''얼마나 멀리(how far away)''를 나타낼 수 있는 것은 길이다. 각도-방향, 길이-거리의 대응을 잡으면 된다.
헷갈리기 쉬운 답
- ses — lenses(렌즈들) — 복수 명사이고 ''각 달리기의 렌즈''는 의미가 통하지 않는다.
- til — lentil(렌틸콩) — 명사지만 꿀벌의 춤과 관계없는 음식 이름이다.
- ity — lenity(관대함) — 명사지만 ''달리기의 관대함''이 거리를 나타낸다는 말은 되지 않는다.
[어휘] length 길이 · how far away 얼마나 멀리 · antenna(복수 antennae) 더듬이' WHERE e.exam_code = 'TP-PRACTICE-2026-SET12' AND q.order_no = 15 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'mple|example', q.explanation = '정답: mple → example
근거: example — 전치사 for 뒤 명사 자리이며, 쉼표로 둘러싸인 "for example"(예를 들어)은 앞 문장(사막 식물은 물을 아껴 쓴다)의 구체적 사례로 선인장을 소개하는 연결어다.
풀이: 첫 문장이 일반적인 내용(사막 식물의 물 관리)이고 둘째 문장이 선인장이라는 구체적 식물을 들고 있으므로 예시를 알리는 for example이 들어가야 흐름이 맞다. 쉼표 사이에 끼워 넣는 관용 표현이라는 점도 단서다.
헷갈리기 쉬운 답
- ctly — exactly(정확히) — 부사라서 for 뒤 명사 자리에 올 수 없고, "for exactly"는 뒤에 숫자·시간이 와야 말이 된다.
- mine — examine(조사하다) — 동사라서 전치사 for의 목적어(명사) 자리에 올 수 없다.
- lted — exalted(고귀한, 칭송받는) — 형용사이며 "for exalted"는 문장 중간에 끼워 넣는 표현이 되지 못한다.
[어휘] evaporation 증발 · discourage 단념시키다 · pore (식물의) 기공' WHERE e.exam_code = 'TP-PRACTICE-2026-SET13' AND q.order_no = 1 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ep|keep', q.explanation = '정답: ep → keep
근거: keep — 주어 Cacti(복수) 뒤 동사 자리이고 목적어 water가 이어진다. "keep water inside"는 ''물을 안에 간직하다''라는 뜻이다.
풀이: 빈칸 뒤에 목적어 water와 장소(inside their stems)가 오므로 타동사가 필요하다. and 뒤의 cover와 병렬을 이루므로 같은 현재형 복수 동사 keep이 맞다.
헷갈리기 쉬운 답
- en — keen(열망하는, 예리한) — 형용사라서 주어 Cacti 바로 뒤 동사 자리에 올 수 없다.
- ys — keys(열쇠들) — 명사라서 "Cacti keys water"는 동사가 없는 문장이 된다.
- pt — kept(보관했다) — 과거형이라 시제 함정이다. 이 글은 일반적 사실을 현재형(survive, slows, have)으로 쓰고, 뒤의 병렬 동사 cover도 현재형이다.
[어휘] store 저장하다 · parallel 병렬 · general fact 일반적 사실' WHERE e.exam_code = 'TP-PRACTICE-2026-SET13' AND q.order_no = 2 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ide|inside', q.explanation = '정답: ide → inside
근거: inside — 뒤에 명사구 their thick stems가 오므로 전치사 자리다. "keep water inside their thick stems"는 ''두꺼운 줄기 안에 물을 간직하다''이다.
풀이: 목적어 water 다음에 위치를 나타내는 말이 와야 하고, 그 뒤에 명사구가 이어지므로 전치사 inside가 알맞다. 다른 보기는 모두 명사·동사라 이 자리에 들어갈 수 없다.
헷갈리기 쉬운 답
- ect — insect(곤충) — 명사라서 "keep water insect their stems"는 문장 구조가 깨진다.
- ert — insert(끼워 넣다) — 동사라서 이미 동사 keep이 있는 자리에 또 동사가 올 수 없다.
- ist — insist(주장하다) — 동사이며 "물을 그들의 줄기를 주장하다"처럼 의미도 통하지 않는다.
[어휘] thick 두꺼운 · stem 줄기 · waxy 밀랍 같은' WHERE e.exam_code = 'TP-PRACTICE-2026-SET13' AND q.order_no = 3 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ems|stems', q.explanation = '정답: ems → stems
근거: stems — 소유격 their + 형용사 thick 뒤에는 명사가 와야 한다. 선인장은 잎 대신 두꺼운 줄기(stems)에 물을 저장한다.
풀이: "their thick ____" 구조는 명사 자리이고, 뒤에서 cover them(그것들을 덮다)의 them이 이 명사를 가리키므로 복수 명사여야 한다. 의미상 물을 저장하는 식물 부위인 stems가 맞다.
헷갈리기 쉬운 답
- eep — steep(가파른) — 형용사라서 thick 뒤 명사 자리를 채울 수 없고, "their thick steep"은 명사가 없는 표현이 된다.
- ars — stars(별들) — 명사이긴 하지만 ''선인장의 두꺼운 별''은 식물 구조와 맞지 않는다.
- ole — stole(훔쳤다) — 동사 과거형이라 소유격 their + 형용사 thick 뒤 명사 자리에 올 수 없다.
[어휘] stem 줄기 · spine 가시 · moisture 수분' WHERE e.exam_code = 'TP-PRACTICE-2026-SET13' AND q.order_no = 4 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'er|cover', q.explanation = '정답: er → cover
근거: cover — and 앞의 keep과 병렬을 이루는 동사 자리다. "cover them with a waxy layer"는 ''그것들(줄기)을 밀랍층으로 덮다''이다.
풀이: "cover A with B"(A를 B로 덮다)는 자주 쓰는 형태이고, 그 밀랍층이 증발을 늦춘다(that slows evaporation)는 내용과도 자연스럽게 이어진다.
헷갈리기 쉬운 답
- es — coves(작은 만들) — 명사라서 and로 keep과 병렬되는 동사 자리에 올 수 없다.
- et — covet(탐내다) — 동사이긴 하지만 ''밀랍층으로 줄기를 탐내다''는 뜻이 통하지 않는다. with a waxy layer와 어울리지 않는다.
- ey — covey(작은 새 떼) — 명사라서 동사 자리에 맞지 않고 의미도 무관하다.
[어휘] cover A with B A를 B로 덮다 · layer 층 · slow 늦추다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET13' AND q.order_no = 5 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ters|writers', q.explanation = '정답: ters → writers
근거: writers — Before printing, 뒤 문장의 주어 자리이며, 뒤에 동사 spelled가 온다. ''글을 쓰는 사람들이 같은 단어를 여러 방식으로 철자했다''는 뜻이다.
풀이: 동사 spelled의 행위자(사람)가 필요하므로 writers가 맞다. 뒤 문장의 Printers(인쇄업자들)와 대비되는 사람 주어라는 점도 단서다.
헷갈리기 쉬운 답
- ting — writing(글쓰기) — 명사로 주어 자리에 올 수는 있지만 ''글쓰기가 단어의 철자를 썼다''는 행위자가 맞지 않는다. 철자를 쓰는 주체는 사람이다.
- tten — written(쓰인) — 과거분사라서 혼자 주어가 될 수 없다.
- nkle — wrinkle(주름) — 명사지만 ''주름이 철자를 썼다''는 말이 되지 않는다.
[어휘] spell 철자를 쓰다 · settle on ~으로 정하다 · identical 똑같은' WHERE e.exam_code = 'TP-PRACTICE-2026-SET13' AND q.order_no = 6 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'lled|spelled', q.explanation = '정답: lled → spelled
근거: spelled — 주어 writers와 부사 often 뒤의 동사 자리이고, 목적어 the same word가 이어진다. 첫 문장의 "how words were spelled"와 같은 동사다.
풀이: 첫 문장이 인쇄기가 철자 방식을 바꿨다고 예고했으므로, 인쇄 이전에 철자가 제각각이었다는 내용이 와야 한다. 과거 이야기(Before printing)이므로 과거형 spelled다.
헷갈리기 쉬운 답
- cial — special(특별한) — 형용사라서 주어 writers 뒤 동사 자리에 올 수 없다.
- aker — speaker(화자) — 명사라서 문장에 동사가 사라진다.
- eded — speeded(속도를 높였다) — 동사지만 ''같은 단어를 속도를 냈다''는 의미가 통하지 않는다. 글의 주제인 철자(spelled)와 무관하다.
[어휘] often 자주 · even 심지어 · page 쪽' WHERE e.exam_code = 'TP-PRACTICE-2026-SET13' AND q.order_no = 7 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'me|same', q.explanation = '정답: me → same
근거: same — the와 명사 word 사이의 형용사 자리다. "the same word in several different ways"는 ''같은 단어를 여러 다른 방식으로''라는 대비 구조다.
풀이: ''같은'' 단어를 ''다른'' 방식으로 썼다는 대비가 핵심이다. 다음 문장의 "set the same letters again and again"에도 same이 다시 나와 단서가 된다.
헷갈리기 쉬운 답
- fe — safe(안전한) — 형용사로 the와 word 사이에 들어갈 수는 있지만 ''안전한 단어''는 철자 이야기와 맞지 않는다.
- le — sale(판매) — 명사라서 "the sale word"는 어색하며 의미도 무관하다.
- nd — sand(모래) — 명사이고 ''모래 단어''는 의미가 없다.
[어휘] same 같은 · different 다른 · single 하나의' WHERE e.exam_code = 'TP-PRACTICE-2026-SET13' AND q.order_no = 8 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'eral|several', q.explanation = '정답: eral → several
근거: several — 복수 명사 ways를 꾸미는 수량 형용사 자리다. ''여러 가지''라는 뜻으로 철자가 제각각이었음을 강조한다.
풀이: in ____ different ways에서 different 앞에는 수나 양을 나타내는 말이 온다. 철자가 여러 형태로 쓰였다는 의미에 several이 꼭 맞는다.
헷갈리기 쉬운 답
- ered — severed(잘린) — 과거분사 형용사로 ''잘린 다른 방식''은 의미가 통하지 않는다.
- enth — seventh(일곱 번째) — 서수는 the 같은 한정사가 필요하고, "in seventh different ways"는 문법적으로 틀린다.
- erly — severly — 영어 단어가 아니다(''심하게''는 severely로 철자가 다르다).
[어휘] several 여러 개의 · way 방식 · form 형태' WHERE e.exam_code = 'TP-PRACTICE-2026-SET13' AND q.order_no = 9 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'erent|different', q.explanation = '정답: erent → different
근거: different — 명사 ways를 꾸미는 형용사 자리다. the same word와 대비되어 ''같은 단어를 서로 다른 방식으로''라는 뜻을 완성한다.
풀이: same과 different의 대비가 문장의 뼈대다. 바로 뒤 "even on a single page"(한 쪽 안에서도)가 철자가 제각각이었음을 강조하므로 different가 알맞다.
헷갈리기 쉬운 답
- usion — diffusion(확산) — 명사라서 복수 명사 ways 앞 형용사 자리에 맞지 않는다.
- ident — diffident(자신감 없는) — 형용사지만 사람의 성격을 나타내는 말이라 ''자신감 없는 방식''은 철자 맥락과 맞지 않는다.
- racts — diffracts(회절시키다) — 동사 3인칭 단수형이라 명사 ways 앞에 올 수 없다.
[어휘] diffusion 확산 · diffident 자신 없는 · standard 표준' WHERE e.exam_code = 'TP-PRACTICE-2026-SET13' AND q.order_no = 10 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'in|brain', q.explanation = '정답: in → brain
근거: brain — the 뒤 주어(명사) 자리다. 첫 문장의 "helps the brain hold on to new information"과 같은 단어로, 잠자는 동안 뇌가 활동을 재생한다는 뜻이다.
풀이: 첫 문장이 수면이 뇌의 기억을 돕는다고 말했으므로, 깊은 잠 동안 무언가를 하는 주체는 뇌(brain)다. 같은 단어 반복이 핵심 단서다.
헷갈리기 쉬운 답
- nd — brand(상표) — 명사지만 ''깊은 잠 동안 상표가 활동을 재생한다''는 의미가 통하지 않는다.
- ve — brave(용감한) — 형용사라서 the 뒤 주어(명사) 자리를 혼자 채울 수 없다.
- ss — brass(놋쇠) — 명사지만 수면·기억이라는 주제와 전혀 관계없다.
[어휘] deep sleep 깊은 잠 · hold on to ~을 붙잡아 두다 · information 정보' WHERE e.exam_code = 'TP-PRACTICE-2026-SET13' AND q.order_no = 11 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'lays|replays', q.explanation = '정답: lays → replays
근거: replays — 주어 the brain(단수) 뒤 현재형 동사 자리이며 목적어 patterns of activity가 이어진다. ''낮의 활동 패턴을 다시 재생한다''는 뜻이다.
풀이: 바로 다음 문장이 "This replay appears to strengthen..."(이 재생이 연결을 강화한다)라고 받으므로, 앞 문장 동사가 replay의 동사형 replays여야 한다. 3인칭 단수 현재형 -s도 확인한다.
헷갈리기 쉬운 답
- tile — reptile(파충류) — 명사라서 주어 the brain 뒤 동사 자리에 올 수 없다.
- lied — replied(대답했다) — 자동사로 쓰여 목적어 patterns를 바로 받을 수 없고, 과거형이라 현재형으로 쓴 글과 시제도 맞지 않는다.
- uted — reputed(~라고 알려진) — 주로 be reputed to 형태로 쓰는 분사 형용사라서 동사 자리에 맞지 않는다.
[어휘] replay 재생하다 · pattern 패턴 · strengthen 강화하다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET13' AND q.order_no = 12 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ivity|activity', q.explanation = '정답: ivity → activity
근거: activity — 전치사 of 뒤 명사 자리다. "patterns of activity"는 ''(뇌의) 활동 패턴''이라는 뜻으로, 셀 수 없는 명사처럼 관사 없이 쓴다.
풀이: of 뒤에는 명사가 와야 하고, 뒤의 that절(낮에 일어난)이 꾸미는 대상이므로 ''일어나는 것''인 활동(activity)이 자연스럽다.
헷갈리기 쉬운 답
- ually — actually(실제로) — 부사라서 전치사 of의 목적어(명사) 자리에 올 수 없다.
- ivate — activate(활성화하다) — 동사라서 "patterns of activate"는 문법적으로 틀린다.
- ivist — activist(운동가) — 셀 수 있는 명사인데 관사 없이 단수로 쓸 수 없고, ''운동가의 패턴''은 뇌 활동과 무관하다.
[어휘] activity 활동 · nerve cell 신경세포 · connection 연결' WHERE e.exam_code = 'TP-PRACTICE-2026-SET13' AND q.order_no = 13 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'urred|occurred', q.explanation = '정답: urred → occurred
근거: occurred — 관계대명사 that(주격) 뒤 동사 자리다. ''우리가 깨어 있는 동안 일어났던 활동''으로, 낮에 있었던 일이므로 과거형이다.
풀이: that이 주어 역할을 하므로 뒤에는 동사가 와야 하고, 목적어 없이 끝나는 자동사가 필요하다. ''일어나다''라는 자동사 occur의 과거형이 맞다.
헷갈리기 쉬운 답
- upied — occupied(차지했다) — 타동사라 목적어가 필요한데 바로 while이 이어져 목적어가 없다. 의미도 ''일어났다''가 아니다.
- asion — occasion(경우, 행사) — 명사라서 관계대명사 that 뒤 동사 자리에 올 수 없다.
- luded — occluded(막았다) — 타동사인데 목적어가 없고, ''활동이 막았다''는 의미도 맞지 않는다.
[어휘] occur 일어나다 · while ~하는 동안 · earlier in the day 그날 더 일찍' WHERE e.exam_code = 'TP-PRACTICE-2026-SET13' AND q.order_no = 14 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ke|awake', q.explanation = '정답: ke → awake
근거: awake — be동사 were 뒤 보어(형용사) 자리다. ''깨어 있는 동안''이라는 뜻으로, 잠(sleep)과 대비된다.
풀이: 깊은 잠 동안 뇌가 재생하는 것은 깨어 있을 때 일어난 활동이므로 awake가 알맞다. 마지막 문장의 "students who stayed awake"에도 같은 단어가 나온다.
헷갈리기 쉬운 답
- rd — award(상) — 명사라서 "we were award"는 수가 맞지 않고 의미도 없다.
- it — await(기다리다) — 동사원형이라 be동사 were 뒤에 올 수 없다.
- ys — aways — 표준 영어 단어가 아니다.
[어휘] awake 깨어 있는 · fragile 연약한 · lasting 오래가는' WHERE e.exam_code = 'TP-PRACTICE-2026-SET13' AND q.order_no = 15 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'bits|orbits', q.explanation = '정답: bits → orbits
근거: orbits(~의 궤도를 돌다) — 주어 the moon(단수) 바로 뒤, 목적어 Earth 앞이므로 3인칭 단수 현재 동사 자리다. "달이 지구 주위를 도는 동안 그 중력이 바닷물을 끌어당긴다"는 뜻이 되어 조수의 원인을 설명하는 글의 흐름과 맞는다.
풀이: ''As + 주어 + 동사 + 목적어'' 구조에서 빈칸은 동사이고, 달과 지구의 관계를 나타내야 한다. 달이 지구를 ''공전한다''는 orbits만 의미와 형태가 모두 맞는다.
헷갈리기 쉬운 답
- ders — orders(명령하다, 주문하다)는 동사 형태는 맞지만 ''달이 지구에게 명령한다''는 뜻이 되어 과학 설명 문맥과 전혀 맞지 않는다.
- gans — organs(기관, 장기)는 명사라서 주어 the moon 뒤 동사 자리에 올 수 없고, 뜻도 무관하다.
- phan — orphan(고아)은 명사이므로 동사 자리에 올 수 없으며 ''달이 지구를 고아로 만든다''는 의미도 성립하지 않는다.
[어휘] orbit 궤도를 돌다 · gravity 중력 · tide 조수, 밀물과 썰물' WHERE e.exam_code = 'TP-PRACTICE-2026-SET14' AND q.order_no = 1 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'lls|pulls', q.explanation = '정답: lls → pulls
근거: pulls(끌어당기다) — 주어 its gravity(단수) 뒤의 동사 자리다. ''pull on ~''은 ''~을 끌어당기다''라는 표현이며, 뒤 문장의 "the moon''s pull is weakest"(달이 끄는 힘이 가장 약한)와도 같은 단어로 이어진다.
풀이: 중력이 하는 일은 ''끌어당기는 것''이고, 단수 주어이므로 -s가 붙은 pulls가 맞다. 이어지는 and creates와도 같은 현재형으로 병렬을 이룬다.
헷갈리기 쉬운 답
- ppy — puppy(강아지)는 명사이므로 동사 자리에 올 수 없고 ''중력이 바다 위에서 강아지''라는 말은 성립하지 않는다.
- pil — pupil(학생, 눈동자)도 명사라서 주어 뒤 동사가 필요한 자리에 맞지 않는다.
- nch — punch(주먹으로 치다)는 동사이긴 하지만 단수 주어 뒤인데 -es가 없어 수 일치가 틀리고, ''중력이 바다를 주먹으로 친다''는 뜻도 어색하다.
[어휘] pull on ~을 끌어당기다 · bulge 불룩한 부분 · ocean 대양' WHERE e.exam_code = 'TP-PRACTICE-2026-SET14' AND q.order_no = 2 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ates|creates', q.explanation = '정답: ates → creates
근거: creates(만들어 내다) — ''its gravity pulls ... and ____ a bulge''에서 and로 pulls와 나란히 연결된 동사 자리다. 중력이 끌어당겨 ''물의 불룩한 부분을 만든다''는 뜻이 된다.
풀이: and 앞의 동사 pulls가 현재형 3인칭 단수이므로 뒤의 동사도 같은 형태(creates)여야 병렬 구조가 맞는다. 의미도 ''끌어당겨서 불룩한 부분을 만든다''로 자연스럽다.
헷갈리기 쉬운 답
- dits — credits(공로를 인정하다, 입금하다)는 동사 형태는 맞지만 ''중력이 물의 불룩한 부분을 입금한다''는 뜻이 되어 의미가 통하지 않는다.
- vice — crevice(갈라진 틈)는 명사라서 and 뒤 동사 자리에 올 수 없다.
- ated — created(만들었다)는 의미는 비슷하지만 과거형이라 앞의 현재형 pulls와 시제가 맞지 않는다. 늘 일어나는 자연 현상은 현재형으로 쓴다(시제 함정).
[어휘] create 만들어 내다 · face ~을 향하다 · weak 약한' WHERE e.exam_code = 'TP-PRACTICE-2026-SET14' AND q.order_no = 3 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ond|second', q.explanation = '정답: ond → second
근거: second(두 번째의) — ''A ____ bulge''에서 관사 A와 명사 bulge 사이의 형용사 자리다. 앞 문장에서 달 쪽에 불룩한 부분이 하나 생겼다고 했고, 이어서 반대편에 ''두 번째'' 불룩한 부분이 생긴다는 내용이며, 뒤의 "these two bulges"(이 두 개의 불룩한 부분)와 정확히 맞는다.
풀이: ''these two bulges''라는 표현이 결정적 단서다. 불룩한 부분이 모두 두 개이므로 빈칸은 second이다.
헷갈리기 쉬운 답
- ret — secret(비밀의)은 형용사 자리에 들어갈 수는 있지만 ''비밀스러운 불룩한 부분''은 과학 설명과 맞지 않고 two bulges와도 연결되지 않는다.
- tor — sector(부문, 구역)는 명사라서 관사와 명사 사이에서 bulge를 꾸미기 어색하고 뜻도 맞지 않는다.
- ure — secure(안전한)는 형용사지만 ''안전한 불룩한 부분''은 문맥과 무관하다.
[어휘] second 두 번째의 · rotate 회전하다, 자전하다 · coastline 해안선' WHERE e.exam_code = 'TP-PRACTICE-2026-SET14' AND q.order_no = 4 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'osite|opposite', q.explanation = '정답: osite → opposite
근거: opposite(반대편의) — ''on the ____ side''에서 정관사 the와 명사 side 사이의 형용사 자리다. 바로 뒤 "where the moon''s pull is weakest"(달의 끌어당기는 힘이 가장 약한 곳)는 달에서 가장 먼 쪽, 즉 ''반대편''을 가리킨다.
풀이: ''on the opposite side''(반대편에)는 고정된 표현이다. 달을 향한 쪽에 하나, 그 반대쪽에 또 하나가 생긴다는 설명이므로 opposite가 맞다.
헷갈리기 쉬운 답
- onent — opponent(상대, 적)는 사람을 뜻하는 명사이므로 side를 꾸며 ''지구의 반대편''이라는 뜻을 만들 수 없다.
- osers — opposers(반대자들)는 복수 명사라서 the와 side 사이에 들어갈 수 없고 뜻도 맞지 않는다.
- ortly — ''opportly''는 영어에 없는 단어다. 철자가 비슷한 opportunity 등을 떠올리게 하는 함정이다.
[어휘] opposite 반대편의 · weakest 가장 약한 · line up 일렬로 늘어서다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET14' AND q.order_no = 5 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ame|became', q.explanation = '정답: ame → became
근거: became(~이 되었다) — ''before it ____ a global commodity''에서 주어 it 뒤의 동사 자리이고, 뒤에 보어(a global commodity)가 온다. 앞부분 "Tea was grown"이 과거 시제이므로 과거형 became이 맞다.
풀이: ''차는 세계적인 상품이 되기 전 수백 년 동안 중국에서 재배되었다''는 뜻이다. become의 과거형 became만 시제와 의미가 모두 맞는다.
헷갈리기 쉬운 답
- ome — become은 뜻은 맞지만 원형이라서 3인칭 단수 주어 it 뒤에 올 수 없고, 과거 이야기라는 시제와도 맞지 않는다(시제·수 일치 함정).
- kon — beckon(손짓하여 부르다)은 동사지만 ''차가 세계적인 상품을 손짓해 불렀다''는 뜻이 되어 의미가 통하지 않고 시제도 틀린다.
- alm — becalm(바람이 없어 배를 멈추게 하다)은 뒤에 보어를 받는 동사가 아니며 문맥과 무관하다.
[어휘] commodity 상품 · global 세계적인 · century 세기' WHERE e.exam_code = 'TP-PRACTICE-2026-SET14' AND q.order_no = 6 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'rying|carrying', q.explanation = '정답: rying → carrying
근거: carrying(나르는 것) — ''began ____ dried leaves to Europe''에서 began 뒤에는 동명사(-ing)나 to부정사가 와서 목적어 역할을 한다. 뒤의 ''dried leaves to Europe''(말린 잎을 유럽으로)와 연결되어 ''상선이 말린 찻잎을 유럽으로 실어 나르기 시작했다''는 뜻이 된다.
풀이: ''carry A to B''(A를 B로 나르다) 구조가 문장에 그대로 보인다. 배가 하는 일로도 ''나르다''가 가장 자연스럽다.
헷갈리기 쉬운 답
- toons — cartoons(만화)는 명사라서 began 뒤에 오면 ''만화를 시작했다''가 되고, 뒤의 dried leaves와 문법적으로 이어지지 않는다.
- eless — careless(부주의한)는 형용사라서 began의 목적어가 될 수 없다.
- nival — carnival(축제)은 명사이며, began carnival dried leaves는 문장이 되지 않는다.
[어휘] merchant ship 상선 · dried 말린 · carry 나르다, 운반하다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET14' AND q.order_no = 7 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ensive|expensive', q.explanation = '정답: ensive → expensive
근거: expensive(비싼) — ''so ____ that only wealthy families could afford it''은 ''so + 형용사 + that''(너무 ~해서 …하다) 구조다. 부유한 가정만 살 수 있었다는 결과와 연결되려면 ''비싸다''는 뜻의 형용사가 필요하다.
풀이: 결과절 ''only wealthy families could afford it''(부자만 감당할 수 있었다)이 원인인 ''값이 비쌌다''를 알려 준다. 그래서 expensive가 맞다.
헷갈리기 쉬운 답
- ertise — expertise(전문 지식)는 명사라서 ''so + 형용사'' 자리에 올 수 없다.
- ansive — expansive(넓은, 광활한)는 형용사 자리는 맞지만 ''음료가 너무 넓어서 부자만 살 수 있었다''는 뜻이 되어 결과와 이어지지 않는다. 철자가 가장 비슷한 함정이다.
- losion — explosion(폭발)은 명사이며 so 뒤에 올 수 없고 뜻도 맞지 않는다.
[어휘] expensive 비싼 · wealthy 부유한 · so ~ that … 너무 ~해서 …하다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET14' AND q.order_no = 8 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ord|afford', q.explanation = '정답: ord → afford
근거: afford(~을 살 여유가 있다) — ''only wealthy families could ____ it''에서 조동사 could 뒤의 동사원형 자리이고, it은 ''차(the drink)''를 가리킨다. 앞의 "so expensive"와 이어져 ''부유한 가정만 그것을 살 형편이 되었다''는 뜻이다.
풀이: ''can/could afford + 물건''은 ''~을 살 경제적 여유가 있다''는 표현이다. 비싸다는 앞 내용과 논리적으로 정확히 맞는 것은 afford뿐이다.
헷갈리기 쉬운 답
- air — affair(일, 사건)는 명사라서 조동사 could 뒤의 동사원형 자리에 올 수 없다.
- irm — affirm(단언하다)은 동사지만 ''부자만 차를 단언할 수 있었다''는 뜻이 되어 의미가 통하지 않는다.
- ect — affect(영향을 주다)는 동사원형이라 문법상 들어갈 수 있지만, ''부자만 차에 영향을 줄 수 있었다''는 뜻이 되어 ''비싸다''는 앞 내용과 연결되지 않는다(형태만 맞는 함정).
[어휘] afford ~할 여유가 있다 · drink 음료 · at first 처음에는' WHERE e.exam_code = 'TP-PRACTICE-2026-SET14' AND q.order_no = 9 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'and|demand', q.explanation = '정답: and → demand
근거: demand(수요) — ''As ____ grew''에서 접속사 As 뒤 주어 자리이며 동사 grew와 짝을 이룬다. 처음에는 비쌌던 차가 점점 퍼졌고, ''수요가 늘어나자'' 상인들이 다른 공급처(plantations)를 찾았다는 흐름이다.
풀이: ''demand grows''(수요가 증가하다)는 경제 문맥의 기본 표현이다. 공급원을 늘리려는 이유가 수요 증가이므로 demand가 맞다.
헷갈리기 쉬운 답
- ise — demise(종말, 사망)는 명사이지만 ''종말이 커지자 상인들이 공급처를 늘렸다''는 뜻이 되어 앞뒤 논리가 반대가 된다.
- ons — demons(악마들)는 복수 명사라 grew와 문법은 맞을 수 있으나 차 무역의 흐름과 전혀 관계가 없다.
- ure — demure(얌전한)는 형용사라서 주어 자리에 올 수 없다.
[어휘] demand 수요 · dependence 의존 · supplier 공급자 · plantation 대농장' WHERE e.exam_code = 'TP-PRACTICE-2026-SET14' AND q.order_no = 10 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ognize|recognize', q.explanation = '정답: ognize → recognize
근거: recognize(알아보다) — ''prepares the immune system to ____ a dangerous germ''에서 to 뒤의 동사원형 자리이고 목적어는 a dangerous germ이다. 백신이 면역 체계가 실제 감염 전에 위험한 병균을 ''알아보도록'' 준비시킨다는 뜻이다.
풀이: 글 전체가 ''미리 보고 기억했다가 나중에 빨리 대응한다''는 내용이므로 ''알아보다''가 핵심이다. to부정사 자리라 원형 recognize가 맞다.
헷갈리기 쉬운 답
- eption — reception(접수, 환영회)은 명사라서 to 뒤의 동사원형 자리에 올 수 없다.
- overed — recovered(회복했다)는 과거형이라 to 뒤에 올 수 없고, 병균을 목적어로 ''회복한다''는 뜻도 맞지 않는다.
- ommend — recommend(추천하다)는 동사원형이라 형태는 맞지만 ''면역 체계가 위험한 병균을 추천한다''는 뜻이 되어 의미가 통하지 않는다.
[어휘] immune system 면역 체계 · germ 병균 · infection 감염' WHERE e.exam_code = 'TP-PRACTICE-2026-SET14' AND q.order_no = 11 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'tain|contain', q.explanation = '정답: tain → contain
근거: contain(~을 포함하다, 담고 있다) — 주어 Most vaccines(복수) 뒤의 동사 자리이고 목적어는 ''a weakened germ or a harmless piece of one''이다. 대부분의 백신에는 약해진 병균이나 그 일부가 ''들어 있다''는 뜻이다.
풀이: 복수 주어이므로 -s 없는 동사원형 형태가 오고, 백신의 ''성분''을 설명하는 문맥이므로 contain이 맞다.
헷갈리기 쉬운 답
- cert — concert(음악회)는 명사라서 동사 자리에 올 수 없다.
- fuse — confuse(혼란스럽게 하다)는 동사지만 ''백신이 약해진 병균을 혼란스럽게 한다''는 뜻이 되어 백신의 구성 설명과 맞지 않는다.
- test — contest(이의를 제기하다, 겨루다)는 동사로 쓰일 수 있으나 ''백신이 병균에 이의를 제기한다''는 의미가 되어 문맥과 무관하다.
[어휘] contain 포함하다 · weakened 약해진 · harmless 무해한' WHERE e.exam_code = 'TP-PRACTICE-2026-SET14' AND q.order_no = 12 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'duce|produce', q.explanation = '정답: duce → produce
근거: produce(만들어 내다, 생산하다) — 주어 white blood cells(복수) 뒤의 동사 자리이고 목적어는 antibodies(항체)다. 백신 성분이 몸에 들어오면 백혈구가 그것에 달라붙는 항체를 ''만든다''는 뜻이다.
풀이: 백혈구와 항체의 관계는 ''만드는 쪽''과 ''만들어지는 것''이다. ''produce antibodies''(항체를 생산하다)는 과학 글에서 자주 쓰는 짝이다.
헷갈리기 쉬운 답
- test — protest(항의하다)는 동사지만 ''백혈구가 항체에 항의한다''는 뜻이 되어 의미가 통하지 않는다.
- file — profile(개요를 쓰다)은 동사로도 쓰이지만 ''항체의 개요를 작성한다''는 뜻이 되어 면역 과정 설명과 맞지 않는다.
- mise — promise(약속하다)는 동사이지만 ''백혈구가 항체를 약속한다''는 의미가 되어 문맥과 맞지 않는다.
[어휘] white blood cell 백혈구 · antibody 항체 · attach to ~에 달라붙다' WHERE e.exam_code = 'TP-PRACTICE-2026-SET14' AND q.order_no = 13 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'ain|remain', q.explanation = '정답: ain → remain
근거: remain(남아 있다) — ''Some of these cells ____ in the body for years''에서 주어 뒤 동사 자리이며 뒤에 목적어 없이 장소(in the body)와 기간(for years)이 온다. 이 세포들 중 일부가 기억 세포로 몸속에 수년간 ''남는다''는 뜻이다.
풀이: 빈칸 뒤에 목적어가 없으므로 자동사가 필요하다. ''remain in + 장소''(~에 남아 있다)가 의미와 구조 모두 맞는다.
헷갈리기 쉬운 답
- ind — remind(상기시키다)는 ''remind 사람 of ~''처럼 목적어가 필요한 타동사라서 바로 in the body가 올 수 없다.
- edy — remedy(치료법)는 명사라서 동사 자리에 올 수 없다.
- ark — remark(말하다, 언급하다)는 동사지만 ''세포가 몸속에서 수년간 언급한다''는 뜻이 되어 의미가 맞지 않는다.
[어휘] remain 남아 있다 · memory cell 기억 세포 · for years 수년 동안' WHERE e.exam_code = 'TP-PRACTICE-2026-SET14' AND q.order_no = 14 AND q.task_type = 'COMPLETE_THE_WORDS';
UPDATE tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id SET q.choices_json = NULL, q.answer_key = 'pond|respond', q.explanation = '정답: pond → respond
근거: respond(반응하다) — ''they ____ so quickly that the person often never feels sick''에서 주어 they(=memory cells) 뒤 동사 자리이고 목적어 없이 부사 so quickly가 온다. 진짜 병균이 나타나면 기억 세포가 ''너무 빨리 반응해서'' 아프지도 않다는 뜻이다.
풀이: ''so + 부사 + that''(너무 ~해서 …하다) 구조이며, 빠르게 ''대응한다''는 뜻의 자동사 respond가 들어가야 결과(아프지 않다)와 이어진다.
헷갈리기 쉬운 답
- idue — residue(잔여물)는 명사라서 주어 they 뒤 동사 자리에 올 수 없다.
- tore — restore(회복시키다)는 목적어가 필요한 타동사인데 빈칸 뒤에 목적어가 없어 문장이 불완전해진다.
- ults — results(결과, 결과로 생기다)는 -s가 붙은 형태라 복수 주어 they와 수 일치가 맞지 않고 의미도 어색하다.
[어휘] respond 반응하다 · appear 나타나다 · sick 아픈' WHERE e.exam_code = 'TP-PRACTICE-2026-SET14' AND q.order_no = 15 AND q.task_type = 'COMPLETE_THE_WORDS';
