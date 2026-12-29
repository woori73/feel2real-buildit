-- AP 거시경제 실전 1회(객관식 60 + 서술형 3). 문항은 모두 새로 썼다. 만든 곳: ops/testprep-ap
INSERT INTO tp_exams (exam_code, kind, title, subtitle, description, difficulty, time_limit_sec, status, created_by)
VALUES ('TP-AP-MACRO-01', 'AP', 'AP Macroeconomics Practice 1', '60 multiple choice · 3 free response · 2 h 10 min', '실제 AP 거시경제처럼 객관식 60문항(70분)과 서술형 3문항(60분)을 봅니다. 그래프는 화면에 그리거나 종이에 써서 사진으로 냅니다. 제출하면 서술형을 항목별로 채점합니다.', NULL, 7800, 'PUBLISHED', NULL);
SET @ap = (SELECT exam_id FROM tp_exams WHERE exam_code = 'TP-AP-MACRO-01');

INSERT INTO tp_questions (exam_id, section, task_type, prompt, body_text, audio_mode, choices_json, answer_key, auto_score, explanation, order_no, ko_help_json) VALUES
(@ap, 'MC', 'AP_MACRO_MC', 'A city has enough volunteers to build both a trail and a garden but only enough land for one of them. Which of the following does this situation illustrate?', NULL, 'NONE', '["Inefficiency", "Specialization", "A market surplus", "Scarcity", "Economic growth"]', 'D', 1, '정답 (D) Scarcity
근거: only enough land for one of them (둘 중 하나만 만들 수 있는 땅)
풀이: 자원봉사자가 충분해도 땅은 산책로와 정원 중 하나를 만들 만큼만 있다. 이렇게 원하는 용도에 비해 자원이 한정된 상태를 희소성이라고 한다. 희소성 때문에 도시는 땅을 어디에 쓸지 선택해야 한다.
오답 풀이
(A) 비효율은 가진 자원을 다 쓰지 않거나 잘못 써서 더 만들 수 있는데도 못 만드는 상태다. 여기서는 땅 자체가 모자란다.
(B) 특화는 한 사람이나 지역이 특정한 일에 집중해 생산하는 것이다. 도시가 어느 하나를 전문으로 맡는다는 내용은 없다.
(C) 초과공급은 시장 가격에서 팔려는 양이 사려는 양보다 많은 상태다. 이 사례에는 가격도 거래도 나오지 않는다.
(E) 경제 성장은 생산 능력이 커지는 것이다. 도시의 땅이 늘었다는 말은 없고, 있는 땅으로 둘 다 만들 수 없다는 문제만 있다.
[어휘] volunteer 자원봉사자, scarcity 희소성, specialization 특화', 1, '{"translation": "도시에 산책로와 정원을 모두 만들 자원봉사자는 충분하지만 땅은 둘 중 하나를 만들 만큼만 있다. 이 상황이 보여 주는 것은?\\n(A) 비효율\\n(B) 특화\\n(C) 시장의 초과공급\\n(D) 희소성\\n(E) 경제 성장", "vocab": [["volunteer", "자원봉사자"], ["scarcity", "희소성"], ["specialization", "특화"]], "solution": "자원봉사자가 충분해도 땅은 산책로와 정원 중 하나를 만들 만큼만 있다. 이렇게 원하는 용도에 비해 자원이 한정된 상태를 희소성이라고 한다. 희소성 때문에 도시는 땅을 어디에 쓸지 선택해야 한다.", "strategy": "1. 원하는 용도를 나열한다.\\n2. 동시에 충족할 수 없는 자원을 표시한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'A machinist has left one job and is interviewing for similar openings. How should the machinist be classified?', NULL, 'NONE', '["Not in the labor force", "Structurally unemployed", "Cyclically unemployed", "Frictionally unemployed", "Seasonally unemployed"]', 'D', 1, '정답 (D) Frictionally unemployed
근거: interviewing for similar openings (비슷한 일자리에 면접을 보는 중)
풀이: 비슷한 기술을 요구하는 일자리가 있고 기계공도 면접을 보며 직장을 찾고 있다. 이렇게 일자리와 근로자가 서로를 찾는 데 시간이 걸려 생기는 실업을 마찰적 실업이라고 한다.
오답 풀이
(A) 현재 직장이 없다는 점만 보았다. 비경제활동인구는 일자리를 찾지 않는 사람인데, 이 기계공은 면접을 보며 구직 중이므로 경제활동인구에 속한다.
(B) 기계공의 기술을 요구하는 비슷한 빈자리가 있어 숙련이 쓸모없어진 상황과 거리가 멀다.
(C) 개인이 일자리를 옮긴다는 사실에서 경제 전반의 지출 감소를 추론할 근거는 없다.
(E) 기계공의 일감이 특정 계절에만 반복적으로 줄어든다는 단서가 있어야 한다.
[어휘] interview 면접을 보다, opening 빈 일자리, labor force 경제활동인구, frictionally unemployed 마찰적 실업 상태인', 2, '{"translation": "기계공이 직장을 그만두고 비슷한 일자리에 면접을 보고 있다. 이 기계공은 어떻게 분류되는가?\\n(A) 비경제활동인구\\n(B) 구조적 실업자\\n(C) 경기적 실업자\\n(D) 마찰적 실업자\\n(E) 계절적 실업자", "vocab": [["interview", "면접을 보다"], ["opening", "빈 일자리"], ["labor force", "경제활동인구"], ["frictionally unemployed", "마찰적 실업 상태인"]], "solution": "비슷한 기술을 요구하는 일자리가 있고 기계공도 면접을 보며 직장을 찾고 있다. 이렇게 일자리와 근로자가 서로를 찾는 데 시간이 걸려 생기는 실업을 마찰적 실업이라고 한다.", "strategy": "1. 구직 활동 유무를 살핀다.\\n2. 일자리를 구하는 데 시간이 드는 원인을 찾는다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'A shop lists its repair charges in crowns so that customers can compare the prices of its services. Which function of money does this illustrate?', NULL, 'NONE', '["Collateral", "Medium of exchange", "Source of interest", "Store of value", "Unit of account"]', 'E', 1, '정답 (E) Unit of account
근거: compare the prices of its services (서비스의 가격을 비교)
풀이: 수리료를 모두 크라운으로 표시하면 고객이 서비스의 가격을 서로 비교할 수 있다. 이렇게 화폐가 가치를 재는 단위로 쓰이는 것이 가치 척도 기능이다. 실제로 대금을 내거나 나중에 쓰려고 화폐를 보관한 사례는 아니다.
오답 풀이
(A) 고객이 빚을 갚지 못할 때 넘겨줄 자산을 맡긴 일이 없으므로 담보 기능과 무관하다.
(B) 가격표를 보고 비교하는 단계와 실제로 수리비를 화폐로 건네는 단계를 혼동했다.
(C) 수리 요금을 표시하는 것만으로 고객이나 수리점에 이자가 발생하지 않는다.
(D) 오늘 받은 크라운을 미래에 쓰려고 보관했다면 해당하지만 사례에는 보유 기간이 없다.
[어휘] charges 요금, unit of account 가치 척도', 3, '{"translation": "수리점은 고객이 서비스의 가격을 비교할 수 있도록 수리료를 크라운 단위로 적어 둔다. 이는 화폐의 어떤 기능을 보여 주는가?\\n(A) 담보\\n(B) 교환 매개\\n(C) 이자 수입원\\n(D) 가치 저장\\n(E) 가치 척도", "vocab": [["charges", "요금"], ["unit of account", "가치 척도"]], "solution": "수리료를 모두 크라운으로 표시하면 고객이 서비스의 가격을 서로 비교할 수 있다. 이렇게 화폐가 가치를 재는 단위로 쓰이는 것이 가치 척도 기능이다. 실제로 대금을 내거나 나중에 쓰려고 화폐를 보관한 사례는 아니다.", "strategy": "1. 표시와 결제 중 실제 행동을 찾는다.\\n2. 시간을 넘겨 구매력을 보관했는지 본다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'What is Norvale’s GDP in billions of dollars?', 'The table shows figures published by Norvale’s statistics office. All values are in billions of dollars. Spending by households, firms, and the government already includes imported goods.
|Category|Amount|Notes|
|Households|340|Consumer purchases only|
|Firms|85|Gross private investment|
|Public disbursements|135|Includes 30 in transfers|
|Shipments abroad|52|Exports only|
|Foreign content|62|Imports only|', 'NONE', '["520", "530", "550", "582", "644"]', 'A', 1, '정답 (A) 520
근거: 340 + 85 + 105 + 52 − 62 (최종 지출에 순수출 반영)
풀이: 정부 지급액에서 이전지출을 빼면 정부 구매는 135−30=105이다. 소비와 투자에 정부 구매와 순수출을 더한 340+85+105+52−62=520이 국내총생산이다.
오답 풀이
(B) 소비와 투자와 정부 구매의 합 530에서 수입 초과액 10을 조정하지 않았다.
(C) 520에 이전지출 30을 더한 값이다. 정부가 현금을 이전할 때 새 서비스를 구입한 것은 아니다.
(D) 수출을 포함한 582에는 아직 외국에서 생산된 물품의 가치 62가 남아 있다.
(E) 수입 62까지 더해 644가 됐다. 국내 지출에 섞인 외국 생산분을 빼려면 부호를 바꿔야 한다.
[어휘] disbursements 지급액, transfers 이전지출', 4, '{"translation": "자료 해석\\n표는 노베일 통계청이 발표한 수치다. 단위는 십억 달러다. 가계, 기업, 정부의 지출에는 수입품이 이미 포함되어 있다.\\n|항목|금액|비고|\\n|가계|340|소비 지출만|\\n|기업|85|민간 총투자|\\n|정부 지급|135|이전지출 30 포함|\\n|국외 출하|52|수출만|\\n|외국산 포함액|62|수입만|\\n\\n노베일의 GDP는 십억 달러 단위로 얼마인가?\\n(A) 520\\n(B) 530\\n(C) 550\\n(D) 582\\n(E) 644", "vocab": [["disbursements", "지급액"], ["transfers", "이전지출"]], "solution": "정부 지급액에서 이전지출을 빼면 정부 구매는 135−30=105이다. 소비와 투자에 정부 구매와 순수출을 더한 340+85+105+52−62=520이 국내총생산이다.", "strategy": "1. 최종 생산과 연결된 항목을 고른다.\\n2. 국내 생산이 아닌 지출을 조정한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'A revised report adds $12 billion of imported furniture to both consumption and imports. By how many billions of dollars will GDP change?', 'The table shows figures published by Norvale’s statistics office. All values are in billions of dollars. Spending by households, firms, and the government already includes imported goods.
|Category|Amount|Notes|
|Households|340|Consumer purchases only|
|Firms|85|Gross private investment|
|Public disbursements|135|Includes 30 in transfers|
|Shipments abroad|52|Exports only|
|Foreign content|62|Imports only|', 'NONE', '["−24", "−12", "0", "12", "24"]', 'C', 1, '정답 (C) 0
근거: both consumption and imports (소비와 수입 양쪽을 수정)
풀이: 소비는 12 증가하지만 수입도 12 증가해 순수출은 같은 크기로 감소한다. 지출법의 두 효과는 +12−12=0으로 상쇄되며 국내에서 새로 생산한 재화도 없다.
오답 풀이
(A) 소비 증가분까지 음수로 처리했다. 가구 구입액은 소비 항목에서는 플러스로 기록된다.
(B) 순수출이 120억 달러 감소한 것만 보았다. 소비도 120억 달러 증가했으므로 두 변화를 함께 더해야 한다.
(D) 국내 업체가 만든 가구일 때 가능한 증가분이다. 이 가구는 생산 장소가 해외다.
(E) 두 항목이 함께 커져도 지출식에서 수입에는 음의 부호가 붙으므로 12를 두 번 더할 수 없다.
[어휘] imported furniture 수입 가구, consumption 소비', 5, '{"translation": "수정 보고서에서 수입 가구 120억 달러를 소비와 수입에 각각 더했다. GDP는 십억 달러 단위로 얼마나 변하는가?\\n(A) −24\\n(B) −12\\n(C) 0\\n(D) 12\\n(E) 24", "vocab": [["imported furniture", "수입 가구"], ["consumption", "소비"]], "solution": "소비는 12 증가하지만 수입도 12 증가해 순수출은 같은 크기로 감소한다. 지출법의 두 효과는 +12−12=0으로 상쇄되며 국내에서 새로 생산한 재화도 없다.", "strategy": "1. 변화한 항목을 지출식에 표시한다.\\n2. 새 총액 대신 변화분만 합해 본다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Which of the following government budget items normally increases during a recession without new legislation?', NULL, 'NONE', '["Personal income tax revenue", "Unemployment benefits", "Defense purchases", "Highway construction purchases", "Corporate income tax revenue"]', 'B', 1, '정답 (B) Unemployment benefits
근거: during a recession without new legislation (새 입법 없이 침체 때 자동으로)
풀이: 기존 제도에서 실업자가 늘면 급여 요건을 충족하는 사람이 늘어난다. 매번 의회의 별도 결정을 거치지 않고 소득 하락을 완화하는 자동 안정화 장치의 사례다.
오답 풀이
(A) 침체로 가계의 소득이 줄면 같은 세율에서도 개인소득세 수입은 감소한다. 저절로 변한다는 점은 맞지만 방향이 반대다.
(C) 국방 구매의 규모는 의회가 정한 예산에 따른다. 실업자가 늘었다고 해서 저절로 증가하지 않는다.
(D) 고속도로를 더 지으려면 예산을 새로 의결해야 한다. 경기에 따라 자동으로 움직이는 항목이 아니다.
(E) 침체로 기업의 이윤이 줄면 법인세 수입은 감소한다. 이 항목도 저절로 변하지만 증가하는 쪽이 아니다.
[어휘] recession 경기 침체, legislation 법률 제정, unemployment benefits 실업 급여', 6, '{"translation": "경기 침체 때 새 법률을 만들지 않아도 보통 증가하는 정부 예산 항목은?\\n(A) 개인소득세 수입\\n(B) 실업 급여\\n(C) 국방 구매\\n(D) 고속도로 건설 구매\\n(E) 법인세 수입", "vocab": [["recession", "경기 침체"], ["legislation", "법률 제정"], ["unemployment benefits", "실업 급여"]], "solution": "기존 제도에서 실업자가 늘면 급여 요건을 충족하는 사람이 늘어난다. 매번 의회의 별도 결정을 거치지 않고 소득 하락을 완화하는 자동 안정화 장치의 사례다.", "strategy": "1. 새로운 의결이 있는 선택지를 가른다.\\n2. 침체기에 지급 대상이 어떻게 변하는지 본다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Which of the following assets represents ownership in a corporation?', NULL, 'NONE', '["Demand deposit", "Certificate of deposit", "Common stock", "Corporate bond", "Treasury bill"]', 'C', 1, '정답 (C) Common stock
근거: ownership in a corporation (주식회사의 소유 지분)
풀이: 보통주 보유자는 기업의 소유권 일부를 가지며 기업 성과에 따라 배당과 자본 이득을 얻을 수 있다. 채권 보유자는 원리금 상환을 청구하는 채권자다.
오답 풀이
(A) 인출을 요구할 수 있는 예금주는 은행이 맡아 둔 돈을 돌려받을 권리만 갖는다.
(B) 예금증서 만기에 원리금을 받을 권리로는 해당 은행의 주주 의결권을 행사할 수 없다.
(D) 기업이 발행했다는 점은 같지만 회사채 투자자는 주주에게 분배될 잔여 재산의 소유자가 아니다.
(E) 단기 국채는 정부가 상환하는 증권이므로 발행 주체부터 기업과 다르다.
[어휘] common stock 보통주, corporate bond 회사채', 7, '{"translation": "다음 자산 중 주식회사의 소유 지분을 나타내는 것은?\\n(A) 요구불예금\\n(B) 예금증서\\n(C) 보통주\\n(D) 회사채\\n(E) 단기 국채", "vocab": [["common stock", "보통주"], ["corporate bond", "회사채"]], "solution": "보통주 보유자는 기업의 소유권 일부를 가지며 기업 성과에 따라 배당과 자본 이득을 얻을 수 있다. 채권 보유자는 원리금 상환을 청구하는 채권자다.", "strategy": "1. 증권을 누가 발행하는지 확인한다.\\n2. 지분과 상환 청구권을 구분한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Which of the following best describes the difference between nominal GDP and real GDP?', NULL, 'NONE', '["Nominal GDP includes only final goods, and real GDP also includes intermediate goods.", "Nominal GDP includes exports, and real GDP excludes them.", "Nominal GDP is adjusted for population, and real GDP is not.", "Nominal GDP is measured in current prices, and real GDP is measured in constant prices.", "Nominal GDP measures income, and real GDP measures wealth."]', 'D', 1, '정답 (D) Nominal GDP is measured in current prices, and real GDP is measured in constant prices.
근거: nominal GDP and real GDP (명목 GDP와 실질 GDP)
풀이: 명목 GDP는 그해에 생산한 것을 그해의 가격으로 계산한다. 그래서 생산량이 그대로여도 물가가 오르면 증가한다. 실질 GDP는 기준이 되는 해의 고정된 가격으로 계산하므로 생산량의 변화만 보여 준다.
오답 풀이
(A) 중간재는 어느 쪽에도 따로 넣지 않는다. 최종재의 가격에 이미 들어 있어서 다시 더하면 중복 계산이 된다.
(B) 수출은 국내에서 생산한 것이므로 두 GDP에 모두 들어간다. 두 값은 포함하는 품목이 아니라 쓰는 가격이 다르다.
(C) 인구로 나눈 값은 1인당 GDP다. 명목 GDP는 인구를 고려하지 않은 나라 전체의 합계다.
(E) 부는 어느 시점까지 쌓인 재산이다. 두 GDP는 모두 일정 기간에 생산한 가치를 재며 재산의 크기를 재지 않는다.
[어휘] nominal GDP 명목 GDP, real GDP 실질 GDP, constant prices 고정된 가격, intermediate goods 중간재', 8, '{"translation": "명목 GDP와 실질 GDP의 차이를 가장 잘 설명한 것은?\\n(A) 명목 GDP는 최종재만 포함하고 실질 GDP는 중간재도 포함한다.\\n(B) 명목 GDP는 수출을 포함하고 실질 GDP는 수출을 제외한다.\\n(C) 명목 GDP는 인구를 반영해 조정하고 실질 GDP는 그렇지 않다.\\n(D) 명목 GDP는 현재 가격으로, 실질 GDP는 고정된 가격으로 측정한다.\\n(E) 명목 GDP는 소득을, 실질 GDP는 부를 측정한다.", "vocab": [["nominal GDP", "명목 GDP"], ["real GDP", "실질 GDP"], ["constant prices", "고정된 가격"], ["intermediate goods", "중간재"]], "solution": "명목 GDP는 그해에 생산한 것을 그해의 가격으로 계산한다. 그래서 생산량이 그대로여도 물가가 오르면 증가한다. 실질 GDP는 기준이 되는 해의 고정된 가격으로 계산하므로 생산량의 변화만 보여 준다.", "strategy": "1. 두 지표가 무엇을 세는지 먼저 비교한다.\\n2. 가격이 올랐을 때 각 값이 어떻게 되는지 생각한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Which of the following describes point R relative to curve A?', 'The graph shows a country’s production possibilities curve, A, for tools and rice.

[[img:/testprep/img/ap_macro01_p.svg]]', 'NONE', '["Attainable but inefficient", "Unattainable", "Efficient", "The maximum output of rice", "The maximum output of tools"]', 'A', 1, '정답 (A) Attainable but inefficient
근거: 그래프: R은 곡선 A의 안쪽에 있음
풀이: 점 R은 실선 A의 안에 있다. 도구 생산을 줄이지 않고 쌀을 더 생산할 수 있는 조합이 존재하므로 자원을 전부 효율적으로 사용한 상태가 아니다.
오답 풀이
(B) 현재의 경계를 넘어야 불가능한 조합이다. R에서 위쪽으로 움직여도 실선까지 여유가 있다.
(C) 효율적인 점은 곡선 위에 있어야 한다. T에서는 도구를 R과 같은 양만큼 만들면서 쌀을 더 생산하므로 R에는 생산할 여력이 남아 있다.
(D) T는 도구를 R과 같은 양만큼 만들면서 쌀을 더 생산한다. 따라서 R의 쌀 생산량은 최대가 아니다.
(E) 도구 생산의 최대치는 세로축의 위쪽에서 읽는다. R은 그보다 낮은 위치에 있다.
[어휘] production possibilities curve 생산가능곡선, attainable 달성 가능한, inefficient 비효율적인', 9, '{"translation": "자료 해석\\n그래프는 한 나라의 도구와 쌀 생산가능곡선 A를 나타낸다.\\n\\n곡선 A를 기준으로 점 R은 어떤 상태인가?\\n(A) 달성 가능하지만 비효율적\\n(B) 달성 불가능\\n(C) 효율적\\n(D) 쌀의 최대 생산량\\n(E) 도구의 최대 생산량", "vocab": [["production possibilities curve", "생산가능곡선"], ["attainable", "달성 가능한"], ["inefficient", "비효율적인"]], "solution": "점 R은 실선 A의 안에 있다. 도구 생산을 줄이지 않고 쌀을 더 생산할 수 있는 조합이 존재하므로 자원을 전부 효율적으로 사용한 상태가 아니다.", "strategy": "1. 비교 기준 곡선을 정한다.\\n2. 다른 산출의 희생 없이 증산할 수 있는지 본다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Which of the following can be concluded from the graph about Merin’s economy?', 'The graph shows the economy of Merin, which is currently at point E.

[[img:/testprep/img/ap_macro01_d.svg]]', 'NONE', '["The economy has no output gap.", "The economy has a recessionary gap.", "The government must be running a budget surplus.", "The economy has an inflationary gap.", "Imports must exceed exports."]', 'D', 1, '정답 (D) The economy has an inflationary gap.
근거: 그래프: E의 산출 Y1이 YF보다 오른쪽에 있음
풀이: E의 실제 산출 Y1은 장기 총공급곡선이 나타내는 완전고용 산출 YF보다 많다. 실제 산출이 완전고용 산출보다 많은 상태이므로 인플레이션 갭이 있다.
오답 풀이
(A) 산출 갭이 없으려면 E를 지나는 수직선과 표시된 장기 총공급곡선이 같은 곳에 있어야 한다.
(B) 불황으로 생산이 부족하면 E가 표시된 잠재 산출의 왼쪽에 있어야 하는데 그림은 반대다.
(C) 생산이 활발해 세수가 늘 수 있어도 정부의 지출액을 모르므로 흑자까지 확정할 수 없다.
(E) 국내 산출이 잠재 수준을 넘는다는 사실로는 교역 상대의 구매액이나 자국 수입액이 정해지지 않는다.
[어휘] inflationary gap 인플레이션 갭, budget surplus 재정 흑자', 10, '{"translation": "자료 해석\\n그래프는 메린의 경제를 나타내며 현재 E점에 있다.\\n\\n그래프를 보고 메린의 경제에 대해 내릴 수 있는 결론은?\\n(A) 산출 갭이 없다.\\n(B) 경기침체 갭이 있다.\\n(C) 정부 재정은 반드시 흑자다.\\n(D) 인플레이션 갭이 있다.\\n(E) 수입이 반드시 수출을 초과한다.", "vocab": [["inflationary gap", "인플레이션 갭"], ["budget surplus", "재정 흑자"]], "solution": "E의 실제 산출 Y1은 장기 총공급곡선이 나타내는 완전고용 산출 YF보다 많다. 실제 산출이 완전고용 산출보다 많은 상태이므로 인플레이션 갭이 있다.", "strategy": "1. 단기 균형의 위치를 표시한다.\\n2. 장기 총공급곡선과의 좌우 관계를 본다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Assume that there is no policy action and that aggregate demand does not change. As wages adjust and the economy returns to long-run equilibrium, what will happen to the price level and real GDP?', 'The graph shows the economy of Merin, which is currently at point E.

[[img:/testprep/img/ap_macro01_d.svg]]', 'NONE', '["Neither the price level nor real GDP will change.", "The price level will increase, and real GDP will decrease.", "The price level will decrease, and real GDP will increase.", "Both the price level and real GDP will increase.", "Both the price level and real GDP will decrease."]', 'B', 1, '정답 (B) The price level will increase, and real GDP will decrease.
근거: wages adjust and the economy returns to long-run equilibrium (임금 조정으로 장기 균형 회복)
풀이: 생산이 잠재 수준보다 높은 상태에서는 노동 확보 경쟁으로 임금이 오른다. 생산비 상승으로 단기 총공급이 왼쪽으로 이동하면서 물가는 상승하고 실질 GDP는 감소한다.
오답 풀이
(A) 두 값이 그대로이면 과도한 산출이 해소되지 않아 장기 균형에 도달하지 못한다.
(C) 원가 절감에 따른 공급 증가라면 가능하지만 노동시장이 빠듯할 때는 임금 인상 압력이 생긴다.
(D) 물가와 산출이 함께 오르는 수요 확대라면 원래 있던 인플레이션 갭이 더 커진다.
(E) 두 좌표가 함께 작아지려면 총수요가 감소해야 한다. 지문은 수요 조건을 고정했다.
[어휘] wages 임금, real GDP 실질 국내총생산', 11, '{"translation": "정책 대응이 없고 총수요도 변하지 않는다고 하자. 임금이 조정되어 경제가 장기 균형으로 돌아가면 물가수준과 실질 GDP는 어떻게 되는가?\\n(A) 물가수준과 실질 GDP 모두 변하지 않는다.\\n(B) 물가수준은 상승하고 실질 GDP는 감소한다.\\n(C) 물가수준은 하락하고 실질 GDP는 증가한다.\\n(D) 물가수준은 상승하고 실질 GDP는 증가한다.\\n(E) 물가수준은 하락하고 실질 GDP는 감소한다.", "vocab": [["wages", "임금"], ["real GDP", "실질 국내총생산"]], "solution": "생산이 잠재 수준보다 높은 상태에서는 노동 확보 경쟁으로 임금이 오른다. 생산비 상승으로 단기 총공급이 왼쪽으로 이동하면서 물가는 상승하고 실질 GDP는 감소한다.", "strategy": "1. 산출 갭으로 임금 압력을 정한다.\\n2. 임금 변화를 생산비와 연결한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Which of the following changes could increase measured GDP even though the amount of care children receive does not change?', NULL, 'NONE', '["Selling a used stroller privately", "Providing the same unpaid care at night", "Trading unpaid chores between two adults in the same family", "Transferring savings to a child", "Replacing unpaid family care with paid local care"]', 'E', 1, '정답 (E) Replacing unpaid family care with paid local care
근거: unpaid family care with paid local care (무급 돌봄을 유급으로 대체)
풀이: 가정 안에서 무급으로 제공하는 돌봄은 일반적으로 시장 생산에 포함되지 않는다. 같은 시간을 유급 서비스로 구입하면 거래 가격으로 평가되어 측정 GDP가 증가한다.
오답 풀이
(A) 유모차 소유자만 바뀌는 사적 중고 거래에는 올해 생산한 유모차가 없다.
(B) 밤으로 시간을 바꿔도 무보수 가사 활동에 시장 거래가 새로 생기지는 않는다.
(C) 가족끼리 집안일의 담당만 바꾼 것이다. 가정 안에서 스스로 하는 무급 서비스는 시장에서 거래되지 않아 GDP에 포함되지 않는다.
(D) 자녀에게 저축액의 소유권을 넘긴 것은 현재의 돌봄 서비스를 구입한 대가가 아니다.
[어휘] unpaid 무급의, care 돌봄', 12, '{"translation": "아이들이 받는 돌봄의 양은 그대로인데 측정된 GDP가 증가할 수 있는 변화는?\\n(A) 중고 유모차 직거래\\n(B) 같은 무급 돌봄을 밤에 제공\\n(C) 한 가족의 두 어른이 무급 집안일을 서로 바꿔 맡음\\n(D) 자녀에게 예금 이전\\n(E) 가족의 무급 돌봄을 지역의 유급 돌봄으로 대체", "vocab": [["unpaid", "무급의"], ["care", "돌봄"]], "solution": "가정 안에서 무급으로 제공하는 돌봄은 일반적으로 시장 생산에 포함되지 않는다. 같은 시간을 유급 서비스로 구입하면 거래 가격으로 평가되어 측정 GDP가 증가한다.", "strategy": "1. 활동량이 바뀌었는지 살핀다.\\n2. 측정되는 시장 거래 여부를 비교한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'A loan has a nominal interest rate of 9 percent. The actual inflation rate is 6 percent. What is the approximate real interest rate earned on the loan?', NULL, 'NONE', '["−3%", "3%", "6%", "9%", "15%"]', 'B', 1, '정답 (B) 3%
근거: 9 percent, 6 percent (명목 이자율과 실제 물가 상승률)
풀이: 실질 이자율은 명목 이자율에서 실제 물가 상승률을 뺀 값에 가깝다. 따라서 9%−6%=3%다. 물가가 오른 만큼을 빼고도 구매력이 약 3% 늘어난다.
오답 풀이
(A) 상환액 증가율이 물가 상승률을 넘는데도 차감 순서를 거꾸로 두어 음수가 나왔다.
(C) 물가가 오른 비율은 대출 수익의 구매력을 깎는 부분이지 남은 수익률 자체가 아니다.
(D) 계약서에 적힌 이자율만 보고 물가가 오른 만큼 원리금의 구매력이 줄어든 사실을 빠뜨렸다.
(E) 이자를 받은 뒤 같은 물건을 더 비싸게 사야 하므로 물가 상승률을 수익에 더하면 과대평가된다.
[어휘] nominal interest rate 명목 이자율, actual inflation rate 실제 물가 상승률', 13, '{"translation": "어떤 대출의 명목 이자율은 9%이고 실제 물가 상승률은 6%다. 이 대출에서 얻은 실질 이자율은 약 얼마인가?\\n(A) −3%\\n(B) 3%\\n(C) 6%\\n(D) 9%\\n(E) 15%", "vocab": [["nominal interest rate", "명목 이자율"], ["actual inflation rate", "실제 물가 상승률"]], "solution": "실질 이자율은 명목 이자율에서 실제 물가 상승률을 뺀 값에 가깝다. 따라서 9%−6%=3%다. 물가가 오른 만큼을 빼고도 구매력이 약 3% 늘어난다.", "strategy": "1. 예상한 물가 상승률과 실제 물가 상승률 중 무엇이 주어졌는지 확인한다.\\n2. 명목 이자율에서 그 물가 상승률을 뺀다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Which of the following is a stock variable, measured at a point in time rather than over a period of time?', NULL, 'NONE', '["Outstanding government debt", "Annual public investment", "Monthly exports", "Quarterly budget deficit", "Annual tax receipts"]', 'A', 1, '정답 (A) Outstanding government debt
근거: at a point in time (특정 시점 기준)
풀이: 저량은 한 시점에서 재는 값이고 유량은 일정 기간 동안 재는 값이다. 정부 부채 잔액은 기준일 현재 갚지 않은 빚이 얼마인지 나타내므로 저량이다. 재정 적자나 조세 수입은 기간을 정해야 잴 수 있는 유량이다.
오답 풀이
(B) 한 해에 집행한 투자액과 연말에 남은 공공 자본 전체의 가치를 혼동했다.
(C) 수출액은 한 달 동안 국경을 넘어 판매된 상품과 서비스 가치를 누적해야 구한다.
(D) 분기 중 지출이 세입을 초과한 규모와 분기 말까지 누적된 채무를 구별해야 한다.
(E) 조세 수입은 한 해 동안 걷은 금액처럼 기간을 정해야 잴 수 있는 유량이다. 저량은 한 시점의 양이다.
[어휘] stock 저량, outstanding government debt 미상환 정부 부채', 14, '{"translation": "일정 기간이 아니라 한 시점에서 측정하는 저량 변수는?\\n(A) 정부 부채 잔액\\n(B) 연간 공공 투자\\n(C) 월간 수출액\\n(D) 분기 재정 적자\\n(E) 연간 조세 수입", "vocab": [["stock", "저량"], ["outstanding government debt", "미상환 정부 부채"]], "solution": "저량은 한 시점에서 재는 값이고 유량은 일정 기간 동안 재는 값이다. 정부 부채 잔액은 기준일 현재 갚지 않은 빚이 얼마인지 나타내므로 저량이다. 재정 적자나 조세 수입은 기간을 정해야 잴 수 있는 유량이다.", "strategy": "1. 기준일만으로 측정이 가능한지 본다.\\n2. 기간을 꼭 정해야 하는 값은 따로 묶는다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'If market interest rates rise, what will happen to the price and the yield to maturity of a previously issued bond that makes fixed payments and has no default risk?', NULL, 'NONE', '["Both the bond price and the yield will increase.", "The bond price will increase, and the yield will decrease.", "Neither the bond price nor the yield will change.", "Both the bond price and the yield will decrease.", "The bond price will decrease, and the yield will increase."]', 'E', 1, '정답 (E) The bond price will decrease, and the yield will increase.
근거: previously issued bond that makes fixed payments (지급액이 고정된 기존 채권)
풀이: 고정된 미래 지급액을 더 높은 금리로 할인하므로 현재 가격이 낮아진다. 같은 지급액을 더 낮은 가격에 구입할 수 있어 만기까지 보유하는 사람의 수익률은 오른다.
오답 풀이
(A) 가격과 수익률이 함께 상승할 수는 없다. 받을 금액이 고정된 채권을 더 비싸게 사면 만기수익률은 하락한다.
(B) 채권 가격 상승과 수익률 하락은 시장 금리가 내려갈 때 나타나는 조합이다.
(C) 지급액이 고정된 것을 유통 가격까지 고정된 것으로 보았다. 채권은 만기 전에 다른 가격에 거래된다.
(D) 싼값에 사서 같은 액수를 상환받으면 투자 원금당 수익은 더 커지므로 수익률 하락과 맞지 않는다.
[어휘] bond 채권, yield to maturity 만기수익률', 15, '{"translation": "시장 이자율이 상승하면, 지급액이 고정되어 있고 부도 위험이 없는 기존 채권의 가격과 만기수익률은 어떻게 되는가?\\n(A) 채권 가격과 수익률 모두 상승한다.\\n(B) 채권 가격은 상승하고 수익률은 하락한다.\\n(C) 채권 가격과 수익률 모두 변하지 않는다.\\n(D) 채권 가격과 수익률 모두 하락한다.\\n(E) 채권 가격은 하락하고 수익률은 상승한다.", "vocab": [["bond", "채권"], ["yield to maturity", "만기수익률"]], "solution": "고정된 미래 지급액을 더 높은 금리로 할인하므로 현재 가격이 낮아진다. 같은 지급액을 더 낮은 가격에 구입할 수 있어 만기까지 보유하는 사람의 수익률은 오른다.", "strategy": "1. 고정된 지급액과 변하는 매입 가격을 구별한다.\\n2. 시장 금리와 경쟁하려면 가격이 어떻게 바뀌는지 본다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'If the price index in the base year is 100, what is the price index for last year?', 'A price survey tracks one fixed market basket. Part of the basket is bought at a hill store and the rest at a river store. Each column shows the cost of the same items over time.
|Year|Hill store|River store|
|Base year|$140|$100|
|Last year|$165|$135|
|Current year|$159|$156|', 'NONE', '["25", "80", "105", "125", "131.25"]', 'D', 1, '정답 (D) 125
근거: $300 ÷ $240 (전년 비용을 기준년 비용과 비교)
풀이: 두 가게의 비용을 연도별로 합한다. 기준년은 140+100=240달러, 전년은 165+135=300달러다. 따라서 기준년을 100으로 두면 전년 지수는 300÷240×100=125다.
오답 풀이
(A) 기준년보다 오른 비율만 구했다. 물가지수는 기준값 100에서 출발한다.
(B) 비싸진 전년의 묶음을 분모에 두어 비용이 늘었는데도 지수가 100 밑으로 내려갔다.
(C) 315를 300으로 나눈 지수는 전년을 기준으로 본 금년 값이라 묻는 연도가 다르다.
(E) 315달러는 금년 자료이므로 이를 기준년과 비교하면 전년 이후의 상승까지 포함된다.
[어휘] basket 재화 묶음, price index 물가지수', 16, '{"translation": "자료 해석\\n한 물가 조사에서 고정된 재화 묶음의 비용을 조사한다. 묶음의 일부는 언덕 가게에서, 나머지는 강변 가게에서 산다. 각 열은 같은 품목의 비용을 연도별로 나타낸다.\\n|연도|언덕 가게|강변 가게|\\n|기준년|140달러|100달러|\\n|전년|165달러|135달러|\\n|금년|159달러|156달러|\\n\\n기준년을 100으로 할 때 전년의 물가지수는?\\n(A) 25\\n(B) 80\\n(C) 105\\n(D) 125\\n(E) 131.25", "vocab": [["basket", "재화 묶음"], ["price index", "물가지수"]], "solution": "두 가게의 비용을 연도별로 합한다. 기준년은 140+100=240달러, 전년은 165+135=300달러다. 따라서 기준년을 100으로 두면 전년 지수는 300÷240×100=125다.", "strategy": "1. 구하려는 연도를 먼저 표시한다.\\n2. 기준년 비용으로 나눈 뒤 기준값을 곱한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'What was the inflation rate from last year to the current year?', 'A price survey tracks one fixed market basket. Part of the basket is bought at a hill store and the rest at a river store. Each column shows the cost of the same items over time.
|Year|Hill store|River store|
|Base year|$140|$100|
|Last year|$165|$135|
|Current year|$159|$156|', 'NONE', '["5%", "6.25%", "15%", "25%", "31.25%"]', 'A', 1, '정답 (A) 5%
근거: from last year to the current year (전년에서 금년까지)
풀이: 전년 비용은 165+135=300달러, 금년 비용은 159+156=315달러다. 언덕 가게의 비용은 6달러 감소했지만 강변 가게의 비용은 21달러 증가했다. 전체 물가 상승률은 (315−300)÷300×100=5%다.
오답 풀이
(B) 비용 차액을 240으로 나누었다. 전년부터의 변화를 측정할 때 출발점은 300달러다.
(C) 15달러는 비용의 절대 증가액이라 이전 묶음 가격 대비 몇 퍼센트인지 알려 주지 않는다.
(D) 기준년 240달러에서 전년 300달러까지의 상승률이다. 문제는 그 다음인 전년에서 금년까지의 변화를 묻는다.
(E) 기준년과 금년을 직접 비교해 전년에 이미 발생한 상승까지 이번 기간에 넣었다.
[어휘] inflation rate 물가 상승률, current year 금년', 17, '{"translation": "전년에서 금년까지의 물가 상승률은?\\n(A) 5%\\n(B) 6.25%\\n(C) 15%\\n(D) 25%\\n(E) 31.25%", "vocab": [["inflation rate", "물가 상승률"], ["current year", "금년"]], "solution": "전년 비용은 165+135=300달러, 금년 비용은 159+156=315달러다. 언덕 가게의 비용은 6달러 감소했지만 강변 가게의 비용은 21달러 증가했다. 전체 물가 상승률은 (315−300)÷300×100=5%다.", "strategy": "1. 비교가 시작되는 해를 찾는다.\\n2. 늘어난 비용을 출발 연도 비용으로 나눈다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Which of the following best explains why better on-the-job training can increase potential GDP?', NULL, 'NONE', '["It increases the number of workers.", "It adds physical capital per worker.", "It builds human capital.", "It raises only nominal wages.", "It lowers the expected price level."]', 'C', 1, '정답 (C) It builds human capital.
근거: on-the-job training (직무 훈련)
풀이: 직무 훈련으로 쌓은 지식과 숙련을 인적 자본이라고 한다. 인적 자본이 늘면 같은 작업 시간에 더 많이 생산할 수 있다. 완전고용 상태에서 생산할 수 있는 실질 산출이 증가하므로 잠재 GDP가 커진다.
오답 풀이
(A) 훈련은 이미 일하는 사람의 숙련을 높인다. 일하는 사람의 수를 늘리는 것은 인구나 경제활동참가율의 변화다.
(B) 물적 자본은 기계와 건물처럼 사람이 만든 생산 도구다. 훈련으로 늘어나는 것은 사람이 익힌 기술이다.
(D) 임금만 오르고 숙련이 그대로라면 만들 수 있는 양은 변하지 않는다. 그것으로는 잠재 GDP의 증가를 설명할 수 없다.
(E) 예상 물가수준은 단기 총공급에 영향을 준다. 완전고용에서 생산할 수 있는 양인 잠재 GDP를 정하지는 않는다.
[어휘] on-the-job training 직무 훈련, human capital 인적 자본, physical capital 물적 자본', 18, '{"translation": "더 나은 직무 훈련이 잠재 GDP를 높일 수 있는 까닭을 가장 잘 설명하는 것은?\\n(A) 근로자 수를 늘린다.\\n(B) 근로자 1인당 물적 자본을 늘린다.\\n(C) 인적 자본을 쌓는다.\\n(D) 명목임금만 높인다.\\n(E) 예상 물가수준을 낮춘다.", "vocab": [["on-the-job training", "직무 훈련"], ["human capital", "인적 자본"], ["physical capital", "물적 자본"]], "solution": "직무 훈련으로 쌓은 지식과 숙련을 인적 자본이라고 한다. 인적 자본이 늘면 같은 작업 시간에 더 많이 생산할 수 있다. 완전고용 상태에서 생산할 수 있는 실질 산출이 증가하므로 잠재 GDP가 커진다.", "strategy": "1. 노동 시간과 시간당 산출을 나눈다.\\n2. 변화가 장기 생산 능력에 남는지 확인한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Which of the following could cause the shift shown in the graph?', 'A shock shifts the short-run aggregate supply curve from A to B. Aggregate demand does not change.

[[img:/testprep/img/ap_macro01_s.svg]]', 'NONE', '["Lower wage costs", "Higher labor productivity", "Higher imported fuel costs", "A surge in consumer confidence", "A fall in foreign spending on exports"]', 'C', 1, '정답 (C) Higher imported fuel costs
근거: short-run aggregate supply curve from A to B (단기 총공급곡선의 왼쪽 이동)
풀이: 단기 총공급이 왼쪽 위로 이동해 같은 생산량에 더 높은 물가가 필요하다. 수입 연료비 상승은 기업의 단위 생산비를 높여 그림과 같이 산출 감소와 물가 상승을 낳는다.
오답 풀이
(A) 임금이 낮아지면 생산비가 줄어 같은 산출을 더 낮은 물가에서도 공급한다. 단기 총공급곡선이 오른쪽으로 이동하므로 그림과 방향이 반대다.
(B) 한 시간에 더 많은 제품을 만들면 단위당 노동비용이 줄어든다. 단기 총공급곡선이 곡선 A보다 오른쪽으로 이동하므로 그림과 방향이 반대다.
(D) 소비자가 낙관하면 구매 계획이 달라지므로 움직이는 선은 그림에서 고정한 총수요다.
(E) 수출 주문이 줄어도 기업의 단위 생산비가 오른 것은 아니므로 표시된 공급 이동을 설명하지 못한다.
[어휘] aggregate demand 총수요, fuel costs 연료비, productivity 생산성', 19, '{"translation": "자료 해석\\n충격으로 단기 총공급곡선이 A에서 B로 이동한다. 총수요는 변하지 않는다.\\n\\n그래프에 나타난 이동을 일으킬 수 있는 것은?\\n(A) 임금 비용 하락\\n(B) 노동생산성 상승\\n(C) 수입 연료 비용 상승\\n(D) 소비자 신뢰 급등\\n(E) 해외의 수출품 지출 감소", "vocab": [["aggregate demand", "총수요"], ["fuel costs", "연료비"], ["productivity", "생산성"]], "solution": "단기 총공급이 왼쪽 위로 이동해 같은 생산량에 더 높은 물가가 필요하다. 수입 연료비 상승은 기업의 단위 생산비를 높여 그림과 같이 산출 감소와 물가 상승을 낳는다.", "strategy": "1. 어느 선이 이동했는지 찾는다.\\n2. 주어진 산출에서 필요한 가격을 비교한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'At the interest rate labeled iL, which of the following conditions exists in the money market?', 'The graph shows the money market in an economy with limited reserves.

[[img:/testprep/img/ap_macro01_m.svg]]', 'NONE', '["There is an excess demand for money.", "There is an excess demand for bonds.", "The money supply is greater than M1.", "The money market is in equilibrium.", "There is an excess supply of money."]', 'A', 1, '정답 (A) There is an excess demand for money.
근거: 그래프: iL이 균형 이자율 ie보다 낮음
풀이: 낮은 금리에서 보유하고자 하는 화폐량은 화폐수요곡선과 수평 안내선의 교점으로 읽는다. 이 수량은 수직 공급곡선 오른쪽이므로 보유 수요가 공급을 초과한다.
오답 풀이
(B) 화폐가 모자라면 사람들은 채권을 팔아 화폐를 마련하려고 한다. 그래서 채권은 수요가 아니라 공급이 넘친다.
(C) 화폐공급곡선 MS는 M1에 세운 수직선이다. 이자율이 iL이든 ie이든 공급량은 M1로 같다.
(D) 화폐시장의 균형은 두 곡선이 만나는 ie에서 이루어진다. iL은 그보다 낮아 사람들이 보유하려는 화폐량이 공급량보다 많다.
(E) 공급량이 더 큰 경우는 지정 금리가 균형보다 높아 화폐 보유를 줄이려 할 때다.
[어휘] limited reserves 제한적인 지급준비금, money market 화폐시장, excess demand 초과수요', 20, '{"translation": "자료 해석\\n그래프는 지급준비금이 제한적인 경제의 화폐시장을 나타낸다.\\n\\n그래프의 이자율 iL에서 화폐시장은 어떤 상태인가?\\n(A) 화폐의 초과수요가 있다.\\n(B) 채권의 초과수요가 있다.\\n(C) 화폐공급이 M1보다 많다.\\n(D) 화폐시장이 균형이다.\\n(E) 화폐의 초과공급이 있다.", "vocab": [["limited reserves", "제한적인 지급준비금"], ["money market", "화폐시장"], ["excess demand", "초과수요"]], "solution": "낮은 금리에서 보유하고자 하는 화폐량은 화폐수요곡선과 수평 안내선의 교점으로 읽는다. 이 수량은 수직 공급곡선 오른쪽이므로 보유 수요가 공급을 초과한다.", "strategy": "1. 지정 이자율에서 수평으로 이동한다.\\n2. 두 곡선에서 읽은 화폐량을 비교한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'The squash harvest improves while consumers’ preference for squash weakens. Assume that the demand curve slopes downward and the supply curve slopes upward. What will happen to the equilibrium price and quantity of squash?', NULL, 'NONE', '["The change in price will be indeterminate, and quantity will increase.", "Price will decrease, and quantity will increase.", "Price will increase, and quantity will decrease.", "Price will decrease, and the change in quantity will be indeterminate.", "Both price and quantity will decrease."]', 'D', 1, '정답 (D) Price will decrease, and the change in quantity will be indeterminate.
근거: harvest improves / preference for squash weakens (작황 개선과 선호 약화)
풀이: 공급 증가와 수요 감소는 모두 균형 가격을 내린다. 거래량은 공급 증가로 늘고 수요 감소로 준다. 두 곡선이 얼마나 이동했는지 모르므로 거래량이 어느 쪽으로 변할지 알 수 없다.
오답 풀이
(A) 가격과 거래량의 결과를 서로 바꾸었다. 공급 증가와 수요 감소는 모두 가격을 내리므로 가격의 방향은 알 수 있다. 수요가 크게 줄면 거래량은 감소할 수도 있다.
(B) 풍작 효과가 수요 위축을 능가한다고 가정했다. 두 곡선의 이동 폭을 주지 않았다.
(C) 소비자도 덜 찾고 농가도 더 쉽게 공급할 때 종전보다 높은 가격을 유지하기 어렵다.
(E) 선호 하락의 영향만 반영했다. 풍작으로 늘어난 공급량이 판매량 감소를 상쇄할 수 있다.
[어휘] harvest 수확, 작황, preference 선호, equilibrium price 균형 가격', 21, '{"translation": "호박 작황이 좋아지는 동시에 소비자의 호박 선호가 약해진다. 수요곡선은 우하향하고 공급곡선은 우상향한다. 호박의 균형 가격과 균형 거래량은 어떻게 되는가?\\n(A) 가격 변화는 알 수 없고 거래량은 증가한다.\\n(B) 가격은 하락하고 거래량은 증가한다.\\n(C) 가격은 상승하고 거래량은 감소한다.\\n(D) 가격은 하락하고 거래량 변화는 알 수 없다.\\n(E) 가격은 하락하고 거래량은 감소한다.", "vocab": [["harvest", "수확, 작황"], ["preference", "선호"], ["equilibrium price", "균형 가격"]], "solution": "공급 증가와 수요 감소는 모두 균형 가격을 내린다. 거래량은 공급 증가로 늘고 수요 감소로 준다. 두 곡선이 얼마나 이동했는지 모르므로 거래량이 어느 쪽으로 변할지 알 수 없다.", "strategy": "1. 두 곡선의 이동을 따로 그린다.\\n2. 변수별로 효과가 서로 상쇄되는지 확인한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Based on the usual relationship between the output gap and cyclical unemployment, which of the following describes the unemployment rate at point H?', 'The solid line shows actual output, and the dashed line shows potential output.

[[img:/testprep/img/ap_macro01_l.svg]]', 'NONE', '["It exceeds the natural rate.", "It equals the natural rate.", "It is below the natural rate.", "It is zero.", "It is entirely frictional."]', 'A', 1, '정답 (A) It exceeds the natural rate.
근거: 그래프: H에서 실제 산출이 잠재 산출보다 낮음
풀이: 같은 시점에 그어진 두 선의 높이를 비교하면 H에서 실제 생산량이 잠재량에 못 미친다. 기업의 인력 활용도 평소보다 낮으므로 경기적 실업이 더해져 실제 실업률이 자연실업률보다 높다.
오답 풀이
(B) 자연실업률과 일치하려면 경기적 실업이 사라져야 한다. H에는 실제 산출과 잠재 산출 사이에 간격이 있다.
(C) 현재 생산이 완전고용 생산을 넘어 인력 수요가 강해질 때에 해당한다. H에서는 생산이 부진하다.
(D) 그래프에서 H는 생산량이 작은 시점일 뿐 구직자가 아예 사라진 시점이라는 표시가 아니다.
(E) 구직 탐색에서 생기는 실업만 남았다고 보면 생산 부족에 따라 생기는 미취업자를 설명할 수 없다.
[어휘] natural rate 자연실업률, unemployment 실업', 22, '{"translation": "자료 해석\\n실선은 실제 산출이고 파선은 잠재 산출이다.\\n\\n산출 갭과 경기적 실업의 일반적인 관계에 비추어 볼 때 점 H의 실업률을 옳게 설명한 것은?\\n(A) 자연실업률보다 높다.\\n(B) 자연실업률과 같다.\\n(C) 자연실업률보다 낮다.\\n(D) 0이다.\\n(E) 모두 마찰적 실업이다.", "vocab": [["natural rate", "자연실업률"], ["unemployment", "실업"]], "solution": "같은 시점에 그어진 두 선의 높이를 비교하면 H에서 실제 생산량이 잠재량에 못 미친다. 기업의 인력 활용도 평소보다 낮으므로 경기적 실업이 더해져 실제 실업률이 자연실업률보다 높다.", "strategy": "1. 같은 시점의 두 산출 수준을 견준다.\\n2. 고용의 경기적 요인을 자연실업과 분리한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'In a closed economy with fixed prices, no taxes, and no crowding out, the marginal propensity to consume is 0.75. If autonomous investment increases by $18 million, by how many millions of dollars will equilibrium income increase?', NULL, 'NONE', '["13.5", "18", "24", "54", "72"]', 'E', 1, '정답 (E) 72
근거: 0.75 / $18 million (한계소비성향과 투자 증가액)
풀이: 한계저축성향은 1−0.75=0.25이며 단순 지출승수는 1÷0.25=4다. 투자 증가액에 곱하면 18×4=72이므로 소득은 총 7,200만 달러 늘어난다.
오답 풀이
(A) 18에 0.75를 곱한 금액은 처음 발생한 소득 중 소비되는 부분에 그친다.
(B) 투자 수요의 최초 변화만 넣었다. 소득을 받은 가계가 일부를 다시 쓰는 과정이 이어진다.
(C) 18을 0.75로 나누면 소비되는 부분을 누출로 취급한다. 소득 순환에서 빠지는 비율은 0.25다.
(D) 최종 증가분에서 최초 투자 18을 뺀 값이다. 소득의 전체 증가분에는 원래 투자도 들어간다.
[어휘] autonomous investment 독립투자, marginal propensity to consume 한계소비성향, crowding out 구축효과', 23, '{"translation": "물가가 고정되고 세금과 구축효과가 없는 폐쇄경제에서 한계소비성향은 0.75다. 독립투자가 1,800만 달러 증가하면 균형 소득은 백만 달러 단위로 얼마나 증가하는가?\\n(A) 13.5\\n(B) 18\\n(C) 24\\n(D) 54\\n(E) 72", "vocab": [["autonomous investment", "독립투자"], ["marginal propensity to consume", "한계소비성향"], ["crowding out", "구축효과"]], "solution": "한계저축성향은 1−0.75=0.25이며 단순 지출승수는 1÷0.25=4다. 투자 증가액에 곱하면 18×4=72이므로 소득은 총 7,200만 달러 늘어난다.", "strategy": "1. 매 단계에서 소득 순환을 벗어나는 비율을 구한다.\\n2. 지출 충격의 단위를 유지해 승수를 곱한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'In the system shown in the graph, which of the following actions would most directly raise short-term interest rates?', 'The graph shows the market for reserves. Banks hold ample reserves at R.

[[img:/testprep/img/ap_macro01_b.svg]]', 'NONE', '["Buying a small quantity of bonds", "Raising income taxes", "Lowering the interest rate paid on reserves", "Reducing the discount rate", "Raising the interest rate paid on reserves"]', 'E', 1, '정답 (E) Raising the interest rate paid on reserves
근거: 그래프: 공급곡선이 수요곡선의 낮은 수평 부분과 만남
풀이: 공급곡선이 수요의 낮은 수평 부분과 만나는 체제에서는 은행이 준비금을 보유할 때의 이자를 높이면 낮은 금리로 돈을 빌려줄 유인이 줄어 단기금리 하한이 올라간다.
오답 풀이
(A) 채권을 조금 사서 공급곡선을 더 오른쪽으로 옮겨도 낮은 수평 부분 자체의 높이는 달라지지 않는다.
(B) 소득세는 가계의 처분가능소득을 바꾸지만 준비금을 예치한 은행에 주는 이자율을 설정하지 않는다.
(C) 은행이 중앙은행에서 얻는 이자 수입이 줄면 더 낮은 금리에도 자금을 빌려줄 수 있다.
(D) 재할인율은 중앙은행에서 자금을 빌릴 때의 비용이다. 이를 내리는 것은 예치 수익을 높이는 조치가 아니다.
[어휘] ample reserves 풍부한 지급준비금, discount rate 재할인율, short-term interest rates 단기금리', 24, '{"translation": "자료 해석\\n그래프는 지급준비금 시장을 나타낸다. R에서 은행은 지급준비금을 풍부하게 보유한다.\\n\\n그래프의 제도에서 단기금리를 가장 직접적으로 높이는 조치는?\\n(A) 채권을 소량 매입한다.\\n(B) 소득세를 올린다.\\n(C) 지급준비금 이자율을 내린다.\\n(D) 재할인율을 내린다.\\n(E) 지급준비금 이자율을 올린다.", "vocab": [["ample reserves", "풍부한 지급준비금"], ["discount rate", "재할인율"], ["short-term interest rates", "단기금리"]], "solution": "공급곡선이 수요의 낮은 수평 부분과 만나는 체제에서는 은행이 준비금을 보유할 때의 이자를 높이면 낮은 금리로 돈을 빌려줄 유인이 줄어 단기금리 하한이 올라간다.", "strategy": "1. 공급곡선과 수요곡선이 만나는 부분의 기울기를 본다.\\n2. 은행이 안전하게 얻을 수 있는 수익을 찾는다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'A small open-market sale reduces reserves but leaves the market on the same flat segment of the demand curve. What will happen to the quantity of reserves and the policy rate?', 'The graph shows the market for reserves. Banks hold ample reserves at R.

[[img:/testprep/img/ap_macro01_b.svg]]', 'NONE', '["Neither the quantity of reserves nor the policy rate will change.", "The quantity of reserves will decrease, and the policy rate will increase.", "Both the quantity of reserves and the policy rate will decrease.", "The quantity of reserves will increase, and the policy rate will not change.", "The quantity of reserves will decrease, and the policy rate will not change."]', 'E', 1, '정답 (E) The quantity of reserves will decrease, and the policy rate will not change.
근거: same flat segment (매각 뒤에도 같은 수평 구간)
풀이: 채권 매입자가 대금을 지불하면서 은행권의 준비금 공급량이 감소한다. 새 교점도 준비금 수요의 같은 수평 구간에 있으므로 그림에서 정책금리는 그대로다.
오답 풀이
(A) 금리가 그대로라는 사실에서 수량도 그대로라고 추론했다. 매각 대금만큼 준비금이 빠져나간다.
(B) 준비금이 감소한다는 앞부분은 맞다. 금리가 상승하려면 공급곡선이 수요곡선의 우하향하는 구간까지 왼쪽으로 이동해야 하는데, 여기서는 매각 뒤에도 같은 수평 구간에 있다.
(C) 채권 대금이 결제되면 준비금은 줄지만 관리 금리가 바뀌지 않아 더 낮은 수평선으로 옮겨 가지 않는다.
(D) 매각을 매입으로 바꿔 생각했다. 중앙은행이 대금을 지급하는 경우에 준비금이 늘어난다.
[어휘] open-market sale 공개시장 매각, policy rate 정책금리', 25, '{"translation": "소규모 공개시장 매각으로 지급준비금이 줄었지만 시장은 여전히 수요곡선의 같은 수평 구간에 있다. 지급준비금의 양과 정책금리는 어떻게 되는가?\\n(A) 준비금과 정책금리 모두 변하지 않는다.\\n(B) 준비금은 감소하고 정책금리는 상승한다.\\n(C) 준비금은 감소하고 정책금리는 하락한다.\\n(D) 준비금은 증가하고 정책금리는 변하지 않는다.\\n(E) 준비금은 감소하고 정책금리는 변하지 않는다.", "vocab": [["open-market sale", "공개시장 매각"], ["policy rate", "정책금리"]], "solution": "채권 매입자가 대금을 지불하면서 은행권의 준비금 공급량이 감소한다. 새 교점도 준비금 수요의 같은 수평 구간에 있으므로 그림에서 정책금리는 그대로다.", "strategy": "1. 공개시장 거래의 대금 방향을 추적한다.\\n2. 새 교점이 원래와 같은 높이인지 본다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Households increase their planned spending at every price level. The short-run aggregate supply curve slopes upward, and nothing else changes. What will happen to the price level and real GDP in the short run?', NULL, 'NONE', '["The price level will decrease, and real GDP will increase.", "Both the price level and real GDP will increase.", "Both the price level and real GDP will decrease.", "The price level will increase, and real GDP will decrease.", "Neither the price level nor real GDP will change."]', 'B', 1, '정답 (B) Both the price level and real GDP will increase.
근거: increase their planned spending at every price level (모든 물가수준에서 계획 지출 증가)
풀이: 가계의 계획 지출이 늘면 총수요곡선이 오른쪽으로 이동한다. 처음의 물가수준에서는 사려는 양이 생산량보다 많아져 물가가 오른다. 우상향하는 단기 총공급곡선을 따라 기업의 생산량도 함께 증가한다.
오답 풀이
(A) 산출이 늘면서 물가가 내리는 조합은 공급 여건이 개선될 때 가능하다. 가계의 구매 확대가 출발점이다.
(C) 지출이 줄어 총수요가 왼쪽으로 움직이는 상황이라면 두 변수 모두 감소할 수 있다.
(D) 비용이 높아져 기업이 생산을 줄일 때의 조합을 적용했다. 생산비 상승은 제시되지 않았다.
(E) 기존 물가에서 구매 계획이 늘었는데도 원래 교점이 유지되려면 별도의 상쇄 요인이 필요하다.
[어휘] households 가계, short-run aggregate supply 단기 총공급', 26, '{"translation": "가계가 모든 물가수준에서 계획 지출을 늘린다. 단기 총공급곡선은 우상향하고 다른 것은 변하지 않는다. 단기에 물가수준과 실질 GDP는 어떻게 되는가?\\n(A) 물가수준은 하락하고 실질 GDP는 증가한다.\\n(B) 물가수준은 상승하고 실질 GDP는 증가한다.\\n(C) 물가수준은 하락하고 실질 GDP는 감소한다.\\n(D) 물가수준은 상승하고 실질 GDP는 감소한다.\\n(E) 두 값 모두 변하지 않는다.", "vocab": [["households", "가계"], ["short-run aggregate supply", "단기 총공급"]], "solution": "가계의 계획 지출이 늘면 총수요곡선이 오른쪽으로 이동한다. 처음의 물가수준에서는 사려는 양이 생산량보다 많아져 물가가 오른다. 우상향하는 단기 총공급곡선을 따라 기업의 생산량도 함께 증가한다.", "strategy": "1. 지출 변화가 움직이는 선을 찾는다.\\n2. 단기 공급곡선을 따라 새 균형으로 이동한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Which of the following best explains a decrease in both the inflation rate and the unemployment rate in the short run?', NULL, 'NONE', '["An increase in government spending", "A decrease in the money supply", "A decrease in the prices of raw materials used by firms", "An increase in nominal wages", "An increase in the natural rate of unemployment"]', 'C', 1, '정답 (C) A decrease in the prices of raw materials used by firms
근거: decrease in both the inflation rate and the unemployment rate (둘 다 하락)
풀이: 원자재 가격이 하락하면 생산비가 줄어 단기 총공급이 증가한다. 산출과 고용이 늘어 실업률이 하락하고 물가 상승 압력도 약해진다. 이는 단기 필립스 곡선이 왼쪽 아래로 이동하는 경우다. 곡선을 따라 움직이면 두 값은 서로 반대로 변한다.
오답 풀이
(A) 정부 지출이 늘면 총수요가 증가해 실업률은 하락한다. 그러나 물가 상승률은 높아지므로 단기 필립스 곡선을 따라 왼쪽 위로 움직인다.
(B) 화폐공급이 줄면 총수요가 감소해 물가 상승률은 낮아진다. 하지만 산출과 고용도 줄어 실업률이 상승한다.
(D) 명목임금이 오르면 생산비가 늘어 단기 총공급이 감소한다. 두 값이 함께 상승하는 반대의 결과가 나온다.
(E) 자연실업률이 상승하면 장기 필립스 곡선이 오른쪽으로 이동한다. 실업률이 낮아지는 까닭이 될 수 없다.
[어휘] raw materials 원자재, inflation rate 물가 상승률, natural rate of unemployment 자연실업률', 27, '{"translation": "단기에 물가 상승률과 실업률이 함께 하락한 것을 가장 잘 설명하는 것은?\\n(A) 정부 지출 증가\\n(B) 화폐공급 감소\\n(C) 기업이 쓰는 원자재 가격의 하락\\n(D) 명목임금 상승\\n(E) 자연실업률 상승", "vocab": [["raw materials", "원자재"], ["inflation rate", "물가 상승률"], ["natural rate of unemployment", "자연실업률"]], "solution": "원자재 가격이 하락하면 생산비가 줄어 단기 총공급이 증가한다. 산출과 고용이 늘어 실업률이 하락하고 물가 상승 압력도 약해진다. 이는 단기 필립스 곡선이 왼쪽 아래로 이동하는 경우다. 곡선을 따라 움직이면 두 값은 서로 반대로 변한다.", "strategy": "1. 총수요의 변화라면 두 값이 같은 방향인지 반대 방향인지 떠올린다.\\n2. 두 값을 함께 낮추는 곡선의 이동을 찾는다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Which of the following could have caused the shift from LRAS1 to LRAS2?', 'LRAS1 is the original long-run aggregate supply curve, and LRAS2 is the curve after a change in the economy.

[[img:/testprep/img/ap_macro01_g.svg]]', 'NONE', '["A permanent loss of skills", "An increase in productive capital", "A temporary consumption boom", "An increase in expected prices alone", "A decline in available land"]', 'B', 1, '정답 (B) An increase in productive capital
근거: 그래프: LRAS2가 LRAS1보다 오른쪽에 있음
풀이: 장기 총공급곡선이 오른쪽으로 이동한 것은 완전고용 상태에서 생산할 수 있는 실질 산출이 증가했다는 뜻이다. 생산에 쓰는 기계와 설비가 늘면 이런 변화가 생긴다.
오답 풀이
(A) 숙련을 잃으면 같은 설비로 만들 수 있는 양이 감소한다. 이때 장기 총공급곡선은 왼쪽으로 이동하므로 그림과 방향이 반대다.
(C) 소비 지출이 잠시 늘었다고 완전고용 상태의 공장 생산 능력까지 커지는 것은 아니다.
(D) 예상 물가만 바뀌면 임금 협상에 영향은 줄 수 있어도 기술과 자원 자체는 그대로다.
(E) 쓸 수 있는 땅이 줄면 생산 요소가 감소해 그림의 오른쪽 이동을 설명하기 어렵다.
[어휘] long-run aggregate supply 장기 총공급, productive capital 생산자본', 28, '{"translation": "자료 해석\\nLRAS1은 처음의 장기 총공급곡선, LRAS2는 경제에 변화가 생긴 뒤의 곡선이다.\\n\\nLRAS1에서 LRAS2로의 이동을 일으킬 수 있는 것은?\\n(A) 숙련의 영구 손실\\n(B) 생산자본 증가\\n(C) 일시적 소비 호황\\n(D) 예상 물가만 상승\\n(E) 이용 가능 토지 감소", "vocab": [["long-run aggregate supply", "장기 총공급"], ["productive capital", "생산자본"]], "solution": "장기 총공급곡선이 오른쪽으로 이동한 것은 완전고용 상태에서 생산할 수 있는 실질 산출이 증가했다는 뜻이다. 생산에 쓰는 기계와 설비가 늘면 이런 변화가 생긴다.", "strategy": "1. 장기 총공급의 가로축 값을 비교한다.\\n2. 수요 변화와 생산 능력 변화를 분리한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'A cooperative wants a 4 percent real return on a one-year loan. Expected inflation has just fallen from 5 percent to 2 percent. What approximate nominal interest rate should the cooperative charge now?', NULL, 'NONE', '["2%", "3%", "6%", "7%", "9%"]', 'C', 1, '정답 (C) 6%
근거: 4 percent real return / to 2 percent (목표 실질수익률과 새 기대 인플레이션)
풀이: 대출을 실행하기 전에 목표 실질 이자율에 예상 구매력 감소분을 더한다. 과거 5% 대신 현재의 2%를 사용하면 4%+2%=6%이다. 이자율을 약 6%로 정하면 기대 실질수익률이 약 4%가 된다.
오답 풀이
(A) 목표 실질수익에서 물가 상승률을 빼면 이미 구매력 기준인 4%를 다시 깎아 버린다.
(B) 5%에서 2%가 될 때 하락한 폭은 3%포인트다. 변화 폭을 새 이자율로 쓸 수는 없다.
(D) 목표 수익률에 기대 인플레이션의 하락 폭을 더했다. 보상할 금액은 앞으로의 물가 상승분이다.
(E) 기대가 수정되기 전에는 4%에 5%를 더했겠지만 지금은 향후 물가 전망이 더 낮다.
[어휘] real return 실질수익률, nominal interest rate 명목 이자율', 29, '{"translation": "협동조합은 1년 대출에서 실질수익률 4%를 원한다. 기대 인플레이션이 방금 5%에서 2%로 낮아졌다. 지금 제시해야 할 명목 이자율은 약 얼마인가?\\n(A) 2%\\n(B) 3%\\n(C) 6%\\n(D) 7%\\n(E) 9%", "vocab": [["real return", "실질수익률"], ["nominal interest rate", "명목 이자율"]], "solution": "대출을 실행하기 전에 목표 실질 이자율에 예상 구매력 감소분을 더한다. 과거 5% 대신 현재의 2%를 사용하면 4%+2%=6%이다. 이자율을 약 6%로 정하면 기대 실질수익률이 약 4%가 된다.", "strategy": "1. 대출 시점에 유효한 기대치를 고른다.\\n2. 목표 구매력과 화폐 단위 수익 사이의 관계를 쓴다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Among 800 working-age civilians, 540 work and 60 others are available and seeking work. The rest are outside the labor force. What is the unemployment rate?', NULL, 'NONE', '["7.5%", "10%", "11.1%", "32.5%", "75%"]', 'B', 1, '정답 (B) 10%
근거: 540 work and 60 others are available and seeking work (취업자와 구직자)
풀이: 경제활동인구는 취업자와 실업자를 합한 540+60=600명이다. 실업률은 구직 중인 실업자 수를 이 합계로 나누므로 60÷600×100=10%가 된다.
오답 풀이
(A) 전체 800명을 기준으로 계산한 비율이다. 구직 의사가 없는 사람은 실업률의 분모에서 빼야 한다.
(C) 60을 540으로 나누면 분모에 취업자만 남는다. 일자리를 찾는 60명도 노동시장에 참여한다.
(D) 800에서 540을 뺀 모든 사람을 실업자로 보면 구직하지 않는 200명도 포함된다.
(E) 600을 800으로 나눠 노동시장에 참여하는 비율을 계산했으므로 지표가 다르다.
[어휘] labor force 경제활동인구, seeking work 구직 중인', 30, '{"translation": "생산가능인구 800명 중 540명은 일하고 60명은 일할 수 있으며 구직 중이다. 나머지는 비경제활동인구다. 실업률은?\\n(A) 7.5%\\n(B) 10%\\n(C) 11.1%\\n(D) 32.5%\\n(E) 75%", "vocab": [["labor force", "경제활동인구"], ["seeking work", "구직 중인"]], "solution": "경제활동인구는 취업자와 실업자를 합한 540+60=600명이다. 실업률은 구직 중인 실업자 수를 이 합계로 나누므로 60÷600×100=10%가 된다.", "strategy": "1. 인구를 취업·실업·비경제활동으로 나눈다.\\n2. 실업률의 분모를 먼저 확정한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Assume that path A occurs with the reform and path B occurs without it. Which of the following is true after time T?', 'The graph shows two possible paths of potential GDP after time T, one with a job-training reform and one without it. The size of the workforce is fixed and is the same on both paths.

[[img:/testprep/img/ap_macro01_l2.svg]]', 'NONE', '["The reform lowers the level of potential GDP.", "Potential output per worker rises faster along A.", "Potential output per worker falls along B.", "Both paths have the same slope.", "The gap reflects an increase in the number of workers."]', 'B', 1, '정답 (B) Potential output per worker rises faster along A.
근거: The size of the workforce is fixed (근로자 수 일정)
풀이: 두 경로는 같은 시점에 같은 값으로 출발하지만 이후 같은 시간이 지나는 동안 A의 높이가 더 많이 증가한다. 고정된 인원으로 나누어도 이 차이가 유지되므로 A의 근로자당 잠재 산출 증가가 더 빠르다.
오답 풀이
(A) 개편한 경로는 T 이후 계속 다른 경로보다 위에 있으므로 산출 수준이 낮아진 것으로 볼 수 없다.
(C) B의 기울기가 A보다 작아도 여전히 양수다. 증가 폭이 작다는 말과 감소한다는 말은 다르다.
(D) 두 직선이 T에서 한 번 만나도 그 뒤 세로 간격이 커지므로 시간당 증가분은 같지 않다.
(E) 모든 시점에 같은 인원이 일한다고 제시했다. 두 경로의 차이는 인원수 변동으로 설명할 수 없다.
[어휘] workforce 근로자 수, 노동력, output per worker 근로자 1인당 산출', 31, '{"translation": "자료 해석\\n그래프는 T 시점 이후 직업훈련 제도를 개편한 경우와 개편하지 않은 경우의 두 잠재 GDP 경로를 나타낸다. 근로자 수는 일정하며 두 경로에서 같다.\\n\\nA는 개편이 있을 때, B는 개편이 없을 때의 경로라고 하자. T 이후에 옳은 것은?\\n(A) 개편이 잠재 GDP를 낮춘다.\\n(B) A에서 근로자 1인당 잠재 산출이 더 빨리 증가한다.\\n(C) B에서 근로자 1인당 잠재 산출이 감소한다.\\n(D) 두 경로의 기울기가 같다.\\n(E) 격차는 근로자 수가 증가했기 때문이다.", "vocab": [["workforce", "근로자 수, 노동력"], ["output per worker", "근로자 1인당 산출"]], "solution": "두 경로는 같은 시점에 같은 값으로 출발하지만 이후 같은 시간이 지나는 동안 A의 높이가 더 많이 증가한다. 고정된 인원으로 나누어도 이 차이가 유지되므로 A의 근로자당 잠재 산출 증가가 더 빠르다.", "strategy": "1. 기준 시점 이후 두 선의 기울기를 구분한다.\\n2. 전체와 1인당 지표의 분모를 확인한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Which of the following is an example of discretionary expansionary fiscal policy?', NULL, 'NONE', '["A cut in government purchases", "A new law that funds the construction of public bridges", "A decrease in tax receipts under existing law as incomes fall", "A central bank purchase of government bonds", "An increase in lump-sum taxes"]', 'B', 1, '정답 (B) A new law that funds the construction of public bridges
근거: discretionary expansionary fiscal policy (재량적 확장 재정정책)
풀이: 의회가 새로운 공공 건설 구매를 결정하면 재량적 지출이 된다. 정부가 생산된 재화나 서비스를 더 사면서 총수요를 직접 늘리므로 단기적으로 경기 확장 효과가 있다.
오답 풀이
(A) 정부 구매를 줄이는 결정은 의회가 내릴 수 있지만 총지출을 직접 줄이는 긴축에 해당한다.
(C) 세수가 줄면 경기를 떠받치는 효과가 있다. 그러나 기존 세법에 따라 저절로 생긴 변화라서 자동 안정화 장치이지 재량적 정책이 아니다.
(D) 국채 매입은 중앙은행이 하는 통화정책이다. 재정정책은 정부가 지출이나 세금을 바꾸는 것이다.
(E) 정액세를 더 걷으면 가계에 소비할 돈이 줄어들어 부양을 위한 정책 방향과 거리가 멀다.
[어휘] discretionary 재량적인, fiscal policy 재정정책, lump-sum taxes 정액세', 32, '{"translation": "재량적 확장 재정정책의 예는?\\n(A) 정부 구매 축소\\n(B) 공공 교량 건설에 예산을 대는 새 법률\\n(C) 현행법에서 소득이 줄어 생긴 세수 감소\\n(D) 중앙은행의 국채 매입\\n(E) 정액세 인상", "vocab": [["discretionary", "재량적인"], ["fiscal policy", "재정정책"], ["lump-sum taxes", "정액세"]], "solution": "의회가 새로운 공공 건설 구매를 결정하면 재량적 지출이 된다. 정부가 생산된 재화나 서비스를 더 사면서 총수요를 직접 늘리므로 단기적으로 경기 확장 효과가 있다.", "strategy": "1. 새로 의결한 조치인지, 기존 규칙에 따라 저절로 변한 것인지 가른다.\\n2. 지출 또는 세금의 변화가 총수요에 미치는 방향을 본다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'A country’s government budget deficit was smaller this year than last year, yet its national debt increased. Which of the following best explains this outcome?', NULL, 'NONE', '["The government still spent more than it collected this year.", "Real GDP grew more slowly than the national debt this year.", "The government used a budget surplus to repay bondholders.", "The central bank increased the interest rate paid on reserves.", "Households saved a smaller share of their income this year."]', 'A', 1, '정답 (A) The government still spent more than it collected this year.
근거: deficit was smaller … yet its national debt increased (적자는 줄었지만 채무는 증가)
풀이: 재정적자는 한 해 동안 지출이 세입보다 많은 금액이고, 국가채무는 그동안 쌓인 빚이다. 적자가 작년보다 작아도 0보다 크면 정부는 그만큼 새로 빌려야 한다. 그래서 채무는 전보다 느리게 늘지만 여전히 증가한다.
오답 풀이
(B) 실질 GDP의 증가 속도는 채무의 금액을 정하지 않는다. 채무가 늘었는지는 정부가 올해 새로 빌렸는지, 곧 적자가 있었는지로 알 수 있다.
(C) 재정흑자로 빚을 갚으면 국가채무는 감소한다. 문제에서는 흑자가 아니라 적자가 있었고 채무가 증가했다.
(D) 지급준비금 이자율은 중앙은행이 은행에 주는 이자율이다. 정부가 올해 새로 빌린 금액을 정하는 것이 아니다.
(E) 가계의 저축은 민간의 결정이다. 정부의 빚은 정부의 지출과 세입의 차이에 따라 늘거나 준다.
[어휘] budget deficit 재정적자, national debt 국가채무, bondholder 채권 보유자', 33, '{"translation": "올해 한 나라의 재정적자는 작년보다 작았지만 국가채무는 증가했다. 이 결과를 가장 잘 설명하는 것은?\\n(A) 정부가 올해도 거둔 것보다 더 많이 지출했다.\\n(B) 올해 실질 GDP가 국가채무보다 느리게 증가했다.\\n(C) 정부가 재정흑자로 채권 보유자에게 상환했다.\\n(D) 중앙은행이 지급준비금 이자율을 인상했다.\\n(E) 가계가 올해 소득의 더 작은 비율을 저축했다.", "vocab": [["budget deficit", "재정적자"], ["national debt", "국가채무"], ["bondholder", "채권 보유자"]], "solution": "재정적자는 한 해 동안 지출이 세입보다 많은 금액이고, 국가채무는 그동안 쌓인 빚이다. 적자가 작년보다 작아도 0보다 크면 정부는 그만큼 새로 빌려야 한다. 그래서 채무는 전보다 느리게 늘지만 여전히 증가한다.", "strategy": "1. 한 해 동안 재는 값과 쌓인 값을 구분한다.\\n2. 줄어든 적자가 0보다 큰지 작은지 생각한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Households in a closed economy save more at every interest rate. Government borrowing and the investment demand curve do not change. What will happen to the equilibrium real interest rate and private investment?', NULL, 'NONE', '["Both the real interest rate and private investment will increase.", "The real interest rate will increase, and private investment will decrease.", "Both the real interest rate and private investment will decrease.", "The real interest rate will decrease, and private investment will increase.", "Neither the real interest rate nor private investment will change."]', 'D', 1, '정답 (D) The real interest rate will decrease, and private investment will increase.
근거: save more at every interest rate (이자율별 저축 증가)
풀이: 저축 증가로 대부자금의 공급이 늘어 실질 이자율이 내려간다. 투자 수요곡선 자체는 그대로지만 자금 조달 비용이 낮아지면서 그 곡선 위의 민간 투자량은 늘어난다.
오답 풀이
(A) 저축 확대를 기업의 차입 수요 확대로 처리했다. 가계가 금융시장에 내놓는 자금이 늘어난 상황이다.
(B) 정부가 더 빌려 민간 투자를 밀어내는 조합이다. 여기서는 정부의 차입액을 고정했다.
(C) 실질 이자율이 하락하면 돈을 빌리는 비용이 줄어든다. 전에는 비용을 감당하기 어려웠던 사업도 할 수 있게 되므로 민간 투자는 감소하지 않고 증가한다.
(E) 투자 수요곡선 고정이 투자액 고정을 뜻하지 않는다. 저축의 변화로 교점이 달라진다.
[어휘] closed economy 폐쇄경제, investment demand 투자 수요', 34, '{"translation": "폐쇄경제의 가계가 모든 이자율에서 저축을 늘린다. 정부 차입과 투자 수요곡선은 변하지 않는다. 균형 실질 이자율과 민간 투자는 어떻게 되는가?\\n(A) 실질 이자율은 상승하고 민간 투자는 증가한다.\\n(B) 실질 이자율은 상승하고 민간 투자는 감소한다.\\n(C) 실질 이자율은 하락하고 민간 투자는 감소한다.\\n(D) 실질 이자율은 하락하고 민간 투자는 증가한다.\\n(E) 두 값 모두 변하지 않는다.", "vocab": [["closed economy", "폐쇄경제"], ["investment demand", "투자 수요"]], "solution": "저축 증가로 대부자금의 공급이 늘어 실질 이자율이 내려간다. 투자 수요곡선 자체는 그대로지만 자금 조달 비용이 낮아지면서 그 곡선 위의 민간 투자량은 늘어난다.", "strategy": "1. 저축이 어느 쪽 시장 참여를 뜻하는지 본다.\\n2. 투자 수요곡선 이동과 점의 이동을 구별한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'In one day, the region of Dovan can make 40 packs or 10 sails, and the region of Ennel can make 36 packs or 12 sails. Assume constant opportunity costs. Which of the following prices of one sail would allow both regions to gain from trade?', NULL, 'NONE', '["2.5 packs", "3 packs", "3.5 packs", "4 packs", "4.5 packs"]', 'C', 1, '정답 (C) 3.5 packs
근거: 40 packs or 10 sails, 36 packs or 12 sails (돛 한 개당 포기하는 가방 4개와 3개)
풀이: 도반은 돛 한 개를 만들려면 가방 40÷10=4개, 엔넬은 36÷12=3개를 포기한다. 두 지역이 모두 엄격히 이득을 보려면 3보다 크고 4보다 작은 가격이어야 한다.
오답 풀이
(A) 엔넬이 가방 세 개를 포기하고 두 개 반만 받으면 직접 가방을 생산할 때보다 불리하다.
(B) 엔넬은 돛 생산에 쓰는 자원으로 가방 세 개를 만들 수 있어 세 개만 받으면 이득이 없다.
(D) 가방 네 개는 도반의 국내 교환 비율과 같아 엔넬만 이익을 얻고 도반은 무차별하다.
(E) 도반은 돛 하나를 직접 만드는 데 가방 네 개만 포기하면 되므로 네 개 반을 주고 수입할 이유가 없다.
[어휘] opportunity cost 기회비용, gain from trade 교역에서 이득을 얻다, region 지역', 35, '{"translation": "하루에 도반 지역은 가방 40개 또는 돛 10개를, 엔넬 지역은 가방 36개 또는 돛 12개를 만들 수 있다. 기회비용은 일정하다. 두 지역이 모두 교역에서 이득을 얻는 돛 한 개의 가격은?\\n(A) 가방 2.5개\\n(B) 가방 3개\\n(C) 가방 3.5개\\n(D) 가방 4개\\n(E) 가방 4.5개", "vocab": [["opportunity cost", "기회비용"], ["gain from trade", "교역에서 이득을 얻다"], ["region", "지역"]], "solution": "도반은 돛 한 개를 만들려면 가방 40÷10=4개, 엔넬은 36÷12=3개를 포기한다. 두 지역이 모두 엄격히 이득을 보려면 3보다 크고 4보다 작은 가격이어야 한다.", "strategy": "1. 기준 재화를 통일해 각 비용을 계산한다.\\n2. 교환 비율에서 양 끝의 무차별점을 제외한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'What will happen to the value of the arin and the quantity of arins exchanged as a result of the shift?', 'The graph shows the foreign exchange market for the arin, a freely floating currency. The supply curve shifts from S to S′.

[[img:/testprep/img/ap_macro01_e.svg]]', 'NONE', '["Neither the value of the arin nor the quantity exchanged will change.", "The arin will appreciate, and the quantity exchanged will decrease.", "The arin will appreciate, and the quantity exchanged will increase.", "The arin will depreciate, and the quantity exchanged will increase.", "The arin will depreciate, and the quantity exchanged will decrease."]', 'D', 1, '정답 (D) The arin will depreciate, and the quantity exchanged will increase.
근거: The supply curve shifts from S to S′ (아린화 공급의 오른쪽 이동)
풀이: 아린의 공급이 늘면 1아린으로 받을 수 있는 룸의 수가 줄어 아린의 가치가 하락한다. 새 교점은 수요곡선을 따라 오른쪽 아래에 있으므로 거래되는 아린의 양은 증가한다.
오답 풀이
(A) 파선의 공급곡선은 원래 수요곡선과 다른 곳에서 만나므로 두 좌표가 모두 유지될 수 없다.
(B) 아린화 공급이 줄었을 때의 가격과 거래량을 적용했다. S′는 같은 환율에서 더 많은 아린을 내놓는다.
(C) 거래가 늘어도 아린 한 단위의 룸화 가격은 그림의 낮은 안내선으로 내려간다.
(E) 거래량까지 감소하려면 수요의 위축이 필요하다. 그림에서는 수요가 그대로여서 값이 싸지면 더 사 간다.
[어휘] freely floating currency 자유변동 통화, quantity exchanged 교환량', 36, '{"translation": "자료 해석\\n그래프는 환율이 자유롭게 변동하는 통화인 아린의 외환시장을 나타낸다. 공급곡선이 S에서 S′로 이동한다.\\n\\n이 이동의 결과로 아린화의 가치와 거래되는 아린화의 양은 어떻게 되는가?\\n(A) 아린화의 가치와 거래량 모두 변하지 않는다.\\n(B) 아린화는 절상되고 거래량은 감소한다.\\n(C) 아린화는 절상되고 거래량은 증가한다.\\n(D) 아린화는 절하되고 거래량은 증가한다.\\n(E) 아린화는 절하되고 거래량은 감소한다.", "vocab": [["freely floating currency", "자유변동 통화"], ["quantity exchanged", "교환량"]], "solution": "아린의 공급이 늘면 1아린으로 받을 수 있는 룸의 수가 줄어 아린의 가치가 하락한다. 새 교점은 수요곡선을 따라 오른쪽 아래에 있으므로 거래되는 아린의 양은 증가한다.", "strategy": "1. 세로축의 표시 단위를 읽는다.\\n2. 새 교점의 높이와 수평 위치를 비교한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'In an economy with limited reserves, the government decreases income taxes. The central bank acts to keep the nominal interest rate constant. What will happen to the money supply and aggregate demand in the short run?', NULL, 'NONE', '["The money supply will decrease, and aggregate demand will increase.", "Both the money supply and aggregate demand will decrease.", "The money supply will not change, and aggregate demand will increase.", "The money supply will increase, and aggregate demand will decrease.", "Both the money supply and aggregate demand will increase."]', 'E', 1, '정답 (E) Both the money supply and aggregate demand will increase.
근거: decreases income taxes / keep the nominal interest rate constant (감세와 이자율 유지)
풀이: 소득세를 내리면 처분가능소득이 늘어 소비와 총수요가 증가한다. 소득이 늘면 화폐수요도 증가해 명목 이자율이 오르려고 한다. 이자율을 그대로 두려면 중앙은행이 채권을 사서 화폐공급을 늘려야 한다.
오답 풀이
(A) 총수요가 증가한다는 뒷부분은 맞다. 그러나 화폐공급까지 줄이면 이자율이 더 오르므로 이자율을 유지한다는 조건에 어긋난다.
(B) 세금을 내리면 가계가 쓸 수 있는 소득이 늘어난다. 총수요가 줄어드는 것은 세금을 올렸을 때다.
(C) 화폐공급을 그대로 두면 늘어난 화폐수요 때문에 이자율이 상승한다. 이자율을 고정하려면 공급도 따라 움직여야 한다.
(D) 화폐공급이 증가한다는 앞부분은 맞다. 감세와 화폐공급 증가는 모두 지출을 늘리므로 총수요가 줄지 않는다.
[어휘] limited reserves 제한적인 지급준비금, income taxes 소득세, nominal interest rate 명목 이자율', 37, '{"translation": "지급준비금이 제한적인 경제에서 정부가 소득세를 인하한다. 중앙은행은 명목 이자율을 일정하게 유지하려고 대응한다. 단기에 화폐공급과 총수요는 어떻게 되는가?\\n(A) 화폐공급은 감소하고 총수요는 증가한다.\\n(B) 화폐공급과 총수요 모두 감소한다.\\n(C) 화폐공급은 변하지 않고 총수요는 증가한다.\\n(D) 화폐공급은 증가하고 총수요는 감소한다.\\n(E) 화폐공급과 총수요 모두 증가한다.", "vocab": [["limited reserves", "제한적인 지급준비금"], ["income taxes", "소득세"], ["nominal interest rate", "명목 이자율"]], "solution": "소득세를 내리면 처분가능소득이 늘어 소비와 총수요가 증가한다. 소득이 늘면 화폐수요도 증가해 명목 이자율이 오르려고 한다. 이자율을 그대로 두려면 중앙은행이 채권을 사서 화폐공급을 늘려야 한다.", "strategy": "1. 재정정책이 소득과 화폐수요에 주는 영향을 정한다.\\n2. 이자율을 그대로 두려면 화폐공급이 어떻게 움직여야 하는지 본다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'When the price level rises unexpectedly, firms increase output in the short run. Which of the following best explains this response?', NULL, 'NONE', '["Real wealth rises, so households buy more goods and services.", "The capital stock increases, so potential output rises.", "Nominal wages rise at the same rate as output prices, so real wages do not change.", "Nominal wages adjust more slowly than output prices, so profit per unit rises.", "Interest rates fall, so firms borrow more to invest."]', 'D', 1, '정답 (D) Nominal wages adjust more slowly than output prices, so profit per unit rises.
근거: rises unexpectedly / in the short run (예상하지 못한 상승, 단기)
풀이: 단기에는 임금 계약 때문에 명목임금이 바로 바뀌지 않는다. 물가가 예상보다 오르면 제품 가격은 오르는데 인건비는 그대로여서 한 단위를 팔 때 남는 이윤이 커진다. 그래서 기업은 산출을 늘리고 단기 총공급곡선은 우상향한다.
오답 풀이
(A) 물가가 오르면 가진 돈으로 살 수 있는 양이 줄어 실질 자산은 감소한다. 또 이것은 총수요곡선의 모양을 설명하는 내용이다.
(B) 자본량은 짧은 기간에 물가를 따라 바로 늘지 않는다. 잠재 산출의 변화는 장기 총공급곡선의 이동으로 나타난다.
(C) 임금과 가격이 같은 비율로 오르면 제품 가격에 비해 인건비가 싸지지 않으므로 산출을 늘릴 까닭이 없다. 이것은 장기에 나타나는 상태다.
(E) 물가가 오르면 화폐수요가 늘어 이자율은 보통 상승한다. 투자의 변화는 공급이 아니라 총수요에 속한다.
[어휘] unexpectedly 예상과 달리, nominal wages 명목임금, capital stock 자본량', 38, '{"translation": "물가수준이 예상과 달리 상승하면 단기에 기업은 산출을 늘린다. 이 반응을 가장 잘 설명하는 것은?\\n(A) 실질 자산이 증가해 가계가 재화와 서비스를 더 산다.\\n(B) 자본량이 증가해 잠재 산출이 증가한다.\\n(C) 명목임금이 생산물 가격과 같은 비율로 상승해 실질임금이 변하지 않는다.\\n(D) 명목임금이 생산물 가격보다 느리게 조정되어 단위당 이윤이 증가한다.\\n(E) 이자율이 하락해 기업이 투자 자금을 더 빌린다.", "vocab": [["unexpectedly", "예상과 달리"], ["nominal wages", "명목임금"], ["capital stock", "자본량"]], "solution": "단기에는 임금 계약 때문에 명목임금이 바로 바뀌지 않는다. 물가가 예상보다 오르면 제품 가격은 오르는데 인건비는 그대로여서 한 단위를 팔 때 남는 이윤이 커진다. 그래서 기업은 산출을 늘리고 단기 총공급곡선은 우상향한다.", "strategy": "1. 총수요를 설명하는 말과 총공급을 설명하는 말을 가른다.\\n2. 단기에 바로 바뀌지 않는 비용이 무엇인지 찾는다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'In a banking system with limited reserves, the equilibrium nominal interest rate increased while the money supply did not change. Which of the following could have caused this outcome?', NULL, 'NONE', '["A decrease in the price level", "An open-market purchase of bonds by the central bank", "An increase in real income", "A decrease in households’ desire to hold money", "A decrease in the required reserve ratio"]', 'C', 1, '정답 (C) An increase in real income
근거: interest rate increased while the money supply did not change (공급 불변, 금리 상승)
풀이: 화폐공급이 그대로인데 이자율이 올랐다면 화폐수요가 증가한 것이다. 실질 소득이 늘면 거래가 많아져 사람들이 화폐를 더 보유하려고 한다. 화폐수요곡선이 오른쪽으로 이동해 균형 명목 이자율이 상승한다.
오답 풀이
(A) 물가수준이 내려가면 같은 물건을 사는 데 드는 돈이 줄어 화폐수요가 감소한다. 이자율은 하락한다.
(B) 채권을 사면 화폐공급이 증가한다. 공급이 변하지 않았다는 조건에 맞지 않고 이자율도 하락한다.
(D) 화폐를 덜 보유하려고 하면 화폐수요곡선이 왼쪽으로 이동한다. 이때 이자율은 상승하지 않고 하락한다.
(E) 법정지급준비율을 내리면 은행이 더 빌려줄 수 있어 화폐공급이 증가한다. 공급이 그대로라는 조건과 어긋난다.
[어휘] real income 실질 소득, required reserve ratio 법정지급준비율, open-market purchase 공개시장 매입', 39, '{"translation": "지급준비금이 제한적인 은행 제도에서 화폐공급은 변하지 않았는데 균형 명목 이자율이 상승했다. 원인이 될 수 있는 것은?\\n(A) 물가수준 하락\\n(B) 중앙은행의 공개시장 채권 매입\\n(C) 실질 소득 증가\\n(D) 가계의 화폐 보유 욕구 감소\\n(E) 법정지급준비율 인하", "vocab": [["real income", "실질 소득"], ["required reserve ratio", "법정지급준비율"], ["open-market purchase", "공개시장 매입"]], "solution": "화폐공급이 그대로인데 이자율이 올랐다면 화폐수요가 증가한 것이다. 실질 소득이 늘면 거래가 많아져 사람들이 화폐를 더 보유하려고 한다. 화폐수요곡선이 오른쪽으로 이동해 균형 명목 이자율이 상승한다.", "strategy": "1. 그래프에서 움직이지 않은 곡선과 이동한 곡선을 먼저 가린다.\\n2. 보기마다 화폐공급과 화폐수요 가운데 무엇을 바꾸는지 적고 그래프와 맞춘다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'The money supply grows 7 percent per year, velocity is constant, and real output grows 3 percent per year. Based on the quantity theory of money, what is the approximate annual inflation rate?', NULL, 'NONE', '["−4%", "3%", "4%", "7%", "10%"]', 'C', 1, '정답 (C) 4%
근거: velocity is constant (유통속도 불변)
풀이: 화폐수량식에서 통화 증가율과 유통속도 변화율의 합은 물가 상승률과 실질 성장률의 합에 근사한다. 따라서 7+0=물가 상승률+3이므로 약 4%이다.
오답 풀이
(A) 실질 산출 증가율에서 통화 증가율을 빼면 통화가 재화보다 빨리 느는데도 물가가 하락하는 오류가 생긴다.
(B) 생산된 물량의 증가율을 바로 가격 변화로 옮겨 통화의 증가 폭을 누락했다.
(D) 거래할 생산물이 늘었으므로 통화 증가분 전체가 물가 상승으로 이어지는 상황이 아니다.
(E) 더 많은 재화에 통화가 분산되므로 실질 성장률만큼 물가 압력이 약해지는데 두 값을 더했다.
[어휘] velocity 화폐유통속도, real output 실질 산출', 40, '{"translation": "화폐공급은 해마다 7% 증가하고 유통속도는 일정하며 실질 산출은 해마다 3% 증가한다. 화폐수량설에 따르면 연간 물가 상승률은 약 얼마인가?\\n(A) −4%\\n(B) 3%\\n(C) 4%\\n(D) 7%\\n(E) 10%", "vocab": [["velocity", "화폐유통속도"], ["real output", "실질 산출"]], "solution": "화폐수량식에서 통화 증가율과 유통속도 변화율의 합은 물가 상승률과 실질 성장률의 합에 근사한다. 따라서 7+0=물가 상승률+3이므로 약 4%이다.", "strategy": "1. 화폐수량식을 증가율로 변환한다.\\n2. 일정한 변수의 증가율은 0으로 놓는다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Last year, the real burden of repaying existing fixed-rate loans turned out to be lower than borrowers and lenders had expected when the loans were made. Which of the following best explains this outcome?', NULL, 'NONE', '["Inflation was lower than borrowers and lenders had expected.", "Inflation was higher than borrowers and lenders had expected.", "Inflation was equal to the rate borrowers and lenders had expected.", "Nominal interest rates on new loans increased.", "The price level fell unexpectedly."]', 'B', 1, '정답 (B) Inflation was higher than borrowers and lenders had expected.
근거: borrowers with fixed-rate loans gained at the expense of lenders (차입자 이득, 채권자 손해)
풀이: 고정금리 대출은 갚을 명목 금액이 정해져 있다. 물가 상승률이 예상보다 높으면 갚는 돈의 구매력이 예상보다 작아진다. 그래서 빌린 사람의 실질 부담이 예상보다 작고, 빌려준 사람의 실질 수익도 예상보다 작다.
오답 풀이
(A) 물가가 예상보다 덜 오르면 갚는 돈의 구매력이 예상보다 크다. 빌린 사람의 실질 부담은 예상보다 커진다.
(C) 예상한 물가 상승은 이미 대출 금리에 반영되어 있다. 예상대로 되면 실질 부담도 예상과 같다.
(D) 새 대출의 금리가 올라도 이미 고정금리로 빌린 사람이 갚을 금액은 변하지 않는다. 갚는 돈의 실질 가치는 물가에 따라 달라진다.
(E) 물가수준이 떨어지면 갚아야 할 돈의 실질 가치가 커진다. 빌린 사람의 실질 부담이 예상보다 커지므로 결과가 반대다.
[어휘] real burden 실질 부담, fixed-rate loans 고정금리 대출, had expected 예상했다', 41, '{"translation": "작년에 기존 고정금리 대출을 갚는 실질 부담이, 대출 당시 빌린 사람과 빌려준 사람이 예상한 것보다 작았다. 이 결과를 가장 잘 설명하는 것은?\\n(A) 물가 상승률이 양쪽의 예상보다 낮았다.\\n(B) 물가 상승률이 양쪽의 예상보다 높았다.\\n(C) 물가 상승률이 양쪽의 예상과 같았다.\\n(D) 신규 대출의 명목 이자율이 상승했다.\\n(E) 물가수준이 예상과 달리 하락했다.", "vocab": [["real burden", "실질 부담"], ["fixed-rate loans", "고정금리 대출"], ["had expected", "예상했다"]], "solution": "고정금리 대출은 갚을 명목 금액이 정해져 있다. 물가 상승률이 예상보다 높으면 갚는 돈의 구매력이 예상보다 작아진다. 그래서 빌린 사람의 실질 부담이 예상보다 작고, 빌려준 사람의 실질 수익도 예상보다 작다.", "strategy": "1. 갚을 금액이 명목으로 고정되어 있는지 확인한다.\\n2. 실제 물가 상승률과 예상한 상승률을 비교한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Which of the following transactions is recorded as a credit in Vessa’s current account?', NULL, 'NONE', '["A foreign tourist pays a hotel in Vessa.", "A resident of Vessa buys a foreign bond.", "A resident of Vessa sends a gift abroad.", "A resident of Vessa imports a camera.", "A foreigner buys a bond issued in Vessa."]', 'A', 1, '정답 (A) A foreign tourist pays a hotel in Vessa.
근거: a credit in Vessa’s current account (베사 경상수지의 대변)
풀이: 외국인 관광객에게 숙박 서비스를 파는 것은 서비스 수출이다. 서비스가 국내에서 제공되더라도 산 사람이 비거주자이고 외국의 돈이 베사로 들어온다. 그래서 경상수지의 대변에 기록한다.
오답 풀이
(B) 해외 채권을 사면 미래에 이자를 받을 수 있지만 매입 원금은 금융계정의 자산 거래다.
(C) 해외로 대가 없이 보낸 선물도 경상수지에 기록한다. 그러나 나라 밖으로 나가는 이전이므로 대변이 아니라 차변에 기록한다.
(D) 카메라를 해외에서 사 오면 상품 수입으로 경상수지 차변에 잡힌다.
(E) 외국인이 베사 채권을 사면 돈이 베사로 들어온다. 그러나 이것은 자산 거래이므로 경상수지가 아니라 자본·금융계정에 기록한다.
[어휘] current account 경상수지, foreign bond 외국 채권', 42, '{"translation": "베사의 경상수지에서 대변에 기록하는 거래는?\\n(A) 외국인 관광객이 베사의 호텔에 숙박료를 낸다.\\n(B) 베사 주민이 외국 채권을 산다.\\n(C) 베사 주민이 해외로 선물을 보낸다.\\n(D) 베사 주민이 카메라를 수입한다.\\n(E) 외국인이 베사 채권을 산다.", "vocab": [["current account", "경상수지"], ["foreign bond", "외국 채권"]], "solution": "외국인 관광객에게 숙박 서비스를 파는 것은 서비스 수출이다. 서비스가 국내에서 제공되더라도 산 사람이 비거주자이고 외국의 돈이 베사로 들어온다. 그래서 경상수지의 대변에 기록한다.", "strategy": "1. 실물 거래와 자산 거래를 나눈다.\\n2. 돈이 나라 안으로 들어오는지 밖으로 나가는지 적는다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Assume that an economy has idle capacity, fixed prices, and no imports and that its marginal propensity to save is between zero and one. Why is the lump-sum tax multiplier smaller in absolute value than the spending multiplier?', NULL, 'NONE', '["Consumption falls after a tax cut.", "Part of a tax cut is saved.", "All government spending is saved at first.", "All tax relief is spent immediately.", "Taxes are counted in GDP as purchases."]', 'B', 1, '정답 (B) Part of a tax cut is saved.
근거: marginal propensity to save is between zero and one (0과 1 사이의 한계저축성향)
풀이: 정부가 상품을 구입하면 그 금액 전부가 첫 지출이 된다. 세금을 같은 액수만큼 줄여 주면 가계는 가처분소득 증가분 중 한계소비성향에 해당하는 부분만 처음에 지출한다.
오답 풀이
(A) 소득이 늘었을 때 일부를 소비하는 가계라면 감세가 소비를 줄인다는 설명은 부호가 반대다.
(C) 정부 구매는 기업의 생산물에 대한 실제 수요다. 이후 수령자의 저축 결정과 첫 구매를 혼동했다.
(D) 감세분이 전부 소비되려면 한계저축성향이 0이어야 한다. 문제는 한계저축성향이 0보다 크다고 했다.
(E) 정부가 세금을 거두는 행위와 그 세금으로 최종재를 구매하는 행위를 같은 항목으로 계산했다.
[어휘] tax multiplier 조세승수, spending multiplier 지출승수', 43, '{"translation": "유휴 설비가 있고 물가가 고정이며 수입이 없다. 한계저축성향이 0과 1 사이일 때 정액세승수의 절댓값이 지출승수보다 작은 이유는?\\n(A) 감세로 소비가 감소한다.\\n(B) 감세액 일부가 저축된다.\\n(C) 정부 지출이 처음에 전액 저축된다.\\n(D) 감세액은 즉시 전액 소비된다.\\n(E) 조세가 구매로 GDP에 들어간다.", "vocab": [["tax multiplier", "조세승수"], ["spending multiplier", "지출승수"]], "solution": "정부가 상품을 구입하면 그 금액 전부가 첫 지출이 된다. 세금을 같은 액수만큼 줄여 주면 가계는 가처분소득 증가분 중 한계소비성향에 해당하는 부분만 처음에 지출한다.", "strategy": "1. 각 정책의 첫 지출액을 구분한다.\\n2. 처음 지출이 얼마나 되는지에 따라 이어지는 소비의 합도 달라진다는 점을 본다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Finding suitable jobs becomes permanently harder for workers, and structural unemployment increases. Frictional unemployment and expected inflation do not change. What will happen to the natural rate of unemployment and the long-run Phillips curve?', NULL, 'NONE', '["The natural rate will not change, and the curve will shift to the left.", "The natural rate will decrease, and the curve will shift to the left.", "The natural rate will increase, and the curve will not shift.", "The natural rate will not change, and the curve will shift to the right.", "The natural rate will increase, and the curve will shift to the right."]', 'E', 1, '정답 (E) The natural rate will increase, and the curve will shift to the right.
근거: structural unemployment increases (구조적 실업 증가)
풀이: 경기와 무관하게 일자리와 구직자의 연결이 어려워지면 마찰적 실업이 일정해도 구조적 실업 증가분만큼 자연실업률이 높아진다. 장기 필립스 곡선은 새 자연실업률에 맞춰 오른쪽으로 이동한다.
오답 풀이
(A) 장기 곡선이 왼쪽으로 움직인다는 것은 지속 가능한 실업률이 낮아졌다는 뜻이므로 불변이라는 설명과 모순된다.
(B) 근로자의 숙련과 일자리의 요구가 더 잘 맞게 되어 구조적 실업이 감소할 때의 결과다. 여기서는 근로자가 알맞은 일자리를 찾기가 더 어려워졌다.
(C) 기대 인플레이션 고정을 근거로 장기 곡선을 고정했다. 이 선은 노동시장의 구조 변화에 반응한다.
(D) 곡선이 오른쪽으로 이동한다는 뒷부분은 맞다. 그러나 장기 필립스 곡선은 자연실업률에 세운 수직선이므로 자연실업률이 그대로면 곡선도 이동할 수 없다.
[어휘] structural unemployment 구조적 실업, frictional unemployment 마찰적 실업', 44, '{"translation": "근로자가 알맞은 일자리를 찾기가 영구적으로 어려워져 구조적 실업이 증가한다. 마찰적 실업과 기대 인플레이션은 변하지 않는다. 자연실업률과 장기 필립스 곡선은 어떻게 되는가?\\n(A) 자연실업률은 불변이고 곡선은 왼쪽으로 이동한다.\\n(B) 자연실업률이 하락하고 곡선도 왼쪽으로 이동한다.\\n(C) 자연실업률이 상승하지만 곡선은 이동하지 않는다.\\n(D) 자연실업률은 불변이고 곡선은 오른쪽으로 이동한다.\\n(E) 자연실업률이 상승하고 곡선은 오른쪽으로 이동한다.", "vocab": [["structural unemployment", "구조적 실업"], ["frictional unemployment", "마찰적 실업"]], "solution": "경기와 무관하게 일자리와 구직자의 연결이 어려워지면 마찰적 실업이 일정해도 구조적 실업 증가분만큼 자연실업률이 높아진다. 장기 필립스 곡선은 새 자연실업률에 맞춰 오른쪽으로 이동한다.", "strategy": "1. 경기적 실업을 제외한 요소를 합친다.\\n2. 장기 관계를 나타내는 선의 가로 좌표를 점검한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'In an economy with limited reserves, the central bank raises the required reserve ratio. Banks have no excess reserves, and the central bank does not provide additional reserves. How will the maximum money multiplier and the maximum amount of loans that banks’ reserves can support change?', NULL, 'NONE', '["Both will decrease.", "The multiplier will increase, and the maximum amount of loans will decrease.", "Neither will change.", "Both will increase.", "The multiplier will decrease, and the maximum amount of loans will increase."]', 'A', 1, '정답 (A) Both will decrease.
근거: raises the required reserve ratio (지급준비율 인상)
풀이: 통화승수의 최댓값은 법정지급준비율의 역수다. 비율이 높아지면 같은 지급준비금으로 뒷받침할 수 있는 예금이 줄어든다. 추가 준비금도 없으므로 은행이 유지할 수 있는 대출의 최대 금액도 감소한다.
오답 풀이
(B) 대출이 제약된다는 점은 맞지만 통화승수 식에서 준비율은 분모에 있으므로 승수가 커지지 않는다.
(C) 준비금의 총량은 그대로여도 두 값은 변한다. 비율이 상승하면 역수인 통화승수가 작아지고, 의무로 보유할 금액이 늘어 유지할 수 있는 대출의 최대 금액이 감소한다.
(D) 법정지급준비율을 내렸을 때의 결과다. 비율을 올리면 은행이 의무로 보유할 금액이 늘어 두 값이 모두 감소한다.
(E) 새로 공급된 준비금도 없고 기존 초과분도 없어 더 많은 돈을 대출할 재원이 생기지 않는다.
[어휘] money multiplier 통화승수, required reserve ratio 법정지급준비율, maximum amount of loans 최대 대출액', 45, '{"translation": "지급준비금이 제한적인 경제에서 중앙은행이 법정지급준비율을 올린다. 은행에는 초과지급준비금이 없고 중앙은행은 준비금을 더 공급하지 않는다. 최대 통화승수와 은행의 지급준비금으로 유지할 수 있는 최대 대출액은 어떻게 변하는가?\\n(A) 둘 다 감소한다.\\n(B) 승수는 커지고 최대 대출액은 감소한다.\\n(C) 둘 다 변하지 않는다.\\n(D) 둘 다 증가한다.\\n(E) 승수는 작아지고 최대 대출액은 증가한다.", "vocab": [["money multiplier", "통화승수"], ["required reserve ratio", "법정지급준비율"], ["maximum amount of loans", "최대 대출액"]], "solution": "통화승수의 최댓값은 법정지급준비율의 역수다. 비율이 높아지면 같은 지급준비금으로 뒷받침할 수 있는 예금이 줄어든다. 추가 준비금도 없으므로 은행이 유지할 수 있는 대출의 최대 금액도 감소한다.", "strategy": "1. 제도와 준비금 보유 상태를 확인한다.\\n2. 예금 한 단위마다 남겨야 하는 금액의 변화를 추적한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'An economy returned to full employment with no change in aggregate demand or long-run aggregate supply. During the adjustment, the price level fell. Which of the following best explains this outcome?', NULL, 'NONE', '["The economy began with an inflationary gap, and nominal wages increased.", "The economy began with an inflationary gap, and nominal wages decreased.", "The economy began with a recessionary gap, and nominal wages increased.", "The economy began with a recessionary gap, and expected inflation increased.", "The economy began with a recessionary gap, and nominal wages decreased."]', 'E', 1, '정답 (E) The economy began with a recessionary gap, and nominal wages decreased.
근거: no change in aggregate demand … the price level fell (총수요 불변, 물가 하락)
풀이: 총수요가 그대로인데 물가가 하락했다면 단기 총공급이 증가한 것이다. 산출이 완전고용보다 적으면 실업이 많아 명목임금이 내려간다. 생산비가 줄어 단기 총공급곡선이 오른쪽으로 이동하고, 물가는 하락하며 산출은 완전고용 수준으로 돌아온다.
오답 풀이
(A) 인플레이션 갭에서 임금이 오르면 단기 총공급이 감소해 완전고용으로 돌아온다. 이때 물가는 하락하지 않고 상승한다.
(B) 산출이 완전고용보다 많으면 노동이 부족해 임금이 올라간다. 임금이 내려가면 산출이 더 늘어 갭이 줄지 않는다.
(C) 실업이 많은 상태에서는 임금이 오르기 어렵다. 임금이 오르면 산출이 더 줄어 완전고용에서 멀어진다.
(D) 기대 인플레이션이 상승하면 임금과 가격을 더 올리므로 단기 총공급이 감소한다. 물가가 상승하고 산출은 더 감소한다.
[어휘] full employment 완전고용, recessionary gap 경기침체 갭, inflationary gap 인플레이션 갭', 46, '{"translation": "총수요와 장기 총공급의 변화 없이 경제가 완전고용으로 돌아왔다. 조정 과정에서 물가수준은 하락했다. 이 결과를 가장 잘 설명하는 것은?\\n(A) 인플레이션 갭에서 시작했고 명목임금이 상승했다.\\n(B) 인플레이션 갭에서 시작했고 명목임금이 하락했다.\\n(C) 경기침체 갭에서 시작했고 명목임금이 상승했다.\\n(D) 경기침체 갭에서 시작했고 기대 인플레이션이 상승했다.\\n(E) 경기침체 갭에서 시작했고 명목임금이 하락했다.", "vocab": [["full employment", "완전고용"], ["recessionary gap", "경기침체 갭"], ["inflationary gap", "인플레이션 갭"]], "solution": "총수요가 그대로인데 물가가 하락했다면 단기 총공급이 증가한 것이다. 산출이 완전고용보다 적으면 실업이 많아 명목임금이 내려간다. 생산비가 줄어 단기 총공급곡선이 오른쪽으로 이동하고, 물가는 하락하며 산출은 완전고용 수준으로 돌아온다.", "strategy": "1. 총수요가 고정일 때 물가를 낮추는 곡선의 이동을 찾는다.\\n2. 그 이동을 일으키는 임금의 변화와 처음의 갭을 연결한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Net financial capital outflows from Ordel increased even though Ordel’s nominal interest rate did not change. Assume that risk and expected exchange rates did not change. Which of the following best explains this outcome?', NULL, 'NONE', '["Real interest rates in Ordel and in other countries increased by the same amount.", "Foreign real interest rates increased, and expected inflation in Ordel did not change.", "Foreign real interest rates decreased, and expected inflation in Ordel did not change.", "Real interest rates in Ordel increased, and foreign real interest rates did not change.", "Real interest rates in Ordel and in other countries decreased by the same amount."]', 'B', 1, '정답 (B) Foreign real interest rates increased, and expected inflation in Ordel did not change.
근거: outflows from Ordel increased / nominal interest rate did not change (유출 증가, 명목 이자율 불변)
풀이: 금융자본은 실질 수익이 높은 곳으로 움직인다. 오르델의 명목 이자율과 기대 인플레이션이 그대로면 실질 이자율도 그대로다. 외국의 실질 이자율이 상승하면 외국 자산의 수익이 상대적으로 높아져 오르델에서 나가는 자본이 증가한다.
오답 풀이
(A) 양쪽이 같은 폭으로 상승하면 이자율의 차이는 변하지 않는다. 외국 자산이 상대적으로 더 유리해지지 않으므로 유출이 증가하지 않는다.
(C) 외국의 실질 이자율이 내려가면 외국 자산의 매력이 줄어든다. 오르델에서 나가는 자본은 증가하지 않고 감소한다.
(D) 오르델의 실질 이자율이 상승하면 오르델 자산의 수익이 높아진다. 자본의 흐름은 유출이 아니라 유입 쪽으로 바뀐다.
(E) 양쪽이 같은 폭으로 하락해도 상대적인 수익은 그대로다. 자본을 외국으로 더 옮길 까닭이 생기지 않는다.
[어휘] capital outflow 자본 유출, real interest rate 실질 이자율, expected inflation 기대 인플레이션', 47, '{"translation": "오르델의 명목 이자율은 변하지 않았는데 오르델에서 나가는 순금융자본 유출이 증가했다. 위험과 예상 환율은 변하지 않았다. 이 결과를 가장 잘 설명하는 것은?\\n(A) 오르델과 외국의 실질 이자율이 같은 폭으로 상승했다.\\n(B) 외국의 실질 이자율이 상승했고 오르델의 기대 인플레이션은 변하지 않았다.\\n(C) 외국의 실질 이자율이 하락했고 오르델의 기대 인플레이션은 변하지 않았다.\\n(D) 오르델의 실질 이자율이 상승했고 외국의 실질 이자율은 변하지 않았다.\\n(E) 오르델과 외국의 실질 이자율이 같은 폭으로 하락했다.", "vocab": [["capital outflow", "자본 유출"], ["real interest rate", "실질 이자율"], ["expected inflation", "기대 인플레이션"]], "solution": "금융자본은 실질 수익이 높은 곳으로 움직인다. 오르델의 명목 이자율과 기대 인플레이션이 그대로면 실질 이자율도 그대로다. 외국의 실질 이자율이 상승하면 외국 자산의 수익이 상대적으로 높아져 오르델에서 나가는 자본이 증가한다.", "strategy": "1. 두 나라의 실질 이자율을 각각 정한다.\\n2. 그 차이가 어느 쪽으로 벌어졌는지 보고 자본의 방향을 정한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'A production possibilities curve for sensors and grain is bowed out from the origin. Which of the following best explains this shape?', NULL, 'NONE', '["Some resources are unemployed.", "Technology improves only in sensor production.", "Resources differ in how well suited they are to making each good.", "All resources are equally well suited to making both goods.", "Consumers prefer sensors to grain."]', 'C', 1, '정답 (C) Resources differ in how well suited they are to making each good.
근거: bowed out from the origin (원점에서 바깥으로 볼록)
풀이: 센서를 늘릴 때 처음에는 센서 생산에 알맞은 자원부터 옮기므로 포기하는 곡물이 적다. 더 늘리려면 곡물 생산에 알맞은 자원까지 옮겨야 한다. 그래서 센서 하나를 더 만들 때 포기하는 곡물이 점점 많아지고 곡선은 바깥으로 볼록해진다.
오답 풀이
(A) 자원이 놀고 있으면 경제는 곡선 안쪽의 점에 있다. 곡선 자체의 모양이 바뀌는 것은 아니다.
(B) 한 재화의 기술만 좋아지면 그 재화 쪽 끝점이 바깥으로 이동한다. 이는 곡선의 이동이며 처음부터 볼록한 까닭이 아니다.
(D) 모든 자원이 두 재화에 똑같이 알맞다면 기회비용이 일정하다. 생산가능곡선은 볼록하지 않고 직선이 된다.
(E) 선호는 곡선 위의 어느 점을 고를지에 영향을 준다. 곡선은 자원과 기술로 만들 수 있는 양만 나타낸다.
[어휘] bowed out 바깥으로 볼록한, origin 원점, resources 자원', 48, '{"translation": "센서와 곡물의 생산가능곡선이 원점에서 바깥쪽으로 볼록하다. 이 모양을 가장 잘 설명하는 것은?\\n(A) 일부 자원이 실업 상태다.\\n(B) 센서 생산 기술만 발전한다.\\n(C) 자원마다 각 재화를 만드는 데 알맞은 정도가 다르다.\\n(D) 모든 자원이 두 재화를 만드는 데 똑같이 알맞다.\\n(E) 소비자가 곡물보다 센서를 선호한다.", "vocab": [["bowed out", "바깥으로 볼록한"], ["origin", "원점"], ["resources", "자원"]], "solution": "센서를 늘릴 때 처음에는 센서 생산에 알맞은 자원부터 옮기므로 포기하는 곡물이 적다. 더 늘리려면 곡물 생산에 알맞은 자원까지 옮겨야 한다. 그래서 센서 하나를 더 만들 때 포기하는 곡물이 점점 많아지고 곡선은 바깥으로 볼록해진다.", "strategy": "1. 곡선의 기울기가 뜻하는 기회비용을 떠올린다.\\n2. 기회비용이 점점 커지는 까닭을 찾는다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Over ten years, Country X’s real GDP per hour worked rose steadily, although its capital stock per hour worked did not change. Which of the following government policies best explains this outcome?', NULL, 'NONE', '["Tax incentives that increased the machinery available per hour of work", "Funding for research that improved production technology", "Pension changes that encouraged more older people to work", "One-time transfer payments that increased consumption spending", "Bond purchases by the central bank that increased the money supply"]', 'B', 1, '정답 (B) Funding for research that improved production technology
근거: capital stock per hour worked did not change (근로시간당 자본량 불변)
풀이: 근로시간당 실질 GDP는 노동생산성이다. 노동생산성은 근로시간당 자본이 늘거나 기술이 발전하면 높아진다. 자본량이 그대로이므로 보기 가운데 이 결과를 설명할 수 있는 것은 기술의 발전이다. 연구 지원으로 생산 기술이 좋아지면 같은 자본과 같은 시간으로 더 많이 생산한다.
오답 풀이
(A) 근로시간당 쓸 수 있는 기계가 늘면 근로시간당 자본량이 증가한다. 자본량이 변하지 않았다는 조건과 맞지 않는다.
(C) 고령자가 더 많이 일하면 전체 근로시간과 전체 GDP가 증가한다. 근로시간당 산출이 10년 동안 꾸준히 오른 까닭은 되지 않는다.
(D) 일회성 이전지출은 소비를 잠시 늘린다. 10년 동안 이어진 근로시간당 산출의 증가를 설명하지 못한다.
(E) 화폐공급을 늘리면 단기에 총수요가 증가하지만 장기에는 물가만 오른다. 또 정부가 아니라 중앙은행의 정책이다.
[어휘] per hour worked 근로시간당, capital stock 자본량, tax incentive 세제 혜택', 49, '{"translation": "10년 동안 X국의 근로시간당 실질 GDP가 꾸준히 증가했지만 근로시간당 자본량은 변하지 않았다. 이 결과를 가장 잘 설명하는 정부 정책은?\\n(A) 근로시간당 쓸 수 있는 기계를 늘린 세제 혜택\\n(B) 생산 기술을 개선한 연구에 대한 지원\\n(C) 더 많은 고령자가 일하도록 유도한 연금 개편\\n(D) 소비 지출을 늘린 일회성 이전지출\\n(E) 화폐공급을 늘린 중앙은행의 채권 매입", "vocab": [["per hour worked", "근로시간당"], ["capital stock", "자본량"], ["tax incentive", "세제 혜택"]], "solution": "근로시간당 실질 GDP는 노동생산성이다. 노동생산성은 근로시간당 자본이 늘거나 기술이 발전하면 높아진다. 자본량이 그대로이므로 보기 가운데 이 결과를 설명할 수 있는 것은 기술의 발전이다. 연구 지원으로 생산 기술이 좋아지면 같은 자본과 같은 시간으로 더 많이 생산한다.", "strategy": "1. 문제에서 변하지 않았다고 한 요인을 바꾸는 보기를 지운다.\\n2. 남은 보기에서 오랜 기간 생산성을 높이는 것을 고른다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'A machine costs 900 sols. The exchange rate changes from 3 sols per lir to 4 sols per lir. By how many lirs does the cost of the machine decrease?', NULL, 'NONE', '["75", "100", "225", "300", "900"]', 'A', 1, '정답 (A) 75
근거: from 3 sols per lir to 4 sols per lir (1리르당 솔이 3에서 4로)
풀이: 솔로 표시한 기계 가격을 리르 한 단위가 살 수 있는 솔의 수로 나눈다. 이전에는 900÷3=300리르, 새로는 900÷4=225리르이므로 감소액은 300−225=75리르다.
오답 풀이
(B) 솔 기준 환율의 증가율을 리르 표시 가격에 그대로 적용했다. 역수의 변화율은 다르다.
(C) 새 조건으로 환산한 225리르만 구해 놓고 이전 지출에서 얼마나 줄었는지 계산하지 않았다.
(D) 900을 3으로 나눈 값은 환율이 바뀌기 전의 구입액일 뿐 두 시점의 차이가 아니다.
(E) 900은 처음부터 고정된 솔화 표시 가격이다. 리르 단위의 절약 금액과 단위부터 다르다.
[어휘] exchange rate 환율, per lir 1리르당', 50, '{"translation": "기계 가격은 900솔이다. 환율이 1리르당 3솔에서 1리르당 4솔로 바뀐다. 기계 구입 비용은 몇 리르 감소하는가?\\n(A) 75\\n(B) 100\\n(C) 225\\n(D) 300\\n(E) 900", "vocab": [["exchange rate", "환율"], ["per lir", "1리르당"]], "solution": "솔로 표시한 기계 가격을 리르 한 단위가 살 수 있는 솔의 수로 나눈다. 이전에는 900÷3=300리르, 새로는 900÷4=225리르이므로 감소액은 300−225=75리르다.", "strategy": "1. 환율에서 분모 단위를 확인한다.\\n2. 각 시점의 가격을 환산한 뒤 차액을 구한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'In an economy with limited reserves, government purchases increase while the central bank sells bonds and the money supply decreases. Assume that the short-run aggregate supply curve slopes upward. In the short run, what will happen to aggregate demand and the nominal interest rate?', NULL, 'NONE', '["Aggregate demand will decrease, and the nominal interest rate will increase.", "Both aggregate demand and the nominal interest rate will increase.", "Both aggregate demand and the nominal interest rate will decrease.", "The change in aggregate demand will be indeterminate, and the nominal interest rate will increase.", "Aggregate demand will increase, and the nominal interest rate will decrease."]', 'D', 1, '정답 (D) The change in aggregate demand will be indeterminate, and the nominal interest rate will increase.
근거: government purchases increase / the money supply decreases (재정 확대와 통화 긴축)
풀이: 정부 구매 증가는 총수요를 늘리고 화폐공급 감소는 총수요를 줄인다. 두 효과의 크기를 모르므로 총수요의 변화는 알 수 없다. 이자율은 다르다. 정부 구매 증가는 소득과 화폐수요를 늘려 이자율을 올리고, 화폐공급 감소도 이자율을 올린다. 두 정책의 방향이 같으므로 명목 이자율은 상승한다.
오답 풀이
(A) 통화 긴축이 정부 구매의 수요 확대분보다 크다는 가정이 있어야 총수요 감소를 확정할 수 있다.
(B) 재정 확대가 통화 긴축을 압도한다는 크기 정보가 없으므로 총수요 증가를 단정할 수 없다.
(C) 총수요는 두 정책의 크기를 모르면 감소한다고 단정할 수 없다. 이자율은 정부 구매 증가와 화폐공급 감소가 각각 올리므로 하락하지 않는다.
(E) 재정 확대만 보면 총수요는 증가하지만 통화 긴축이 반대로 작용해 확정할 수 없다. 정부 구매 증가와 화폐공급 감소는 각각 이자율을 올리므로 이자율은 하락하지 않고 상승한다.
[어휘] aggregate demand 총수요, money supply 화폐공급', 51, '{"translation": "지급준비금이 제한적인 경제에서 정부 구매가 증가하는 동시에 중앙은행이 채권을 팔아 화폐공급이 감소한다. 단기 총공급곡선은 우상향한다. 단기에 총수요와 명목 이자율은 어떻게 되는가?\\n(A) 총수요는 감소하고 명목 이자율은 상승한다.\\n(B) 총수요는 증가하고 명목 이자율은 상승한다.\\n(C) 총수요는 감소하고 명목 이자율은 하락한다.\\n(D) 총수요 변화는 알 수 없고 명목 이자율은 상승한다.\\n(E) 총수요는 증가하고 명목 이자율은 하락한다.", "vocab": [["aggregate demand", "총수요"], ["money supply", "화폐공급"]], "solution": "정부 구매 증가는 총수요를 늘리고 화폐공급 감소는 총수요를 줄인다. 두 효과의 크기를 모르므로 총수요의 변화는 알 수 없다. 이자율은 다르다. 정부 구매 증가는 소득과 화폐수요를 늘려 이자율을 올리고, 화폐공급 감소도 이자율을 올린다. 두 정책의 방향이 같으므로 명목 이자율은 상승한다.", "strategy": "1. 정책별로 총수요와 금리 효과를 표에 적는다.\\n2. 효과의 방향이 일치하는 열을 구별한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'In a simple closed-economy model, lump-sum taxes and government purchases increase by the same amount. Prices are fixed, there is no crowding out, investment does not change, and the marginal propensity to consume is between zero and one. What will happen to equilibrium income and the government’s budget balance?', NULL, 'NONE', '["Income will increase, and the budget balance will not change.", "Both income and the budget balance will increase.", "Both income and the budget balance will decrease.", "Neither income nor the budget balance will change.", "Income will decrease, and the budget balance will not change."]', 'A', 1, '정답 (A) Income will increase, and the budget balance will not change.
근거: increase by the same amount (정액세와 정부 구매의 같은 크기 증가)
풀이: 추가 정부 구매는 전액 지출되지만 증세로 감소하는 소비는 그중 일부이므로 총지출과 균형 소득이 늘어난다. 세입과 지출은 같은 금액만큼 증가하므로 재정수지가 변하지 않는다.
오답 풀이
(B) 세입이 늘어도 정부 구매가 정확히 같은 금액만큼 증가한다. 재정수지는 세입에서 지출을 뺀 값이므로 변하지 않는다.
(C) 증세로 감소한 소비만 보고 같은 금액의 정부 구매를 빠뜨렸다. 세입과 지출이 같은 크기로 증가하므로 재정수지도 악화되지 않는다.
(D) 세입과 정부 구매가 같게 늘어도 가계 소비가 세금 증가분 전액만큼 감소하지는 않는다.
(E) 한계소비성향이 1보다 작으면 구매 확대보다 증세의 소비 위축이 작아 소득 감소로 끝나지 않는다.
[어휘] lump-sum 정액의, budget balance 재정수지', 52, '{"translation": "단순한 폐쇄경제 모형에서 정액세와 정부 구매가 같은 금액만큼 증가한다. 물가는 고정이고 구축효과가 없으며 투자는 변하지 않고 한계소비성향은 0과 1 사이다. 균형 소득과 정부의 재정수지는 어떻게 되는가?\\n(A) 소득은 증가하고 재정수지는 변하지 않는다.\\n(B) 소득과 재정수지 모두 증가한다.\\n(C) 소득과 재정수지 모두 감소한다.\\n(D) 두 값 모두 변하지 않는다.\\n(E) 소득은 감소하고 재정수지는 변하지 않는다.", "vocab": [["lump-sum", "정액의"], ["budget balance", "재정수지"]], "solution": "추가 정부 구매는 전액 지출되지만 증세로 감소하는 소비는 그중 일부이므로 총지출과 균형 소득이 늘어난다. 세입과 지출은 같은 금액만큼 증가하므로 재정수지가 변하지 않는다.", "strategy": "1. 두 지출 효과에 각 승수를 적용한다.\\n2. 재정수지에는 승수를 적용하지 않는다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'During a year, a country’s residents buy more foreign assets than foreigners buy of that country’s assets. The balance of payments has only a current account and a financial account, and there are no changes in official reserves or statistical errors. Which of the following must accompany this net financial outflow?', NULL, 'NONE', '["A current account surplus", "A current account deficit", "A trade deficit in goods", "A balanced current account", "A government budget surplus"]', 'A', 1, '정답 (A) A current account surplus
근거: net financial outflow (순금융유출)
풀이: 거주자의 해외 자산 취득이 더 많으므로 금융계정에서 돈이 나라 밖으로 순유출된다. 국제수지에서 경상수지와 금융계정의 합은 0이다. 다른 항목이 없으므로 경상수지에서 같은 크기의 흑자가 나야 한다.
오답 풀이
(B) 경상 적자도 해외로 지급할 순금액을 만들기 때문에 자산 순매입에 필요한 자금을 충당하지 못한다.
(C) 상쇄해야 하는 것은 상품, 서비스, 소득 등을 모두 합친 경상수지다. 상품수지가 적자여도 서비스와 소득에서 더 벌 수 있으므로 상품수지 적자가 반드시 생기는 것은 아니다.
(D) 경상거래가 정확히 균형이면 주어진 자산 거래의 순유출을 메울 항목이 남지 않는다.
(E) 정부의 세입과 세출은 국내 재정 장부에 기록되므로 국제수지에서 직접 짝을 이루는 항목이 아니다.
[어휘] foreign assets 해외 자산, current account surplus 경상수지 흑자', 53, '{"translation": "한 해 동안 어느 나라의 거주자가 산 해외 자산이 외국인이 산 그 나라 자산보다 많다. 국제수지는 경상수지와 금융계정으로만 이루어지고, 준비자산 변동과 통계 오차는 없다. 이 순금융유출과 반드시 함께 나타나는 것은?\\n(A) 경상수지 흑자\\n(B) 경상수지 적자\\n(C) 상품수지 적자\\n(D) 경상수지 균형\\n(E) 정부 재정 흑자", "vocab": [["foreign assets", "해외 자산"], ["current account surplus", "경상수지 흑자"]], "solution": "거주자의 해외 자산 취득이 더 많으므로 금융계정에서 돈이 나라 밖으로 순유출된다. 국제수지에서 경상수지와 금융계정의 합은 0이다. 다른 항목이 없으므로 경상수지에서 같은 크기의 흑자가 나야 한다.", "strategy": "1. 자산 거래에서 자금 유출입을 표시한다.\\n2. 나머지 계정이 가져야 할 반대 방향을 찾는다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'In a banking system with ample reserves, the prices of previously issued bonds fell and interest-sensitive spending decreased. Which of the following best explains these outcomes?', NULL, 'NONE', '["The central bank increased its administered interest rates.", "The central bank decreased the interest rate paid on reserves.", "The central bank purchased a large quantity of government bonds.", "The government reduced its borrowing.", "The expected inflation rate decreased."]', 'A', 1, '정답 (A) The central bank increased its administered interest rates.
근거: prices of previously issued bonds fell / spending decreased (채권 가격 하락과 지출 감소)
풀이: 기존 채권의 가격이 하락했다는 것은 시장 이자율이 상승했다는 뜻이다. 지급준비금이 풍부한 제도에서는 중앙은행이 지급준비금 이자율 같은 관리 금리를 올려 시장 이자율을 높인다. 이자율이 오르면 투자와 내구재 소비처럼 빌려서 하는 지출이 감소한다.
오답 풀이
(B) 지급준비금 이자율을 내리면 시장 이자율도 하락한다. 기존 채권의 가격은 오르고 투자는 증가한다.
(C) 국채를 대량으로 사들이면 채권 수요가 늘어 채권 가격이 상승한다. 문제에서는 가격이 하락했다.
(D) 정부가 덜 빌리면 대부자금 수요가 줄어 이자율이 하락한다. 이자율에 민감한 지출은 증가하는 쪽으로 움직인다.
(E) 실질 이자율이 그대로일 때 기대 인플레이션이 낮아지면 명목 이자율이 하락한다. 고정된 금액을 주는 기존 채권의 가격은 오르게 된다.
[어휘] ample reserves 풍부한 지급준비금, administered interest rate 관리 금리, interest-sensitive 이자율에 민감한', 54, '{"translation": "지급준비금이 풍부한 은행 제도에서 기존에 발행된 채권의 가격이 하락하고 이자율에 민감한 지출이 감소했다. 이를 가장 잘 설명하는 것은?\\n(A) 중앙은행이 관리 금리를 인상했다.\\n(B) 중앙은행이 지급준비금 이자율을 인하했다.\\n(C) 중앙은행이 국채를 대량 매입했다.\\n(D) 정부가 차입을 줄였다.\\n(E) 기대 인플레이션율이 하락했다.", "vocab": [["ample reserves", "풍부한 지급준비금"], ["administered interest rate", "관리 금리"], ["interest-sensitive", "이자율에 민감한"]], "solution": "기존 채권의 가격이 하락했다는 것은 시장 이자율이 상승했다는 뜻이다. 지급준비금이 풍부한 제도에서는 중앙은행이 지급준비금 이자율 같은 관리 금리를 올려 시장 이자율을 높인다. 이자율이 오르면 투자와 내구재 소비처럼 빌려서 하는 지출이 감소한다.", "strategy": "1. 채권 가격의 변화로 이자율의 방향을 알아낸다.\\n2. 풍부한 지급준비금 제도에서 그 방향으로 움직이는 정책을 찾는다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Real GDP increases from $480 billion to $540 billion while the population increases from 24 million to 30 million. What is the percentage change in real GDP per capita?', NULL, 'NONE', '["−12.5%", "−10%", "10%", "12.5%", "25%"]', 'B', 1, '정답 (B) −10%
근거: 480 ÷ 24, 540 ÷ 30 (두 시점의 1인당 실질 GDP)
풀이: 처음의 1인당 실질 GDP는 4,800억 달러÷2,400만 명=2만 달러다. 나중은 5,400억 달러÷3,000만 명=1만 8,000달러다. 변화율은 (18,000−20,000)÷20,000×100=−10%다. 전체 생산이 증가해도 인구가 더 빨리 증가하면 1인당 값은 감소한다.
오답 풀이
(A) 총생산 증가율 12.5%에서 인구 증가율 25%를 단순히 빼면 정확한 비율 변화가 나오지 않는다.
(C) 변화의 크기 10%는 맞지만 부호가 반대다. 1인당 실질 GDP는 2만 달러에서 1만 8,000달러로 감소했다.
(D) 전체 실질 GDP의 증가율이다. 생산물을 나눌 인구가 그보다 더 빠르게 늘었다.
(E) 인구 증가율을 계산한 값이다. 인구는 1인당 실질 GDP의 분모이므로 인구만 늘면 1인당 값은 오히려 감소한다.
[어휘] per capita 1인당, population 인구, real GDP 실질 GDP', 55, '{"translation": "실질 GDP가 4,800억 달러에서 5,400억 달러로, 인구가 2,400만 명에서 3,000만 명으로 증가한다. 1인당 실질 GDP의 변화율은?\\n(A) −12.5%\\n(B) −10%\\n(C) 10%\\n(D) 12.5%\\n(E) 25%", "vocab": [["per capita", "1인당"], ["population", "인구"], ["real GDP", "실질 GDP"]], "solution": "처음의 1인당 실질 GDP는 4,800억 달러÷2,400만 명=2만 달러다. 나중은 5,400억 달러÷3,000만 명=1만 8,000달러다. 변화율은 (18,000−20,000)÷20,000×100=−10%다. 전체 생산이 증가해도 인구가 더 빨리 증가하면 1인당 값은 감소한다.", "strategy": "1. 시기별로 먼저 인구로 나눈다.\\n2. 출발 시점의 1인당 수치를 분모에 놓는다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Belmar’s currency, the bel, appreciates against the currencies of all its trading partners. The prices of goods in each country’s own currency do not change, and buyers respond to changes in relative prices. What will happen to the quantities of Belmar’s exports and imports?', NULL, 'NONE', '["Both exports and imports will increase.", "Neither exports nor imports will change.", "Exports will decrease, and imports will increase.", "Both exports and imports will decrease.", "Exports will increase, and imports will decrease."]', 'C', 1, '정답 (C) Exports will decrease, and imports will increase.
근거: appreciates against the currencies of all its trading partners (모든 교역국 통화에 대해 절상)
풀이: 외국 고객이 같은 벨화 가격을 지불하려면 자국 돈을 더 써야 하므로 벨마르의 수출량은 감소한다. 반대로 벨마르 주민에게는 외국산이 저렴해져 수입량이 증가한다.
오답 풀이
(A) 벨마르 주민의 해외 구매력이 커졌다는 사실을 외국 고객의 벨마르 제품 구매에도 똑같이 적용했다.
(B) 현지 통화 표시 가격이 그대로라도 교환 비율이 바뀌면 구매자가 체감하는 상대 가격은 달라진다.
(D) 자국 통화로 더 많은 외화를 얻을 수 있게 되었으므로 수입품 수요가 줄어든다는 가정은 맞지 않는다.
(E) 벨화가 약해졌을 때 외국인이 더 싸게 구입하고 벨마르 주민은 수입을 줄이는 효과를 적용했다.
[어휘] appreciate (통화 가치가) 절상되다, trading partner 교역 상대국', 56, '{"translation": "벨마르의 통화인 벨의 가치가 모든 교역 상대국 통화에 대해 상승한다. 각 나라 통화로 표시한 상품 가격은 변하지 않고, 구매자는 상대 가격의 변화에 반응한다. 벨마르의 수출량과 수입량은 어떻게 되는가?\\n(A) 수출량과 수입량 모두 증가한다.\\n(B) 수출량과 수입량 모두 변하지 않는다.\\n(C) 수출량은 감소하고 수입량은 증가한다.\\n(D) 수출량과 수입량 모두 감소한다.\\n(E) 수출량은 증가하고 수입량은 감소한다.", "vocab": [["appreciate", "(통화 가치가) 절상되다"], ["trading partner", "교역 상대국"]], "solution": "외국 고객이 같은 벨화 가격을 지불하려면 자국 돈을 더 써야 하므로 벨마르의 수출량은 감소한다. 반대로 벨마르 주민에게는 외국산이 저렴해져 수입량이 증가한다.", "strategy": "1. 수출품 가격을 외국 구매자의 통화로 생각한다.\\n2. 수입품에 대해서는 구매자 위치를 바꾼다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Assume that velocity is constant and that the economy is at its potential output in the long run. Which of the following describes the long-run effect of a one-time doubling of the money supply?', NULL, 'NONE', '["Real output doubles, and prices do not change.", "Prices double, and real output does not change.", "Neither real output nor prices change.", "Prices halve, and real output doubles.", "Both real output and prices double."]', 'B', 1, '정답 (B) Prices double, and real output does not change.
근거: one-time doubling of the money supply (화폐공급의 일회성 두 배 증가)
풀이: 장기에는 실질 산출이 생산요소와 기술에 의해 결정된다. 유통속도와 실질 산출을 고정하고 화폐수량식의 양쪽을 맞추려면 한 번 늘어난 화폐공급과 같은 비율로 물가가 올라야 한다.
오답 풀이
(A) 장기 생산 능력을 늘릴 자원과 기술의 변화 없이 명목 통화 증가만으로 생산량이 두 배가 되지는 않는다.
(C) 화폐공급과 유통속도의 곱이 두 배인데 명목 GDP가 그대로면 수량식의 양쪽이 일치하지 않는다.
(D) 물가를 절반으로 줄이고 산출을 두 배로 하면 곱이 처음과 같아 늘어난 화폐공급을 반영하지 못한다.
(E) 실질 생산량과 물가를 각각 두 배로 만들면 명목 지출이 네 배가 되어 통화의 증가 폭을 넘어선다.
[어휘] velocity 화폐유통속도, money supply 화폐공급, real output 실질 산출', 57, '{"translation": "유통속도가 일정하고 경제는 장기에 잠재 산출 수준에 있다. 화폐공급이 한 번 두 배로 증가할 때 장기 효과를 옳게 설명한 것은?\\n(A) 실질 산출은 두 배가 되고 물가는 변하지 않는다.\\n(B) 물가는 두 배가 되고 실질 산출은 변하지 않는다.\\n(C) 실질 산출과 물가 모두 변하지 않는다.\\n(D) 물가는 절반이 되고 실질 산출은 두 배가 된다.\\n(E) 실질 산출과 물가 모두 두 배가 된다.", "vocab": [["velocity", "화폐유통속도"], ["money supply", "화폐공급"], ["real output", "실질 산출"]], "solution": "장기에는 실질 산출이 생산요소와 기술에 의해 결정된다. 유통속도와 실질 산출을 고정하고 화폐수량식의 양쪽을 맞추려면 한 번 늘어난 화폐공급과 같은 비율로 물가가 올라야 한다.", "strategy": "1. 실질 능력을 결정하는 조건을 고정한다.\\n2. 화폐수량식 양변의 배수를 비교한다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'Consumer confidence falls at the same time that firms switch to a cheaper energy source that lowers their production costs. What will happen to the price level and real GDP in the short run?', NULL, 'NONE', '["The price level will decrease, and real GDP will increase.", "The price level will increase, and real GDP will decrease.", "The price level will decrease, and the change in real GDP will be indeterminate.", "Both the price level and real GDP will increase.", "Both the price level and real GDP will decrease."]', 'C', 1, '정답 (C) The price level will decrease, and the change in real GDP will be indeterminate.
근거: Consumer confidence falls / cheaper energy source (소비심리 악화와 에너지 가격 하락)
풀이: 소비심리 위축은 총수요를 줄이고 에너지 비용 하락은 단기 총공급을 늘려 두 변화 모두 물가를 내린다. 산출은 수요 충격으로 줄지만 공급 충격으로 늘어 순변화를 단정하기 어렵다.
오답 풀이
(A) 에너지 비용 절감이 소비 위축보다 크다는 자료가 주어져야 실질 산출 증가를 확정할 수 있다.
(B) 에너지가 비싸져 공급이 위축된 경우와 섞었다. 이 문제에서는 에너지원이 더 저렴해진다.
(D) 가계의 지출 의향이 낮아지므로 수요 확대에 따른 물가와 산출의 동반 증가를 적용할 수 없다.
(E) 수요 감소가 비용 절감의 증산 효과보다 큰 경우만 고려했다. 상대 강도는 명시되지 않았다.
[어휘] consumer confidence 소비자 신뢰, energy source 에너지원, price level 물가수준', 58, '{"translation": "소비심리가 나빠지는 동시에 기업들이 더 싼 에너지원으로 바꿔 생산비가 낮아진다. 단기에 물가수준과 실질 GDP는 어떻게 되는가?\\n(A) 물가수준은 하락하고 실질 GDP는 증가한다.\\n(B) 물가수준은 상승하고 실질 GDP는 감소한다.\\n(C) 물가수준은 하락하고 실질 GDP 변화는 알 수 없다.\\n(D) 물가수준은 상승하고 실질 GDP는 증가한다.\\n(E) 물가수준은 하락하고 실질 GDP는 감소한다.", "vocab": [["consumer confidence", "소비자 신뢰"], ["energy source", "에너지원"], ["price level", "물가수준"]], "solution": "소비심리 위축은 총수요를 줄이고 에너지 비용 하락은 단기 총공급을 늘려 두 변화 모두 물가를 내린다. 산출은 수요 충격으로 줄지만 공급 충격으로 늘어 순변화를 단정하기 어렵다.", "strategy": "1. 각 충격을 총수요와 총공급 중 하나에 배정한다.\\n2. 두 교점 변화에서 일치하는 효과를 찾는다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'In a flexible foreign exchange market, the talen depreciated while the quantity of talens exchanged stayed the same. Which of the following best explains this outcome for the country that uses the talen?', NULL, 'NONE', '["Foreign demand for its exports increased, and its residents bought more imports.", "Foreign demand for its exports decreased, and its residents bought more imports.", "Foreign demand for its exports decreased, and its residents bought fewer imports.", "Foreign demand for its exports increased, and its residents bought fewer imports.", "Foreign demand for its bonds increased, and its residents’ spending on imports did not change."]', 'B', 1, '정답 (B) Foreign demand for its exports decreased, and its residents bought more imports.
근거: depreciated while the quantity … stayed the same (가치 하락, 거래량 불변)
풀이: 외국이 이 나라의 수출품을 덜 사면 탈렌화의 수요가 감소한다. 거주자가 각 환율에서 수입품을 더 사려 하면 외화를 사려고 탈렌화를 더 내놓아 공급이 증가한다. 둘 다 탈렌화의 가치를 낮춘다. 거래량에는 반대로 작용하므로 두 효과가 서로 상쇄되면 거래량이 그대로일 수 있다.
오답 풀이
(A) 수요와 공급이 함께 증가하면 거래량은 반드시 늘어난다. 거래량이 그대로였다는 조건에 맞지 않는다.
(C) 수요와 공급이 함께 감소하면 거래량이 줄어든다. 가치가 하락할 수는 있어도 거래량이 유지되지 않는다.
(D) 수요가 증가하고 공급이 감소하면 탈렌화의 가치는 상승한다. 거래량은 그대로일 수 있지만 가치의 방향이 반대다.
(E) 외국인이 이 나라 채권을 더 사려면 탈렌화가 필요하다. 수요만 증가하므로 가치와 거래량이 모두 올라간다.
[어휘] depreciate (통화 가치가) 절하되다, flexible 변동하는, 신축적인, resident 거주자', 59, '{"translation": "변동환율 외환시장에서 탈렌화의 가치는 하락했지만 거래된 탈렌화의 양은 그대로였다. 탈렌화를 쓰는 나라의 상황 가운데 이 결과를 가장 잘 설명하는 것은?\\n(A) 수출품에 대한 외국의 수요가 증가했고 거주자가 수입품을 더 샀다.\\n(B) 수출품에 대한 외국의 수요가 감소했고 거주자가 수입품을 더 샀다.\\n(C) 수출품에 대한 외국의 수요가 감소했고 거주자가 수입품을 덜 샀다.\\n(D) 수출품에 대한 외국의 수요가 증가했고 거주자가 수입품을 덜 샀다.\\n(E) 채권에 대한 외국의 수요가 증가했고 거주자의 수입 지출은 변하지 않았다.", "vocab": [["depreciate", "(통화 가치가) 절하되다"], ["flexible", "변동하는, 신축적인"], ["resident", "거주자"]], "solution": "외국이 이 나라의 수출품을 덜 사면 탈렌화의 수요가 감소한다. 거주자가 각 환율에서 수입품을 더 사려 하면 외화를 사려고 탈렌화를 더 내놓아 공급이 증가한다. 둘 다 탈렌화의 가치를 낮춘다. 거래량에는 반대로 작용하므로 두 효과가 서로 상쇄되면 거래량이 그대로일 수 있다.", "strategy": "1. 가치를 낮추는 수요와 공급의 이동을 각각 적는다.\\n2. 두 이동이 거래량에 서로 반대로 작용하는 조합을 고른다."}'),
(@ap, 'MC', 'AP_MACRO_MC', 'A government moves from a small budget deficit to a surplus and uses the entire surplus to repay outstanding debt. Real GDP grows, and the price level is stable. What will happen to the nominal debt and the debt-to-GDP ratio?', NULL, 'NONE', '["Both will decrease.", "Neither will change.", "The debt will increase, and the ratio will decrease.", "Both will increase.", "The debt will decrease, and the ratio will increase."]', 'A', 1, '정답 (A) Both will decrease.
근거: repay outstanding debt / Real GDP grows (부채 상환과 산출 증가)
풀이: 흑자 전액으로 기존 채무를 상환하면 명목 부채 잔액은 이전보다 줄어든다. 물가가 일정한 상태에서 실질 GDP가 늘면 명목 GDP도 증가한다. 분자가 줄고 분모가 커져 GDP 대비 부채 비율은 하락한다.
오답 풀이
(B) 흑자로 빚을 갚으므로 부채는 일정하지 않고 감소한다. 부채가 그대로라고 해도 명목 GDP가 증가하므로 비율은 하락한다.
(C) 부채가 늘어도 GDP가 더 빨리 커지면 비율은 낮아지지만 흑자로 빚을 갚는 조건과 맞지 않는다.
(D) 적자를 추가 차입으로 조달한 경우와 달리 정부는 이번 회계기간에 남은 돈으로 채무를 줄인다.
(E) 분모인 명목 GDP까지 크게 감소해야 이 조합이 가능하다. 물가가 그대로이고 생산은 늘어난다.
[어휘] surplus 흑자, debt-to-GDP ratio GDP 대비 부채 비율', 60, '{"translation": "정부가 작은 재정적자에서 재정흑자로 돌아서고 흑자를 모두 기존 부채를 갚는 데 쓴다. 실질 GDP는 증가하고 물가수준은 안정적이다. 명목 부채와 GDP 대비 부채 비율은 어떻게 되는가?\\n(A) 둘 다 감소한다.\\n(B) 둘 다 일정하다.\\n(C) 부채는 증가하고 비율은 하락한다.\\n(D) 둘 다 증가한다.\\n(E) 부채는 감소하고 비율은 상승한다.", "vocab": [["surplus", "흑자"], ["debt-to-GDP ratio", "GDP 대비 부채 비율"]], "solution": "흑자 전액으로 기존 채무를 상환하면 명목 부채 잔액은 이전보다 줄어든다. 물가가 일정한 상태에서 실질 GDP가 늘면 명목 GDP도 증가한다. 분자가 줄고 분모가 커져 GDP 대비 부채 비율은 하락한다.", "strategy": "1. 흑자의 사용처로 부채 잔액을 판단한다.\\n2. 명목 GDP와 부채의 증감 방향을 따로 표시한다."}'),
(@ap, 'ESSAY', 'AP_MACRO_FRQ', '(a) On a correctly labeled graph of aggregate demand, short-run aggregate supply, and long-run aggregate supply, show each of the following for Nerith.
(i) The equilibrium real output, labeled Y1, and the equilibrium price level, labeled PL1
(ii) Full-employment output, labeled YF

(b) Assume that prices are constant, that there is no crowding out, and that taxes and imports do not change with income. Calculate the minimum increase in government purchases required to close Nerith’s output gap. Show your work.

(c) Assume instead that interest rates can change and that the government borrows to pay for the increase in purchases. Private saving behavior does not change. Draw a correctly labeled graph of the loanable funds market in Nerith, and show the effect of the increase in government borrowing on the equilibrium real interest rate.

(d) Based on the change in the real interest rate shown in part (c), will private investment in Nerith increase, decrease, or stay the same? Explain.

(e) Based only on your answer to part (d), will Nerith’s potential output in the long run be higher than, lower than, or the same as it would have been if private investment had not changed? Explain.

(f) Nerith’s currency, the nerin, is traded in a flexible foreign exchange market. Interest rates in other countries do not change.
(i) Based on the change in the real interest rate shown in part (c), will the nerin appreciate, depreciate, or stay the same in value?
(ii) Explain your answer to part (f)(i) using the demand for or the supply of the nerin.', 'Assume that the economy of Nerith is in short-run equilibrium. Nerith’s real GDP is 840 billion nerins, its full-employment output is 900 billion nerins, and its marginal propensity to consume is 0.8.', 'NONE', NULL, NULL, 0, '(a)는 가로축에 실질 GDP, 세로축에 물가수준을 적는다. AD와 SRAS가 만나는 점에서 두 축으로 선을 내려 PL1과 Y1을 적는다. 실질 GDP 840이 완전고용 산출 900보다 작으므로 수직인 LRAS는 Y1의 오른쪽에 그린다. LRAS가 교점을 지나게 그리면 (ii)의 점수를 잃는다. (b)는 갭 60을 그대로 답으로 쓰지 않는다. 한계저축성향 0.2로 승수 5를 구하고 갭을 승수로 나눈다. 식과 단위를 함께 적는다. 구축효과가 없다는 가정은 (b)에만 쓰고 (c)부터는 이자율이 변한다. (c)는 가로축에 대부자금의 양, 세로축에 실질 이자율을 적는다. 명목 이자율이라고 쓰면 안 된다. 정부가 새로 빌리므로 대부자금 수요곡선을 오른쪽으로 옮기고 r1과 r2를 모두 적는다. 정부 차입을 공공저축의 감소로 보아 공급곡선을 왼쪽으로 옮겨도 점수를 받지만, 두 곡선을 함께 옮기면 안 된다. (d)와 (e)는 방향과 이유를 함께 써야 1점이다. (d)에서 대부자금의 거래량이 증가해도 민간 투자는 감소한다. 이유는 실질 이자율이 상승해 빌리는 비용이 커지기 때문이다. (e)는 총수요가 아니라 자본량으로 설명한다. (f)(i)은 네린의 가치가 상승한다고만 쓰면 되고, (ii)는 높은 이자율 → 외국인의 네리스 자산 매입 → 네린 수요 증가의 순서로 쓴다. 「이자율이 높아서」만 쓰면 점수가 없다.

채점 기준
(a)(i) [1점] Draws a correctly labeled AD–AS graph that shows Y1 and PL1 at the intersection of downward-sloping AD and upward-sloping SRAS. Do not accept a graph with missing axis labels. — 축 이름이 있는 그래프에서 AD와 SRAS의 교점에 Y1과 PL1을 표시한다.
(a)(ii) [1점] Shows a vertical LRAS curve to the right of Y1 and labels full-employment output YF. Do not accept LRAS drawn through the short-run equilibrium. — Y1의 오른쪽에 수직인 LRAS를 그리고 그 산출을 YF로 표시한다.
(b) [1점] Calculates the minimum increase in government purchases as 12 billion nerins and shows the work: (900 − 840) ÷ [1/(1 − 0.8)] = 60 ÷ 5 = 12. Accept 60 × 0.2 = 12. Do not accept 12 with no work shown. — 산출 갭 600억 네린을 승수 5로 나눈 식과 답 120억 네린을 쓴다.
(c) [1점] Draws a correctly labeled graph of the loanable funds market with the real interest rate on the vertical axis, the quantity of loanable funds on the horizontal axis, downward-sloping demand, and upward-sloping supply. Do not accept a money market graph. — 실질 이자율과 대부자금량을 축으로 수요와 공급을 그린다.
(c) [1점] Shows a rightward shift of the demand curve for loanable funds. Accept a leftward shift of the supply curve that represents lower public saving. Do not accept shifts of both curves for the same borrowing. — 수요를 오른쪽으로 옮긴다. 공공저축 감소로 공급을 왼쪽으로 옮긴 답도 받는다.
(c) [1점] Shows a higher equilibrium real interest rate, consistent with the shift drawn. — 새 균형 실질 이자율이 처음보다 높다.
(d) [1점] States that private investment will decrease and explains that the higher real interest rate raises the cost of borrowing, so fewer investment projects are profitable. Accept an answer consistent with part (c). Do not accept "decrease" with no explanation. — 투자가 감소한다는 답과 차입 비용 상승을 함께 쓴다.
(e) [1점] States that potential output will be lower and explains that less investment slows capital accumulation. Accept an answer consistent with part (d). Do not accept an explanation based only on aggregate demand. — 잠재 산출이 더 적다는 답과 자본 축적 둔화를 함께 쓴다.
(f)(i) [1점] States that the nerin will appreciate. Accept an answer consistent with part (c). — 네린의 가치가 상승한다고 쓴다.
(f)(ii) [1점] Explains that the higher real interest rate attracts foreign financial capital, which increases the demand for the nerin. Accept a decrease in the supply of the nerin because residents buy fewer foreign assets. Do not accept "interest rates are higher" alone. — 높은 실질 이자율로 외국 자본이 들어와 네린의 수요가 증가한다고 설명한다. 네리스 사람이 외국 자산을 덜 사서 네린의 공급이 감소한다는 설명도 받는다.

만점 답안
(a) See graph.
(b) Gap = 900 − 840 = 60 billion nerins. Multiplier = 1/(1 − 0.8) = 5. Government purchases must rise by at least 60/5 = 12 billion nerins.
(c) See graph.
(d) Decrease. The higher real interest rate raises the cost of borrowing, so fewer investment projects are profitable.
(e) Lower. With less private investment, Nerith accumulates less capital, so it can produce less at full employment.
(f)(i) The nerin appreciates.
(ii) The higher real interest rate attracts foreign investors to Nerith’s financial assets. They must buy nerins to purchase those assets, so the demand for nerins increases and the value of the nerin rises.

[[img:/testprep/img/ap_macro01_frq1_key1.svg]]

[[img:/testprep/img/ap_macro01_frq1_key2.svg]]

답안 해설
(a)(i) 첫째 그래프에서 두 축의 이름과, AD와 SRAS의 교점 E에서 내린 PL1·Y1로 얻는다.
(a)(ii) 첫째 그래프에서 Y1보다 오른쪽에 수직으로 그린 LRAS와 그 아래의 YF로 얻는다.
(b) 갭 60과 승수 5를 구한 식, 그리고 60/5 = 12 billion nerins가 함께 있어 얻는다.
(c) 첫째 점은 둘째 그래프의 두 축 이름(대부자금의 양, 실질 이자율)과 우하향하는 D1, 우상향하는 S로 얻는다.
(c) 둘째 점은 S를 그대로 두고 D1의 오른쪽에 그린 D2로 얻는다.
(c) 셋째 점은 새 교점에서 읽은 r2가 r1보다 높게 표시되어 얻는다.
(d) “Decrease”와, 실질 이자율 상승으로 빌리는 비용이 커져 수익이 나는 사업이 줄어든다는 문장이 함께 있어 얻는다.
(e) “Lower”와, 민간 투자가 줄어 자본이 덜 쌓인다는 문장이 함께 있어 얻는다.
(f)(i) “The nerin appreciates.”로 얻는다.
(f)(ii) 외국인 투자자가 네리스 자산을 사려고 네린을 사야 하므로 네린 수요가 증가한다는 설명으로 얻는다. 높은 실질 이자율이 외국인 투자자를 끌어들인다는 첫째 문장까지 함께 있어야 한다.

해석
네리스 경제가 단기 균형에 있다고 하자. 실질 GDP는 8,400억 네린, 완전고용 산출은 9,000억 네린, 한계소비성향은 0.8이다.
(a) 네리스의 총수요, 단기 총공급, 장기 총공급을 나타내는 그래프를 이름을 정확히 붙여 그리고 다음을 각각 표시하라.
(i) 현재 균형 실질 산출 Y1과 물가수준 PL1
(ii) 완전고용 산출 YF
(b) 물가가 일정하고, 구축효과가 없으며, 세금과 수입이 소득에 따라 변하지 않는다고 가정한다. 산출 갭을 없애는 데 필요한 정부 구매의 최소 증가액을 계산하라. 계산 과정을 보이라.
(c) 이번에는 이자율이 변할 수 있고, 정부가 늘어난 구매 비용을 빌려서 마련한다고 가정한다. 민간의 저축 행동은 변하지 않는다. 네리스의 대부자금시장 그래프를 이름을 정확히 붙여 그리고, 정부 차입 증가가 균형 실질 이자율에 미치는 영향을 표시하라.
(d) (c)에서 나타낸 실질 이자율의 변화에 따라 네리스의 민간 투자는 증가하는가, 감소하는가, 그대로인가? 설명하라.
(e) (d)의 답만 놓고 보면 네리스의 장기 잠재 산출은 민간 투자가 변하지 않았을 때보다 많은가, 적은가, 같은가? 설명하라.
(f) 네리스의 통화인 네린은 변동환율 외환시장에서 거래된다. 다른 나라의 이자율은 변하지 않는다.
(i) (c)에서 나타낸 실질 이자율의 변화에 따라 네린의 가치는 상승하는가, 하락하는가, 그대로인가?
(ii) 네린의 수요나 공급을 써서 (f)(i)의 답을 설명하라.', 61, NULL),
(@ap, 'ESSAY', 'AP_MACRO_FRQ', '(a) Calculate each of the following for Birch Bank. Show your work.
(i) Required reserves
(ii) Excess reserves

(b) Assume that a customer deposits $2,000 in cash into a checkable deposit account at Birch Bank. Calculate the maximum increase in the money supply that can result from this deposit alone. Show your work.

(c) Assume instead that the central bank buys government bonds from Birch Bank and that reserves in the banking system remain limited.
(i) Will Birch Bank’s reserves immediately increase, decrease, or stay the same?
(ii) Will the interest rate that banks charge one another for overnight loans increase, decrease, or stay the same? Explain.', 'Birch Bank operates in a banking system with limited reserves. The required reserve ratio is 10 percent. The table shows Birch Bank’s balance sheet, in dollars.
|Assets|Amount|Liabilities and equity|Amount|
|Reserves|75,000|Checkable deposits|600,000|
|Loans|485,000|Equity|50,000|
|Government bonds|90,000| | |', 'NONE', NULL, NULL, 0, '표는 예금이 들어오기 전의 대차대조표다. (a)(i)의 필요지급준비금은 총자산이 아니라 수표 발행 가능 예금에 법정지급준비율을 곱해 구한다. (ii)는 은행이 실제로 가진 지급준비금에서 필요지급준비금을 뺀다. 두 문항 모두 식을 적어야 점수를 얻는다. (b)는 새로 들어온 현금 2,000달러의 효과만 묻는다. (a)(ii)의 초과지급준비금을 더하면 범위를 벗어난다. 예금은 최대 2,000달러에 승수 10을 곱한 만큼 증가한다. 그러나 예금한 현금은 예금 전에도 화폐공급에 들어 있었다. 그래서 줄어든 현금 2,000달러를 빼야 한다. 가장 흔한 실수는 20,000달러를 그대로 답으로 쓰는 것이다. 처음 대출할 수 있는 1,800달러에 10을 곱해도 같은 답이 나온다. (c)에서 국채를 판 쪽은 가계가 아니라 버치 은행이다. 중앙은행이 치른 대금은 은행의 지급준비금 계좌로 들어온다. (c)(i)은 방향만 쓰면 되지만 (ii)는 방향과 이유를 함께 써야 1점이다. 지급준비금이 제한적인 제도에서는 준비금의 공급이 증가하면 우하향하는 준비금 수요곡선을 따라 금리가 하락한다. 지급준비금이 풍부할 때의 「금리 그대로」와 섞지 않는다. 이 문제에는 그래프가 필요 없다.

채점 기준
(a)(i) [1점] Calculates required reserves as $60,000 and shows the work, such as 0.10 × $600,000. Do not accept a calculation based on total assets. — 예금 600,000달러에 0.10을 곱한 식과 답 60,000달러를 쓴다.
(a)(ii) [1점] Calculates excess reserves as $15,000 and shows the work, such as $75,000 − $60,000, consistent with part (a)(i). Do not accept loans counted as reserves. — 지급준비금 75,000달러에서 (a)(i)의 답을 뺀 식과 답 15,000달러를 쓴다.
(b) [1점] Calculates the maximum increase in the money supply as $18,000 and shows the work, such as $2,000 × 10 − $2,000 or $1,800 × 10. Do not accept $20,000, which does not subtract the decrease in currency held by the public. — 예금 증가액 20,000달러에서 현금 감소액 2,000달러를 뺀 식과 답 18,000달러를 쓴다.
(c)(i) [1점] States that Birch Bank’s reserves will increase. Do not accept an increase in checkable deposits alone. — 버치 은행의 지급준비금이 증가한다고 쓴다.
(c)(ii) [1점] States that the overnight interbank rate will decrease AND explains that the bond purchase increases the supply of reserves. Accept “banks need to borrow less from one another.” Do not accept the claim that the rate stays the same, which applies to ample reserves. — 하락한다고 답하고, 국채 매입으로 준비금의 공급이 증가한다는 이유를 쓴다.

만점 답안
(a)(i) 0.10 × $600,000 = $60,000.
(ii) $75,000 − $60,000 = $15,000.
(b) Checkable deposits rise by at most $2,000 × (1/0.10) = $20,000. Currency held by the public falls by $2,000. The money supply rises by at most $20,000 − $2,000 = $18,000.
(c)(i) Reserves increase.
(ii) Decrease. The purchase increases the supply of reserves. With limited reserves, the demand curve for reserves slopes downward, so the overnight rate falls.

답안 해설
(a)(i) 예금 600,000달러에 0.10을 곱해 60,000달러를 구한 식으로 얻는다.
(a)(ii) 75,000달러에서 60,000달러를 빼 15,000달러를 구한 식으로 얻는다.
(b) 예금 증가액 20,000달러에서 민간 현금 감소액 2,000달러를 뺀 셋째 문장의 식과 답 18,000달러로 얻는다. 첫 문장까지만 쓰면 얻지 못한다.
(c)(i) “Reserves increase.”로 얻는다.
(c)(ii) “Decrease”와, 우하향하는 수요곡선에서 준비금 공급이 증가한다는 이유가 함께 있어 얻는다.

해석
버치 은행은 지급준비금이 제한적인 은행 제도에서 영업한다. 법정지급준비율은 10%다. 표는 이 은행의 대차대조표이며 단위는 달러다.
|자산|금액|부채와 자본|금액|
|지급준비금|75,000|수표 발행 가능 예금|600,000|
|대출|485,000|자기자본|50,000|
|국채|90,000| | |
(a) 다음을 계산하라. 계산 과정을 보이라.
(i) 버치 은행의 필요지급준비금
(ii) 버치 은행의 초과지급준비금
(b) 고객이 현금 2,000달러를 버치 은행의 수표 발행 가능 예금에 넣는다고 하자. 이 예금만으로 생길 수 있는 화폐공급의 최대 증가액을 계산하라. 계산 과정을 보이라.
(c) 이번에는 중앙은행이 버치 은행에서 국채를 매입하고, 은행 제도의 지급준비금은 계속 제한적이라고 하자.
(i) 버치 은행의 지급준비금은 즉시 증가하는가, 감소하는가, 그대로인가?
(ii) 은행끼리 하루 동안 돈을 빌려줄 때의 이자율은 상승하는가, 하락하는가, 그대로인가? 설명하라.', 62, NULL),
(@ap, 'ESSAY', 'AP_MACRO_FRQ', '(a) Draw a correctly labeled graph of the short-run Phillips curve and the long-run Phillips curve for Halven. Label the natural rate of unemployment UN and the current short-run equilibrium point A.

(b) Assume that the expected inflation rate increases.
(i) On your graph in part (a), show the effect of the increase in expected inflation.
(ii) Explain why the increase in expected inflation has the effect you showed in part (b)(i).

(c) Assume instead that expected inflation does not change and that aggregate demand decreases.
(i) On your graph in part (a), show the new short-run equilibrium after the decrease in aggregate demand, labeled point B.
(ii) Will the unemployment rate in Halven increase, decrease, or stay the same in the short run? Explain.', 'Assume that in the country of Halven the actual unemployment rate is greater than the natural rate of unemployment and the inflation rate is positive.', 'NONE', NULL, NULL, 0, '가로축에 실업률, 세로축에 물가 상승률을 적는다. 세로축에 물가수준이라고 쓰면 (a)의 점수를 잃는다. 자연실업률 UN에서 수직인 장기 필립스 곡선을 그리고, 단기 필립스 곡선은 오른쪽 아래로 내려가게 그린다. 실제 실업률이 자연실업률보다 높으므로 A는 수직선의 오른쪽, 단기 곡선 위에 찍는다. 물가 상승률이 0보다 크다고 했으므로 A는 가로축보다 위에 있어야 한다. (b)에서 기대 인플레이션이 상승하면 근로자와 기업이 임금과 가격을 더 많이 올린다. 그래서 같은 실업률에서도 물가 상승률이 더 높아지고 단기 곡선 전체가 위로 이동한다. 자연실업률은 변하지 않으므로 장기 곡선은 옮기지 않는다. (c)의 “Assume instead”는 (b)의 변화를 지우고 A에서 다시 시작하라는 뜻이다. B를 (b)에서 그린 새 곡선에 찍으면 점수를 잃는다. 총수요가 변하면 곡선이 이동하지 않고 처음 단기 곡선을 따라 움직인다. 총수요가 감소하면 생산과 고용이 감소하므로 B는 A의 오른쪽 아래에 있다. (c)(ii)는 실업률의 방향과 이유를 함께 써야 1점이다. 두 단기 곡선에는 SRPC1과 SRPC2처럼 다른 이름을 붙인다.

채점 기준
(a) [1점] Draws a correctly labeled graph with a downward-sloping SRPC, a vertical LRPC at UN, and point A on the SRPC to the right of the LRPC at a positive inflation rate. Do not accept the price level on the vertical axis. — 우하향 SRPC, UN에서 수직인 LRPC, 그 오른쪽 SRPC 위이면서 물가 상승률이 0보다 큰 점 A를 그린다.
(b)(i) [1점] Shows a rightward (upward) shift of the SRPC with no change in the LRPC. Do not accept a movement along the original SRPC. — SRPC만 오른쪽(위)으로 옮긴다.
(b)(ii) [1점] Explains that workers and firms build higher expected inflation into nominal wages and prices, so the inflation rate is higher at each unemployment rate. Do not accept a change in the natural rate as the reason. — 기대가 임금과 가격에 반영되어 같은 실업률에서 물가 상승률이 더 높다고 쓴다.
(c)(i) [1점] Shows point B below and to the right of point A on the original SRPC. Do not accept a point on the shifted SRPC. — 처음 SRPC 위에서 A의 오른쪽 아래에 B를 찍는다.
(c)(ii) [1점] States that the unemployment rate will increase and explains that lower aggregate demand reduces output, so firms hire fewer workers. Do not accept "increase" with no explanation. — 실업률이 상승한다는 답과, 총수요 감소로 산출과 고용이 감소한다는 이유를 함께 쓴다.

만점 답안
(a) See graph.
(b)(i) See graph.
(ii) When people expect higher inflation, workers seek larger wage increases and firms raise prices faster, so inflation is higher at every unemployment rate.
(c)(i) See graph.
(ii) Increase. When aggregate demand falls, firms produce less and hire fewer workers, so the unemployment rate rises.

[[img:/testprep/img/ap_macro01_frq3_key1.svg]]

답안 해설
(a) 두 축의 이름, 우하향하는 SRPC1, UN에서 수직인 LRPC, 그리고 LRPC의 오른쪽에서 SRPC1 위에, 가로축보다 높게 찍은 A가 모두 있어 얻는다.
(b)(i) SRPC1보다 위에 그린 SRPC2와, 옮기지 않은 LRPC로 얻는다.
(b)(ii) 근로자와 기업이 임금과 가격을 더 많이 올린다는 이유로 얻는다.
(c)(i) SRPC1 위에서 A의 오른쪽 아래에 찍은 B로 얻는다.
(c)(ii) “Increase”와, 총수요 감소로 생산과 고용이 감소한다는 이유가 함께 있어 얻는다.

해석
할벤이라는 나라의 실제 실업률이 자연실업률보다 높고 물가 상승률이 0보다 크다고 하자.
(a) 할벤의 단기 필립스 곡선과 장기 필립스 곡선을 나타내는 그래프를 이름을 정확히 붙여 그려라. 자연실업률은 UN으로, 현재의 단기 균형은 점 A로 표시하라.
(b) 기대 인플레이션율이 상승한다고 하자.
(i) (a)의 그래프에 기대 인플레이션 상승의 영향을 표시하라.
(ii) (b)(i)에서 표시한 영향이 나타나는 까닭을 설명하라.
(c) 이번에는 기대 인플레이션은 변하지 않고 총수요가 감소한다고 하자.
(i) (a)의 그래프에 총수요 감소 뒤의 새 단기 균형을 점 B로 표시하라.
(ii) 단기에 할벤의 실업률은 상승하는가, 하락하는가, 그대로인가? 설명하라.', 63, NULL);
