-- AP 심리학 실전 1회(객관식 75 + 서술형 2). 문항은 모두 새로 썼다. 만든 곳: ops/testprep-ap
INSERT INTO tp_exams (exam_code, kind, title, subtitle, description, difficulty, time_limit_sec, status, created_by)
VALUES ('TP-AP-PSYCH-01', 'AP', 'AP Psychology Practice 1', '75 multiple choice · 2 free response · 2 h 40 min', '2027년 AP 심리학 시험처럼 객관식 75문항(90분)과 서술형 2문항(70분)을 봅니다. 서술형 1번은 연구 하나를 읽고 분석하는 문제, 2번은 자료 세 편을 근거로 주장을 쓰는 문제입니다. 답은 영어 문장으로 씁니다. 제출하면 서술형을 항목별로 채점합니다.', NULL, 9600, 'PUBLISHED', NULL);
SET @ap = (SELECT exam_id FROM tp_exams WHERE exam_code = 'TP-AP-PSYCH-01');

INSERT INTO tp_questions (exam_id, section, task_type, prompt, body_text, audio_mode, choices_json, answer_key, auto_score, explanation, order_no, ko_help_json) VALUES
(@ap, 'MC', 'AP_PSYCH_MC', 'A fire alarm sounds in the building where Nari works. Her heart begins to race, and she breathes faster. A few minutes later, she learns that the alarm was set off by mistake, and she sits down to rest. Her heart rate slows, and digestion resumes. Which of the following divisions of the nervous system is most directly responsible for the changes that occur while Nari rests?', NULL, 'NONE', '["Sympathetic nervous system", "Parasympathetic nervous system", "Somatic nervous system", "Central nervous system"]', 'B', 1, '정답 (B) Parasympathetic nervous system
근거: Her heart rate slows, and digestion resumes
풀이: 자율 신경계는 위급할 때 몸을 긴장시키는 교감 신경계와 위급한 상황이 지난 뒤 몸을 쉬는 상태로 돌려놓는 부교감 신경계로 나뉜다. 부교감 신경계는 심장 박동을 늦추고 소화를 다시 돕는다. 문제는 나리가 앉아서 쉬는 동안의 변화를 묻는다. 이때 심장이 천천히 뛰고 소화가 다시 시작되었으므로 부교감 신경계가 한 일이다.
오답 풀이
(A) 위급할 때 심장을 빨리 뛰게 하고 소화를 억제하는 신경계다. 쉴 때가 아니라 경보가 울린 직후의 변화를 일으킨다.
(C) 감각 정보를 전하고 팔다리 근육을 뜻대로 움직이게 하는 신경계다. 심장 박동이나 소화는 조절하지 않는다.
(D) 뇌와 척수를 함께 부르는 말이다. 심장과 소화 기관에 직접 신호를 보내 쉬게 하는 것은 말초 신경계에 속한 부교감 신경계다.
[어휘] Sympathetic nervous system 교감 신경계, Parasympathetic nervous system 부교감 신경계', 1, '{"translation": "나리가 일하는 건물에서 화재 경보가 울린다. 나리의 심장이 빨리 뛰고 숨이 가빠진다. 몇 분 뒤 나리는 실수로 울린 경보였다는 것을 알고 앉아서 쉰다. 심장 박동이 느려지고 소화가 다시 시작된다.\\n다음 중 나리가 쉬는 동안 일어난 변화를 가장 직접 일으킨 신경계는 무엇인가?\\n(A) 교감 신경계\\n(B) 부교감 신경계\\n(C) 체성 신경계\\n(D) 중추 신경계", "vocab": [["Sympathetic nervous system", "교감 신경계"], ["Parasympathetic nervous system", "부교감 신경계"]], "solution": "자율 신경계는 위급할 때 몸을 긴장시키는 교감 신경계와 위급한 상황이 지난 뒤 몸을 쉬는 상태로 돌려놓는 부교감 신경계로 나뉜다. 부교감 신경계는 심장 박동을 늦추고 소화를 다시 돕는다. 문제는 나리가 앉아서 쉬는 동안의 변화를 묻는다. 이때 심장이 천천히 뛰고 소화가 다시 시작되었으므로 부교감 신경계가 한 일이다.", "strategy": "1. 묻는 변화가 위급한 순간에 일어났는지, 위험이 지난 뒤에 일어났는지 먼저 본다.\\n2. 심장 박동과 소화가 각각 어느 쪽으로 바뀌었는지 적고 그 변화에 맞는 신경계를 고른다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'A restaurant manager complains that a delivery driver arrived late. The manager saw a news report that the only bridge into town had been closed all morning. Nevertheless, the manager tells the other employees that the delivery was late because the driver is lazy. Which of the following concepts best describes the manager''s explanation?', NULL, 'NONE', '["Fundamental attribution error", "Self-serving bias", "Just-world phenomenon", "In-group bias"]', 'A', 1, '정답 (A) Fundamental attribution error
근거: the only bridge into town had been closed
풀이: 기본적 귀인 오류는 남의 행동을 설명할 때 상황의 영향은 작게 보고 그 사람의 성격은 크게 보는 경향이다. 지배인은 유일한 다리가 막혔다는 뉴스를 보았으므로 늦을 수밖에 없는 상황이 있었다는 것을 안다. 그런데도 배달원이 게을러서 늦었다고 말했다. 상황을 무시하고 성격을 원인으로 들었으므로 기본적 귀인 오류다.
오답 풀이
(B) 자기가 잘되면 자기 덕으로, 잘못되면 남이나 상황 탓으로 돌리는 경향이다. 지배인은 자신의 일이 아니라 배달원의 행동을 설명했다.
(C) 사람은 누구나 자기가 받을 만한 결과를 받는다고 믿는 경향이다. 지배인은 배달원이 벌이나 불행을 당해도 마땅하다고 말하지 않았다.
(D) 자기가 속한 집단의 사람을 다른 집단보다 좋게 보는 경향이다. 지배인이 자기 집단과 다른 집단을 견주어 편드는 내용이 없다.
[어휘] Fundamental attribution error 기본적 귀인 오류, Just-world phenomenon 공정한 세상 현상', 2, '{"translation": "식당 지배인이 배달원의 도착이 늦었다고 불평한다. 지배인은 시내로 들어오는 유일한 다리가 오전 내내 막혔다는 뉴스를 보았다. 그런데도 다른 직원들에게 배달이 늦은 까닭은 배달원이 게으르기 때문이라고 말한다.\\n다음 중 지배인의 설명을 가장 잘 나타내는 개념은 무엇인가?\\n(A) 기본적 귀인 오류\\n(B) 자기 고양 편향\\n(C) 공정한 세상 현상\\n(D) 내집단 편향", "vocab": [["Fundamental attribution error", "기본적 귀인 오류"], ["Just-world phenomenon", "공정한 세상 현상"]], "solution": "기본적 귀인 오류는 남의 행동을 설명할 때 상황의 영향은 작게 보고 그 사람의 성격은 크게 보는 경향이다. 지배인은 유일한 다리가 막혔다는 뉴스를 보았으므로 늦을 수밖에 없는 상황이 있었다는 것을 안다. 그런데도 배달원이 게을러서 늦었다고 말했다. 상황을 무시하고 성격을 원인으로 들었으므로 기본적 귀인 오류다.", "strategy": "1. 자기 행동을 설명하는지 남의 행동을 설명하는지 확인한다.\\n2. 글에 나온 상황의 원인에 밑줄을 긋고, 설명하는 사람이 그것을 원인으로 말했는지 본다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Eli''s new bicycle helmet makes an annoying buzz until the chin strap is fastened. Each time Eli fastens the strap, the buzz stops immediately. Over several weeks, Eli begins to fasten the strap as soon as he sits on his bicycle. Which of the following best explains the increase in Eli''s strap-fastening behavior?', NULL, 'NONE', '["Positive reinforcement", "Positive punishment", "Negative punishment", "Negative reinforcement"]', 'D', 1, '정답 (D) Negative reinforcement
근거: the buzz stops immediately
풀이: 강화는 행동 뒤에 따라온 결과 때문에 그 행동이 늘어나는 것이다. 싫은 것이 사라져서 행동이 늘면 부적 강화라고 한다. 여기서 ‘부적’은 나쁘다는 뜻이 아니라 무엇을 없앤다는 뜻이다. 일라이가 끈을 채우면 거슬리는 소리가 바로 멈추었고, 그 뒤 끈을 채우는 행동이 늘었다. 소리가 없어져서 행동이 늘었으므로 부적 강화다.
오답 풀이
(A) 좋아하는 것을 주어 행동을 늘리는 방법이다. 행동이 늘어난 점은 같지만 일라이는 새로 받은 것이 없고 싫은 소리가 없어졌을 뿐이다.
(B) 싫은 것을 주어 행동을 줄이는 방법이다. 일라이가 끈을 채우면 싫은 소리가 생기는 것이 아니라 사라지고, 행동도 줄지 않고 늘었다.
(C) 좋아하는 것을 빼앗아 행동을 줄이는 방법이다. 없어진 것은 좋아하는 것이 아니라 거슬리는 소리이고 행동은 늘었다.
[어휘] Negative reinforcement 부적 강화, Positive reinforcement 정적 강화', 3, '{"translation": "일라이가 새로 산 자전거 헬멧은 턱끈을 채울 때까지 거슬리는 소리를 낸다. 일라이가 끈을 채우면 소리가 바로 멈춘다. 몇 주가 지나자 일라이는 자전거에 앉자마자 끈을 채우게 되었다.\\n다음 중 일라이가 끈을 더 자주 채우게 된 까닭을 가장 잘 설명하는 것은 무엇인가?\\n(A) 정적 강화\\n(B) 정적 벌\\n(C) 부적 벌\\n(D) 부적 강화", "vocab": [["Negative reinforcement", "부적 강화"], ["Positive reinforcement", "정적 강화"]], "solution": "강화는 행동 뒤에 따라온 결과 때문에 그 행동이 늘어나는 것이다. 싫은 것이 사라져서 행동이 늘면 부적 강화라고 한다. 여기서 ‘부적’은 나쁘다는 뜻이 아니라 무엇을 없앤다는 뜻이다. 일라이가 끈을 채우면 거슬리는 소리가 바로 멈추었고, 그 뒤 끈을 채우는 행동이 늘었다. 소리가 없어져서 행동이 늘었으므로 부적 강화다.", "strategy": "1. 행동이 늘었으면 강화, 줄었으면 벌로 먼저 나눈다.\\n2. 행동 직후 무엇이 생겼으면 정적, 없어졌으면 부적으로 나눈다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Which of the following is the independent variable in this study?', 'Researchers asked 40 adults to study the same map of ten walking routes for four minutes. The next day, the participants were randomly assigned to one of two groups. One group was shown a picture of the landmark where each route began, and the other group was shown only the printed name of each landmark. The participants then drew the routes from memory, and the researchers counted the number of routes drawn correctly. The difference between the group means shown in the graph was statistically significant.

[[img:/testprep/img/ap_psych01_4.svg]]', 'NONE', '["Length of the study period", "Number of routes drawn correctly", "Type of retrieval cue", "Number of routes on the map"]', 'C', 1, '정답 (C) Type of retrieval cue
근거: the other group was shown only the printed name of each landmark
풀이: 독립변수는 연구자가 집단마다 다르게 정한 조건이다. 두 집단은 같은 지도를 같은 시간 동안 공부했다. 달랐던 것은 기억을 꺼낼 때 받은 단서가 사진이었는지 글자로 된 이름이었는지이다. 그러므로 독립변수는 인출 단서의 종류이다.
오답 풀이
(A) 두 집단 모두 4분 동안 공부했으므로 집단마다 다르게 정한 조건이 아니다.
(B) 단서를 준 뒤에 잰 결과이므로 독립변수가 아니라 종속변수다.
(D) 두 집단이 본 지도에는 똑같이 경로 열 개가 있어서 일정하게 유지된 조건이다.
[어휘] independent variable 독립변수, retrieval cue 인출 단서', 4, '{"translation": "연구자들이 성인 40명에게 산책 경로 열 개가 그려진 같은 지도를 4분 동안 공부하게 했다. 다음 날 참가자를 두 집단에 무작위로 배정했다. 한 집단에는 각 경로가 시작되는 곳에 있는 표지물(눈에 띄는 건물이나 지형)의 사진을 보여 주고, 다른 집단에는 그 표지물의 이름만 글자로 보여 주었다. 참가자는 기억에 의지해 경로를 그렸고 연구자들은 바르게 그린 경로의 수를 세었다. 그래프에 나온 두 집단 평균의 차이는 통계적으로 유의했다. (그래프 가로축: 인출 단서(사진, 이름), 세로축: 바르게 그린 경로의 평균 수)\\n다음 중 이 연구의 독립변수는 무엇인가?\\n(A) 공부한 시간\\n(B) 바르게 그린 경로의 수\\n(C) 인출 단서의 종류\\n(D) 지도에 있는 경로의 수", "vocab": [["independent variable", "독립변수"], ["retrieval cue", "인출 단서"]], "solution": "독립변수는 연구자가 집단마다 다르게 정한 조건이다. 두 집단은 같은 지도를 같은 시간 동안 공부했다. 달랐던 것은 기억을 꺼낼 때 받은 단서가 사진이었는지 글자로 된 이름이었는지이다. 그러므로 독립변수는 인출 단서의 종류이다.", "strategy": "1. 두 집단이 한 일을 나란히 적는다.\\n2. 연구자가 집단마다 다르게 준 것과 나중에 잰 것을 구분한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Which of the following conclusions is best supported by the finding that the difference between the groups was statistically significant?', 'Researchers asked 40 adults to study the same map of ten walking routes for four minutes. The next day, the participants were randomly assigned to one of two groups. One group was shown a picture of the landmark where each route began, and the other group was shown only the printed name of each landmark. The participants then drew the routes from memory, and the researchers counted the number of routes drawn correctly. The difference between the group means shown in the graph was statistically significant.

[[img:/testprep/img/ap_psych01_5.svg]]', 'NONE', '["Every participant who saw pictures recalled more routes than every participant who saw names.", "The difference between the groups is unlikely to be due to chance alone.", "The difference is large enough to matter in everyday life.", "The participants are representative of all adults."]', 'B', 1, '정답 (B) The difference between the groups is unlikely to be due to chance alone.
근거: statistically significant
풀이: 통계적으로 유의하다는 말은 관찰된 차이가 우연만으로 나타났다고 보기 어렵다는 뜻이다. 차이가 얼마나 큰지, 모든 사람에게 나타났는지, 표본이 누구를 대표하는지는 이 말만으로 알 수 없다. 그래서 우연만으로 생겼을 가능성이 낮다는 결론만 뒷받침된다.
오답 풀이
(A) 유의성은 집단 평균에 관한 판단이다. 이름을 본 사람 가운데 점수가 더 높은 사람이 있을 수 있다.
(C) 차이의 크기와 쓸모는 효과 크기로 따로 살펴야 하며 유의성과 같은 뜻이 아니다.
(D) 대표성은 참가자를 어떻게 뽑았는지에 달려 있고 유의성 검정으로 알 수 없다.
[어휘] statistically significant 통계적으로 유의한, due to chance 우연 때문에 생긴', 5, '{"translation": "다음 중 두 집단의 차이가 통계적으로 유의했다는 결과가 가장 잘 뒷받침하는 결론은 무엇인가?\\n(A) 사진을 본 모든 참가자가 이름을 본 모든 참가자보다 경로를 더 많이 기억했다.\\n(B) 두 집단의 차이가 우연만으로 생겼을 가능성은 낮다.\\n(C) 그 차이는 일상생활에서 중요할 만큼 크다.\\n(D) 참가자들은 모든 성인을 대표한다.", "vocab": [["statistically significant", "통계적으로 유의한"], ["due to chance", "우연 때문에 생긴"]], "solution": "통계적으로 유의하다는 말은 관찰된 차이가 우연만으로 나타났다고 보기 어렵다는 뜻이다. 차이가 얼마나 큰지, 모든 사람에게 나타났는지, 표본이 누구를 대표하는지는 이 말만으로 알 수 없다. 그래서 우연만으로 생겼을 가능성이 낮다는 결론만 뒷받침된다.", "strategy": "1. 통계 용어의 뜻을 한 문장으로 먼저 말해 본다.\\n2. 모든 사람, 차이의 크기, 표본의 대표성까지 말한 보기는 그 근거가 자료에 있는지 확인한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Which of the following changes to the study would best allow the researchers to investigate context-dependent memory?', 'Researchers asked 40 adults to study the same map of ten walking routes for four minutes. The next day, the participants were randomly assigned to one of two groups. One group was shown a picture of the landmark where each route began, and the other group was shown only the printed name of each landmark. The participants then drew the routes from memory, and the researchers counted the number of routes drawn correctly. The difference between the group means shown in the graph was statistically significant.

[[img:/testprep/img/ap_psych01_6.svg]]', 'NONE', '["Testing half of the participants while they are in a happy mood and half while they are in a sad mood", "Giving half of the participants a practice test before the final test", "Testing half of the participants in the room where they studied and half in a different room", "Testing half of the participants immediately after they study and half one week later"]', 'C', 1, '정답 (C) Testing half of the participants in the room where they studied and half in a different room
근거: context-dependent memory
풀이: 맥락 의존 기억은 정보를 배운 장소와 같은 장소에 있을 때 기억을 더 잘 꺼내는 현상이다. 이를 알아보려면 검사하는 장소가 배운 장소와 같은지 다른지만 달라야 한다. 공부한 방과 다른 방에서 나누어 검사하면 장소의 효과를 볼 수 있다.
오답 풀이
(A) 두 집단 사이에 달라지는 것이 장소가 아니라 기분이다. 기분과 기억의 관계를 다루는 기분 일치 기억을 알아보는 데 가깝다.
(B) 미리 기억을 꺼내 보는 연습이 나중 기억을 높이는지 보는 방법이다. 장소가 아니라 시험 효과를 알아본다.
(D) 시간이 지나면서 얼마나 잊는지 보는 방법이다. 장소가 아니라 망각 곡선과 관련된다.
[어휘] context-dependent memory 맥락 의존 기억, mood 기분', 6, '{"translation": "다음 중 연구를 어떻게 바꾸면 연구자들이 맥락 의존 기억을 가장 잘 조사할 수 있는가?\\n(A) 참가자의 절반은 기쁜 기분일 때, 절반은 슬픈 기분일 때 검사한다.\\n(B) 참가자의 절반에게 최종 검사 전에 연습 검사를 보게 한다.\\n(C) 참가자의 절반은 공부한 방에서, 절반은 다른 방에서 검사한다.\\n(D) 참가자의 절반은 공부한 직후에, 절반은 일주일 뒤에 검사한다.", "vocab": [["context-dependent memory", "맥락 의존 기억"], ["mood", "기분"]], "solution": "맥락 의존 기억은 정보를 배운 장소와 같은 장소에 있을 때 기억을 더 잘 꺼내는 현상이다. 이를 알아보려면 검사하는 장소가 배운 장소와 같은지 다른지만 달라야 한다. 공부한 방과 다른 방에서 나누어 검사하면 장소의 효과를 볼 수 있다.", "strategy": "1. 문제가 묻는 개념을 알아보려면 무엇이 달라져야 하는지 먼저 정한다.\\n2. 보기마다 두 집단 사이에 달라지는 조건을 찾아 그 개념과 맞는지 본다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Researchers compare the reading speeds of identical twins who were separated at birth and raised in different homes. The twins'' reading speeds are very similar. However, the adoption agencies often placed the twins in homes that had similar reading routines. Which of the following best explains why the researchers should not conclude that the similarity in reading speed is due only to heredity?', NULL, 'NONE', '["The adoption agencies randomly assigned genetic traits to the twins.", "Being raised in different homes ensures that the twins'' environments were unrelated.", "Identical twins do not share inherited characteristics.", "Similar environments may have contributed to the twins'' similar reading speeds."]', 'D', 1, '정답 (D) Similar environments may have contributed to the twins'' similar reading speeds.
근거: similar reading routines
풀이: 쌍둥이를 다른 가정에서 키운 연구는 유전과 환경의 영향을 나누어 보려고 한다. 그러려면 두 가정의 환경이 서로 달라야 한다. 그런데 입양 기관은 쌍둥이를 독서 습관이 비슷한 가정에 보낸 경우가 많았다. 읽는 습관이 비슷하면 그것 때문에도 읽기 속도가 비슷해질 수 있다. 환경의 영향이 섞여 있으므로 유전 때문만이라고 결론 내릴 수 없다.
오답 풀이
(A) 입양 기관이 정한 것은 아이를 보낼 가정이다. 유전 특성은 태어날 때 이미 정해져 있어 누가 배정할 수 없다.
(B) 집이 달라도 생활 방식은 비슷할 수 있다. 이 연구에서도 두 가정의 독서 습관이 비슷한 경우가 많았다.
(C) 일란성 쌍둥이는 유전자가 거의 똑같아서 유전의 영향을 알아보는 연구에 자주 참여한다. 사실과 반대다.
[어휘] heredity 유전, Identical twins 일란성 쌍둥이', 7, '{"translation": "연구자들이 태어났을 때 헤어져 서로 다른 가정에서 자란 일란성 쌍둥이의 읽기 속도를 비교한다. 쌍둥이의 읽기 속도는 매우 비슷하다. 그런데 입양 기관이 쌍둥이를 독서 습관이 비슷한 가정에 보낸 경우가 많았다.\\n다음 중 읽기 속도가 비슷한 것이 유전 때문만이라고 결론 내리면 안 되는 까닭을 가장 잘 설명한 것은 무엇인가?\\n(A) 입양 기관이 쌍둥이에게 유전 특성을 무작위로 배정했다.\\n(B) 다른 가정에서 자랐다면 쌍둥이의 환경은 틀림없이 서로 관계가 없다.\\n(C) 일란성 쌍둥이는 물려받은 특성을 공유하지 않는다.\\n(D) 비슷한 환경도 쌍둥이의 비슷한 읽기 속도에 영향을 주었을 수 있다.", "vocab": [["heredity", "유전"], ["Identical twins", "일란성 쌍둥이"]], "solution": "쌍둥이를 다른 가정에서 키운 연구는 유전과 환경의 영향을 나누어 보려고 한다. 그러려면 두 가정의 환경이 서로 달라야 한다. 그런데 입양 기관은 쌍둥이를 독서 습관이 비슷한 가정에 보낸 경우가 많았다. 읽는 습관이 비슷하면 그것 때문에도 읽기 속도가 비슷해질 수 있다. 환경의 영향이 섞여 있으므로 유전 때문만이라고 결론 내릴 수 없다.", "strategy": "1. 비교하는 두 사람이 유전과 환경 가운데 무엇을 함께 가지고 있는지 적는다.\\n2. However 뒤의 문장이 결론을 어떻게 약하게 만드는지 본다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Hana, a four-year-old, calls every instrument with strings a guitar. At a concert, she points to a harp and calls it a "big guitar." After her aunt shows her how the two instruments are played, Hana begins to think of harps as a separate kind of instrument and uses both names correctly. Which of the following concepts best describes the change in Hana''s thinking after her aunt''s explanation?', NULL, 'NONE', '["Assimilation", "Accommodation", "Conservation", "Egocentrism"]', 'B', 1, '정답 (B) Accommodation
근거: think of harps as a separate kind of instrument
풀이: 조절은 새 정보가 이미 가진 생각의 틀(도식)에 맞지 않을 때 그 틀을 바꾸는 일이다. 처음에 이 아이의 틀에서는 줄이 있는 악기가 모두 기타였다. 이모의 설명을 들은 뒤 아이는 하프를 기타와 다른 종류의 악기로 나누었다. 틀 자체를 바꾸었으므로 조절에 해당한다.
오답 풀이
(A) 새 정보를 이미 가진 틀에 그대로 넣는 일이다. 하프를 보고 “큰 기타”라고 부른 처음 행동이 동화이고, 문제는 설명을 들은 뒤의 변화를 묻는다.
(C) 겉모양이 달라져도 양은 같다는 것을 아는 능력이다. 악기의 양이나 수를 비교하는 내용이 없다.
(D) 다른 사람이 보는 것이나 생각이 자기와 다를 수 있음을 알기 어려워하는 특성이다. 다른 사람의 관점에 관한 내용이 없다.
[어휘] Accommodation 조절, Assimilation 동화', 8, '{"translation": "네 살인 하나(Hana)는 줄이 달린 악기를 모두 기타라고 부른다. 음악회에서 하프를 가리키며 “큰 기타”라고 한다. 이모가 두 악기의 연주 방법을 보여 주자, 하나는 하프를 기타와 다른 종류의 악기로 생각하고 두 이름을 바르게 쓰기 시작한다.\\n다음 중 이모의 설명을 들은 뒤 아이의 생각에 일어난 변화를 가장 잘 나타내는 개념은 무엇인가?\\n(A) 동화\\n(B) 조절\\n(C) 보존 개념\\n(D) 자기중심성", "vocab": [["Accommodation", "조절"], ["Assimilation", "동화"]], "solution": "조절은 새 정보가 이미 가진 생각의 틀(도식)에 맞지 않을 때 그 틀을 바꾸는 일이다. 처음에 이 아이의 틀에서는 줄이 있는 악기가 모두 기타였다. 이모의 설명을 들은 뒤 아이는 하프를 기타와 다른 종류의 악기로 나누었다. 틀 자체를 바꾸었으므로 조절에 해당한다.", "strategy": "1. 설명을 듣기 전과 들은 뒤에 물건을 어떻게 나누었는지 적는다.\\n2. 이미 가진 틀에 넣은 것인지, 틀을 바꾼 것인지 구별한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Mai thinks of herself as a generous person, but she turns down a request to spend one hour helping at a neighborhood fundraiser. Later, she feels uncomfortable about her decision. She then tells herself that the fundraiser was not a worthwhile cause, and her discomfort goes away. Which of the following concepts best explains why Mai changed her attitude toward the fundraiser?', NULL, 'NONE', '["Central route to persuasion", "Normative social influence", "Mere exposure effect", "Cognitive dissonance"]', 'D', 1, '정답 (D) Cognitive dissonance
근거: her discomfort goes away
풀이: 인지 부조화는 자기 생각과 행동이 서로 맞지 않을 때 느끼는 불편함이다. 사람은 이 불편함을 줄이려고 태도를 바꾸기도 한다. 마이는 자신이 너그럽다고 생각하면서도 도와 달라는 부탁을 거절해 마음이 불편했다. 이미 한 행동은 바꿀 수 없으므로 도울 만한 행사가 아니었다고 생각을 바꾸었다. 그러자 불편함이 사라졌다.
오답 풀이
(A) 제시된 근거를 꼼꼼히 따져 보고 설득되는 길이다. 마이에게 근거를 들어 설득한 사람이 없다.
(B) 다른 사람에게 인정받거나 거부당하지 않으려고 집단에 맞추는 것이다. 마이는 남의 반응을 걱정한 것이 아니라 혼자 불편해했다.
(C) 같은 대상을 여러 번 접하면 더 좋아하게 되는 현상이다. 마이는 행사를 되풀이해 접하지 않았고 오히려 가치를 낮게 보게 되었다.
[어휘] Cognitive dissonance 인지 부조화, Normative social influence 규범적 사회 영향, worthwhile cause 도울 만한 좋은 일', 9, '{"translation": "마이는 자신이 너그러운 사람이라고 생각하지만 동네 모금 행사에서 한 시간 동안 도와 달라는 부탁을 거절한다. 나중에 자기 결정이 떠올라 마음이 불편하다. 그러다 마이는 그 모금 행사가 애초에 도울 만한 일이 아니었다고 스스로에게 말하고, 불편한 마음이 사라진다.\\n다음 중 마이가 모금 행사에 대한 태도를 바꾼 까닭을 가장 잘 설명하는 개념은 무엇인가?\\n(A) 설득의 중심 경로\\n(B) 규범적 사회 영향\\n(C) 단순 노출 효과\\n(D) 인지 부조화", "vocab": [["Cognitive dissonance", "인지 부조화"], ["Normative social influence", "규범적 사회 영향"], ["worthwhile cause", "도울 만한 좋은 일"]], "solution": "인지 부조화는 자기 생각과 행동이 서로 맞지 않을 때 느끼는 불편함이다. 사람은 이 불편함을 줄이려고 태도를 바꾸기도 한다. 마이는 자신이 너그럽다고 생각하면서도 도와 달라는 부탁을 거절해 마음이 불편했다. 이미 한 행동은 바꿀 수 없으므로 도울 만한 행사가 아니었다고 생각을 바꾸었다. 그러자 불편함이 사라졌다.", "strategy": "1. 주인공이 자신을 어떻게 생각하는지와 실제로 한 행동을 나란히 적는다.\\n2. 태도가 바뀌기 직전과 직후에 어떤 감정이 있었는지 본다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Volunteers in a four-week study of gratitude sign an informed consent form and begin writing in a personal journal every day. After two weeks, one participant tells the researcher that she wants to stop taking part. Which of the following actions by the researcher would best follow ethical guidelines?', NULL, 'NONE', '["Reminding her that she must finish because she signed the consent form", "Requiring her to give an acceptable written reason before she leaves", "Allowing her to leave the study without any penalty", "Replacing her name with a code and requiring her to finish the journal"]', 'C', 1, '정답 (C) Allowing her to leave the study without any penalty
근거: she wants to stop taking part
풀이: 연구 윤리에서 참여는 언제나 스스로 정하는 것이다. 참가자는 시작할지 말지를 정할 수 있고, 시작한 뒤에도 불이익 없이 언제든지 그만둘 수 있다. 이 참가자는 2주 뒤 그만두고 싶다고 말했다. 연구자는 조건이나 벌을 붙이지 말고 그만두게 해야 한다.
오답 풀이
(A) 사전 동의서에 서명했어도 도중에 그만둘 권리는 그대로 남는다. 서명을 이유로 끝까지 하게 하면 윤리 지침에 어긋난다.
(B) 참가자는 그만두는 이유를 설명할 의무가 없다. 연구자가 받아들일 이유를 내야만 떠날 수 있다면 자유롭게 그만둘 수 없다.
(D) 이름을 부호로 바꾸는 것은 비밀 보장에 도움이 된다. 하지만 원하지 않는 참여를 계속하게 하므로 참가자의 요청을 들어준 것이 아니다.
[어휘] informed consent 사전 동의, ethical guidelines 윤리 지침', 10, '{"translation": "감사에 관한 4주짜리 연구에 참여한 자원자들이 사전 동의서에 서명하고 매일 개인 일지를 쓰기 시작한다. 2주 뒤 한 참가자가 연구 참여를 그만두고 싶다고 연구자에게 말한다.\\n다음 중 윤리 지침을 가장 잘 따른 연구자의 행동은 무엇인가?\\n(A) 동의서에 서명했으므로 끝까지 해야 한다고 말한다.\\n(B) 떠나기 전에 받아들일 만한 이유를 글로 내게 한다.\\n(C) 아무 불이익 없이 연구를 그만두게 한다.\\n(D) 이름을 부호로 바꾸고 일지를 끝까지 쓰게 한다.", "vocab": [["informed consent", "사전 동의"], ["ethical guidelines", "윤리 지침"]], "solution": "연구 윤리에서 참여는 언제나 스스로 정하는 것이다. 참가자는 시작할지 말지를 정할 수 있고, 시작한 뒤에도 불이익 없이 언제든지 그만둘 수 있다. 이 참가자는 2주 뒤 그만두고 싶다고 말했다. 연구자는 조건이나 벌을 붙이지 말고 그만두게 해야 한다.", "strategy": "1. 참가자가 무엇을 요청했는지 찾고 그와 관련된 권리를 떠올린다.\\n2. 보기 가운데 일부만 옳은 조치가 있는지 보고, 그 조치가 요청을 실제로 들어주는지 확인한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'While standing in a bakery, Yun looks at a handwritten label with smeared ink and reads it as "flour." That afternoon, Yun sees an identical smeared label in a garden and reads it as "flower." Which of the following best explains why Yun read the identical labels differently?', NULL, 'NONE', '["Bottom-up processing", "Top-down processing", "Sensory adaptation", "Perceptual constancy"]', 'B', 1, '정답 (B) Top-down processing
근거: an identical smeared label
풀이: 하향 처리는 이미 가진 지식이나 기대, 주변 상황을 바탕으로 감각 정보를 해석하는 과정이다. 두 이름표의 글씨는 똑같이 번져 있었다. 그러나 빵집에서는 밀가루를, 정원에서는 꽃을 떠올리기 쉽다. 눈에 들어온 글씨가 같은데도 장소에 따른 기대 때문에 다르게 읽었으므로 하향 처리다.
오답 풀이
(A) 글자의 선이나 모양 같은 감각 정보를 모아 전체를 알아보는 과정이다. 글씨 모양이 똑같았으므로 이것만으로는 다르게 읽은 까닭을 설명할 수 없다.
(C) 같은 자극이 계속될 때 감각이 둔해지는 현상이다. 윤이 글씨를 오래 보아서 잘 느끼지 못하게 된 상황이 아니다.
(D) 거리나 빛이 달라져도 물체의 크기, 모양, 색을 같게 보는 현상이다. 윤은 같은 글씨를 같게 보지 않고 다르게 읽었다.
[어휘] Top-down processing 하향 처리, Bottom-up processing 상향 처리', 11, '{"translation": "윤은 빵집에 서 있다가 잉크가 번진 손글씨 이름표를 보고 “flour(밀가루)”라고 읽는다. 그날 오후 정원에서 똑같이 번진 이름표를 보고 “flower(꽃)”라고 읽는다.\\n다음 중 윤이 똑같은 이름표를 다르게 읽은 까닭을 가장 잘 설명하는 것은 무엇인가?\\n(A) 상향 처리\\n(B) 하향 처리\\n(C) 감각 순응\\n(D) 지각 항상성", "vocab": [["Top-down processing", "하향 처리"], ["Bottom-up processing", "상향 처리"]], "solution": "하향 처리는 이미 가진 지식이나 기대, 주변 상황을 바탕으로 감각 정보를 해석하는 과정이다. 두 이름표의 글씨는 똑같이 번져 있었다. 그러나 빵집에서는 밀가루를, 정원에서는 꽃을 떠올리기 쉽다. 눈에 들어온 글씨가 같은데도 장소에 따른 기대 때문에 다르게 읽었으므로 하향 처리다.", "strategy": "1. 눈에 들어온 자극 자체가 달라졌는지 먼저 본다.\\n2. 자극이 같다면 장소나 기대가 해석을 바꾸었는지 찾는다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'A researcher stimulates a single neuron twice, and both stimuli are above the neuron''s threshold. The second stimulus is stronger than the first and is presented after the neuron has fully recovered from its first action potential. Which of the following best describes the action potential produced by the second stimulus?', NULL, 'NONE', '["It is larger than the first because the stimulus was stronger.", "It is the same size as the first because of the all-or-none principle.", "It is smaller than the first because the neuron is in its refractory period.", "It does not occur because the first stimulus used up the threshold."]', 'B', 1, '정답 (B) It is the same size as the first because of the all-or-none principle.
근거: after the neuron has fully recovered
풀이: 전부 아니면 전무 원리에 따르면 자극이 역치를 넘으면 활동 전위가 일어나고 넘지 못하면 일어나지 않는다. 일단 일어난 활동 전위의 크기는 자극이 얼마나 센지와 관계없이 같다. 두 자극은 모두 역치를 넘었고 뉴런은 첫 활동 전위에서 완전히 회복했다. 그러므로 더 센 두 번째 자극도 첫 번째와 크기가 같은 활동 전위를 일으킨다.
오답 풀이
(A) 자극이 세지면 활동 전위가 더 자주 일어날 수는 있다. 그러나 활동 전위 하나의 크기는 커지지 않는다.
(C) 불응기는 활동 전위가 일어난 직후 뉴런이 다시 반응하기 어려운 짧은 시기다. 두 번째 자극은 뉴런이 완전히 회복한 뒤에 주었다.
(D) 역치는 활동 전위가 일어나는 데 필요한 자극의 최소 세기다. 자극을 줄 때마다 써서 없어지는 것이 아니다.
[어휘] all-or-none principle 전부 아니면 전무 원리, refractory period 불응기, threshold 역치', 12, '{"translation": "연구자가 뉴런 하나에 역치를 넘는 자극을 두 번 준다. 두 번째 자극은 첫 번째보다 강하고, 뉴런이 첫 번째 활동 전위에서 완전히 회복한 뒤에 준다.\\n다음 중 두 번째 자극이 일으킨 활동 전위를 가장 잘 설명한 것은 무엇인가?\\n(A) 자극이 더 강했으므로 첫 번째보다 크다.\\n(B) 전부 아니면 전무 원리에 따라 첫 번째와 크기가 같다.\\n(C) 뉴런이 불응기에 있으므로 첫 번째보다 작다.\\n(D) 첫 번째 자극이 역치를 다 써 버렸으므로 일어나지 않는다.", "vocab": [["all-or-none principle", "전부 아니면 전무 원리"], ["refractory period", "불응기"], ["threshold", "역치"]], "solution": "전부 아니면 전무 원리에 따르면 자극이 역치를 넘으면 활동 전위가 일어나고 넘지 못하면 일어나지 않는다. 일단 일어난 활동 전위의 크기는 자극이 얼마나 센지와 관계없이 같다. 두 자극은 모두 역치를 넘었고 뉴런은 첫 활동 전위에서 완전히 회복했다. 그러므로 더 센 두 번째 자극도 첫 번째와 크기가 같은 활동 전위를 일으킨다.", "strategy": "1. 자극이 역치를 넘었는지, 뉴런이 회복했는지 두 가지를 확인한다.\\n2. 활동 전위의 횟수와 활동 전위 하나의 크기를 구별한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Which of the following research methods did the researchers use?', 'Researchers asked eight office workers to record the number of minutes they spent on an afternoon break and to rate their tension at the end of the day on a scale from 0 (none) to 10 (extreme). The researchers did not tell the workers how long to rest. The scatterplot shows the results.

[[img:/testprep/img/ap_psych01_13.svg]]', 'NONE', '["Meta-analysis", "Experiment", "Case study", "Correlational study"]', 'D', 1, '정답 (D) Correlational study
근거: did not tell the workers how long to rest
풀이: 상관 연구는 연구자가 변수를 바꾸지 않고 두 변수를 재어 함께 달라지는지 알아보는 방법이다. 연구자들은 근로자에게 얼마나 쉬라고 정해 주지 않았다. 각자 쉰 시간과 긴장 점수를 적게 하고 두 값의 관계를 산점도로 나타냈으므로 상관 연구다.
오답 풀이
(A) 같은 주제를 다룬 여러 연구의 결과를 통계로 합치는 방법이다. 이 연구는 근로자 여덟 명에게서 새 자료를 모았다.
(B) 연구자가 독립변수를 조작하고 참가자를 조건에 무작위로 배정하는 방법이다. 여기서는 쉬는 시간을 근로자가 스스로 정했다.
(C) 한 사람이나 작은 집단을 여러 자료로 깊이 조사하는 방법이다. 이 연구는 여덟 명에게서 두 가지 값만 재어 관계를 보았다.
[어휘] Correlational study 상관 연구, Meta-analysis 메타 분석', 13, '{"translation": "연구자들이 사무직 근로자 여덟 명에게 오후에 쉰 시간을 분 단위로 적고, 하루가 끝날 때의 긴장을 0(전혀 없음)에서 10(매우 심함)까지의 점수로 매기게 했다. 얼마나 쉬라고 정해 주지는 않았다. 산점도는 결과를 보여 준다. (가로축: 휴식 시간(분), 세로축: 긴장 점수)\\n다음 중 연구자들이 사용한 연구 방법은 무엇인가?\\n(A) 메타 분석\\n(B) 실험\\n(C) 사례 연구\\n(D) 상관 연구", "vocab": [["Correlational study", "상관 연구"], ["Meta-analysis", "메타 분석"]], "solution": "상관 연구는 연구자가 변수를 바꾸지 않고 두 변수를 재어 함께 달라지는지 알아보는 방법이다. 연구자들은 근로자에게 얼마나 쉬라고 정해 주지 않았다. 각자 쉰 시간과 긴장 점수를 적게 하고 두 값의 관계를 산점도로 나타냈으므로 상관 연구다.", "strategy": "1. 연구자가 조건을 정해 주었는지, 있는 그대로 재기만 했는지 찾는다.\\n2. 자료를 새로 모았는지, 한 사람을 깊이 조사했는지 확인한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Which of the following correlation coefficients best represents the relationship shown in the scatterplot?', 'Researchers asked eight office workers to record the number of minutes they spent on an afternoon break and to rate their tension at the end of the day on a scale from 0 (none) to 10 (extreme). The researchers did not tell the workers how long to rest. The scatterplot shows the results.

[[img:/testprep/img/ap_psych01_14.svg]]', 'NONE', '["\\\\(r = 0.95\\\\)", "\\\\(r = -0.95\\\\)", "\\\\(r = -1.00\\\\)", "\\\\(r = -0.05\\\\)"]', 'B', 1, '정답 (B) \\(r = -0.95\\)
근거: scatterplot
풀이: 상관계수의 부호는 관계의 방향을, 절댓값은 점들이 한 직선에 얼마나 가까이 모였는지를 나타낸다. 휴식이 길수록 긴장 점수가 대체로 낮으므로 부호는 음수다. 점들이 직선 가까이에 모였지만 모두 한 직선 위에 있지는 않으므로 \\(-1.00\\)이 아니라 \\(-0.95\\)가 알맞다.
오답 풀이
(A) 양의 상관이면 휴식이 길수록 긴장도 높아야 하는데 점들은 오른쪽으로 갈수록 내려간다.
(C) 모든 점이 한 직선 위에 있을 때의 값인데 6분과 10분의 점은 직선에서 벗어나 있다.
(D) 0에 가까운 값은 뚜렷한 방향이 없다는 뜻인데 점들은 분명히 아래로 향한다.
[어휘] correlation coefficients 상관계수, scatterplot 산점도', 14, '{"translation": "다음 중 산점도에 나타난 관계를 가장 잘 나타내는 상관계수는 무엇인가?\\n(A) \\\\(r = 0.95\\\\)\\n(B) \\\\(r = -0.95\\\\)\\n(C) \\\\(r = -1.00\\\\)\\n(D) \\\\(r = -0.05\\\\)", "vocab": [["correlation coefficients", "상관계수"], ["scatterplot", "산점도"]], "solution": "상관계수의 부호는 관계의 방향을, 절댓값은 점들이 한 직선에 얼마나 가까이 모였는지를 나타낸다. 휴식이 길수록 긴장 점수가 대체로 낮으므로 부호는 음수다. 점들이 직선 가까이에 모였지만 모두 한 직선 위에 있지는 않으므로 \\\\(-1.00\\\\)이 아니라 \\\\(-0.95\\\\)가 알맞다.", "strategy": "1. 왼쪽에서 오른쪽으로 점들이 올라가는지 내려가는지 보고 부호를 정한다.\\n2. 점들이 한 직선에 얼마나 가까운지 보고 절댓값을 고른다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Dara''s old car breaks down for the third time this month. She cannot afford a new car, and no one can repair the old one until next week. Feeling very frustrated, Dara goes to a quiet park, breathes slowly, and listens to music until she feels calm. Which of the following concepts best describes the way Dara coped with the stress?', NULL, 'NONE', '["Problem-focused coping", "Emotion-focused coping", "The tend-and-befriend response", "Posttraumatic growth"]', 'B', 1, '정답 (B) Emotion-focused coping
근거: breathes slowly, and listens to music until she feels calm
풀이: 정서 중심 대처는 스트레스의 원인을 바꾸지 않고 스트레스 때문에 생긴 감정을 다스리는 방법이다. 다라는 차를 고치거나 새로 살 방법을 찾지 않고 숨을 천천히 쉬며 음악을 들어 답답한 마음을 가라앉혔다. 감정을 다룬 행동이므로 정서 중심 대처다.
오답 풀이
(A) 스트레스의 원인을 직접 해결하는 방법인데 다라는 차 문제를 처리하지 않았다.
(C) 스트레스를 받을 때 남을 돌보거나 다른 사람과 가까이하려는 반응인데 다라는 혼자 공원에 갔다.
(D) 큰 충격을 겪은 뒤 이전보다 성장하는 경험인데 그런 변화가 나오지 않는다.
[어휘] Problem-focused coping 문제 중심 대처, Emotion-focused coping 정서 중심 대처', 15, '{"translation": "다라의 오래된 차가 이번 달에 세 번째로 고장 났다. 새 차를 살 돈은 없고, 다음 주까지는 아무도 차를 고쳐 줄 수 없다. 다라는 몹시 답답해서 조용한 공원에 가 천천히 숨을 쉬고 음악을 들으며 마음을 가라앉힌다.\\n다음 중 다라가 스트레스에 대처한 방법을 가장 잘 나타내는 개념은 무엇인가?\\n(A) 문제 중심 대처\\n(B) 정서 중심 대처\\n(C) 돌봄과 어울림 반응\\n(D) 외상 후 성장", "vocab": [["Problem-focused coping", "문제 중심 대처"], ["Emotion-focused coping", "정서 중심 대처"]], "solution": "정서 중심 대처는 스트레스의 원인을 바꾸지 않고 스트레스 때문에 생긴 감정을 다스리는 방법이다. 다라는 차를 고치거나 새로 살 방법을 찾지 않고 숨을 천천히 쉬며 음악을 들어 답답한 마음을 가라앉혔다. 감정을 다룬 행동이므로 정서 중심 대처다.", "strategy": "1. 스트레스의 원인과 그 때문에 생긴 감정을 나누어 적는다.\\n2. 사람이 한 행동이 둘 가운데 무엇을 바꾸려는 것인지 본다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Researchers want to understand how fine motor skills develop during childhood. They recruit 60 five-year-old children and measure how quickly each child can tie a shoelace. The researchers then test the same children every spring until the children are nine years old. Which of the following research designs did the researchers use?', NULL, 'NONE', '["Longitudinal", "Cross-sectional", "Meta-analysis", "Experimental"]', 'A', 1, '정답 (A) Longitudinal
근거: test the same children every spring
풀이: 종단 연구는 같은 사람들을 오랫동안 여러 번 조사해 시간에 따라 어떻게 변하는지 보는 설계다. 연구자들은 다섯 살 어린이 60명을 모은 뒤 아홉 살이 될 때까지 해마다 같은 어린이들을 다시 검사했다. 같은 사람을 되풀이해 조사했으므로 종단 연구다.
오답 풀이
(B) 나이가 다른 여러 집단을 한 시점에 비교하는 설계다. 이 연구는 나이가 같은 한 집단을 여러 해 동안 따라갔다.
(C) 이미 나온 여러 연구의 결과를 통계로 합치는 방법이다. 이 연구에서는 어린이가 신발 끈을 매는 속도를 직접 쟀다.
(D) 연구자가 조건을 다르게 주고 참가자를 무작위로 배정하는 설계다. 나이는 연구자가 조작할 수 없고 집단을 나누지도 않았다.
[어휘] Longitudinal 종단 연구의, Cross-sectional 횡단 연구의', 16, '{"translation": "연구자들이 어린 시절에 소근육 운동 기술(손을 섬세하게 쓰는 기술)이 어떻게 발달하는지 알아보려고 한다. 다섯 살 어린이 60명을 모아 신발 끈을 얼마나 빨리 매는지 잰다. 그리고 아홉 살이 될 때까지 해마다 봄에 같은 어린이들을 다시 검사한다.\\n다음 중 연구자들이 사용한 연구 설계는 무엇인가?\\n(A) 종단 연구\\n(B) 횡단 연구\\n(C) 메타 분석\\n(D) 실험 연구", "vocab": [["Longitudinal", "종단 연구의"], ["Cross-sectional", "횡단 연구의"]], "solution": "종단 연구는 같은 사람들을 오랫동안 여러 번 조사해 시간에 따라 어떻게 변하는지 보는 설계다. 연구자들은 다섯 살 어린이 60명을 모은 뒤 아홉 살이 될 때까지 해마다 같은 어린이들을 다시 검사했다. 같은 사람을 되풀이해 조사했으므로 종단 연구다.", "strategy": "1. 측정을 한 번 했는지 여러 번 했는지 센다.\\n2. 여러 번 쟀다면 매번 같은 사람인지 확인한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Inez watches a dramatic news report about passengers who waited for hours because a ferry was delayed. The next day, a friend asks her how often ferries are late, and the scenes from the report immediately come to mind. Inez answers that about half of all ferries are late, although only one in twenty actually is. Which of the following best explains Inez''s estimate?', NULL, 'NONE', '["Gambler''s fallacy", "Representativeness heuristic", "Mental set", "Availability heuristic"]', 'D', 1, '정답 (D) Availability heuristic
근거: immediately come to mind
풀이: 가용성 어림법은 어떤 일이 머리에 쉽게 떠오를수록 그 일이 자주 일어난다고 판단하는 방법이다. 친구가 묻자 이네스에게는 전날 본 뉴스의 장면이 바로 떠올랐다. 그래서 스무 척 가운데 한 척만 늦는데도 절반쯤이 늦는다고 대답했다. 실제 횟수가 아니라 떠오르기 쉬운 정도로 판단했으므로 가용성 어림법이다.
오답 풀이
(A) 앞에 나온 우연한 결과 때문에 다음 결과가 달라질 것이라고 믿는 오류다. 이네스는 다음 배가 늦을지 예측한 것이 아니다.
(B) 어떤 대상이 전형적인 모습과 얼마나 닮았는지로 어디에 속하는지 판단하는 방법이다. 여기서는 닮은 정도가 아니라 얼마나 자주 일어나는지를 판단했다.
(C) 전에 통했던 방법만 계속 쓰려는 경향이다. 이네스는 문제를 푸는 방법을 고른 것이 아니라 횟수를 어림했다.
[어휘] Availability heuristic 가용성 어림법, Representativeness heuristic 대표성 어림법, Mental set 마음 갖춤새', 17, '{"translation": "이네스는 배가 늦어져 승객들이 여러 시간 기다렸다는 극적인 뉴스 보도를 본다. 다음 날 친구가 배가 얼마나 자주 늦느냐고 묻자 뉴스에 나온 장면이 바로 떠오른다. 이네스는 배의 절반쯤이 늦는다고 대답하지만 실제로는 스무 척 가운데 한 척만 늦는다.\\n다음 중 이네스의 추정을 가장 잘 설명하는 것은 무엇인가?\\n(A) 도박사의 오류\\n(B) 대표성 어림법\\n(C) 마음 갖춤새\\n(D) 가용성 어림법", "vocab": [["Availability heuristic", "가용성 어림법"], ["Representativeness heuristic", "대표성 어림법"], ["Mental set", "마음 갖춤새"]], "solution": "가용성 어림법은 어떤 일이 머리에 쉽게 떠오를수록 그 일이 자주 일어난다고 판단하는 방법이다. 친구가 묻자 이네스에게는 전날 본 뉴스의 장면이 바로 떠올랐다. 그래서 스무 척 가운데 한 척만 늦는데도 절반쯤이 늦는다고 대답했다. 실제 횟수가 아니라 떠오르기 쉬운 정도로 판단했으므로 가용성 어림법이다.", "strategy": "1. 주인공이 무엇을 판단했는지 적는다. 얼마나 자주 일어나는지인지, 어떤 종류에 속하는지인지 나눈다.\\n2. 판단할 때 실제 수치 대신 무엇에 기댔는지 찾는다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Tom injures his brain in a cycling accident. The muscles in his arms and legs are still strong. However, when he reaches for a cup, his hand often moves past it, and he loses his balance when he stands on one foot. His memory and vision have not changed. Which of the following parts of the brain was most likely damaged?', NULL, 'NONE', '["Hippocampus", "Hypothalamus", "Cerebellum", "Occipital lobe"]', 'C', 1, '정답 (C) Cerebellum
근거: his hand often moves past it, and he loses his balance
풀이: 소뇌는 움직임의 크기와 때를 맞추고 몸의 균형을 잡는 일을 맡는다. 톰은 팔다리의 힘이 여전히 센데도 컵을 잡으려는 손이 컵을 지나친다. 한 발로 서면 균형도 잃는다. 힘이 약해진 것이 아니라 움직임을 맞추고 균형을 잡는 데 문제가 생겼으므로 소뇌를 다쳤을 가능성이 크다.
오답 풀이
(A) 새로운 사실과 사건을 기억으로 만드는 일을 맡는다. 톰의 기억은 달라지지 않았다고 했다.
(B) 배고픔, 갈증, 체온을 조절하고 호르몬 분비에 관여한다. 손의 움직임이나 몸의 균형을 맞추는 곳이 아니다.
(D) 눈으로 본 정보를 처리한다. 톰의 시력은 달라지지 않았으므로 손이 컵을 지나치는 까닭이 될 수 없다.
[어휘] Cerebellum 소뇌, Hypothalamus 시상하부, Hippocampus 해마', 18, '{"translation": "톰은 자전거 사고로 뇌를 다친다. 팔과 다리의 근육 힘은 여전히 세다. 그러나 컵을 잡으려고 하면 손이 컵을 지나치는 일이 잦고, 한 발로 서면 균형을 잃는다. 기억과 시력은 달라지지 않았다.\\n다음 중 톰이 다쳤을 가능성이 가장 큰 뇌 부위는 어디인가?\\n(A) 해마\\n(B) 시상하부\\n(C) 소뇌\\n(D) 후두엽", "vocab": [["Cerebellum", "소뇌"], ["Hypothalamus", "시상하부"], ["Hippocampus", "해마"]], "solution": "소뇌는 움직임의 크기와 때를 맞추고 몸의 균형을 잡는 일을 맡는다. 톰은 팔다리의 힘이 여전히 센데도 컵을 잡으려는 손이 컵을 지나친다. 한 발로 서면 균형도 잃는다. 힘이 약해진 것이 아니라 움직임을 맞추고 균형을 잡는 데 문제가 생겼으므로 소뇌를 다쳤을 가능성이 크다.", "strategy": "1. 그대로인 능력을 먼저 지워 관계없는 뇌 부위를 뺀다.\\n2. 문제가 생긴 능력들을 모두 맡는 부위를 찾는다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'A manager wants to measure conscientiousness among the employees at a company. One week before promotions are announced, the manager asks each employee to rate how dependable he or she is on a scale from 1 to 10 and to sign the form. Nearly all of the employees rate themselves as a 9 or a 10. Which of the following most likely reduced the accuracy of the ratings?', NULL, 'NONE', '["Social desirability bias", "Hindsight bias", "The placebo effect", "Random assignment"]', 'A', 1, '정답 (A) Social desirability bias
근거: One week before promotions are announced
풀이: 사회적 바람직성 편향은 실제 모습보다 남에게 좋게 보일 답을 하는 경향이다. 직원들은 승진 발표를 일주일 앞두고 이름을 적은 응답지로 관리자에게 자신을 평가해야 했다. 좋게 보이고 싶은 마음이 커지는 상황이다. 거의 모두가 9점이나 10점을 주었으므로 점수가 실제보다 부풀려졌을 가능성이 크다.
오답 풀이
(B) 결과를 안 뒤에 처음부터 알고 있었다고 여기는 경향인데 결과가 아직 나오지 않았다.
(C) 효과가 없는 처치를 받고도 기대 때문에 변화가 나타나는 현상인데 처치가 없었다.
(D) 참가자를 실험 집단으로 나누는 절차인데 이 설문에서는 집단을 나누지 않았다.
[어휘] conscientiousness 성실성, Social desirability bias 사회적 바람직성 편향', 19, '{"translation": "회사 관리자가 직원의 성실성을 재려고 한다. 승진자가 발표되기 일주일 전, 관리자는 직원마다 자기가 얼마나 믿을 만한 사람인지 1에서 10까지로 평가하고 응답지에 서명하게 한다. 거의 모든 직원이 자신을 9점이나 10점으로 평가한다.\\n다음 중 이 평가의 정확성을 떨어뜨렸을 가능성이 가장 큰 것은 무엇인가?\\n(A) 사회적 바람직성 편향\\n(B) 사후 확신 편향\\n(C) 위약 효과\\n(D) 무작위 배정", "vocab": [["conscientiousness", "성실성"], ["Social desirability bias", "사회적 바람직성 편향"]], "solution": "사회적 바람직성 편향은 실제 모습보다 남에게 좋게 보일 답을 하는 경향이다. 직원들은 승진 발표를 일주일 앞두고 이름을 적은 응답지로 관리자에게 자신을 평가해야 했다. 좋게 보이고 싶은 마음이 커지는 상황이다. 거의 모두가 9점이나 10점을 주었으므로 점수가 실제보다 부풀려졌을 가능성이 크다.", "strategy": "1. 누가 답했는지 드러나는 조사인지 본다.\\n2. 답에 따라 응답자가 얻거나 잃을 것이 있는지 찾는다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'During a routine checkup at a hospital, a nurse gently strokes the cheek of a two-day-old infant. The infant turns her head toward the nurse''s hand and opens her mouth. The infant has not been taught to do this, and other healthy newborns respond in the same way when their cheeks are touched. Which of the following is demonstrated by the infant''s behavior?', NULL, 'NONE', '["Imprinting", "The rooting reflex", "Habituation", "Fine motor coordination"]', 'B', 1, '정답 (B) The rooting reflex
근거: turns her head toward the nurse''s hand and opens her mouth
풀이: 찾기 반사는 신생아의 뺨을 건드리면 그쪽으로 머리를 돌리고 입을 벌리는 타고난 반응이다. 젖을 찾는 데 도움이 된다. 아기가 배우지 않았는데도 뺨을 만진 쪽으로 머리를 돌렸고 다른 신생아도 똑같이 반응하므로 찾기 반사에 해당한다.
오답 풀이
(A) 일부 동물이 태어나서 처음 본 대상을 따라다니는 현상으로 뺨에 닿은 자극과 관계가 없다.
(C) 같은 자극이 되풀이될 때 반응이 줄어드는 현상인데 아기는 자극에 뚜렷이 반응했다.
(D) 손가락의 작은 근육을 조절하는 기술로 자라면서 발달하며 머리를 돌리는 반응과 다르다.
[어휘] rooting reflex 찾기 반사, Imprinting 각인', 20, '{"translation": "병원 정기 검진에서 간호사가 생후 이틀 된 아기의 뺨을 살짝 쓰다듬는다. 아기는 간호사의 손 쪽으로 머리를 돌리고 입을 벌린다. 아기는 이 행동을 배운 적이 없고, 다른 건강한 신생아도 뺨을 건드리면 같은 행동을 보인다.\\n다음 중 아기의 행동이 보여 주는 것은 무엇인가?\\n(A) 각인\\n(B) 찾기 반사\\n(C) 습관화\\n(D) 소근육 협응", "vocab": [["rooting reflex", "찾기 반사"], ["Imprinting", "각인"]], "solution": "찾기 반사는 신생아의 뺨을 건드리면 그쪽으로 머리를 돌리고 입을 벌리는 타고난 반응이다. 젖을 찾는 데 도움이 된다. 아기가 배우지 않았는데도 뺨을 만진 쪽으로 머리를 돌렸고 다른 신생아도 똑같이 반응하므로 찾기 반사에 해당한다.", "strategy": "1. 몸의 어디를 자극했고 어떤 움직임이 나왔는지 적는다.\\n2. 타고난 반응인지, 배우거나 자라면서 생기는 능력인지 나눈다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Researchers ask 200 teenagers to rate how strongly people in their community expect boys and girls to choose different hobbies. The average rating is high. The researchers conclude that the teenagers strongly believe that boys and girls should choose different hobbies. Which of the following most accurately explains why this conclusion is flawed?', NULL, 'NONE', '["The researchers did not manipulate the teenagers'' beliefs about hobbies.", "The high ratings show that most of the teenagers did not answer the survey.", "The survey asked about community expectations, not the teenagers'' own beliefs.", "The expectations of a community cannot be measured with a rating scale."]', 'C', 1, '정답 (C) The survey asked about community expectations, not the teenagers'' own beliefs.
근거: how strongly people in their community expect
풀이: 연구가 알아보려는 것을 실제로 쟀는지 확인해야 하는 문항이다. 설문은 십 대에게 지역 사회 사람들이 무엇을 기대하는지 물었다. 그런데 연구자들은 십 대 자신이 그렇게 믿는다고 결론 내렸다. 주변 사람들의 기대가 강하다고 느끼면서도 본인은 반대할 수 있다. 본인의 믿음은 묻지 않았으므로 이 결론은 잘못되었다.
오답 풀이
(A) 믿음을 알아보려고 믿음을 조작할 필요는 없다. 설문으로도 물을 수 있으며, 문제는 본인의 믿음을 묻지 않았다는 데 있다.
(B) 점수가 높다는 것은 십 대가 높은 점수로 답했다는 뜻이다. 응답하지 않은 사람이 많았다는 뜻이 아니다.
(D) 지역 사회의 기대가 얼마나 강하다고 느끼는지는 점수로 매길 수 있다. 재는 방법이 아니라 점수를 잘못 해석한 것이 문제다.
[어휘] expectations 기대, flawed 잘못된', 21, '{"translation": "연구자들이 십 대 200명에게 지역 사회가 남자와 여자에게 서로 다른 취미를 고르기를 얼마나 강하게 기대하는지 점수로 매기게 한다. 평균 점수가 높다. 연구자들은 십 대들이 남자와 여자가 서로 다른 취미를 골라야 한다고 강하게 믿는다고 결론 내린다.\\n다음 중 이 결론이 잘못된 까닭을 가장 정확하게 설명한 것은 무엇인가?\\n(A) 연구자가 취미에 대한 십 대의 믿음을 조작하지 않았다.\\n(B) 높은 점수는 십 대 대부분이 설문에 답하지 않았음을 보여 준다.\\n(C) 설문은 십 대 자신의 믿음이 아니라 지역 사회의 기대를 물었다.\\n(D) 지역 사회의 기대는 평정 척도로 잴 수 없다.", "vocab": [["expectations", "기대"], ["flawed", "잘못된"]], "solution": "연구가 알아보려는 것을 실제로 쟀는지 확인해야 하는 문항이다. 설문은 십 대에게 지역 사회 사람들이 무엇을 기대하는지 물었다. 그런데 연구자들은 십 대 자신이 그렇게 믿는다고 결론 내렸다. 주변 사람들의 기대가 강하다고 느끼면서도 본인은 반대할 수 있다. 본인의 믿음은 묻지 않았으므로 이 결론은 잘못되었다.", "strategy": "1. 설문이 누구의 생각을 물었는지 찾아 밑줄을 긋는다.\\n2. 결론에서 말하는 사람이 설문에서 물은 사람과 같은지 견준다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'A music teacher plays a short tune with six notes and asks Sal to sing it with the last three notes in reverse order. Sal keeps the tune in mind while mentally rearranging the notes, and then he sings the new version correctly. Which of the following memory systems did Sal use most directly before he began to sing?', NULL, 'NONE', '["Working memory", "Echoic memory", "Procedural memory", "Autobiographical memory"]', 'A', 1, '정답 (A) Working memory
근거: keeps the tune in mind while mentally rearranging the notes
풀이: 작업 기억은 필요한 정보를 잠시 마음에 담아 두면서 그 정보를 다루는 기억이다. 살은 들은 곡조를 잊지 않게 담아 둔 채 마지막 세 음의 순서를 바꾸었다. 정보를 붙잡아 두는 일과 바꾸는 일을 함께 했으므로 작업 기억을 쓴 것이다.
오답 풀이
(B) 방금 들은 소리가 몇 초 동안 그대로 남아 있는 감각 기억이다. 소리의 흔적만 남길 뿐 음의 순서를 바꾸지는 못한다.
(C) 자전거 타기처럼 몸에 익은 기술에 관한 오래가는 기억이다. 살은 익힌 기술을 꺼낸 것이 아니라 방금 들은 음을 바꾸었다.
(D) 자기가 살면서 겪은 일에 관한 기억이다. 살이 지난 경험을 떠올린 내용이 없다.
[어휘] Working memory 작업 기억, Echoic memory 음향 기억(청각 감각 기억)', 22, '{"translation": "음악 선생님이 여섯 음으로 된 짧은 곡조를 연주하고 살에게 마지막 세 음을 거꾸로 바꾸어 불러 보라고 한다. 살은 곡조를 마음속에 담아 둔 채 음의 순서를 머릿속으로 바꾼 다음, 새로 만든 곡조를 바르게 부른다.\\n다음 중 노래를 부르기 전에 살이 가장 직접 사용한 기억 체계는 무엇인가?\\n(A) 작업 기억\\n(B) 음향 기억(청각 감각 기억)\\n(C) 절차 기억\\n(D) 자전적 기억", "vocab": [["Working memory", "작업 기억"], ["Echoic memory", "음향 기억(청각 감각 기억)"]], "solution": "작업 기억은 필요한 정보를 잠시 마음에 담아 두면서 그 정보를 다루는 기억이다. 살은 들은 곡조를 잊지 않게 담아 둔 채 마지막 세 음의 순서를 바꾸었다. 정보를 붙잡아 두는 일과 바꾸는 일을 함께 했으므로 작업 기억을 쓴 것이다.", "strategy": "1. 정보를 방금 들었는지, 오래전에 배웠는지 본다.\\n2. 정보를 담아 두기만 했는지, 마음속에서 바꾸기도 했는지 찾는다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Based on the table, what is the median number of awakenings?', 'Before testing whether a small reading light affects sleep, researchers recorded the number of times that each of five adults woke up during one night in a sleep laboratory. The light was turned off for the entire night. The data are shown in the table.
|Adult|A|B|C|D|E|
|Awakenings|3|1|8|2|1|', 'NONE', '["2", "1", "3", "7"]', 'A', 1, '정답 (A) 2
근거: Awakenings
풀이: 중앙값은 값을 작은 것부터 늘어놓았을 때 한가운데 있는 값이다. 다섯 사람이 깬 횟수를 작은 순서로 적으면 1, 1, 2, 3, 8이다. 값이 다섯 개이므로 앞뒤로 두 개씩 남는 셋째 값이 가운데다. 셋째 값은 2이므로 중앙값은 2회다.
오답 풀이
(B) 1은 두 번 나와 가장 자주 나온 값인 최빈값이다. 순서대로 늘어놓으면 첫째와 둘째에 있어 가운데가 아니다.
(C) 3은 다섯 값을 더한 15를 5로 나눈 평균이다. 8이라는 큰 값 때문에 평균이 중앙값보다 커졌다.
(D) 7은 가장 큰 값 8에서 가장 작은 값 1을 뺀 범위다. 값이 얼마나 퍼져 있는지를 나타내며 가운데 값이 아니다.
[어휘] awakenings 잠에서 깬 횟수', 23, '{"translation": "연구자들이 작은 독서등이 잠에 영향을 주는지 시험하기 전에, 수면 실험실에서 하룻밤을 보낸 성인 다섯 명이 각각 몇 번 깼는지 기록했다. 등은 밤새 꺼 두었다. 자료는 표와 같다.\\n|성인|A|B|C|D|E|\\n|깬 횟수|3|1|8|2|1|\\n표에 따르면 깬 횟수의 중앙값은 얼마인가?\\n(A) 2\\n(B) 1\\n(C) 3\\n(D) 7", "vocab": [["awakenings", "잠에서 깬 횟수"]], "solution": "중앙값은 값을 작은 것부터 늘어놓았을 때 한가운데 있는 값이다. 다섯 사람이 깬 횟수를 작은 순서로 적으면 1, 1, 2, 3, 8이다. 값이 다섯 개이므로 앞뒤로 두 개씩 남는 셋째 값이 가운데다. 셋째 값은 2이므로 중앙값은 2회다.", "strategy": "1. 표에 나온 순서대로 보지 말고 값을 작은 것부터 다시 늘어놓는다.\\n2. 양쪽 끝에서 하나씩 짝지어 지우고 남는 값을 찾는다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Which of the following procedures would best allow the researchers to determine whether the reading light causes people to wake up more often?', 'Before testing whether a small reading light affects sleep, researchers recorded the number of times that each of five adults woke up during one night in a sleep laboratory. The light was turned off for the entire night. The data are shown in the table.
|Adult|A|B|C|D|E|
|Awakenings|3|1|8|2|1|', 'NONE', '["Giving the participants who use the light more time in bed than the other participants", "Allowing the participants who wake up easily to choose rooms that have a light", "Placing the light only in the rooms that are next to a busy road", "Randomly assigning participants to sleep in identical rooms with or without the light"]', 'D', 1, '정답 (D) Randomly assigning participants to sleep in identical rooms with or without the light
근거: causes people to wake up more often
풀이: 원인을 알아보려면 독립변수인 독서등만 다르고 나머지 조건은 같아야 한다. 또 참가자를 무작위로 배정해야 원래 잘 깨는 사람이 한 집단에 몰릴 가능성이 줄어든다. 똑같은 방에서 등을 켤지 말지만 무작위로 정하는 절차가 두 조건을 모두 지킨다.
오답 풀이
(A) 등을 쓰는 집단이 더 오래 누워 있으면 깰 기회도 많아진다. 깬 횟수가 늘어도 등 때문인지 시간 때문인지 알 수 없다.
(B) 원래 잘 깨는 사람이 등을 쓰는 집단에 모인다. 깬 횟수가 많아도 등 때문인지 그 사람들의 특성 때문인지 알 수 없다.
(C) 등이 있는 방만 길옆에 있으면 자동차 소음이 가외 변수가 된다. 빛 때문에 깼는지 소리 때문에 깼는지 가릴 수 없다.
[어휘] Randomly assigning 무작위로 배정하는 것, identical 똑같은', 24, '{"translation": "다음 중 독서등이 깨는 횟수를 늘리는 원인인지 판단하는 데 가장 알맞은 절차는 무엇인가?\\n(A) 독서등을 쓰는 참가자에게 다른 참가자보다 더 오래 누워 있게 한다.\\n(B) 쉽게 깨는 참가자가 독서등이 있는 방을 고르게 한다.\\n(C) 차가 많이 다니는 길옆 방에만 독서등을 둔다.\\n(D) 똑같은 방에서 독서등을 켜거나 끄고 자도록 참가자를 무작위로 배정한다.", "vocab": [["Randomly assigning", "무작위로 배정하는 것"], ["identical", "똑같은"]], "solution": "원인을 알아보려면 독립변수인 독서등만 다르고 나머지 조건은 같아야 한다. 또 참가자를 무작위로 배정해야 원래 잘 깨는 사람이 한 집단에 몰릴 가능성이 줄어든다. 똑같은 방에서 등을 켤지 말지만 무작위로 정하는 절차가 두 조건을 모두 지킨다.", "strategy": "1. 원인인지 알아보려는 조건 하나를 정한다.\\n2. 보기마다 그 조건 말고 두 집단 사이에 함께 달라지는 것이 있는지 찾는다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'A clinical psychologist meets with a client from another country who describes a 40-day mourning ritual that he is following after the death of his grandmother. The psychologist asks whether the ritual is common in the client''s community and whether it has interfered with his ability to function at work or at home. Which of the following best explains why the psychologist asked both questions?', NULL, 'NONE', '["Any period of sadness is a sign of long-term dysfunction.", "Behavior that is unfamiliar to the psychologist is evidence of a disorder.", "A ritual that is common in a community cannot cause distress for anyone.", "Cultural norms and level of dysfunction both help identify a disorder."]', 'D', 1, '정답 (D) Cultural norms and level of dysfunction both help identify a disorder.
근거: whether it has interfered with his ability to function at work or at home
풀이: 어떤 행동이 심리 장애인지 판단할 때는 그 행동이 속한 문화에서 자연스러운지와 일상생활에 지장을 주는지를 함께 살핀다. 의식이 내담자의 지역 사회에서 흔한지 물은 것은 문화 규범을 확인한 것이다. 직장이나 집에서 생활하기 어려운지 물은 것은 기능 문제의 정도를 확인한 것이다. 두 질문을 모두 한 까닭은 두 기준을 함께 보기 위해서다.
오답 풀이
(A) 가족을 잃고 슬퍼하는 것은 자연스러운 반응이다. 슬퍼한다는 사실만으로 오래가는 기능 문제가 있다고 볼 수 없다.
(B) 심리학자에게 낯설어도 그 문화에서는 흔한 관습일 수 있다. 그래서 지역 사회에서 흔한 일인지 물은 것이다.
(C) 지역 사회에서 흔한 의식이라도 그 때문에 힘들어하는 사람이 있을 수 있다. 그래서 생활에 지장이 있는지도 따로 물은 것이다.
[어휘] mourning ritual 죽은 이를 기리는 의식, cultural norms 문화 규범, dysfunction 기능 문제(일상생활을 하기 어려운 상태)', 25, '{"translation": "임상 심리학자가 다른 나라에서 온 내담자를 만난다. 내담자는 할머니가 돌아가신 뒤 40일 동안 죽은 이를 기리는 의식을 치른다고 설명한다. 심리학자는 내담자의 지역 사회에서 이 의식이 흔한지, 그 때문에 직장이나 집에서 생활하는 데 지장이 있는지 묻는다.\\n다음 중 심리학자가 두 질문을 모두 한 까닭을 가장 잘 설명한 것은 무엇인가?\\n(A) 슬퍼하는 기간이 있으면 모두 오래가는 기능 문제가 있다는 신호다.\\n(B) 심리학자에게 낯선 행동은 장애의 증거다.\\n(C) 지역 사회에서 흔한 의식은 누구에게도 고통을 줄 수 없다.\\n(D) 문화 규범과 기능 문제의 정도는 모두 장애를 판단하는 데 도움이 된다.", "vocab": [["mourning ritual", "죽은 이를 기리는 의식"], ["cultural norms", "문화 규범"], ["dysfunction", "기능 문제(일상생활을 하기 어려운 상태)"]], "solution": "어떤 행동이 심리 장애인지 판단할 때는 그 행동이 속한 문화에서 자연스러운지와 일상생활에 지장을 주는지를 함께 살핀다. 의식이 내담자의 지역 사회에서 흔한지 물은 것은 문화 규범을 확인한 것이다. 직장이나 집에서 생활하기 어려운지 물은 것은 기능 문제의 정도를 확인한 것이다. 두 질문을 모두 한 까닭은 두 기준을 함께 보기 위해서다.", "strategy": "1. 두 질문이 각각 무엇을 확인하려는 것인지 한 낱말로 적는다.\\n2. 두 가지를 모두 담은 보기를 찾고, 모든 경우를 단정하는 보기는 의심한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Ren''s supervisor criticizes Ren''s report during a meeting. Ren feels embarrassed and angry but says nothing to the supervisor. That evening, Ren yells at a roommate for leaving a single spoon in the sink. According to the psychodynamic perspective, which of the following defense mechanisms is illustrated by Ren''s behavior toward the roommate?', NULL, 'NONE', '["Displacement", "Projection", "Reaction formation", "Rationalization"]', 'A', 1, '정답 (A) Displacement
근거: yells at a roommate for leaving a single spoon
풀이: 전치는 원래 감정을 일으킨 대상에게 표현하기 어려울 때 그 감정을 덜 위험한 다른 대상에게 드러내는 방어 기제다. 렌을 화나게 한 사람은 상사인데 렌은 상사에게 말하지 못했다. 그 화를 상사보다 덜 부담스러운 룸메이트에게 냈으므로 전치에 해당한다.
오답 풀이
(B) 자기가 가진 감정을 다른 사람이 가진 것으로 여기는 방어 기제다. 렌은 룸메이트가 자기에게 화가 났다고 말하지 않았다.
(C) 실제 감정과 반대되는 행동을 지나치게 하는 방어 기제다. 렌이 상사에게 오히려 지나치게 친절하게 대한 내용이 없다.
(D) 자기 행동에 그럴듯한 이유를 붙여 진짜 이유를 숨기는 방어 기제다. 렌이 자기 행동을 변명하는 말이 나오지 않는다.
[어휘] defense mechanisms 방어 기제, Displacement 전치', 26, '{"translation": "렌의 상사가 회의에서 렌의 보고서를 비판한다. 렌은 창피하고 화가 나지만 상사에게는 아무 말도 하지 않는다. 그날 저녁 렌은 룸메이트가 싱크대에 숟가락 하나를 놓아두었다는 이유로 소리를 지른다.\\n정신역동 관점에 따르면 정신역동 관점에 따르면 다음 중 렌이 룸메이트에게 한 행동이 보여 주는 방어 기제는 무엇인가?\\n(A) 전치\\n(B) 투사\\n(C) 반동 형성\\n(D) 합리화", "vocab": [["defense mechanisms", "방어 기제"], ["Displacement", "전치"]], "solution": "전치는 원래 감정을 일으킨 대상에게 표현하기 어려울 때 그 감정을 덜 위험한 다른 대상에게 드러내는 방어 기제다. 렌을 화나게 한 사람은 상사인데 렌은 상사에게 말하지 못했다. 그 화를 상사보다 덜 부담스러운 룸메이트에게 냈으므로 전치에 해당한다.", "strategy": "1. 감정을 일으킨 사람이 누구인지 적는다.\\n2. 그 감정이 나중에 누구에게 어떤 모습으로 나타났는지 견준다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Mateo, a three-year-old, tells his father, "I runned to the park yesterday." Mateo also uses words such as "walked" and "jumped," and no one in his family says "runned." Which of the following best describes the error that Mateo made?', NULL, 'NONE', '["Telegraphic speech", "One-word stage", "Overgeneralization", "Babbling"]', 'C', 1, '정답 (C) Overgeneralization
근거: I runned to the park yesterday
풀이: 과잉 일반화는 익힌 언어 규칙을 예외인 낱말에까지 적용하는 실수다. 마테오는 과거를 말할 때 동사에 -ed를 붙인다는 규칙을 익혔다. 그래서 과거형이 ran인 run에도 -ed를 붙였다. 가족에게서 들은 말이 아니라 규칙을 스스로 적용한 것이다.
오답 풀이
(A) “공원 갔어”처럼 꼭 필요한 낱말만 이어 말하는 것인데 마테오는 문장을 갖추어 말했다.
(B) 한 낱말로 뜻을 전하는 시기인데 마테오는 여러 낱말로 된 문장을 썼다.
(D) 뜻이 없는 소리를 되풀이하는 시기의 말인데 마테오의 말에는 분명한 뜻이 있다.
[어휘] Overgeneralization 과잉 일반화, Telegraphic speech 전보식 말', 27, '{"translation": "세 살인 마테오는 아버지에게 “I runned to the park yesterday(나 어제 공원에 뛰어갔어).”라고 말한다. (run의 올바른 과거형은 ran이다.) 마테오는 “walked”, “jumped” 같은 말도 쓰며, 가족 가운데 “runned”라고 말하는 사람은 없다.\\n다음 중 마테오의 실수를 가장 잘 나타내는 것은 무엇인가?\\n(A) 전보식 말\\n(B) 한 낱말 단계\\n(C) 과잉 일반화\\n(D) 옹알이", "vocab": [["Overgeneralization", "과잉 일반화"], ["Telegraphic speech", "전보식 말"]], "solution": "과잉 일반화는 익힌 언어 규칙을 예외인 낱말에까지 적용하는 실수다. 마테오는 과거를 말할 때 동사에 -ed를 붙인다는 규칙을 익혔다. 그래서 과거형이 ran인 run에도 -ed를 붙였다. 가족에게서 들은 말이 아니라 규칙을 스스로 적용한 것이다.", "strategy": "1. 틀린 낱말이 어떤 규칙을 따라 만들어졌는지 본다.\\n2. 같은 규칙을 바르게 쓴 다른 낱말이 글에 있는지 찾는다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Rafi starts a job at a museum and must memorize the 12-digit security code 149217761945. He has trouble when he tries to remember the digits one at a time. Then he notices that the code can be read as three familiar years, 1492, 1776, and 1945, and he remembers it right away. Which of the following strategies did Rafi use to remember the code?', NULL, 'NONE', '["Chunking", "Maintenance rehearsal", "Distributed practice", "Method of loci"]', 'A', 1, '정답 (A) Chunking
근거: read as three familiar years
풀이: 청킹은 여러 정보를 의미 있는 덩어리로 묶어 기억할 단위의 수를 줄이는 방법이다. 숫자 열두 개를 하나씩 외우면 단위가 열두 개다. 라피는 이를 익숙한 연도 세 개로 묶어 세 단위로 줄였으므로 청킹을 쓴 것이다.
오답 풀이
(B) 같은 정보를 그대로 되풀이해 외우는 방법인데 라피는 숫자를 묶는 방식을 바꾸었다.
(C) 공부 시간을 여러 날로 나누는 방법인데 라피는 묶음을 찾은 즉시 번호를 외웠다.
(D) 익숙한 장소의 여러 지점에 외울 것을 놓아 보는 방법인데 장소를 떠올리지 않았다.
[어휘] Chunking 청킹(덩이 짓기), Method of loci 장소법', 28, '{"translation": "라피는 박물관에서 일을 시작하고 149217761945라는 열두 자리 보안 번호를 외워야 한다. 숫자를 하나씩 외우려고 하니 잘되지 않는다. 그러다 이 번호를 1492, 1776, 1945라는 익숙한 연도 세 개로 볼 수 있다는 것을 알아차리고 곧바로 외운다.\\n다음 중 라피가 번호를 외우는 데 쓴 전략은 무엇인가?\\n(A) 청킹(덩이 짓기)\\n(B) 유지 시연\\n(C) 분산 연습\\n(D) 장소법", "vocab": [["Chunking", "청킹(덩이 짓기)"], ["Method of loci", "장소법"]], "solution": "청킹은 여러 정보를 의미 있는 덩어리로 묶어 기억할 단위의 수를 줄이는 방법이다. 숫자 열두 개를 하나씩 외우면 단위가 열두 개다. 라피는 이를 익숙한 연도 세 개로 묶어 세 단위로 줄였으므로 청킹을 쓴 것이다.", "strategy": "1. 외울 단위가 처음에 몇 개였고 나중에 몇 개가 되었는지 센다.\\n2. 되풀이, 시간 나누기, 장소 떠올리기, 묶기 가운데 주인공이 실제로 한 일을 고른다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Researchers want to know whether the promise of a prize affects persistence. Students are randomly assigned to be promised a prize or to be promised nothing before they work on a difficult puzzle. Which of the following is the most appropriate operational definition of persistence in this study?', NULL, 'NONE', '["Each student''s rating of how enjoyable puzzles are", "The price of the prize that was promised", "The number of minutes that each student keeps working after the first mistake", "The number of puzzles that each student completed in the previous school year"]', 'C', 1, '정답 (C) The number of minutes that each student keeps working after the first mistake
근거: persistence
풀이: 조작적 정의는 눈에 보이지 않는 개념을 어떻게 관찰하고 잴지 구체적으로 정한 것이다. 끈기는 어려워도 그만두지 않고 계속하는 성질이다. 처음 틀린 뒤 몇 분 동안 계속 풀었는지는 이 성질을 잘 나타내고 숫자로 잴 수도 있다. 그러므로 끈기의 조작적 정의로 알맞다.
오답 풀이
(A) 퍼즐을 얼마나 재미있게 여기는지 잰 것이다. 재미있다고 답한 학생도 어려워지면 금방 그만둘 수 있으므로 끈기를 잰 값이 아니다.
(B) 약속한 상의 특성이지 학생이 한 행동이 아니다. 상은 학생에게 다르게 준 조건과 관련된다.
(D) 지난 학년에 퍼즐을 얼마나 풀어 보았는지 알려 주는 값이다. 이번 어려운 퍼즐을 풀 때 얼마나 버텼는지는 알 수 없다.
[어휘] operational definition 조작적 정의, persistence 끈기', 29, '{"translation": "연구자들이 상을 주겠다는 약속이 끈기에 영향을 주는지 알아보려고 한다. 학생들은 어려운 퍼즐을 풀기 전에 상을 약속받거나 아무 약속도 받지 않도록 무작위로 배정된다.\\n다음 중 이 연구에서 끈기의 조작적 정의로 가장 알맞은 것은 무엇인가?\\n(A) 퍼즐이 얼마나 재미있는지에 대한 각 학생의 평정\\n(B) 약속한 상의 가격\\n(C) 각 학생이 처음 틀린 뒤 계속 푼 시간(분)\\n(D) 각 학생이 지난 학년에 푼 퍼즐의 수", "vocab": [["operational definition", "조작적 정의"], ["persistence", "끈기"]], "solution": "조작적 정의는 눈에 보이지 않는 개념을 어떻게 관찰하고 잴지 구체적으로 정한 것이다. 끈기는 어려워도 그만두지 않고 계속하는 성질이다. 처음 틀린 뒤 몇 분 동안 계속 풀었는지는 이 성질을 잘 나타내고 숫자로 잴 수도 있다. 그러므로 끈기의 조작적 정의로 알맞다.", "strategy": "1. 재려는 개념의 뜻을 쉬운 말로 한 줄 적는다.\\n2. 숫자로 잴 수 있고 그 뜻에 맞는 행동을 고른다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Karim has repeated thoughts that he left his front door unlocked, and he cannot make the thoughts stop. Before leaving for work, he returns to the door and checks the lock 20 times. He feels calmer for a short time, but the thoughts soon come back. Which of the following is the compulsion in Karim''s experience?', NULL, 'NONE', '["Feeling anxious about the door", "Thinking repeatedly that the door is unlocked", "Checking the lock many times", "Feeling calmer after he checks the lock"]', 'C', 1, '정답 (C) Checking the lock many times
근거: checks the lock 20 times
풀이: 강박 행동은 자꾸 떠오르는 생각 때문에 생긴 불안을 줄이려고 되풀이하는 행동이다. 카림은 문을 잠그지 않았다는 생각이 멈추지 않자 문으로 돌아가 자물쇠를 스무 번 확인했다. 불안을 줄이려고 되풀이한 행동은 자물쇠를 확인한 것이므로 이것이 강박 행동이다.
오답 풀이
(A) 불안은 감정이지 행동이 아니다. 강박 행동은 이 불안을 줄이려고 하는 일이다.
(B) 원하지 않는데도 되풀이해 떠오르는 생각이므로 강박 사고(obsession)에 해당한다. 강박 행동과 짝을 이루지만 서로 다르다.
(D) 확인한 뒤에 잠깐 찾아오는 감정이다. 강박 행동의 결과이지 강박 행동 자체가 아니다.
[어휘] compulsion 강박 행동', 30, '{"translation": "카림은 현관문을 잠그지 않았다는 생각이 자꾸 떠오르고, 그 생각을 떨치지 못한다. 출근하기 전에 문으로 돌아가 자물쇠를 스무 번 확인한다. 그러고 나면 잠깐 마음이 놓이지만 곧 같은 생각이 다시 떠오른다.\\n다음 중 카림의 경험에서 강박 행동에 해당하는 것은 무엇인가?\\n(A) 문 때문에 불안해하는 것\\n(B) 문이 잠기지 않았다고 되풀이해 생각하는 것\\n(C) 자물쇠를 여러 번 확인하는 것\\n(D) 자물쇠를 확인한 뒤 마음이 놓이는 것", "vocab": [["compulsion", "강박 행동"]], "solution": "강박 행동은 자꾸 떠오르는 생각 때문에 생긴 불안을 줄이려고 되풀이하는 행동이다. 카림은 문을 잠그지 않았다는 생각이 멈추지 않자 문으로 돌아가 자물쇠를 스무 번 확인했다. 불안을 줄이려고 되풀이한 행동은 자물쇠를 확인한 것이므로 이것이 강박 행동이다.", "strategy": "1. 글에 나온 일을 생각, 감정, 행동으로 나누어 적는다.\\n2. 불안을 줄이려고 되풀이한 부분에 표시한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'In a quiet room, a hearing specialist plays a tone 100 times at each of several levels of loudness. The participant presses a button each time he hears the tone. At one particular level, the participant detects the tone exactly half of the times that it is played. Which of the following terms describes this level of loudness?', NULL, 'NONE', '["Just-noticeable difference", "Absolute threshold", "Sensory adaptation", "Weber''s law"]', 'B', 1, '정답 (B) Absolute threshold
근거: detects the tone exactly half of the times
풀이: 절대 역치는 자극이 있다는 것을 절반(50%)의 횟수만큼 알아차릴 수 있는 가장 약한 세기다. 참가자는 어떤 세기에서 음이 나온 횟수의 꼭 절반만큼 소리를 들었다. 두 소리의 차이가 아니라 소리가 있는지 없는지를 알아차린 것이므로 이 세기는 절대 역치다.
오답 풀이
(A) 두 자극이 서로 다르다는 것을 절반의 횟수만큼 알아차릴 수 있는 가장 작은 차이다. 참가자는 두 소리를 비교하지 않았다.
(C) 같은 자극이 계속될 때 감각이 둔해지는 현상이다. 음의 세기를 부르는 말이 아니며 소리를 점점 못 듣게 되었다는 내용도 없다.
(D) 차이를 알아차리려면 처음 자극에 비례해 일정한 비율만큼 달라져야 한다는 법칙이다. 여기서는 자극의 변화를 다루지 않는다.
[어휘] Absolute threshold 절대 역치, Just-noticeable difference 최소 식별 차이', 31, '{"translation": "청각 전문가가 조용한 방에서 같은 음을 여러 세기로 100번씩 들려준다. 참가자는 소리가 들릴 때마다 단추를 누른다. 한 특정한 세기에서 참가자는 음이 나온 횟수의 꼭 절반만큼 소리를 알아차린다.\\n다음 중 이 세기를 나타내는 말은 무엇인가?\\n(A) 최소 식별 차이\\n(B) 절대 역치\\n(C) 감각 순응\\n(D) 베버의 법칙", "vocab": [["Absolute threshold", "절대 역치"], ["Just-noticeable difference", "최소 식별 차이"]], "solution": "절대 역치는 자극이 있다는 것을 절반(50%)의 횟수만큼 알아차릴 수 있는 가장 약한 세기다. 참가자는 어떤 세기에서 음이 나온 횟수의 꼭 절반만큼 소리를 들었다. 두 소리의 차이가 아니라 소리가 있는지 없는지를 알아차린 것이므로 이 세기는 절대 역치다.", "strategy": "1. 자극이 있는지를 알아차리는 것인지, 두 자극의 차이를 알아차리는 것인지 나눈다.\\n2. 절반의 횟수라는 기준이 어느 용어의 뜻에 들어 있는지 떠올린다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'A toddler and his father enter an unfamiliar playroom. When the father leaves for a few minutes, the toddler begins to cry. When the father returns, the toddler runs to him to be held, calms down quickly, and goes back to exploring the room. Which of the following attachment styles is best illustrated by the toddler''s behavior?', NULL, 'NONE', '["Insecure anxious", "Insecure avoidant", "Secure", "Insecure disorganized"]', 'C', 1, '정답 (C) Secure
근거: calms down quickly, and goes back to exploring
풀이: 안정 애착을 보이는 아이는 양육자가 나가면 불안해하지만, 돌아오면 반기고 금세 진정해 다시 주변을 둘러본다. 양육자를 믿고 기댈 수 있는 사람으로 여기기 때문이다. 이 아이는 아버지가 돌아오자 달려가 안겼고, 빨리 울음을 그친 뒤 다시 방을 둘러보았다. 그러므로 안정형이다.
오답 풀이
(A) 양육자가 돌아와도 쉽게 진정하지 못하고 매달리거나 화를 내는 유형이다. 이 아이는 안긴 뒤 금세 진정했다.
(B) 양육자가 나가도 별로 신경 쓰지 않고 돌아와도 피하는 유형이다. 이 아이는 울었고 아버지에게 달려갔다.
(D) 다가가다가 멈추거나 피하는 것처럼 앞뒤가 맞지 않는 행동을 보이는 유형이다. 이 아이의 행동은 일관되게 아버지에게 다가가 위안을 얻는 것이었다.
[어휘] attachment styles 애착 유형, Secure 안정형', 32, '{"translation": "걸음마를 하는 어린아이와 아버지가 낯선 놀이방에 들어간다. 아버지가 몇 분 동안 나가자 아이가 울기 시작한다. 아버지가 돌아오자 아이는 아버지에게 달려가 안기고, 금세 진정한 뒤 다시 방을 둘러본다.\\n다음 중 아이의 행동이 가장 잘 보여 주는 애착 유형은 무엇인가?\\n(A) 불안정 불안형\\n(B) 불안정 회피형\\n(C) 안정형\\n(D) 불안정 혼란형", "vocab": [["attachment styles", "애착 유형"], ["Secure", "안정형"]], "solution": "안정 애착을 보이는 아이는 양육자가 나가면 불안해하지만, 돌아오면 반기고 금세 진정해 다시 주변을 둘러본다. 양육자를 믿고 기댈 수 있는 사람으로 여기기 때문이다. 이 아이는 아버지가 돌아오자 달려가 안겼고, 빨리 울음을 그친 뒤 다시 방을 둘러보았다. 그러므로 안정형이다.", "strategy": "1. 양육자가 돌아왔을 때 아이가 다가가는지 피하는지 본다.\\n2. 그 뒤 쉽게 진정하고 다시 놀기 시작하는지 확인한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Jo wins a national art contest and is thrilled. In Jo''s community, however, showing great excitement in public is considered rude. At the award ceremony, Jo gives a small smile and quietly sits down. Which of the following concepts best explains how Jo expressed emotion at the ceremony?', NULL, 'NONE', '["Physiological arousal", "Facial-feedback hypothesis", "Broaden-and-build theory", "Display rules"]', 'D', 1, '정답 (D) Display rules
근거: showing great excitement in public is considered rude
풀이: 표현 규칙은 어떤 자리에서 어떤 감정을 얼마나 드러내도 되는지 문화가 정해 놓은 기준이다. 조는 대회에서 우승해 몹시 기뻤다. 그러나 조가 사는 지역에서는 여러 사람 앞에서 크게 기뻐하는 것을 무례하게 여긴다. 그래서 조는 시상식에서 살짝 웃기만 했다. 느낀 감정은 그대로인데 드러내는 정도를 문화에 맞춘 것이므로 표현 규칙이다.
오답 풀이
(A) 심장이 빨리 뛰는 것 같은 몸의 반응을 말하며 지역의 기준에 맞춘 표정을 설명하지 못한다.
(B) 얼굴 표정이 느끼는 감정에 영향을 준다는 가설인데 여기서는 문화가 표정에 영향을 주었다.
(C) 긍정적 감정이 생각과 행동의 폭을 넓힌다는 이론이라 기쁨을 작게 드러낸 까닭과 관계가 없다.
[어휘] Display rules 표현 규칙, Facial-feedback hypothesis 안면 피드백 가설', 33, '{"translation": "조는 전국 미술 대회에서 우승하고 몹시 기뻐한다. 그러나 조가 사는 지역에서는 여러 사람 앞에서 크게 기뻐하는 모습을 무례하게 여긴다. 시상식에서 조는 살짝 웃고 조용히 자리에 앉는다.\\n다음 중 조가 시상식에서 자기 감정을 드러낸 방식을 가장 잘 설명하는 개념은 무엇인가?\\n(A) 생리적 각성\\n(B) 안면 피드백 가설\\n(C) 확장과 구축 이론\\n(D) 표현 규칙", "vocab": [["Display rules", "표현 규칙"], ["Facial-feedback hypothesis", "안면 피드백 가설"]], "solution": "표현 규칙은 어떤 자리에서 어떤 감정을 얼마나 드러내도 되는지 문화가 정해 놓은 기준이다. 조는 대회에서 우승해 몹시 기뻤다. 그러나 조가 사는 지역에서는 여러 사람 앞에서 크게 기뻐하는 것을 무례하게 여긴다. 그래서 조는 시상식에서 살짝 웃기만 했다. 느낀 감정은 그대로인데 드러내는 정도를 문화에 맞춘 것이므로 표현 규칙이다.", "strategy": "1. 느낀 감정과 보인 표정을 구별한다.\\n2. 문화가 영향을 준 부분을 확인한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Vic had a head injury three months ago. He can describe his childhood and the job that he had before the injury in detail. However, although he meets with the same physical therapist every day, he introduces himself to her each morning as if they had never met. He cannot remember new events that have happened since the injury. Which of the following best describes Vic''s memory problem?', NULL, 'NONE', '["Retrograde amnesia", "Anterograde amnesia", "Infantile amnesia", "Source amnesia"]', 'B', 1, '정답 (B) Anterograde amnesia
근거: cannot remember new events that have happened since the injury
풀이: 순행성 기억 상실은 뇌를 다친 뒤에 겪은 일을 새로 기억하지 못하는 상태다. 빅은 다치기 전의 어린 시절과 직업은 자세히 말한다. 하지만 다친 뒤 날마다 만난 치료사는 기억하지 못한다. 예전 기억은 남아 있고 다친 뒤의 새 기억만 만들지 못하므로 순행성 기억 상실이다.
오답 풀이
(A) 다치기 전의 일을 떠올리지 못하는 상태인데 빅은 예전 일을 자세히 이야기한다.
(C) 누구나 아주 어릴 때의 일을 기억하지 못하는 현상으로 머리를 다친 것과 관계가 없다.
(D) 내용은 기억하지만 어디에서 알게 되었는지 헷갈리는 현상인데 빅은 만남 자체를 잊었다.
[어휘] Anterograde amnesia 순행성 기억 상실, Retrograde amnesia 역행성 기억 상실', 34, '{"translation": "빅은 석 달 전에 머리를 다쳤다. 어린 시절과 다치기 전에 하던 일은 자세히 이야기할 수 있다. 그러나 날마다 같은 물리 치료사를 만나면서도 아침마다 처음 보는 사람처럼 자기소개를 한다. 다친 뒤에 겪은 새로운 일은 기억하지 못한다.\\n다음 중 빅의 기억 문제를 가장 잘 나타내는 것은 무엇인가?\\n(A) 역행성 기억 상실\\n(B) 순행성 기억 상실\\n(C) 유아기 기억 상실\\n(D) 출처 기억 상실", "vocab": [["Anterograde amnesia", "순행성 기억 상실"], ["Retrograde amnesia", "역행성 기억 상실"]], "solution": "순행성 기억 상실은 뇌를 다친 뒤에 겪은 일을 새로 기억하지 못하는 상태다. 빅은 다치기 전의 어린 시절과 직업은 자세히 말한다. 하지만 다친 뒤 날마다 만난 치료사는 기억하지 못한다. 예전 기억은 남아 있고 다친 뒤의 새 기억만 만들지 못하므로 순행성 기억 상실이다.", "strategy": "1. 사고가 난 때를 기준으로 기억하는 일과 못 하는 일을 나눈다.\\n2. 용어마다 사고 전과 후 가운데 어느 쪽 기억을 말하는지 확인한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Which of the following procedures would best prevent the raters'' expectations from influencing the scores?', 'Researchers recruited 48 adults who experienced anxiety about speaking in public. The participants were randomly assigned to complete either six sessions of guided exposure practice or six sessions of a comparison activity. After the final session, each participant gave a short talk that was recorded on video. Independent raters watched the videos and scored each participant''s approach behavior on a scale from 0 to 12, with higher scores indicating less avoidance. The results are shown in the table.
|Group|Mean|Standard deviation|
|Exposure practice|6|1|
|Comparison activity|6|3|', 'NONE', '["Keeping the raters unaware of each participant''s group", "Telling the raters which group is expected to improve more", "Having each therapist rate only the participants whom he or she treated", "Increasing the number of raters who know each participant''s group"]', 'A', 1, '정답 (A) Keeping the raters unaware of each participant''s group
근거: Independent raters watched the videos
풀이: 평가자가 어느 집단이 더 나아질지 기대하고 있으면, 자기도 모르게 그 집단에 높은 점수를 줄 수 있다. 평가자가 각 참가자의 집단을 모르면 기대가 있어도 누구에게 높은 점수를 줄지 알 수 없다. 그래서 집단을 알리지 않는 눈가림이 기대의 영향을 막는 가장 좋은 방법이다.
오답 풀이
(B) 어느 집단이 더 나아질지 미리 알려 주면 기대가 오히려 커진다. 평가자가 그 기대에 맞추어 점수를 줄 수 있다.
(C) 치료자는 자기가 치료한 사람이 나아졌기를 바라기 쉽다. 그 바람이 점수에 섞일 수 있다.
(D) 평가자를 늘려도 모두가 집단을 알고 있으면 같은 기대를 할 수 있다. 사람 수가 아니라 집단을 아는 것이 문제다.
[어휘] raters 평가자, randomly assigned 무작위로 배정된, expectations 기대', 35, '{"translation": "연구자들이 사람들 앞에서 말할 때 불안을 느끼는 성인 48명을 모았다. 참가자는 지도를 받는 노출 연습 여섯 회기 또는 비교 활동 여섯 회기에 무작위로 배정되었다. 마지막 회기가 끝난 뒤 각 참가자가 짧은 발표를 했고 이를 영상으로 녹화했다. 연구와 관계없는 평가자들이 영상을 보고 접근 행동(피하지 않고 발표에 나서는 정도)을 0점에서 12점까지 매겼다. 점수가 높을수록 회피가 적다는 뜻이다. 결과는 표와 같다.\\n|집단|평균|표준편차|\\n|노출 연습|6|1|\\n|비교 활동|6|3|\\n다음 중 평가자의 기대가 점수에 영향을 주지 않도록 막는 데 가장 알맞은 절차는 무엇인가?\\n(A) 평가자가 각 참가자의 집단을 모르게 한다.\\n(B) 어느 집단이 더 나아질 것으로 예상되는지 평가자에게 말한다.\\n(C) 각 치료자가 자기가 치료한 참가자만 평가하게 한다.\\n(D) 각 참가자의 집단을 아는 평가자의 수를 늘린다.", "vocab": [["raters", "평가자"], ["randomly assigned", "무작위로 배정된"], ["expectations", "기대"]], "solution": "평가자가 어느 집단이 더 나아질지 기대하고 있으면, 자기도 모르게 그 집단에 높은 점수를 줄 수 있다. 평가자가 각 참가자의 집단을 모르면 기대가 있어도 누구에게 높은 점수를 줄지 알 수 없다. 그래서 집단을 알리지 않는 눈가림이 기대의 영향을 막는 가장 좋은 방법이다.", "strategy": "1. 누구의 기대가 문제인지 찾는다.\\n2. 보기마다 그 사람이 집단을 알게 되는지 모르게 되는지 확인한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Which of the following statements best describes what the standard deviations indicate about the two groups?', 'Researchers recruited 48 adults who experienced anxiety about speaking in public. The participants were randomly assigned to complete either six sessions of guided exposure practice or six sessions of a comparison activity. After the final session, each participant gave a short talk that was recorded on video. Independent raters watched the videos and scored each participant''s approach behavior on a scale from 0 to 12, with higher scores indicating less avoidance. The results are shown in the table.
|Group|Mean|Standard deviation|
|Exposure practice|6|1|
|Comparison activity|6|3|', 'NONE', '["The mean of the comparison activity group is three times the mean of the exposure practice group.", "The scores of both groups are equally spread out because the means are equal.", "Every participant in the exposure practice group scored one point above the mean.", "The scores of the exposure practice group varied less than the scores of the comparison activity group."]', 'D', 1, '정답 (D) The scores of the exposure practice group varied less than the scores of the comparison activity group.
근거: Standard deviation
풀이: 표준편차는 점수들이 평균에서 얼마나 떨어져 흩어져 있는지를 나타낸다. 값이 작을수록 점수가 평균 가까이에 모여 있다. 두 집단의 평균은 6점으로 같다. 그러나 노출 연습 집단의 표준편차는 1이고 비교 활동 집단은 3이다. 그러므로 노출 연습 집단의 점수가 덜 흩어져 있다.
오답 풀이
(A) 두 집단의 평균은 6점으로 같다. 세 배 차이가 나는 것은 평균이 아니라 표준편차(1과 3)다.
(B) 평균은 점수의 가운데 위치를 알려 줄 뿐이고 얼마나 흩어져 있는지는 알려 주지 않는다. 흩어진 정도를 나타내는 표준편차는 서로 다르다.
(C) 표준편차 1은 점수들이 평균에서 대체로 1점쯤 떨어져 있다는 뜻이다. 평균보다 높은 사람도 있고 낮은 사람도 있다.
[어휘] standard deviations 표준편차', 36, '{"translation": "다음 중 두 집단의 표준편차가 뜻하는 것을 가장 잘 설명한 것은 무엇인가?\\n(A) 비교 활동 집단의 평균이 노출 연습 집단 평균의 세 배다.\\n(B) 평균이 같으므로 두 집단의 점수는 똑같이 퍼져 있다.\\n(C) 노출 연습 집단의 모든 참가자가 평균보다 1점 높았다.\\n(D) 노출 연습 집단의 점수가 비교 활동 집단의 점수보다 덜 흩어져 있다.", "vocab": [["standard deviations", "표준편차"]], "solution": "표준편차는 점수들이 평균에서 얼마나 떨어져 흩어져 있는지를 나타낸다. 값이 작을수록 점수가 평균 가까이에 모여 있다. 두 집단의 평균은 6점으로 같다. 그러나 노출 연습 집단의 표준편차는 1이고 비교 활동 집단은 3이다. 그러므로 노출 연습 집단의 점수가 덜 흩어져 있다.", "strategy": "1. 표에서 평균 열과 표준편차 열을 구별해 각각 무엇을 나타내는지 적는다.\\n2. 집단 전체의 값으로 모든 개인의 점수를 단정한 보기는 의심한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'During an eye examination, Amara has one eye covered. She looks across the room and sees a cloth banner that blocks part of a wall painting. She immediately judges that the banner is closer to her than the painting is. Which of the following depth cues most likely helped Amara make this judgment?', NULL, 'NONE', '["Interposition", "Retinal disparity", "Linear perspective", "Relative size"]', 'A', 1, '정답 (A) Interposition
근거: blocks part of a wall painting
풀이: 중첩은 한 물체가 다른 물체의 일부를 가리면 가리는 쪽이 더 가깝다고 판단하게 하는 깊이 단서다. 아마라가 본 현수막은 벽화의 일부를 가리고 있었다. 그래서 현수막이 더 가깝다고 판단했다. 중첩은 한 눈만으로도 쓸 수 있는 단안 단서이므로 한쪽 눈을 가린 상황과도 맞는다.
오답 풀이
(B) 두 눈에 맺힌 상이 조금 다른 것을 이용하는 양안 단서다. 두 눈이 모두 필요한데 아마라는 한쪽 눈을 가리고 있다.
(C) 나란한 두 선이 멀어질수록 가까워져 보이는 것을 이용하는 단서다. 철길이나 복도 같은 나란한 선이 나오지 않는다.
(D) 크기가 비슷한 두 물체 가운데 작게 보이는 쪽을 더 멀다고 판단하는 단서다. 두 물체의 크기를 비교한 내용이 없다.
[어휘] Interposition 중첩, Retinal disparity 망막 부등', 37, '{"translation": "아마라는 안과 검사를 받느라 한쪽 눈을 가리고 있다. 방 건너편을 보니 천으로 된 현수막이 벽화의 일부를 가리고 있다. 아마라는 현수막이 벽화보다 자기에게 더 가깝다고 바로 판단한다.\\n다음 중 아마라가 이렇게 판단하는 데 도움이 되었을 가능성이 가장 큰 깊이 단서는 무엇인가?\\n(A) 중첩\\n(B) 망막 부등\\n(C) 선형 원근법\\n(D) 상대적 크기", "vocab": [["Interposition", "중첩"], ["Retinal disparity", "망막 부등"]], "solution": "중첩은 한 물체가 다른 물체의 일부를 가리면 가리는 쪽이 더 가깝다고 판단하게 하는 깊이 단서다. 아마라가 본 현수막은 벽화의 일부를 가리고 있었다. 그래서 현수막이 더 가깝다고 판단했다. 중첩은 한 눈만으로도 쓸 수 있는 단안 단서이므로 한쪽 눈을 가린 상황과도 맞는다.", "strategy": "1. 한쪽 눈만 쓰는지 두 눈을 다 쓰는지 확인해 쓸 수 없는 단서를 지운다.\\n2. 가림, 크기, 나란한 선 가운데 글에 실제로 나온 것을 찾는다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'At an eye clinic, a machine blows a puff of air at a patient''s eye, which causes the patient to blink. Each time, a soft chime sounds just before the puff of air. After many repetitions, the patient blinks when the chime sounds, even when there is no puff of air. Which of the following classical conditioning terms describes the chime after the many repetitions?', NULL, 'NONE', '["Unconditioned response (UCR)", "Unconditioned stimulus (UCS)", "Conditioned response (CR)", "Conditioned stimulus (CS)"]', 'D', 1, '정답 (D) Conditioned stimulus (CS)
근거: blinks when the chime sounds, even when there is no puff of air
풀이: 조건 자극은 원래 아무 반응도 일으키지 않다가, 저절로 반응을 일으키는 자극과 여러 번 짝지어진 뒤 혼자서도 반응을 일으키게 된 자극이다. 종소리는 처음에는 눈을 깜박이게 하지 않았다. 바람이 나오기 바로 전에 여러 번 들린 뒤에는 바람이 없어도 눈을 깜박이게 했다. 그러므로 종소리는 조건 자극이다.
오답 풀이
(A) 배우지 않아도 저절로 나오는 반응이다. 바람이 눈에 닿을 때 깜박이는 행동이 여기에 해당하며 종소리는 반응이 아니다.
(B) 배우지 않아도 저절로 반응을 일으키는 자극이다. 여기서는 종소리가 아니라 눈에 부는 바람이다.
(C) 배운 뒤 조건 자극에 대해 나오는 반응이다. 종소리를 듣고 눈을 깜박이는 행동이며 종소리 자체가 아니다.
[어휘] classical conditioning 고전적 조건 형성, Conditioned stimulus 조건 자극', 38, '{"translation": "안과에서 기계가 환자의 눈에 바람을 훅 불면 환자가 눈을 깜박인다. 그때마다 바람이 나오기 바로 전에 부드러운 종소리가 난다. 여러 번 되풀이한 뒤 환자는 바람이 나오지 않아도 종소리만 들으면 눈을 깜박인다.\\n다음 중 여러 번 되풀이한 뒤의 종소리를 나타내는 고전적 조건 형성 용어는 무엇인가?\\n(A) 무조건 반응(UCR)\\n(B) 무조건 자극(UCS)\\n(C) 조건 반응(CR)\\n(D) 조건 자극(CS)", "vocab": [["classical conditioning", "고전적 조건 형성"], ["Conditioned stimulus", "조건 자극"]], "solution": "조건 자극은 원래 아무 반응도 일으키지 않다가, 저절로 반응을 일으키는 자극과 여러 번 짝지어진 뒤 혼자서도 반응을 일으키게 된 자극이다. 종소리는 처음에는 눈을 깜박이게 하지 않았다. 바람이 나오기 바로 전에 여러 번 들린 뒤에는 바람이 없어도 눈을 깜박이게 했다. 그러므로 종소리는 조건 자극이다.", "strategy": "1. 묻는 대상이 자극인지 몸의 반응인지 먼저 나눈다.\\n2. 처음부터 반응을 일으켰는지, 짝지어진 뒤에야 일으켰는지 확인한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'For many years, Ana used her library''s old shelf codes and could find any book easily. Last month, the library introduced a new set of codes, and Ana memorized all of them. Today, when a visitor asks about one of the old codes, Ana can think only of the new ones. Which of the following best explains why Ana has difficulty recalling the old code?', NULL, 'NONE', '["Encoding failure", "Proactive interference", "Retroactive interference", "Repression"]', 'C', 1, '정답 (C) Retroactive interference
근거: can think only of the new ones
풀이: 역행 간섭은 나중에 배운 정보가 먼저 배운 정보를 떠올리는 것을 방해하는 현상이다. 아나가 떠올리려는 것은 먼저 배운 옛 번호다. 이를 방해한 것은 지난달에 새로 외운 번호다. 새 정보가 옛 정보의 기억을 막았으므로 역행 간섭이다.
오답 풀이
(A) 처음부터 기억에 들어가지 않은 경우인데 아나는 옛 번호를 여러 해 동안 잘 썼다.
(B) 먼저 배운 정보가 새 정보를 떠올리는 것을 막는 현상이므로 방해하는 순서가 반대다.
(D) 괴로운 기억을 무의식으로 밀어낸다는 정신역동 관점의 개념이다. 책을 찾는 번호는 괴로운 기억이 아니다.
[어휘] Retroactive interference 역행 간섭, Proactive interference 순행 간섭', 39, '{"translation": "아나는 여러 해 동안 도서관의 옛 서가 번호를 써서 책을 쉽게 찾았다. 지난달 도서관이 새 번호 체계를 들여왔고 아나는 그것을 모두 외웠다. 오늘 한 방문객이 옛 번호 하나를 묻자 아나는 새 번호밖에 떠올리지 못한다.\\n다음 중 아나가 옛 번호를 떠올리기 어려운 까닭을 가장 잘 설명하는 것은 무엇인가?\\n(A) 부호화 실패\\n(B) 순행 간섭\\n(C) 역행 간섭\\n(D) 억압", "vocab": [["Retroactive interference", "역행 간섭"], ["Proactive interference", "순행 간섭"]], "solution": "역행 간섭은 나중에 배운 정보가 먼저 배운 정보를 떠올리는 것을 방해하는 현상이다. 아나가 떠올리려는 것은 먼저 배운 옛 번호다. 이를 방해한 것은 지난달에 새로 외운 번호다. 새 정보가 옛 정보의 기억을 막았으므로 역행 간섭이다.", "strategy": "1. 먼저 배운 것과 나중에 배운 것을 순서대로 적는다.\\n2. 떠올리려는 것과 방해하는 것이 각각 어느 쪽인지 표시한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Six library volunteers are asked to say how many books are in a display case. The first five volunteers all say that there are ten. The sixth volunteer has counted carefully and is certain that there are twelve, but he says "ten" so that the others will not laugh at him. Which of the following best explains the sixth volunteer''s answer?', NULL, 'NONE', '["Informational social influence", "Normative social influence", "Obedience", "Diffusion of responsibility"]', 'B', 1, '정답 (B) Normative social influence
근거: so that the others will not laugh at him
풀이: 규범적 사회 영향은 남에게 인정받거나 비웃음을 피하려고 집단에 맞추는 것이다. 여섯째 자원봉사자는 책을 꼼꼼히 세어 열두 권이라고 확신했다. 그런데도 비웃음을 받지 않으려고 열 권이라고 말했다. 생각은 바뀌지 않았고 남의 눈 때문에 말만 바꾸었으므로 규범적 사회 영향이다.
오답 풀이
(A) 다른 사람이 더 잘 안다고 믿어 그 의견을 받아들이는 것이다. 여섯째 사람은 자기 답이 맞다고 확신했으므로 다른 사람의 답을 믿은 것이 아니다.
(C) 권위 있는 사람의 지시나 명령을 따르는 것이다. 열 권이라고 말하라고 시킨 사람이 없다.
(D) 여러 사람이 있으면 자기가 나서야 한다는 책임을 덜 느끼는 현상이다. 도움이 필요한 사람을 두고 나서지 않은 상황이 아니다.
[어휘] Normative social influence 규범적 사회 영향', 40, '{"translation": "도서관 자원봉사자 여섯 명에게 진열장에 있는 책이 몇 권인지 묻는다. 앞의 다섯 명은 모두 열 권이라고 말한다. 여섯째 자원봉사자는 책을 꼼꼼히 세어 열두 권이라고 확신하지만, 다른 사람들이 자기를 비웃지 않게 하려고 열 권이라고 말한다.\\n다음 중 여섯째 자원봉사자의 대답을 가장 잘 설명하는 것은 무엇인가?\\n(A) 정보적 사회 영향\\n(B) 규범적 사회 영향\\n(C) 복종\\n(D) 책임 분산", "vocab": [["Normative social influence", "규범적 사회 영향"]], "solution": "규범적 사회 영향은 남에게 인정받거나 비웃음을 피하려고 집단에 맞추는 것이다. 여섯째 자원봉사자는 책을 꼼꼼히 세어 열두 권이라고 확신했다. 그런데도 비웃음을 받지 않으려고 열 권이라고 말했다. 생각은 바뀌지 않았고 남의 눈 때문에 말만 바꾸었으므로 규범적 사회 영향이다.", "strategy": "1. 주인공이 속으로 생각한 답과 말한 답이 같은지 본다.\\n2. 답을 바꾼 까닭이 정확한 답을 알고 싶어서인지, 남의 반응 때문인지 찾는다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Mei watches her aunt fold a paper lantern. Her aunt does not give Mei any praise or advice. The next day, while she is alone, Mei takes a sheet of paper and folds the same kind of lantern correctly on her first attempt. Which of the following best explains how Mei learned to fold the lantern?', NULL, 'NONE', '["Observational learning", "Shaping", "Classical conditioning", "Insight learning"]', 'A', 1, '정답 (A) Observational learning
근거: watches her aunt fold a paper lantern
풀이: 관찰 학습은 다른 사람의 행동을 보고 배우는 것이다. 메이는 이모가 종이 등을 접는 모습을 보았고 다음 날 혼자서 첫 시도에 바르게 접었다. 칭찬이나 도움말을 받지 않았고 여러 번 시도하며 익힌 것도 아니다. 본 것을 기억해 그대로 했으므로 관찰 학습이다.
오답 풀이
(B) 목표에 가까워지는 행동을 조금씩 강화하는 방법인데 메이는 칭찬이나 보상을 받지 않았다.
(C) 두 자극을 짝지어 저절로 나오는 반응을 바꾸는 학습인데 여기서는 기술을 익혔다.
(D) 본보기 없이 해결 방법을 갑자기 깨닫는 학습인데 메이는 이모의 행동을 먼저 보았다.
[어휘] Observational learning 관찰 학습, Shaping 행동 조성', 41, '{"translation": "메이는 이모가 종이 등을 접는 모습을 본다. 이모는 메이에게 칭찬이나 도움말을 전혀 하지 않는다. 다음 날 메이는 혼자 종이 한 장을 들고 첫 시도에 같은 모양의 등을 바르게 접는다.\\n다음 중 메이가 등 접는 방법을 배운 과정을 가장 잘 설명하는 것은 무엇인가?\\n(A) 관찰 학습\\n(B) 행동 조성\\n(C) 고전적 조건 형성\\n(D) 통찰 학습", "vocab": [["Observational learning", "관찰 학습"], ["Shaping", "행동 조성"]], "solution": "관찰 학습은 다른 사람의 행동을 보고 배우는 것이다. 메이는 이모가 종이 등을 접는 모습을 보았고 다음 날 혼자서 첫 시도에 바르게 접었다. 칭찬이나 도움말을 받지 않았고 여러 번 시도하며 익힌 것도 아니다. 본 것을 기억해 그대로 했으므로 관찰 학습이다.", "strategy": "1. 주인공이 누구의 행동을 먼저 보았는지 찾는다.\\n2. 배우는 동안 보상, 자극의 짝짓기, 갑작스러운 깨달음이 있었는지 하나씩 확인한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'After a rare type of stroke, a painter can no longer tell colors apart. Over three years, researchers interview the painter, take several brain scans, and compare hundreds of paintings that the painter made before and after the stroke. The researchers then write a detailed description of the painter''s experience. Which of the following research methods did the researchers use?', NULL, 'NONE', '["Meta-analysis", "Experiment", "Case study", "Naturalistic observation"]', 'C', 1, '정답 (C) Case study
근거: a detailed description of the painter''s experience
풀이: 사례 연구는 한 사람이나 작은 집단을 여러 자료로 깊이 조사하는 방법이다. 연구자들은 뇌졸중을 겪은 화가 한 명을 3년 동안 면담하고 뇌 영상과 그림을 모아 자세히 기록했다. 드물게 일어나는 일을 연구할 때 자주 쓰는 방법이다.
오답 풀이
(A) 이미 나온 여러 연구의 결과를 통계로 합치는 방법인데 한 사람의 자료만 모았다.
(B) 연구자가 독립변수를 조작해야 하는데 뇌졸중은 연구자가 일으킨 것이 아니다.
(D) 일상 장소에서 끼어들지 않고 행동만 지켜보는 방법인데 면담과 뇌 영상을 썼다.
[어휘] Case study 사례 연구, Naturalistic observation 자연 관찰', 42, '{"translation": "한 화가가 드문 뇌졸중을 겪은 뒤 색을 구별하지 못하게 된다. 연구자들이 3년 동안 이 화가를 면담하고, 뇌 영상을 여러 번 찍고, 뇌졸중 전과 후에 그린 그림 수백 점을 비교한다. 그런 다음 이 화가의 경험을 자세히 기록한 글을 쓴다.\\n다음 중 연구자들이 사용한 연구 방법은 무엇인가?\\n(A) 메타 분석\\n(B) 실험\\n(C) 사례 연구\\n(D) 자연 관찰", "vocab": [["Case study", "사례 연구"], ["Naturalistic observation", "자연 관찰"]], "solution": "사례 연구는 한 사람이나 작은 집단을 여러 자료로 깊이 조사하는 방법이다. 연구자들은 뇌졸중을 겪은 화가 한 명을 3년 동안 면담하고 뇌 영상과 그림을 모아 자세히 기록했다. 드물게 일어나는 일을 연구할 때 자주 쓰는 방법이다.", "strategy": "1. 연구한 사람이 몇 명인지 센다.\\n2. 연구자가 조건을 바꾸었는지, 여러 자료를 모아 깊이 조사했는지, 지켜보기만 했는지 나눈다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Which of the following is the dependent variable in the study?', 'Researchers told 60 volunteers that they were testing a new method of sorting seeds for a community garden. Each volunteer worked alone in a booth for ten minutes. The volunteers had been randomly assigned to be told that their sorted seeds would be counted individually, combined with the seeds of one partner, or combined with the seeds of three partners. The partners did not actually exist. The table shows the mean number of seeds sorted per volunteer in each condition.
|Group size reported|1|2|4|
|Mean seeds sorted|160|120|80|', 'NONE', '["Volunteers'' ratings of their own effort", "Size of the group reported to the volunteers", "Amount of time spent in the booth", "Number of seeds sorted by each volunteer"]', 'D', 1, '정답 (D) Number of seeds sorted by each volunteer
근거: mean number of seeds sorted per volunteer
풀이: 종속변수는 연구자가 조건을 다르게 한 뒤에 잰 결과다. 이 연구에서 다르게 한 것은 자원자가 들은 집단 크기이고, 그에 따라 달라지는지 잰 것은 한 사람이 분류한 씨앗의 수다. 표의 아랫줄에 이 값의 평균이 적혀 있다.
오답 풀이
(A) 노력 정도를 자원자에게 물어보았다는 내용이 없고 실제 결과물의 수를 세었다.
(B) 연구자가 조건마다 다르게 정한 값이므로 독립변수이며 표의 윗줄에 있다.
(C) 모든 자원자가 똑같이 10분 동안 일했으므로 일정하게 유지한 조건이다.
[어휘] dependent variable 종속변수, sorting 분류하기, randomly assigned 무작위로 배정된', 43, '{"translation": "연구자들이 자원자 60명에게 마을 텃밭에 쓸 씨앗을 분류하는 새 방법을 시험한다고 말했다. 자원자는 각자 칸막이 자리에서 10분 동안 혼자 일했다. 자원자는 분류한 씨앗을 한 사람씩 따로 세겠다는 말, 짝 한 명의 씨앗과 합치겠다는 말, 짝 세 명의 씨앗과 합치겠다는 말 가운데 하나를 듣도록 무작위로 배정되었다. 짝은 실제로 없었다. 표는 조건마다 자원자 한 사람이 분류한 씨앗의 평균 수를 보여 준다.\\n|들은 집단 크기|1|2|4|\\n|분류한 씨앗의 평균 수|160|120|80|\\n다음 중 이 연구의 종속변수는 무엇인가?\\n(A) 자원자가 스스로 평가한 노력 정도\\n(B) 자원자가 들은 집단의 크기\\n(C) 칸막이 자리에서 보낸 시간\\n(D) 자원자 한 사람이 분류한 씨앗의 수", "vocab": [["dependent variable", "종속변수"], ["sorting", "분류하기"], ["randomly assigned", "무작위로 배정된"]], "solution": "종속변수는 연구자가 조건을 다르게 한 뒤에 잰 결과다. 이 연구에서 다르게 한 것은 자원자가 들은 집단 크기이고, 그에 따라 달라지는지 잰 것은 한 사람이 분류한 씨앗의 수다. 표의 아랫줄에 이 값의 평균이 적혀 있다.", "strategy": "1. 연구자가 다르게 정한 것과 나중에 잰 것을 나누어 적는다.\\n2. 표의 윗줄과 아랫줄이 각각 어느 쪽인지 확인한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Because the study used deception, which of the following should the researchers do after the data are collected?', 'Researchers told 60 volunteers that they were testing a new method of sorting seeds for a community garden. Each volunteer worked alone in a booth for ten minutes. The volunteers had been randomly assigned to be told that their sorted seeds would be counted individually, combined with the seeds of one partner, or combined with the seeds of three partners. The partners did not actually exist. The table shows the mean number of seeds sorted per volunteer in each condition.
|Group size reported|1|2|4|
|Mean seeds sorted|160|120|80|', 'NONE', '["Avoid mentioning the partners so that the volunteers do not feel embarrassed", "Debrief the volunteers and explain that the partners did not exist", "Publish each volunteer''s name and results so that the study is transparent", "Ask the volunteers for informed consent for the first time"]', 'B', 1, '정답 (B) Debrief the volunteers and explain that the partners did not exist
근거: The partners did not actually exist.
풀이: 사후 설명은 연구가 끝난 뒤 참가자에게 연구의 진짜 목적과 속임수를 쓴 까닭을 알리는 절차다. 자원자들은 짝이 있다고 믿고 참여했다. 따라서 짝이 없었다는 사실과 그렇게 말한 까닭을 설명해 잘못 알게 된 내용을 바로잡아야 한다.
오답 풀이
(A) 사실을 숨긴 채 끝내면 자원자가 잘못된 정보를 계속 믿게 되어 윤리 지침에 어긋난다.
(C) 이름과 결과를 함께 공개하면 개인 정보를 보호하는 비밀 보장을 어기게 된다.
(D) 사전 동의는 연구를 시작하기 전에 받아야 하므로 자료를 모은 뒤에 처음 구하면 늦다.
[어휘] deception 속임수, Debrief 사후 설명을 하다, informed consent 사전 동의', 44, '{"translation": "다음 중 이 연구에서 속임수를 썼기 때문에 자료를 모은 뒤 연구자가 해야 할 일은 무엇인가?\\n(A) 자원자가 민망해하지 않도록 짝에 관한 말을 꺼내지 않는다.\\n(B) 자원자에게 사후 설명을 하고 짝이 실제로 없었다는 것을 알린다.\\n(C) 연구가 투명하도록 각 자원자의 이름과 결과를 공개한다.\\n(D) 자원자에게 처음으로 사전 동의를 구한다.", "vocab": [["deception", "속임수"], ["Debrief", "사후 설명을 하다"], ["informed consent", "사전 동의"]], "solution": "사후 설명은 연구가 끝난 뒤 참가자에게 연구의 진짜 목적과 속임수를 쓴 까닭을 알리는 절차다. 자원자들은 짝이 있다고 믿고 참여했다. 따라서 짝이 없었다는 사실과 그렇게 말한 까닭을 설명해 잘못 알게 된 내용을 바로잡아야 한다.", "strategy": "1. 참가자가 사실과 다르게 알고 있는 내용이 무엇인지 찾는다.\\n2. 윤리 절차마다 연구 전과 후 가운데 언제 하는 일인지 나눈다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Which of the following concepts best explains the pattern of results shown in the table?', 'Researchers told 60 volunteers that they were testing a new method of sorting seeds for a community garden. Each volunteer worked alone in a booth for ten minutes. The volunteers had been randomly assigned to be told that their sorted seeds would be counted individually, combined with the seeds of one partner, or combined with the seeds of three partners. The partners did not actually exist. The table shows the mean number of seeds sorted per volunteer in each condition.
|Group size reported|1|2|4|
|Mean seeds sorted|160|120|80|', 'NONE', '["Social facilitation", "Group polarization", "Groupthink", "Social loafing"]', 'D', 1, '정답 (D) Social loafing
근거: combined with the seeds of three partners
풀이: 사회적 태만은 여러 사람의 결과를 합칠 때 한 사람이 들이는 노력이 줄어드는 현상이다. 따로 세겠다고 들은 사람은 평균 160개를 분류했지만 네 명의 결과를 합친다고 들은 사람은 80개를 분류했다. 합치는 사람이 많을수록 개인의 노력이 줄었다.
오답 풀이
(A) 다른 사람이 지켜볼 때 익숙한 일을 더 잘하는 현상인데 여기서는 수행이 줄었다.
(B) 토의한 뒤 집단의 의견이 처음보다 더 극단으로 가는 현상인데 토의가 없었다.
(C) 의견 일치를 지키려고 반대 의견을 말하지 않는 현상인데 집단이 결정을 내린 일이 없다.
[어휘] Social loafing 사회적 태만, Social facilitation 사회적 촉진', 45, '{"translation": "다음 중 표에 나타난 결과를 가장 잘 설명하는 개념은 무엇인가?\\n(A) 사회적 촉진\\n(B) 집단 극화\\n(C) 집단 사고\\n(D) 사회적 태만", "vocab": [["Social loafing", "사회적 태만"], ["Social facilitation", "사회적 촉진"]], "solution": "사회적 태만은 여러 사람의 결과를 합칠 때 한 사람이 들이는 노력이 줄어드는 현상이다. 따로 세겠다고 들은 사람은 평균 160개를 분류했지만 네 명의 결과를 합친다고 들은 사람은 80개를 분류했다. 합치는 사람이 많을수록 개인의 노력이 줄었다.", "strategy": "1. 집단 크기가 커질 때 한 사람의 결과가 늘었는지 줄었는지 본다.\\n2. 함께 결정하는 상황인지, 결과를 합치는 상황인지 구별한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'A college uses a new test to place first-year students in mathematics courses. When students take the test twice, one week apart, their two scores are nearly identical. However, the scores have almost no relationship with the grades that the students earn in their mathematics courses at the end of the term. Which of the following best describes the test?', NULL, 'NONE', '["Low reliability and high predictive validity", "High reliability and low predictive validity", "High reliability and high predictive validity", "Low reliability and low predictive validity"]', 'B', 1, '정답 (B) High reliability and low predictive validity
근거: the scores have almost no relationship with the grades
풀이: 신뢰도는 같은 시험을 다시 보아도 비슷한 점수가 나오는 정도이고, 예측 타당도는 시험 점수가 나중의 성적이나 행동을 잘 맞히는 정도다. 학생들이 일주일 간격으로 본 두 시험의 점수는 거의 같았으므로 신뢰도가 높다. 그러나 그 점수는 학기 말 수학 성적과 거의 관계가 없었으므로 예측 타당도는 낮다.
오답 풀이
(A) 신뢰도와 예측 타당도를 서로 바꾸어 판단했다. 두 번의 점수가 비슷하면 신뢰도가 높고, 성적과 관계가 없으면 예측 타당도가 낮다.
(C) 신뢰도가 높다는 판단은 맞다. 그러나 시험 점수로 학기 말 성적을 맞힐 수 없으므로 예측 타당도가 높다고 볼 수 없다.
(D) 예측 타당도가 낮다는 판단은 맞다. 그러나 두 번 본 시험의 점수가 거의 같으므로 신뢰도는 높다.
[어휘] reliability 신뢰도, predictive validity 예측 타당도', 46, '{"translation": "한 대학이 신입생에게 알맞은 수학 과목을 정해 주려고 새 시험을 쓴다. 학생들이 일주일 간격으로 시험을 두 번 보았더니 점수가 거의 같다. 그러나 그 점수는 학기 말 수학 성적과 거의 관계가 없다.\\n다음 중 이 시험을 가장 잘 설명한 것은 무엇인가?\\n(A) 신뢰도가 낮고 예측 타당도가 높다.\\n(B) 신뢰도가 높고 예측 타당도가 낮다.\\n(C) 신뢰도와 예측 타당도가 모두 높다.\\n(D) 신뢰도와 예측 타당도가 모두 낮다.", "vocab": [["reliability", "신뢰도"], ["predictive validity", "예측 타당도"]], "solution": "신뢰도는 같은 시험을 다시 보아도 비슷한 점수가 나오는 정도이고, 예측 타당도는 시험 점수가 나중의 성적이나 행동을 잘 맞히는 정도다. 학생들이 일주일 간격으로 본 두 시험의 점수는 거의 같았으므로 신뢰도가 높다. 그러나 그 점수는 학기 말 수학 성적과 거의 관계가 없었으므로 예측 타당도는 낮다.", "strategy": "1. 시험 점수를 무엇과 비교했는지 두 가지를 찾아 적는다.\\n2. 같은 시험끼리의 비교인지, 나중 성적과의 비교인지 나누어 각각 판단한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Researchers study a drug that prevents serotonin from being reabsorbed by the neurons that released it. The drug does not change the amount of serotonin that the neurons release. Which of the following is the most direct effect of the drug at the synapses between neurons?', NULL, 'NONE', '["Serotonin is removed from the synapse more quickly.", "Serotonin remains in the synapse for a longer time.", "The receptors on the receiving neurons disappear.", "The sending neurons stop producing action potentials."]', 'B', 1, '정답 (B) Serotonin remains in the synapse for a longer time.
근거: prevents serotonin from being reabsorbed
풀이: 재흡수는 뉴런이 내보낸 신경전달물질을 같은 뉴런이 다시 빨아들이는 과정이다. 재흡수가 일어나면 시냅스에 있는 신경전달물질이 줄어든다. 이 약은 세로토닌의 재흡수를 막지만 내보내는 양은 바꾸지 않는다. 들어오는 양은 같은데 거두어 가지 못하므로 세로토닌이 시냅스에 더 오래 남는다.
오답 풀이
(A) 다시 빨아들이는 길이 막혔으므로 시냅스에서 없어지는 속도는 오히려 느려진다.
(C) 이 약은 세로토닌이 돌아가는 길을 막을 뿐이고 받는 쪽의 수용체를 없애지 않는다.
(D) 내보내는 양이 그대로라고 했으므로 보내는 뉴런의 신호가 멈추었다고 볼 수 없다.
[어휘] reabsorbed 다시 흡수된, synapses 시냅스', 47, '{"translation": "연구자들이 세로토닌을 내보낸 뉴런이 세로토닌을 다시 빨아들이지 못하게 막는 약을 연구한다. 이 약은 뉴런이 내보내는 세로토닌의 양은 바꾸지 않는다.\\n다음 중 이 약이 뉴런 사이의 시냅스에 가장 직접 미치는 영향은 무엇인가?\\n(A) 세로토닌이 시냅스에서 더 빨리 없어진다.\\n(B) 세로토닌이 시냅스에 더 오래 남는다.\\n(C) 받는 뉴런의 수용체가 사라진다.\\n(D) 보내는 뉴런이 활동 전위를 더는 일으키지 않는다.", "vocab": [["reabsorbed", "다시 흡수된"], ["synapses", "시냅스"]], "solution": "재흡수는 뉴런이 내보낸 신경전달물질을 같은 뉴런이 다시 빨아들이는 과정이다. 재흡수가 일어나면 시냅스에 있는 신경전달물질이 줄어든다. 이 약은 세로토닌의 재흡수를 막지만 내보내는 양은 바꾸지 않는다. 들어오는 양은 같은데 거두어 가지 못하므로 세로토닌이 시냅스에 더 오래 남는다.", "strategy": "1. 신경전달물질이 나오는 과정과 없어지는 과정을 나누어 적는다.\\n2. 약이 어느 과정을 바꾸었는지 표시하고 시냅스에 남는 양이 어떻게 될지 생각한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'What is the range of the number of correct responses across the five sessions?', 'Researchers taught a learner to match printed symbols on a screen. The learner earned a token for every fifth correct response and could later trade the tokens for time with a favorite game. Each of the five training sessions lasted three minutes, and the count of correct responses started again at the beginning of each session. The learner gave 10, 8, 14, 18, and 20 correct responses in sessions 1 through 5, respectively.', 'NONE', '["20", "8", "12", "10"]', 'C', 1, '정답 (C) 12
근거: 10, 8, 14, 18, and 20 correct responses
풀이: 범위는 가장 큰 값에서 가장 작은 값을 뺀 것이다. 바른 반응 수는 10, 8, 14, 18, 20이다. 가장 큰 값은 5회기의 20이고 가장 작은 값은 1회기가 아니라 2회기의 8이다. 20에서 8을 빼면 12이므로 범위는 12다.
오답 풀이
(A) 20은 가장 큰 값이다. 범위를 구하려면 여기서 가장 작은 값을 빼야 한다.
(B) 8은 가장 작은 값이다. 가장 큰 값과의 차이를 구하지 않았다.
(D) 10은 마지막 회기의 20에서 첫 회기의 10을 뺀 값이다. 가장 작은 값은 첫 회기가 아니라 2회기의 8이다.
[어휘] range 범위, sessions 회기', 48, '{"translation": "연구자들이 학습자에게 화면에 나온 기호의 짝을 맞추는 방법을 가르쳤다. 학습자는 바르게 답한 횟수가 다섯 번이 될 때마다 토큰을 하나 받았고, 나중에 토큰을 좋아하는 게임을 할 시간과 바꿀 수 있었다. 훈련은 3분씩 다섯 회기였고 회기가 시작될 때마다 바른 반응의 수를 처음부터 다시 세었다. 바른 반응은 1회기부터 5회기까지 차례로 10, 8, 14, 18, 20번이었다.\\n다섯 회기에 걸친 바른 반응 수의 범위는 얼마인가?\\n(A) 20\\n(B) 8\\n(C) 12\\n(D) 10", "vocab": [["range", "범위"], ["sessions", "회기"]], "solution": "범위는 가장 큰 값에서 가장 작은 값을 뺀 것이다. 바른 반응 수는 10, 8, 14, 18, 20이다. 가장 큰 값은 5회기의 20이고 가장 작은 값은 1회기가 아니라 2회기의 8이다. 20에서 8을 빼면 12이므로 범위는 12다.", "strategy": "1. 회기 순서와 관계없이 가장 큰 값과 가장 작은 값에 표시한다.\\n2. 첫 값과 마지막 값의 차이를 구하지 않도록 확인한 뒤 뺀다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Which of the following changes would place the learner on a fixed-interval schedule of reinforcement?', 'Researchers taught a learner to match printed symbols on a screen. The learner earned a token for every fifth correct response and could later trade the tokens for time with a favorite game. Each of the five training sessions lasted three minutes, and the count of correct responses started again at the beginning of each session. The learner gave 10, 8, 14, 18, and 20 correct responses in sessions 1 through 5, respectively.', 'NONE', '["Giving a token for the first correct response after each 60-second period", "Giving a token after a number of correct responses that changes each time", "Giving a token for each and every correct response", "Giving a token for the first correct response after waiting periods of unpredictable length"]', 'A', 1, '정답 (A) Giving a token for the first correct response after each 60-second period
근거: fixed-interval schedule
풀이: 간격 계획은 반응 횟수가 아니라 지난 시간을 기준으로 강화한다. 그중 고정 간격 계획은 기다리는 시간이 늘 같다. 60초가 지난 뒤 처음 나온 바른 반응에 토큰을 주면 기준이 시간이고 그 길이도 일정하므로 고정 간격 계획이 된다.
오답 풀이
(B) 기준이 반응 횟수이고 그 횟수가 매번 달라지므로 변동 비율 계획이다.
(C) 모든 바른 반응을 강화하므로 부분 강화가 아니라 연속 강화 계획이다.
(D) 시간을 기준으로 하지만 기다리는 시간이 매번 달라지므로 변동 간격 계획이다.
[어휘] fixed-interval schedule 고정 간격 계획, reinforcement 강화', 49, '{"translation": "다음 중 어떻게 바꾸면 학습자가 고정 간격 강화 계획에 따라 토큰을 받게 되는가?\\n(A) 60초가 지날 때마다 그 뒤 처음 나온 바른 반응에 토큰을 준다.\\n(B) 매번 달라지는 횟수만큼 바르게 답한 뒤에 토큰을 준다.\\n(C) 바른 반응이 나올 때마다 토큰을 준다.\\n(D) 길이를 예측할 수 없는 시간이 지난 뒤 처음 나온 바른 반응에 토큰을 준다.", "vocab": [["fixed-interval schedule", "고정 간격 계획"], ["reinforcement", "강화"]], "solution": "간격 계획은 반응 횟수가 아니라 지난 시간을 기준으로 강화한다. 그중 고정 간격 계획은 기다리는 시간이 늘 같다. 60초가 지난 뒤 처음 나온 바른 반응에 토큰을 주면 기준이 시간이고 그 길이도 일정하므로 고정 간격 계획이 된다.", "strategy": "1. 토큰을 주는 기준이 횟수인지 시간인지 먼저 나눈다.\\n2. 그 기준이 늘 같은지 매번 달라지는지 본다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'A psychiatrist evaluates Sofia, a college student. For nine days, Sofia has been unusually excited and full of energy. She sleeps about two hours a night but says that she feels rested, she talks so fast that her friends cannot follow her, and she has spent all of her savings on musical instruments that she does not need. She has stopped going to class. Which of the following is most consistent with Sofia''s symptoms?', NULL, 'NONE', '["A manic episode", "A major depressive episode", "A panic attack", "A specific phobia"]', 'A', 1, '정답 (A) A manic episode
근거: sleeps about two hours a night but says that she feels rested
풀이: 조증 삽화는 기분이 지나치게 들뜨고 기운이 넘치는 상태가 일주일 이상 이어지며 생활에 큰 문제를 일으키는 시기다. 삽화는 증상이 이어지는 일정한 기간을 뜻한다. 소피아는 9일 동안 거의 자지 않고도 푹 쉬었다고 느꼈다. 말이 매우 빨랐고, 모아 둔 돈을 필요 없는 악기에 모두 썼으며, 수업에도 가지 않았다. 이 증상은 조증 삽화와 맞는다.
오답 풀이
(B) 슬프거나 아무 일에도 흥미가 없는 상태가 2주 이상 이어지는 시기다. 소피아는 반대로 몹시 들뜨고 기운이 넘쳤다.
(C) 갑자기 심한 두려움이 몰려와 몇 분 안에 가장 심해지는 짧은 일이다. 소피아의 상태는 9일 동안 이어졌고 두려움도 나오지 않는다.
(D) 높은 곳이나 동물처럼 정해진 대상이나 상황을 지나치게 두려워하는 장애다. 소피아가 무엇을 두려워한다는 내용이 없다.
[어휘] manic episode 조증 삽화, symptoms 증상', 50, '{"translation": "정신과 의사가 대학생 소피아를 평가한다. 소피아는 9일 동안 몹시 들뜨고 기운이 넘쳤다. 밤에 두 시간쯤 자면서도 푹 쉬었다고 느끼고, 친구들이 알아듣지 못할 만큼 빨리 말하며, 모아 둔 돈을 모두 필요 없는 악기를 사는 데 썼다. 수업에는 더 이상 가지 않는다.\\n다음 중 소피아의 증상과 가장 잘 맞는 것은 무엇인가?\\n(A) 조증 삽화\\n(B) 주요 우울 삽화\\n(C) 공황 발작\\n(D) 특정 공포증", "vocab": [["manic episode", "조증 삽화"], ["symptoms", "증상"]], "solution": "조증 삽화는 기분이 지나치게 들뜨고 기운이 넘치는 상태가 일주일 이상 이어지며 생활에 큰 문제를 일으키는 시기다. 삽화는 증상이 이어지는 일정한 기간을 뜻한다. 소피아는 9일 동안 거의 자지 않고도 푹 쉬었다고 느꼈다. 말이 매우 빨랐고, 모아 둔 돈을 필요 없는 악기에 모두 썼으며, 수업에도 가지 않았다. 이 증상은 조증 삽화와 맞는다.", "strategy": "1. 기분이 들떠 있는지, 가라앉아 있는지, 두려운지 먼저 나눈다.\\n2. 며칠 동안 이어졌는지와 생활에 어떤 문제가 생겼는지 확인한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'A researcher wants to know whether the color of eyeglass lenses affects the ability to detect faint lights. Participants who wear yellow lenses sit in a dark room for 20 minutes before they are tested. Participants who wear clear lenses are tested immediately after they come in from a sunny hallway. Which of the following changes would best allow the researcher to draw a conclusion about the effect of lens color?', NULL, 'NONE', '["Asking all of the participants to agree on the results", "Giving both groups lenses of the same color", "Reporting only the scores of the participants who detected the most lights", "Having both groups spend the same amount of time in the dark before the test"]', 'D', 1, '정답 (D) Having both groups spend the same amount of time in the dark before the test
근거: tested immediately after they come in from a sunny hallway
풀이: 렌즈 색의 효과를 알려면 두 집단에서 렌즈 색만 달라야 한다. 그런데 노란 렌즈 집단은 어두운 방에 20분 동안 있었고, 투명 렌즈 집단은 밝은 복도에서 들어오자마자 검사를 받았다. 어두운 곳에 오래 있으면 눈이 어둠에 적응해 희미한 빛을 더 잘 알아차린다. 어둠 속에서 보낸 시간이 결과를 흐리는 가외 변수이므로 두 집단이 같은 시간을 보내게 해야 한다.
오답 풀이
(A) 참가자들이 결과에 동의해도 검사 전에 눈이 어둠에 적응한 정도의 차이는 그대로 남는다.
(B) 렌즈 색은 알아보려는 독립변수이므로 똑같이 하면 색의 효과를 비교할 수 없다.
(C) 높은 점수만 골라 보고하면 자료가 한쪽으로 치우쳐 두 집단을 바르게 비교할 수 없다.
[어휘] faint 희미한, detect 알아차리다', 51, '{"translation": "연구자가 안경 렌즈의 색이 희미한 빛을 알아차리는 능력에 영향을 주는지 알아보려고 한다. 노란 렌즈를 쓴 참가자는 어두운 방에 20분 동안 앉아 있다가 검사를 받는다. 투명 렌즈를 쓴 참가자는 햇빛이 드는 복도에서 들어오자마자 검사를 받는다.\\n다음 중 어떻게 바꾸면 연구자가 렌즈 색의 효과에 관한 결론을 가장 잘 내릴 수 있는가?\\n(A) 모든 참가자에게 결과에 대해 의견이 일치하도록 부탁한다.\\n(B) 두 집단에 같은 색 렌즈를 준다.\\n(C) 빛을 가장 많이 알아차린 참가자의 점수만 보고한다.\\n(D) 검사 전에 두 집단이 어두운 곳에서 같은 시간을 보내게 한다.", "vocab": [["faint", "희미한"], ["detect", "알아차리다"]], "solution": "렌즈 색의 효과를 알려면 두 집단에서 렌즈 색만 달라야 한다. 그런데 노란 렌즈 집단은 어두운 방에 20분 동안 있었고, 투명 렌즈 집단은 밝은 복도에서 들어오자마자 검사를 받았다. 어두운 곳에 오래 있으면 눈이 어둠에 적응해 희미한 빛을 더 잘 알아차린다. 어둠 속에서 보낸 시간이 결과를 흐리는 가외 변수이므로 두 집단이 같은 시간을 보내게 해야 한다.", "strategy": "1. 두 집단 사이에 다른 점을 모두 적는다.\\n2. 알아보려는 조건은 그대로 두고, 그 밖에 결과를 바꿀 수 있는 차이를 없애는 보기를 고른다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Kei believes that a single mistake during an audition will end her career as a musician, and she visits a therapist. The therapist asks Kei to list auditions in which she made a mistake and was still chosen. Together, they replace her original belief with the statement "One mistake rarely decides the result." Which of the following techniques did the therapist use?', NULL, 'NONE', '["Cognitive restructuring", "Free association", "Systematic desensitization", "A token economy"]', 'A', 1, '정답 (A) Cognitive restructuring
근거: replace her original belief
풀이: 인지 재구성은 사실과 맞지 않는 생각을 찾아 근거를 따져 보고 더 알맞은 생각으로 바꾸는 인지 치료 기법이다. 치료자는 케이의 믿음에 맞지 않는 실제 경험을 찾게 했다. 그리고 그 믿음을 새로운 문장으로 바꾸었으므로 인지 재구성을 쓴 것이다.
오답 풀이
(B) 떠오르는 생각을 거르지 않고 말하게 해 무의식을 살피는 정신역동 치료의 기법이다.
(C) 긴장을 푼 상태에서 두려운 자극을 약한 것부터 마주하게 하는 기법인데 그런 단계가 없다.
(D) 바람직한 행동을 할 때마다 토큰을 주는 기법인데 치료자는 보상을 주지 않았다.
[어휘] Cognitive restructuring 인지 재구성, Free association 자유 연상', 52, '{"translation": "오디션에서 한 번만 실수해도 음악가로서의 앞날이 끝난다고 믿는 케이가 치료자를 찾아간다. 치료자는 케이가 실수를 하고도 뽑혔던 오디션을 적어 보게 한다. 그런 다음 두 사람은 처음의 믿음을 “실수 한 번으로 결과가 정해지는 일은 드물다”로 바꾼다.\\n다음 중 치료자가 사용한 기법은 무엇인가?\\n(A) 인지 재구성\\n(B) 자유 연상\\n(C) 체계적 둔감화\\n(D) 토큰 경제", "vocab": [["Cognitive restructuring", "인지 재구성"], ["Free association", "자유 연상"]], "solution": "인지 재구성은 사실과 맞지 않는 생각을 찾아 근거를 따져 보고 더 알맞은 생각으로 바꾸는 인지 치료 기법이다. 치료자는 케이의 믿음에 맞지 않는 실제 경험을 찾게 했다. 그리고 그 믿음을 새로운 문장으로 바꾸었으므로 인지 재구성을 쓴 것이다.", "strategy": "1. 치료자가 바꾸려는 것이 생각인지 행동인지 무의식인지 정한다.\\n2. 치료자가 실제로 시킨 일을 한 문장으로 줄여 기법의 뜻과 견준다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Based on the data in the graph, which of the following statements is true?', 'Researchers read a list of 12 unrelated words aloud to 60 volunteers at a rate of one word every two seconds. The volunteers had been randomly assigned to one of two groups. The first group wrote down as many of the words as possible immediately after hearing the last word. The second group counted backward by threes for 30 seconds before writing down the words. The graph shows the mean percentage of words that each group recalled from each part of the list.

[[img:/testprep/img/ap_psych01_53.svg]]', 'NONE', '["Counting backward improved recall of the first three words.", "Counting backward lowered recall most for the last three words.", "The immediate group recalled the middle words better than the first words.", "Both groups recalled the last three words equally well."]', 'B', 1, '정답 (B) Counting backward lowered recall most for the last three words.
근거: the mean percentage of words that each group recalled from each part of the list
풀이: 위치마다 두 선의 높이 차이를 비교한다. 처음 세 낱말에서는 바로 적은 집단이 조금 높을 뿐이다. 마지막 세 낱말에서는 바로 적은 집단이 80%를 조금 넘고 거꾸로 센 집단은 40%보다 낮다. 차이가 가장 큰 곳이 마지막 부분이므로 거기서 회상이 가장 많이 낮아졌다.
오답 풀이
(A) 처음 세 낱말에서도 거꾸로 센 집단의 점이 더 낮으므로 회상이 높아지지 않았다.
(C) 바로 적은 집단은 처음 낱말을 70%쯤, 가운데 낱말을 50%보다 적게 기억했다.
(D) 마지막 부분은 두 선이 가장 멀리 떨어진 곳이므로 비슷하다고 볼 수 없다.
[어휘] counted backward 거꾸로 세었다, unrelated 서로 관계없는', 53, '{"translation": "연구자들이 서로 관계없는 낱말 12개를 2초에 하나씩 자원자 60명에게 소리 내어 읽어 주었다. 자원자는 두 집단에 무작위로 배정되어 있었다. 첫째 집단은 마지막 낱말을 들은 직후 기억나는 낱말을 모두 적었다. 둘째 집단은 30초 동안 3씩 빼며 거꾸로 수를 센 뒤 낱말을 적었다. 그래프는 목록의 각 부분에서 각 집단이 기억해 낸 낱말의 평균 백분율을 보여 준다. (가로축: 목록에서 낱말의 위치, 세로축: 기억해 낸 낱말의 백분율)\\n그래프의 자료에 따르면 다음 중 맞는 설명은 무엇인가?\\n(A) 거꾸로 세기는 처음 세 낱말의 회상을 높였다.\\n(B) 거꾸로 세기는 마지막 세 낱말의 회상을 가장 많이 낮추었다.\\n(C) 바로 적은 집단은 처음 낱말보다 가운데 낱말을 더 잘 기억했다.\\n(D) 두 집단은 마지막 세 낱말을 똑같이 잘 기억했다.", "vocab": [["counted backward", "거꾸로 세었다"], ["unrelated", "서로 관계없는"]], "solution": "위치마다 두 선의 높이 차이를 비교한다. 처음 세 낱말에서는 바로 적은 집단이 조금 높을 뿐이다. 마지막 세 낱말에서는 바로 적은 집단이 80%를 조금 넘고 거꾸로 센 집단은 40%보다 낮다. 차이가 가장 큰 곳이 마지막 부분이므로 거기서 회상이 가장 많이 낮아졌다.", "strategy": "1. 가로축의 위치마다 두 선이 얼마나 떨어져 있는지 적는다.\\n2. 보기가 같은 집단 안의 비교인지 두 집단 사이의 비교인지 나눈다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Which of the following best explains why the researchers used random assignment in this study?', 'Researchers read a list of 12 unrelated words aloud to 60 volunteers at a rate of one word every two seconds. The volunteers had been randomly assigned to one of two groups. The first group wrote down as many of the words as possible immediately after hearing the last word. The second group counted backward by threes for 30 seconds before writing down the words. The graph shows the mean percentage of words that each group recalled from each part of the list.

[[img:/testprep/img/ap_psych01_54.svg]]', 'NONE', '["To ensure that the volunteers were representative of all adults", "To guarantee that every volunteer had the same memory ability", "To keep the volunteers from learning the purpose of the study", "To reduce preexisting differences between the two groups"]', 'D', 1, '정답 (D) To reduce preexisting differences between the two groups
근거: randomly assigned to one of two groups
풀이: 무작위 배정은 이미 모인 참가자를 우연에 따라 집단으로 나누는 절차다. 이렇게 하면 원래 기억을 잘하는 사람이 한 집단에 몰릴 가능성이 줄어든다. 집단 사이에 원래 있던 차이가 줄어들어야 결과의 차이를 거꾸로 세기의 효과로 볼 수 있다.
오답 풀이
(A) 모집단을 대표하는지는 사람을 뽑는 방법인 무작위 추출과 관련된다.
(B) 집단 사이의 차이를 줄일 뿐이고 사람마다 다른 기억 능력을 똑같게 만들지는 못한다.
(C) 연구 목적을 숨기는 일은 눈가림이나 속임수와 관련되고 배정 방법과는 다르다.
[어휘] random assignment 무작위 배정, preexisting 전부터 있던', 54, '{"translation": "다음 중 연구자들이 무작위 배정을 사용한 까닭을 가장 잘 설명한 것은 무엇인가?\\n(A) 자원자가 모든 성인을 대표하게 하려고\\n(B) 모든 자원자의 기억 능력이 똑같다고 보장하려고\\n(C) 자원자가 연구의 목적을 알지 못하게 하려고\\n(D) 두 집단에 원래 있던 차이를 줄이려고", "vocab": [["random assignment", "무작위 배정"], ["preexisting", "전부터 있던"]], "solution": "무작위 배정은 이미 모인 참가자를 우연에 따라 집단으로 나누는 절차다. 이렇게 하면 원래 기억을 잘하는 사람이 한 집단에 몰릴 가능성이 줄어든다. 집단 사이에 원래 있던 차이가 줄어들어야 결과의 차이를 거꾸로 세기의 효과로 볼 수 있다.", "strategy": "1. 참가자를 뽑는 절차와 나누는 절차를 구별한다.\\n2. 보장한다고 단정한 보기는 우연에 따른 방법으로 정말 가능한지 따진다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Both groups recalled words 1–3 better than words 4–9. Which of the following concepts is demonstrated by this result?', 'Researchers read a list of 12 unrelated words aloud to 60 volunteers at a rate of one word every two seconds. The volunteers had been randomly assigned to one of two groups. The first group wrote down as many of the words as possible immediately after hearing the last word. The second group counted backward by threes for 30 seconds before writing down the words. The graph shows the mean percentage of words that each group recalled from each part of the list.

[[img:/testprep/img/ap_psych01_55.svg]]', 'NONE', '["Primacy effect", "Recency effect", "Testing effect", "Spacing effect"]', 'A', 1, '정답 (A) Primacy effect
근거: recalled words 1–3 better than words 4–9
풀이: 계열 위치 효과는 목록에서 낱말이 놓인 자리에 따라 기억되는 정도가 달라지는 현상이다. 그중 목록의 앞부분을 가운데보다 잘 기억하는 것이 초두 효과다. 두 집단 모두 처음 세 낱말의 회상이 가운데 낱말보다 높았으므로 초두 효과를 보여 준다.
오답 풀이
(B) 목록의 마지막 부분을 잘 기억하는 현상이므로 처음 세 낱말의 결과와 자리가 다르다.
(C) 시험을 보며 기억을 꺼내는 연습이 나중 기억을 높이는 현상인데 연습 시험이 없었다.
(D) 학습을 여러 날로 나누면 더 잘 기억하는 현상인데 목록을 한 번만 들려주었다.
[어휘] Primacy effect 초두 효과, Recency effect 최신 효과', 55, '{"translation": "다음 중 두 집단이 모두 4~9번째 낱말보다 1~3번째 낱말을 더 잘 기억한 결과가 보여 주는 개념은 무엇인가?\\n(A) 초두 효과\\n(B) 최신 효과\\n(C) 시험 효과\\n(D) 간격 효과", "vocab": [["Primacy effect", "초두 효과"], ["Recency effect", "최신 효과"]], "solution": "계열 위치 효과는 목록에서 낱말이 놓인 자리에 따라 기억되는 정도가 달라지는 현상이다. 그중 목록의 앞부분을 가운데보다 잘 기억하는 것이 초두 효과다. 두 집단 모두 처음 세 낱말의 회상이 가운데 낱말보다 높았으므로 초두 효과를 보여 준다.", "strategy": "1. 잘 기억한 낱말이 목록의 앞, 가운데, 뒤 가운데 어디에 있는지 표시한다.\\n2. 자리에 관한 개념과 연습 방법에 관한 개념을 나눈다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'A participant spends the night in a sleep laboratory. At 5:00 a.m., the recordings show that the participant''s eyes are moving rapidly, that her brain waves are similar to those of a person who is awake, and that the muscles in her arms and legs are completely relaxed. Which of the following stages of sleep is the participant most likely experiencing?', NULL, 'NONE', '["NREM Stage 1", "NREM Stage 2", "REM sleep", "NREM Stage 3"]', 'C', 1, '정답 (C) REM sleep
근거: eyes are moving rapidly
풀이: 렘수면은 눈이 빠르게 움직이고 뇌는 깨어 있을 때처럼 활발한데 몸의 근육은 풀려 있는 수면 단계다. 뇌는 활발하고 몸은 움직이지 않는다는 점이 다른 단계와 다르다. 참가자의 기록에는 빠른 눈 운동, 깨어 있을 때와 비슷한 뇌파, 완전히 풀린 근육이 모두 나타났으므로 렘수면이다.
오답 풀이
(A) 막 잠이 드는 얕은 단계로 근육이 완전히 풀리거나 눈이 빠르게 움직이지 않는다.
(B) 1단계보다 조금 깊은 잠으로 뇌파가 깨어 있을 때와 비슷하지 않고 빠른 눈 운동도 없다.
(D) 깊은 잠으로 느린 뇌파가 나타나므로 깨어 있을 때와 비슷한 뇌파라는 기록과 맞지 않는다.
[어휘] REM sleep 렘수면, brain waves 뇌파', 56, '{"translation": "참가자가 수면 실험실에서 밤을 보낸다. 새벽 5시에 기록을 보니 눈이 빠르게 움직이고, 뇌파는 깨어 있는 사람의 뇌파와 비슷하며, 팔다리의 근육은 완전히 풀려 있다.\\n다음 중 이때 참가자가 있을 가능성이 가장 큰 수면 단계는 무엇인가?\\n(A) 비렘 1단계\\n(B) 비렘 2단계\\n(C) 렘수면\\n(D) 비렘 3단계", "vocab": [["REM sleep", "렘수면"], ["brain waves", "뇌파"]], "solution": "렘수면은 눈이 빠르게 움직이고 뇌는 깨어 있을 때처럼 활발한데 몸의 근육은 풀려 있는 수면 단계다. 뇌는 활발하고 몸은 움직이지 않는다는 점이 다른 단계와 다르다. 참가자의 기록에는 빠른 눈 운동, 깨어 있을 때와 비슷한 뇌파, 완전히 풀린 근육이 모두 나타났으므로 렘수면이다.", "strategy": "1. 눈, 뇌파, 근육의 기록을 따로 적는다.\\n2. 세 기록이 모두 맞는 단계를 고르고 하나라도 어긋나면 지운다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Researchers survey 300 teenagers, middle-aged adults, and older adults on a single occasion. The older adults report having far fewer online friendships than the teenagers do. The researchers conclude that people lose online friendships as they grow older. Which of the following best explains why this conclusion may be flawed?', NULL, 'NONE', '["People are not able to report how many online friendships they have.", "The researchers studied the same people as they grew older.", "The age groups grew up with different access to technology.", "Differences between age groups are always caused by biological changes."]', 'C', 1, '정답 (C) The age groups grew up with different access to technology.
근거: on a single occasion
풀이: 이 연구는 나이가 다른 집단을 한 번에 비교한 횡단 연구다. 이런 연구에서는 집단마다 나이뿐 아니라 태어나 자란 시대도 다르다. 노인은 젊을 때 온라인 기술을 접하기 어려웠지만 지금의 십 대는 어릴 때부터 써 왔다. 노인에게 온라인 친구가 적은 것은 나이가 들며 잃어서가 아니라 자란 시대가 달라서일 수 있다. 같은 사람이 나이 들며 어떻게 변하는지는 조사하지 않았다.
오답 풀이
(A) 온라인 친구가 몇 명인지는 누구나 대략 답할 수 있다. 실제로 이 연구에서도 참가자들이 답했다.
(B) 같은 사람을 나이 들 때까지 따라가며 조사했다면 종단 연구다. 이 연구는 한 번만 조사했으므로 사실과 다르다.
(D) 나이 집단의 차이는 자란 시대나 문화 때문에도 생긴다. 언제나 생물학적 변화 때문이라고 단정할 수 없다.
[어휘] survey 설문 조사하다, on a single occasion 한 번', 57, '{"translation": "연구자들이 십 대, 중년, 노인을 합쳐 300명을 한 번만 설문 조사한다. 노인은 십 대보다 온라인 친구가 훨씬 적다고 보고한다. 연구자들은 사람이 나이가 들수록 온라인 친구를 잃는다고 결론 내린다.\\n다음 중 이 결론이 잘못되었을 수 있는 까닭을 가장 잘 설명한 것은 무엇인가?\\n(A) 사람들은 온라인 친구가 몇 명인지 보고할 수 없다.\\n(B) 연구자들은 같은 사람들이 나이 드는 과정을 조사했다.\\n(C) 나이 집단마다 자라면서 접한 기술이 달랐다.\\n(D) 나이 집단의 차이는 언제나 생물학적 변화 때문에 생긴다.", "vocab": [["survey", "설문 조사하다"], ["on a single occasion", "한 번"]], "solution": "이 연구는 나이가 다른 집단을 한 번에 비교한 횡단 연구다. 이런 연구에서는 집단마다 나이뿐 아니라 태어나 자란 시대도 다르다. 노인은 젊을 때 온라인 기술을 접하기 어려웠지만 지금의 십 대는 어릴 때부터 써 왔다. 노인에게 온라인 친구가 적은 것은 나이가 들며 잃어서가 아니라 자란 시대가 달라서일 수 있다. 같은 사람이 나이 들며 어떻게 변하는지는 조사하지 않았다.", "strategy": "1. 같은 사람을 여러 번 조사했는지, 다른 사람들을 한 번 조사했는지 확인한다.\\n2. 한 번 조사했다면 나이 말고 집단마다 다른 경험이 있는지 찾는다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Two brothers have a similar genetic vulnerability to depression. The older brother has had a fairly calm life and has never experienced depression. The younger brother lost his job and a close friend in the same year, and he developed depression several months later. Which of the following best explains why only one of the brothers developed depression?', NULL, 'NONE', '["The diathesis-stress model", "The psychodynamic perspective", "The general adaptation syndrome", "The humanistic perspective"]', 'A', 1, '정답 (A) The diathesis-stress model
근거: lost his job and a close friend in the same year
풀이: 취약성 스트레스 모형은 타고난 취약성과 스트레스가 큰 경험이 함께 있을 때 심리 장애가 생긴다고 설명한다. 두 형제는 취약성이 비슷했지만 큰 스트레스를 겪은 사람은 동생뿐이었다. 그래서 동생에게만 우울증이 생긴 까닭을 이 모형으로 설명할 수 있다.
오답 풀이
(B) 장애의 원인을 어린 시절에 생긴 무의식의 갈등에서 찾는데 그런 내용이 나오지 않는다.
(C) 스트레스를 받은 몸이 경고, 저항, 소진 단계를 거친다는 이론이다. 두 형제의 유전적 취약성과 우울증의 관계는 설명하지 않는다.
(D) 사회적 지지가 부족하거나 잠재력을 펴지 못한 데서 원인을 찾으며 유전은 다루지 않는다.
[어휘] diathesis-stress model 취약성 스트레스 모형, vulnerability 취약성', 58, '{"translation": "두 형제는 우울증에 걸리기 쉬운 유전적 취약성을 비슷하게 가지고 있다. 형은 비교적 평온하게 살아왔고 우울증에 걸리지 않았다. 동생은 같은 해에 직장을 잃고 친한 친구를 떠나보냈으며 몇 달 뒤 우울증이 생겼다.\\n다음 중 두 형제 가운데 한 사람만 우울증에 걸린 까닭을 가장 잘 설명하는 것은 무엇인가?\\n(A) 취약성 스트레스 모형\\n(B) 정신역동 관점\\n(C) 일반 적응 증후군\\n(D) 인본주의 관점", "vocab": [["diathesis-stress model", "취약성 스트레스 모형"], ["vulnerability", "취약성"]], "solution": "취약성 스트레스 모형은 타고난 취약성과 스트레스가 큰 경험이 함께 있을 때 심리 장애가 생긴다고 설명한다. 두 형제는 취약성이 비슷했지만 큰 스트레스를 겪은 사람은 동생뿐이었다. 그래서 동생에게만 우울증이 생긴 까닭을 이 모형으로 설명할 수 있다.", "strategy": "1. 두 사람이 똑같이 가진 것과 한 사람만 겪은 것을 나누어 적는다.\\n2. 두 가지를 모두 써서 설명하는 이론을 고른다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'A new teacher is told that Lena is shy and will not take part in class. As a result, the teacher rarely asks Lena questions and gives only short replies when Lena speaks. After a month, Lena, who used to speak often, no longer talks in class. The teacher thinks, "I was right about her from the start." Which of the following best explains the change in Lena''s behavior?', NULL, 'NONE', '["Mere exposure effect", "Self-fulfilling prophecy", "Upward social comparison", "False consensus effect"]', 'B', 1, '정답 (B) Self-fulfilling prophecy
근거: As a result, the teacher rarely asks Lena questions
풀이: 자기 충족 예언은 어떤 사람에 대한 믿음 때문에 그 사람을 다르게 대하고, 그 결과 믿음대로 행동이 나타나는 현상이다. 교사는 레나가 말하지 않을 것이라고 믿어 질문을 거의 하지 않았다. 그러자 자주 말하던 레나가 정말로 말을 하지 않게 되었다.
오답 풀이
(A) 어떤 대상을 여러 번 접할수록 더 좋아하게 되는 현상인데 호감의 변화는 나오지 않는다.
(C) 자기보다 나은 사람과 자신을 견주는 일인데 레나가 다른 학생과 비교했다는 말이 없다.
(D) 다른 사람도 자기와 같은 의견일 것이라고 지나치게 크게 어림하는 경향이다.
[어휘] Self-fulfilling prophecy 자기 충족 예언, Mere exposure effect 단순 노출 효과', 59, '{"translation": "새로 온 교사가 레나는 수줍음이 많아 수업에 참여하지 않을 것이라는 말을 듣는다. 그래서 교사는 레나에게 거의 질문하지 않고 레나가 말할 때 짧게만 대답한다. 한 달이 지나자 전에는 자주 말하던 레나가 수업에서 말을 하지 않게 된다. 교사는 “역시 처음부터 내 생각이 맞았어”라고 생각한다.\\n다음 중 레나의 행동이 달라진 까닭을 가장 잘 설명하는 것은 무엇인가?\\n(A) 단순 노출 효과\\n(B) 자기 충족 예언\\n(C) 상향 사회 비교\\n(D) 허위 합의 효과", "vocab": [["Self-fulfilling prophecy", "자기 충족 예언"], ["Mere exposure effect", "단순 노출 효과"]], "solution": "자기 충족 예언은 어떤 사람에 대한 믿음 때문에 그 사람을 다르게 대하고, 그 결과 믿음대로 행동이 나타나는 현상이다. 교사는 레나가 말하지 않을 것이라고 믿어 질문을 거의 하지 않았다. 그러자 자주 말하던 레나가 정말로 말을 하지 않게 되었다.", "strategy": "1. 누구의 믿음이 먼저 있었고 그 믿음 때문에 어떤 행동을 했는지 적는다.\\n2. 상대의 행동이 그 뒤에 달라졌는지 시간 순서로 확인한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'A patient whose corpus callosum has been severed looks at a dot in the center of a screen. The patient''s language functions are located in the left hemisphere. A researcher briefly presents a picture of a key in the patient''s left visual field only. The patient is then asked to find the object by touch among several objects hidden behind a curtain. Which of the following responses is the patient most likely to show?', NULL, 'NONE', '["Finding the key with the right hand only and easily naming it", "Finding the key with the left hand but having difficulty naming it", "Being unable to find the key with either hand because neither hemisphere received the image", "Naming the key right away but being unable to find it with either hand"]', 'B', 1, '정답 (B) Finding the key with the left hand but having difficulty naming it
근거: left visual field only
풀이: 왼쪽 시야에 보인 그림은 오른쪽 반구로 간다. 오른쪽 반구는 왼손을 움직이므로 왼손으로 열쇠를 더듬어 찾을 수 있다. 그런데 이 환자의 언어 기능은 왼쪽 반구에 있다. 두 반구를 잇는 뇌량이 잘렸기 때문에 그림에 관한 정보가 왼쪽 반구로 건너가지 못한다. 그래서 왼손으로 열쇠를 찾으면서도 이름은 잘 말하지 못한다.
오답 풀이
(A) 오른손과 말하기는 왼쪽 반구가 맡는데 왼쪽 시야의 정보는 오른쪽 반구로 간다.
(C) 뇌량이 잘려도 왼쪽 시야의 그림은 오른쪽 반구에 전달되므로 볼 수 없는 것이 아니다.
(D) 언어를 맡은 왼쪽 반구가 그림을 받지 못했으므로 이름을 바로 말하기 어렵다.
[어휘] corpus callosum 뇌량, left visual field 왼쪽 시야, hemisphere 반구', 60, '{"translation": "뇌량을 자른 환자가 화면 가운데의 점을 바라본다. 이 환자의 언어 기능은 왼쪽 반구에 있다. 연구자가 환자의 왼쪽 시야에만 열쇠 그림을 잠깐 보여 준다. 그런 다음 커튼 뒤에 숨긴 여러 물건 가운데서 만져 보고 그 물건을 찾으라고 한다.\\n다음 중 환자가 보일 가능성이 가장 큰 반응은 무엇인가?\\n(A) 오른손으로만 열쇠를 찾고 이름도 쉽게 말한다.\\n(B) 왼손으로 열쇠를 찾지만 이름은 잘 말하지 못한다.\\n(C) 어느 반구에도 그림이 전달되지 않아 두 손 모두 열쇠를 찾지 못한다.\\n(D) 열쇠의 이름을 바로 말하지만 두 손 모두 열쇠를 찾지 못한다.", "vocab": [["corpus callosum", "뇌량"], ["left visual field", "왼쪽 시야"], ["hemisphere", "반구"]], "solution": "왼쪽 시야에 보인 그림은 오른쪽 반구로 간다. 오른쪽 반구는 왼손을 움직이므로 왼손으로 열쇠를 더듬어 찾을 수 있다. 그런데 이 환자의 언어 기능은 왼쪽 반구에 있다. 두 반구를 잇는 뇌량이 잘렸기 때문에 그림에 관한 정보가 왼쪽 반구로 건너가지 못한다. 그래서 왼손으로 열쇠를 찾으면서도 이름은 잘 말하지 못한다.", "strategy": "1. 그림이 보인 시야와 그 정보를 받는 반구를 화살표로 잇는다. 시야와 반구는 좌우가 반대다.\\n2. 그 반구가 움직이는 손과 언어를 맡은 반구를 적고, 두 반구가 이어져 있는지 확인한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Which of the following research methods did the researchers use to combine the results?', 'Researchers combined the results of 18 earlier studies of a kindness activity. In each study, one group completed the activity every week and a comparison group did not. For each study, the researchers subtracted the comparison group''s mean life satisfaction score from the activity group''s mean score and expressed the difference in standard deviation units. When the results of all 18 studies were combined, the overall effect size was +0.35.', 'NONE', '["Naturalistic observation", "Longitudinal study", "Case study", "Meta-analysis"]', 'D', 1, '정답 (D) Meta-analysis
근거: combined the results of 18 earlier studies
풀이: 메타 분석은 같은 주제를 다룬 여러 연구의 결과를 통계로 합쳐 전체 결론을 얻는 방법이다. 연구자들은 새 참가자를 모으지 않고 이전 연구 18편의 결과를 모았다. 연구마다 두 집단의 차이를 같은 단위로 바꾼 다음 하나의 효과 크기로 합쳤으므로 메타 분석이다.
오답 풀이
(A) 사람들의 행동을 일상 장소에서 그대로 지켜보는 방법인데 새로 관찰한 사람이 없다.
(B) 같은 사람을 오랫동안 여러 번 조사하는 방법인데 서로 다른 연구 18편을 합쳤다.
(C) 한 사람이나 작은 집단을 깊이 조사하는 방법인데 많은 연구의 결과를 모았다.
[어휘] Meta-analysis 메타 분석, Longitudinal study 종단 연구', 61, '{"translation": "연구자들이 친절 활동에 관한 이전 연구 18편의 결과를 합쳤다. 각 연구에서 한 집단은 매주 친절 활동을 했고 비교 집단은 하지 않았다. 연구자들은 연구마다 활동 집단의 삶의 만족도 평균에서 비교 집단의 평균을 빼고, 그 차이를 표준편차 단위로 나타냈다. 18편의 결과를 모두 합치자 전체 효과 크기는 +0.35였다.\\n다음 중 연구자들이 결과를 합치는 데 사용한 연구 방법은 무엇인가?\\n(A) 자연 관찰\\n(B) 종단 연구\\n(C) 사례 연구\\n(D) 메타 분석", "vocab": [["Meta-analysis", "메타 분석"], ["Longitudinal study", "종단 연구"]], "solution": "메타 분석은 같은 주제를 다룬 여러 연구의 결과를 통계로 합쳐 전체 결론을 얻는 방법이다. 연구자들은 새 참가자를 모으지 않고 이전 연구 18편의 결과를 모았다. 연구마다 두 집단의 차이를 같은 단위로 바꾼 다음 하나의 효과 크기로 합쳤으므로 메타 분석이다.", "strategy": "1. 연구자가 자료를 새로 모았는지, 이미 나온 연구를 썼는지 본다.\\n2. 사람을 조사했는지, 연구 결과를 합쳤는지 구별한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Which of the following statements best describes what the overall effect size indicates?', 'Researchers combined the results of 18 earlier studies of a kindness activity. In each study, one group completed the activity every week and a comparison group did not. For each study, the researchers subtracted the comparison group''s mean life satisfaction score from the activity group''s mean score and expressed the difference in standard deviation units. When the results of all 18 studies were combined, the overall effect size was +0.35.', 'NONE', '["The mean score increased by 0.35 points in every study.", "Exactly 35 percent of the participants became more satisfied.", "On average, the activity groups scored 0.35 standard deviations higher.", "The probability that the results occurred by chance is 0.35."]', 'C', 1, '정답 (C) On average, the activity groups scored 0.35 standard deviations higher.
근거: in standard deviation units
풀이: 효과 크기는 두 집단의 차이가 얼마나 큰지를 나타낸다. 이 연구에서는 활동 집단의 평균에서 비교 집단의 평균을 빼고 표준편차 단위로 바꾸었다. 합친 값이 양수 0.35이므로 활동 집단이 평균 0.35 표준편차만큼 높았다는 뜻이다.
오답 풀이
(A) 0.35는 연구 18편을 합친 값이므로 연구마다 똑같이 나온 것이 아니다. 단위도 시험 점수가 아니라 표준편차다.
(B) 효과 크기는 두 집단의 평균이 얼마나 다른지를 나타낸다. 만족하게 된 사람의 비율은 이 값으로 알 수 없다.
(D) 결과가 우연히 나올 확률은 통계적 유의성을 검정할 때 쓰는 값이다. 효과 크기는 확률이 아니라 차이의 크기다.
[어휘] effect size 효과 크기, standard deviations 표준편차', 62, '{"translation": "다음 중 전체 효과 크기가 뜻하는 것을 가장 잘 설명한 것은 무엇인가?\\n(A) 모든 연구에서 평균 점수가 0.35점 올랐다.\\n(B) 참가자의 정확히 35퍼센트가 더 만족하게 되었다.\\n(C) 활동 집단의 점수가 평균 0.35 표준편차만큼 더 높았다.\\n(D) 결과가 우연히 나왔을 확률이 0.35다.", "vocab": [["effect size", "효과 크기"], ["standard deviations", "표준편차"]], "solution": "효과 크기는 두 집단의 차이가 얼마나 큰지를 나타낸다. 이 연구에서는 활동 집단의 평균에서 비교 집단의 평균을 빼고 표준편차 단위로 바꾸었다. 합친 값이 양수 0.35이므로 활동 집단이 평균 0.35 표준편차만큼 높았다는 뜻이다.", "strategy": "1. 글에서 이 값의 단위가 무엇이고 어느 평균에서 어느 평균을 뺐는지 찾는다.\\n2. 값을 확률, 백분율, 원래 점수로 바꾸어 말한 보기를 지운다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Tia accidentally touches a hot pan while she is cooking dinner. Her hand pulls away from the pan before she is aware of any pain. A moment later, she feels the pain and puts her hand under cold water. Which of the following best explains why Tia''s hand moved away so quickly?', NULL, 'NONE', '["The motor cortex decided to move her hand before the sensory neurons were activated.", "Glial cells carried the message directly from her skin to her muscles.", "Interneurons in the spinal cord passed the message from sensory neurons to motor neurons.", "The parasympathetic nervous system prepared her body to respond to danger."]', 'C', 1, '정답 (C) Interneurons in the spinal cord passed the message from sensory neurons to motor neurons.
근거: before she is aware of any pain
풀이: 반사궁은 자극이 뇌에서 처리되기를 기다리지 않고 척수에서 바로 반응을 일으키는 길이다. 감각 뉴런이 뜨겁다는 신호를 척수로 보내면 연합 뉴런이 이를 운동 뉴런에 전하고 근육이 움직인다. 그래서 티아는 아픔을 느끼기 전에 손을 뗐다.
오답 풀이
(A) 감각 신호가 들어와야 반응이 시작되며 이 빠른 반응은 피질의 결정을 기다리지 않는다.
(B) 신경 교세포는 뉴런을 받쳐 주고 감싸는 일을 하며 피부의 신호를 근육에 전하지 않는다.
(D) 부교감 신경계는 몸을 쉬게 하는 일을 맡으며 위험에 대비시키는 것은 교감 신경계다.
[어휘] Interneurons 연합 뉴런, sensory neurons 감각 뉴런, motor neurons 운동 뉴런', 63, '{"translation": "티아가 저녁을 만들다가 실수로 뜨거운 냄비에 손을 댄다. 아픔을 느끼기도 전에 손이 냄비에서 떨어진다. 잠시 뒤 아픔을 느끼고 찬물에 손을 담근다.\\n다음 중 티아의 손이 이렇게 빨리 움직인 까닭을 가장 잘 설명한 것은 무엇인가?\\n(A) 감각 뉴런이 활성화되기 전에 운동 피질이 손을 움직이기로 정했다.\\n(B) 신경 교세포가 피부에서 근육으로 신호를 곧바로 전했다.\\n(C) 척수의 연합 뉴런이 감각 뉴런의 신호를 운동 뉴런에 전했다.\\n(D) 부교감 신경계가 위험에 반응하도록 몸을 준비시켰다.", "vocab": [["Interneurons", "연합 뉴런"], ["sensory neurons", "감각 뉴런"], ["motor neurons", "운동 뉴런"]], "solution": "반사궁은 자극이 뇌에서 처리되기를 기다리지 않고 척수에서 바로 반응을 일으키는 길이다. 감각 뉴런이 뜨겁다는 신호를 척수로 보내면 연합 뉴런이 이를 운동 뉴런에 전하고 근육이 움직인다. 그래서 티아는 아픔을 느끼기 전에 손을 뗐다.", "strategy": "1. 몸이 움직인 때와 느낌을 알아차린 때의 순서를 적는다.\\n2. 보기마다 말한 신경 구조가 실제로 하는 일을 떠올려 순서와 맞는지 본다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Sora believes that she writes better when she uses blue ink. To check her idea, she looks through her notebooks and marks every essay that was written in blue ink and received praise. She skips the essays in blue ink that received low grades and tells herself that they do not matter. Which of the following best describes the way Sora tested her belief?', NULL, 'NONE', '["Framing", "Hindsight bias", "Gambler''s fallacy", "Confirmation bias"]', 'D', 1, '정답 (D) Confirmation bias
근거: skips the essays in blue ink that received low grades
풀이: 확증 편향은 자기 믿음에 맞는 정보만 찾고 맞지 않는 정보는 무시하는 경향이다. 소라는 파란 잉크로 써서 칭찬받은 글에는 표시했다. 그러나 파란 잉크로 썼는데 낮은 점수를 받은 글은 중요하지 않다며 건너뛰었다. 이렇게 하면 믿음에 맞는 글만 남아 믿음이 틀렸는지 알 수 없으므로 확증 편향이다.
오답 풀이
(A) 같은 정보라도 표현 방식에 따라 판단이 달라지는 현상인데 표현을 바꾼 일이 없다.
(B) 결과를 안 뒤에 처음부터 알고 있었다고 여기는 경향인데 소라는 자료를 골라 보았다.
(C) 앞의 우연한 결과가 다음 결과를 바꾼다고 믿는 오류인데 우연한 사건을 예측하지 않았다.
[어휘] Confirmation bias 확증 편향, Hindsight bias 사후 확신 편향', 64, '{"translation": "소라는 파란 잉크를 쓰면 글을 더 잘 쓴다고 믿는다. 자기 생각이 맞는지 확인하려고 공책들을 살펴보며 파란 잉크로 써서 칭찬받은 글에 모두 표시한다. 파란 잉크로 썼지만 낮은 점수를 받은 글은 건너뛰며 그것들은 중요하지 않다고 스스로에게 말한다.\\n다음 중 소라가 자기 믿음을 확인한 방식을 가장 잘 나타내는 것은 무엇인가?\\n(A) 틀 짓기\\n(B) 사후 확신 편향\\n(C) 도박사의 오류\\n(D) 확증 편향", "vocab": [["Confirmation bias", "확증 편향"], ["Hindsight bias", "사후 확신 편향"]], "solution": "확증 편향은 자기 믿음에 맞는 정보만 찾고 맞지 않는 정보는 무시하는 경향이다. 소라는 파란 잉크로 써서 칭찬받은 글에는 표시했다. 그러나 파란 잉크로 썼는데 낮은 점수를 받은 글은 중요하지 않다며 건너뛰었다. 이렇게 하면 믿음에 맞는 글만 남아 믿음이 틀렸는지 알 수 없으므로 확증 편향이다.", "strategy": "1. 주인공이 확인하기 전부터 믿고 있던 생각을 적는다.\\n2. 살펴본 정보와 무시한 정보가 각각 그 믿음에 맞는지 견준다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'A design teacher helps an eight-year-old student build a paper bridge. At first, the teacher gives a hint for every step. As the student becomes more skilled, the teacher gives fewer hints, and eventually the student builds a bridge without help. Which of the following concepts best describes the way the teacher helped the student?', NULL, 'NONE', '["Assimilation", "Conservation", "Scaffolding", "Object permanence"]', 'C', 1, '정답 (C) Scaffolding
근거: the teacher gives fewer hints
풀이: 비계 설정은 아이가 혼자 하기 어려운 일을 할 수 있도록 도움을 주다가, 아이가 익숙해지면 도움을 줄이는 방법이다. 비계는 건물을 지을 때 잠시 세우는 발판을 뜻한다. 교사는 처음에 단계마다 힌트를 주었고, 학생이 능숙해지자 힌트를 줄였다. 마지막에는 학생이 혼자 다리를 만들었으므로 비계 설정이다.
오답 풀이
(A) 새 정보를 이미 가진 틀에 맞추어 넣는 아이의 생각 과정이며 교사가 돕는 방법이 아니다.
(B) 모양이 바뀌어도 양은 같다는 것을 아는 능력인데 양을 비교하는 내용이 없다.
(D) 눈에 보이지 않아도 물건이 계속 있다는 것을 아는 능력으로 아기 때 발달한다.
[어휘] Scaffolding 비계 설정, Conservation 보존 개념', 65, '{"translation": "디자인 교사가 여덟 살 학생이 종이 다리를 만드는 것을 돕는다. 처음에는 단계마다 힌트를 준다. 학생이 능숙해질수록 힌트를 줄이고, 마지막에는 학생이 혼자 다리를 만든다.\\n다음 중 교사가 학생을 도운 방법을 가장 잘 나타내는 개념은 무엇인가?\\n(A) 동화\\n(B) 보존 개념\\n(C) 비계 설정\\n(D) 대상 영속성", "vocab": [["Scaffolding", "비계 설정"], ["Conservation", "보존 개념"]], "solution": "비계 설정은 아이가 혼자 하기 어려운 일을 할 수 있도록 도움을 주다가, 아이가 익숙해지면 도움을 줄이는 방법이다. 비계는 건물을 지을 때 잠시 세우는 발판을 뜻한다. 교사는 처음에 단계마다 힌트를 주었고, 학생이 능숙해지자 힌트를 줄였다. 마지막에는 학생이 혼자 다리를 만들었으므로 비계 설정이다.", "strategy": "1. 묻는 것이 아이의 생각이 바뀐 과정인지, 다른 사람이 도운 방법인지 나눈다.\\n2. 학생이 능숙해질 때 도움의 양이 어떻게 달라졌는지 본다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Sol gives a poor presentation because he did not practice enough. Sol''s mentor tells him honestly that his preparation was weak. The mentor also tells Sol that he will always be valued as a person and that one failure does not change that. According to humanistic psychology, which of the following did the mentor demonstrate?', NULL, 'NONE', '["External locus of control", "Self-efficacy", "Projection", "Unconditional positive regard"]', 'D', 1, '정답 (D) Unconditional positive regard
근거: he will always be valued as a person
풀이: 무조건적 긍정적 존중은 어떤 행동을 했는지와 관계없이 상대를 가치 있는 사람으로 받아들이는 태도다. 멘토는 준비가 부족했다고 솔직하게 말했지만 솔이 언제나 소중한 사람이라고 했다. 행동은 평가하면서도 사람은 조건 없이 존중한 것이다.
오답 풀이
(A) 삶의 결과가 운이나 남에게 달려 있다고 믿는 것인데 멘토의 말은 원인에 관한 것이 아니다.
(B) 자기가 어떤 일을 해낼 수 있다고 믿는 마음인데 여기서는 멘토가 솔을 대하는 태도를 묻는다.
(C) 자기 마음속의 감정을 다른 사람의 것으로 돌리는 방어 기제인데 그런 말이 나오지 않는다.
[어휘] Unconditional positive regard 무조건적 긍정적 존중, humanistic psychology 인본주의 심리학', 66, '{"translation": "솔은 충분히 연습하지 않아 발표를 망친다. 솔의 멘토는 준비가 부족했다고 솔직하게 말한다. 그러면서도 솔이 언제나 소중한 사람이며 한 번의 실패로 그 생각이 달라지지 않는다고 말한다.\\n인본주의 심리학에 따르면 다음 중 멘토가 보여 준 것은 무엇인가?\\n(A) 외적 통제 소재\\n(B) 자기 효능감\\n(C) 투사\\n(D) 무조건적 긍정적 존중", "vocab": [["Unconditional positive regard", "무조건적 긍정적 존중"], ["humanistic psychology", "인본주의 심리학"]], "solution": "무조건적 긍정적 존중은 어떤 행동을 했는지와 관계없이 상대를 가치 있는 사람으로 받아들이는 태도다. 멘토는 준비가 부족했다고 솔직하게 말했지만 솔이 언제나 소중한 사람이라고 했다. 행동은 평가하면서도 사람은 조건 없이 존중한 것이다.", "strategy": "1. 멘토가 솔의 행동에 대해 한 말과 솔이라는 사람에 대해 한 말을 나누어 적는다.\\n2. 사람을 받아들이는 데 조건이 붙었는지 확인한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'While bird-watching, Fatima stands in a forest with her eyes closed. A bird calls from her left side. The sound reaches her left ear a tiny fraction of a second before it reaches her right ear, and she immediately points toward the bird. Which of the following best explains how Fatima determined the location of the bird?', NULL, 'NONE', '["Her brain detected a change in the pitch of the call.", "Her cochlea vibrated most strongly at one particular place.", "Her brain used the difference in the sound''s arrival time at each ear.", "Her sensitivity to the call decreased as the sound continued."]', 'C', 1, '정답 (C) Her brain used the difference in the sound''s arrival time at each ear.
근거: reaches her left ear a tiny fraction of a second before
풀이: 소리가 한쪽에서 나면 그쪽 귀에 먼저 닿는다. 뇌는 두 귀에 소리가 닿은 시각의 아주 작은 차이를 이용해 소리가 난 방향을 알아낸다. 새소리는 파티마의 왼쪽 귀에 먼저 닿고 오른쪽 귀에 조금 늦게 닿았다. 뇌가 이 차이를 이용했으므로 파티마는 눈을 감고도 새가 왼쪽에 있다는 것을 알았다.
오답 풀이
(A) 음높이는 어떤 소리인지 구별하는 데 쓰이며 소리가 난 방향을 바로 알려 주지 않는다.
(B) 진동이 가장 센 위치로 음높이를 알아낸다는 장소 이론의 설명이며 방향과는 관계가 없다.
(D) 같은 자극이 이어질 때 둔해지는 감각 순응의 설명인데 파티마는 소리를 듣자마자 가리켰다.
[어휘] arrival time 도착 시각, cochlea 달팽이관', 67, '{"translation": "파티마는 새를 보려고 숲에서 눈을 감고 서 있다. 왼쪽에서 새가 운다. 그 소리는 오른쪽 귀보다 왼쪽 귀에 아주 조금 먼저 닿고, 파티마는 바로 새가 있는 쪽을 가리킨다.\\n다음 중 파티마가 새의 위치를 알아낸 방법을 가장 잘 설명한 것은 무엇인가?\\n(A) 뇌가 울음소리의 높이가 바뀐 것을 알아차렸다.\\n(B) 달팽이관의 한 지점이 가장 세게 진동했다.\\n(C) 뇌가 소리가 두 귀에 닿은 시각의 차이를 이용했다.\\n(D) 소리가 이어지면서 울음소리에 대한 민감도가 낮아졌다.", "vocab": [["arrival time", "도착 시각"], ["cochlea", "달팽이관"]], "solution": "소리가 한쪽에서 나면 그쪽 귀에 먼저 닿는다. 뇌는 두 귀에 소리가 닿은 시각의 아주 작은 차이를 이용해 소리가 난 방향을 알아낸다. 새소리는 파티마의 왼쪽 귀에 먼저 닿고 오른쪽 귀에 조금 늦게 닿았다. 뇌가 이 차이를 이용했으므로 파티마는 눈을 감고도 새가 왼쪽에 있다는 것을 알았다.", "strategy": "1. 알아낸 것이 소리의 방향인지, 높이인지, 크기인지 가른다.\\n2. 글에서 두 귀에 다르게 전해진 것이 무엇인지 찾는다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'A dog has learned to salivate when a bell rings. A researcher then rings the bell many times without giving the dog any food, and the dog stops salivating. The next morning, the researcher rings the bell again without food, and the dog salivates a small amount. Which of the following best describes the dog''s response the next morning?', NULL, 'NONE', '["Spontaneous recovery", "Stimulus discrimination", "Higher-order conditioning", "Stimulus generalization"]', 'A', 1, '정답 (A) Spontaneous recovery
근거: The next morning, the researcher rings the bell again without food
풀이: 소거는 조건 자극만 되풀이해 주어 조건 반응이 사라지게 하는 것이다. 자발적 회복은 소거된 반응이 시간이 지난 뒤 다시 나타나는 현상이다. 개는 먹이 없이 종소리만 여러 번 듣고 침을 흘리지 않게 되었다. 그런데 다음 날 아침 종소리를 듣자 다시 배우지 않았는데도 침을 조금 흘렸다. 그러므로 자발적 회복이다.
오답 풀이
(B) 조건 자극과 비슷한 다른 자극에는 반응하지 않는 것인데 소리는 한 가지뿐이었다.
(C) 조건 자극을 새로운 자극과 짝지어 학습을 이어 가는 것인데 새 자극이 나오지 않았다.
(D) 조건 자극과 비슷한 새 자극에도 반응하는 것인데 처음과 똑같은 종을 울렸다.
[어휘] Spontaneous recovery 자발적 회복, Stimulus discrimination 자극 변별', 68, '{"translation": "개가 종소리에 침을 흘리도록 학습했다. 그 뒤 연구자가 먹이 없이 종만 여러 번 울리자 개는 더 이상 침을 흘리지 않는다. 다음 날 아침 연구자가 먹이 없이 종을 다시 울리자 개가 침을 조금 흘린다.\\n다음 중 다음 날 아침 개의 반응을 가장 잘 나타내는 것은 무엇인가?\\n(A) 자발적 회복\\n(B) 자극 변별\\n(C) 고차 조건 형성\\n(D) 자극 일반화", "vocab": [["Spontaneous recovery", "자발적 회복"], ["Stimulus discrimination", "자극 변별"]], "solution": "소거는 조건 자극만 되풀이해 주어 조건 반응이 사라지게 하는 것이다. 자발적 회복은 소거된 반응이 시간이 지난 뒤 다시 나타나는 현상이다. 개는 먹이 없이 종소리만 여러 번 듣고 침을 흘리지 않게 되었다. 그런데 다음 날 아침 종소리를 듣자 다시 배우지 않았는데도 침을 조금 흘렸다. 그러므로 자발적 회복이다.", "strategy": "1. 반응이 생긴 때, 사라진 때, 다시 나타난 때를 순서대로 적는다.\\n2. 다시 나타나기 전에 새로 배운 것이 있었는지, 자극이 바뀌었는지 확인한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'A test developer creates a new reasoning test for high school students. To establish national percentile ranks, the developer gives the test to 500 students who won prizes in logic contests. When a typical high school student takes the test, the student receives a very low percentile rank. Which of the following changes would most directly correct this problem?', NULL, 'NONE', '["Giving all of the contest winners the same amount of time to finish the test", "Testing the same contest winners again several weeks later", "Randomly assigning the contest winners to different testing rooms", "Giving the test to a representative sample of high school students across the country"]', 'D', 1, '정답 (D) Giving the test to a representative sample of high school students across the country
근거: students who won prizes in logic contests
풀이: 백분위 순위는 비교 집단에서 자기보다 점수가 낮은 사람의 비율로 정해진다. 그래서 비교 집단이 누구인지가 중요하다. 개발자는 논리 대회에서 상을 받은 학생들만 비교 집단으로 삼았다. 추리를 잘하는 학생들과 비교하면 평범한 학생의 순위는 매우 낮게 나온다. 전국 고등학생을 대표하는 표본으로 기준을 다시 만들면 이 문제가 해결된다.
오답 풀이
(A) 시험 시간을 똑같이 주는 것은 시험 조건을 맞추는 표준화의 한 부분이다. 비교 집단이 여전히 수상자뿐이므로 순위 문제는 남는다.
(B) 같은 시험을 다시 보게 하면 점수가 일관되는지, 곧 신뢰도를 알 수 있다. 비교 집단은 바뀌지 않는다.
(C) 무작위 배정은 이미 모인 사람을 나누는 방법이다. 시험실을 나누어도 시험을 본 사람은 모두 수상자다.
[어휘] percentile ranks 백분위 순위, representative sample 대표성 있는 표본', 69, '{"translation": "시험 개발자가 고등학생용 추리력 시험을 새로 만든다. 전국 백분위 순위를 정하려고 논리 대회에서 상을 받은 학생 500명에게 시험을 보게 한다. 평범한 고등학생이 시험을 보았더니 백분위 순위가 매우 낮게 나온다.\\n다음 중 어떻게 바꾸면 이 문제가 가장 직접 해결되는가?\\n(A) 모든 대회 수상자에게 시험 시간을 똑같이 준다.\\n(B) 같은 대회 수상자를 몇 주 뒤에 다시 검사한다.\\n(C) 대회 수상자를 여러 시험실에 무작위로 배정한다.\\n(D) 전국 고등학생을 대표하는 표본에게 시험을 보게 한다.", "vocab": [["percentile ranks", "백분위 순위"], ["representative sample", "대표성 있는 표본"]], "solution": "백분위 순위는 비교 집단에서 자기보다 점수가 낮은 사람의 비율로 정해진다. 그래서 비교 집단이 누구인지가 중요하다. 개발자는 논리 대회에서 상을 받은 학생들만 비교 집단으로 삼았다. 추리를 잘하는 학생들과 비교하면 평범한 학생의 순위는 매우 낮게 나온다. 전국 고등학생을 대표하는 표본으로 기준을 다시 만들면 이 문제가 해결된다.", "strategy": "1. 시험 점수를 누구와 비교해야 하는지 적는다.\\n2. 지금 비교 집단에 누가 빠져 있는지 찾고, 그 사람들을 넣는 보기를 고른다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Andre learns about a job opening in another city. The work would be interesting, and the salary is high. However, if he took the job, he would have to live far away from his parents and closest friends. Andre starts the application several times but stops each time. Which of the following types of motivational conflict best describes Andre''s situation?', NULL, 'NONE', '["Approach-approach", "Approach-avoidance", "Avoidance-avoidance", "Intrinsic-extrinsic"]', 'B', 1, '정답 (B) Approach-avoidance
근거: he would have to live far away from his parents and closest friends
풀이: 접근-회피 갈등은 하나의 선택에 끌리는 점과 피하고 싶은 점이 함께 있을 때 생긴다. 안드레가 고민하는 일자리는 하나다. 그 일자리에는 일이 재미있고 급여가 많다는 끌리는 점이 있다. 부모와 친한 친구들에게서 멀어진다는 피하고 싶은 점도 있다. 그래서 지원서를 쓰다가 그만두기를 되풀이한다.
오답 풀이
(A) 마음에 드는 두 가지 가운데 하나를 골라야 하는 갈등인데 안드레 앞의 선택은 하나다.
(C) 싫은 두 가지 가운데 하나를 골라야 하는 갈등인데 이 일자리에는 끌리는 점도 있다.
(D) 활동이 즐거워서 하는지 보상 때문에 하는지 나누는 동기의 종류이며 선택할 때 생기는 갈등의 이름이 아니다.
[어휘] Approach-avoidance 접근-회피, motivational conflict 동기 갈등', 70, '{"translation": "안드레는 다른 도시에 일자리가 났다는 것을 알게 된다. 그 일은 재미있을 것 같고 급여도 많다. 그러나 그 일을 맡으면 부모와 친한 친구들에게서 멀리 떨어져 살아야 한다. 안드레는 몇 번이나 지원서를 쓰기 시작했다가 그만둔다.\\n다음 중 안드레의 상황을 가장 잘 나타내는 동기 갈등은 무엇인가?\\n(A) 접근-접근 갈등\\n(B) 접근-회피 갈등\\n(C) 회피-회피 갈등\\n(D) 내재적-외재적 갈등", "vocab": [["Approach-avoidance", "접근-회피"], ["motivational conflict", "동기 갈등"]], "solution": "접근-회피 갈등은 하나의 선택에 끌리는 점과 피하고 싶은 점이 함께 있을 때 생긴다. 안드레가 고민하는 일자리는 하나다. 그 일자리에는 일이 재미있고 급여가 많다는 끌리는 점이 있다. 부모와 친한 친구들에게서 멀어진다는 피하고 싶은 점도 있다. 그래서 지원서를 쓰다가 그만두기를 되풀이한다.", "strategy": "1. 선택할 수 있는 대상이 몇 개인지 센다.\\n2. 대상마다 끌리는 점과 피하고 싶은 점을 따로 적는다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'In a study of a new therapy, the participants agreed only to let the researchers report their scores using code numbers instead of names. Later, one of the researchers wants to show videos of the therapy sessions at a university seminar. The participants'' faces can be clearly seen in the videos. Which of the following should the researcher do before showing the videos?', NULL, 'NONE', '["Obtain informed consent from the participants for this use of the videos", "Assume that the original consent applies to the videos", "Remove the participants'' names but leave their faces visible", "Ask the people at the seminar not to talk about the videos"]', 'A', 1, '정답 (A) Obtain informed consent from the participants for this use of the videos
근거: agreed only to let the researchers report their scores using code numbers
풀이: 사전 동의는 자기 자료가 어떻게 쓰이는지 설명을 듣고 참여를 허락하는 것이다. 참가자들이 허락한 것은 이름 대신 부호를 써서 점수를 보고하는 일뿐이다. 치료 장면을 찍은 영상을 세미나에서 보여 주는 것은 허락한 적이 없다. 얼굴이 보여 누구인지 알 수 있으므로, 영상을 쓰는 목적을 설명하고 새로 동의를 받아야 한다.
오답 풀이
(B) 처음 동의는 점수를 부호로 보고하는 데에만 해당한다. 영상을 보여 주는 일까지 허락했다고 볼 수 없다.
(C) 이름을 지워도 얼굴이 보이면 누구인지 알 수 있다. 비밀 보장이 되지 않고 참가자의 허락도 받지 않았다.
(D) 세미나 참석자에게 부탁해도 얼굴은 이미 공개된다. 영상을 써도 되는지는 참석자가 아니라 참가자가 정한다.
[어휘] informed consent 사전 동의, code numbers 부호 번호', 71, '{"translation": "한 치료 연구에서 참가자들은 연구자가 이름 대신 부호를 써서 점수를 보고하는 데에만 동의했다. 나중에 한 연구자가 대학 세미나에서 치료 장면을 찍은 영상을 보여 주고 싶어 한다. 영상에는 참가자의 얼굴이 뚜렷하게 보인다.\\n다음 중 영상을 보여 주기 전에 연구자가 해야 할 일은 무엇인가?\\n(A) 영상을 이렇게 쓰는 것에 대해 참가자에게 사전 동의를 받는다.\\n(B) 처음에 받은 동의가 영상에도 적용된다고 본다.\\n(C) 참가자의 이름은 지우지만 얼굴은 보이게 둔다.\\n(D) 세미나에 온 사람들에게 영상 이야기를 하지 말라고 부탁한다.", "vocab": [["informed consent", "사전 동의"], ["code numbers", "부호 번호"]], "solution": "사전 동의는 자기 자료가 어떻게 쓰이는지 설명을 듣고 참여를 허락하는 것이다. 참가자들이 허락한 것은 이름 대신 부호를 써서 점수를 보고하는 일뿐이다. 치료 장면을 찍은 영상을 세미나에서 보여 주는 것은 허락한 적이 없다. 얼굴이 보여 누구인지 알 수 있으므로, 영상을 쓰는 목적을 설명하고 새로 동의를 받아야 한다.", "strategy": "1. 참가자가 처음에 허락한 자료와 쓰임을 적는다.\\n2. 새로 하려는 일이 그 안에 들어가는지, 참가자가 누구인지 드러나는지 확인한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'After a stroke, Arlo understands everything that people say to him and can follow complicated directions. He also knows what he wants to say. However, when he tries to speak, he produces only short, slow phrases with great effort, such as "Coffee . . . drink . . . now." Which of the following areas of Arlo''s brain was most likely damaged?', NULL, 'NONE', '["Occipital lobe", "Wernicke''s area", "Broca''s area", "Somatosensory cortex"]', 'C', 1, '정답 (C) Broca''s area
근거: short, slow phrases with great effort
풀이: 브로카 영역은 말을 만들어 내는 일을 맡으며 대개 왼쪽 전두엽에 있다. 알로는 남의 말을 모두 알아듣고 자기가 하고 싶은 말도 안다. 그런데 말을 하려고 하면 짧은 말만 느리고 힘들게 나온다. 이해는 그대로이고 말을 만들어 내는 데만 문제가 있으므로 브로카 영역이 손상되었을 가능성이 크다.
오답 풀이
(A) 눈으로 본 정보를 처리하는 곳인데 알로에게 보는 문제가 있다는 말은 없다.
(B) 말의 뜻을 이해하는 일을 맡는데 알로는 남의 말을 모두 알아듣는다.
(D) 몸에 닿는 느낌을 처리하는 곳이며 말을 만들어 내는 일을 맡지 않는다.
[어휘] Broca''s area 브로카 영역, Wernicke''s area 베르니케 영역', 72, '{"translation": "알로는 뇌졸중을 겪은 뒤에도 남이 하는 말을 모두 알아듣고 복잡한 지시도 따를 수 있다. 자기가 하고 싶은 말도 안다. 그러나 말을 하려고 하면 “커피… 마셔… 지금”처럼 짧은 말만 느리고 힘들게 나온다.\\n다음 중 알로가 손상을 입었을 가능성이 가장 큰 뇌 부위는 어디인가?\\n(A) 후두엽\\n(B) 베르니케 영역\\n(C) 브로카 영역\\n(D) 체감각 피질", "vocab": [["Broca''s area", "브로카 영역"], ["Wernicke''s area", "베르니케 영역"]], "solution": "브로카 영역은 말을 만들어 내는 일을 맡으며 대개 왼쪽 전두엽에 있다. 알로는 남의 말을 모두 알아듣고 자기가 하고 싶은 말도 안다. 그런데 말을 하려고 하면 짧은 말만 느리고 힘들게 나온다. 이해는 그대로이고 말을 만들어 내는 데만 문제가 있으므로 브로카 영역이 손상되었을 가능성이 크다.", "strategy": "1. 말을 알아듣는 능력과 말을 만들어 내는 능력을 나누어 그대로인지 나빠졌는지 적는다.\\n2. 나빠진 능력을 맡는 부위를 고른다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'While waiting for an appointment in a large office building, a visitor walks through many of the hallways. No one rewards her or gives her directions. Later, a receptionist offers a gift card to anyone who can reach the first-floor exit within one minute. The visitor immediately takes the shortest route to the exit. Which of the following concepts best explains why the visitor was able to take the shortest route right away?', NULL, 'NONE', '["Latent learning", "Shaping", "Observational learning", "Superstitious behavior"]', 'A', 1, '정답 (A) Latent learning
근거: No one rewards her or gives her directions
풀이: 잠재 학습은 보상 없이 배워 두었지만 겉으로 드러나지 않다가, 쓸 까닭이 생기면 나타나는 학습이다. 방문객은 보상을 받지 않고 복도를 걸어 다니며 건물의 길을 익혔다. 그때는 배운 것이 행동에 드러나지 않았다. 안내원이 상품권을 주겠다고 하자 가장 짧은 길로 바로 갔으므로 그 전에 이미 길을 배운 것이다.
오답 풀이
(B) 목표에 가까운 행동을 조금씩 강화하는 방법인데 돌아다니는 동안 보상이 없었다.
(C) 다른 사람의 행동을 보고 배우는 것인데 방문객은 혼자 복도를 걸었다.
(D) 행동과 관계없이 우연히 보상을 받은 사람이 그 행동 때문이라고 여겨 되풀이하는 것이다. 방문객이 우연히 보상받은 행동은 나오지 않는다.
[어휘] Latent learning 잠재 학습, Shaping 행동 조성', 73, '{"translation": "방문객이 큰 사무실 건물에서 약속 시간을 기다리며 여러 복도를 걷는다. 아무도 상을 주거나 길을 알려 주지 않는다. 나중에 안내원이 1층 출구까지 1분 안에 가는 사람에게 상품권을 주겠다고 한다. 방문객은 바로 가장 짧은 길로 출구에 간다.\\n다음 중 방문객이 가장 짧은 길을 바로 갈 수 있었던 까닭을 가장 잘 설명하는 개념은 무엇인가?\\n(A) 잠재 학습\\n(B) 행동 조성\\n(C) 관찰 학습\\n(D) 미신 행동", "vocab": [["Latent learning", "잠재 학습"], ["Shaping", "행동 조성"]], "solution": "잠재 학습은 보상 없이 배워 두었지만 겉으로 드러나지 않다가, 쓸 까닭이 생기면 나타나는 학습이다. 방문객은 보상을 받지 않고 복도를 걸어 다니며 건물의 길을 익혔다. 그때는 배운 것이 행동에 드러나지 않았다. 안내원이 상품권을 주겠다고 하자 가장 짧은 길로 바로 갔으므로 그 전에 이미 길을 배운 것이다.", "strategy": "1. 배운 때와 배운 것을 행동으로 보인 때를 나누어 적는다.\\n2. 보상이 배우는 동안 있었는지, 배운 뒤에 나왔는지 확인한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'A recycling group asks Rosa to put a small sticker in her window, and she agrees. Two weeks later, the same group asks Rosa to spend an entire day working at a collection center. Rosa agrees to this request as well. Which of the following persuasion techniques did the group use?', NULL, 'NONE', '["Door-in-the-face technique", "Foot-in-the-door technique", "The halo effect", "The central route to persuasion"]', 'B', 1, '정답 (B) Foot-in-the-door technique
근거: the same group asks Rosa to spend an entire day working at a collection center
풀이: 문간에 발 들여놓기 기법은 들어주기 쉬운 작은 부탁을 먼저 해서 승낙을 받은 뒤 더 큰 부탁을 하는 방법이다. 작은 부탁을 들어준 사람은 다음 부탁도 들어줄 가능성이 커진다. 단체는 먼저 작은 스티커를 붙여 달라고 했고 로사는 그러겠다고 했다. 2주 뒤에는 하루 종일 일해 달라는 훨씬 큰 부탁을 했으므로 이 기법에 맞는다.
오답 풀이
(A) 큰 부탁을 먼저 해서 거절당한 뒤 작은 부탁을 하는 기법이므로 부탁의 순서가 반대다.
(C) 한 가지 좋은 인상 때문에 다른 점까지 좋게 보는 것인데 단체의 인상은 나오지 않는다.
(D) 근거를 꼼꼼히 따져 보고 설득되는 길인데 단체가 근거를 들었다는 내용이 없다.
[어휘] Foot-in-the-door technique 문간에 발 들여놓기 기법, persuasion 설득', 74, '{"translation": "재활용 단체가 로사에게 창문에 작은 스티커를 붙여 달라고 부탁하고 로사는 그러겠다고 한다. 2주 뒤 같은 단체가 하루 종일 수거장에서 일해 달라고 부탁한다. 로사는 이 부탁도 받아들인다.\\n다음 중 단체가 사용한 설득 기법은 무엇인가?\\n(A) 면전에서 문 닫기 기법\\n(B) 문간에 발 들여놓기 기법\\n(C) 후광 효과\\n(D) 설득의 중심 경로", "vocab": [["Foot-in-the-door technique", "문간에 발 들여놓기 기법"], ["persuasion", "설득"]], "solution": "문간에 발 들여놓기 기법은 들어주기 쉬운 작은 부탁을 먼저 해서 승낙을 받은 뒤 더 큰 부탁을 하는 방법이다. 작은 부탁을 들어준 사람은 다음 부탁도 들어줄 가능성이 커진다. 단체는 먼저 작은 스티커를 붙여 달라고 했고 로사는 그러겠다고 했다. 2주 뒤에는 하루 종일 일해 달라는 훨씬 큰 부탁을 했으므로 이 기법에 맞는다.", "strategy": "1. 두 부탁 가운데 어느 쪽이 먼저이고 어느 쪽이 큰지 적는다.\\n2. 첫 부탁을 들어주었는지 거절했는지 확인한다."}'),
(@ap, 'MC', 'AP_PSYCH_MC', 'Ravi studies 20 islands for a geography class. On Monday''s test, he writes all the island names that he can remember on a blank sheet of paper. On Tuesday''s test, he looks at a list of 40 names and circles the ones that he studied. Which of the following retrieval processes did Ravi use on Tuesday''s test?', NULL, 'NONE', '["Recognition", "Recall", "Relearning", "Encoding"]', 'A', 1, '정답 (A) Recognition
근거: circles the ones that he studied
풀이: 재인은 눈앞에 주어진 것들 가운데 전에 배운 것을 알아보는 과정이다. 선택형 시험을 풀 때 쓰는 기억과 같다. 화요일 시험에서 라비는 이름 마흔 개가 적힌 목록을 보고 자기가 공부한 이름에 동그라미를 쳤다. 이름을 스스로 떠올리지 않고 목록에서 알아보았으므로 재인이다.
오답 풀이
(B) 보기나 단서 없이 스스로 떠올리는 과정으로 빈 종이에 이름을 쓴 월요일 시험과 맞는다.
(C) 예전에 배운 것을 다시 배우는 과정인데 화요일에는 새로 공부하지 않고 시험만 보았다.
(D) 정보를 기억에 넣는 과정이므로 이미 기억한 이름을 꺼내는 시험과 단계가 다르다.
[어휘] Recognition 재인, Recall 회상', 75, '{"translation": "라비가 지리 수업에서 섬 스무 개를 공부한다. 월요일 시험에서는 빈 종이에 기억나는 섬 이름을 모두 쓴다. 화요일 시험에서는 이름 마흔 개가 적힌 목록을 보고 자기가 공부한 이름에 동그라미를 친다.\\n다음 중 라비가 화요일 시험에서 사용한 인출 과정은 무엇인가?\\n(A) 재인\\n(B) 회상\\n(C) 재학습\\n(D) 부호화", "vocab": [["Recognition", "재인"], ["Recall", "회상"]], "solution": "재인은 눈앞에 주어진 것들 가운데 전에 배운 것을 알아보는 과정이다. 선택형 시험을 풀 때 쓰는 기억과 같다. 화요일 시험에서 라비는 이름 마흔 개가 적힌 목록을 보고 자기가 공부한 이름에 동그라미를 쳤다. 이름을 스스로 떠올리지 않고 목록에서 알아보았으므로 재인이다.", "strategy": "1. 문제가 어느 날의 시험을 묻는지 표시한다.\\n2. 답이 될 이름이 눈앞에 주어졌는지, 스스로 떠올려야 했는지 확인한다."}'),
(@ap, 'ESSAY', 'AP_PSYCH_FRQ', '(a) Identify the research method used in the study.

(b) State the operational definition of intrinsic motivation in the study.

(c) Describe what the difference in the mean number of minutes indicates for the Choice group as compared to the Assigned group, and state what it means that this difference was statistically significant.

(d) Identify one ethical guideline described in the study. Describe one way the researchers in the study applied this ethical guideline.

(e) Explain the extent to which the research findings may or may not be generalizable using specific and relevant evidence from the study.

(f) Explain how at least one of the research findings supports or refutes the researchers'' hypothesis that having choices increases intrinsic motivation.', 'Note: The studies in this question were written for practice and are not published research.
Read the source and answer all six parts of the question, (a) through (f). Label each part, write in complete sentences, and use appropriate psychological terminology.
Introduction
People sometimes continue an activity because they enjoy it, even when no one rewards them for doing so. In this study, researchers examined whether giving people choices about a task affects their intrinsic motivation. The researchers hypothesized that having choices increases intrinsic motivation.
Participants
The researchers posted notices in four public libraries in one city. Eighty-four adults agreed to participate. People who had completed more than five tile puzzles in the past year were not accepted into the study. The demographics of the participants are listed in the table.
|Demographic|Number of participants|Percentage of participants|
|Women|57|67.9|
|Men|27|32.1|
|Ages 18 to 29|12|14.3|
|Ages 30 to 49|21|25.0|
|Ages 50 and older|51|60.7|
Method
Before the study began, each participant read a description of the procedures, had the opportunity to ask questions, and signed a form agreeing to take part and to be recorded on video. The form stated that participants could leave at any time and still keep a $10 gift card.
A computer program randomly assigned 42 participants to the Choice group and 42 participants to the Assigned group. Each participant worked alone in a quiet room for 20 minutes on puzzles made of colored tiles. Participants in the Choice group selected three puzzles from a set of six and decided the order in which to work on them. Each participant in the Assigned group was given the same three puzzles, in the same order, that one participant in the Choice group had selected.
After 20 minutes, the researcher said that she needed to prepare a questionnaire and left the room for 8 minutes. Several magazines and additional tile puzzles were on the table, and the participant was told to do anything he or she liked. A camera recorded this free period. Two research assistants who did not know which group each participant was in watched the recordings and measured the number of minutes that the participant spent working on the puzzles during the 8-minute free period. The researchers used this number as the measure of intrinsic motivation.
At the end of the session, the researcher explained that the free period had been part of the study and why participants had not been told about it earlier. The recordings were stored under code numbers rather than names.
Results and Discussion
The graph shows the mean number of minutes that each group spent on the puzzles during the free period. The mean was 5.4 minutes (standard deviation = 1.6) for the Choice group and 3.8 minutes (standard deviation = 1.9) for the Assigned group. This difference was statistically significant. The number of puzzles completed during the first 20 minutes did not differ significantly between the groups. The researchers noted that they observed each participant only once and that some participants in the Assigned group spent more time on the puzzles than some participants in the Choice group.

[[img:/testprep/img/ap_psych01_frq1.svg]]', 'NONE', NULL, NULL, 0, '이 문항은 연구 하나를 읽고 여섯 가지를 답하는 자료 분석 문항이다. 모두 7점이고 권장 시간은 25분이다. 처음 10분은 자료를 읽으며 가설, 참가자의 특징, 집단을 나눈 방법, 잰 값, 윤리 절차에 표시한다. 나머지 15분에 (a)부터 차례로 완전한 문장으로 쓴다.
(a)는 연구 방법의 이름을 쓴다. 연구자가 조건을 다르게 주고 참가자를 무작위로 배정했는지 보면 실험인지 상관 연구인지 가릴 수 있다. 무작위 배정은 연구 방법의 이름이 아니라 절차이므로 그것만 쓰면 점수를 받지 못한다.
(b)는 연구자가 무엇을 어떤 단위로 쟀는지 쓴다. 내재적 동기의 뜻을 풀어 쓰면 점수를 받지 못한다. 묻는 것은 이 연구에서 잰 방법이기 때문이다.
(c)는 두 가지를 함께 쓴다. 하나는 어느 집단의 값이 더 큰지이고, 다른 하나는 그 차이가 우연만으로 생겼을 가능성이 낮다는 점이다. 두 평균만 옮겨 적으면 점수를 받지 못한다.
(d)는 윤리 지침의 이름과 연구자가 실제로 한 일을 모두 써야 1점이다. 자료에 나온 지침만 쓴다.
(e)는 참가자의 나이, 성별, 모집 장소를 근거로 들고 어떤 사람들에게 일반화하기 어려운지(또는 할 수 있는지) 쓴다. 이 채점 기준에서는 참가자 수를 근거로 쓰면 점수를 받지 못한다.
(f)는 2점이다. 결과를 바르게 쓰는 데서 멈추지 말고, 자유 시간에 스스로 퍼즐을 맞춘 것이 왜 내재적 동기를 보여 주는지까지 설명해 가설과 잇는다.

채점 기준
(a) [1점] Accurately identifies the research method as an experiment. "Correlational study," "questionnaire," or "random assignment" alone does not earn the point. — 연구 방법을 실험이라고 바르게 밝힌다. 상관 연구나 설문지라고 쓰거나 무작위 배정이라고만 쓰면 받지 못한다.
(b) [1점] States that intrinsic motivation was the number of minutes spent working on the puzzles during the free period. "How much the participants enjoyed the puzzles" does not earn the point because it is not measurable. — 내재적 동기를 자유 시간에 퍼즐을 맞춘 시간(분)으로 쟀다고 쓴다. 퍼즐을 얼마나 즐겼는지라고만 쓰면 잴 수 있는 정의가 아니므로 받지 못한다.
(c) [1점] States that the Choice group spent more time on the puzzles than the Assigned group AND that the difference is unlikely to be due to chance (or that having choices had an effect). Restating the two means or only defining statistical significance does not earn the point. — 선택 집단이 지정 집단보다 퍼즐을 더 오래 맞추었다는 것과 그 차이가 우연 때문일 가능성이 낮다는 것(또는 선택권이 영향을 주었다는 것)을 모두 쓴다. 두 평균만 옮겨 적거나 통계적 유의성의 뜻만 쓰면 받지 못한다.
(d) [1점] Identifies an ethical guideline described in the study (informed consent, voluntary participation or the right to withdraw, confidentiality, or debriefing) AND describes how it was applied (participants read a description and signed a form; were told that they could leave at any time and keep the gift card; recordings were stored under code numbers; the free period was explained at the end). Naming a guideline without describing its application, or naming one that is not described in the study, does not earn the point. — 연구에 나온 윤리 지침(사전 동의, 자발적 참여 또는 그만둘 권리, 비밀 보장, 사후 설명) 가운데 하나를 밝히고 연구자가 실제로 한 일(설명을 읽고 서명하게 함, 언제든 그만두어도 상품권을 가질 수 있다고 알림, 영상을 부호 번호로 보관함, 끝에 자유 시간을 설명함)을 쓴다. 이름만 쓰거나 연구에 없는 지침을 쓰면 받지 못한다.
(e) [1점] Makes a claim about a population and supports it with participant information such as age, gender, or recruitment from libraries in one city. Evidence about sample size, reliability, or validity does not earn the point. — 어떤 모집단에 일반화할 수 있는지 또는 일반화하기 어려운지 쓰고 나이, 성별, 한 도시의 도서관에서 모집한 점 같은 참가자 정보를 근거로 든다. 참가자 수, 신뢰도, 타당도를 근거로 쓰면 받지 못한다.
(f) [1점] First point: Uses a result of the study to address the hypothesis, OR explains why choices increase intrinsic motivation. This point is earned even if the explanation is missing or the result is interpreted partly incorrectly. A response that earns the second point always earns this point. — 첫째 점수: 연구 결과를 들어 가설에 답하거나, 선택권이 내재적 동기를 높이는 까닭을 설명한다. 설명이 빠졌거나 결과를 일부 잘못 읽었어도 받는다. 둘째 점수를 받는 답은 이 점수도 항상 받는다.
(f) [1점] Second point: Accurately interprets a specific result, such as the longer mean time of the Choice group during the free period, AND explains how that result supports the hypothesis or limits the support for it. The number of puzzles completed in the first 20 minutes was not the measure of intrinsic motivation, so using it alone to refute the hypothesis does not earn this point. — 둘째 점수: 자유 시간에 선택 집단이 평균적으로 퍼즐을 더 오래 맞추었다는 것과 같은 구체적인 결과를 바르게 읽고, 그 결과가 가설을 어떻게 뒷받침하는지 또는 어디까지만 뒷받침하는지 설명한다. 처음 20분에 완성한 퍼즐의 수는 내재적 동기의 측정값이 아니므로 그것만으로 가설을 반박하면 받지 못한다.

만점 답안
(a) The researchers used an experiment.
(b) Intrinsic motivation was operationally defined as the number of minutes that a participant spent working on the puzzles during the 8-minute free period.
(c) On average, participants in the Choice group spent more time on the puzzles during the free period than participants in the Assigned group did. Because the difference was statistically significant, it is unlikely to be due to chance alone.
(d) The researchers followed the guideline of informed consent. Before the study began, participants read a description of the procedures and signed a form agreeing to take part. The form also stated that they could leave at any time.
(e) The findings may not be generalizable to all adults. About 61 percent of the participants were 50 or older, and all of them were recruited through libraries in one city, so younger adults and people who live elsewhere were not well represented.
(f) The findings support the hypothesis. The Choice group spent a mean of 5.4 minutes on the puzzles during the free period, whereas the Assigned group spent a mean of only 3.8 minutes. No one required or rewarded the participants for working on the puzzles at that time, so the additional time suggests that they were working on the puzzles for their own enjoyment. Because the groups differed in whether they had choices, this result indicates that having choices increased intrinsic motivation.

답안 해설
1. (a) 연구 방법을 실험이라고 바르게 밝혀 1점을 받는다.
2. (b) 8분의 자유 시간 동안 퍼즐을 맞춘 시간을 분으로 쟀다고 썼다. 무엇을 어떤 단위로 쟀는지 드러나므로 1점을 받는다.
3. (c) 선택 집단의 시간이 더 길었다는 점과 그 차이가 우연만으로 생겼을 가능성이 낮다는 점을 모두 써서 1점을 받는다.
4. (d) 사전 동의라는 지침의 이름을 밝히고, 참가자가 설명을 읽고 서류에 서명했다는 연구자의 조치를 함께 써서 1점을 받는다.
5. (e) 모든 성인에게 일반화하기 어렵다고 밝히고, 50세 이상이 약 61퍼센트라는 점과 한 도시의 도서관에서만 모집했다는 점을 근거로 들어 1점을 받는다.
6. (f) 자유 시간의 두 집단 평균을 바르게 비교해 결과를 제시했으므로 첫 1점을 받는다.
7. (f) 아무도 시키거나 보상하지 않은 시간에 퍼즐을 더 오래 맞춘 것이 내재적 동기를 보여 준다고 설명하고 가설과 이었으므로 둘째 1점을 받는다.

해석
참고: 이 문항의 연구는 연습용으로 쓴 것이며 발표된 연구가 아니다.
자료를 읽고 (a)부터 (f)까지 여섯 소문항에 모두 답하시오. 답마다 소문항 기호를 적고, 완전한 문장으로 쓰며, 알맞은 심리학 용어를 사용하시오.
서론
사람들은 아무 보상이 없어도 즐겁기 때문에 어떤 활동을 계속하기도 한다. 이 연구에서 연구자들은 과제를 스스로 고를 수 있게 하면 내재적 동기가 달라지는지 살펴보았다. 연구자들은 선택권이 있으면 내재적 동기가 높아진다는 가설을 세웠다.
참가자
연구자들은 한 도시의 공공 도서관 네 곳에 안내문을 붙였다. 성인 84명이 참여하기로 했다. 지난 1년 동안 타일 퍼즐을 여섯 개 이상 맞춘 사람은 받지 않았다. 참가자의 인구 통계 정보는 표와 같다.
|구분|참가자 수|참가자 비율(%)|
|여성|57|67.9|
|남성|27|32.1|
|18~29세|12|14.3|
|30~49세|21|25.0|
|50세 이상|51|60.7|
방법
연구를 시작하기 전에 참가자는 절차를 설명한 글을 읽고, 질문할 기회를 가졌으며, 참여와 영상 녹화에 동의하는 서류에 서명했다. 서류에는 언제든지 그만둘 수 있고 그만두어도 10달러 상품권을 그대로 가질 수 있다고 적혀 있었다.
컴퓨터 프로그램이 42명을 선택 집단에, 42명을 지정 집단에 무작위로 배정했다. 참가자는 조용한 방에서 혼자 20분 동안 색 타일로 만드는 퍼즐을 맞추었다. 선택 집단은 여섯 개 가운데 세 개를 고르고 맞출 순서도 정했다. 지정 집단의 참가자는 각자 선택 집단의 어느 한 사람이 고른 것과 똑같은 퍼즐 세 개를 똑같은 순서로 받았다.
20분 뒤 연구자는 설문지를 준비해야 한다고 말하고 8분 동안 방을 비웠다. 탁자에는 잡지 몇 권과 다른 타일 퍼즐이 있었고, 참가자는 하고 싶은 것을 무엇이든 해도 된다는 말을 들었다. 이 자유 시간은 카메라로 녹화되었다. 참가자가 어느 집단인지 모르는 연구 보조원 두 명이 영상을 보고, 참가자가 8분의 자유 시간 동안 퍼즐을 맞춘 시간을 분 단위로 쟀다. 연구자들은 이 수를 내재적 동기의 측정값으로 썼다.
모든 순서가 끝날 때 연구자는 자유 시간도 연구의 일부였다는 것과 이를 미리 말하지 않은 까닭을 설명했다. 영상은 이름 대신 부호 번호로 보관했다.
결과와 논의
그래프는 자유 시간에 각 집단이 퍼즐을 맞춘 시간의 평균(분)을 보여 준다. (가로축: 집단, 세로축: 퍼즐을 맞춘 평균 시간) 평균은 선택 집단이 5.4분(표준편차 1.6), 지정 집단이 3.8분(표준편차 1.9)이었다. 이 차이는 통계적으로 유의했다. 처음 20분 동안 완성한 퍼즐의 수는 두 집단 사이에 유의한 차이가 없었다. 연구자들은 참가자를 한 번만 관찰했다는 점과, 지정 집단의 일부 참가자가 선택 집단의 일부 참가자보다 퍼즐을 더 오래 맞추었다는 점을 적었다.
(a) 이 연구에 쓰인 연구 방법을 밝히시오.
(b) 이 연구에서 내재적 동기의 조작적 정의를 쓰시오.
(c) 평균 시간(분)의 차이가 지정 집단과 비교해 선택 집단에 대해 무엇을 뜻하는지 설명하고, 이 차이가 통계적으로 유의하다는 것이 무엇을 뜻하는지 쓰시오.
(d) 연구에 나온 윤리 지침 하나를 밝히시오. 연구자들이 이 지침을 적용한 방법 하나를 설명하시오.
(e) 연구에 나온 구체적이고 관련 있는 근거를 써서, 연구 결과를 어느 정도까지 일반화할 수 있는지 또는 일반화하기 어려운지 설명하시오.
(f) 연구 결과 가운데 적어도 하나가 선택권이 있으면 내재적 동기가 높아진다는 연구자들의 가설을 어떻게 뒷받침하거나 반박하는지 설명하시오.', 76, NULL),
(@ap, 'ESSAY', 'AP_PSYCH_FRQ', '(a) Propose a specific and defensible claim based in psychological science that responds to the question.

(b) Support your claim with evidence and reasoning.
(i) Support your claim with at least one specific and relevant piece of evidence from one source.
(ii) Explain how the evidence from Part (b)(i) supports your claim by applying a psychological perspective, theory, concept, or research finding from AP Psychology.

(c) Support your claim with additional evidence and reasoning.
(i) Support your claim with another specific and relevant piece of evidence from a source that you did not use in Part (b)(i).
(ii) Explain how the evidence from Part (c)(i) supports your claim by applying a psychological perspective, theory, concept, or research finding that is different from the one that you applied in Part (b)(ii).', 'Note: The studies in this question were written for practice and are not published research.
Read the three sources and answer all three parts of the question, (a) through (c). In Part (b) and Part (c), you must name the source of your evidence, either in parentheses, as in "(Source 1)," or within a sentence, as in "According to Source 1." Write in complete sentences, and use appropriate psychological terminology.
Using the sources provided, develop and justify an argument about the most effective way to teach people a new sequence of actions.
Source 1
Introduction
In this study, researchers examined whether watching another person perform a sequence of actions helps beginners learn it.
Participants
Eighty volunteers between the ages of 16 and 18 were recruited from a regional youth theater program. None of them had operated stage lights before.
Method
Researchers randomly assigned the participants to one of two groups. The Demonstration group watched a video in which a technician performed 12 lighting sequences and explained each step. The Still Image group heard the same recorded explanation while looking at a photograph of the control panel. All participants received the same printed guide to the names of the controls, and no one touched the panel during the lesson. After a 10-minute break, each participant worked alone at the panel. An evaluator who did not know the participant''s group counted the number of sequences performed in the correct order.
Results and Discussion
The results are shown in the table. The difference between the groups was statistically significant.
|Group|Mean sequences performed correctly|Standard deviation|
|Demonstration|9.1|1.8|
|Still Image|6.2|2.1|
The difference was largest for the sequences that required both hands. On a separate test about the names of the controls, the groups did not differ significantly. The researchers noted that the video showed only one technician and that all testing took place on the same day.
Source 2
Introduction
In this study, researchers compared two ways of using training time after beginners have seen a demonstration.
Participants
Seventy-two first-year students in a mechanical training program participated in the study. Their mean age was 19.4 years, and 58 of them were men.
Method
All participants watched the same silent demonstration of how to assemble a small display model from 20 parts. Researchers then randomly assigned them to one of two groups for eight minutes. The Watch Again group watched the demonstration two more times. The Rebuild group built the model from memory without seeing the demonstration, compared it with a photograph of the finished model, and corrected any mistakes. One week later, an instructor who did not know the participants'' groups asked each participant to build the model without help and counted the number of parts placed correctly.
Results and Discussion
One week after training, the Rebuild group placed a mean of 16.0 parts correctly (standard deviation = 2.5), and the Watch Again group placed a mean of 11.2 parts correctly (standard deviation = 3.0). The difference was statistically significant. The researchers noted that the Rebuild group both practiced from memory and corrected mistakes, so the study could not show how much each activity contributed to the difference.
Source 3
Introduction
In this study, researchers investigated how to teach a revised procedure to people who already know an earlier version of it.
Participants
Sixty volunteers at community radio stations participated in the study. All of them had saved recordings with the original procedure for at least two years.
Method
The revised procedure changed only the last three steps of the original procedure. Researchers randomly assigned the volunteers to one of two lessons of equal length. The Full Demonstration group watched a video of the entire revised procedure. The Changes Only group viewed still images of the three new steps with short captions. The next day, each volunteer saved 10 recordings without looking at the lesson. A supervisor checked how many recordings had been saved with all three new steps performed correctly.
Results and Discussion
The Changes Only group saved a mean of 8.1 recordings correctly (standard deviation = 1.4), and the Full Demonstration group saved a mean of 6.3 recordings correctly (standard deviation = 1.9). The difference was statistically significant. Several volunteers in the Full Demonstration group reported that they stopped paying close attention during the familiar steps at the beginning of the video. The researchers noted that the two lessons differed both in the use of video and in the number of steps shown.', 'NONE', NULL, NULL, 0, '이 문항은 자료 세 편을 읽고 자기 주장을 세워 뒷받침하는 문항이다. 모두 7점이고 권장 시간은 45분이다. 처음 15분은 자료를 읽으며 누구를 가르쳤는지, 두 집단에서 무엇이 달랐는지, 언제 무엇을 쟀는지 자료마다 한 줄로 적는다. 다음 5분은 주장을 정하고, 나머지 시간에 (b)와 (c)를 쓴다.
(a)는 어떤 방법이 효과적인지 구체적으로 쓴다. 자료 1과 2는 초보자를, 자료 3은 이전 절차를 이미 아는 사람을 가르쳤고 효과적인 방법도 달랐다. 누구에게 해당하는 주장인지 밝히면 자료끼리 부딪히지 않아 뒷받침하기 쉽다.
(b)(i)과 (c)(i)은 서로 다른 자료에서 결과를 하나씩 쓰고 자료 번호를 꼭 적는다. 번호가 없거나 틀리면 점수를 받지 못한다. 어느 집단이 더 잘했는지 방향을 바르게 써야 한다.
(b)(ii)와 (c)(ii)는 각각 2점이다. 먼저 근거가 주장과 어떻게 이어지는지 쓰고, 다음으로 심리학 개념 하나를 적용한다. 개념의 뜻만 적으면 부족하고, 그 개념에 따라 자료 속 사람에게 어떤 일이 일어났는지 설명해야 한다. (b)(ii)와 (c)(ii)에 같은 개념을 쓰면 (c)(ii)에서 1점까지만 받는다. 자료 1에는 사회 학습 이론, 자료 2에는 시험 효과, 자료 3에는 선택적 주의를 적용할 수 있다. 평균, 표준편차, 무작위 배정, 통계적 유의성은 적용할 심리학 개념으로 인정되지 않는다.

채점 기준
(a) [1점] Proposes a specific claim about how to teach a new sequence of actions, such as demonstrating the actions and then having beginners practice from memory, or showing experienced learners only the steps that changed. "Teaching is important" or a restatement of the question does not earn the point. — 새로운 동작 순서를 가르치는 방법에 관한 구체적인 주장을 쓴다. 예: 초보자에게는 시범을 보인 뒤 기억으로 연습하게 한다, 이미 아는 사람에게는 바뀐 단계만 보여 준다. 가르치는 일이 중요하다고만 쓰거나 물음을 되풀이하면 받지 못한다.
(b)(i) [1점] Provides specific, accurate, and relevant evidence from one source and cites the source correctly. The exact numbers are not required if the direction of the difference is correct. Evidence with no citation or the wrong citation does not earn the point. — 자료 한 편에서 주장과 관련 있는 구체적인 결과를 바르게 쓰고 자료 번호를 바르게 밝힌다. 차이의 방향이 맞으면 정확한 숫자를 쓰지 않아도 된다. 번호가 없거나 틀리면 받지 못한다.
(b)(ii) [1점] First point: Correctly interprets the evidence and explains how it supports the claim. A psychological concept is not required for this point. Repeating the result without connecting it to the claim does not earn the point. — 첫째 점수: 근거를 바르게 읽고 그것이 주장을 어떻게 뒷받침하는지 설명한다. 이 점수에는 심리학 개념이 없어도 된다. 결과만 되풀이하고 주장과 잇지 않으면 받지 못한다.
(b)(ii) [1점] Second point: Correctly applies a psychological concept to explain how the evidence supports the claim. Acceptable concepts include social learning theory (observational learning), the testing effect (retrieval practice), selective attention, procedural memory, working memory, schemas, and proactive interference. A definition alone does not earn the point, and "mean," "random assignment," and "statistical significance" are not accepted. — 둘째 점수: 심리학 개념을 바르게 적용해 근거가 주장을 뒷받침하는 까닭을 설명한다. 사회 학습 이론, 시험 효과, 선택적 주의, 절차 기억, 작업 기억, 도식, 순행 간섭 등을 받아 준다. 개념의 뜻만 쓰면 받지 못하고, 평균, 무작위 배정, 통계적 유의성은 개념으로 받아 주지 않는다.
(c)(i) [1점] Provides specific, accurate, and relevant evidence from a source that was not used in Part (b)(i) and cites it correctly. Evidence from the same source as in Part (b)(i) does not earn the point. — (b)(i)에서 쓰지 않은 자료에서 주장과 관련 있는 구체적인 결과를 바르게 쓰고 자료 번호를 바르게 밝힌다. (b)(i)과 같은 자료의 근거를 쓰면 받지 못한다.
(c)(ii) [1점] First point: Correctly interprets the evidence from Part (c)(i) and explains how it supports the claim. This point is earned even if no psychological concept is applied or if the concept is the same as the one in Part (b)(ii). Repeating the result without connecting it to the claim does not earn the point. — 첫째 점수: (c)(i)의 근거를 바르게 읽고 그것이 주장을 어떻게 뒷받침하는지 설명한다. 심리학 개념을 쓰지 않았거나 (b)(ii)와 같은 개념을 썼어도 받는다. 결과만 되풀이하고 주장과 잇지 않으면 받지 못한다.
(c)(ii) [1점] Second point: Correctly applies a psychological concept that is different from the one in Part (b)(ii), such as the testing effect for Source 2 or selective attention for Source 3, to explain how the evidence supports the claim. Naming the concept without applying it does not earn the point. — 둘째 점수: (b)(ii)와 다른 심리학 개념을 바르게 적용해 근거가 주장을 뒷받침하는 까닭을 설명한다. 예: 자료 2에 시험 효과, 자료 3에 선택적 주의를 적용한다. 적용하지 않고 개념의 이름만 쓰면 받지 못한다.

만점 답안
(a) To teach beginners a new sequence of actions, instructors should first demonstrate the actions and then have the learners practice the sequence from memory instead of watching the demonstration again.
(b)
(i) According to Source 1, beginners who watched a technician perform the lighting sequences performed more sequences correctly (mean of 9.1 out of 12) than beginners who heard the same explanation while looking at a photograph (mean of 6.2).
(ii) This evidence supports my claim because it shows that beginners benefit from seeing the actions performed. According to social learning theory, people can learn by observing a model. The participants in the Demonstration group saw how the technician moved both hands and in what order, so they could copy those actions when they worked at the panel. The other group heard the same words but had no model to copy.
(c)
(i) In Source 2, students who rebuilt the model from memory after a demonstration placed more parts correctly one week later (mean of 16.0) than students who watched the demonstration two more times (mean of 11.2).
(ii) This evidence supports my claim because it shows that practicing from memory is a better use of time after the demonstration than watching again. The testing effect is the finding that retrieving information from memory strengthens it more than reviewing the information does. The Rebuild group had to retrieve the position of each part, which made the steps easier to remember a week later. The students also corrected mistakes, so part of the benefit may have come from the corrections.

답안 해설
1. (a) 초보자라는 대상을 정하고, 시범을 보인 뒤 기억으로 연습하게 한다는 구체적인 방법을 주장해 1점을 받는다.
2. (b)(i) 자료 1을 밝히고 시범 집단이 정지 사진 집단보다 더 많은 조작을 바르게 해냈다고 써서 1점을 받는다.
3. (b)(ii) 이 결과가 초보자는 동작을 직접 보는 것이 도움이 된다는 뜻이라고 설명해 근거와 주장을 이었으므로 첫 1점을 받는다.
4. (b)(ii) 사회 학습 이론을 적용했다. 시범 집단은 기술자라는 본보기를 보고 따라 할 수 있었지만 다른 집단에는 본보기가 없었다고 설명해 둘째 1점을 받는다.
5. (c)(i) 자료 1과 다른 자료 2를 밝히고 일주일 뒤 다시 만들기 집단이 더 잘했다는 결과를 바르게 써서 1점을 받는다.
6. (c)(ii) 시범을 다시 보는 것보다 기억으로 연습하는 편이 낫다고 설명해 주장의 뒷부분과 이었으므로 첫 1점을 받는다.
7. (c)(ii) (b)(ii)와 다른 개념인 시험 효과를 적용했다. 부품의 위치를 기억에서 꺼내는 연습이 일주일 뒤의 기억을 도왔다고 설명해 둘째 1점을 받는다.

해석
참고: 이 문항의 연구는 연습용으로 쓴 것이며 발표된 연구가 아니다.
자료 세 편을 읽고 (a)부터 (c)까지 모두 답하시오. (b)와 (c)에서는 근거가 나온 자료를 “(Source 1)”처럼 괄호로 적거나 “According to Source 1”처럼 문장 안에 적어 반드시 밝혀야 한다. 완전한 문장으로 쓰고 알맞은 심리학 용어를 사용하시오.
주어진 자료를 사용해, 사람들에게 새로운 동작 순서를 가르치는 가장 효과적인 방법에 관한 주장을 세우고 근거를 들어 뒷받침하시오.
자료 1
서론
이 연구에서 연구자들은 다른 사람이 동작 순서를 해 보이는 것을 보면 초보자가 배우는 데 도움이 되는지 살펴보았다.
참가자
지역 청소년 연극 프로그램에서 16~18세 자원자 80명을 모았다. 무대 조명을 다루어 본 사람은 없었다.
방법
연구자들은 참가자를 두 집단에 무작위로 배정했다. 시범 집단은 기술자가 조명 조작 순서 12가지를 해 보이며 단계마다 설명하는 영상을 보았다. 정지 사진 집단은 조작판 사진을 보면서 같은 설명 녹음을 들었다. 모든 참가자가 조작 장치의 이름이 적힌 같은 안내지를 받았고, 수업 중에는 아무도 조작판을 만지지 않았다. 10분을 쉰 뒤 참가자가 한 명씩 조작판을 다루었다. 참가자의 집단을 모르는 평가자가 바른 순서로 해낸 조작의 수를 세었다.
결과와 논의
결과는 표와 같다. 두 집단의 차이는 통계적으로 유의했다.
|집단|바르게 해낸 조작의 평균 수|표준편차|
|시범|9.1|1.8|
|정지 사진|6.2|2.1|
차이는 두 손을 모두 써야 하는 조작에서 가장 컸다. 조작 장치의 이름을 묻는 다른 시험에서는 두 집단 사이에 유의한 차이가 없었다. 연구자들은 영상에 기술자가 한 명만 나왔고 모든 검사를 같은 날에 했다는 점을 적었다.
자료 2
서론
이 연구에서 연구자들은 초보자가 시범을 본 뒤 남은 훈련 시간을 쓰는 두 가지 방법을 비교했다.
참가자
기계 훈련 과정의 1학년 학생 72명이 참여했다. 평균 나이는 19.4세였고 58명이 남성이었다.
방법
모든 참가자가 부품 20개로 작은 전시 모형을 조립하는 소리 없는 시범을 똑같이 보았다. 그런 다음 연구자들은 참가자를 두 집단에 무작위로 배정해 8분 동안 서로 다른 활동을 하게 했다. 다시 보기 집단은 시범을 두 번 더 보았다. 다시 만들기 집단은 시범을 보지 않고 기억으로 모형을 만든 뒤, 완성된 모형의 사진과 비교해 틀린 곳을 고쳤다. 일주일 뒤 참가자의 집단을 모르는 강사가 도움 없이 모형을 만들게 하고, 바르게 놓은 부품의 수를 세었다.
결과와 논의
훈련 일주일 뒤 다시 만들기 집단은 평균 16.0개(표준편차 2.5), 다시 보기 집단은 평균 11.2개(표준편차 3.0)의 부품을 바르게 놓았다. 이 차이는 통계적으로 유의했다. 연구자들은 다시 만들기 집단이 기억으로 연습하는 일과 틀린 곳을 고치는 일을 모두 했으므로, 각각이 차이에 얼마나 영향을 주었는지는 이 연구로 알 수 없다고 적었다.
자료 3
서론
이 연구에서 연구자들은 이전 절차를 이미 아는 사람에게 바뀐 절차를 가르치는 방법을 조사했다.
참가자
지역 라디오 방송국의 자원봉사자 60명이 참여했다. 모두 2년 이상 원래 절차로 녹음 파일을 저장해 왔다.
방법
바뀐 절차는 원래 절차의 마지막 세 단계만 달랐다. 연구자들은 자원봉사자를 길이가 같은 두 수업에 무작위로 배정했다. 전체 시범 집단은 바뀐 절차 전체를 담은 영상을 보았다. 바뀐 점 집단은 새로운 세 단계의 정지 사진과 짧은 설명을 보았다. 다음 날 자원봉사자는 수업 자료를 보지 않고 녹음 10건을 저장했다. 감독자는 새로운 세 단계를 모두 바르게 지켜 저장한 녹음이 몇 건인지 확인했다.
결과와 논의
바뀐 점 집단은 평균 8.1건(표준편차 1.4), 전체 시범 집단은 평균 6.3건(표준편차 1.9)을 바르게 저장했다. 이 차이는 통계적으로 유의했다. 전체 시범 집단의 자원봉사자 몇 명은 영상 앞부분의 익숙한 단계가 나올 때 주의를 기울이지 않게 되었다고 말했다. 연구자들은 두 수업이 영상을 썼는지와 보여 준 단계의 수가 모두 달랐다고 적었다.
(a) 물음에 답하는, 심리학에 바탕을 둔 구체적이고 근거로 뒷받침할 수 있는 주장을 제시하시오.
(b) 근거와 설명으로 주장을 뒷받침하시오.
(i) 자료 한 편에서 구체적이고 관련 있는 근거를 하나 이상 들어 주장을 뒷받침하시오.
(ii) (b)(i)의 근거가 주장을 어떻게 뒷받침하는지 AP 심리학에서 배운 심리학 관점, 이론, 개념, 연구 결과 가운데 하나를 적용해 설명하시오.
(c) 근거와 설명을 더해 주장을 뒷받침하시오.
(i) (b)(i)에서 쓴 것과 다른 자료에서 구체적이고 관련 있는 근거를 하나 더 들어 주장을 뒷받침하시오.
(ii) (c)(i)의 근거가 주장을 어떻게 뒷받침하는지 (b)(ii)에서 적용한 것과 다른 심리학 관점, 이론, 개념, 연구 결과를 적용해 설명하시오.', 77, NULL);
