-- AP 통계 실전 1회(객관식 42 + 서술형 4). 문항은 모두 새로 썼다. 만든 곳: ops/testprep-ap
INSERT INTO tp_exams (exam_code, kind, title, subtitle, description, difficulty, time_limit_sec, status, created_by)
VALUES ('TP-AP-STAT-01', 'AP', 'AP Statistics Practice 1', '42 multiple choice · 4 free response · 3 h', '2027년 AP 통계 시험처럼 객관식 42문항(90분)과 서술형 4문항(90분)을 봅니다. 그래프 계산기를 처음부터 끝까지 쓸 수 있습니다. 서술형 답은 화면에 쓰거나 종이에 써서 사진으로 냅니다. 제출하면 서술형을 항목별로 채점합니다.', NULL, 10800, 'PUBLISHED', NULL);
SET @ap = (SELECT exam_id FROM tp_exams WHERE exam_code = 'TP-AP-STAT-01');

INSERT INTO tp_questions (exam_id, section, task_type, prompt, body_text, audio_mode, choices_json, answer_key, auto_score, explanation, order_no, ko_help_json) VALUES
(@ap, 'MC', 'AP_STAT_MC', 'A food cooperative believes that more than half of its current members would choose a reusable crate for their next order. The cooperative will survey a random sample of its current members. Which of the following is a valid investigative question for the study?', NULL, 'NONE', '["What proportion of the orders delivered last month were packed in reusable crates?", "Is the proportion of all current members who would choose a reusable crate for their next order greater than \\\\(0.50\\\\)?", "Is the proportion of members who returned a crate last year who would choose a reusable crate for their next order greater than \\\\(0.50\\\\)?", "Is the proportion of all current members who would choose a reusable crate for their next order different from \\\\(0.50\\\\)?"]', 'B', 1, '정답 (B) Is the proportion of all current members who would choose a reusable crate for their next order greater than \\(0.50\\)?
근거: 모집단은 현재 조합원 전체이고, 비율이 절반보다 큰지를 묻는다.
풀이: 탐구 질문(investigative question)에는 무엇을 조사하는지(변수), 누구에 대해 알고 싶은지(모집단), 어떤 모수를 어느 방향으로 비교하는지가 드러나야 한다. 변수는 다음 주문에서 다회용 상자를 고를지이고, 모집단은 현재 조합원 전체다. 모수는 상자를 고를 사람의 비율이며, 조합의 생각은 이 비율이 \\(0.50\\)보다 크다는 것이다. 이 셋을 모두 갖춘 질문은 (B)뿐이다.
오답 풀이
(A) 비율을 묻기는 하지만 모집단이 지난달에 배달한 주문이다. 지난달 주문으로는 현재 조합원이 다음 주문에서 무엇을 고를지 알 수 없다.
(C) 비율과 방향은 맞지만 모집단이 지난해 상자를 반납한 조합원으로 좁아졌다. 알고 싶은 대상은 현재 조합원 전체다.
(D) \\(0.50\\)과 다른지를 물으면 절반보다 작은 경우까지 들어간다. 조합의 생각은 절반보다 크다는 한쪽 방향이다.
[어휘] investigative question 탐구 질문, proportion 비율, current members 현재 조합원, reusable 다시 쓸 수 있는', 1, '{"translation": "어느 식품 협동조합은 현재 조합원의 절반이 넘는 사람이 다음 주문에서 다회용 상자를 고를 것이라고 생각한다. 조합은 현재 조합원 중에서 무작위 표본을 뽑아 설문하려 한다. 다음 중 이 연구에 알맞은 탐구 질문은?\\n(A) 지난달 배달한 주문 중 다회용 상자에 담긴 비율은 얼마인가?\\n(B) 현재 조합원 전체 중 다음 주문에서 다회용 상자를 고를 사람의 비율이 \\\\(0.50\\\\)보다 큰가?\\n(C) 지난해 상자를 반납한 조합원 중 다음 주문에서 다회용 상자를 고를 사람의 비율이 \\\\(0.50\\\\)보다 큰가?\\n(D) 현재 조합원 전체 중 다음 주문에서 다회용 상자를 고를 사람의 비율이 \\\\(0.50\\\\)과 다른가?", "vocab": [["investigative question", "탐구 질문"], ["proportion", "비율"], ["current members", "현재 조합원"], ["reusable", "다시 쓸 수 있는"]], "solution": "탐구 질문(investigative question)에는 무엇을 조사하는지(변수), 누구에 대해 알고 싶은지(모집단), 어떤 모수를 어느 방향으로 비교하는지가 드러나야 한다. 변수는 다음 주문에서 다회용 상자를 고를지이고, 모집단은 현재 조합원 전체다. 모수는 상자를 고를 사람의 비율이며, 조합의 생각은 이 비율이 \\\\(0.50\\\\)보다 크다는 것이다. 이 셋을 모두 갖춘 질문은 (B)뿐이다.", "strategy": "1. 한 사람에게서 얻을 응답을 먼저 써 본다.\\n2. 그 응답을 누구에게까지 확대할지, 비교 기준의 어느 쪽을 묻는지 표시한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'Which of the following comparisons of the two distributions is supported by the boxplots?', 'The boxplots show the drying times of two batches of wood. Neither batch has outliers.

[[img:/testprep/img/ap_stat01_2.svg]]', 'NONE', '["The median is higher for Pine, and the ranges are equal.", "Both batches have the same median but different ranges.", "Cedar has a higher median and a larger range than Pine.", "Cedar has a higher median and the same range as Pine."]', 'D', 1, '정답 (D) Cedar has a higher median and the same range as Pine.
근거: 중앙값 \\(18,24\\), 범위 \\(24,24\\)
풀이: 상자그림(boxplot)에서 상자 안의 선이 중앙값이다. 이상점이 없으므로 수염의 양 끝이 최솟값과 최댓값이다. 중앙값은 소나무 \\(18\\)시간, 삼나무 \\(24\\)시간으로 삼나무가 더 높다. 범위는 소나무 \\(32-8=24\\)시간, 삼나무 \\(36-12=24\\)시간으로 같다. 따라서 삼나무의 중앙값이 더 높고 범위는 같다.
오답 풀이
(A) 범위가 같다는 말은 맞지만 두 상자그림의 이름을 바꿔 읽었다. 중앙값은 소나무 \\(18\\)시간, 삼나무 \\(24\\)시간이다.
(B) 상자의 오른쪽 끝이 둘 다 \\(28\\)인 것을 보고 중앙값이 같다고 읽은 경우다. 상자의 끝은 제3사분위수이고 중앙값은 상자 안의 선이다. 범위도 둘 다 \\(24\\)로 같다.
(C) 삼나무의 최댓값 \\(36\\)만 보고 범위가 더 크다고 생각한 경우다. 최솟값도 \\(8\\)에서 \\(12\\)로 커졌으므로 범위는 둘 다 \\(24\\)다.
[어휘] boxplots 상자그림, median 중앙값, range 범위', 2, '{"translation": "두 목재 묶음의 건조 시간을 시간 단위로 나타낸 상자그림이다. 두 묶음 모두 이상점이 없다. 소나무는 Pine, 삼나무는 Cedar로 표시했다.\\n두 상자그림이 뒷받침하는 비교는?\\n(A) 소나무 쪽 중앙값이 더 높고 범위는 같다.\\n(B) 두 묶음의 중앙값은 같고 범위는 다르다.\\n(C) 삼나무 쪽 중앙값과 범위가 모두 더 크다.\\n(D) 삼나무 쪽 중앙값이 더 높고 범위는 같다.", "vocab": [["boxplots", "상자그림"], ["median", "중앙값"], ["range", "범위"]], "solution": "상자그림(boxplot)에서 상자 안의 선이 중앙값이다. 이상점이 없으므로 수염의 양 끝이 최솟값과 최댓값이다. 중앙값은 소나무 \\\\(18\\\\)시간, 삼나무 \\\\(24\\\\)시간으로 삼나무가 더 높다. 범위는 소나무 \\\\(32-8=24\\\\)시간, 삼나무 \\\\(36-12=24\\\\)시간으로 같다. 따라서 삼나무의 중앙값이 더 높고 범위는 같다.", "strategy": "1. 두 상자 내부의 세로선을 같은 눈금에서 읽는다.\\n2. 이상점이 따로 있는지 본 뒤 각 자료의 최댓값과 최솟값의 차를 비교한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'By how many hours does the interquartile range for Pine exceed that for Cedar?', 'The boxplots show the drying times of two batches of wood. Neither batch has outliers.

[[img:/testprep/img/ap_stat01_3.svg]]', 'NONE', '["\\\\(0\\\\)", "\\\\(4\\\\)", "\\\\(6\\\\)", "\\\\(8\\\\)"]', 'D', 1, '정답 (D) \\(8\\)
근거: \\((28-12)-(28-20)\\)
풀이: 사분위범위(interquartile range)는 가운데 절반이 차지하는 폭으로 제3사분위수에서 제1사분위수를 뺀다. 소나무는 \\(28-12=16\\), 삼나무는 \\(28-20=8\\)이다. 소나무가 \\(16-8=8\\)시간 더 길다.
오답 풀이
(A) 수염 끝으로 구한 두 범위는 모두 \\(24\\)라 차가 \\(0\\)이지만 가운데 절반의 폭을 물었다.
(B) 두 최솟값의 차 \\(12-8=4\\)를 구했다. 수염 끝이 아니라 각 상자의 너비를 비교해야 한다.
(C) 두 중앙값의 차인 \\(24-18=6\\)을 구했다. 중앙값은 가운데 자료가 퍼진 폭을 나타내지 않는다.
[어휘] interquartile range 사분위범위, exceed 초과하다', 3, '{"translation": "두 목재 묶음의 건조 시간을 시간 단위로 나타낸 상자그림이다. 두 묶음 모두 이상점이 없다. 소나무는 Pine, 삼나무는 Cedar로 표시했다.\\n소나무의 사분위범위는 삼나무보다 몇 시간 더 긴가?\\n(A) \\\\(0\\\\)\\n(B) \\\\(4\\\\)\\n(C) \\\\(6\\\\)\\n(D) \\\\(8\\\\)", "vocab": [["interquartile range", "사분위범위"], ["exceed", "초과하다"]], "solution": "사분위범위(interquartile range)는 가운데 절반이 차지하는 폭으로 제3사분위수에서 제1사분위수를 뺀다. 소나무는 \\\\(28-12=16\\\\), 삼나무는 \\\\(28-20=8\\\\)이다. 소나무가 \\\\(16-8=8\\\\)시간 더 길다.", "strategy": "1. 상자 양 끝에 해당하는 수를 네 개 적는다.\\n2. 각 상자의 너비를 구한 후 질문에 적힌 순서대로 뺀다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'Each of eight independent radio bursts has probability \\(0.20\\) of being missed. What is the probability that at least two bursts are missed, to three decimal places?', NULL, 'NONE', '["\\\\(0.203\\\\)", "\\\\(0.294\\\\)", "\\\\(0.497\\\\)", "\\\\(0.797\\\\)"]', 'C', 1, '정답 (C) \\(0.497\\)
근거: \\(P(X\\ge 2)=1-P(X\\le 1)\\)
풀이: 놓친 횟수를 \\(X\\)라 하자. 시행이 \\(8\\)번이고 서로 독립이며 놓칠 확률이 매번 \\(0.2\\)이므로 \\(X\\)는 이항분포(binomial distribution)를 따른다. 두 번 이상 놓치는 사건의 여사건은 한 번도 놓치지 않거나 한 번만 놓치는 것이다. \\(P(X=0)=0.8^8\\approx 0.1678\\), \\(P(X=1)=8\\times 0.2\\times 0.8^7\\approx 0.3355\\)이므로 \\(P(X\\ge 2)=1-(0.1678+0.3355)\\approx 0.497\\)이다. 계산기로는 이항분포 누적확률에 \\(n=8\\), \\(p=0.2\\), \\(x=1\\)을 넣고 그 값을 \\(1\\)에서 뺀다.
오답 풀이
(A) \\(1-P(X\\le 2)=0.2031\\)은 세 번 이상 놓칠 확률이다. 두 번 놓치는 경우까지 빼 버렸다.
(B) \\(P(X=2)=0.2936\\)은 정확히 두 번 놓칠 확률이다. 세 번부터 여덟 번까지 놓치는 경우가 빠졌다.
(D) \\(P(X\\le 2)=0.7969\\)는 두 번 이하로 놓칠 확률이다. 「두 번 이상」을 「두 번 이하」로 읽은 경우다.
[어휘] independent 독립인, at least 적어도, ~ 이상, to three decimal places 소수 셋째 자리까지', 4, '{"translation": "서로 독립인 전파 신호 여덟 개를 각각 \\\\(0.20\\\\)의 확률로 놓친다. 두 개 이상 놓칠 확률을 소수 셋째 자리까지 구하면?\\n(A) \\\\(0.203\\\\)\\n(B) \\\\(0.294\\\\)\\n(C) \\\\(0.497\\\\)\\n(D) \\\\(0.797\\\\)", "vocab": [["independent", "독립인"], ["at least", "적어도, ~ 이상"], ["to three decimal places", "소수 셋째 자리까지"]], "solution": "놓친 횟수를 \\\\(X\\\\)라 하자. 시행이 \\\\(8\\\\)번이고 서로 독립이며 놓칠 확률이 매번 \\\\(0.2\\\\)이므로 \\\\(X\\\\)는 이항분포(binomial distribution)를 따른다. 두 번 이상 놓치는 사건의 여사건은 한 번도 놓치지 않거나 한 번만 놓치는 것이다. \\\\(P(X=0)=0.8^8\\\\approx 0.1678\\\\), \\\\(P(X=1)=8\\\\times 0.2\\\\times 0.8^7\\\\approx 0.3355\\\\)이므로 \\\\(P(X\\\\ge 2)=1-(0.1678+0.3355)\\\\approx 0.497\\\\)이다. 계산기로는 이항분포 누적확률에 \\\\(n=8\\\\), \\\\(p=0.2\\\\), \\\\(x=1\\\\)을 넣고 그 값을 \\\\(1\\\\)에서 뺀다.", "strategy": "1. 몇 번부터 포함하는지 수직선에 나타낸다.\\n2. 누적 확률을 쓸 때 제외할 마지막 정수를 확인한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'A nursery tests \\(H_0:p=0.70\\) against \\(H_a:p>0.70\\), where \\(p\\) is the proportion of its acorns that sprout. A valid test gives a p-value of \\(0.0264\\). Which of the following is a correct interpretation of the p-value?', NULL, 'NONE', '["Assuming \\\\(p=0.70\\\\), the probability of a sample proportion at least as high as observed", "The probability that the true proportion equals \\\\(0.70\\\\) after observing the sample", "The probability that exactly \\\\(2.64\\\\%\\\\) of the acorns in another sample will sprout", "Assuming \\\\(p=0.70\\\\), the probability of a sample proportion no larger than observed"]', 'A', 1, '정답 (A) Assuming \\(p=0.70\\), the probability of a sample proportion at least as high as observed
근거: 귀무가설 아래 오른쪽 꼬리
풀이: \\(p\\)값(p-value)은 귀무가설이 참일 때 관측한 결과와 같거나 대립가설 쪽으로 더 치우친 결과를 얻을 확률이다. 이 검정은 \\(p>0.70\\)을 살피므로 같은 크기의 표본을 뽑아 관측한 표본비율 이상이 될 확률이 \\(0.0264\\)이다.
오답 풀이
(B) 모비율을 고정해 두고 표본 결과의 확률을 구한다. 가설 자체에 확률을 배정한 값이 아니다.
(C) 검정의 꼬리 확률을 다음 표본에서 관측될 특정 발아 비율과 혼동했다.
(D) 작은 쪽 꼬리는 모비율이 기준보다 낮다는 대립가설에 쓰인다. 여기서는 큰 쪽을 살핀다.
[어휘] sample proportion 표본비율, observed 관측한, p-value p값(유의확률)', 5, '{"translation": "어느 묘목장이 자기 도토리 중 싹이 트는 비율을 \\\\(p\\\\)라 하고 \\\\(H_0:p=0.70\\\\), \\\\(H_a:p>0.70\\\\)을 검정한다. 조건을 갖춘 검정에서 \\\\(p\\\\)값이 \\\\(0.0264\\\\)로 나왔다. 이 값의 뜻은?\\n(A) \\\\(p=0.70\\\\)이라고 할 때, 관측한 값 이상의 표본비율을 얻을 확률\\n(B) 표본을 관측한 뒤 실제 비율이 \\\\(0.70\\\\)일 확률\\n(C) 다른 표본에서 도토리의 정확히 \\\\(2.64\\\\%\\\\)가 싹이 틀 확률\\n(D) \\\\(p=0.70\\\\)이라고 할 때, 관측한 값 이하의 표본비율을 얻을 확률", "vocab": [["sample proportion", "표본비율"], ["observed", "관측한"], ["p-value", "p값(유의확률)"]], "solution": "\\\\(p\\\\)값(p-value)은 귀무가설이 참일 때 관측한 결과와 같거나 대립가설 쪽으로 더 치우친 결과를 얻을 확률이다. 이 검정은 \\\\(p>0.70\\\\)을 살피므로 같은 크기의 표본을 뽑아 관측한 표본비율 이상이 될 확률이 \\\\(0.0264\\\\)이다.", "strategy": "1. 어느 값을 참으로 두고 분포를 만드는지 적는다.\\n2. 대립가설의 부등호를 보고 관측값에서 어느 쪽 면적을 포함할지 정한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'For each of 28 randomly selected skaters, a coach times one lap on each of two blade types in random order. Which of the following is the appropriate procedure to test whether the population mean difference in lap time is zero?', NULL, 'NONE', '["A two-sample \\\\(t\\\\)-test for the difference between two population means, treating the 56 times as independent", "A two-sample \\\\(z\\\\)-test for the difference between two population proportions", "A one-sample \\\\(t\\\\)-test for a population mean difference, using the 28 within-skater differences", "A one-sample \\\\(t\\\\)-test for a population mean, using all 56 times"]', 'C', 1, '정답 (C) A one-sample \\(t\\)-test for a population mean difference, using the 28 within-skater differences
근거: 한 선수의 두 기록이 짝을 이루므로 차 28개를 분석한다.
풀이: 같은 선수가 두 날을 모두 써서 기록이 두 개씩 짝을 이룬다. 이럴 때는 선수마다 두 기록의 차를 구해 차 \\(28\\)개를 한 표본으로 본다. 알고 싶은 것은 이 차의 모평균이 \\(0\\)인지이고 모표준편차를 모르므로, 차의 모평균에 대한 일표본 \\(t\\)검정을 쓴다. 짝을 이룬 자료를 다룬다고 해서 대응표본 \\(t\\)검정(paired t-test)이라고도 한다.
오답 풀이
(A) 기록 \\(56\\)개를 서로 독립인 두 표본으로 보았다. 한 선수의 두 기록은 그 선수의 실력에 함께 영향을 받으므로 독립이 아니다.
(B) 비율을 비교하는 검정이다. 한 바퀴 기록은 초로 잰 양적 변수이므로 성공한 비율이 나오지 않는다.
(D) 기록 \\(56\\)개의 평균을 \\(0\\)과 비교하면 기록 자체가 \\(0\\)초인지 묻는 셈이다. 두 날의 차이를 알아볼 수 없다.
[어휘] randomly selected 무작위로 뽑은, population mean difference 차의 모평균, within-skater differences 한 선수의 두 기록의 차', 6, '{"translation": "무작위로 뽑은 스케이트 선수 28명이 두 종류의 날로 한 바퀴씩, 순서를 무작위로 정해 달리고 코치가 기록을 잰다. 다음 중 한 바퀴 기록 차의 모평균이 0인지 검정하기에 알맞은 방법은?\\n(A) 기록 56개를 독립으로 보는, 두 모평균의 차에 대한 이표본 \\\\(t\\\\)검정\\n(B) 두 모비율의 차에 대한 이표본 \\\\(z\\\\)검정\\n(C) 선수마다 구한 차 28개를 쓰는, 차의 모평균에 대한 일표본 \\\\(t\\\\)검정\\n(D) 기록 56개를 모두 쓰는, 모평균에 대한 일표본 \\\\(t\\\\)검정", "vocab": [["randomly selected", "무작위로 뽑은"], ["population mean difference", "차의 모평균"], ["within-skater differences", "한 선수의 두 기록의 차"]], "solution": "같은 선수가 두 날을 모두 써서 기록이 두 개씩 짝을 이룬다. 이럴 때는 선수마다 두 기록의 차를 구해 차 \\\\(28\\\\)개를 한 표본으로 본다. 알고 싶은 것은 이 차의 모평균이 \\\\(0\\\\)인지이고 모표준편차를 모르므로, 차의 모평균에 대한 일표본 \\\\(t\\\\)검정을 쓴다. 짝을 이룬 자료를 다룬다고 해서 대응표본 \\\\(t\\\\)검정(paired t-test)이라고도 한다.", "strategy": "1. 같은 대상을 두 번 쟀는지, 서로 다른 대상을 쟀는지 확인한다.\\n2. 변수가 양적인지 범주형인지 보고 평균을 다룰지 비율을 다룰지 정한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'The scatterplot shows press temperature and the fraction of tiles that cracked for several kiln runs. Which of the following best describes the association between press temperature and the fraction of tiles that cracked?', '[[img:/testprep/img/ap_stat01_7.svg]]', 'NONE', '["There is a strong positive linear association over the entire range.", "There is a clear curved pattern with a low point near the middle.", "There is little association because the two ends have similar values.", "Higher temperatures consistently cause lower cracking rates."]', 'B', 1, '정답 (B) There is a clear curved pattern with a low point near the middle.
근거: 중간에서 감소가 증가로 바뀐다.
풀이: 산점도(scatterplot)는 한 번의 관측에서 얻은 두 값을 한 점으로 나타낸다. 온도가 \\(100\\)에서 \\(140\\)으로 올라가는 동안 갈라진 비율은 \\(0.50\\)에서 \\(0.05\\)로 줄고, \\(140\\)에서 \\(180\\)으로 올라가는 동안에는 \\(0.51\\)까지 다시 늘어난다. 줄다가 늘어나므로 직선 관계가 아니라 가운데가 가장 낮은 아래로 볼록한 곡선 모양이다.
오답 풀이
(A) 높은 온도 쪽만 보면 증가하지만 낮은 온도에서 중간까지는 오히려 비율이 줄어든다.
(C) 양 끝에서 값이 비슷해도 가운데가 낮게 모이는 규칙적인 관계가 남아 있다.
(D) 오른쪽에서는 균열이 늘며 산점도만으로 온도가 원인이라고 단정할 수도 없다.
[어휘] scatterplot 산점도, association 두 변수 사이의 관련성, curved pattern 곡선 형태', 7, '{"translation": "산점도는 가마를 여러 번 가동할 때의 압착 온도와 갈라진 타일의 비율을 나타낸다. 관계에 가장 알맞은 설명은?\\n(A) 전체 구간에 강한 양의 선형 관계가 있다.\\n(B) 중간 부근이 낮은 뚜렷한 곡선 형태다.\\n(C) 양 끝의 값이 비슷하므로 관계가 거의 없다.\\n(D) 온도를 높이면 언제나 균열률이 낮아진다.", "vocab": [["scatterplot", "산점도"], ["association", "두 변수 사이의 관련성"], ["curved pattern", "곡선 형태"]], "solution": "산점도(scatterplot)는 한 번의 관측에서 얻은 두 값을 한 점으로 나타낸다. 온도가 \\\\(100\\\\)에서 \\\\(140\\\\)으로 올라가는 동안 갈라진 비율은 \\\\(0.50\\\\)에서 \\\\(0.05\\\\)로 줄고, \\\\(140\\\\)에서 \\\\(180\\\\)으로 올라가는 동안에는 \\\\(0.51\\\\)까지 다시 늘어난다. 줄다가 늘어나므로 직선 관계가 아니라 가운데가 가장 낮은 아래로 볼록한 곡선 모양이다.", "strategy": "1. 가로축을 낮은 값부터 읽어 점들이 움직이는 방향을 살핀다.\\n2. 방향이 도중에 바뀌는지 확인하고 관찰만으로 원인을 단정하지 않는다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'Given that an order was collected at a locker, what is the probability that it was placed before noon?', 'One of the \\(120\\) orders shown is chosen at random. Each order had one collection method.
|Order time|Locker|Counter|
|Before noon|24|36|
|Noon or later|16|44|', 'NONE', '["\\\\(0.20\\\\)", "\\\\(0.40\\\\)", "\\\\(0.60\\\\)", "\\\\(0.80\\\\)"]', 'C', 1, '정답 (C) \\(0.60\\)
근거: 보관함 주문 \\(40\\)건이 분모다.
풀이: 조건부확률(conditional probability)은 조건에 해당하는 경우로 범위를 좁혀 계산한다. 보관함 주문은 오전 \\(24\\)건과 이후 \\(16\\)건으로 합계 \\(40\\)건이다. 이 중 오전 주문이 \\(24\\)건이므로 \\(24/40=0.60\\)이다.
오답 풀이
(A) 두 조건을 모두 만족하는 \\(24\\)건을 전체 \\(120\\)건으로 나눈 결합확률이다.
(B) \\(24/60\\)은 정오 전 주문 중 보관함 이용 비율로 두 조건의 순서가 뒤바뀌었다.
(D) \\(96/120\\)은 두 조건을 동시에 만족한 주문을 제외한 나머지의 비율이다.
[어휘] at random 무작위로, given that ~일 때(조건)', 8, '{"translation": "다음 주문 \\\\(120\\\\)건 중 하나를 무작위로 고른다. 각 주문은 수령 방법이 하나다.\\n|주문 시각|보관함|창구|\\n|정오 전|24|36|\\n|정오 이후(정오 포함)|16|44|\\n보관함에서 찾아간 주문일 때 정오 전에 접수된 주문일 확률은?\\n(A) \\\\(0.20\\\\)\\n(B) \\\\(0.40\\\\)\\n(C) \\\\(0.60\\\\)\\n(D) \\\\(0.80\\\\)", "vocab": [["at random", "무작위로"], ["given that", "~일 때(조건)"]], "solution": "조건부확률(conditional probability)은 조건에 해당하는 경우로 범위를 좁혀 계산한다. 보관함 주문은 오전 \\\\(24\\\\)건과 이후 \\\\(16\\\\)건으로 합계 \\\\(40\\\\)건이다. 이 중 오전 주문이 \\\\(24\\\\)건이므로 \\\\(24/40=0.60\\\\)이다.", "strategy": "1. 이미 주어진 조건에 해당하는 행이나 열만 남긴다.\\n2. 남긴 합계 중 두 조건을 만족하는 칸의 비율을 계산한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'Which of the following claims about collection method and order time is supported by the table?', 'One of the \\(120\\) orders shown is chosen at random. Each order had one collection method.
|Order time|Locker|Counter|
|Before noon|24|36|
|Noon or later|16|44|', 'NONE', '["Locker use was more common among orders placed before noon than among later orders.", "The two variables were independent because both time groups contained the same number of orders.", "Exactly half of all counter pickups were for orders placed before noon.", "Placing an order earlier caused customers to choose a locker more often."]', 'A', 1, '정답 (A) Locker use was more common among orders placed before noon than among later orders.
근거: 시간대별 분모는 각각 \\(60\\)이다.
풀이: 정오 전과 이후의 보관함 이용 비율을 각 시간대 안에서 비교한다. 정오 전은 \\(24/(24+36)=0.40\\), 이후는 \\(16/(16+44)\\approx 0.267\\)이다. 두 비율이 달라 이 자료에는 관련성이 있지만 인과관계를 보인 것은 아니다.
오답 풀이
(B) 시간대별 전체 건수가 같아도 그 안에서 보관함으로 수령하는 비율은 다를 수 있다.
(C) 전체 주문의 절반이 오전이지만 창구만 보면 \\(36/80=0.45\\)로 절반에 못 미친다.
(D) 주문 시각을 배정한 실험이 아니다. 이용자의 일정 등 다른 차이가 선택에 작용할 수 있다.
[어휘] claim 주장, supported by ~이 뒷받침하는, independent 독립인', 9, '{"translation": "다음 주문 \\\\(120\\\\)건 중 하나를 무작위로 고른다. 각 주문은 수령 방법이 하나다.\\n|주문 시각|보관함|창구|\\n|정오 전|24|36|\\n|정오 이후(정오 포함)|16|44|\\n다음 중 수령 방법과 주문 시각에 대해 표가 뒷받침하는 주장은?\\n(A) 정오 전 주문의 보관함 이용 비율이 이후보다 높았다.\\n(B) 두 시간대의 주문 수가 같으므로 두 변수는 독립이었다.\\n(C) 창구 수령 중 정확히 절반이 정오 전 주문이었다.\\n(D) 주문을 일찍 한 것이 보관함을 더 자주 선택하게 한 원인이다.", "vocab": [["claim", "주장"], ["supported by", "~이 뒷받침하는"], ["independent", "독립인"]], "solution": "정오 전과 이후의 보관함 이용 비율을 각 시간대 안에서 비교한다. 정오 전은 \\\\(24/(24+36)=0.40\\\\), 이후는 \\\\(16/(16+44)\\\\approx 0.267\\\\)이다. 두 비율이 달라 이 자료에는 관련성이 있지만 인과관계를 보인 것은 아니다.", "strategy": "1. 어느 집단 안에서 비율을 비교하는지 정한다.\\n2. 자료 수집 방법으로 원인까지 말할 수 있는지 검토한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'A city council is considering four proposed designs for a new park. A polling group selected a separate random sample of voters from each of the city''s three districts and recorded the design that each voter preferred. Which of the following is the appropriate test to determine whether the distribution of preferred design differs among the three districts?', NULL, 'NONE', '["A one-sample \\\\(t\\\\)-test for a population mean", "A two-sample \\\\(z\\\\)-test for the difference between two population proportions", "A chi-square test for independence", "A chi-square test for homogeneity"]', 'D', 1, '정답 (D) A chi-square test for homogeneity
근거: 세 구역에서 표본을 따로 뽑아 범주형 변수 하나의 분포를 비교한다.
풀이: 유권자마다 네 설계안 중 어느 것이 가장 마음에 드는지를 기록했으므로 변수는 범주형 변수 하나다. 표본은 세 구역에서 따로 뽑았다. 여러 모집단에서 따로 뽑은 표본으로 범주형 변수의 분포가 같은지 살피는 검정이 카이제곱 동질성 검정(chi-square test for homogeneity)이다. 한 모집단에서 표본 하나를 뽑아 두 변수를 함께 기록했다면 독립성 검정을 쓴다.
오답 풀이
(A) 평균을 다루는 검정이다. 설계안의 이름은 수로 잰 값이 아니므로 평균을 구할 수 없다.
(B) 모집단이 둘이고 결과가 성공과 실패로 나뉠 때 쓰는 검정이다. 여기서는 구역이 셋이고 설계안이 네 가지다.
(C) 표에 넣고 셈하는 방법은 같지만, 독립성 검정은 한 모집단에서 뽑은 표본 하나에 두 범주형 변수를 기록했을 때 쓴다. 여기서는 구역마다 표본을 따로 뽑았다.
[어휘] separate random sample 따로 뽑은 무작위 표본, distribution 분포, homogeneity 동질성(분포가 같음), independence 독립성', 10, '{"translation": "시의회가 새 공원의 설계안 네 가지를 검토하고 있다. 여론 조사 기관이 시의 세 구역에서 유권자의 무작위 표본을 각각 따로 뽑아, 유권자마다 가장 마음에 드는 설계안을 기록했다. 다음 중 마음에 드는 설계안의 분포가 세 구역 사이에 다른지 알아보기에 알맞은 검정은?\\n(A) 모평균에 대한 일표본 \\\\(t\\\\)검정\\n(B) 두 모비율의 차에 대한 이표본 \\\\(z\\\\)검정\\n(C) 카이제곱 독립성 검정\\n(D) 카이제곱 동질성 검정", "vocab": [["separate random sample", "따로 뽑은 무작위 표본"], ["distribution", "분포"], ["homogeneity", "동질성(분포가 같음)"], ["independence", "독립성"]], "solution": "유권자마다 네 설계안 중 어느 것이 가장 마음에 드는지를 기록했으므로 변수는 범주형 변수 하나다. 표본은 세 구역에서 따로 뽑았다. 여러 모집단에서 따로 뽑은 표본으로 범주형 변수의 분포가 같은지 살피는 검정이 카이제곱 동질성 검정(chi-square test for homogeneity)이다. 한 모집단에서 표본 하나를 뽑아 두 변수를 함께 기록했다면 독립성 검정을 쓴다.", "strategy": "1. 표본을 몇 개의 모집단에서 뽑았는지 센다.\\n2. 한 사람에게서 기록한 범주형 변수가 하나인지 둘인지 확인해 검정의 이름을 정한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'A theater randomly selects names from its online ticket list to estimate the proportion of all patrons who want captions. Walk-up buyers never appear on that list. Which of the following describes a potential source of bias in this sampling method?', NULL, 'NONE', '["Nonresponse by patrons who receive a survey but decline to answer", "Undercoverage of patrons who buy at the door", "Voluntary response from patrons who decide to join an open poll", "Response bias from wording that encourages support for captions"]', 'B', 1, '정답 (B) Undercoverage of patrons who buy at the door
근거: 명단에서 한 집단이 빠졌다.
풀이: 과소포함(undercoverage)은 모집단 일부가 추출 명단에서 빠져 뽑힐 기회를 충분히 갖지 못하는 현상이다. 온라인 명단 안에서 공정하게 뽑더라도 현장 구매자에게는 조사 기회가 전혀 없다. 편향의 방향은 두 집단의 선호를 알아야 판단할 수 있다.
오답 풀이
(A) 초대된 사람이 응답을 거절했다는 정보가 없다. 현장 구매자는 애초에 뽑힐 수 없다.
(C) 누구나 신청하는 설문과 달리 이 조사는 명단에서 조사자가 이름을 뽑는다.
(D) 어떤 문장으로 자막 선호를 물었는지 제시되지 않아 문구의 영향을 알 수 없다.
[어휘] patrons 관객, captions 자막, undercoverage 과소포함', 11, '{"translation": "극장이 전체 관객의 자막 희망 비율을 추정하려 온라인 예매 명단에서 이름을 무작위로 뽑는다. 현장 구매자는 명단에 없다. 다음 중 이 표본추출 방법에서 생길 수 있는 편향의 원인은?\\n(A) 설문을 받고 응답하지 않는 관객의 무응답\\n(B) 현장 구매 관객의 과소포함\\n(C) 공개 설문 참여를 스스로 결정하는 관객의 자발적 응답\\n(D) 자막 찬성을 유도하는 문구로 인한 응답 편향", "vocab": [["patrons", "관객"], ["captions", "자막"], ["undercoverage", "과소포함"]], "solution": "과소포함(undercoverage)은 모집단 일부가 추출 명단에서 빠져 뽑힐 기회를 충분히 갖지 못하는 현상이다. 온라인 명단 안에서 공정하게 뽑더라도 현장 구매자에게는 조사 기회가 전혀 없다. 편향의 방향은 두 집단의 선호를 알아야 판단할 수 있다.", "strategy": "1. 전체 조사 대상과 실제 추출 명단을 나란히 쓴다.\\n2. 추출되기 전부터 빠진 사람과 뽑힌 후 응답하지 않은 사람을 구별한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'The mass of a dried apricot from a certain orchard has mean \\(18\\) grams and standard deviation \\(6\\) grams. For \\(36\\) independently selected apricots, what is the standard deviation of the sample mean, in grams?', NULL, 'NONE', '["\\\\(1/6\\\\)", "\\\\(1\\\\)", "\\\\(3\\\\)", "\\\\(6\\\\)"]', 'B', 1, '정답 (B) \\(1\\)
근거: \\(\\sigma _{\\bar x}=\\sigma /\\sqrt{n}\\)
풀이: 같은 크기의 표본을 되풀이해 뽑으면 표본평균도 그때마다 달라진다. 이 표본평균들이 이루는 확률분포를 표집분포(sampling distribution)라고 한다. 모표준편차가 \\(\\sigma\\)이고 독립인 관측값이 \\(n\\)개이면 표본평균의 표준편차는 \\(\\sigma /\\sqrt{n}\\)이다. \\(\\sigma =6\\), \\(n=36\\)을 넣으면 \\(6/\\sqrt{36}=6/6=1\\)그램이다. 모평균 \\(18\\)그램은 이 계산에 쓰지 않는다.
오답 풀이
(A) \\(6/36=1/6\\)로, 표준편차를 \\(\\sqrt{36}\\)이 아니라 표본 크기 \\(36\\)으로 나누었다. 표본 크기로 바로 나누는 것은 표준편차가 아니라 분산이다.
(C) \\(18/\\sqrt{36}=3\\)은 분자에 모표준편차 대신 모평균을 넣어서 생긴 값이다.
(D) 살구 한 개의 질량에 대한 표준편차 \\(6\\)그램을 그대로 썼다. 표본평균의 표준편차는 이 값을 \\(\\sqrt{36}\\)으로 나누어야 한다.
[어휘] standard deviation 표준편차, sample mean 표본평균', 12, '{"translation": "어느 과수원에서 나는 말린 살구 한 개의 질량은 평균 \\\\(18\\\\)그램, 표준편차 \\\\(6\\\\)그램이다. 독립적으로 고른 살구 \\\\(36\\\\)개의 표본평균의 표준편차는 몇 그램인가?\\n(A) \\\\(1/6\\\\)\\n(B) \\\\(1\\\\)\\n(C) \\\\(3\\\\)\\n(D) \\\\(6\\\\)", "vocab": [["standard deviation", "표준편차"], ["sample mean", "표본평균"]], "solution": "같은 크기의 표본을 되풀이해 뽑으면 표본평균도 그때마다 달라진다. 이 표본평균들이 이루는 확률분포를 표집분포(sampling distribution)라고 한다. 모표준편차가 \\\\(\\\\sigma\\\\)이고 독립인 관측값이 \\\\(n\\\\)개이면 표본평균의 표준편차는 \\\\(\\\\sigma /\\\\sqrt{n}\\\\)이다. \\\\(\\\\sigma =6\\\\), \\\\(n=36\\\\)을 넣으면 \\\\(6/\\\\sqrt{36}=6/6=1\\\\)그램이다. 모평균 \\\\(18\\\\)그램은 이 계산에 쓰지 않는다.", "strategy": "1. 표준편차를 구할 대상이 한 관측값인지 평균인지 확인한다.\\n2. 분산에 대한 규칙을 썼다면 마지막에 제곱근을 취한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'Which of the following is a correct statement about the residual for the tour with 2 previews?', 'A travel agent recorded the number of online previews held for each of five tours and the number of bookings for each tour. The scatterplot shows the data. The least-squares regression line is \\(\\hat{y}=10+2x\\), where \\(x\\) is the number of previews and \\(\\hat{y}\\) is the predicted number of bookings. The coefficient of determination is \\(r^2=0.80\\).

[[img:/testprep/img/ap_stat01_13.svg]]', 'NONE', '["The residual is \\\\(-2\\\\), and the model overpredicts the number of bookings.", "The residual is \\\\(-2\\\\), and the model underpredicts the number of bookings.", "The residual is \\\\(2\\\\), and the model overpredicts the number of bookings.", "The residual is \\\\(2\\\\), and the model underpredicts the number of bookings."]', 'A', 1, '정답 (A) The residual is \\(-2\\), and the model overpredicts the number of bookings.
근거: \\(x=2\\)에서 관측값 \\(12\\), 예측값 \\(14\\)를 비교한다.
풀이: 잔차(residual)는 관측값에서 예측값을 뺀 값이다. 산점도에서 설명회가 \\(2\\)회인 상품의 예약은 \\(12\\)건이다. 직선으로 예측한 값은 \\(10+2(2)=14\\)건이다. 잔차는 \\(12-14=-2\\)다. 잔차가 음수이면 예측값이 관측값보다 크다는 뜻이므로, 이 모형은 예약 건수를 실제보다 크게 예측했다(overpredicts).
오답 풀이
(B) 잔차 \\(-2\\)는 맞게 구했지만 뜻을 반대로 읽었다. 예측한 \\(14\\)건이 실제 \\(12\\)건보다 크므로 실제보다 크게 예측한 것이다.
(C) 예측값에서 관측값을 빼 \\(14-12=2\\)를 얻었다. 잔차는 관측값에서 예측값을 빼는 순서로 구한다.
(D) 빼는 순서를 바꾸어 \\(2\\)를 얻은 뒤 관측값이 예측값보다 크다고 해석했다. 산점도의 점은 직선보다 아래에 있다.
[어휘] residual 잔차, overpredicts 실제보다 크게 예측하다, underpredicts 실제보다 작게 예측하다', 13, '{"translation": "여행사 직원이 여행 상품 다섯 개마다 온라인 설명회를 연 횟수와 예약 건수를 기록했다. 산점도는 그 자료다. 최소제곱회귀직선은 \\\\(\\\\hat{y}=10+2x\\\\)이고, \\\\(x\\\\)는 설명회 횟수, \\\\(\\\\hat{y}\\\\)는 예측한 예약 건수다. 결정계수는 \\\\(r^2=0.80\\\\)이다.\\n다음 중 설명회를 2회 연 상품의 잔차에 대한 옳은 설명은?\\n(A) 잔차는 \\\\(-2\\\\)이고, 모형은 예약 건수를 실제보다 크게 예측한다.\\n(B) 잔차는 \\\\(-2\\\\)이고, 모형은 예약 건수를 실제보다 작게 예측한다.\\n(C) 잔차는 \\\\(2\\\\)이고, 모형은 예약 건수를 실제보다 크게 예측한다.\\n(D) 잔차는 \\\\(2\\\\)이고, 모형은 예약 건수를 실제보다 작게 예측한다.", "vocab": [["residual", "잔차"], ["overpredicts", "실제보다 크게 예측하다"], ["underpredicts", "실제보다 작게 예측하다"]], "solution": "잔차(residual)는 관측값에서 예측값을 뺀 값이다. 산점도에서 설명회가 \\\\(2\\\\)회인 상품의 예약은 \\\\(12\\\\)건이다. 직선으로 예측한 값은 \\\\(10+2(2)=14\\\\)건이다. 잔차는 \\\\(12-14=-2\\\\)다. 잔차가 음수이면 예측값이 관측값보다 크다는 뜻이므로, 이 모형은 예약 건수를 실제보다 크게 예측했다(overpredicts).", "strategy": "1. 그래프에서 관측값을 읽고, 식에 \\\\(x\\\\)를 넣어 예측값을 구한다.\\n2. 관측값에서 예측값을 뺀 부호로 예측이 컸는지 작았는지 판단한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'Which of the following is a correct interpretation of the coefficient of determination?', 'A travel agent recorded the number of online previews held for each of five tours and the number of bookings for each tour. The scatterplot shows the data. The least-squares regression line is \\(\\hat{y}=10+2x\\), where \\(x\\) is the number of previews and \\(\\hat{y}\\) is the predicted number of bookings. The coefficient of determination is \\(r^2=0.80\\).

[[img:/testprep/img/ap_stat01_14.svg]]', 'NONE', '["For each additional preview, the predicted number of bookings increases by \\\\(0.80\\\\).", "The correlation between the number of previews and the number of bookings is \\\\(0.80\\\\).", "Approximately \\\\(80\\\\%\\\\) of the variation in the number of bookings can be explained by the linear relationship with the number of previews.", "Approximately \\\\(80\\\\%\\\\) of the bookings were caused by the previews."]', 'C', 1, '정답 (C) Approximately \\(80\\%\\) of the variation in the number of bookings can be explained by the linear relationship with the number of previews.
근거: 결정계수는 예약 건수의 변동에 대한 비율이다.
풀이: 결정계수(coefficient of determination)는 반응변수의 전체 변동 중 회귀직선으로 설명되는 비율이다. 여기서 반응변수는 예측하려는 예약 건수다. \\(r^2=0.80\\)이므로 예약 건수의 변동 중 약 \\(80\\%\\)를 설명회 횟수와의 선형 관계로 설명할 수 있다. 나머지 약 \\(20\\%\\)는 직선으로 설명되지 않는 변동이다.
오답 풀이
(A) 결정계수를 기울기로 읽었다. 직선의 기울기는 \\(2\\)이므로 설명회가 한 번 늘 때 예측한 예약 건수는 \\(2\\)건 늘어난다.
(B) 제곱한 값과 상관계수를 같게 보았다. 기울기가 양수이므로 상관계수는 \\(r=\\sqrt{0.80}\\approx 0.894\\)다.
(D) 변동을 설명하는 비율을 원인의 비율로 바꾸어 읽었다. 관찰해서 얻은 자료만으로는 설명회가 예약의 원인이라고 말할 수 없다.
[어휘] coefficient of determination 결정계수, variation 변동, linear relationship 선형 관계', 14, '{"translation": "여행사 직원이 여행 상품 다섯 개마다 온라인 설명회를 연 횟수와 예약 건수를 기록했다. 산점도는 그 자료다. 최소제곱회귀직선은 \\\\(\\\\hat{y}=10+2x\\\\)이고, \\\\(x\\\\)는 설명회 횟수, \\\\(\\\\hat{y}\\\\)는 예측한 예약 건수다. 결정계수는 \\\\(r^2=0.80\\\\)이다.\\n다음 중 결정계수에 대한 옳은 해석은?\\n(A) 설명회가 한 번 늘 때마다 예측한 예약 건수가 \\\\(0.80\\\\) 늘어난다.\\n(B) 설명회 횟수와 예약 건수의 상관계수는 \\\\(0.80\\\\)이다.\\n(C) 예약 건수의 변동 중 약 \\\\(80\\\\%\\\\)를 설명회 횟수와의 선형 관계로 설명할 수 있다.\\n(D) 예약의 약 \\\\(80\\\\%\\\\)는 설명회 때문에 이루어졌다.", "vocab": [["coefficient of determination", "결정계수"], ["variation", "변동"], ["linear relationship", "선형 관계"]], "solution": "결정계수(coefficient of determination)는 반응변수의 전체 변동 중 회귀직선으로 설명되는 비율이다. 여기서 반응변수는 예측하려는 예약 건수다. \\\\(r^2=0.80\\\\)이므로 예약 건수의 변동 중 약 \\\\(80\\\\%\\\\)를 설명회 횟수와의 선형 관계로 설명할 수 있다. 나머지 약 \\\\(20\\\\%\\\\)는 직선으로 설명되지 않는 변동이다.", "strategy": "1. 예측하려는 변수를 먼저 찾는다.\\n2. 상관계수를 제곱한 값이 건수 자체와 변동 중 어느 것을 설명하는지 구분한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'Of \\(400\\) devices randomly selected from a shipment of \\(20{,}000\\), \\(144\\) need calibration. For a \\(95\\%\\) one-sample \\(z\\)-interval for the population proportion, what is the margin of error, to four decimal places?', NULL, 'NONE', '["\\\\(0.0011\\\\)", "\\\\(0.0470\\\\)", "\\\\(0.0490\\\\)", "\\\\(0.0941\\\\)"]', 'B', 1, '정답 (B) \\(0.0470\\)
근거: \\(1.96\\sqrt{0.36\\times 0.64/400}\\)
풀이: 오차 한계(margin of error)는 신뢰구간의 가운데에서 한쪽 끝까지의 거리이며, 임계값과 표준오차를 곱해 구한다. 표본비율은 \\(\\hat{p}=144/400=0.36\\)이다. 표준오차(standard error)는 표본으로 추정한 표본비율의 표준편차로, \\(\\sqrt{\\hat{p}(1-\\hat{p})/n}=\\sqrt{0.36\\times 0.64/400}=0.024\\)이다. 신뢰도 \\(95\\%\\)의 임계값은 \\(P(-1.96\\le Z\\le 1.96)=0.95\\)에서 \\(1.96\\)이다. 따라서 오차 한계는 \\(1.96\\times 0.024\\approx 0.0470\\)이다.
오답 풀이
(A) \\(1.96\\times 0.36\\times 0.64/400\\)으로 계산했다. 분산의 제곱근을 취해야 표준오차가 된다.
(C) \\(1.96\\times \\sqrt{0.5\\times 0.5/400}=0.0490\\)으로, 표본비율 자리에 \\(0.5\\)를 넣은 값이다. \\(0.5\\)는 자료를 얻기 전에 표본 크기를 정할 때 쓴다. 여기서는 표본비율 \\(0.36\\)을 넣는다.
(D) \\(2\\times 0.0470\\approx 0.0941\\)은 신뢰구간의 전체 길이다. 오차 한계는 그 절반이다.
[어휘] shipment 출하 물량, calibration 교정, margin of error 오차 한계', 15, '{"translation": "장치 \\\\(20{,}000\\\\)대에서 \\\\(400\\\\)대를 무작위 추출했더니 \\\\(144\\\\)대가 교정 대상이었다. 모비율에 대한 \\\\(95\\\\%\\\\) 일표본 \\\\(z\\\\) 신뢰구간에서 오차 한계를 소수 넷째 자리까지 구하면?\\n(A) \\\\(0.0011\\\\)\\n(B) \\\\(0.0470\\\\)\\n(C) \\\\(0.0490\\\\)\\n(D) \\\\(0.0941\\\\)", "vocab": [["shipment", "출하 물량"], ["calibration", "교정"], ["margin of error", "오차 한계"]], "solution": "오차 한계(margin of error)는 신뢰구간의 가운데에서 한쪽 끝까지의 거리이며, 임계값과 표준오차를 곱해 구한다. 표본비율은 \\\\(\\\\hat{p}=144/400=0.36\\\\)이다. 표준오차(standard error)는 표본으로 추정한 표본비율의 표준편차로, \\\\(\\\\sqrt{\\\\hat{p}(1-\\\\hat{p})/n}=\\\\sqrt{0.36\\\\times 0.64/400}=0.024\\\\)이다. 신뢰도 \\\\(95\\\\%\\\\)의 임계값은 \\\\(P(-1.96\\\\le Z\\\\le 1.96)=0.95\\\\)에서 \\\\(1.96\\\\)이다. 따라서 오차 한계는 \\\\(1.96\\\\times 0.024\\\\approx 0.0470\\\\)이다.", "strategy": "1. 신뢰수준을 가운데 두고 양 끝에 남는 확률을 계산한다.\\n2. 임계값에 표준오차를 곱하고 전체 너비를 물었는지 확인한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'A simulation uses independent runs of five ferry departures. Each entry gives the number delayed in one run. What is the simulated probability of at least three delays in five departures?', '|Run|1|2|3|4|5|6|7|8|9|10|
|Delays|0|2|3|1|4|2|0|1|3|2|', 'NONE', '["\\\\(0.10\\\\)", "\\\\(0.20\\\\)", "\\\\(0.30\\\\)", "\\\\(0.70\\\\)"]', 'C', 1, '정답 (C) \\(0.30\\)
근거: 열 번의 실행 중 기준을 충족한 실행은 세 번이다.
풀이: 모의실험(simulation)에서는 한 번의 실행이 사건을 만족하는지 기록하고 전체 실행 수로 나눈다. 지연 횟수가 \\(3\\)인 실행 두 번과 \\(4\\)인 실행 한 번이 해당한다. 따라서 추정 확률은 \\((2+1)/10=0.30\\)이다.
오답 풀이
(A) \\(1/10\\)은 지연이 네 번인 묶음만 센 값이다. 세 번인 묶음도 포함한다.
(B) \\(2/10\\)은 정확히 세 번인 묶음만 센 결과로 기준을 초과한 묶음은 빠진다.
(D) \\(7/10\\)은 지연이 세 번 미만인 묶음의 비율로 구하려는 사건의 여사건이다.
[어휘] simulation 모의실험, runs 모의실험을 한 번씩 실행한 것, at least 적어도, ~ 이상', 16, '{"translation": "|실행|1|2|3|4|5|6|7|8|9|10|\\n|지연 횟수|0|2|3|1|4|2|0|1|3|2|\\n여객선이 다섯 번 출항하는 것을 실행 한 번으로 하여 서로 독립인 모의실험을 되풀이했다. 표의 각 수는 실행 한 번에서 지연된 횟수다. 다섯 번 중 세 번 이상 지연될 추정 확률은?\\n(A) \\\\(0.10\\\\)\\n(B) \\\\(0.20\\\\)\\n(C) \\\\(0.30\\\\)\\n(D) \\\\(0.70\\\\)", "vocab": [["simulation", "모의실험"], ["runs", "모의실험을 한 번씩 실행한 것"], ["at least", "적어도, ~ 이상"]], "solution": "모의실험(simulation)에서는 한 번의 실행이 사건을 만족하는지 기록하고 전체 실행 수로 나눈다. 지연 횟수가 \\\\(3\\\\)인 실행 두 번과 \\\\(4\\\\)인 실행 한 번이 해당한다. 따라서 추정 확률은 \\\\((2+1)/10=0.30\\\\)이다.", "strategy": "1. 실험 한 번이 실제 시행을 몇 번 묶은 것인지 본다.\\n2. 기준을 충족하는 실행에 표시하고 전체 실행 수로 나눈다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'In an observational study of climbing routes, the correlation between route length and the fraction of attempts completed is \\(-0.82\\). Which of the following is a correct interpretation of the correlation coefficient?', NULL, 'NONE', '["Adding one meter to any route reduces its completion rate by \\\\(0.82\\\\).", "The longer route has fewer completions in exactly \\\\(82\\\\%\\\\) of all route pairs.", "Length explains \\\\(82\\\\%\\\\) of the variation in completion fractions through a fitted line.", "Longer routes tend to have lower completion fractions in a strong linear pattern."]', 'D', 1, '정답 (D) Longer routes tend to have lower completion fractions in a strong linear pattern.
근거: 부호는 방향을, 절댓값은 선형 관계의 강도를 나타낸다.
풀이: 상관계수(correlation coefficient)는 두 양적 변수의 선형 관계를 단위 없이 요약한다. \\(-0.82\\)는 음수이고 절댓값이 \\(1\\)에 가까우므로 긴 경로일수록 완등 비율이 대체로 낮다. 경사 등 다른 조건도 있을 수 있어 원인은 확정할 수 없다.
오답 풀이
(A) 상관계수를 길이 한 단위당 변화량인 기울기로 보았고 관찰 자료로 원인도 단정했다.
(B) 상관계수는 조건을 만족하는 쌍의 비율이 아니다. 측정한 양도 완등 수가 아닌 비율이다.
(C) 설명되는 변동의 비율은 \\((-0.82)^2=0.6724\\)이다. 상관계수의 절댓값만 사용했다.
[어휘] observational study 관찰 연구, correlation 상관계수, linear pattern 선형 관계의 모양', 17, '{"translation": "등반 경로를 관찰한 연구에서 경로 길이와 시도 중 완등한 비율의 상관계수는 \\\\(-0.82\\\\)다. 다음 중 상관계수에 대한 옳은 해석은?\\n(A) 어떤 경로든 1미터 늘리면 완등 비율이 \\\\(0.82\\\\) 줄어든다.\\n(B) 모든 경로 쌍의 정확히 \\\\(82\\\\%\\\\)에서 더 긴 경로의 완등 수가 적다.\\n(C) 자료에 맞춘 직선을 통해 경로 길이가 완등 비율의 변동 중 \\\\(82\\\\%\\\\)를 설명한다.\\n(D) 긴 경로일수록 완등 비율이 낮아지는 강한 선형 경향이 있다.", "vocab": [["observational study", "관찰 연구"], ["correlation", "상관계수"], ["linear pattern", "선형 관계의 모양"]], "solution": "상관계수(correlation coefficient)는 두 양적 변수의 선형 관계를 단위 없이 요약한다. \\\\(-0.82\\\\)는 음수이고 절댓값이 \\\\(1\\\\)에 가까우므로 긴 경로일수록 완등 비율이 대체로 낮다. 경사 등 다른 조건도 있을 수 있어 원인은 확정할 수 없다.", "strategy": "1. 부호와 절댓값을 서로 다른 정보로 읽는다.\\n2. 관찰한 관련성과 실험으로 밝힐 원인을 구분한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'A transit agency believes that the mean boarding time is shorter for buses with two boarding doors than for buses with one boarding door. The agency will select a random sample of 40 stops made by one-door buses and an independent random sample of 40 stops made by two-door buses and will record the boarding time, in seconds, at each stop. Let \\(\\mu _1\\) represent the population mean boarding time for one-door buses, and let \\(\\mu _2\\) represent the population mean boarding time for two-door buses. Which of the following hypotheses are appropriate to test the agency''s belief?', NULL, 'NONE', '["\\\\(H_0:\\\\mu _1-\\\\mu _2=0,\\\\quad H_a:\\\\mu _1-\\\\mu _2>0\\\\)", "\\\\(H_0:\\\\mu _1-\\\\mu _2=0,\\\\quad H_a:\\\\mu _1-\\\\mu _2<0\\\\)", "\\\\(H_0:\\\\mu _1-\\\\mu _2=0,\\\\quad H_a:\\\\mu _1-\\\\mu _2\\\\ne 0\\\\)", "\\\\(H_0:\\\\bar x_1-\\\\bar x_2=0,\\\\quad H_a:\\\\bar x_1-\\\\bar x_2>0\\\\)"]', 'A', 1, '정답 (A) \\(H_0:\\mu _1-\\mu _2=0,\\quad H_a:\\mu _1-\\mu _2>0\\)
근거: 문이 둘인 버스가 더 짧다는 말은 \\(\\mu _2<\\mu _1\\)이다.
풀이: 귀무가설(null hypothesis)은 두 모평균에 차이가 없다는 것이므로 \\(\\mu _1-\\mu _2=0\\)이다. 대립가설(alternative hypothesis)은 기관이 믿는 내용을 모수로 쓴다. 문이 둘인 버스의 시간이 더 짧다는 것은 \\(\\mu _2<\\mu _1\\)이고, 양변에서 \\(\\mu _2\\)를 빼면 \\(\\mu _1-\\mu _2>0\\)이다. 가설은 표본평균이 아니라 모평균으로 쓴다.
오답 풀이
(B) 「더 짧다」만 보고 부등호를 작다로 골랐다. 이 식은 문이 하나인 버스의 시간이 더 짧다는 뜻이 된다.
(C) 두 모평균이 다르기만 하면 되는 양측 대립가설이다. 기관은 문이 둘인 버스가 더 짧다는 한쪽 방향을 믿는다.
(D) 표본평균 \\(\\bar x_1\\), \\(\\bar x_2\\)로 가설을 썼다. 표본평균은 자료를 얻으면 바로 아는 값이므로 검정할 대상이 아니다.
[어휘] hypotheses 가설(hypothesis의 복수형), population mean 모평균, independent random sample 독립인 무작위 표본', 18, '{"translation": "교통 기관은 타는 문이 둘인 버스가 문이 하나인 버스보다 평균 승차 시간이 짧다고 믿는다. 기관은 문이 하나인 버스의 정차 중 40번을 무작위로 뽑고, 이와 독립적으로 문이 둘인 버스의 정차 중 40번을 무작위로 뽑아 정차마다 승차 시간을 초 단위로 기록하려 한다. 문이 하나인 버스의 승차 시간 모평균을 \\\\(\\\\mu _1\\\\), 문이 둘인 버스의 승차 시간 모평균을 \\\\(\\\\mu _2\\\\)라 하자. 다음 중 기관의 믿음을 검정하기에 알맞은 가설은?\\n(A) \\\\(H_0:\\\\mu _1-\\\\mu _2=0,\\\\quad H_a:\\\\mu _1-\\\\mu _2>0\\\\)\\n(B) \\\\(H_0:\\\\mu _1-\\\\mu _2=0,\\\\quad H_a:\\\\mu _1-\\\\mu _2<0\\\\)\\n(C) \\\\(H_0:\\\\mu _1-\\\\mu _2=0,\\\\quad H_a:\\\\mu _1-\\\\mu _2\\\\ne 0\\\\)\\n(D) \\\\(H_0:\\\\bar x_1-\\\\bar x_2=0,\\\\quad H_a:\\\\bar x_1-\\\\bar x_2>0\\\\)", "vocab": [["hypotheses", "가설(hypothesis의 복수형)"], ["population mean", "모평균"], ["independent random sample", "독립인 무작위 표본"]], "solution": "귀무가설(null hypothesis)은 두 모평균에 차이가 없다는 것이므로 \\\\(\\\\mu _1-\\\\mu _2=0\\\\)이다. 대립가설(alternative hypothesis)은 기관이 믿는 내용을 모수로 쓴다. 문이 둘인 버스의 시간이 더 짧다는 것은 \\\\(\\\\mu _2<\\\\mu _1\\\\)이고, 양변에서 \\\\(\\\\mu _2\\\\)를 빼면 \\\\(\\\\mu _1-\\\\mu _2>0\\\\)이다. 가설은 표본평균이 아니라 모평균으로 쓴다.", "strategy": "1. 믿는 내용을 어느 모평균이 더 큰지로 바꾸어 쓴다.\\n2. 정해진 뺄셈의 순서에 맞추어 부등호의 방향을 정한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'An orchard will compare two pruning methods on \\(60\\) trees. Twenty trees grow on each of three terraces with different sun exposure. Which of the following is the best reason to randomly assign ten trees on each terrace to each method?', NULL, 'NONE', '["It makes the trees a random sample of all fruit trees in the region.", "It allows comparisons within terraces while balancing sun exposure across methods.", "It guarantees that all trees within each terrace will produce the same yield.", "It makes a separate untreated group necessary for comparing the two methods."]', 'B', 1, '정답 (B) It allows comparisons within terraces while balancing sun exposure across methods.
근거: 각 단에서 두 처리가 같은 수로 배정된다.
풀이: 블록으로 나누기(blocking)는 반응에 영향을 줄 조건이 비슷한 대상을 먼저 묶는 방법이다. 각 단에서 두 처리를 모두 시행하면 한 방법에 햇빛이 많은 나무만 배정되는 것을 방지하고 같은 환경에서 차이를 비교할 수 있다.
오답 풀이
(A) 이미 정해진 나무의 처리를 나누는 과정이다. 지역의 다른 나무가 뽑힐 기회는 없다.
(C) 일조량이 비슷해도 나무별 차이와 가지치기 효과가 남아 수확량은 달라질 수 있다.
(D) 두 처리끼리 직접 비교할 수 있다. 블록을 만든다고 무처리 집단이 필수가 되지 않는다.
[어휘] pruning 가지치기, terrace 계단식 경작지, assign 배정하다', 19, '{"translation": "한 과수원에서 가지치기 방법 두 가지를 나무 \\\\(60\\\\)그루로 비교하려 한다. 햇빛이 드는 정도가 서로 다른 계단식 밭 세 단에 나무가 \\\\(20\\\\)그루씩 있다. 각 단에서 방법마다 나무를 \\\\(10\\\\)그루씩 무작위로 배정하는 까닭으로 가장 알맞은 것은?\\n(A) 나무들이 그 지역 과일나무 전체의 무작위 표본이 된다.\\n(B) 같은 단 안에서 비교할 수 있고, 햇빛 조건이 두 방법에 고르게 나뉜다.\\n(C) 같은 단의 나무는 모두 같은 수확량을 낸다고 보장한다.\\n(D) 두 방법을 비교하려면 처리하지 않은 집단이 따로 필요해진다.", "vocab": [["pruning", "가지치기"], ["terrace", "계단식 경작지"], ["assign", "배정하다"]], "solution": "블록으로 나누기(blocking)는 반응에 영향을 줄 조건이 비슷한 대상을 먼저 묶는 방법이다. 각 단에서 두 처리를 모두 시행하면 한 방법에 햇빛이 많은 나무만 배정되는 것을 방지하고 같은 환경에서 차이를 비교할 수 있다.", "strategy": "1. 처리 전부터 반응에 영향을 줄 변수를 찾는다.\\n2. 블록 안의 배정과 모집단에서의 추출을 구별한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'A chi-square test of independence will be conducted using the data in the table. What is the contribution to the chi-square statistic from the cell for evening users who chose print?', 'A gallery randomly samples \\(120\\) of its \\(6{,}000\\) first-time guide users. The table shows each user''s visit time and chosen guide format.
|Visit|Print|Video|Audio|
|Day|32|18|10|
|Evening|16|24|20|', 'NONE', '["\\\\(0.33\\\\)", "\\\\(2.67\\\\)", "\\\\(4.00\\\\)", "\\\\(8.00\\\\)"]', 'B', 1, '정답 (B) \\(2.67\\)
근거: 관측도수 \\(16\\), 기대도수 \\(60\\times 48/120=24\\)를 쓴다.
풀이: 카이제곱 통계량은 칸마다 \\(\\frac{(O-E)^2}{E}\\)를 구해 모두 더한 값이다. \\(O\\)는 관측도수, \\(E\\)는 귀무가설이 참일 때의 기대도수(expected count)다. 저녁 행의 합은 \\(60\\), 인쇄물 열의 합은 \\(48\\), 전체는 \\(120\\)이므로 \\(E=60\\times 48/120=24\\)다. 이 칸의 값은 \\(\\frac{(16-24)^2}{24}=\\frac{64}{24}\\approx 2.67\\)이다.
오답 풀이
(A) \\(8/24\\approx 0.33\\)으로, 관측도수와 기대도수의 차를 제곱하지 않고 기대도수로 나누었다.
(C) \\(64/16=4.00\\)으로, 기대도수 \\(24\\)가 아니라 관측도수 \\(16\\)으로 나누었다. 나누는 수는 기대도수다.
(D) 관측도수와 기대도수의 차 \\(24-16=8\\)을 그대로 골랐다. 차를 제곱한 뒤 기대도수로 나누어야 한다.
[어휘] chi-square test of independence 카이제곱 독립성 검정, contribution (전체에) 더해지는 몫, cell (표의) 칸', 20, '{"translation": "전시관이 안내 자료를 처음 이용한 \\\\(6{,}000\\\\)명 중 \\\\(120\\\\)명을 무작위로 뽑아 방문 시간대와 선택 형식을 기록했다.\\n|방문|인쇄물|영상|오디오|\\n|낮|32|18|10|\\n|저녁|16|24|20|\\n표의 자료로 카이제곱 독립성 검정을 하려 한다. 저녁에 방문해 인쇄물을 고른 이용자의 칸에서 카이제곱 통계량에 더해지는 값은 얼마인가?\\n(A) \\\\(0.33\\\\)\\n(B) \\\\(2.67\\\\)\\n(C) \\\\(4.00\\\\)\\n(D) \\\\(8.00\\\\)", "vocab": [["chi-square test of independence", "카이제곱 독립성 검정"], ["contribution", "(전체에) 더해지는 몫"], ["cell", "(표의) 칸"]], "solution": "카이제곱 통계량은 칸마다 \\\\(\\\\frac{(O-E)^2}{E}\\\\)를 구해 모두 더한 값이다. \\\\(O\\\\)는 관측도수, \\\\(E\\\\)는 귀무가설이 참일 때의 기대도수(expected count)다. 저녁 행의 합은 \\\\(60\\\\), 인쇄물 열의 합은 \\\\(48\\\\), 전체는 \\\\(120\\\\)이므로 \\\\(E=60\\\\times 48/120=24\\\\)다. 이 칸의 값은 \\\\(\\\\frac{(16-24)^2}{24}=\\\\frac{64}{24}\\\\approx 2.67\\\\)이다.", "strategy": "1. 행의 합과 열의 합을 곱하고 전체 수로 나누어 기대도수를 구한다.\\n2. 차를 제곱한 뒤 무엇으로 나누는지 확인한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'A chi-square test of independence gives \\(\\chi ^2=9.52\\) and a p-value of \\(0.0085\\). Which of the following is an appropriate conclusion for the test at the \\(0.01\\) significance level?', 'A gallery randomly samples \\(120\\) of its \\(6{,}000\\) first-time guide users. The table shows each user''s visit time and chosen guide format.
|Visit|Print|Video|Audio|
|Day|32|18|10|
|Evening|16|24|20|', 'NONE', '["There is insufficient evidence of association because \\\\(9.52\\\\) exceeds \\\\(0.01\\\\).", "Evening visits cause users to choose audio more often than daytime visits do.", "The probability that time and format are independent is \\\\(0.0085\\\\).", "There is evidence of an association between time and format among all first-time guide users."]', 'D', 1, '정답 (D) There is evidence of an association between time and format among all first-time guide users.
근거: \\(0.0085<0.01\\)
풀이: 카이제곱 독립성 검정(chi-square test of independence)은 한 모집단에서 두 범주형 변수가 서로 관련되는지 살피는 검정이다. 귀무가설은 방문 시간대와 형식이 독립이라는 것이다. \\(p\\)값(p-value)은 귀무가설이 참일 때 검정통계량이 관측한 값 이상으로 나올 확률이다. 자유도는 \\((2-1)(3-1)=2\\)이고, 반올림하지 않은 검정통계량 \\(9.5238\\)로 구한 \\(p\\)값은 \\(0.0085\\)이다. \\(0.0085<0.01\\)이므로 귀무가설을 기각한다. 처음 이용한 사람 전체에서 무작위로 뽑은 표본이므로, 결론은 그 전체에 대해 말할 수 있다.
오답 풀이
(A) 검정통계량 \\(9.52\\)를 유의수준과 비교했다. 유의수준과 비교할 값은 \\(p\\)값이고, \\(0.0085\\)는 \\(0.01\\)보다 작으므로 근거가 충분하다.
(B) 무작위로 방문 시각을 배정하지 않았다. 시간대와 관련된 다른 특성을 배제할 수 없다.
(C) \\(p\\)값을 귀무가설이 참일 확률로 읽은 경우다. \\(p\\)값은 귀무가설이 참이라고 두고 구한, 이만큼 큰 검정통계량이 나올 확률이다.
[어휘] chi-square test of independence 카이제곱 독립성 검정, p-value p값(유의확률), association 두 변수 사이의 관련성', 21, '{"translation": "전시관이 안내 자료를 처음 이용한 \\\\(6{,}000\\\\)명 중 \\\\(120\\\\)명을 무작위로 뽑아 방문 시간대와 선택 형식을 기록했다.\\n|방문|인쇄물|영상|오디오|\\n|낮|32|18|10|\\n|저녁|16|24|20|\\n카이제곱 독립성 검정에서 \\\\(\\\\chi ^2=9.52\\\\), \\\\(p\\\\)값 \\\\(0.0085\\\\)를 얻었다. 유의수준 \\\\(0.01\\\\)에서 타당한 결론은?\\n(A) \\\\(9.52\\\\)가 \\\\(0.01\\\\)보다 크므로 관련성의 증거가 부족하다.\\n(B) 저녁 방문이 낮 방문보다 오디오 선택을 늘리는 원인이다.\\n(C) 시간대와 형식이 독립일 확률이 \\\\(0.0085\\\\)이다.\\n(D) 처음 이용한 사람 전체에서 시간대와 형식 사이에 관련성이 있다는 근거가 있다.", "vocab": [["chi-square test of independence", "카이제곱 독립성 검정"], ["p-value", "p값(유의확률)"], ["association", "두 변수 사이의 관련성"]], "solution": "카이제곱 독립성 검정(chi-square test of independence)은 한 모집단에서 두 범주형 변수가 서로 관련되는지 살피는 검정이다. 귀무가설은 방문 시간대와 형식이 독립이라는 것이다. \\\\(p\\\\)값(p-value)은 귀무가설이 참일 때 검정통계량이 관측한 값 이상으로 나올 확률이다. 자유도는 \\\\((2-1)(3-1)=2\\\\)이고, 반올림하지 않은 검정통계량 \\\\(9.5238\\\\)로 구한 \\\\(p\\\\)값은 \\\\(0.0085\\\\)이다. \\\\(0.0085<0.01\\\\)이므로 귀무가설을 기각한다. 처음 이용한 사람 전체에서 무작위로 뽑은 표본이므로, 결론은 그 전체에 대해 말할 수 있다.", "strategy": "1. 표본을 뽑은 모집단이 무엇인지, 처리를 무작위로 배정했는지 구분한다.\\n2. \\\\(p\\\\)값과 유의수준을 비교하고 결론의 범위를 정한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'The time an automatic car wash takes to complete one cycle is approximately normally distributed with mean \\(8.0\\) minutes and standard deviation \\(0.5\\) minute. The manager wants to post a time that only \\(10\\%\\) of all cycles will exceed. Which of the following is closest to the time, in minutes, that the manager should post?', NULL, 'NONE', '["\\\\(7.36\\\\)", "\\\\(8.05\\\\)", "\\\\(8.64\\\\)", "\\\\(8.82\\\\)"]', 'C', 1, '정답 (C) \\(8.64\\)
근거: 위쪽 \\(10\\%\\)의 경계는 아래쪽 넓이가 \\(0.90\\)인 값이다.
풀이: 이 시간을 넘는 경우가 \\(10\\%\\)이면 이 시간 이하인 경우는 \\(90\\%\\)다. 표준정규분포에서 \\(P(Z\\le z)=0.90\\)인 값은 \\(z\\approx 1.28\\)이다. 따라서 구하는 시간은 평균보다 표준편차의 \\(1.28\\)배만큼 큰 \\(8.0+1.28\\times 0.5=8.64\\)분이다. 계산기의 역정규분포 기능에 왼쪽 넓이 \\(0.90\\), 평균 \\(8.0\\), 표준편차 \\(0.5\\)를 넣어도 같다.
오답 풀이
(A) \\(8.0-1.28\\times 0.5=7.36\\)은 아래쪽 \\(10\\%\\)의 경계다. 이 시간을 넘는 경우는 \\(90\\%\\)나 된다.
(B) \\(8.0+0.10\\times 0.5=8.05\\)로, 확률 \\(0.10\\)을 \\(z\\)값 자리에 넣었다. 확률에 맞는 \\(z\\)값을 먼저 찾아야 한다.
(D) \\(8.0+1.645\\times 0.5\\approx 8.82\\)로, \\(10\\%\\)를 양쪽 꼬리에 \\(5\\%\\)씩 나누었다. 여기서는 넘는 쪽만 \\(10\\%\\)다.
[어휘] approximately normally distributed 정규분포에 가까운, standard deviation 표준편차, exceed 넘다', 22, '{"translation": "자동 세차기가 한 번 세차하는 데 걸리는 시간은 평균 \\\\(8.0\\\\)분, 표준편차 \\\\(0.5\\\\)분인 정규분포에 가깝다. 관리자는 전체 세차의 \\\\(10\\\\%\\\\)만 넘기게 되는 시간을 안내판에 적으려 한다. 다음 중 관리자가 적을 시간(분)에 가장 가까운 것은?\\n(A) \\\\(7.36\\\\)\\n(B) \\\\(8.05\\\\)\\n(C) \\\\(8.64\\\\)\\n(D) \\\\(8.82\\\\)", "vocab": [["approximately normally distributed", "정규분포에 가까운"], ["standard deviation", "표준편차"], ["exceed", "넘다"]], "solution": "이 시간을 넘는 경우가 \\\\(10\\\\%\\\\)이면 이 시간 이하인 경우는 \\\\(90\\\\%\\\\)다. 표준정규분포에서 \\\\(P(Z\\\\le z)=0.90\\\\)인 값은 \\\\(z\\\\approx 1.28\\\\)이다. 따라서 구하는 시간은 평균보다 표준편차의 \\\\(1.28\\\\)배만큼 큰 \\\\(8.0+1.28\\\\times 0.5=8.64\\\\)분이다. 계산기의 역정규분포 기능에 왼쪽 넓이 \\\\(0.90\\\\), 평균 \\\\(8.0\\\\), 표준편차 \\\\(0.5\\\\)를 넣어도 같다.", "strategy": "1. 주어진 비율이 경계의 어느 쪽 넓이인지 그림으로 그려 본다.\\n2. 왼쪽 넓이로 바꾸어 \\\\(z\\\\)값을 찾고, 평균보다 큰 값인지 작은 값인지 확인한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'The dotplot shows the number of substitutions made by a team in each match of a short tournament. What is the mean number per match?', '[[img:/testprep/img/ap_stat01_23.svg]]', 'NONE', '["\\\\(1\\\\)", "\\\\(1.5\\\\)", "\\\\(1.8\\\\)", "\\\\(2\\\\)"]', 'C', 1, '정답 (C) \\(1.8\\)
근거: 총 교체 \\(18\\)회, 경기 \\(10\\)회
풀이: 점 하나가 경기 하나다. \\(0,1,2,3,4\\)회에 해당하는 경기 수는 각각 \\(1,4,2,2,1\\)이다. 교체 횟수 합은 \\(0+4+4+6+4=18\\)이고 교체가 없던 경기도 포함하므로 평균은 \\(18/10=1.8\\)회다.
오답 풀이
(A) 가장 자주 관측된 \\(1\\)을 골랐다. 최빈값은 모든 횟수를 합한 뒤 나눈 평균과 다르다.
(B) 가운데 두 관측값 \\(1,2\\)의 평균인 중앙값이다. 양 끝의 값도 평균에 반영해야 한다.
(D) 양 끝의 중간인 \\((0+4)/2=2\\)만 구했다. 값마다 점의 개수가 다르다.
[어휘] dotplot 점그림, substitutions 선수 교체, mean 평균', 23, '{"translation": "점그림은 짧은 대회에서 한 팀이 경기마다 선수를 교체한 횟수다. 한 경기당 평균 교체 횟수는?\\n(A) \\\\(1\\\\)\\n(B) \\\\(1.5\\\\)\\n(C) \\\\(1.8\\\\)\\n(D) \\\\(2\\\\)", "vocab": [["dotplot", "점그림"], ["substitutions", "선수 교체"], ["mean", "평균"]], "solution": "점 하나가 경기 하나다. \\\\(0,1,2,3,4\\\\)회에 해당하는 경기 수는 각각 \\\\(1,4,2,2,1\\\\)이다. 교체 횟수 합은 \\\\(0+4+4+6+4=18\\\\)이고 교체가 없던 경기도 포함하므로 평균은 \\\\(18/10=1.8\\\\)회다.", "strategy": "1. 각 눈금의 값과 그 위의 점 개수를 곱한다.\\n2. 곱한 값의 합을 전체 점 개수로 나눈다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'The residual plot is for a least-squares line predicting lamp life from operating voltage. Which of the following features of the residual plot indicates that a linear model may not be appropriate?', '[[img:/testprep/img/ap_stat01_24.svg]]', 'NONE', '["Residuals tend to be positive at both ends and negative in the middle.", "The residuals include negative values, so the model predicts negative lifetimes.", "The residuals have a mean near zero, indicating a systematic overprediction.", "The vertical spread increases steadily as the voltage rises across the plot."]', 'A', 1, '정답 (A) Residuals tend to be positive at both ends and negative in the middle.
근거: 전압에 따라 잔차 부호가 규칙적으로 바뀐다.
풀이: 잔차(residual)는 실제 수명에서 직선으로 예측한 수명을 뺀 값이다. 전압이 낮거나 높은 양 끝에서는 잔차가 양수이므로 직선이 실제보다 짧게 예측했다. 가운데에서는 음수이므로 실제보다 길게 예측했다. 직선이 자료에 알맞으면 잔차는 \\(0\\)을 나타내는 가로선 위아래에 규칙 없이 흩어진다. 이 그림은 양수, 음수, 양수의 순서로 휜 모양이므로 두 변수의 관계가 직선이 아닐 수 있다.
오답 풀이
(B) 음의 잔차는 실제 수명이 예측보다 짧다는 뜻이다. 예측 수명 자체의 부호는 알 수 없다.
(C) 절편이 있는 최소제곱직선은 잔차 합이 0이다. 이것으로 한 방향의 오차를 주장할 수 없다.
(D) 낮은 쪽과 높은 쪽의 모양이 대칭이다. 세로 퍼짐이 한 방향으로 커지는 그림이 아니다.
[어휘] residual plot 잔차 그림, least-squares line 최소제곱직선, overprediction 실제보다 크게 예측함', 24, '{"translation": "작동 전압으로 램프 수명을 예측하는 최소제곱직선의 잔차 그림이다. 다음 중 선형 모형이 알맞지 않을 수 있음을 보여 주는 잔차 그림의 특징은?\\n(A) 잔차가 양 끝에서는 양수이고 가운데에서는 음수인 경향이 있다.\\n(B) 음의 잔차가 있으므로 모형이 음의 수명을 예측한다.\\n(C) 잔차의 평균이 0에 가까우므로 일관되게 실제보다 크게 예측한다.\\n(D) 전압이 높아질수록 잔차의 세로 퍼짐이 계속 커진다.", "vocab": [["residual plot", "잔차 그림"], ["least-squares line", "최소제곱직선"], ["overprediction", "실제보다 크게 예측함"]], "solution": "잔차(residual)는 실제 수명에서 직선으로 예측한 수명을 뺀 값이다. 전압이 낮거나 높은 양 끝에서는 잔차가 양수이므로 직선이 실제보다 짧게 예측했다. 가운데에서는 음수이므로 실제보다 길게 예측했다. 직선이 자료에 알맞으면 잔차는 \\\\(0\\\\)을 나타내는 가로선 위아래에 규칙 없이 흩어진다. 이 그림은 양수, 음수, 양수의 순서로 휜 모양이므로 두 변수의 관계가 직선이 아닐 수 있다.", "strategy": "1. 잔차가 0인 선을 기준으로 점을 나눈다.\\n2. 구간마다 같은 부호가 모이거나 곡선 형태가 남는지 확인한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'An ecologist used a random sample of 40 nests to construct a \\(95\\%\\) confidence interval for the mean depth, in centimeters, of all nests in a large forest. The ecologist plans to select a new random sample of 160 nests from the same forest and construct another \\(95\\%\\) confidence interval. If the sample standard deviations are about the same, which of the following best describes the width of the new interval?', NULL, 'NONE', '["It will be about one-fourth the width of the original interval.", "It will be about one-half the width of the original interval.", "It will be about the same as the width of the original interval.", "It will be about twice the width of the original interval."]', 'B', 1, '정답 (B) It will be about one-half the width of the original interval.
근거: 표본 크기가 \\(160/40=4\\)배이고 폭은 \\(\\sqrt{n}\\)에 반비례한다.
풀이: 모평균의 신뢰구간은 \\(\\bar x\\pm t^*s/\\sqrt{n}\\)이고 폭은 \\(2t^*s/\\sqrt{n}\\)이다. 신뢰도가 같고 표본표준편차 \\(s\\)도 비슷하며 \\(t^*\\)도 거의 변하지 않으므로, 폭은 \\(\\sqrt{n}\\)에 거의 반비례한다. 표본 크기가 \\(40\\)에서 \\(160\\)으로 \\(4\\)배가 되면 \\(\\sqrt{n}\\)은 \\(2\\)배가 된다. 따라서 폭은 약 \\(\\frac{1}{2}\\)배가 된다.
오답 풀이
(A) 폭이 표본 크기 \\(n\\)에 바로 반비례한다고 생각했다. 폭을 정하는 것은 \\(n\\)이 아니라 \\(\\sqrt{n}\\)이다.
(C) 신뢰도가 같으면 폭도 같다고 생각했다. 신뢰도가 같아도 표본이 커지면 표준오차가 작아져 구간이 좁아진다.
(D) \\(\\sqrt{4}=2\\)는 구했지만 폭을 \\(2\\)로 나누지 않고 \\(2\\)를 곱했다. 표본이 커지면 표준오차가 작아져 구간은 좁아진다.
[어휘] confidence interval 신뢰구간, width 폭, sample standard deviations 표본표준편차', 25, '{"translation": "생태학자가 둥지 40개의 무작위 표본으로 큰 숲에 있는 전체 둥지의 평균 깊이(cm)에 대한 \\\\(95\\\\%\\\\) 신뢰구간을 만들었다. 이 학자는 같은 숲에서 둥지 160개의 새 무작위 표본을 뽑아 \\\\(95\\\\%\\\\) 신뢰구간을 하나 더 만들려 한다. 두 표본의 표준편차가 거의 같다면, 다음 중 새 구간의 폭을 가장 잘 설명한 것은?\\n(A) 처음 구간 폭의 약 4분의 1이다.\\n(B) 처음 구간 폭의 약 2분의 1이다.\\n(C) 처음 구간의 폭과 거의 같다.\\n(D) 처음 구간 폭의 약 2배다.", "vocab": [["confidence interval", "신뢰구간"], ["width", "폭"], ["sample standard deviations", "표본표준편차"]], "solution": "모평균의 신뢰구간은 \\\\(\\\\bar x\\\\pm t^*s/\\\\sqrt{n}\\\\)이고 폭은 \\\\(2t^*s/\\\\sqrt{n}\\\\)이다. 신뢰도가 같고 표본표준편차 \\\\(s\\\\)도 비슷하며 \\\\(t^*\\\\)도 거의 변하지 않으므로, 폭은 \\\\(\\\\sqrt{n}\\\\)에 거의 반비례한다. 표본 크기가 \\\\(40\\\\)에서 \\\\(160\\\\)으로 \\\\(4\\\\)배가 되면 \\\\(\\\\sqrt{n}\\\\)은 \\\\(2\\\\)배가 된다. 따라서 폭은 약 \\\\(\\\\frac{1}{2}\\\\)배가 된다.", "strategy": "1. 신뢰도, 표준편차, 표본 크기 중 무엇이 바뀌었는지 찾는다.\\n2. 폭의 식에서 바뀐 값이 분모에 있는지, 제곱근 안에 있는지 확인한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'A recycling center changes its sorting screen only if a test rejects \\(H_0:p=0.06\\) in favor of \\(H_a:p>0.06\\), where \\(p\\) is the proportion of items incorrectly sorted. Which of the following describes a Type II error for the test?', NULL, 'NONE', '["Replacing the screen when the true error rate is \\\\(0.06\\\\)", "Keeping the screen when the true error rate is \\\\(0.06\\\\)", "Replacing the screen when more than \\\\(6\\\\%\\\\) of all items are incorrectly sorted", "Keeping the screen when \\\\(p>0.06\\\\)"]', 'D', 1, '정답 (D) Keeping the screen when \\(p>0.06\\)
근거: 실제 초과와 미기각이 함께 일어난다.
풀이: 제2종 오류(Type II error)는 대립가설이 참인데도 귀무가설을 기각하지 못하는 판단이다. 여기서는 실제 오분류율이 \\(0.06\\)보다 크지만 검정이 이를 감지하지 못한다. 교체는 기각했을 때에만 하므로 기존 선별망이 남는다.
오답 풀이
(A) 참인 귀무가설을 기각해 조치한 경우다. 이는 제1종 오류에 해당한다.
(B) 기준과 실제가 같아 귀무가설이 참이고 이를 기각하지 않았으므로 올바른 판단이다.
(C) 기준 초과를 실제로 찾아내어 교체했다. 대립가설이 참일 때 옳게 검출한 경우다.
[어휘] incorrectly sorted 잘못 분류된, rejects 기각한다, Type II error 제2종 오류', 26, '{"translation": "재활용 센터는 오분류 모비율 \\\\(p\\\\)에 대해 \\\\(H_0:p=0.06\\\\)을 기각하고 \\\\(H_a:p>0.06\\\\)을 지지할 때에만 선별망을 바꾼다. 제2종 오류는?\\n(A) 실제 오분류율이 \\\\(0.06\\\\)일 때 선별망을 바꾸는 일\\n(B) 실제 오분류율이 \\\\(0.06\\\\)일 때 선별망을 유지하는 일\\n(C) 전체의 \\\\(6\\\\%\\\\) 넘게 오분류될 때 선별망을 바꾸는 일\\n(D) \\\\(p>0.06\\\\)인데도 선별망을 유지하는 일", "vocab": [["incorrectly sorted", "잘못 분류된"], ["rejects", "기각한다"], ["Type II error", "제2종 오류"]], "solution": "제2종 오류(Type II error)는 대립가설이 참인데도 귀무가설을 기각하지 못하는 판단이다. 여기서는 실제 오분류율이 \\\\(0.06\\\\)보다 크지만 검정이 이를 감지하지 못한다. 교체는 기각했을 때에만 하므로 기존 선별망이 남는다.", "strategy": "1. 실제 모수의 상태와 검정의 결정을 따로 적는다.\\n2. 기각 여부를 문제에서 정한 행동으로 바꾼다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'A water utility wants to estimate the mean length of all service calls completed this month. Which of the following investigative questions is appropriate for this goal?', NULL, 'NONE', '["What is the difference between the longest and shortest service calls completed this month?", "How many of the sampled service calls were longer than the utility''s target time?", "What is the mean length, in minutes, of all service calls completed this month?", "What is the mean length, in minutes, of all service calls completed this year?"]', 'C', 1, '정답 (C) What is the mean length, in minutes, of all service calls completed this month?
근거: 이달에 마친 모든 출장 수리의 평균 시간을 묻는다.
풀이: 구하려는 모수는 평균이고, 변수는 출장 수리 한 건에 걸린 시간이다. 모집단은 이달에 마친 모든 출장 수리다. 탐구 질문에는 이 세 가지가 그대로 들어 있어야 한다. (C)는 이달에 마친 모든 수리의 평균 시간을 분 단위로 물었으므로 목적에 맞는다.
오답 풀이
(A) 가장 긴 수리와 가장 짧은 수리의 차는 범위다. 자료가 퍼진 정도를 나타낼 뿐 평균을 알려 주지 않는다.
(B) 표본에서 목표 시간을 넘긴 건수를 묻는다. 모집단이 아니라 표본에 대한 질문이고, 평균이 아니라 개수를 구한다.
(D) 평균 시간을 묻는 점은 맞지만 모집단이 올해 마친 수리로 넓어졌다. 알고 싶은 것은 이달에 마친 수리다.
[어휘] estimate 추정하다, service calls 출장 수리, investigative questions 탐구 질문', 27, '{"translation": "수도 회사가 이달에 마친 모든 출장 수리의 평균 시간을 추정하려 한다. 다음 중 이 목적에 알맞은 탐구 질문은?\\n(A) 이달에 마친 출장 수리 중 가장 긴 것과 가장 짧은 것의 차는 얼마인가?\\n(B) 표본에 든 출장 수리 중 회사의 목표 시간보다 길었던 것은 몇 건인가?\\n(C) 이달에 마친 모든 출장 수리의 평균 시간은 몇 분인가?\\n(D) 올해 마친 모든 출장 수리의 평균 시간은 몇 분인가?", "vocab": [["estimate", "추정하다"], ["service calls", "출장 수리"], ["investigative questions", "탐구 질문"]], "solution": "구하려는 모수는 평균이고, 변수는 출장 수리 한 건에 걸린 시간이다. 모집단은 이달에 마친 모든 출장 수리다. 탐구 질문에는 이 세 가지가 그대로 들어 있어야 한다. (C)는 이달에 마친 모든 수리의 평균 시간을 분 단위로 물었으므로 목적에 맞는다.", "strategy": "1. 언제, 무엇에 대해 알고 싶은지 모집단을 먼저 적는다.\\n2. 구하려는 값이 평균, 비율, 범위 중 무엇인지 확인한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'The table shows the probability distribution of \\(X\\), the number of repairs a rental bicycle needs in one season, where \\(k\\) is a constant. What is the probability that the number of repairs for a randomly selected bicycle is greater than the expected value of \\(X\\)?', '|\\(x\\)|0|1|2|4|
|\\(P(X=x)\\)|0.25|0.40|\\(k\\)|0.15|', 'NONE', '["\\\\(0.20\\\\)", "\\\\(0.35\\\\)", "\\\\(0.65\\\\)", "\\\\(0.75\\\\)"]', 'B', 1, '정답 (B) \\(0.35\\)
근거: \\(k=0.20\\), \\(E(X)=1.4\\)
풀이: 확률을 모두 더하면 \\(1\\)이므로 \\(k=1-(0.25+0.40+0.15)=0.20\\)이다. 기댓값(expected value)은 값과 확률을 곱해 더한 \\(E(X)=0(0.25)+1(0.40)+2(0.20)+4(0.15)=1.4\\)다. \\(X\\)가 \\(1.4\\)보다 큰 경우는 \\(X=2\\)와 \\(X=4\\)이므로, 구하는 확률은 \\(0.20+0.15=0.35\\)다.
오답 풀이
(A) \\(P(X=2)=0.20\\)만 구했다. \\(X=4\\)도 기댓값 \\(1.4\\)보다 크므로 그 확률 \\(0.15\\)를 더해야 한다.
(C) \\(0.25+0.40=0.65\\)는 \\(X\\)가 기댓값보다 작을 확률이다. 묻는 것은 기댓값보다 클 확률이다.
(D) \\(X=1\\)의 확률까지 더해 \\(0.40+0.20+0.15=0.75\\)를 얻었다. \\(1\\)은 기댓값 \\(1.4\\)보다 작으므로 더하지 않는다.
[어휘] probability distribution 확률분포, constant 상수, expected value 기댓값', 28, '{"translation": "|\\\\(x\\\\)|0|1|2|4|\\n|\\\\(P(X=x)\\\\)|0.25|0.40|\\\\(k\\\\)|0.15|\\n표는 대여 자전거 한 대가 한 철 동안 받는 수리 횟수 \\\\(X\\\\)의 확률분포이고 \\\\(k\\\\)는 상수다. 무작위로 고른 자전거의 수리 횟수가 \\\\(X\\\\)의 기댓값보다 클 확률은 얼마인가?\\n(A) \\\\(0.20\\\\)\\n(B) \\\\(0.35\\\\)\\n(C) \\\\(0.65\\\\)\\n(D) \\\\(0.75\\\\)", "vocab": [["probability distribution", "확률분포"], ["constant", "상수"], ["expected value", "기댓값"]], "solution": "확률을 모두 더하면 \\\\(1\\\\)이므로 \\\\(k=1-(0.25+0.40+0.15)=0.20\\\\)이다. 기댓값(expected value)은 값과 확률을 곱해 더한 \\\\(E(X)=0(0.25)+1(0.40)+2(0.20)+4(0.15)=1.4\\\\)다. \\\\(X\\\\)가 \\\\(1.4\\\\)보다 큰 경우는 \\\\(X=2\\\\)와 \\\\(X=4\\\\)이므로, 구하는 확률은 \\\\(0.20+0.15=0.35\\\\)다.", "strategy": "1. 확률의 합이 \\\\(1\\\\)임을 써서 빠진 값을 먼저 구한다.\\n2. 기댓값을 반올림하지 않은 채 표의 값과 하나씩 비교한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'A contractor used data from a random sample of fences to create a least-squares regression line that predicts the amount of paint used, in liters, from the length of the fence, in meters. The slope of the line is \\(0.375\\). The mean fence length was \\(20\\) meters, and the mean amount of paint used was \\(12\\) liters. Based on the line, what is the predicted amount of paint, in liters, for a fence that is \\(32\\) meters long?', NULL, 'NONE', '["\\\\(4.5\\\\)", "\\\\(7.5\\\\)", "\\\\(12.0\\\\)", "\\\\(16.5\\\\)"]', 'D', 1, '정답 (D) \\(16.5\\)
근거: 직선은 두 평균을 나타내는 점 \\((20,12)\\)를 지난다.
풀이: 최소제곱회귀직선은 두 변수의 평균을 나타내는 점 \\((\\bar x,\\bar y)=(20,12)\\)를 지난다. 기울기가 \\(0.375\\)이므로 절편은 \\(12-0.375\\times 20=4.5\\)이고, 직선은 \\(\\hat{y}=4.5+0.375x\\)다. \\(x=32\\)를 넣으면 \\(4.5+0.375\\times 32=4.5+12=16.5\\)리터다.
오답 풀이
(A) \\(12-0.375\\times 20=4.5\\)는 직선의 절편이다. 여기에 길이 \\(32\\)미터에 해당하는 값을 더해야 한다.
(B) \\(0.375\\times 20=7.5\\)로, 평균 길이에 기울기만 곱했다. 묻는 길이는 \\(32\\)미터이고 절편도 빠졌다.
(C) \\(0.375\\times 32=12.0\\)으로, 기울기에 길이만 곱하고 절편 \\(4.5\\)를 더하지 않았다.
[어휘] least-squares regression line 최소제곱회귀직선, slope 기울기, predicted 예측한', 29, '{"translation": "어느 업자가 울타리의 무작위 표본에서 얻은 자료로, 울타리 길이(m)에서 페인트 사용량(L)을 예측하는 최소제곱회귀직선을 만들었다. 직선의 기울기는 \\\\(0.375\\\\)다. 울타리 길이의 평균은 \\\\(20\\\\)미터, 페인트 사용량의 평균은 \\\\(12\\\\)리터였다. 이 직선으로 예측할 때, 길이가 \\\\(32\\\\)미터인 울타리에 쓰는 페인트는 몇 리터인가?\\n(A) \\\\(4.5\\\\)\\n(B) \\\\(7.5\\\\)\\n(C) \\\\(12.0\\\\)\\n(D) \\\\(16.5\\\\)", "vocab": [["least-squares regression line", "최소제곱회귀직선"], ["slope", "기울기"], ["predicted", "예측한"]], "solution": "최소제곱회귀직선은 두 변수의 평균을 나타내는 점 \\\\((\\\\bar x,\\\\bar y)=(20,12)\\\\)를 지난다. 기울기가 \\\\(0.375\\\\)이므로 절편은 \\\\(12-0.375\\\\times 20=4.5\\\\)이고, 직선은 \\\\(\\\\hat{y}=4.5+0.375x\\\\)다. \\\\(x=32\\\\)를 넣으면 \\\\(4.5+0.375\\\\times 32=4.5+12=16.5\\\\)리터다.", "strategy": "1. 회귀직선이 반드시 지나는 점을 떠올려 절편을 구한다.\\n2. 묻는 값을 식에 넣은 뒤, 평균보다 긴지 짧은지로 답의 크기를 어림한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'In a random sample of \\(16\\) independent scans from a normal population, the mean processing time is \\(54\\) seconds with sample standard deviation \\(8\\) seconds. For \\(H_0:\\mu =50\\) versus \\(H_a:\\mu >50\\), what is the p-value?', NULL, 'NONE', '["\\\\(0.0228\\\\)", "\\\\(0.0320\\\\)", "\\\\(0.0639\\\\)", "\\\\(0.9680\\\\)"]', 'B', 1, '정답 (B) \\(0.0320\\)
근거: \\(t=2.00\\), 자유도 \\(15\\)
풀이: 모표준편차를 몰라 표본표준편차를 쓰므로 표준정규분포보다 꼬리가 두꺼운 \\(t\\)분포(t distribution)를 쓴다. 검정통계량은 \\(t=(54-50)/(8/\\sqrt{16})=4/2=2.00\\)이고 자유도는 \\(16-1=15\\)다. \\(p\\)값(p-value)은 귀무가설이 참일 때 이만큼 또는 그보다 대립가설 쪽으로 더 치우친 결과가 나올 확률이다. 대립가설이 \\(\\mu >50\\)이므로 오른쪽 넓이를 구한다. 계산기의 \\(t\\)분포에 아래끝 \\(2\\), 자유도 \\(15\\)를 넣으면 \\(P(T\\ge 2.00)=0.0320\\)이다.
오답 풀이
(A) 표준정규분포에서 \\(P(Z\\ge 2)=0.0228\\)을 구한 값이다. 모표준편차를 모르고 표본표준편차를 썼으므로 자유도 \\(15\\)인 \\(t\\)분포로 구해야 한다.
(C) 양쪽 꼬리를 더한 \\(2\\times 0.0319725\\approx 0.0639\\)다. 대립가설은 큰 쪽만 묻는다.
(D) 자유도 \\(15\\)에서 \\(P(T\\le 2)=0.9680\\)으로 계산하면 필요한 쪽의 반대 면적이 된다.
[어휘] random sample 무작위 표본, sample standard deviation 표본표준편차, p-value p값(유의확률)', 30, '{"translation": "정규모집단에서 독립적으로 무작위 추출한 스캔 \\\\(16\\\\)건의 처리 시간은 표본평균 \\\\(54\\\\)초, 표본표준편차 \\\\(8\\\\)초다. \\\\(H_0:\\\\mu =50\\\\), \\\\(H_a:\\\\mu >50\\\\)인 검정의 \\\\(p\\\\)값은?\\n(A) \\\\(0.0228\\\\)\\n(B) \\\\(0.0320\\\\)\\n(C) \\\\(0.0639\\\\)\\n(D) \\\\(0.9680\\\\)", "vocab": [["random sample", "무작위 표본"], ["sample standard deviation", "표본표준편차"], ["p-value", "p값(유의확률)"]], "solution": "모표준편차를 몰라 표본표준편차를 쓰므로 표준정규분포보다 꼬리가 두꺼운 \\\\(t\\\\)분포(t distribution)를 쓴다. 검정통계량은 \\\\(t=(54-50)/(8/\\\\sqrt{16})=4/2=2.00\\\\)이고 자유도는 \\\\(16-1=15\\\\)다. \\\\(p\\\\)값(p-value)은 귀무가설이 참일 때 이만큼 또는 그보다 대립가설 쪽으로 더 치우친 결과가 나올 확률이다. 대립가설이 \\\\(\\\\mu >50\\\\)이므로 오른쪽 넓이를 구한다. 계산기의 \\\\(t\\\\)분포에 아래끝 \\\\(2\\\\), 자유도 \\\\(15\\\\)를 넣으면 \\\\(P(T\\\\ge 2.00)=0.0320\\\\)이다.", "strategy": "1. 표준오차에 모집단 값과 표본 값 중 무엇을 썼는지 본다.\\n2. 자유도를 정하고 대립가설 방향으로 꼬리 면적을 구한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'A safety group wants to estimate the difference between the proportions of hikers who carry an emergency beacon on two very large trail networks. In a random sample of 80 hikers from the first network, 8 carried a beacon. In an independent random sample of 120 hikers from the second network, 28 carried a beacon. Which of the following describes whether the normality condition is met for a two-sample \\(z\\)-interval for the difference between the two population proportions?', NULL, 'NONE', '["It is not met because only 8 hikers in the first sample carried a beacon.", "It is not met because the two sample sizes are not equal.", "It is met because a total of 36 hikers in the two samples carried a beacon.", "It is met because both sample sizes are greater than 30."]', 'A', 1, '정답 (A) It is not met because only 8 hikers in the first sample carried a beacon.
근거: 첫 표본의 성공 수 \\(8\\)이 \\(10\\)보다 작다.
풀이: 두 모비율 차의 \\(z\\) 신뢰구간은 두 표본비율의 분포가 정규분포에 가까울 때 쓴다. 이를 확인하려고 두 표본 각각에서 성공한 수와 실패한 수가 모두 \\(10\\) 이상인지 본다. 첫 표본에서 신호기를 가진 사람은 \\(8\\)명, 갖지 않은 사람은 \\(80-8=72\\)명이다. 둘째 표본에서는 각각 \\(28\\)명과 \\(120-28=92\\)명이다. 네 수 가운데 \\(8\\)이 \\(10\\)보다 작아 조건을 만족하지 못한다.
오답 풀이
(B) 두 표본의 크기는 같지 않아도 된다. 정규성 조건은 표본마다 성공한 수와 실패한 수로 확인한다.
(C) 두 표본을 합쳐서 조건을 확인했다. 신뢰구간에서는 표본마다 신호기를 가진 사람과 갖지 않은 사람의 수를 따로 확인한다.
(D) 표본 크기가 \\(30\\) 이상인지는 평균을 다룰 때 보는 기준이다. 비율에서는 성공한 수와 실패한 수가 각각 \\(10\\) 이상인지 본다.
[어휘] proportions 비율, normality condition 정규성 조건, is met (조건이) 충족되다', 31, '{"translation": "안전 단체가 아주 큰 등산로 두 곳에서 비상 신호기를 가지고 다니는 등산객의 비율의 차를 추정하려 한다. 첫째 등산로의 등산객 80명을 무작위로 뽑았더니 8명이 신호기를 가지고 있었다. 이와 독립적으로 둘째 등산로의 등산객 120명을 무작위로 뽑았더니 28명이 신호기를 가지고 있었다. 다음 중 두 모비율의 차에 대한 이표본 \\\\(z\\\\) 신뢰구간의 정규성 조건을 만족하는지 바르게 설명한 것은?\\n(A) 첫 표본에서 신호기를 가진 사람이 8명뿐이므로 만족하지 않는다.\\n(B) 두 표본의 크기가 같지 않으므로 만족하지 않는다.\\n(C) 두 표본에서 신호기를 가진 사람이 모두 36명이므로 만족한다.\\n(D) 두 표본의 크기가 모두 30보다 크므로 만족한다.", "vocab": [["proportions", "비율"], ["normality condition", "정규성 조건"], ["is met", "(조건이) 충족되다"]], "solution": "두 모비율 차의 \\\\(z\\\\) 신뢰구간은 두 표본비율의 분포가 정규분포에 가까울 때 쓴다. 이를 확인하려고 두 표본 각각에서 성공한 수와 실패한 수가 모두 \\\\(10\\\\) 이상인지 본다. 첫 표본에서 신호기를 가진 사람은 \\\\(8\\\\)명, 갖지 않은 사람은 \\\\(80-8=72\\\\)명이다. 둘째 표본에서는 각각 \\\\(28\\\\)명과 \\\\(120-28=92\\\\)명이다. 네 수 가운데 \\\\(8\\\\)이 \\\\(10\\\\)보다 작아 조건을 만족하지 못한다.", "strategy": "1. 평균을 다루는지 비율을 다루는지 먼저 확인한다.\\n2. 표본마다 성공한 수와 실패한 수를 따로 세어 기준과 비교한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'A museum has a list of every volunteer and the shift each works. Each volunteer works exactly one shift. Which of the following sampling plans will result in a stratified random sample with shifts as strata?', NULL, 'NONE', '["Select two shifts at random and interview everyone on those shifts.", "Randomly select volunteers from the full list without using shift information.", "Randomly select a sample within every shift.", "Interview the first volunteers to arrive for each shift until its quota is met."]', 'C', 1, '정답 (C) Randomly select a sample within every shift.
근거: 시간대를 먼저 나누고 각 층 안에서 추출한다.
풀이: 층화 무작위 추출(stratified random sampling)은 모집단을 겹치지 않는 층으로 나눈 뒤 모든 층에서 무작위로 뽑는 방법이다. 여기서는 한 사람당 시간대가 하나여서 명단을 시간대별로 나누고 각각에서 무작위로 뽑을 수 있다.
오답 풀이
(A) 집락추출(cluster sampling)과 혼동한 경우다. 집락추출은 묶음 몇 개를 뽑아 그 안의 전원을 조사하는 방법이라 뽑히지 않은 시간대가 생긴다.
(B) 전체 명단에서 한꺼번에 뽑으면 작은 시간대의 봉사자가 한 명도 뽑히지 않을 수 있다.
(D) 매 시간대가 포함되어도 도착 순서로 정하면 일찍 오는 봉사자가 더 자주 뽑힌다.
[어휘] stratified random sample 층화 무작위 표본, shift 근무 시간대, volunteer 자원봉사자', 32, '{"translation": "박물관은 모든 자원봉사자와 각자의 근무 시간대가 적힌 명단을 갖고 있다. 각자는 한 시간대만 근무한다. 다음 중 근무 시간대를 층으로 삼는 층화무작위표본을 얻는 추출 계획은?\\n(A) 시간대 둘을 무작위로 뽑고 그 안의 전원을 조사한다.\\n(B) 시간대를 고려하지 않고 전체 명단에서 무작위로 뽑는다.\\n(C) 모든 시간대 각각에서 무작위로 표본을 뽑는다.\\n(D) 각 시간대에 먼저 온 사람부터 할당 인원만큼 조사한다.", "vocab": [["stratified random sample", "층화 무작위 표본"], ["shift", "근무 시간대"], ["volunteer", "자원봉사자"]], "solution": "층화 무작위 추출(stratified random sampling)은 모집단을 겹치지 않는 층으로 나눈 뒤 모든 층에서 무작위로 뽑는 방법이다. 여기서는 한 사람당 시간대가 하나여서 명단을 시간대별로 나누고 각각에서 무작위로 뽑을 수 있다.", "strategy": "1. 집단을 먼저 뽑는지 모든 집단을 남기는지 살핀다.\\n2. 개인을 고르는 단계에 무작위 절차가 있는지 확인한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'The bar chart shows, for each type of report received by a city office, the proportion of reports that were filed by phone. The number of reports of each type is not given. Which of the following comparisons is supported by the bar chart?', '[[img:/testprep/img/ap_stat01_33.svg]]', 'NONE', '["More pothole reports than streetlight reports were filed by phone.", "Exactly half of all reports of the three types were filed by phone.", "Of all reports filed by phone, \\\\(80\\\\%\\\\) were about potholes.", "The proportion of pothole reports filed by phone was four times the proportion of streetlight reports filed by phone."]', 'D', 1, '정답 (D) The proportion of pothole reports filed by phone was four times the proportion of streetlight reports filed by phone.
근거: \\(0.8=4\\times 0.2\\)
풀이: 막대의 높이는 신고 종류마다 전화로 들어온 신고의 비율이다. 도로 파임(potholes)은 \\(0.8\\), 가로등(streetlights)은 \\(0.2\\)이므로 \\(0.8/0.2=4\\)배다. 종류마다 신고가 몇 건인지는 모르므로 건수를 비교하거나 세 종류를 합친 비율을 구할 수는 없다. 그림만으로 말할 수 있는 것은 비율끼리의 비교다.
오답 풀이
(A) 비율이 크면 건수도 많다고 생각했다. 가로등 신고가 훨씬 많았다면 전화로 들어온 건수는 가로등 쪽이 더 많을 수 있다.
(B) \\((0.2+0.8+0.5)/3=0.5\\)로 세 비율을 그냥 평균했다. 이 계산은 세 종류의 신고 수가 같을 때만 맞는데 신고 수가 주어지지 않았다.
(C) 조건을 뒤바꾸어 읽었다. \\(0.8\\)은 도로 파임 신고 중 전화로 들어온 비율이고, 전화 신고 중 도로 파임의 비율은 신고 수를 알아야 구할 수 있다.
[어휘] bar chart 막대그래프, proportion 비율, potholes 도로가 파인 곳, filed by phone 전화로 접수된', 33, '{"translation": "막대그래프는 시청이 받은 신고의 종류마다 전화로 들어온 신고의 비율을 나타낸다. 종류별 신고 수는 주어지지 않았다. 가로축은 신고 종류(가로등, 도로 파임, 낙서), 세로축은 전화로 들어온 비율이다. 다음 중 막대그래프가 뒷받침하는 비교는?\\n(A) 전화로 들어온 신고는 가로등보다 도로 파임이 더 많았다.\\n(B) 세 종류를 합친 전체 신고의 정확히 절반이 전화로 들어왔다.\\n(C) 전화로 들어온 전체 신고 중 \\\\(80\\\\%\\\\)가 도로 파임에 대한 것이었다.\\n(D) 도로 파임 신고 중 전화로 들어온 비율은 가로등 신고 중 전화로 들어온 비율의 네 배였다.", "vocab": [["bar chart", "막대그래프"], ["proportion", "비율"], ["potholes", "도로가 파인 곳"], ["filed by phone", "전화로 접수된"]], "solution": "막대의 높이는 신고 종류마다 전화로 들어온 신고의 비율이다. 도로 파임(potholes)은 \\\\(0.8\\\\), 가로등(streetlights)은 \\\\(0.2\\\\)이므로 \\\\(0.8/0.2=4\\\\)배다. 종류마다 신고가 몇 건인지는 모르므로 건수를 비교하거나 세 종류를 합친 비율을 구할 수는 없다. 그림만으로 말할 수 있는 것은 비율끼리의 비교다.", "strategy": "1. 막대의 높이가 건수인지 비율인지 축의 이름에서 확인한다.\\n2. 비율이라면 무엇을 전체로 둔 비율인지 적고, 전체 수를 모를 때 말할 수 없는 것을 지운다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'A magazine offers an annual plan and a monthly plan, each with more than 5,000 subscribers. An analyst believes that the proportion of subscribers who renew is greater for the annual plan. In a random sample of 120 annual subscribers, 60 renewed. In an independent random sample of 80 monthly subscribers, 24 renewed. Assume all conditions for inference are met. Which of the following is the test statistic for the appropriate test of \\(H_0:p_1=p_2\\) versus \\(H_a:p_1>p_2\\), where \\(p_1\\) is the population proportion for the annual plan and \\(p_2\\) is the population proportion for the monthly plan?', NULL, 'NONE', '["\\\\(-2.81\\\\)", "\\\\(2.81\\\\)", "\\\\(2.83\\\\)", "\\\\(2.91\\\\)"]', 'B', 1, '정답 (B) \\(2.81\\)
근거: \\(\\hat p=(60+24)/(120+80)\\)
풀이: 표본비율은 연간 구독이 \\(\\hat p_1=60/120=0.50\\), 월간 구독이 \\(\\hat p_2=24/80=0.30\\)이다. 귀무가설에서 두 모비율이 같다고 두므로, 두 표본을 합쳐 공통인 모비율을 추정한다. 이를 합동 비율(pooled proportion)이라 하며 \\((60+24)/(120+80)=84/200=0.42\\)이다. 검정통계량은 연간 구독의 표본비율에서 월간 구독의 표본비율을 뺀 값을 표준오차로 나눈 것이므로 \\(z=(0.50-0.30)/\\sqrt{0.42\\times 0.58(1/120+1/80)}\\approx 0.20/0.0712\\approx 2.81\\)이다.
오답 풀이
(A) 분자를 \\(0.30-0.50\\)으로 놓아 월간 구독에서 연간 구독을 뺐다. 가설이 \\(p_1>p_2\\)이므로 연간 구독에서 월간 구독을 빼야 하고, 값은 양수가 된다.
(C) 합동 비율 자리에 두 표본비율의 단순평균 \\((0.50+0.30)/2=0.40\\)을 넣은 값이다. 표본 크기가 다르므로 전체 갱신 수를 전체 표본 크기로 나눈 \\(0.42\\)를 넣어야 한다.
(D) \\(0.20/\\sqrt{0.25/120+0.21/80}\\)처럼 두 표본비율을 따로 쓴 값이다. 이 방법은 신뢰구간에서 쓴다. 두 모비율이 같다고 두는 검정에서는 합동 비율을 쓴다.
[어휘] test statistic 검정통계량, renew 갱신하다, population proportion 모비율', 34, '{"translation": "어느 잡지에는 연간 구독과 월간 구독이 있고, 구독자는 각각 5,000명이 넘는다. 분석가는 구독을 갱신하는 비율이 연간 구독에서 더 크다고 생각한다. 연간 구독자 120명의 무작위 표본에서 60명이 갱신했다. 이와 독립인 월간 구독자 80명의 무작위 표본에서 24명이 갱신했다. 추론의 조건은 모두 만족한다고 하자. 연간 구독의 모비율을 \\\\(p_1\\\\), 월간 구독의 모비율을 \\\\(p_2\\\\)라 할 때, 다음 중 \\\\(H_0:p_1=p_2\\\\), \\\\(H_a:p_1>p_2\\\\)에 알맞은 검정의 검정통계량은?\\n(A) \\\\(-2.81\\\\)\\n(B) \\\\(2.81\\\\)\\n(C) \\\\(2.83\\\\)\\n(D) \\\\(2.91\\\\)", "vocab": [["test statistic", "검정통계량"], ["renew", "갱신하다"], ["population proportion", "모비율"]], "solution": "표본비율은 연간 구독이 \\\\(\\\\hat p_1=60/120=0.50\\\\), 월간 구독이 \\\\(\\\\hat p_2=24/80=0.30\\\\)이다. 귀무가설에서 두 모비율이 같다고 두므로, 두 표본을 합쳐 공통인 모비율을 추정한다. 이를 합동 비율(pooled proportion)이라 하며 \\\\((60+24)/(120+80)=84/200=0.42\\\\)이다. 검정통계량은 연간 구독의 표본비율에서 월간 구독의 표본비율을 뺀 값을 표준오차로 나눈 것이므로 \\\\(z=(0.50-0.30)/\\\\sqrt{0.42\\\\times 0.58(1/120+1/80)}\\\\approx 0.20/0.0712\\\\approx 2.81\\\\)이다.", "strategy": "1. 비교할 순서대로 표본비율을 뺀다.\\n2. 귀무가설에서 두 모비율을 같다고 두는지 확인하고 분모에 넣을 비율을 정한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'A packaging company wants to compare the breaking force of two grades of paper. The company selected independent random samples of sheets of grade A and grade B and measured the force, in newtons, needed to break each sheet. All conditions for inference were met. A \\(95\\%\\) two-sample \\(t\\)-interval for \\(\\mu _A-\\mu _B\\), the difference in the population mean breaking forces, is \\((-4.6,-0.8)\\). Which of the following claims is supported by the interval?', NULL, 'NONE', '["Grade A has a lower population mean breaking force than grade B.", "Every sheet of grade A takes less force to break than any sheet of grade B.", "The sample mean for grade B is between \\\\(0.8\\\\) and \\\\(4.6\\\\) newtons.", "The data support equal population means because both endpoints are negative."]', 'A', 1, '정답 (A) Grade A has a lower population mean breaking force than grade B.
근거: 차이의 구간 전체가 \\(0\\)보다 작다.
풀이: 신뢰구간(confidence interval)은 표본으로 모수를 추정한 범위다. 여기서 모수는 A등급의 파단력 모평균에서 B등급의 파단력 모평균을 뺀 \\(\\mu _A-\\mu _B\\)다. 구간 \\((-4.6,-0.8)\\)의 모든 값이 \\(0\\)보다 작고, \\(\\mu _A-\\mu _B<0\\)은 \\(\\mu _A<\\mu _B\\)와 같은 뜻이다. 따라서 A등급의 파단력 모평균이 B등급보다 작다는 근거가 있다.
오답 풀이
(B) 모평균에 대한 결론을 종이 한 장 한 장에 대한 결론으로 넓혔다. A등급의 모평균이 더 작아도 A등급 종이 중 일부는 B등급 종이보다 큰 힘을 견딜 수 있다.
(C) 이 구간은 두 모평균의 차를 추정한 것이다. 차만으로는 B등급 한쪽의 표본평균이 얼마인지 알 수 없다.
(D) 두 모평균이 같다면 차는 \\(0\\)이다. 구간의 양 끝이 모두 음수이면 \\(0\\)이 구간에 들어 있지 않으므로 두 모평균이 같다는 주장을 뒷받침하지 않는다.
[어휘] breaking force 파단력(끊어질 때의 힘), difference in the population mean 모평균의 차, conditions for inference 추론의 조건', 35, '{"translation": "포장 회사가 두 등급 종이의 파단력(끊어질 때의 힘)을 비교하려 한다. 회사는 A등급과 B등급 종이의 독립인 무작위 표본을 뽑아 한 장씩 끊는 데 필요한 힘을 뉴턴 단위로 쟀다. 추론의 조건은 모두 만족했다. 파단력 모평균의 차 \\\\(\\\\mu _A-\\\\mu _B\\\\)에 대한 \\\\(95\\\\%\\\\) 이표본 \\\\(t\\\\) 신뢰구간은 \\\\((-4.6,-0.8)\\\\)이다. 다음 중 이 구간이 뒷받침하는 주장은?\\n(A) A등급의 파단력 모평균이 B등급보다 작다.\\n(B) A등급 종이는 어느 것이든 모든 B등급 종이보다 작은 힘으로 끊어진다.\\n(C) B등급 표본평균이 \\\\(0.8\\\\)에서 \\\\(4.6\\\\)뉴턴 사이다.\\n(D) 양 끝이 모두 음수이므로 두 모평균이 같다는 해석을 지지한다.", "vocab": [["breaking force", "파단력(끊어질 때의 힘)"], ["difference in the population mean", "모평균의 차"], ["conditions for inference", "추론의 조건"]], "solution": "신뢰구간(confidence interval)은 표본으로 모수를 추정한 범위다. 여기서 모수는 A등급의 파단력 모평균에서 B등급의 파단력 모평균을 뺀 \\\\(\\\\mu _A-\\\\mu _B\\\\)다. 구간 \\\\((-4.6,-0.8)\\\\)의 모든 값이 \\\\(0\\\\)보다 작고, \\\\(\\\\mu _A-\\\\mu _B<0\\\\)은 \\\\(\\\\mu _A<\\\\mu _B\\\\)와 같은 뜻이다. 따라서 A등급의 파단력 모평균이 B등급보다 작다는 근거가 있다.", "strategy": "1. 어느 모평균에서 어느 모평균을 뺀 값인지 적는다.\\n2. 구간의 양 끝이 \\\\(0\\\\)보다 큰지 작은지 확인해 어느 모평균이 더 큰지 판단한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'The histogram summarizes seed dispersal distances. Which of the following best describes the distribution of seed dispersal distances?', '[[img:/testprep/img/ap_stat01_36.svg]]', 'NONE', '["The distribution is roughly symmetric with a peak in the central interval.", "The distribution has two peaks separated by an empty interval.", "The distribution has a longer tail toward larger distances.", "The distribution is skewed left because most seeds landed close to the source."]', 'C', 1, '정답 (C) The distribution has a longer tail toward larger distances.
근거: 최빈 구간의 오른쪽으로 낮은 막대가 이어진다.
풀이: 히스토그램의 가로축은 거리이고 세로축은 각 구간에 들어간 씨앗의 수다. 도수는 왼쪽부터 \\(7,10,6,4,2,1\\)로, 두 번째 구간이 가장 높고 그 오른쪽으로 네 구간에 걸쳐 차츰 줄어든다. 가장 높은 구간의 왼쪽에는 구간이 하나뿐이다. 따라서 거리가 큰 오른쪽으로 꼬리가 더 긴 분포(skewed right)다.
오답 풀이
(A) 가장 높은 막대는 두 번째이며 가운데를 기준으로 양쪽의 도수가 서로 다르다.
(B) 모든 구간에 관측값이 있고 가장 높은 막대 이후 도수가 계속 줄어든다.
(D) 자료가 많이 모인 쪽을 치우친 방향으로 착각한 경우다. 영어의 skewed left는 왼쪽 꼬리가 길다는 뜻인데, 이 그림은 작은 거리에 자료가 모이고 오른쪽 꼬리가 길다.
[어휘] histogram 히스토그램, skewed left 왼쪽으로 꼬리가 긴, tail 꼬리, symmetric 대칭인', 36, '{"translation": "히스토그램은 씨앗이 퍼져 나간 거리를 나타낸다. 다음 중 씨앗이 퍼져 나간 거리의 분포를 가장 잘 설명한 것은?\\n(A) 가운데 구간이 가장 높고 대체로 대칭이다.\\n(B) 빈 구간을 사이에 두고 봉우리가 두 개 있다.\\n(C) 거리가 큰 쪽으로 꼬리가 더 길다.\\n(D) 씨앗이 대부분 출발한 곳 가까이에 떨어졌으므로 왼쪽으로 꼬리가 긴 분포다.", "vocab": [["histogram", "히스토그램"], ["skewed left", "왼쪽으로 꼬리가 긴"], ["tail", "꼬리"], ["symmetric", "대칭인"]], "solution": "히스토그램의 가로축은 거리이고 세로축은 각 구간에 들어간 씨앗의 수다. 도수는 왼쪽부터 \\\\(7,10,6,4,2,1\\\\)로, 두 번째 구간이 가장 높고 그 오른쪽으로 네 구간에 걸쳐 차츰 줄어든다. 가장 높은 구간의 왼쪽에는 구간이 하나뿐이다. 따라서 거리가 큰 오른쪽으로 꼬리가 더 긴 분포(skewed right)다.", "strategy": "1. 가장 높은 구간을 표시하고 그 좌우를 살핀다.\\n2. 도수가 낮아지면서 여러 구간에 걸쳐 이어지는 쪽을 찾는다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'A rescue shelter records the intake code printed on each carrier. The codes \\(101\\), \\(205\\), and \\(389\\) stand for three arrival locations. Which of the following correctly classifies the variable "intake code"?', NULL, 'NONE', '["Quantitative, because the difference between codes measures distance", "Categorical, because the codes label locations", "Categorical, because every code has the same number of digits", "Quantitative, because a larger code identifies a later arrival time"]', 'B', 1, '정답 (B) Categorical, because the codes label locations
근거: 코드끼리 뺄셈한 값에 측정 단위가 없다.
풀이: 범주형 변수(categorical variable)는 관측 대상을 종류로 나누는 변수다. 입소 코드 \\(101\\), \\(205\\), \\(389\\)는 도착 장소의 이름 대신 쓴 번호이므로, 번호의 크기나 번호끼리의 차에는 의미가 없다. 세 번호를 다른 문자로 바꾸어도 각 상자가 어느 장소에서 왔는지 그대로 나타낼 수 있다. 따라서 입소 코드는 범주형 변수다.
오답 풀이
(A) 숫자로 적혀 있으니 뺄셈한 값이 거리라고 생각했다. 코드는 장소를 구별하는 번호일 뿐이므로 두 코드의 차는 두 장소 사이의 거리를 나타내지 않는다.
(C) 범주형이라는 분류는 맞지만 까닭이 틀렸다. 몸무게처럼 양적인 값도 자릿수가 모두 같을 수 있다. 숫자가 장소의 이름표로 쓰였다는 점이 까닭이다.
(D) 숫자가 크면 늦게 도착했다고 생각했다. 이 코드는 도착한 장소를 구별할 뿐이고 시각에 대한 정보는 주어지지 않았다.
[어휘] categorical 범주형의, quantitative 양적인, variable 변수', 37, '{"translation": "동물 보호소는 각 운반 상자에 인쇄된 입소 코드를 기록한다. 코드 \\\\(101\\\\), \\\\(205\\\\), \\\\(389\\\\)는 서로 다른 세 도착 장소를 뜻한다. 다음 중 「입소 코드」라는 변수를 바르게 분류한 것은?\\n(A) 코드의 차가 거리를 나타내므로 양적 변수다.\\n(B) 코드가 장소를 구별하는 이름표이므로 범주형 변수다.\\n(C) 모든 코드의 자릿수가 같으므로 범주형 변수다.\\n(D) 코드가 클수록 늦게 도착했다는 뜻이므로 양적 변수다.", "vocab": [["categorical", "범주형의"], ["quantitative", "양적인"], ["variable", "변수"]], "solution": "범주형 변수(categorical variable)는 관측 대상을 종류로 나누는 변수다. 입소 코드 \\\\(101\\\\), \\\\(205\\\\), \\\\(389\\\\)는 도착 장소의 이름 대신 쓴 번호이므로, 번호의 크기나 번호끼리의 차에는 의미가 없다. 세 번호를 다른 문자로 바꾸어도 각 상자가 어느 장소에서 왔는지 그대로 나타낼 수 있다. 따라서 입소 코드는 범주형 변수다.", "strategy": "1. 숫자로 적힌 값이 양을 잰 것인지 이름 대신 쓴 것인지 구분한다.\\n2. 값 사이의 차이가 상황에서 어떤 뜻을 갖는지 살핀다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'A basket contains \\(12\\) green and \\(8\\) white tokens. Six tokens are drawn at random without replacement. A player models the green count as binomial with \\(n=6\\) and \\(p=0.60\\). Which of the following best explains whether the binomial model is appropriate?', NULL, 'NONE', '["After one green, the next green probability is \\\\(11/19\\\\), different from \\\\(0.60\\\\), so the trials are dependent.", "The first green probability is \\\\(12/20\\\\), so all six draws must be independent with that same probability.", "There are \\\\(6+1\\\\) possible counts, so the number of trials cannot be fixed at six.", "Because \\\\(6/20=0.30\\\\), every draw has a \\\\(0.30\\\\) probability of being green."]', 'A', 1, '정답 (A) After one green, the next green probability is \\(11/19\\), different from \\(0.60\\), so the trials are dependent.
근거: 초록을 하나 뽑으면 남은 초록 표와 전체 표의 수가 모두 줄어든다.
풀이: 이항분포(binomial distribution)는 각 시행이 독립이고 성공확률이 일정해야 한다. 첫 초록이 나온 뒤에는 초록 \\(11\\)개를 포함한 \\(19\\)개만 남는다. \\(11/19\\approx 0.579\\)는 \\(0.60\\)과 다르므로 정확한 이항분포가 아니다.
오답 풀이
(B) 첫 확률을 구하는 것만으로 앞선 결과를 알았을 때 다음 확률도 같은지는 알 수 없다.
(C) 성공 횟수는 \\(0\\)부터 \\(6\\)까지 가능해도 전체 추출 횟수는 여섯 번으로 고정되어 있다.
(D) 표본 추출 비율을 색깔에 대한 확률로 바꾸었다. 처음 초록의 비율은 \\(12/20\\)이다.
[어휘] without replacement 비복원으로, binomial 이항분포의, trials 시행, dependent 종속인', 38, '{"translation": "바구니에 초록 표 \\\\(12\\\\)개와 흰 표 \\\\(8\\\\)개가 있다. 뽑은 표를 되돌려 넣지 않고 무작위로 \\\\(6\\\\)개를 뽑는다. 한 참가자가 초록 표의 수를 \\\\(n=6\\\\), \\\\(p=0.60\\\\)인 이항분포로 나타냈다. 다음 중 이항 모형이 알맞은지 가장 잘 설명한 것은?\\n(A) 초록이 한 번 나온 뒤 다음에도 초록일 확률은 \\\\(11/19\\\\)로 \\\\(0.60\\\\)과 다르므로 시행이 종속이다.\\n(B) 첫 번째가 초록일 확률이 \\\\(12/20\\\\)이므로 여섯 번 모두 같은 확률이고 독립이다.\\n(C) 가능한 초록 표의 수가 \\\\(6+1\\\\)가지이므로 시행 횟수를 여섯 번으로 고정할 수 없다.\\n(D) \\\\(6/20=0.30\\\\)이므로 매번 초록일 확률은 \\\\(0.30\\\\)이다.", "vocab": [["without replacement", "비복원으로"], ["binomial", "이항분포의"], ["trials", "시행"], ["dependent", "종속인"]], "solution": "이항분포(binomial distribution)는 각 시행이 독립이고 성공확률이 일정해야 한다. 첫 초록이 나온 뒤에는 초록 \\\\(11\\\\)개를 포함한 \\\\(19\\\\)개만 남는다. \\\\(11/19\\\\approx 0.579\\\\)는 \\\\(0.60\\\\)과 다르므로 정확한 이항분포가 아니다.", "strategy": "1. 한 번 뽑은 뒤 남는 물건을 색깔별로 센다.\\n2. 첫 결과를 알 때와 모를 때 두 번째 성공확률을 비교한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'A repair depot suspects that the proportion \\(p\\) of refurbished motors failing inspection is below \\(0.12\\). Which of the following hypotheses are appropriate to test the depot''s suspicion?', NULL, 'NONE', '["\\\\(H_0:p=0.12,\\\\quad H_a:p>0.12\\\\)", "\\\\(H_0:\\\\hat p=0.12,\\\\quad H_a:\\\\hat p<0.12\\\\)", "\\\\(H_0:p=0.12,\\\\quad H_a:p\\\\ne 0.12\\\\)", "\\\\(H_0:p=0.12,\\\\quad H_a:p<0.12\\\\)"]', 'D', 1, '정답 (D) \\(H_0:p=0.12,\\quad H_a:p<0.12\\)
근거: 모수는 \\(p\\), 관심 방향은 아래쪽이다.
풀이: 귀무가설(null hypothesis)은 검정에서 비교 기준으로 두는 주장이고 대립가설(alternative hypothesis)은 근거를 찾으려는 주장이다. 불합격 모비율이 기준보다 작다는 방향을 담아 \\(H_0:p=0.12\\), \\(H_a:p<0.12\\)로 쓴다.
오답 풀이
(A) 부등호의 방향을 반대로 썼다. 이 대립가설은 불합격 비율이 \\(0.12\\)보다 크다는 주장이다.
(B) 표본비율은 자료에서 관측할 수 있는 통계량이다. 불확실한 모집단 비율을 가설에 쓴다.
(C) 양측 대립가설은 불합격 비율이 \\(0.12\\)보다 큰 경우도 포함한다. 정비소는 \\(0.12\\)보다 작은지만 알아보려 한다.
[어휘] refurbished 정비해 다시 쓸 수 있게 한, inspection 검사, hypotheses 가설들', 39, '{"translation": "정비소는 재생 모터 중 검사에서 불합격하는 비율 \\\\(p\\\\)가 \\\\(0.12\\\\)보다 작다고 짐작한다. 이 짐작을 검정할 가설은?\\n(A) \\\\(H_0:p=0.12,\\\\quad H_a:p>0.12\\\\)\\n(B) \\\\(H_0:\\\\hat p=0.12,\\\\quad H_a:\\\\hat p<0.12\\\\)\\n(C) \\\\(H_0:p=0.12,\\\\quad H_a:p\\\\ne 0.12\\\\)\\n(D) \\\\(H_0:p=0.12,\\\\quad H_a:p<0.12\\\\)", "vocab": [["refurbished", "정비해 다시 쓸 수 있게 한"], ["inspection", "검사"], ["hypotheses", "가설들"]], "solution": "귀무가설(null hypothesis)은 검정에서 비교 기준으로 두는 주장이고 대립가설(alternative hypothesis)은 근거를 찾으려는 주장이다. 불합격 모비율이 기준보다 작다는 방향을 담아 \\\\(H_0:p=0.12\\\\), \\\\(H_a:p<0.12\\\\)로 쓴다.", "strategy": "1. 무엇을 성공으로 세는지 먼저 정한다.\\n2. 모수 기호를 정하고 연구 주장의 방향을 대립가설에 반영한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'A wetland team wants to compare the mean number of frog calls per hour at all restored ponds in a county with that at all unrestored ponds there. It predicts a higher mean at restored ponds. Which of the following is a valid investigative question for the team''s prediction?', NULL, 'NONE', '["Do the sampled restored ponds have a higher total number of calls than the sampled unrestored ponds?", "Is the countywide mean hourly call count higher for restored ponds than for unrestored ponds?", "Is the proportion of ponds with at least one call per hour higher among restored ponds throughout the county?", "Do the two types of ponds in the county differ in their mean hourly call counts in either direction?"]', 'B', 1, '정답 (B) Is the countywide mean hourly call count higher for restored ponds than for unrestored ponds?
근거: 모집단 두 개, 시간당 횟수의 평균, 복원 쪽이 큼
풀이: 조사 단위는 연못이고, 연못마다 시간당 개구리 울음 횟수를 잰다. 비교할 모수는 이 지역의 복원 연못 전체의 평균 \\(\\mu _R\\)과 미복원 연못 전체의 평균 \\(\\mu _U\\)다. 조사팀은 복원 연못의 평균이 더 높다고 예상하므로 알아볼 내용은 \\(\\mu _R>\\mu _U\\)인지다. 따라서 질문에는 두 모집단, 시간당 횟수의 평균, 복원 연못 쪽이 더 높다는 방향이 모두 들어 있어야 한다.
오답 풀이
(A) 관측한 연못에만 한정하고 합계를 비교했다. 연못 수가 많으면 평균이 낮아도 합계는 클 수 있다.
(C) 울음 횟수를 한 번 이상인지로 바꾸면 두 번과 백 번을 구별할 수 없다. 비교 모수가 비율로 바뀐다.
(D) 두 모평균과 대상은 맞지만 복원 연못이 더 높다는 방향을 빼고 양방향으로 넓혔다.
[어휘] wetland 습지, restored 복원된, investigative question 탐구 질문', 40, '{"translation": "습지 조사팀은 한 군(행정 구역) 안의 복원 연못 전체와 미복원 연못 전체에서 시간당 개구리 울음 횟수의 평균을 비교하려 한다. 조사팀은 복원 연못의 평균이 더 높다고 예상한다. 다음 중 조사팀의 예상에 알맞은 탐구 질문은?\\n(A) 표본에 든 복원 연못의 전체 울음 횟수가 표본에 든 미복원 연못보다 많은가?\\n(B) 이 군 전체에서 시간당 평균 울음 횟수가 미복원 연못보다 복원 연못에서 더 높은가?\\n(C) 이 군 전체에서 시간당 한 번 이상 울음이 들린 연못의 비율이 복원 연못에서 더 높은가?\\n(D) 이 군의 두 연못 유형은 시간당 평균 울음 횟수가 어느 방향으로든 서로 다른가?", "vocab": [["wetland", "습지"], ["restored", "복원된"], ["investigative question", "탐구 질문"]], "solution": "조사 단위는 연못이고, 연못마다 시간당 개구리 울음 횟수를 잰다. 비교할 모수는 이 지역의 복원 연못 전체의 평균 \\\\(\\\\mu _R\\\\)과 미복원 연못 전체의 평균 \\\\(\\\\mu _U\\\\)다. 조사팀은 복원 연못의 평균이 더 높다고 예상하므로 알아볼 내용은 \\\\(\\\\mu _R>\\\\mu _U\\\\)인지다. 따라서 질문에는 두 모집단, 시간당 횟수의 평균, 복원 연못 쪽이 더 높다는 방향이 모두 들어 있어야 한다.", "strategy": "1. 측정값을 어떤 시간 단위로 기록하는지 본다.\\n2. 두 모집단과 비교할 모수, 방향을 따로 표시한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'Two laboratories each produce a large number of glass fibers. An engineer wants to estimate the difference in the mean tensile strength of the fibers produced by the two laboratories. The engineer selects a random sample of 45 fibers from the first laboratory and an independent random sample of 52 fibers from the second laboratory and measures the strength of each fiber. Which of the following is the appropriate inference procedure?', NULL, 'NONE', '["A one-sample \\\\(t\\\\)-interval for a population mean difference", "A two-sample \\\\(z\\\\)-interval for a difference between population proportions", "A two-sample \\\\(t\\\\)-interval for the difference between population means", "A two-sample \\\\(t\\\\)-test for the difference between population means"]', 'C', 1, '정답 (C) A two-sample \\(t\\)-interval for the difference between population means
근거: 독립인 두 표본으로 양적 변수의 모평균 차를 추정한다.
풀이: 인장 강도는 수로 잰 양적 변수이므로 모평균의 차를 다룬다. 두 표본은 서로 다른 실험실에서 따로 뽑았으므로 독립이고, 섬유끼리 짝을 이루지 않는다. 목적은 차의 크기를 추정하는 것이므로 검정이 아니라 신뢰구간을 쓴다. 모표준편차를 모르므로 두 모평균의 차에 대한 이표본 \\(t\\) 신뢰구간이 알맞다.
오답 풀이
(A) 한 대상을 두 번 재거나 짝을 지었을 때 쓰는 방법이다. 두 실험실의 섬유는 서로 짝을 이루지 않고 개수도 다르다.
(B) 비율의 차를 추정하는 방법이다. 섬유마다 성공인지 실패인지를 기록한 것이 아니라 강도를 수로 쟀다.
(D) 다루는 모수는 맞지만 검정은 차가 있다는 근거가 있는지 판단하는 방법이다. 차가 얼마인지 추정하려면 신뢰구간을 쓴다.
[어휘] tensile strength 인장 강도(당겨도 버티는 힘), inference procedure 추론 방법, estimate 추정하다', 41, '{"translation": "두 실험실이 각각 유리 섬유를 아주 많이 생산한다. 한 기술자가 두 실험실에서 만든 섬유의 평균 인장 강도의 차를 추정하려 한다. 기술자는 첫째 실험실에서 섬유 45개를 무작위로 뽑고, 이와 독립적으로 둘째 실험실에서 섬유 52개를 무작위로 뽑아 하나씩 강도를 쟀다. 다음 중 알맞은 추론 방법은?\\n(A) 차의 모평균(짝을 이룬 자료)에 대한 일표본 \\\\(t\\\\) 신뢰구간\\n(B) 두 모비율의 차에 대한 이표본 \\\\(z\\\\) 신뢰구간\\n(C) 두 모평균의 차에 대한 이표본 \\\\(t\\\\) 신뢰구간\\n(D) 두 모평균의 차에 대한 이표본 \\\\(t\\\\)검정", "vocab": [["tensile strength", "인장 강도(당겨도 버티는 힘)"], ["inference procedure", "추론 방법"], ["estimate", "추정하다"]], "solution": "인장 강도는 수로 잰 양적 변수이므로 모평균의 차를 다룬다. 두 표본은 서로 다른 실험실에서 따로 뽑았으므로 독립이고, 섬유끼리 짝을 이루지 않는다. 목적은 차의 크기를 추정하는 것이므로 검정이 아니라 신뢰구간을 쓴다. 모표준편차를 모르므로 두 모평균의 차에 대한 이표본 \\\\(t\\\\) 신뢰구간이 알맞다.", "strategy": "1. 「추정」인지 「근거가 있는지 판단」인지에 따라 신뢰구간과 검정을 나눈다.\\n2. 변수가 양적인지, 두 표본이 독립인지 짝을 이루는지 확인한다."}'),
(@ap, 'MC', 'AP_STAT_MC', 'A state office issued \\(30{,}000\\) fishing permits last year. A manager believes that more than \\(40\\%\\) of the permits were issued online. In a random sample of 200 of the permits, 92 were issued online. The manager tested \\(H_0:p=0.40\\) versus \\(H_a:p>0.40\\), where \\(p\\) is the proportion of all permits issued last year that were issued online. All conditions for inference were met, and the test resulted in \\(z=1.73\\) and a p-value of \\(0.0416\\). Which of the following is an appropriate conclusion for the test at the significance level of \\(\\alpha =0.05\\)?', NULL, 'NONE', '["There is convincing evidence that over \\\\(40\\\\%\\\\) of the permits were issued online.", "The sample proves that exactly \\\\(46\\\\%\\\\) of all permits were issued online.", "The null hypothesis has a \\\\(4.16\\\\%\\\\) chance of being true for all permits.", "There is insufficient evidence because the two-sided p-value would exceed \\\\(0.05\\\\)."]', 'A', 1, '정답 (A) There is convincing evidence that over \\(40\\%\\) of the permits were issued online.
근거: \\(0.0416<0.05\\)이고 대립가설은 큰 쪽이다.
풀이: \\(p\\)값(p-value)은 귀무가설이 참이라고 할 때 관측한 결과와 같거나 그보다 더 대립가설 쪽으로 치우친 결과가 나올 확률이다. 표본비율은 \\(92/200=0.46\\)이고, 문제에 주어진 \\(p\\)값은 \\(0.0416\\)이다. \\(0.0416<0.05\\)이므로 유의수준 \\(0.05\\)에서 귀무가설을 기각한다. 따라서 지난해 발급한 전체 허가증 중 온라인으로 발급된 비율이 \\(40\\%\\)보다 크다는 설득력 있는 근거가 있다.
오답 풀이
(B) \\(92/200=0.46\\)은 표본비율이다. 한 번의 표본으로 모비율이 그 수와 정확히 같다고 확정할 수 없다.
(C) \\(p\\)값을 귀무가설이 참일 확률로 읽었다. \\(p\\)값은 귀무가설이 참이라고 할 때 이만큼 또는 그보다 더 큰 표본비율이 나올 확률이다.
(D) \\(2\\times 0.0416=0.0832\\)는 대립가설이 \\(p\\ne 0.40\\)일 때의 \\(p\\)값이다. 이 문제의 대립가설은 \\(p>0.40\\)이므로 단측검정의 \\(p\\)값을 쓴다.
[어휘] significance level 유의수준, convincing evidence 설득력 있는 근거, issued 발급된', 42, '{"translation": "주 정부 기관이 지난해 낚시 허가증 \\\\(30{,}000\\\\)건을 발급했다. 관리자는 허가증의 \\\\(40\\\\%\\\\)가 넘는 수가 온라인으로 발급됐다고 생각한다. 허가증 200건의 무작위 표본에서 92건이 온라인으로 발급된 것이었다. 관리자는 지난해 발급한 전체 허가증 중 온라인으로 발급된 비율을 \\\\(p\\\\)라 하고 \\\\(H_0:p=0.40\\\\), \\\\(H_a:p>0.40\\\\)을 검정했다. 추론의 조건은 모두 만족했고, 검정 결과 \\\\(z=1.73\\\\), \\\\(p\\\\)값 \\\\(0.0416\\\\)을 얻었다. 다음 중 유의수준 \\\\(\\\\alpha =0.05\\\\)에서 이 검정의 알맞은 결론은?\\n(A) 전체 허가증 중 온라인으로 발급된 비율이 \\\\(40\\\\%\\\\)를 넘는다는 설득력 있는 근거가 있다.\\n(B) 표본은 전체 허가증의 정확히 \\\\(46\\\\%\\\\)가 온라인으로 발급됐음을 증명한다.\\n(C) 전체 허가증에 대한 귀무가설이 참일 확률은 \\\\(4.16\\\\%\\\\)이다.\\n(D) 양측검정의 \\\\(p\\\\)값이 \\\\(0.05\\\\)를 넘을 것이므로 근거가 부족하다.", "vocab": [["significance level", "유의수준"], ["convincing evidence", "설득력 있는 근거"], ["issued", "발급된"]], "solution": "\\\\(p\\\\)값(p-value)은 귀무가설이 참이라고 할 때 관측한 결과와 같거나 그보다 더 대립가설 쪽으로 치우친 결과가 나올 확률이다. 표본비율은 \\\\(92/200=0.46\\\\)이고, 문제에 주어진 \\\\(p\\\\)값은 \\\\(0.0416\\\\)이다. \\\\(0.0416<0.05\\\\)이므로 유의수준 \\\\(0.05\\\\)에서 귀무가설을 기각한다. 따라서 지난해 발급한 전체 허가증 중 온라인으로 발급된 비율이 \\\\(40\\\\%\\\\)보다 크다는 설득력 있는 근거가 있다.", "strategy": "1. 대립가설의 방향을 먼저 읽고 주어진 \\\\(p\\\\)값과 유의수준을 비교한다.\\n2. 표본에서 관측한 사실과 모집단에 대해 말할 수 있는 근거를 구분한다."}'),
(@ap, 'ESSAY', 'AP_STAT_FRQ', '(a) Determine a valid investigative question for the manager''s belief about hand sewing. Ensure all three components of a valid investigative question are included in your response.

(b) Consider the forum survey.
(i) Identify one potential source of bias in the forum survey.
(ii) Explain whether this bias is likely to result in an overestimate or an underestimate of the mean weekly hand-sewing time for all active makers.

(c) Describe how the manager could use the roster to select a simple random sample of \\(80\\) active makers.

(d) Consider the study of the two fasteners.
(i) Describe how the fasteners can be assigned to the volunteers in a randomized block design that uses experience level as the blocking variable.
(ii) Explain why blocking by experience level is appropriate for this study.

(e) Suppose the manager assigns the fasteners using the randomized block design described in part (d), and the results show a statistically significant difference in mean attachment time.
(i) Determine whether it is appropriate to conclude that the type of fastener caused the difference. Justify your answer.
(ii) Determine whether the results can be generalized to all active makers at the workshop. Justify your answer.', 'A costume workshop has a roster of \\(1{,}600\\) active makers. The workshop manager believes that, on average, the makers spend more than \\(90\\) minutes per week sewing by hand. To collect data, the manager posts a survey on an online forum devoted to hand stitching and asks makers to reply with the number of minutes they sew by hand in a typical week.
In a separate study, the manager wants to compare two fasteners, a magnetic clasp and a snap. Forty-eight makers from the workshop volunteer to participate, \\(24\\) beginners and \\(24\\) experienced makers. Each volunteer will attach one of the two fasteners to an identical strip of fabric, and a judge will record the time, in seconds, until the fastener is securely attached.
Use the given information to respond to parts (a) through (e). Label any subparts in your response.', 'NONE', NULL, NULL, 0, '표본을 뽑는 방법과 실험을 설계하는 방법을 구별하는 문제다. (a)의 세 요소는 변수(일주일 손바느질 시간), 모수와 방향(모평균이 \\(90\\)분보다 크다), 모집단(공방의 활동 중인 제작자 전체)이다. 「평균」이라는 말을 빼거나 게시판에 답한 사람만 대상으로 쓰면 그 요소의 점수를 잃는다. (b)는 누가 더 많이 답할지(원인)와 그 사람들의 시간이 긴 편인지(방향)를 이어서 쓴다. 편향이 있다고만 쓰면 점수를 받지 못한다. (c)는 명단 전체에 번호를 붙이고 서로 다른 난수 \\(80\\)개를 뽑아 그 번호의 사람을 고른다고 쓴다. 이미 나온 번호는 버린다는 말도 넣는다. (d)는 초보자와 숙련자로 먼저 나누고, 각 블록 안에서 두 장치를 \\(12\\)명씩 무작위로 배정한다. 초보자 모두에게 한 장치를, 숙련자 모두에게 다른 장치를 주면 장치의 효과와 숙련도의 효과를 구별할 수 없다. 블록으로 나누면 숙련도 때문에 생기는 시간의 변동이 비교에서 빠진다. (e)는 두 가지를 따로 답한다. 인과관계는 장치를 무작위로 배정했는지로 판단하고, 일반화는 참가자를 모집단에서 무작위로 뽑았는지로 판단한다. 참가자는 자원자이며 (c)에서 뽑은 표본이 아니다.

채점 기준
(a) [1점] Reports the variable as weekly hand-sewing time. — 변수가 일주일 손바느질 시간임을 썼다.
(a) [1점] Reports the parameter as the population mean and the direction as greater than \\(90\\) minutes. Asking whether makers sew more than \\(90\\) minutes, without the mean, does not earn the point. — 모평균이 \\(90\\)분보다 큰지를 물었다.
(a) [1점] Reports the population as all active makers at the workshop. Naming only makers who use the forum does not earn the point. — 모집단이 공방의 활동 중인 제작자 전체임을 썼다.
(b)(i) [1점] Links self-selection, nonresponse, or forum coverage to a way that respondents'' hand-sewing times may differ from those of all active makers. Naming bias without a mechanism does not earn the point. — 손바느질을 자주 하는 사람이 이 게시판을 찾아 답할 가능성이 크다는 까닭을 썼다.
(b)(ii) [1점] Explains a direction of bias that is consistent with the source named in part (b)(i). A direction without an explanation does not earn the point. — 손바느질 시간이 긴 사람이 많이 답해 평균이 실제보다 크게 추정된다고 썼다.
(c) [1점] Labels all \\(1{,}600\\) makers (for example, with distinct numbers or with names on identical, well-mixed slips) and uses a random mechanism to select \\(80\\) different makers. Omitting either the full roster or the random selection does not earn the point. — 명단의 \\(1{,}600\\)명 모두에게 번호를 붙이거나 이름을 적은 같은 쪽지를 만들고, 서로 다른 \\(80\\)명을 무작위로 뽑는 방법을 썼다.
(d)(i) [1점] Forms both experience blocks and randomly assigns the two fasteners within each block. Assigning one fastener to an entire block does not earn the point. — 초보자와 숙련자로 블록을 나누고, 각 블록에서 두 장치에 \\(12\\)명씩 무작위로 배정했다.
(d)(ii) [1점] Connects blocking to reduced variation from experience in the comparison, or to balancing experience across the two fasteners. Naming the blocks alone does not earn the point. — 블록 안에서 비교하면 숙련도 때문에 생기는 시간의 변동이 줄어든다고 설명했다.
(e)(i) [1점] Concludes that the fastener caused the difference because the fasteners were randomly assigned. Citing statistical significance alone does not earn the point. — 장치를 무작위로 배정했으므로 장치의 종류가 차이의 원인이라고 말할 수 있다고 썼다.
(e)(ii) [1점] Denies generalization to all active makers because the participants were volunteers rather than a random sample. A response that limits the conclusion to makers similar to the volunteers earns the point. — 참가자가 자원자이므로 활동 중인 제작자 전체로 일반화할 수 없다고 썼다.

만점 답안
(a) Is the mean time spent sewing by hand per week for all active makers at this workshop greater than \\(90\\) minutes?
(b)(i) The survey is posted on a forum devoted to hand stitching, and makers choose whether to reply. Makers who sew by hand often are more likely to visit the forum and respond.
(b)(ii) These makers tend to have longer hand-sewing times than makers who do not reply, so the survey is likely to overestimate the mean weekly time for all active makers.
(c) Number the makers on the roster from \\(1\\) to \\(1{,}600\\). Use a random number generator to select \\(80\\) different integers from \\(1\\) to \\(1{,}600\\), ignoring repeats. The makers with those numbers form the sample.
(d)(i) Form two blocks, the \\(24\\) beginners and the \\(24\\) experienced makers. Within each block, randomly order the names, assign the first \\(12\\) makers to the magnetic clasp, and assign the other \\(12\\) to the snap.
(d)(ii) Experienced makers probably attach fasteners faster than beginners. Comparing the fasteners within each block removes the variation in time that comes from experience, which makes a difference between the fasteners easier to detect.
(e)(i) Yes. The fasteners were randomly assigned to the volunteers, so a statistically significant difference can be attributed to the type of fastener.
(e)(ii) No. The participants were volunteers, not a random sample of all active makers. The results can be generalized only to makers similar to those who volunteered.

답안 해설
1. (a) 변수가 일주일 손바느질 시간임을 썼다.
2. (a) 모평균이 \\(90\\)분보다 큰지를 물었다.
3. (a) 모집단이 공방의 활동 중인 제작자 전체임을 썼다.
4. (b)(i) 손바느질을 자주 하는 사람이 이 게시판을 찾아 답할 가능성이 크다는 까닭을 썼다.
5. (b)(ii) 손바느질 시간이 긴 사람이 많이 답해 평균이 실제보다 크게 추정된다고 썼다.
6. (c) 명단의 \\(1{,}600\\)명 모두에게 번호를 붙이거나 이름을 적은 같은 쪽지를 만들고, 서로 다른 \\(80\\)명을 무작위로 뽑는 방법을 썼다.
7. (d)(i) 초보자와 숙련자로 블록을 나누고, 각 블록에서 두 장치에 \\(12\\)명씩 무작위로 배정했다.
8. (d)(ii) 블록 안에서 비교하면 숙련도 때문에 생기는 시간의 변동이 줄어든다고 설명했다.
9. (e)(i) 장치를 무작위로 배정했으므로 장치의 종류가 차이의 원인이라고 말할 수 있다고 썼다.
10. (e)(ii) 참가자가 자원자이므로 활동 중인 제작자 전체로 일반화할 수 없다고 썼다.

해석
무대 의상 공방에 활동 중인 제작자 \\(1{,}600\\)명의 명단이 있다. 공방 관리자는 제작자들이 평균적으로 일주일에 \\(90\\)분 넘게 손바느질을 한다고 생각한다. 관리자는 자료를 모으려고 손바느질 전용 온라인 게시판에 설문을 올리고, 보통 일주일에 손바느질을 몇 분 하는지 답해 달라고 한다.
이와 별개로 관리자는 자석 잠금장치와 똑딱단추라는 두 가지 여밈 장치를 비교하려 한다. 공방의 제작자 48명이 참여하겠다고 자원했고, 초보자가 \\(24\\)명, 숙련자가 \\(24\\)명이다. 자원자는 저마다 두 장치 중 하나를 똑같은 천 조각에 달고, 심사자가 장치가 단단히 달릴 때까지 걸린 시간을 초 단위로 기록한다.
주어진 정보를 이용해 (a)부터 (e)까지 답하라. 소문항이 있으면 답에 기호를 적는다.
(a) 손바느질에 대한 관리자의 생각에 알맞은 탐구 질문을 정하라. 탐구 질문의 세 가지 요소를 모두 넣어라.
(b) 게시판 설문에 대해 답하라.
(i) 게시판 설문에서 편향이 생길 수 있는 원인을 하나 밝혀라.
(ii) 이 편향 때문에 활동 중인 제작자 전체의 일주일 평균 손바느질 시간이 실제보다 크게 추정될지 작게 추정될지 설명하라.
(c) 관리자가 명단을 이용해 활동 중인 제작자 \\(80\\)명의 단순무작위표본을 뽑는 방법을 설명하라.
(d) 두 장치를 비교하는 연구에 대해 답하라.
(i) 숙련도를 블록 변수로 쓰는 무작위 블록 설계에서 자원자에게 장치를 배정하는 방법을 설명하라.
(ii) 이 연구에서 숙련도로 블록을 나누는 것이 알맞은 까닭을 설명하라.
(e) 관리자가 (d)에서 설명한 무작위 블록 설계로 장치를 배정했고, 결과에서 장치를 다는 평균 시간에 통계적으로 유의한 차이가 나왔다고 하자.
(i) 장치의 종류가 차이의 원인이라고 결론지을 수 있는지 판단하고 근거를 대라.
(ii) 결과를 공방의 활동 중인 제작자 전체로 일반화할 수 있는지 판단하고 근거를 대라.', 43, NULL),
(@ap, 'ESSAY', 'AP_STAT_FRQ', '(a) Describe the distribution of the number of retakes per scene.

(b) Consider the center and variability of the distribution.
(i) Calculate the median number of retakes.
(ii) Calculate the interquartile range of the number of retakes.

(c) Determine which observations, if any, are outliers using the \\(1.5\\) interquartile range rule. Justify your answer.

(d) Suppose the recorded count of \\(13\\) is corrected to \\(10\\).
(i) Calculate the change in the mean number of retakes.
(ii) Explain whether the median changes.

(e) Using the original data, two different scenes are selected at random without replacement. Calculate the probability that both required at least \\(6\\) retakes.', 'A sound editor counts the number of retakes needed for each of \\(12\\) scenes. The dotplot shows all the counts. For quartiles, use the medians of the lower and upper halves of the data. Show the work that leads to your answer for each calculation.
Use the given information to respond to parts (a) through (e). Label any subparts in your response.

[[img:/testprep/img/ap_stat01_frq2.svg]]', 'NONE', NULL, NULL, 0, '점그림에서 자료를 읽어 요약하고 확률까지 구하는 문제다. 먼저 점의 수만큼 값을 되풀이해 열두 개를 작은 값부터 차례로 적는다. (a)처럼 분포를 설명하라고 하면 모양, 중심, 퍼진 정도, 특이한 점의 네 가지를 상황에 맞게 쓴다. 여기서는 큰 값 쪽으로 꼬리가 길다는 모양, 중앙값, 자료가 퍼진 범위, 그리고 \\(7\\)과 \\(13\\) 사이의 빈 곳과 혼자 떨어진 \\(13\\)을 쓴다. 재녹음 횟수라는 말도 넣는다. (b)의 중앙값은 여섯째 값과 일곱째 값의 평균이다. 사분위수는 아래쪽 여섯 개와 위쪽 여섯 개에서 각각 셋째 값과 넷째 값을 평균해 구한다. (c)는 제1사분위수에서 사분위범위의 \\(1.5\\)배를 뺀 값과 제3사분위수에 그만큼 더한 값을 구하고, 두 경계 밖에 있는 관측값을 찾는다. 따로 떨어져 보인다는 말만으로는 점수를 얻지 못한다. (d)에서 평균은 합이 줄어든 만큼을 \\(12\\)로 나누어 변화를 구한다. 합의 변화 \\(3\\)을 평균의 변화로 쓰는 실수가 많다. 중앙값은 고친 뒤에도 여섯째 값과 일곱째 값이 그대로인지 확인해 까닭을 쓴다. (e)는 고치기 전 자료를 쓴다. \\(6\\)회 이상인 장면을 하나 뽑으면 남은 전체 장면 수와 \\(6\\)회 이상인 장면 수가 모두 하나씩 줄어든다. 같은 확률을 두 번 곱하면 복원추출이 되어 틀린다.

채점 기준
(a) [1점] Describes a longer tail toward large counts, or a roughly symmetric main cluster, and notes the unusually large count at \\(13\\) or the gap between \\(7\\) and \\(13\\). — 큰 값 쪽으로 꼬리가 길다는 모양과 \\(13\\)이 혼자 떨어져 있음을 썼다.
(a) [1점] Describes both center and variability in context, such as a median between 4 and 5 retakes with most counts from 2 to 7. Giving only a center does not earn the point. — 재녹음 횟수의 중앙값과 자료가 퍼진 정도를 함께 썼다.
(b)(i) [1점] Obtains \\(4.5\\) from the middle pair. Selecting a single middle value fails. — 가운데 두 값 \\(4\\)와 \\(5\\)를 평균해 중앙값 \\(4.5\\)를 구했다.
(b)(ii) [1점] Uses \\(3.5\\) and \\(6\\) to obtain \\(2.5\\) or equivalent calculator output under the stated rule. A range alone fails. — \\(Q_1=3.5\\), \\(Q_3=6\\)을 구하고 그 차인 사분위범위 \\(2.5\\)를 구했다.
(c) [1점] Obtains both fences or equivalent comparisons. The multiplier alone is insufficient. — 두 경계 \\(-0.25\\)와 \\(9.75\\)를 구했다.
(c) [1점] Identifies only the scene with \\(13\\) retakes using the fences. Visual isolation alone fails. — 위쪽 경계 \\(9.75\\)보다 큰 값이 \\(13\\)뿐이므로 이 값만 이상점이라고 판단했다.
(d)(i) [1점] Reports a decrease of \\(0.25\\) per scene from the change in total. A change of three in the mean fails. — 합의 변화 \\(-3\\)을 장면 수 \\(12\\)로 나누어 평균이 \\(0.25\\)회 줄어든다고 구했다.
(d)(ii) [1점] Explains why the middle positions stay fixed. Stating that medians never change fails. — 고친 값 \\(10\\)도 가장 큰 값이라 가운데 두 값과 중앙값이 그대로라고 설명했다.
(e) [1점] Counts four qualifying scenes and adjusts both numbers after one success, or uses combinations. Independent draws fail. — \\(6\\)회 이상인 장면이 \\(4\\)개임을 세고, 하나를 뽑은 뒤 남은 \\(11\\)개 중 \\(3\\)개로 줄여 비복원추출을 적용했다.
(e) [1점] Obtains \\(1/11\\) or an equivalent numerical probability. An unadjusted squared proportion fails. — 두 확률을 곱해 \\(1/11\\)을 구했다.

만점 답안
(a) The distribution of retakes per scene is skewed to the right, with a gap between \\(7\\) and \\(13\\) and one unusually large count at \\(13\\). The median is \\(4.5\\) retakes, and the other \\(11\\) counts range from \\(2\\) to \\(7\\) retakes.
(b)(i) The sixth and seventh counts are \\(4\\) and \\(5\\), so the median is \\((4+5)/2=4.5\\) retakes.
(b)(ii) The middle pair of the lower half is \\(3,4\\) and the middle pair of the upper half is \\(6,6\\). Thus \\(Q_1=3.5\\), \\(Q_3=6\\), and the interquartile range is \\(6-3.5=2.5\\) retakes.
(c) The fences are \\(3.5-1.5(2.5)=-0.25\\) and \\(6+1.5(2.5)=9.75\\). Only the count of \\(13\\) is outside the fences, so it is the only outlier.
(d)(i) The mean changes by \\((10-13)/12=-0.25\\), a decrease of \\(0.25\\) retakes per scene.
(d)(ii) The median does not change. The corrected value of \\(10\\) is still the largest count, so the sixth and seventh counts stay the same.
(e) Four of the \\(12\\) scenes required at least \\(6\\) retakes. The probability that both selected scenes did is \\((4/12)(3/11)=1/11\\approx 0.0909\\).

답안 해설
1. (a) 큰 값 쪽으로 꼬리가 길다는 모양과 \\(13\\)이 혼자 떨어져 있음을 썼다.
2. (a) 재녹음 횟수의 중앙값과 자료가 퍼진 정도를 함께 썼다.
3. (b)(i) 가운데 두 값 \\(4\\)와 \\(5\\)를 평균해 중앙값 \\(4.5\\)를 구했다.
4. (b)(ii) \\(Q_1=3.5\\), \\(Q_3=6\\)을 구하고 그 차인 사분위범위 \\(2.5\\)를 구했다.
5. (c) 두 경계 \\(-0.25\\)와 \\(9.75\\)를 구했다.
6. (c) 위쪽 경계 \\(9.75\\)보다 큰 값이 \\(13\\)뿐이므로 이 값만 이상점이라고 판단했다.
7. (d)(i) 합의 변화 \\(-3\\)을 장면 수 \\(12\\)로 나누어 평균이 \\(0.25\\)회 줄어든다고 구했다.
8. (d)(ii) 고친 값 \\(10\\)도 가장 큰 값이라 가운데 두 값과 중앙값이 그대로라고 설명했다.
9. (e) \\(6\\)회 이상인 장면이 \\(4\\)개임을 세고, 하나를 뽑은 뒤 남은 \\(11\\)개 중 \\(3\\)개로 줄여 비복원추출을 적용했다.
10. (e) 두 확률을 곱해 \\(1/11\\)을 구했다.

해석
음향 편집자가 장면 \\(12\\)개 각각에 대해 다시 녹음한 횟수를 셌다. 점그림은 전체 자료를 나타낸다. 사분위수는 자료의 아래쪽 절반과 위쪽 절반의 중앙값으로 정한다. 계산마다 답에 이르는 풀이를 보여라.
주어진 정보를 이용해 (a)부터 (e)까지 답하라. 소문항이 있으면 답에 기호를 적는다.
(a) 한 장면의 재녹음 횟수의 분포를 설명하라.
(b) 분포의 중심과 퍼진 정도에 대해 답하라.
(i) 재녹음 횟수의 중앙값을 계산하라.
(ii) 재녹음 횟수의 사분위범위를 계산하라.
(c) 사분위범위의 \\(1.5\\)배 규칙으로 이상점이 있으면 어느 값인지 판단하고 근거를 대라.
(d) \\(13\\)으로 기록한 횟수를 \\(10\\)으로 고친다고 하자.
(i) 재녹음 횟수의 평균이 얼마나 변하는지 계산하라.
(ii) 중앙값이 변하는지 설명하라.
(e) 고치기 전 자료에서 서로 다른 두 장면을 비복원으로 무작위로 뽑는다. 두 장면 모두 재녹음이 \\(6\\)회 이상이었을 확률을 계산하라.', 44, NULL),
(@ap, 'ESSAY', 'AP_STAT_FRQ', '(a) Identify and classify the variables in the study.

(b) Identify the appropriate inference procedure.

(c) Complete the inference procedure, including calculating the appropriate statistics.

(d) Justify a conclusion in context.', 'A delivery company uses \\(900\\) automatic parcel-sorting machines. An engineer developed a revised setting for the machines and believes that the revised setting will reduce the mean time needed to sort a standard load of parcels. To investigate, the engineer selected a random sample of \\(12\\) of the \\(900\\) machines. Each machine sorted the same standard load once with the original setting and once with the revised setting. The order of the two settings was randomized for each machine, and each machine was reset between runs. The times, in seconds, are shown in the table.
|Machine|1|2|3|4|5|6|
|Original|52|49|47|55|50|48|
|Revised|49|48|49|51|48|48|
|Machine|7|8|9|10|11|12|
|Original|51|53|46|50|54|49|
|Revised|50|50|47|48|52|46|
At the \\(0.05\\) level of significance, complete the appropriate inference procedure to determine if there is convincing statistical evidence that the revised setting reduces the mean sorting time for the company''s machines.
Use the given information to respond to parts (a) through (d).', 'NONE', NULL, NULL, 0, '가설검정 하나를 스스로 처음부터 끝까지 쓰는 문제다. 무엇을 쓸지 문제가 알려 주지 않으므로 빠뜨리기 쉽다. (a)에서는 설명변수(설정)와 반응변수(분류 시간)의 이름을 쓰고, 각각 범주형인지 양적인지 밝힌다. (b)는 표를 보고 짝을 알아본다. 같은 분류기가 두 설정을 모두 썼으므로 두 시간이 짝을 이룬다. 독립인 두 표본으로 보면 틀린다. 방법의 이름은 차의 모평균에 대한 일표본 \\(t\\)검정(대응표본 \\(t\\)검정, paired t-test)이다. (c)에는 네 가지를 쓴다. 첫째는 뺀 순서를 밝힌 두 가설과 모수의 뜻이다. 표에서 구한 차 열두 개의 평균이 아니라, 분류기 \\(900\\)대 전체에서 두 시간의 차를 평균한 값이 모수다. 둘째는 무작위 추출과, 표본이 전체의 \\(10\\%\\) 이하라는 조건이다. 셋째는 정규성이다. 표본이 \\(12\\)대뿐이므로 표본이 크다고 쓰면 틀린다. 차 열두 개를 직접 구해 한쪽으로 심하게 치우치지 않았고 이상점이 없음을 확인한다. 넷째는 검정통계량, 자유도, \\(p\\)값(p-value)이다. 계산기에 차 열두 개를 넣고 귀무가설의 값 \\(0\\)과 오른쪽 검정을 고른다. (d)는 \\(p\\)값과 \\(0.05\\)를 비교하고, 귀무가설을 기각하는지 쓰고, 분류기 전체의 평균 시간에 대한 결론을 쓴다. 증명했다고 쓰거나 모든 분류기가 빨라졌다고 쓰면 점수를 잃는다.

채점 기준
(a) [1점] Identifies the setting as the explanatory variable and the sorting time as the response variable. The difference in times is also accepted as the response. — 설명변수가 설정이고 반응변수가 분류 시간임을 밝혔다.
(a) [1점] Classifies the setting as categorical and the sorting time as quantitative. — 설정은 범주형, 분류 시간은 양적 변수라고 분류했다.
(b) [1점] Names a one-sample \\(t\\)-test for a population mean difference or a paired \\(t\\)-test, or gives its correct formula. A two-sample \\(t\\)-test does not earn the point. — 짝을 이룬 두 시간의 차를 쓰는, 차의 모평균에 대한 일표본 \\(t\\)검정이라고 밝혔다.
(c) [1점] States a null hypothesis of zero mean difference and a one-sided alternative whose direction matches the order of subtraction. A two-sided alternative does not earn the point. — 뺀 순서에 맞게 \\(\\mu _d=0\\)을 귀무가설로, \\(\\mu _d>0\\)을 대립가설로 세웠다.
(c) [1점] Defines the parameter as the mean difference in sorting time for all of the company''s machines. The mean of the twelve sampled differences does not earn the point. A response that does not clearly indicate the population here may satisfy that aspect by clearly referring to all of the company''s machines in part (d). — 모수를 회사의 분류기 전체에서 두 시간 차의 평균이라고 정했다.
(c) [1점] Verifies that the machines were randomly selected and that \\(12\\) is at most \\(10\\%\\) of \\(900\\). Writing only that the random condition is met does not earn the point. — 분류기를 무작위로 뽑았고 \\(12\\)대가 전체의 \\(10\\%\\)를 넘지 않음을 확인했다.
(c) [1점] Uses the twelve differences to state that there is no strong skewness and there are no outliers. Claiming that the sample is large enough does not earn the point. — 차 열두 개를 보고 심하게 치우치지 않았고 이상점이 없음을 확인했다.
(c) [1점] Reports \\(t\\approx 2.91\\) and a p-value of about \\(0.0071\\), or matching calculator output. A doubled p-value does not earn the point unless it matches the stated alternative. — 검정통계량 \\(t\\approx 2.91\\)과 \\(p\\)값 \\(0.0071\\)을 구했다.
(d) [1점] Compares the p-value with \\(0.05\\) and rejects the null hypothesis. A decision without the comparison does not earn the point. — \\(p\\)값 \\(0.0071\\)이 \\(0.05\\)보다 작다고 비교하고 귀무가설을 기각했다.
(d) [1점] States in context that there is convincing evidence of a lower mean sorting time for all of the company''s machines with the revised setting. A claim of proof or a claim about every machine does not earn the point. — 새 설정에서 회사 분류기 전체의 평균 분류 시간이 더 짧다는 근거가 있다고 상황에 맞게 썼다.

만점 답안
(a) The explanatory variable is the setting (original or revised), which is categorical. The response variable is the sorting time, in seconds, which is quantitative.
(b) The appropriate procedure is a one-sample \\(t\\)-test for a population mean difference (a paired \\(t\\)-test), because each machine was timed with both settings.
(c) Let \\(\\mu _d\\) be the mean difference in sorting time (original minus revised), in seconds, for all \\(900\\) machines. The hypotheses are \\(H_0:\\mu _d=0\\) and \\(H_a:\\mu _d>0\\).
The \\(12\\) machines were randomly selected, the order of the settings was randomized, and \\(12\\le 0.10(900)=90\\).
The differences are \\(3, 1, -2, 4, 2, 0, 1, 3, -1, 2, 2, 3\\). They range from \\(-2\\) to \\(4\\) with no strong skewness and no outliers, so it is reasonable to use a \\(t\\)-test even though \\(n<30\\).
The sample mean difference is \\(\\bar x_d=1.5\\) and the standard deviation is \\(s_d\\approx 1.784\\). Thus \\(t=1.5/(1.784/\\sqrt{12})\\approx 2.91\\) with \\(11\\) degrees of freedom, and the p-value is \\(P(T\\ge 2.91)\\approx 0.0071\\).
(d) Because \\(0.0071<0.05\\), reject \\(H_0\\). There is convincing statistical evidence that the mean sorting time for all of the company''s machines is less with the revised setting than with the original setting.

답안 해설
1. (a) 설명변수가 설정이고 반응변수가 분류 시간임을 밝혔다.
2. (a) 설정은 범주형, 분류 시간은 양적 변수라고 분류했다.
3. (b) 짝을 이룬 두 시간의 차를 쓰는, 차의 모평균에 대한 일표본 \\(t\\)검정이라고 밝혔다.
4. (c) 뺀 순서에 맞게 \\(\\mu _d=0\\)을 귀무가설로, \\(\\mu _d>0\\)을 대립가설로 세웠다.
5. (c) 모수를 회사의 분류기 전체에서 두 시간 차의 평균이라고 정했다.
6. (c) 분류기를 무작위로 뽑았고 \\(12\\)대가 전체의 \\(10\\%\\)를 넘지 않음을 확인했다.
7. (c) 차 열두 개를 보고 심하게 치우치지 않았고 이상점이 없음을 확인했다.
8. (c) 검정통계량 \\(t\\approx 2.91\\)과 \\(p\\)값 \\(0.0071\\)을 구했다.
9. (d) \\(p\\)값 \\(0.0071\\)이 \\(0.05\\)보다 작다고 비교하고 귀무가설을 기각했다.
10. (d) 새 설정에서 회사 분류기 전체의 평균 분류 시간이 더 짧다는 근거가 있다고 상황에 맞게 썼다.

해석
어느 택배 회사는 자동 택배 분류기 \\(900\\)대를 쓴다. 기술자가 분류기의 새 설정을 개발했고, 새 설정을 쓰면 표준 물량을 분류하는 평균 시간이 줄어들 것이라고 생각한다. 이를 알아보려고 기술자는 \\(900\\)대 중 \\(12\\)대를 무작위로 뽑았다. 분류기마다 똑같은 표준 물량을 기존 설정으로 한 번, 새 설정으로 한 번 분류했다. 두 설정의 순서는 분류기마다 무작위로 정했고, 두 번의 실행 사이에 분류기를 초기화했다. 표는 걸린 시간(초)이다.
|분류기|1|2|3|4|5|6|
|기존|52|49|47|55|50|48|
|새 설정|49|48|49|51|48|48|
|분류기|7|8|9|10|11|12|
|기존|51|53|46|50|54|49|
|새 설정|50|50|47|48|52|46|
유의수준 \\(0.05\\)에서 새 설정이 이 회사 분류기의 평균 분류 시간을 줄인다는 설득력 있는 통계적 근거가 있는지 알아보도록, 알맞은 추론을 끝까지 수행하라.
주어진 정보를 이용해 (a)부터 (d)까지 답하라.
(a) 이 연구의 변수를 밝히고 종류를 분류하라.
(b) 알맞은 추론 방법을 밝혀라.
(c) 알맞은 통계량을 계산하는 것을 포함해 추론을 수행하라.
(d) 상황에 맞게 결론을 내리고 근거를 대라.', 45, NULL),
(@ap, 'ESSAY', 'AP_STAT_FRQ', '(a) Calculate the probability that exactly three of five independent guests plan to bring a cup.

(b) Describe the shape, mean, and standard deviation of the sampling distribution of the sample proportion for samples of size \\(200\\) under the planning model. Justify the shape.

(c) The organizer wants to use the survey to estimate the proportion of all registered guests who plan to bring their own cup.
(i) Identify the appropriate inference procedure.
(ii) Justify that the conditions for the inference procedure are met.

(d) Use the procedure identified in part (c)(i).
(i) Calculate a \\(95\\%\\) confidence interval. Show the work that leads to your answer.
(ii) Interpret the interval in context.

(e) The organizer claims that more than \\(60\\%\\) of all registered guests plan to bring their own cup. Based on the interval, determine whether there is convincing statistical evidence to support the claim. Explain your reasoning.', 'A festival has \\(10{,}000\\) registered guests. An organizer regards \\(0.60\\) as a planning value for the proportion who will bring their own cup. For parts (a) and (b), assume that guests respond independently and that each guest has probability \\(0.60\\) of planning to bring a cup. For parts (c) through (e), use a simple random sample of \\(200\\) registered guests, of whom \\(130\\) say they will bring their own cup. Show the work that leads to your answer for each calculation.
Use the given information to respond to parts (a) through (e). Label any subparts in your response.', 'NONE', NULL, NULL, 0, '계획할 때 가정한 비율 \\(0.60\\)과 설문에서 관측한 비율을 구별하는 문제다. (a)는 컵을 가져오겠다는 응답을 성공으로 보고 이항분포에 \\(n=5\\), \\(p=0.60\\), \\(x=3\\)을 넣는다. 세 명을 고르는 조합의 수를 빠뜨리면 순서 하나의 확률만 구한 것이 된다. (b)의 표집분포(sampling distribution)는 같은 크기의 표본을 되풀이해 뽑을 때 얻는 표본비율들의 확률분포다. 모양, 평균, 표준편차를 모두 쓴다. 모양의 근거는 \\(np\\)와 \\(n(1-p)\\)가 모두 \\(10\\) 이상이라는 계산이다. 성공한 사람 수의 평균과 표준편차를 쓰면 틀린다. (c)에서 방법의 이름은 모비율에 대한 일표본 \\(z\\) 신뢰구간(one-sample z-interval for a population proportion)이다. 「\\(z\\) 구간」이라고만 쓰면 점수를 받지 못한다. 조건은 무작위 추출, 표본이 전체의 \\(10\\%\\) 이하, 관측한 성공 수와 실패 수가 모두 \\(10\\) 이상인지를 차례로 확인한다. 여기서는 계획값이 아니라 설문에서 센 수를 쓴다. (d)는 표본비율로 표준오차를 구해 신뢰구간을 만들고, 등록자 전체의 비율이라는 말을 넣어 해석한다. 신뢰도 \\(95\\%\\)는 같은 방법으로 구간을 되풀이해 만들 때 약 \\(95\\%\\)가 모비율을 포함한다는 뜻이다. 모비율이 이번 구간에 있을 확률이 \\(95\\%\\)라고 쓰면 틀린다. (e)는 \\(0.60\\)이 구간 안에 있는지 확인하고 판단한다. 표본비율이 \\(0.60\\)보다 크다는 것만으로는 근거가 되지 않는다.

채점 기준
(a) [1점] Uses the binomial model with \\(n=5,p=0.60\\) and exactly three successes. A cumulative event alone fails. — 다섯 명 중 정확히 세 명인 사건을 \\(n=5\\), \\(p=0.60\\)인 이항분포로 나타냈다.
(a) [1점] Obtains \\(0.3456\\) or equivalent calculator output. One particular ordering alone fails. — 세 명을 고르는 열 가지 경우를 모두 넣어 확률 \\(0.3456\\)을 구했다.
(b) [1점] Uses expected counts \\(120\\) and \\(80\\) to justify approximate normality. A large sample assertion alone fails. — 기대되는 성공 수 \\(120\\)과 실패 수 \\(80\\)이 모두 \\(10\\)보다 크므로 정규분포에 가깝다고 설명했다.
(b) [1점] Reports mean \\(0.60\\) and standard deviation near \\(0.03464\\). Parameters for a count fail. — 표본비율의 평균 \\(0.60\\)과 표준편차 \\(0.03464\\)를 구했다.
(c)(i) [1점] Names a one-sample \\(z\\)-interval for a population proportion, or gives its correct formula. Writing only a \\(z\\)-interval does not earn the point. — 모비율에 대한 일표본 \\(z\\) 신뢰구간이라고 방법을 밝혔다.
(c)(ii) [1점] Verifies random selection and that \\(200\\) is at most \\(10\\%\\) of all registered guests. Citing the independence assumed in the planning model does not earn the point. — 무작위 표본이고 \\(200\\)명이 등록자 전체의 \\(10\\%\\)보다 적다는 것을 확인했다.
(c)(ii) [1점] Checks both observed counts \\(130\\) and \\(70\\). Using only planning counts fails. — 설문에서 관측한 성공 수 \\(130\\)과 실패 수 \\(70\\)이 모두 \\(10\\)보다 큼을 확인했다.
(d)(i) [1점] Constructs the interval near \\((0.584,0.716)\\) using sample data or equivalent calculator output. A planning-based error alone fails. — 표본비율로 표준오차를 구해 신뢰구간 \\((0.584,0.716)\\)을 구했다.
(d)(ii) [1점] Interpretation includes \\(95\\%\\) confidence, both endpoints, and the proportion of all registered guests who plan to bring a cup. Describing a probability for the parameter does not earn the point. — 등록자 전체의 비율이 이 구간에 있다고 \\(95\\%\\) 신뢰한다고 상황에 맞게 해석했다.
(e) [1점] Concludes that the evidence is not convincing because the interval includes \\(0.60\\). Comparing only the sample proportion with \\(0.60\\) does not earn the point. — 구간에 \\(0.60\\)과 그보다 작은 값이 들어 있으므로 \\(60\\%\\)를 넘는다는 설득력 있는 근거가 없다고 썼다.

만점 답안
(a) For \\(X\\) binomial with \\(n=5\\) and \\(p=0.60\\), \\(P(X=3)=10(0.60)^3(0.40)^2=0.3456\\).
(b) Both \\(200(0.60)=120\\) and \\(200(0.40)=80\\) exceed \\(10\\). The sampling distribution of \\(\\hat p\\) is approximately normal with mean \\(0.60\\) and standard deviation \\(\\sqrt{0.60(0.40)/200}\\approx 0.03464\\).
(c)(i) A one-sample \\(z\\)-interval for a population proportion.
(c)(ii) The guests were selected with a simple random sample, and \\(200\\le 0.10(10{,}000)=1{,}000\\). The observed numbers of successes and failures, \\(130\\) and \\(70\\), are both at least \\(10\\), so the sampling distribution of \\(\\hat p\\) is approximately normal.
(d)(i) \\(\\hat p=130/200=0.65\\). The interval is \\(0.65\\pm 1.96\\sqrt{0.65(0.35)/200}\\approx (0.584,0.716)\\).
(d)(ii) We are \\(95\\%\\) confident that the interval from \\(0.584\\) to \\(0.716\\) contains the proportion of all registered guests who plan to bring their own cup.
(e) No. The interval contains \\(0.60\\) and some values less than \\(0.60\\), so there is not convincing statistical evidence that more than \\(60\\%\\) of all registered guests plan to bring their own cup.

답안 해설
1. (a) 다섯 명 중 정확히 세 명인 사건을 \\(n=5\\), \\(p=0.60\\)인 이항분포로 나타냈다.
2. (a) 세 명을 고르는 열 가지 경우를 모두 넣어 확률 \\(0.3456\\)을 구했다.
3. (b) 기대되는 성공 수 \\(120\\)과 실패 수 \\(80\\)이 모두 \\(10\\)보다 크므로 정규분포에 가깝다고 설명했다.
4. (b) 표본비율의 평균 \\(0.60\\)과 표준편차 \\(0.03464\\)를 구했다.
5. (c)(i) 모비율에 대한 일표본 \\(z\\) 신뢰구간이라고 방법을 밝혔다.
6. (c)(ii) 무작위 표본이고 \\(200\\)명이 등록자 전체의 \\(10\\%\\)보다 적다는 것을 확인했다.
7. (c)(ii) 설문에서 관측한 성공 수 \\(130\\)과 실패 수 \\(70\\)이 모두 \\(10\\)보다 큼을 확인했다.
8. (d)(i) 표본비율로 표준오차를 구해 신뢰구간 \\((0.584,0.716)\\)을 구했다.
9. (d)(ii) 등록자 전체의 비율이 이 구간에 있다고 \\(95\\%\\) 신뢰한다고 상황에 맞게 해석했다.
10. (e) 구간에 \\(0.60\\)과 그보다 작은 값이 들어 있으므로 \\(60\\%\\)를 넘는다는 설득력 있는 근거가 없다고 썼다.

해석
어느 축제에 \\(10{,}000\\)명이 등록했다. 기획자는 개인 컵을 가져올 사람의 비율을 계획 단계에서 \\(0.60\\)으로 잡는다. (a)와 (b)에서는 등록자들의 응답이 서로 독립이고, 저마다 컵을 가져올 예정일 확률이 \\(0.60\\)이라고 가정한다. (c)부터 (e)까지는 등록자 \\(200\\)명의 단순무작위표본을 쓰며, 이 중 \\(130\\)명이 개인 컵을 가져오겠다고 답했다. 계산마다 답에 이르는 풀이를 보여라.
주어진 정보를 이용해 (a)부터 (e)까지 답하라. 소문항이 있으면 답에 기호를 적는다.
(a) 서로 독립인 다섯 명 중 정확히 세 명이 컵을 가져올 예정일 확률을 계산하라.
(b) 계획 단계의 모형에서 크기가 \\(200\\)인 표본의 표본비율이 따르는 표집분포의 모양, 평균, 표준편차를 설명하라. 모양에는 근거를 대라.
(c) 기획자는 설문으로 등록자 전체 중 개인 컵을 가져올 예정인 사람의 비율을 추정하려 한다.
(i) 알맞은 추론 방법을 밝혀라.
(ii) 그 추론 방법의 조건이 충족됨을 보여라.
(d) (c)(i)에서 밝힌 방법을 쓴다.
(i) \\(95\\%\\) 신뢰구간을 계산하라. 답에 이르는 풀이를 보여라.
(ii) 구간을 상황에 맞게 해석하라.
(e) 기획자는 등록자 전체의 \\(60\\%\\)가 넘는 사람이 개인 컵을 가져올 예정이라고 주장한다. 구간을 바탕으로 이 주장을 뒷받침하는 설득력 있는 통계적 근거가 있는지 판단하고 까닭을 설명하라.', 46, NULL);
