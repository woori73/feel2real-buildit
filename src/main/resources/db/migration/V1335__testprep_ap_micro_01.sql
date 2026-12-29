-- AP 미시경제 실전 1회(객관식 60 + 서술형 3). 문항은 모두 새로 썼다. 만든 곳: ops/testprep-ap
INSERT INTO tp_exams (exam_code, kind, title, subtitle, description, difficulty, time_limit_sec, status, created_by)
VALUES ('TP-AP-MICRO-01', 'AP', 'AP Microeconomics Practice 1', '60 multiple choice · 3 free response · 2 h 10 min', '실제 AP 미시경제처럼 객관식 60문항(70분)과 서술형 3문항(60분)을 봅니다. 그래프는 화면에 그리거나 종이에 써서 사진으로 냅니다. 제출하면 서술형을 항목별로 채점합니다.', NULL, 7800, 'PUBLISHED', NULL);
SET @ap = (SELECT exam_id FROM tp_exams WHERE exam_code = 'TP-AP-MICRO-01');

INSERT INTO tp_questions (exam_id, section, task_type, prompt, body_text, audio_mode, choices_json, answer_key, auto_score, explanation, order_no, ko_help_json) VALUES
(@ap, 'MC', 'AP_MICRO_MC', 'Lower ferry fares raise demand for bicycle rentals. How are the two services related?', NULL, 'NONE', '["Inferior goods", "Complements", "Independent goods", "Normal goods", "Substitutes"]', 'B', 1, '정답 (B) Complements
근거: Lower ferry fares raise demand for bicycle rentals (배삯이 내리면 자전거 대여 수요가 증가한다)
풀이: 배삯이 하락하자 자전거 대여료가 그대로여도 자전거를 빌리려는 사람이 늘었다. 두 서비스를 함께 이용하는 비용이 줄어든 덕분이다. 이처럼 한쪽의 가격과 다른 쪽의 수요가 반대로 움직이는 두 상품을 보완재라고 한다.
오답 풀이
(A) 배삯이 내려 승객의 형편이 나아졌다고 보고 소득 변화로 생각한 것이다. 열등재는 소득이 늘 때 수요가 감소하는 재화인데, 여기서 달라진 것은 소득이 아니라 다른 서비스의 가격이다.
(C) 배와 자전거는 종류가 다른 서비스여서 관계가 없다고 보기 쉽다. 서로 독립이라면 배삯이 내려도 자전거 대여 수요는 그대로여야 하는데 실제로는 증가했다.
(D) 수요가 증가했다는 말만 보고 정상재를 고른 것이다. 정상재인지는 소득이 늘 때 수요가 증가하는지로 가리는데, 문제에는 소득에 관한 정보가 없다.
(E) 두 서비스를 서로 대신 이용한다면 저렴해진 배로 이용객이 옮겨 가 자전거 대여 수요가 감소할 것이다.
[어휘] ferry fares 여객선 요금, bicycle rentals 자전거 대여, Complements 보완재', 1, '{"translation": "여객선 요금이 내리자 자전거 대여 수요가 늘었다. 두 서비스의 관계는 무엇인가?\\n(A) 열등재\\n(B) 보완재\\n(C) 독립재\\n(D) 정상재\\n(E) 대체재", "vocab": [["ferry fares", "여객선 요금"], ["bicycle rentals", "자전거 대여"], ["Complements", "보완재"]], "solution": "배삯이 하락하자 자전거 대여료가 그대로여도 자전거를 빌리려는 사람이 늘었다. 두 서비스를 함께 이용하는 비용이 줄어든 덕분이다. 이처럼 한쪽의 가격과 다른 쪽의 수요가 반대로 움직이는 두 상품을 보완재라고 한다.", "strategy": "1. 어느 상품의 가격이 변했는지 표시한다.\\n2. 다른 상품의 수요 변화와 부호를 견준다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Which point is attainable but productively inefficient?', 'The graph shows a workshop’s production possibilities curve (PPC).

[[img:/testprep/img/ap_micro01_p.svg]]', 'NONE', '["K and L", "J and K", "J", "L", "K"]', 'C', 1, '정답 (C) J
근거: J (생산가능곡선 안쪽의 점)
풀이: J에서 오른쪽으로 수평 이동하면 컵의 생산량을 유지하면서 그릇을 더 만들어 K까지 갈 수 있다. 현재 가진 자원으로도 한 제품을 희생하지 않고 다른 제품을 더 만들 수 있으므로 J는 생산 가능하지만 비효율적인 점이다.
오답 풀이
(A) K와 L은 모두 J보다 오른쪽에 있지만 K는 생산 한계에 있고 L은 현재의 생산 능력을 벗어난다.
(B) J와 K는 둘 다 가능하다. 다만 K에서 그릇을 하나 더 만들려면 컵을 포기해야 하므로 K까지 포함할 수 없다.
(D) 비효율을 곡선에서 벗어난 점이라고만 생각하면 L도 고를 수 있다. 하지만 L만큼 컵을 만들면서 만들 수 있는 그릇은 곡선까지가 최대인데, L의 그릇 수는 그보다 많다. 현재 자원으로는 도달할 수 없다.
(E) K에서 컵 생산량을 유지하며 그릇을 더 만들면 곡선 밖으로 나간다. K에는 이런 증산의 여지가 없다.
[어휘] attainable 달성 가능한, productively inefficient 생산 면에서 비효율적인', 2, '{"translation": "자료 해석\\n그래프는 한 작업장의 생산가능곡선(PPC)이다.\\n\\n달성할 수 있으나 생산 면에서 비효율적인 점은?\\n(A) K와 L\\n(B) J와 K\\n(C) J\\n(D) L\\n(E) K", "vocab": [["attainable", "달성 가능한"], ["productively inefficient", "생산 면에서 비효율적인"]], "solution": "J에서 오른쪽으로 수평 이동하면 컵의 생산량을 유지하면서 그릇을 더 만들어 K까지 갈 수 있다. 현재 가진 자원으로도 한 제품을 희생하지 않고 다른 제품을 더 만들 수 있으므로 J는 생산 가능하지만 비효율적인 점이다.", "strategy": "1. 가능한 영역을 경계선까지 표시한다.\\n2. 한 재화를 줄이지 않고 다른 재화를 늘릴 수 있는지 본다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Which of the following best explains why the opportunity cost of producing an additional bowl is constant along the curve?', 'The graph shows a workshop’s production possibilities curve (PPC).

[[img:/testprep/img/ap_micro01_p.svg]]', 'NONE', '["Some of the workshop’s resources are idle at point K.", "Producing cups does not require scarce resources.", "Resources become less suited to making bowls as more bowls are produced.", "Every resource gives up the same number of cups for each additional bowl it produces.", "The workshop always makes equal numbers of bowls and cups."]', 'D', 1, '정답 (D) Every resource gives up the same number of cups for each additional bowl it produces.
근거: opportunity cost … is constant (기회비용이 일정하다), 직선 모양의 PPC
풀이: 생산가능곡선이 직선이면 그릇 하나를 더 만들 때마다 포기하는 컵의 수가 늘 같다. 컵을 만들던 자원 중 무엇을 그릇으로 옮기든 컵과 그릇을 맞바꾸는 비율이 같다는 뜻이다. 자원마다 이 비율이 다르면 곡선은 바깥으로 휜다.
오답 풀이
(A) K는 곡선 위의 점이어서 자원을 모두 쓰고 있다. 자원이 노는 곳은 곡선 안쪽의 J다.
(B) 그릇을 늘리려면 컵을 줄여야 하는 그래프이므로 컵에도 희소한 자원이 든다. 공짜라면 포기할 것이 없어 기회비용이 0이 된다.
(C) 자원이 점점 덜 맞으면 포기하는 컵이 갈수록 늘어난다. 이는 기회비용이 커지는, 바깥으로 휜 곡선의 설명이다.
(E) 곡선 위에는 그릇과 컵의 수가 다른 점이 많다. 두 제품의 수가 같은지는 하나를 더 만들 때 포기하는 양과 관계가 없다.
[어휘] opportunity cost 기회비용, constant 일정한, idle 쓰이지 않는, 노는, suited to ~에 적합한', 3, '{"translation": "그릇을 하나 더 만드는 기회비용이 곡선을 따라 일정한 이유를 가장 잘 설명한 것은?\\n(A) K점에서는 작업장의 자원 일부가 놀고 있다.\\n(B) 컵을 만드는 데는 희소한 자원이 들지 않는다.\\n(C) 그릇을 많이 만들수록 자원이 그릇 만들기에 덜 맞게 된다.\\n(D) 어떤 자원이든 그릇을 하나 더 만들 때 포기하는 컵의 수가 같다.\\n(E) 작업장은 그릇과 컵을 언제나 같은 수로 만든다.", "vocab": [["opportunity cost", "기회비용"], ["constant", "일정한"], ["idle", "쓰이지 않는, 노는"], ["suited to", "~에 적합한"]], "solution": "생산가능곡선이 직선이면 그릇 하나를 더 만들 때마다 포기하는 컵의 수가 늘 같다. 컵을 만들던 자원 중 무엇을 그릇으로 옮기든 컵과 그릇을 맞바꾸는 비율이 같다는 뜻이다. 자원마다 이 비율이 다르면 곡선은 바깥으로 휜다.", "strategy": "1. 곡선이 직선인지 바깥으로 휘었는지 본다.\\n2. 두 구간에서 그릇 하나를 늘릴 때 줄어드는 컵의 수를 견준다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'A pottery pays the same monthly kiln lease even if it makes no pots. How is the lease classified in the short run?', NULL, 'NONE', '["Average variable cost", "Average fixed cost", "Fixed cost", "Variable cost", "Marginal cost"]', 'C', 1, '정답 (C) Fixed cost
근거: the same monthly kiln lease even if it makes no pots (생산이 없어도 같은 월 가마 임차료)
풀이: 도자기를 한 달에 100개 만들 때나 생산량이 0일 때나 가마를 빌린 대가로 내는 월 총액은 같다. 단기에 생산량을 바꿔도 지출액이 달라지지 않는 이 임차료는 고정비용이다.
오답 풀이
(A) 평균가변비용은 점토비처럼 생산량에 따라 달라지는 비용의 총액을 생산량으로 나눈 값이다. 가마 임차료는 생산량에 따라 달라지지 않으며, 문제의 금액은 나누기 전의 월 총액이다.
(B) 같은 월세를 도자기 수로 나눠야 개당 고정비용이 된다. 문제에는 나누기 전 한 달치 금액만 주어졌다.
(D) 가변비용이라면 생산을 멈추면 그만큼 아낄 수 있다. 가마를 한 번도 쓰지 않아도 이번 달 임차료를 내야 한다.
(E) 도자기를 하나 더 구울 때 추가되는 비용을 묻는다면 임차료 증가분은 0이다. 매달 내는 총액과 구별해야 한다.
[어휘] kiln 가마, lease 임차료, short run 단기', 4, '{"translation": "도기를 하나도 만들지 않아도 매월 같은 가마 임차료를 낸다. 단기 비용의 종류는?\\n(A) 평균가변비용\\n(B) 평균고정비용\\n(C) 고정비용\\n(D) 가변비용\\n(E) 한계비용", "vocab": [["kiln", "가마"], ["lease", "임차료"], ["short run", "단기"]], "solution": "도자기를 한 달에 100개 만들 때나 생산량이 0일 때나 가마를 빌린 대가로 내는 월 총액은 같다. 단기에 생산량을 바꿔도 지출액이 달라지지 않는 이 임차료는 고정비용이다.", "strategy": "1. 비용을 따지는 기간을 확인한다.\\n2. 생산량이 0일 때도 남는 지출을 찾는다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Many tea shops can freely enter a market and sell differentiated blends. Which market structure is this?', NULL, 'NONE', '["Monopsony", "Pure monopoly", "Perfect competition", "Oligopoly", "Monopolistic competition"]', 'E', 1, '정답 (E) Monopolistic competition
근거: freely enter a market and sell differentiated blends (자유롭게 진입해 차별화된 배합의 차를 판매한다)
풀이: 새 가게가 자유롭게 들어와 경쟁해도 손님이 좋아하는 차의 배합은 가게마다 다르다. 그래서 각 가게는 자기 차의 가격을 어느 정도 정할 수 있다. 다수의 기업이 차별화된 상품을 파는 이런 시장은 독점적 경쟁 시장이다.
오답 풀이
(A) 독점적 경쟁과 이름이 비슷해 헷갈리기 쉽다. 수요독점은 사는 쪽이 하나인 시장인데, 문제는 파는 쪽인 찻집이 많다고 설명한다.
(B) 한 가게만의 독특한 맛이 있어도 주변에 다른 차를 파는 가게가 많아 시장 전체의 유일한 판매자는 아니다.
(C) 가게가 많고 진입이 쉽다는 점은 맞지만 완전경쟁이라면 어느 가게의 차든 구매자가 같은 상품으로 여겨야 한다.
(D) 몇몇 가게가 서로의 결정을 의식하며 시장을 지배해야 과점이다. 여기서는 많은 가게가 자유롭게 경쟁한다.
[어휘] freely enter 자유롭게 진입하다, differentiated 차별화된, blends 배합한 차', 5, '{"translation": "많은 찻집이 시장에 자유롭게 들어와 서로 다른 혼합 차를 판다. 어떤 시장 구조인가?\\n(A) 수요 독점\\n(B) 순수 독점\\n(C) 완전경쟁\\n(D) 과점\\n(E) 독점적 경쟁", "vocab": [["freely enter", "자유롭게 진입하다"], ["differentiated", "차별화된"], ["blends", "배합한 차"]], "solution": "새 가게가 자유롭게 들어와 경쟁해도 손님이 좋아하는 차의 배합은 가게마다 다르다. 그래서 각 가게는 자기 차의 가격을 어느 정도 정할 수 있다. 다수의 기업이 차별화된 상품을 파는 이런 시장은 독점적 경쟁 시장이다.", "strategy": "1. 판매자 수와 진입 장벽을 확인한다.\\n2. 같은 종류 안에서 상품이 구별되는지 본다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'A theater hires stagehands because audiences buy tickets. What does this illustrate?', NULL, 'NONE', '["Economic rent", "Labor supply", "Consumer surplus", "Diminishing returns", "Derived demand"]', 'E', 1, '정답 (E) Derived demand
근거: hires stagehands because audiences buy tickets (관객이 표를 사기 때문에 무대 일꾼을 고용한다)
풀이: 관객이 표를 사면 극장은 공연을 올려 수입을 얻을 수 있다. 공연을 준비하려면 무대를 설치할 사람이 필요해 극장이 일꾼을 구한다. 이처럼 최종 재화나 서비스의 수요에서 비롯된 생산요소의 수요를 파생 수요라고 한다.
오답 풀이
(A) 극장이 일꾼에게 돈을 준다는 점에서 지대를 떠올릴 수 있다. 경제적 지대는 생산요소가 받는 보수 중 그 일을 하게 하는 데 필요한 최소 보수를 넘는 부분인데, 문제에는 보수 금액이 없다.
(B) 일꾼 이야기가 나와 노동 공급으로 보기 쉽다. 공급은 일하려는 사람들의 결정이고, 문제는 극장이 사람을 구하는 이유, 곧 노동 수요를 말한다.
(C) 관객이 표를 산다는 말에서 소비자의 이득을 떠올린 것이다. 소비자잉여는 관객이 낼 의사가 있는 최대 금액과 실제 표 가격의 차이이며, 무대 인력을 고용하는 이유가 아니다.
(D) 일꾼을 차례로 더 고용할 때 추가로 준비할 수 있는 공연 수가 줄어든다는 정보가 있어야 수확 체감을 판단한다.
[어휘] hires 고용한다, stagehands 무대 작업자, Derived demand 파생 수요', 6, '{"translation": "공연장이 관객의 표 구매 때문에 무대 인력을 고용한다. 어떤 개념인가?\\n(A) 경제적 지대\\n(B) 노동 공급\\n(C) 소비자잉여\\n(D) 수확 체감\\n(E) 파생수요", "vocab": [["hires", "고용한다"], ["stagehands", "무대 작업자"], ["Derived demand", "파생 수요"]], "solution": "관객이 표를 사면 극장은 공연을 올려 수입을 얻을 수 있다. 공연을 준비하려면 무대를 설치할 사람이 필요해 극장이 일꾼을 구한다. 이처럼 최종 재화나 서비스의 수요에서 비롯된 생산요소의 수요를 파생 수요라고 한다.", "strategy": "1. 최종재와 투입 요소를 구분한다.\\n2. 누구의 구매에서 다른 수요가 생겼는지 잇는다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'What is the market outcome at the legal maximum?', 'The market for saffron is competitive. The horizontal line marked Cap is a legal maximum price.

[[img:/testprep/img/ap_micro01_m.svg]]', 'NONE', '["A shortage", "Market clearing", "Zero quantity supplied", "A nonbinding ceiling", "A surplus"]', 'A', 1, '정답 (A) A shortage
근거: Cap, $2.50, 25, 65 (상한 가격에서 공급량 25, 수요량 65)
풀이: 상한 가격 2.50달러에서 수평선을 따라가면 공급곡선과는 수량 25에서, 수요곡선과는 65에서 만난다. 사고 싶은 양이 팔려는 양보다 65−25=40만큼 많아 초과수요가 발생한다.
오답 풀이
(B) 수요자와 공급자가 모두 45만큼 거래하려는 가격은 4.50달러다. 그 가격을 받으면 법정 상한을 넘는다.
(C) 가격을 균형보다 낮게 묶으면 아무도 팔지 않는다고 생각한 것이다. 그래프에서 2.50달러 선은 공급곡선과 수량 25에서 만나므로 여전히 25만큼 팔려는 판매자가 있다.
(D) 상한이 4.50달러 이상이면 균형에 영향을 주지 않는다. 그래프의 상한은 균형 가격보다 2달러 낮다.
(E) 오른쪽 교점 65는 우하향하는 수요곡선 위에 있다. 이를 공급량으로 잡으면 남는 물량이 있다고 착각하기 쉽다.
[어휘] legal maximum price 법정 최고 가격, shortage 초과수요, surplus 초과공급', 7, '{"translation": "자료 해석\\n경쟁적인 사프란 시장이다. Cap으로 표시한 수평선은 법정 최고 가격이다.\\n\\n법정 최고 가격에서 나타나는 시장 상태는?\\n(A) 초과수요\\n(B) 시장 균형\\n(C) 공급량 0\\n(D) 효력이 없는 상한\\n(E) 초과공급", "vocab": [["legal maximum price", "법정 최고 가격"], ["shortage", "초과수요"], ["surplus", "초과공급"]], "solution": "상한 가격 2.50달러에서 수평선을 따라가면 공급곡선과는 수량 25에서, 수요곡선과는 65에서 만난다. 사고 싶은 양이 팔려는 양보다 65−25=40만큼 많아 초과수요가 발생한다.", "strategy": "1. 수평선에서 두 교점을 찾는다.\\n2. 수요량과 공급량 중 큰 쪽을 확인한다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'If the cap is enforced and no resale occurs, how many units are traded?', 'The market for saffron is competitive. The horizontal line marked Cap is a legal maximum price.

[[img:/testprep/img/ap_micro01_m.svg]]', 'NONE', '["25", "40", "45", "65", "90"]', 'A', 1, '정답 (A) 25
근거: cap is enforced, no resale (상한이 지켜지고 되팔기 없음), 가격 $2.50에서 S는 25·D는 65
풀이: 가격 2.50달러에서 판매자는 25단위만 내놓고 구매자는 65단위를 원한다. 사고 싶은 사람이 많아도 나온 물건보다 많이 거래될 수는 없으므로 거래량은 둘 중 작은 25단위다. 65−25=40단위는 거래량이 아니라 초과수요다.
오답 풀이
(B) 수요량에서 공급량을 뺀 초과수요다. 이는 거래되지 못한 양이며 실제로 거래된 양이 아니다.
(C) 상한이 없을 때 4.50달러에서 거래되는 양이다. 상한 때문에 가격이 내려가면 판매자가 내놓는 양이 45보다 줄어든다.
(D) 2.50달러에서 사려는 양이다. 내놓은 물건이 25단위뿐이라 나머지 40단위는 사고 싶어도 사지 못한다.
(E) 공급량 25와 수요량 65를 더한 값이다. 한 단위의 거래에는 구매자와 판매자가 함께 있으므로 두 양을 더하지 않는다.
[어휘] cap 가격 상한, enforce 시행하다, 지키게 하다, resale 되팔기, trade 거래하다', 8, '{"translation": "가격 상한이 지켜지고 되팔기가 없을 때 거래량은?\\n(A) 25\\n(B) 40\\n(C) 45\\n(D) 65\\n(E) 90", "vocab": [["cap", "가격 상한"], ["enforce", "시행하다, 지키게 하다"], ["resale", "되팔기"], ["trade", "거래하다"]], "solution": "가격 2.50달러에서 판매자는 25단위만 내놓고 구매자는 65단위를 원한다. 사고 싶은 사람이 많아도 나온 물건보다 많이 거래될 수는 없으므로 거래량은 둘 중 작은 25단위다. 65−25=40단위는 거래량이 아니라 초과수요다.", "strategy": "1. 법정 가격에서 공급량과 수요량을 따로 읽는다.\\n2. 두 양 중 작은 쪽까지만 거래된다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Which measure is the change in total output from one additional worker, holding equipment constant?', NULL, 'NONE', '["Marginal factor cost", "Total variable cost", "Average product", "Marginal revenue", "Marginal product"]', 'E', 1, '정답 (E) Marginal product
근거: one additional worker, holding equipment constant (장비를 그대로 두고 근로자 한 명 추가)
풀이: 장비를 그대로 둔 채 한 명을 더 고용한 직후의 총생산량에서 고용 전 총생산량을 뺀다. 노동 투입의 증가분이 1명이므로 이 차이가 곧 그 근로자의 한계생산물이다.
오답 풀이
(A) 한 사람을 더 썼을 때 임금 지출이 얼마나 증가하는지를 따지면 비용이 나온다. 여기서 재는 것은 생산물 수다.
(B) 가변비용 총액에는 기존 근로자의 임금도 들어간다. 새 근로자 덕분에 제품이 몇 개 더 나왔는지는 알 수 없다.
(C) 총생산량을 전체 근로자 수로 나누면 한 사람당 평균이다. 마지막 한 명이 기여한 양과는 다를 수 있다.
(D) 제품 한 단위를 더 팔아 늘어난 판매 수입을 구하려면 가격 정보가 필요하다. 이 문제에서 추가한 한 단위는 노동이다.
[어휘] total output 총생산량, equipment 장비, Marginal product 한계생산물', 9, '{"translation": "장비가 그대로일 때 근로자 한 명을 더 쓸 때 총생산량의 변화량은 어떤 지표인가?\\n(A) 한계요소비용\\n(B) 총가변비용\\n(C) 평균생산물\\n(D) 한계수입\\n(E) 한계생산물", "vocab": [["total output", "총생산량"], ["equipment", "장비"], ["Marginal product", "한계생산물"]], "solution": "장비를 그대로 둔 채 한 명을 더 고용한 직후의 총생산량에서 고용 전 총생산량을 뺀다. 노동 투입의 증가분이 1명이므로 이 차이가 곧 그 근로자의 한계생산물이다.", "strategy": "1. 분모에 변화한 투입 요소를 놓는다.\\n2. 분자의 단위가 돈인지 수량인지 확인한다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'A town siren alerts everyone within earshot at once, and no one within earshot can be excluded. What type of good is the alert?', NULL, 'NONE', '["Mixed good with partial exclusion", "Public good", "Private good", "Club good", "Common resource"]', 'B', 1, '정답 (B) Public good
근거: everyone within earshot at once … no one … can be excluded (범위 안의 모두가 동시에 듣고 아무도 배제할 수 없다)
풀이: 주민 한 명이 경보를 들어도 다른 주민이 들을 수 있는 경보가 줄지 않으므로 비경합성이 있다. 그 범위 안에서 특정인만 골라 듣지 못하게 할 수도 없어 비배제성도 있다. 두 성질을 갖춘 경보는 공공재다.
오답 풀이
(A) 사이렌 소리가 닿는 거리에 한계가 있어도 그 안에 있는 일부 주민만 골라 제외할 수 있다는 뜻은 아니다.
(C) 사적 재화라면 한 사람이 소비한 몫은 다른 사람이 쓸 수 없다. 이웃이 먼저 들었다고 경보가 소진되지는 않는다.
(D) 회원 전용 방송은 가입자만 듣게 할 수 있다. 이 사이렌은 요금을 내지 않은 주민에게도 그대로 들린다.
(E) 공유자원은 이용자를 막기 어렵고 누군가 쓰면 남은 몫이 감소한다. 경보는 수백 명이 동시에 들어도 줄지 않는다.
[어휘] earshot 소리가 들리는 범위, excluded 배제되는, Public good 공공재', 10, '{"translation": "마을 사이렌은 들리는 범위의 모두에게 동시에 경보를 전하며 그 안의 누구도 배제할 수 없다. 이 경보는 어떤 재화인가?\\n(A) 부분적으로 배제 가능한 혼합재\\n(B) 공공재\\n(C) 사적 재화\\n(D) 클럽재\\n(E) 공유자원", "vocab": [["earshot", "소리가 들리는 범위"], ["excluded", "배제되는"], ["Public good", "공공재"]], "solution": "주민 한 명이 경보를 들어도 다른 주민이 들을 수 있는 경보가 줄지 않으므로 비경합성이 있다. 그 범위 안에서 특정인만 골라 듣지 못하게 할 수도 없어 비배제성도 있다. 두 성질을 갖춘 경보는 공공재다.", "strategy": "1. 사람 한 명이 더 쓰면 남의 몫이 줄어드는지 본다.\\n2. 비용을 내지 않은 이용자를 막을 수 있는지 묻는다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Which barrier arises when one firm can supply the entire market at a lower average cost than several smaller firms?', NULL, 'NONE', '["Collusion", "A patent", "Exclusive ownership of an input", "A production quota", "Economies of scale"]', 'E', 1, '정답 (E) Economies of scale
근거: the entire market at a lower average cost (시장 전체에 더 낮은 평균비용으로 공급)
풀이: 여러 업체가 주문을 나눠 받을 때보다 한 업체가 모두 맡을 때 제품 한 개당 비용이 낮다. 소규모로 출발하는 업체는 기존 대기업만큼 싸게 만들기 어렵다. 생산 규모를 키울수록 장기평균비용이 하락하는 현상을 규모의 경제라고 한다.
오답 풀이
(A) 담합이라면 여러 업체가 가격이나 생산량에 합의해야 한다. 이 사례의 비용 차이는 한 회사가 혼자 공급해도 생긴다.
(B) 특허는 경쟁사의 기술 사용을 법으로 제한한다. 다른 회사가 똑같은 설비를 갖출 수 있어도 생산 규모에 따라 비용은 달라진다.
(C) 필수 원료를 한 업체가 독점하면 작은 업체는 원료부터 못 구한다. 문제에서는 작은 업체들도 생산은 가능하다고 본다.
(D) 생산 할당제라면 기업마다 만들 수 있는 양에 제한이 있다. 여기서 신규 업체를 불리하게 만드는 것은 개당 비용이다.
[어휘] average cost 평균비용, barrier 장벽, Economies of scale 규모의 경제', 11, '{"translation": "한 기업이 여러 소기업보다 더 낮은 평균비용으로 시장 전체에 공급할 때 생기는 진입 장벽의 원천은?\\n(A) 담합\\n(B) 특허\\n(C) 투입 요소 독점 소유\\n(D) 생산 할당\\n(E) 규모의 경제", "vocab": [["average cost", "평균비용"], ["barrier", "장벽"], ["Economies of scale", "규모의 경제"]], "solution": "여러 업체가 주문을 나눠 받을 때보다 한 업체가 모두 맡을 때 제품 한 개당 비용이 낮다. 소규모로 출발하는 업체는 기존 대기업만큼 싸게 만들기 어렵다. 생산 규모를 키울수록 장기평균비용이 하락하는 현상을 규모의 경제라고 한다.", "strategy": "1. 한 회사가 생산을 늘릴 때의 단위 비용을 본다.\\n2. 법적 제한과 기술에 따른 비용 차이를 가른다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Which region has an absolute advantage in jars?', 'Two regions have identical resources. The table shows the daily output of each region if it uses all of its resources to produce one product.
|Region|Jars|Tiles|
|Belna|30|60|
|Orren|20|60|', 'NONE', '["Both regions", "It depends on the trade price.", "Orren only", "Belna only", "Neither region"]', 'D', 1, '정답 (D) Belna only
근거: Jars, Belna 30, Orren 20 (단지 하루 생산량이 벨나 30개, 오렌 20개)
풀이: 두 지역 모두 같은 자원을 하루 내내 단지를 만드는 데만 쓴다. 벨나는 30개, 오렌은 20개를 만들어 벨나가 30−20=10개 더 생산한다. 같은 투입으로 산출량이 더 많은 벨나만 단지 생산에 절대우위가 있다.
오답 풀이
(A) 두 지역이 똑같이 60개씩 만드는 물건은 타일이다. 비교할 단지 열에서는 두 지역의 수치가 다르다.
(B) 교역 가격은 단지를 타일 몇 개와 바꿀지에 관계된다. 거래를 시작하기 전에도 하루 생산 능력은 비교할 수 있다.
(C) 오렌의 20은 단지를 만드는 데 드는 시간이 아니다. 하루에 완성한 개수이므로 30보다 작은 값이 불리하다.
(E) 자원이 똑같다고 생산 능력까지 같지는 않다. 하루가 끝날 때 벨나에는 오렌보다 단지가 열 개 더 있다.
[어휘] identical resources 동일한 자원, daily output 하루 생산량, absolute advantage 절대우위', 12, '{"translation": "자료 해석\\n두 지역이 가진 자원은 같다. 표는 모든 자원으로 한 제품만 만들 때 각 지역의 하루 생산량이다.\\n|지역|단지|타일|\\n|벨나|30|60|\\n|오렌|20|60|\\n\\n단지 생산에 절대우위가 있는 지역은?\\n(A) 두 지역 모두\\n(B) 교역 가격에 달려 있다.\\n(C) 오렌만\\n(D) 벨나만\\n(E) 어느 지역도 아님", "vocab": [["identical resources", "동일한 자원"], ["daily output", "하루 생산량"], ["absolute advantage", "절대우위"]], "solution": "두 지역 모두 같은 자원을 하루 내내 단지를 만드는 데만 쓴다. 벨나는 30개, 오렌은 20개를 만들어 벨나가 30−20=10개 더 생산한다. 같은 투입으로 산출량이 더 많은 벨나만 단지 생산에 절대우위가 있다.", "strategy": "1. 표가 산출량인지 투입량인지 확인한다.\\n2. 비교하려는 제품의 열만 따로 읽는다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'At constant costs, how many tiles does Orren give up per jar?', 'Two regions have identical resources. The table shows the daily output of each region if it uses all of its resources to produce one product.
|Region|Jars|Tiles|
|Belna|30|60|
|Orren|20|60|', 'NONE', '["0.33", "1", "2", "3", "20"]', 'D', 1, '정답 (D) 3
근거: Orren, 20, 60 (오렌의 최대 생산량은 단지 20개 또는 타일 60개)
풀이: 오렌이 타일에 쓰던 자원을 모두 옮기면 타일 60개를 포기하고 단지 20개를 만든다. 단지 한 개가 기준이므로 60÷20=3개이며 비용은 어느 구간에서도 같다.
오답 풀이
(A) 20÷60은 타일 한 개 때문에 포기한 단지 수다. 문제에서 구하는 비용의 단위는 단지 한 개당 타일 수다.
(B) 두 지역의 타일 생산량 60과 60을 비교하면 1이 나온다. 기회비용은 지역끼리 비교한 값이 아니라 오렌 안에서 단지 한 개를 만들 때 포기하는 타일 수다.
(C) 타일 60개를 단지 30개로 나누면 2가 나온다. 단지를 30개 만드는 지역은 오렌이 아니라 벨나다.
(E) 20은 오렌이 하루 자원을 전부 썼을 때 얻는 단지 수다. 포기한 타일을 이 수로 나누는 단계가 남았다.
[어휘] constant costs 일정한 기회비용, give up 포기하다, per jar 단지 한 개당', 13, '{"translation": "비용이 일정할 때 오렌은 단지 한 개당 타일 몇 개를 포기하는가?\\n(A) 0.33\\n(B) 1\\n(C) 2\\n(D) 3\\n(E) 20", "vocab": [["constant costs", "일정한 기회비용"], ["give up", "포기하다"], ["per jar", "단지 한 개당"]], "solution": "오렌이 타일에 쓰던 자원을 모두 옮기면 타일 60개를 포기하고 단지 20개를 만든다. 단지 한 개가 기준이므로 60÷20=3개이며 비용은 어느 구간에서도 같다.", "strategy": "1. 한 단위를 만들 재화를 분모에 쓴다.\\n2. 대신 줄어드는 생산량을 분자에 놓는다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Why is marginal revenue equal to price for a competitive farm?', NULL, 'NONE', '["Its fixed cost is zero.", "It must cut price on earlier units.", "It faces the entire market demand.", "Its average cost is constant.", "It sells extra units at the going price."]', 'E', 1, '정답 (E) It sells extra units at the going price.
근거: a competitive farm (경쟁 시장에서 가격을 받아들이는 농가)
풀이: 많은 농가 중 한 곳이 조금 더 출하해도 시장 가격은 달라지지 않는다. 기존 판매분의 수입은 그대로이고 한 단위를 판 가격만큼만 총수입이 증가한다. 따라서 경쟁 농가의 한계수입은 시장 가격과 같다.
오답 풀이
(A) 한 단위를 더 팔 때 고정비용이 늘지 않는다는 사실을 고정비용이 없다는 뜻으로 혼동했다. 농지 임차료가 있어도 곡식을 한 단위 더 팔아 얻는 수입은 시장 가격과 같다.
(B) 기존 판매분까지 값을 내려야 한다면 그만큼 수입을 잃어 추가 수입이 가격보다 작아진다. 경쟁 농가는 값을 내릴 필요가 없다.
(C) 시장 전체의 수요와 농가 한 곳이 마주하는 수요를 혼동했다. 시장 수요곡선은 우하향해도 개별 농가는 주어진 가격에서 원하는 만큼 팔 수 있다.
(D) 한 단위를 만드는 평균비용이 달라져도 구매자가 지급하는 가격은 같다. 비용의 모양으로 판매 수입을 설명할 수 없다.
[어휘] marginal revenue 한계수입, going price 시장 거래 가격, extra units 추가 판매분', 14, '{"translation": "경쟁 농가의 한계수입이 가격과 같은 이유는?\\n(A) 고정비용이 없다.\\n(B) 기존 판매분도 가격을 낮춰야 한다.\\n(C) 시장 전체 수요에 직면한다.\\n(D) 평균비용이 일정하다.\\n(E) 시장 가격에 추가 판매한다.", "vocab": [["marginal revenue", "한계수입"], ["going price", "시장 거래 가격"], ["extra units", "추가 판매분"]], "solution": "많은 농가 중 한 곳이 조금 더 출하해도 시장 가격은 달라지지 않는다. 기존 판매분의 수입은 그대로이고 한 단위를 판 가격만큼만 총수입이 증가한다. 따라서 경쟁 농가의 한계수입은 시장 가격과 같다.", "strategy": "1. 가격을 결정하는 주체를 찾는다.\\n2. 추가 판매가 기존 판매분의 수입에 영향을 주는지 본다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Each vase uses the same amount of glaze, and glaze becomes cheaper. With demand fixed, what happens in the competitive vase market?', NULL, 'NONE', '["Price: increases; Quantity: decreases", "Price: increases; Quantity: increases", "Price: decreases; Quantity: decreases", "Price: decreases; Quantity: increases", "Price: no change; Quantity: no change"]', 'D', 1, '정답 (D) Price: decreases; Quantity: increases
근거: Each vase uses the same amount of glaze, and glaze becomes cheaper (꽃병마다 같은 양의 유약을 쓰는데 유약값이 싸졌다)
풀이: 유약 가격이 하락하면 꽃병 하나를 더 만드는 비용이 줄어 기존 가격에서도 더 많은 꽃병을 공급할 수 있다. 공급곡선이 오른쪽으로 이동해 예전 가격에서는 꽃병이 남는다. 수요곡선을 따라 가격이 하락하며 균형 거래량은 증가한다.
오답 풀이
(A) 판매자가 같은 가격에 내놓는 꽃병이 감소할 때 생기는 결과다. 유약이 저렴해지면 생산을 줄일 이유가 없다.
(B) 가격도 오르고 더 많이 팔리려면 소비자가 꽃병을 더 선호하는 등의 변화가 필요하다. 문제는 수요를 고정했다.
(C) 꽃병 수요가 감소했을 때의 결과다. 문제에서는 수요가 그대로이고 공급이 증가하므로, 구매자는 기존 수요곡선을 따라 더 싼 꽃병을 더 많이 산다.
(E) 수요가 고정돼도 공급 조건은 달라진다. 예전 가격에서는 생산자가 내놓은 꽃병이 다 팔리지 않아 조정이 필요하다.
[어휘] glaze 유약, demand 수요, competitive 경쟁적인', 15, '{"translation": "꽃병 하나마다 같은 양의 유약을 쓰는데 유약값이 내렸다. 수요가 일정할 때 경쟁 시장의 변화는?\\n(A) 가격 상승; 거래량 감소\\n(B) 가격 상승; 거래량 증가\\n(C) 가격 하락; 거래량 감소\\n(D) 가격 하락; 거래량 증가\\n(E) 가격 불변; 거래량 불변", "vocab": [["glaze", "유약"], ["demand", "수요"], ["competitive", "경쟁적인"]], "solution": "유약 가격이 하락하면 꽃병 하나를 더 만드는 비용이 줄어 기존 가격에서도 더 많은 꽃병을 공급할 수 있다. 공급곡선이 오른쪽으로 이동해 예전 가격에서는 꽃병이 남는다. 수요곡선을 따라 가격이 하락하며 균형 거래량은 증가한다.", "strategy": "1. 변화가 어느 시장 참여자의 비용에 작용하는지 찾는다.\\n2. 움직이지 않은 곡선을 따라 새 교점을 찾는다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'What is the average variable cost of three books?', 'The table shows the short-run total cost of a bookbinder.
|Books|Total cost|
|0|$24|
|1|$36|
|2|$44|
|3|$60|
|4|$84|', 'NONE', '["$8", "$12", "$16", "$20", "$36"]', 'B', 1, '정답 (B) $12
근거: 0, $24 / 3, $60 (0권과 3권의 총비용은 각각 24달러와 60달러)
풀이: 한 권도 만들지 않을 때 드는 24달러가 고정비용이다. 세 권의 총비용에서 이를 빼면 가변비용은 60−24=36달러다. 세 권에 걸쳐 쓴 돈이므로 한 권당 평균가변비용은 36÷3=12달러다.
오답 풀이
(A) 24÷3=8달러는 매 권에 나눠 얹은 고정비용이다. 구하려는 것은 작업량에 따라 달라지는 비용의 몫이다.
(C) 두 권에서 세 권으로 늘리면 총비용이 60−44=16달러 증가한다. 이는 세 번째 책만의 한계비용이다.
(D) 60÷3에는 일을 시작하기 전부터 드는 비용까지 들어간다. 20달러는 고정비용 몫도 포함한 평균총비용이다.
(E) 60달러에서 24달러를 뺀 데까지는 맞다. 36달러는 세 권에 든 금액을 모두 합친 값이다.
[어휘] bookbinder 제본업자, total cost 총비용, average variable cost 평균가변비용', 16, '{"translation": "자료 해석\\n표는 한 제본소의 단기 총비용이다.\\n|책 권수|총비용|\\n|0|24달러|\\n|1|36달러|\\n|2|44달러|\\n|3|60달러|\\n|4|84달러|\\n\\n책 세 권 생산 시 평균가변비용은?\\n(A) $8\\n(B) $12\\n(C) $16\\n(D) $20\\n(E) $36", "vocab": [["bookbinder", "제본업자"], ["total cost", "총비용"], ["average variable cost", "평균가변비용"]], "solution": "한 권도 만들지 않을 때 드는 24달러가 고정비용이다. 세 권의 총비용에서 이를 빼면 가변비용은 60−24=36달러다. 세 권에 걸쳐 쓴 돈이므로 한 권당 평균가변비용은 36÷3=12달러다.", "strategy": "1. 생산량이 0인 행에서 출발한다.\\n2. 생산량에 따라 달라지는 금액만 골라 만든 수량으로 나눈다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'If each book sells for $19, by how much does producing the fourth book change profit?', 'The table shows the short-run total cost of a bookbinder.
|Books|Total cost|
|0|$24|
|1|$36|
|2|$44|
|3|$60|
|4|$84|', 'NONE', '["−$2", "−$24", "−$5", "+$5", "+$19"]', 'C', 1, '정답 (C) −$5
근거: $19, $60, $84 (판매 단가와 3권 및 4권의 총비용)
풀이: 세 권에서 네 권으로 늘리면 총비용이 84−60=24달러 증가한다. 한 권을 더 팔아 받는 돈은 19달러뿐이므로 이윤 변화는 19−24=−5달러다. 즉 네 번째 책 때문에 이윤이 5달러 감소한다.
오답 풀이
(A) 네 권의 평균비용은 84÷4=21달러여서 단가와의 차이가 −2달러다. 네 번째 권에만 든 추가 비용은 평균과 다르다.
(B) 총비용이 24달러 늘어나는 것은 맞지만 책이 한 권 더 팔린다. 추가 판매 대금까지 반영해야 손실을 알 수 있다.
(D) 24−19는 추가 비용이 수입을 초과한 액수다. 비용 쪽이 더 크므로 이 차이만큼 이윤을 잃는다.
(E) 19달러가 전부 이윤이 되려면 네 번째 권을 공짜로 만들어야 한다. 표에서는 총비용이 60달러에서 84달러로 늘었다.
[어휘] fourth book 네 번째 책, profit 이윤, sells for ~에 팔리다', 17, '{"translation": "판매 가격이 권당 19달러라면 네 번째 책 생산이 이윤을 얼마나 바꾸는가?\\n(A) −$2\\n(B) −$24\\n(C) −$5\\n(D) +$5\\n(E) +$19", "vocab": [["fourth book", "네 번째 책"], ["profit", "이윤"], ["sells for", "~에 팔리다"]], "solution": "세 권에서 네 권으로 늘리면 총비용이 84−60=24달러 증가한다. 한 권을 더 팔아 받는 돈은 19달러뿐이므로 이윤 변화는 19−24=−5달러다. 즉 네 번째 책 때문에 이윤이 5달러 감소한다.", "strategy": "1. 인접한 두 행의 차이를 구한다.\\n2. 늘어난 수입에서 늘어난 비용을 뺀다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Along a given demand curve, a seller cuts price by 4 percent and quantity demanded rises by 9 percent. Why does revenue rise?', NULL, 'NONE', '["Demand is price elastic.", "Demand is unit elastic.", "Supply must be vertical.", "Demand shifts left.", "Demand is perfectly inelastic."]', 'A', 1, '정답 (A) Demand is price elastic.
근거: cuts price by 4 percent and quantity demanded rises by 9 percent (가격 4% 하락, 수요량 9% 증가)
풀이: 가격은 원래의 0.96배, 판매량은 1.09배가 돼 총수입은 0.96×1.09=1.0464배로 증가한다. 수요량의 반응이 더 커 가격탄력성의 절댓값이 9÷4=2.25로 1을 넘는다. 이런 수요는 가격에 탄력적이다.
오답 풀이
(B) 단위탄력적이면 가격 변화율과 수요량 변화율의 절댓값이 같다. 4%와 9%는 같은 크기가 아니다.
(C) 공급이 수직이면 주어진 물량이 가격에 반응하지 않는다. 문제에 제시된 두 변화율은 공급자의 생산 반응을 나타내지 않는다.
(D) 가격 변화에 따른 움직임을 수요곡선의 이동으로 혼동했다. 가격을 내려 구매량이 9% 증가한 것은 같은 수요곡선 위의 움직임이다. 수요가 왼쪽으로 이동하면 같은 가격에서 사려는 양이 감소한다.
(E) 완전비탄력적이라면 할인해도 사는 양이 그대로라 판매 수입만 줄어든다. 실제 구매량은 9% 증가했다.
[어휘] quantity demanded 수요량, revenue 총수입, price elastic 가격에 탄력적인', 18, '{"translation": "한 수요곡선 위에서 가격이 4% 내리자 수요량이 9% 늘었다. 총수입이 증가하는 이유는?\\n(A) 수요가 가격에 탄력적이다.\\n(B) 단위탄력적이다.\\n(C) 공급이 수직이다.\\n(D) 수요가 감소한다.\\n(E) 수요가 완전비탄력적이다.", "vocab": [["quantity demanded", "수요량"], ["revenue", "총수입"], ["price elastic", "가격에 탄력적인"]], "solution": "가격은 원래의 0.96배, 판매량은 1.09배가 돼 총수입은 0.96×1.09=1.0464배로 증가한다. 수요량의 반응이 더 커 가격탄력성의 절댓값이 9÷4=2.25로 1을 넘는다. 이런 수요는 가격에 탄력적이다.", "strategy": "1. 변화율의 절댓값을 비교한다.\\n2. 가격과 수량의 새 비율을 곱해 검산한다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Which quantity maximizes total surplus when external costs are included?', 'The graph shows the market for dyed fabric. MPC is marginal private cost, MSC is marginal social cost, and MB is both the marginal private benefit and the marginal social benefit.

[[img:/testprep/img/ap_micro01_x.svg]]', 'NONE', '["Q1", "Q2", "Zero", "Between Q1 and Q2", "Above Q2"]', 'A', 1, '정답 (A) Q1
근거: MB, MSC, Q1 (한계편익과 사회적 한계비용의 교점 아래 수량)
풀이: 염색 피해까지 비용에 넣으면 직물을 한 단위 더 만들 때의 순편익은 MB−MSC다. Q1 전에는 이 차이가 양수이고 Q1을 지나면 음수다. 따라서 사회 전체의 총잉여가 가장 큰 생산량은 Q1이다.
오답 풀이
(B) Q2는 염색업자가 직접 치르는 비용만 반영한 교점이다. 그 수량에서 추가 직물의 편익은 외부 피해까지 감당하지 못한다.
(C) 오염 피해가 발생해도 처음 몇 단위에서는 MB가 MSC보다 높다. 생산을 전면 중단하면 이 순편익까지 사라진다.
(D) 사적 균형과 사회적 최적의 중간에서 타협하면 된다고 생각하기 쉽다. 하지만 Q1을 넘은 구간에서는 MSC가 MB보다 높다. 직물을 한 단위 줄이면 잃는 편익보다 절약하는 사회적 비용이 더 크다.
(E) Q2 오른쪽에서는 소비자의 추가 편익이 업체 자신의 추가 비용에도 못 미친다. 외부 피해까지 더하면 손해가 더욱 커진다.
[어휘] external costs 외부비용, total surplus 총잉여, marginal social cost 사회적 한계비용', 19, '{"translation": "자료 해석\\n염색 직물 시장의 그래프다. MPC는 사적 한계비용, MSC는 사회적 한계비용이다. 사적 한계편익과 사회적 한계편익은 같으며 MB로 나타낸다.\\n\\n외부비용까지 포함할 때 총잉여를 극대화하는 수량은?\\n(A) Q1\\n(B) Q2\\n(C) 0\\n(D) 두 수량 사이\\n(E) Q2보다 큼", "vocab": [["external costs", "외부비용"], ["total surplus", "총잉여"], ["marginal social cost", "사회적 한계비용"]], "solution": "염색 피해까지 비용에 넣으면 직물을 한 단위 더 만들 때의 순편익은 MB−MSC다. Q1 전에는 이 차이가 양수이고 Q1을 지나면 음수다. 따라서 사회 전체의 총잉여가 가장 큰 생산량은 Q1이다.", "strategy": "1. 사회 전체의 비용과 편익을 나타내는 두 곡선을 고른다.\\n2. 교점을 수량 축에 내린다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'A museum charges residents less for identical admission because their demand is more elastic. Resale is impossible. What practice is this?', NULL, 'NONE', '["Predatory pricing", "Product differentiation", "Marginal-cost pricing", "Price fixing among rivals", "Price discrimination"]', 'E', 1, '정답 (E) Price discrimination
근거: charges residents less for identical admission … Resale is impossible (같은 입장에 주민 요금이 더 싸고 재판매가 불가능하다)
풀이: 관람할 수 있는 전시는 같지만 가격에 더 민감한 주민에게만 싼 표를 판다. 주민이 싼 표를 사서 외지인에게 넘길 수도 없으므로 두 요금이 유지된다. 이처럼 같은 서비스를 집단에 따라 다른 가격에 파는 관행은 가격차별이다.
오답 풀이
(A) 요금을 낮췄다는 사실만 보고 경쟁자를 몰아내려는 가격으로 본 것이다. 문제에는 비용보다 싸게 판다거나 경쟁 박물관을 내쫓으려 한다는 말이 없다. 할인 기준은 주민의 가격 민감도다.
(B) 두 집단의 요금이 다르니 상품도 다르다고 생각한 것이다. identical admission이라고 했으므로 두 집단이 사는 관람 서비스는 같고 가격만 다르다.
(C) 한계비용에 맞춰 요금을 정했다면 같은 관람을 하는 두 집단의 요금이 달라질 이유가 없다. 여기서 요금을 가르는 것은 수요의 탄력성이다.
(D) 담합하려면 다른 박물관과 요금을 함께 정해야 한다. 이 사례에서는 한 박물관이 두 집단의 요금을 스스로 정한다.
[어휘] residents 지역 주민, admission 입장, Resale 재판매', 20, '{"translation": "박물관이 수요가 더 탄력적인 주민에게 같은 입장권을 싸게 판다. 재판매가 불가능할 때 이 행위는?\\n(A) 약탈 가격 설정\\n(B) 제품 차별화\\n(C) 한계비용 가격 설정\\n(D) 경쟁사 간 가격 담합\\n(E) 가격 차별", "vocab": [["residents", "지역 주민"], ["admission", "입장"], ["Resale", "재판매"]], "solution": "관람할 수 있는 전시는 같지만 가격에 더 민감한 주민에게만 싼 표를 판다. 주민이 싼 표를 사서 외지인에게 넘길 수도 없으므로 두 요금이 유지된다. 이처럼 같은 서비스를 집단에 따라 다른 가격에 파는 관행은 가격차별이다.", "strategy": "1. 비용이나 품질의 차이가 있는지 확인한다.\\n2. 고객을 나누는 기준과 재판매 가능성을 점검한다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Two regions, Velo and Kima, use only labor and have constant costs. Velo needs 3 labor hours per net and 9 per sail. Kima needs 4 per net and 8 per sail. Which region has comparative advantage in sails, and how many nets does it give up per sail?', NULL, 'NONE', '["Kima, 2", "Kima, 8", "Kima, 0.5", "Velo, 3", "Velo, 4"]', 'A', 1, '정답 (A) Kima, 2
근거: Velo 3, 9 / Kima 4, 8 (그물 한 개와 돛 한 장에 필요한 각 지역의 노동 시간)
풀이: 키마가 돛에 쓰는 8시간을 그물 생산으로 돌린다. 한 개에 4시간이므로 8÷4=2개를 만들 수 있다. 벨로는 9÷3=3개를 포기하므로 키마가 돛에 비교우위를 갖는다.
오답 풀이
(B) 키마가 돛 한 장에 쓰는 8은 시간이다. 그 시간에 포기한 그물 수를 알려면 그물 하나에 걸리는 4시간을 써야 한다.
(C) 4÷8=0.5는 키마에서 그물 하나를 만들 때 포기하는 돛의 수다. 분모에 그물 한 개의 시간을 넣어야 한다.
(D) 벨로가 포기하는 그물 3개는 맞다. 하지만 키마는 그물 2개만 포기하면 돼 같은 돛 한 장을 더 적은 희생으로 만든다.
(E) 4는 키마에서 그물 한 개를 만들 때 필요한 시간이다. 벨로의 돛 한 장과 바꿀 수 있는 그물은 9시간 동안 만드는 3개다.
[어휘] labor hours 노동 시간, comparative advantage 비교우위, sail 돛', 21, '{"translation": "벨로와 키마는 노동만 쓰며 기회비용이 일정하다. 벨로는 그물 하나에 3시간, 돛 하나에 9시간이 들고 키마는 각각 4시간, 8시간이 든다. 돛에 비교우위가 있는 지역과 그곳에서 돛 하나를 만들 때 포기하는 그물 수는?\\n(A) 키마, 2개\\n(B) 키마, 8개\\n(C) 키마, 0.5개\\n(D) 벨로, 3개\\n(E) 벨로, 4개", "vocab": [["labor hours", "노동 시간"], ["comparative advantage", "비교우위"], ["sail", "돛"]], "solution": "키마가 돛에 쓰는 8시간을 그물 생산으로 돌린다. 한 개에 4시간이므로 8÷4=2개를 만들 수 있다. 벨로는 9÷3=3개를 포기하므로 키마가 돛에 비교우위를 갖는다.", "strategy": "1. 만들려는 재화 한 단위에 드는 시간을 포기하는 재화 한 단위에 드는 시간으로 나눈다.\\n2. 두 지역의 비용을 같은 단위로 비교한다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'New tools raise the marginal product of tile setters at every employment level. Output price is fixed. How does the equilibrium change?', 'The graph shows a competitive labor market for tile setters.

[[img:/testprep/img/ap_micro01_f.svg]]', 'NONE', '["Wage: increases; Employment: decreases", "Wage: decreases; Employment: increases", "Wage: decreases; Employment: decreases", "Wage: increases; Employment: increases", "Wage: no change; Employment: no change"]', 'D', 1, '정답 (D) Wage: increases; Employment: increases
근거: raise the marginal product of tile setters at every employment level (모든 고용 수준에서 타일 시공원의 한계생산물을 높인다)
풀이: 시공원 한 명이 추가로 붙이는 타일이 많아지면 시공 단가가 같아도 그 사람이 벌어 주는 수입은 커진다. 업체들의 노동 수요가 증가해 기존 공급곡선의 오른쪽 위에서 새 균형이 이루어진다. 임금은 상승하고 고용량은 증가한다.
오답 풀이
(A) 일할 사람이 부족해지면 임금이 오르면서 고용이 감소할 수 있다. 여기서 달라진 것은 한 명이 시공할 수 있는 양이다.
(B) 일하려는 시공원이 같은 임금에 더 많이 나서면 임금이 하락할 수 있다. 이번 변화는 고용주가 한 명에게 지불할 의향을 높인다.
(C) 임금이 하락하고 고용량도 감소하려면 업체들의 노동 수요가 감소해야 한다. 한 명이 더 많이 시공하면 사람을 덜 써도 된다고 생각하기 쉽지만, 시공 단가가 같으면 한 명이 벌어 주는 수입이 커져 노동 수요는 오히려 증가한다.
(E) 시공 단가가 고정돼도 한 명을 더 써서 얻는 매출은 달라진다. 기존 임금에서는 고용하려는 인원이 공급 인원을 넘는다.
[어휘] tile setters 타일 시공원, employment 고용, marginal product 한계생산물', 22, '{"translation": "자료 해석\\n그래프는 타일 시공 인력의 경쟁 노동 시장이다.\\n\\n새 도구 덕분에 모든 고용 수준에서 타일 시공원의 한계생산물이 커진다. 제품 가격이 고정이면 균형은 어떻게 변하는가?\\n(A) 임금 상승; 고용량 감소\\n(B) 임금 하락; 고용량 증가\\n(C) 임금 하락; 고용량 감소\\n(D) 임금 상승; 고용량 증가\\n(E) 임금 불변; 고용량 불변", "vocab": [["tile setters", "타일 시공원"], ["employment", "고용"], ["marginal product", "한계생산물"]], "solution": "시공원 한 명이 추가로 붙이는 타일이 많아지면 시공 단가가 같아도 그 사람이 벌어 주는 수입은 커진다. 업체들의 노동 수요가 증가해 기존 공급곡선의 오른쪽 위에서 새 균형이 이루어진다. 임금은 상승하고 고용량은 증가한다.", "strategy": "1. 한계생산물의 변화가 어느 곡선을 움직이는지 정한다.\\n2. 기존 공급곡선 위에서 새 교점을 찾는다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Input prices are constant. Which of the following applies between the two marked quantities?', 'The graph shows a firm’s long-run average total cost (LRATC) curve. It is horizontal between Q1 and Q2.

[[img:/testprep/img/ap_micro01_a.svg]]', 'NONE', '["Economies of scale", "Diseconomies of scale", "Constant returns to scale", "Rising average cost", "Falling total cost"]', 'C', 1, '정답 (C) Constant returns to scale
근거: horizontal between Q1 and Q2 (Q1과 Q2 사이에서 수평이다)
풀이: Q1에서 Q2까지는 생산량을 늘려도 한 개를 만드는 평균비용이 일정하다. 요소 가격이 일정할 때 모든 투입을 두 배로 늘리면 생산량도 두 배가 되는 관계다. 이 구간의 특징은 규모에 대한 수익 불변이다.
오답 풀이
(A) 규모의 경제가 나타나는 구간에서는 오른쪽으로 갈수록 단위당 비용이 낮아진다. Q1과 Q2 사이에는 그런 경사가 없다.
(B) 규모가 지나치게 커져 관리비 부담이 커진다면 평균비용이 상승한다. 표시된 두 점은 세로축 높이가 같다.
(D) 평균비용이 증가하는 우상향 부분은 Q2를 지나야 나타난다. 문항은 두 표시 사이로 범위를 한정했다.
(E) 수평선이 뜻하는 것은 개당 비용의 불변이다. 0보다 큰 평균비용이 그대로인데 생산량이 증가하면 둘을 곱한 총비용은 증가한다.
[어휘] long-run average total cost 장기평균총비용, horizontal 수평인, returns to scale 규모에 대한 수익', 23, '{"translation": "자료 해석\\n한 기업의 장기평균총비용(LRATC) 곡선이다. Q1과 Q2 사이에서 수평이다.\\n\\n생산 요소의 가격은 일정하다. 표시된 두 생산량 사이에 해당하는 것은?\\n(A) 규모의 경제\\n(B) 규모의 불경제\\n(C) 규모에 대한 수익 불변\\n(D) 평균비용 상승\\n(E) 총비용 감소", "vocab": [["long-run average total cost", "장기평균총비용"], ["horizontal", "수평인"], ["returns to scale", "규모에 대한 수익"]], "solution": "Q1에서 Q2까지는 생산량을 늘려도 한 개를 만드는 평균비용이 일정하다. 요소 가격이 일정할 때 모든 투입을 두 배로 늘리면 생산량도 두 배가 되는 관계다. 이 구간의 특징은 규모에 대한 수익 불변이다.", "strategy": "1. 분석 기간을 확인한다.\\n2. 표시된 구간 안의 단위 비용 변화만 본다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Film cameras become fashionable as the price of lenses used to make them falls. What happens to the equilibrium price and quantity of film cameras?', NULL, 'NONE', '["Price: increases; Quantity: increases", "Price: increases; Quantity: decreases", "Price: indeterminate; Quantity: increases", "Price: decreases; Quantity: decreases", "Price: decreases; Quantity: increases"]', 'C', 1, '정답 (C) Price: indeterminate; Quantity: increases
근거: become fashionable … price of lenses used to make them falls (유행이 시작되고 생산용 렌즈 가격은 하락한다)
풀이: 유행으로 카메라 수요가 증가하고 렌즈 가격 하락으로 공급도 증가한다. 두 변화가 모두 거래량을 늘리지만 수요 증가는 가격을 올리고 공급 증가는 가격을 내린다. 따라서 거래량은 증가하고 가격 방향은 확정할 수 없다.
오답 풀이
(A) 유행의 효과가 원가 절감의 효과보다 클 때는 가능하다. 어느 쪽의 가격 효과가 더 큰지는 주어지지 않았다.
(B) 공급만 감소했을 때의 결과다. 렌즈 가격이 하락하면 생산비가 줄어 공급은 오히려 증가하고, 유행으로 수요도 증가한다.
(D) 카메라 수요가 감소하면 가격이 하락하고 거래량도 감소할 수 있다. 여기서는 유행으로 수요가 증가하고 렌즈 가격 하락으로 공급도 증가하므로 거래량이 감소할 수 없다.
(E) 렌즈 값만 생각하면 카메라 가격도 하락할 듯하다. 새로 카메라를 찾는 사람이 충분히 많으면 가격 하락이 상쇄될 수 있다.
[어휘] fashionable 유행하는, lenses 렌즈, equilibrium price 균형 가격', 24, '{"translation": "필름 카메라가 유행하는 한편 카메라를 만드는 데 쓰는 렌즈의 가격이 하락한다. 필름 카메라의 균형 가격과 거래량은 어떻게 변하는가?\\n(A) 가격 상승; 거래량 증가\\n(B) 가격 상승; 거래량 감소\\n(C) 가격 불확정; 거래량 증가\\n(D) 가격 하락; 거래량 감소\\n(E) 가격 하락; 거래량 증가", "vocab": [["fashionable", "유행하는"], ["lenses", "렌즈"], ["equilibrium price", "균형 가격"]], "solution": "유행으로 카메라 수요가 증가하고 렌즈 가격 하락으로 공급도 증가한다. 두 변화가 모두 거래량을 늘리지만 수요 증가는 가격을 올리고 공급 증가는 가격을 내린다. 따라서 거래량은 증가하고 가격 방향은 확정할 수 없다.", "strategy": "1. 변화를 하나씩 따로 적용한다.\\n2. 두 효과가 충돌하는 변수에만 불확정을 표시한다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Why do fishers overharvest an open-access reef?', NULL, 'NONE', '["Fish are nonrival.", "Access fees are prohibitive.", "Marginal social cost is zero.", "Each ignores part of the depletion cost.", "Each fisher owns the entire stock."]', 'D', 1, '정답 (D) Each ignores part of the depletion cost.
근거: open-access reef (누구나 들어가 조업할 수 있는 암초 어장)
풀이: 누구나 잡을 수 있는 어장에서는 한 어민이 물고기를 남겨도 다른 어민이 가져갈 수 있다. 한 마리를 더 잡은 수익은 본인이 갖지만 어족 감소에 따른 피해는 다른 어민도 진다. 이처럼 남에게 돌아가는 비용을 빼고 판단해 남획이 일어난다.
오답 풀이
(A) 한 어민의 그물에 들어간 물고기는 다른 어민이 잡을 수 없다. 어장 출입이 자유로워도 어획에는 경합성이 있다.
(B) 감당하기 힘든 입어료를 받는다면 참여가 줄어든다. 이 어장의 문제는 누구나 들어올 수 있다는 데 있다.
(C) 어장에 들어갈 때 돈을 내지 않아도 다음 사람의 어획 기회가 줄어든다. 무료 이용과 사회적 비용 0은 서로 다르다.
(E) 어족 전체를 한 사람이 소유하면 앞으로 잡을 물고기의 가치도 자신에게 돌아온다. 어획을 스스로 조절할 유인이 더 크다.
[어휘] overharvest 남획하다, depletion 고갈, stock 어족 자원량', 25, '{"translation": "누구나 이용하는 암초에서 물고기가 남획되는 이유는?\\n(A) 물고기는 비경합적이다.\\n(B) 입장료가 지나치게 높다.\\n(C) 사회적 한계비용이 0이다.\\n(D) 각자가 고갈 비용의 일부를 고려하지 않는다.\\n(E) 각자가 물고기 전체를 소유한다.", "vocab": [["overharvest", "남획하다"], ["depletion", "고갈"], ["stock", "어족 자원량"]], "solution": "누구나 잡을 수 있는 어장에서는 한 어민이 물고기를 남겨도 다른 어민이 가져갈 수 있다. 한 마리를 더 잡은 수익은 본인이 갖지만 어족 감소에 따른 피해는 다른 어민도 진다. 이처럼 남에게 돌아가는 비용을 빼고 판단해 남획이 일어난다.", "strategy": "1. 한 단위를 사용할 때 피해를 보는 사람을 적는다.\\n2. 선택한 사람이 내는 비용과 사회 전체의 비용을 견준다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'A bakery’s annual operating permit fee rises. It is independent of output. What changes in the short run?', NULL, 'NONE', '["Fixed cost: decreases; Marginal cost: decreases", "Fixed cost: no change; Marginal cost: no change", "Fixed cost: increases; Marginal cost: no change", "Fixed cost: no change; Marginal cost: increases", "Fixed cost: increases; Marginal cost: increases"]', 'C', 1, '정답 (C) Fixed cost: increases; Marginal cost: no change
근거: annual operating permit fee rises. It is independent of output (생산량과 무관한 연간 영업 허가료가 오른다)
풀이: 빵을 몇 개 굽든 연간 허가료 인상분은 같아 고정비용이 증가한다. 빵을 한 개 더 구웠을 때와 굽기 전의 총비용에 같은 금액이 더해지므로 추가 허가료 차이는 0이다. 따라서 한계비용은 변하지 않는다.
오답 풀이
(A) 허가료 인상은 빵집의 연간 지출을 늘린다. 생산량과 무관한 지출이어서 추가로 굽는 빵의 비용을 절약해 주지도 않는다.
(B) 빵 한 개를 더 굽는 비용에 영향이 없다는 점은 맞다. 다만 생산량이 0이어도 내야 할 연간 금액은 예전보다 크다.
(D) 빵 한 개마다 수수료를 부과하면 추가 생산비가 커진다. 이번에는 연간 영업 허가 한 번에 붙는 요금이다.
(E) 인상분을 빵 개수로 나누면 개당 평균비용은 커진다. 다음 빵을 만들면서 허가를 또 받지는 않으므로 한계비용은 그대로다.
[어휘] permit fee 허가 수수료, independent of ~와 무관한, marginal cost 한계비용', 26, '{"translation": "빵집의 연간 영업 허가료가 오른다. 생산량과 무관한 경우 단기 비용 변화는?\\n(A) 고정비용 감소; 한계비용 감소\\n(B) 고정비용 불변; 한계비용 불변\\n(C) 고정비용 증가; 한계비용 불변\\n(D) 고정비용 불변; 한계비용 증가\\n(E) 고정비용 증가; 한계비용 증가", "vocab": [["permit fee", "허가 수수료"], ["independent of", "~와 무관한"], ["marginal cost", "한계비용"]], "solution": "빵을 몇 개 굽든 연간 허가료 인상분은 같아 고정비용이 증가한다. 빵을 한 개 더 구웠을 때와 굽기 전의 총비용에 같은 금액이 더해지므로 추가 허가료 차이는 0이다. 따라서 한계비용은 변하지 않는다.", "strategy": "1. 고정된 금액과 개당 금액을 구분한다.\\n2. 인접한 두 생산량에서 추가 납부액을 비교한다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Which of the following is true about dominant strategies in this game?', 'The table shows the daily profits of two bakeries, Rill and Tern, that simultaneously choose to specialize in delivery or counter sales. The first entry in each cell is Rill’s profit, and the second is Tern’s profit. The bakeries do not cooperate.
|Rill / Tern|Delivery|Counter|
|Delivery|$70, $40|$90, $65|
|Counter|$55, $60|$80, $50|', 'NONE', '["Both bakeries have a dominant strategy to choose Delivery.", "Rill has a dominant strategy to choose Delivery, but Tern has no dominant strategy.", "Tern has a dominant strategy to choose Counter, but Rill has no dominant strategy.", "Rill has a dominant strategy to choose Counter, but Tern has no dominant strategy.", "Neither bakery has a dominant strategy."]', 'B', 1, '정답 (B) Rill has a dominant strategy to choose Delivery, but Tern has no dominant strategy.
근거: 릴의 이윤: 70>55, 90>80 / 턴의 이윤: 40<65, 60>50
풀이: 릴은 턴이 배달을 고르면 70달러와 55달러 중 70달러를, 턴이 매장을 고르면 90달러와 80달러 중 90달러를 얻는 배달이 낫다. 어느 경우에도 배달이 나으므로 배달이 릴의 우월전략이다. 턴은 릴이 배달이면 매장(65>40), 릴이 매장이면 배달(60>50)이 나아 우월전략이 없다.
오답 풀이
(A) 릴에 대해서는 맞다. 그러나 턴은 릴이 배달을 고르면 배달로 40달러, 매장으로 65달러를 벌어 배달이 늘 낫지는 않다.
(C) 릴이 배달일 때만 보고 턴에게 매장이 늘 낫다고 본 것이다. 릴이 매장을 고르면 턴은 매장 50달러보다 배달 60달러가 낫다.
(D) 릴에게 우월전략이 있다는 점은 맞지만 방향이 반대다. 매장을 고르면 70달러 대신 55달러, 90달러 대신 80달러를 번다.
(E) 턴의 최선이 바뀌는 것을 릴에게도 적용했다. 릴은 턴이 무엇을 고르든 배달의 이윤이 더 크다.
[어휘] dominant strategy 우월전략, simultaneously 동시에, cooperate 협력하다, specialize in ~에 전념하다', 27, '{"translation": "자료 해석\\n표는 배달과 매장 판매 중 무엇에 전념할지 동시에 고르는 두 빵집 릴과 턴의 하루 이윤이다. 각 칸의 앞은 릴, 뒤는 턴의 이윤이다. 두 빵집은 협력하지 않는다.\\n|릴 / 턴|배달|매장|\\n|배달|70달러, 40달러|90달러, 65달러|\\n|매장|55달러, 60달러|80달러, 50달러|\\n\\n이 게임의 우월전략에 관한 설명으로 옳은 것은?\\n(A) 두 빵집 모두 배달이 우월전략이다.\\n(B) 릴은 배달이 우월전략이지만 턴에게는 우월전략이 없다.\\n(C) 턴은 매장 판매가 우월전략이지만 릴에게는 우월전략이 없다.\\n(D) 릴은 매장 판매가 우월전략이지만 턴에게는 우월전략이 없다.\\n(E) 두 빵집 모두 우월전략이 없다.", "vocab": [["dominant strategy", "우월전략"], ["simultaneously", "동시에"], ["cooperate", "협력하다"], ["specialize in", "~에 전념하다"]], "solution": "릴은 턴이 배달을 고르면 70달러와 55달러 중 70달러를, 턴이 매장을 고르면 90달러와 80달러 중 90달러를 얻는 배달이 낫다. 어느 경우에도 배달이 나으므로 배달이 릴의 우월전략이다. 턴은 릴이 배달이면 매장(65>40), 릴이 매장이면 배달(60>50)이 나아 우월전략이 없다.", "strategy": "1. 상대의 선택을 하나로 고정하고 자기 이윤만 비교한다.\\n2. 상대의 두 선택 모두에서 같은 전략이 나아야 우월전략이다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Which of the following describes the Nash equilibrium and Tern’s profit in that equilibrium?', 'The table shows the daily profits of two bakeries, Rill and Tern, that simultaneously choose to specialize in delivery or counter sales. The first entry in each cell is Rill’s profit, and the second is Tern’s profit. The bakeries do not cooperate.
|Rill / Tern|Delivery|Counter|
|Delivery|$70, $40|$90, $65|
|Counter|$55, $60|$80, $50|', 'NONE', '["Rill chooses Delivery, Tern chooses Counter, and Tern earns $65.", "Rill chooses Delivery, Tern chooses Delivery, and Tern earns $40.", "Rill chooses Counter, Tern chooses Delivery, and Tern earns $60.", "Rill chooses Counter, Tern chooses Counter, and Tern earns $50.", "There is no Nash equilibrium because the bakeries do not cooperate."]', 'A', 1, '정답 (A) Rill chooses Delivery, Tern chooses Counter, and Tern earns $65.
근거: 첫 행 둘째 칸 $90, $65 (릴 배달, 턴 매장)
풀이: 내쉬 균형은 상대의 선택이 그대로일 때 누구도 혼자 바꿔서 이득을 볼 수 없는 칸이다. 릴이 배달, 턴이 매장이면 릴이 혼자 매장으로 바꿀 때 90달러가 80달러로 줄고, 턴이 혼자 배달로 바꿀 때 65달러가 40달러로 준다. 그래서 두 빵집 모두 선택을 바꾸지 않는다.
오답 풀이
(B) 이 칸에서는 턴이 혼자 매장으로 바꾸면 40달러가 65달러로 늘어난다. 바꿀 까닭이 있으므로 균형이 아니다.
(C) 턴은 머무르겠지만 릴이 혼자 배달로 바꾸면 55달러가 70달러로 늘어난다. 한 사람만 만족해서는 균형이 되지 않는다.
(D) 릴은 배달로 바꿔 80달러를 90달러로, 턴은 배달로 바꿔 50달러를 60달러로 늘릴 수 있다. 둘 다 떠나려는 칸이다.
(E) 내쉬 균형은 상대의 선택을 그대로 두고 자기 혼자 바꿨을 때의 이윤을 비교해 찾는다. 협력하지 않는다고 해서 균형이 없어지지 않는다.
[어휘] Nash equilibrium 내쉬 균형, cooperate 협력하다, earn 벌다', 28, '{"translation": "내쉬 균형과 그 균형에서 턴의 이윤을 옳게 설명한 것은?\\n(A) 릴은 배달, 턴은 매장 판매를 고르고 턴은 65달러를 번다.\\n(B) 릴은 배달, 턴도 배달을 고르고 턴은 40달러를 번다.\\n(C) 릴은 매장 판매, 턴은 배달을 고르고 턴은 60달러를 번다.\\n(D) 릴과 턴 모두 매장 판매를 고르고 턴은 50달러를 번다.\\n(E) 두 빵집이 협력하지 않으므로 내쉬 균형이 없다.", "vocab": [["Nash equilibrium", "내쉬 균형"], ["cooperate", "협력하다"], ["earn", "벌다"]], "solution": "내쉬 균형은 상대의 선택이 그대로일 때 누구도 혼자 바꿔서 이득을 볼 수 없는 칸이다. 릴이 배달, 턴이 매장이면 릴이 혼자 매장으로 바꿀 때 90달러가 80달러로 줄고, 턴이 혼자 배달로 바꿀 때 65달러가 40달러로 준다. 그래서 두 빵집 모두 선택을 바꾸지 않는다.", "strategy": "1. 칸마다 한 사람만 전략을 바꿔 본다.\\n2. 두 사람 모두 바꿔도 이득이 없는 칸을 찾는다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Income rises by 8 percent and demand for meal kits rises by 12 percent at unchanged prices. What is the income elasticity?', NULL, 'NONE', '["−1.5", "0.67", "1.5", "4", "20"]', 'C', 1, '정답 (C) 1.5
근거: Income rises by 8 percent … demand … rises by 12 percent (소득 8% 증가, 수요 12% 증가)
풀이: 수요량 변화율을 소득 변화율로 나누면 12%÷8%=1.5이다. 두 변수가 같은 방향으로 변해 양수이고 수요량이 소득보다 큰 비율로 증가하므로 값은 1보다 크다.
오답 풀이
(A) 가격탄력성에서 보던 음의 부호를 붙일 필요가 없다. 소득이 늘었을 때 간편 조리 세트도 더 많이 샀다.
(B) 8÷12로 나누면 수요가 1% 증가할 때의 소득 증가율이 된다. 변화의 원인인 소득 증가율을 분모에 둔다.
(D) 12−8=4는 두 증가율의 차이인 4%포인트다. 배율을 묻는 질문에 퍼센트포인트 차이로 답할 수 없다.
(E) 8과 12를 합한 20은 소득과 수요의 두 증가율을 더한 수다. 소득 1%당 구매량 반응은 합으로 구할 수 없다.
[어휘] income elasticity 소득탄력성, meal kits 간편 조리 세트, unchanged prices 변하지 않은 가격', 29, '{"translation": "가격이 일정할 때 소득이 8%, 식사 꾸러미 수요량이 12% 늘었다. 소득탄력성은?\\n(A) −1.5\\n(B) 0.67\\n(C) 1.5\\n(D) 4\\n(E) 20", "vocab": [["income elasticity", "소득탄력성"], ["meal kits", "간편 조리 세트"], ["unchanged prices", "변하지 않은 가격"]], "solution": "수요량 변화율을 소득 변화율로 나누면 12%÷8%=1.5이다. 두 변수가 같은 방향으로 변해 양수이고 수요량이 소득보다 큰 비율로 증가하므로 값은 1보다 크다.", "strategy": "1. 변화의 원인을 분모에 둔다.\\n2. 비율의 부호와 크기를 따로 점검한다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'A firm sells its output and hires labor in perfectly competitive markets. At its profit-maximizing level of employment, the marginal revenue product of labor equals the daily wage of $96, and the last worker hired adds 12 units of output per day. What is the price of the firm’s output?', NULL, 'NONE', '["$8", "$12", "$84", "$108", "$1,152"]', 'A', 1, '정답 (A) $8
근거: marginal revenue product … equals the daily wage of $96 (한계수입생산=임금 96달러), adds 12 units (12단위 증가)
풀이: 완전경쟁시장에서 상품을 팔면 한계수입생산은 가격×한계생산물이다. 이윤을 극대화하는 고용량에서는 이 값이 임금과 같으므로 가격×12=96이다. 따라서 가격은 96÷12=8달러다.
오답 풀이
(B) 추가 생산량 12단위를 가격으로 읽었다. 가격이 12달러라면 마지막 근로자가 144달러를 벌어 와 기업은 더 고용하려 한다.
(C) 임금에서 추가 생산량을 뺐다. 마지막 근로자가 12단위를 팔아 96달러를 벌어 온다는 관계가 빠졌다.
(D) 달러인 96과 생산량인 12를 더했다. 단위가 다른 두 수를 더하면 가격이 되지 않는다.
(E) 96에 12를 곱했다. 96달러는 이미 가격과 생산량을 곱한 값이므로 가격을 구하려면 나누어야 한다.
[어휘] marginal revenue product 한계수입생산, wage 임금, employment 고용량, output 생산량', 30, '{"translation": "한 기업이 완전경쟁시장에서 상품을 팔고 노동을 고용한다. 이윤을 극대화하는 고용량에서 노동의 한계수입생산은 하루 임금 96달러와 같고, 마지막 근로자는 하루 생산량을 12단위 늘린다. 이 상품의 가격은?\\n(A) $8\\n(B) $12\\n(C) $84\\n(D) $108\\n(E) $1,152", "vocab": [["marginal revenue product", "한계수입생산"], ["wage", "임금"], ["employment", "고용량"], ["output", "생산량"]], "solution": "완전경쟁시장에서 상품을 팔면 한계수입생산은 가격×한계생산물이다. 이윤을 극대화하는 고용량에서는 이 값이 임금과 같으므로 가격×12=96이다. 따라서 가격은 96÷12=8달러다.", "strategy": "1. 이윤을 극대화하는 고용량에서 같아지는 두 값을 쓴다.\\n2. 한계수입생산을 가격과 한계생산물의 곱으로 풀어 모르는 값을 구한다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Why would this firm expand from Q1?', 'The line marked P is the price received by a competitive firm, and MC is its marginal cost. The price exceeds the firm’s minimum average variable cost.

[[img:/testprep/img/ap_micro01_r.svg]]', 'NONE', '["Fixed cost rises with output.", "Total revenue is falling.", "Marginal revenue exceeds marginal cost.", "Demand slopes downward for the firm.", "Price is below marginal cost."]', 'C', 1, '정답 (C) Marginal revenue exceeds marginal cost.
근거: Q1, P, MC (Q1에서 가격선이 한계비용곡선보다 위에 있다)
풀이: 이 기업은 시장 가격 P로 추가 생산분도 판매할 수 있다. Q1에서 한 개를 더 만드는 데 드는 MC는 P보다 낮아 한 단위 더 팔 때 이윤이 증가한다. 즉 Q1에서 한계수입이 한계비용보다 크다.
오답 풀이
(A) 고정비용은 Q1에서 Q2로 생산을 늘려도 그대로다. 기존 설비 비용은 추가 한 단위를 만들 유인을 설명하지 못한다.
(B) 가격선이 양의 높이에서 수평이므로 한 개 더 팔 때마다 P만큼 판매 수입이 더해진다. 총수입이 감소하지 않는다.
(D) 시장 전체의 수요와 개별 기업의 수요를 구별해야 한다. 이 기업이 받는 가격은 판매량과 관계없이 수평선 P에 있다.
(E) MC가 P를 웃도는 곳은 교점 오른쪽의 Q3다. 그곳에서는 오히려 생산량을 줄여야 이윤이 증가한다.
[어휘] competitive firm 경쟁 기업, marginal revenue 한계수입, marginal cost 한계비용', 31, '{"translation": "자료 해석\\nP는 경쟁 기업이 받는 가격이고 MC는 이 기업의 한계비용이다. 가격은 평균가변비용의 최솟값보다 높다.\\n\\n기업이 Q1에서 증산할 이유는?\\n(A) 고정비용이 생산과 함께 늘어난다.\\n(B) 총수입이 감소한다.\\n(C) 한계수입이 한계비용을 초과한다.\\n(D) 개별 기업 수요가 우하향한다.\\n(E) 가격이 한계비용보다 낮다.", "vocab": [["competitive firm", "경쟁 기업"], ["marginal revenue", "한계수입"], ["marginal cost", "한계비용"]], "solution": "이 기업은 시장 가격 P로 추가 생산분도 판매할 수 있다. Q1에서 한 개를 더 만드는 데 드는 MC는 P보다 낮아 한 단위 더 팔 때 이윤이 증가한다. 즉 Q1에서 한계수입이 한계비용보다 크다.", "strategy": "1. 기업의 가격선을 찾는다.\\n2. 주어진 수량에서 추가 수입과 추가 비용을 비교한다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'A nonrefundable deposit was paid last week. Why should a traveler ignore it when deciding whether to go today?', NULL, 'NONE', '["It is lost under either choice.", "It makes travel costless.", "It can be recovered by canceling.", "It is a future cost.", "It raises the payoff from travel."]', 'A', 1, '정답 (A) It is lost under either choice.
근거: A nonrefundable deposit was paid last week (지난주에 환불되지 않는 예약금을 냈다)
풀이: 오늘 떠나든 취소하든 지난주에 낸 예약금은 돌려받지 못한다. 두 경우의 차이를 구하면 예약금은 서로 지워지므로 앞으로 더 드는 돈과 여행에서 얻는 만족만 비교한다. 이미 지출해 회수할 수 없는 예약금은 매몰비용이다.
오답 풀이
(B) 예약금을 이미 냈어도 남은 숙박비나 교통비가 들 수 있다. 출발해야만 발생할 비용은 여전히 따져야 한다.
(C) 취소할 때 돈을 돌려받을 수 있다면 여행을 택하며 포기하는 금액이 생긴다. 이 예약에는 환불이 허용되지 않는다.
(D) 여행 날짜가 오늘이라도 돈을 낸 날은 지난주다. 이제 내릴 결정으로 그 지출의 발생 여부를 바꿀 수 없다.
(E) 이미 낸 돈이 아깝다는 마음은 여행을 통해 새로 얻을 즐거움을 늘려 주지 않는다. 취소해도 같은 돈을 잃는다.
[어휘] nonrefundable 환불되지 않는, deposit 예약금, recovered 돌려받은, 회수된', 32, '{"translation": "지난주 환불 불가 예약금을 냈다. 오늘 여행 여부를 정할 때 이를 무시하는 이유는?\\n(A) 어느 쪽이든 돌려받지 못한다.\\n(B) 여행을 무료로 만든다.\\n(C) 취소하면 회수된다.\\n(D) 미래 비용이다.\\n(E) 여행의 보상을 높인다.", "vocab": [["nonrefundable", "환불되지 않는"], ["deposit", "예약금"], ["recovered", "돌려받은, 회수된"]], "solution": "오늘 떠나든 취소하든 지난주에 낸 예약금은 돌려받지 못한다. 두 경우의 차이를 구하면 예약금은 서로 지워지므로 앞으로 더 드는 돈과 여행에서 얻는 만족만 비교한다. 이미 지출해 회수할 수 없는 예약금은 매몰비용이다.", "strategy": "1. 현재 바꿀 수 있는 선택을 적는다.\\n2. 앞으로 달라질 비용과 편익만 남긴다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'With the tariff, how do domestic production and imports change?', 'A small importing country faces the world price Pw. The dashed line Pt shows the domestic price after a tariff.

[[img:/testprep/img/ap_micro01_t.svg]]', 'NONE', '["Production: decreases; Imports: decreases", "Production: increases; Imports: decreases", "Production: increases; Imports: increases", "Production: no change; Imports: no change", "Production: decreases; Imports: increases"]', 'B', 1, '정답 (B) Production: increases; Imports: decreases
근거: Pw, Pt, Q1, Q2, Q3, Q4 (관세 전후 두 가격에서의 공급량과 수요량)
풀이: 관세로 국내 가격이 Pw에서 Pt로 상승하면 공급곡선에서 읽은 국내 생산량은 Q1에서 Q2로 증가한다. 국내 수요량은 Q4에서 Q3으로 감소하므로 두 수량의 차이인 수입량은 Q4−Q1에서 Q3−Q2로 감소한다.
오답 풀이
(A) 국내 소비자가 덜 산다는 이유로 국내 기업도 덜 만든다고 볼 수 없다. 더 높은 가격을 받는 국내 기업은 공급량을 늘린다.
(C) 국내에서 더 만들고 소비자는 덜 사면 해외에서 채워야 할 물량은 양쪽에서 줄어든다. Pt의 두 교점이 더 가깝다.
(D) 소국이라 세계 가격 Pw에 미치는 영향이 없어도 국내에서는 Pt를 적용한다. 국내 두 곡선과 만나는 위치가 바뀐다.
(E) 국내 생산량이 줄고 수입량이 늘어나는 방향은 Pt에서 Pw로 가격이 하락할 때다. 이는 관세를 없애는 경우에 해당한다.
[어휘] tariff 관세, domestic production 국내 생산, imports 수입량', 33, '{"translation": "자료 해석\\n소규모 수입국이 세계 가격 Pw에 직면한다. 점선 Pt는 관세가 붙은 뒤의 국내 가격이다.\\n\\n관세를 도입한 뒤 국내 생산량과 수입량의 변화는?\\n(A) 국내 생산 감소; 수입량 감소\\n(B) 국내 생산 증가; 수입량 감소\\n(C) 국내 생산 증가; 수입량 증가\\n(D) 국내 생산 불변; 수입량 불변\\n(E) 국내 생산 감소; 수입량 증가", "vocab": [["tariff", "관세"], ["domestic production", "국내 생산"], ["imports", "수입량"]], "solution": "관세로 국내 가격이 Pw에서 Pt로 상승하면 공급곡선에서 읽은 국내 생산량은 Q1에서 Q2로 증가한다. 국내 수요량은 Q4에서 Q3으로 감소하므로 두 수량의 차이인 수입량은 Q4−Q1에서 Q3−Q2로 감소한다.", "strategy": "1. 두 가격에서 공급량을 각각 읽는다.\\n2. 같은 가격의 수요량에서 공급량을 뺀다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'A studio earns $94,000 in revenue, pays $53,000 in explicit costs and forgoes a $32,000 salary. What is economic profit if there are no other costs?', NULL, 'NONE', '["$9,000", "$41,000", "$62,000", "$73,000", "$85,000"]', 'A', 1, '정답 (A) $9,000
근거: $94,000 … $53,000 … forgoes a $32,000 salary (수입과 명시적 비용 외에 포기한 급여가 있다)
풀이: 회계적 이윤은 94,000−53,000=41,000달러다. 주인이 일을 바꾸어 받을 수 있었던 32,000달러도 비용이므로 경제적 이윤은 41,000−32,000=9,000달러다.
오답 풀이
(B) 94,000달러에서 장부상 지출만 뺀 41,000달러는 회계적 이윤이다. 다른 직장에 다녔다면 얻을 급여도 희생했다.
(C) 94,000−32,000은 다른 직장의 급여만 고려한 값이다. 작업실 운영을 위해 실제로 지출한 53,000달러가 빠졌다.
(D) 41,000달러에 32,000달러를 더하면 받지 못한 급여를 실제 수입처럼 인정하게 된다. 일자리를 포기한 대가는 비용 쪽에 넣는다.
(E) 53,000+32,000=85,000달러는 주인이 사업을 위해 치른 전체 비용이다. 이 금액을 매출에서 빼야 남는 돈을 알 수 있다.
[어휘] explicit costs 명시적 비용, forgoes 포기하다, economic profit 경제적 이윤', 34, '{"translation": "공방 총수입은 94,000달러, 명시적 비용은 53,000달러, 포기한 연봉은 32,000달러다. 다른 비용이 없다면 경제적 이윤은?\\n(A) $9,000\\n(B) $41,000\\n(C) $62,000\\n(D) $73,000\\n(E) $85,000", "vocab": [["explicit costs", "명시적 비용"], ["forgoes", "포기하다"], ["economic profit", "경제적 이윤"]], "solution": "회계적 이윤은 94,000−53,000=41,000달러다. 주인이 일을 바꾸어 받을 수 있었던 32,000달러도 비용이므로 경제적 이윤은 41,000−32,000=9,000달러다.", "strategy": "1. 실제 지출과 포기한 소득을 나눈다.\\n2. 총수입에서 두 비용을 한 번씩 뺀다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'A new licensing rule reduces the number of eligible guides. Demand is unchanged. What happens in a competitive guide market?', NULL, 'NONE', '["Wage: increases; Employment: decreases", "Wage: decreases; Employment: increases", "Wage: increases; Employment: increases", "Wage: decreases; Employment: decreases", "Wage: no change; Employment: no change"]', 'A', 1, '정답 (A) Wage: increases; Employment: decreases
근거: reduces the number of eligible guides. Demand is unchanged (자격을 갖춘 안내원 수는 줄고 수요는 그대로다)
풀이: 새 면허 규정 때문에 같은 임금에 일할 자격을 가진 안내원 수가 감소한다. 노동 공급곡선이 왼쪽으로 이동하면서 업체들은 남은 안내원을 구하려고 더 높은 임금을 제시한다. 기존 수요곡선 위에서 임금은 상승하고 고용량은 감소한다.
오답 풀이
(B) 더 많은 안내원이 자격을 얻으면 낮은 임금에 고용을 늘릴 수 있다. 자격을 얻기 어려워진 이번 규정은 반대로 작용한다.
(C) 여행사의 노동 수요가 증가하면 임금이 상승하고 고용량도 증가할 수 있다. 문제에는 수요가 그대로라고 나와 있으므로, 임금 상승은 자격을 갖춘 안내원이 줄어든 결과다.
(D) 안내원이 덜 고용된다는 사실만 보고 여행사의 채용 수요가 줄었다고 보면 안 된다. 자격자가 귀해져 임금에는 상승 압력이 생긴다.
(E) 여행사가 원하는 인원에 변화가 없어도 예전 임금으로 채울 수 있는 자리가 줄어든다. 기존 균형에서는 인력이 부족해진다.
[어휘] licensing rule 면허 규정, eligible 자격이 있는, employment 고용', 35, '{"translation": "새 면허 규정으로 자격을 갖춘 안내원이 줄었다. 수요가 일정한 경쟁 시장의 변화는?\\n(A) 임금 상승; 고용량 감소\\n(B) 임금 하락; 고용량 증가\\n(C) 임금 상승; 고용량 증가\\n(D) 임금 하락; 고용량 감소\\n(E) 임금 불변; 고용량 불변", "vocab": [["licensing rule", "면허 규정"], ["eligible", "자격이 있는"], ["employment", "고용"]], "solution": "새 면허 규정 때문에 같은 임금에 일할 자격을 가진 안내원 수가 감소한다. 노동 공급곡선이 왼쪽으로 이동하면서 업체들은 남은 안내원을 구하려고 더 높은 임금을 제시한다. 기존 수요곡선 위에서 임금은 상승하고 고용량은 감소한다.", "strategy": "1. 근로자 쪽 변화인지 고용주 쪽 변화인지 구분한다.\\n2. 그대로 남은 곡선 위에서 이동을 읽는다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Three diners value one seat each at $31, $26 and $18. At $21 per seat, what is their combined consumer surplus?', NULL, 'NONE', '["$10", "$12", "$15", "$42", "$57"]', 'C', 1, '정답 (C) $15
근거: $31, $26 and $18 … $21 per seat (세 손님의 지불 의사와 좌석당 가격)
풀이: 21달러를 낼 의사가 있는 손님은 두 명이다. 첫째는 31−21=10달러, 둘째는 26−21=5달러의 이득을 얻는다. 셋째는 사지 않아 이득이 0이다. 세 사람의 소비자잉여 합계는 10+5+0=15달러다.
오답 풀이
(A) 가장 비싸게 평가하는 손님 한 명의 이득만 10달러다. 좌석을 26달러로 평가한 손님도 사고 나서 5달러가 남는다.
(B) 세 번째 손님에게 18−21=−3달러를 더하면 12달러가 나온다. 손해를 보면서 좌석을 사야 할 의무는 없다.
(D) 21달러씩 두 명이 낸 42달러는 식당이 받은 돈이다. 손님이 기대한 가치 중 지불한 돈을 넘어서는 부분을 구해야 한다.
(E) 31+26=57달러는 구매자 두 명이 최대로 낼 의사가 있는 합계다. 이들은 좌석을 무료로 받지 않고 42달러를 냈다.
[어휘] diners 식사 손님, per seat 좌석당, consumer surplus 소비자잉여', 36, '{"translation": "세 손님이 좌석 한 개에 각각 31, 26, 18달러의 가치를 둔다. 좌석당 21달러일 때 소비자잉여 합은?\\n(A) $10\\n(B) $12\\n(C) $15\\n(D) $42\\n(E) $57", "vocab": [["diners", "식사 손님"], ["per seat", "좌석당"], ["consumer surplus", "소비자잉여"]], "solution": "21달러를 낼 의사가 있는 손님은 두 명이다. 첫째는 31−21=10달러, 둘째는 26−21=5달러의 이득을 얻는다. 셋째는 사지 않아 이득이 0이다. 세 사람의 소비자잉여 합계는 10+5+0=15달러다.", "strategy": "1. 구매자부터 가려낸다.\\n2. 각 구매자가 남긴 차액을 더한다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'At the profit-maximizing quantity, what is the deadweight loss?', 'The graph shows a single-price monopolist with no fixed cost.

[[img:/testprep/img/ap_micro01_b.svg]]', 'NONE', '["$0", "$512", "$1,024", "$1,536", "$2,048"]', 'B', 1, '정답 (B) $512
근거: MR과 MC가 만나는 32, 수요와 MC가 만나는 64, 세로 거리 $52−$20
풀이: 독점 기업은 한계수입과 한계비용이 만나는 32단위를 팔고 수요곡선에서 52달러를 받는다. 효율적인 수량은 수요와 한계비용이 만나는 64단위다. 사중손실은 이 사이의 삼각형이므로 ½×(64−32)×(52−20)=512달러다.
오답 풀이
(A) 독점 기업에 이윤이 생기니 손실이 없다고 보았다. 그러나 32와 64 사이에는 비용보다 더 낼 사람이 있는데도 팔리지 않는다.
(C) 32×32로 이윤 직사각형을 구했거나 삼각형 넓이의 ½을 빠뜨렸다. 팔리지 않은 32단위의 순편익은 52−20에서 0까지 줄어든다.
(D) 독점 이윤 1,024달러와 사중손실 512달러를 더했다. 이윤은 구매자에게서 기업으로 옮겨 간 몫이어서 사회가 잃은 것이 아니다.
(E) 64단위 전체에 32달러를 곱했다. 처음 32단위는 실제로 거래되어 손실이 아니고, 남은 부분도 삼각형이라 절반을 곱해야 한다.
[어휘] deadweight loss 사중손실, profit-maximizing quantity 이윤을 극대화하는 수량, single-price monopolist 단일 가격 독점 기업', 37, '{"translation": "자료 해석\\n고정비용이 없는 단일 가격 독점 기업의 그래프다.\\n\\n이윤을 극대화하는 수량에서 사중손실은?\\n(A) $0\\n(B) $512\\n(C) $1,024\\n(D) $1,536\\n(E) $2,048", "vocab": [["deadweight loss", "사중손실"], ["profit-maximizing quantity", "이윤을 극대화하는 수량"], ["single-price monopolist", "단일 가격 독점 기업"]], "solution": "독점 기업은 한계수입과 한계비용이 만나는 32단위를 팔고 수요곡선에서 52달러를 받는다. 효율적인 수량은 수요와 한계비용이 만나는 64단위다. 사중손실은 이 사이의 삼각형이므로 ½×(64−32)×(52−20)=512달러다.", "strategy": "1. 독점 수량과 효율적인 수량을 따로 찾는다.\\n2. 두 수량 사이에서 수요와 한계비용이 만드는 삼각형의 밑변과 높이를 읽는다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Why might a competitive firm operate despite a loss when price exceeds average variable cost at its optimal output?', NULL, 'NONE', '["Its total cost is below revenue.", "It earns positive economic profit.", "It avoids all fixed costs.", "It covers part of fixed cost.", "It can raise price at will."]', 'D', 1, '정답 (D) It covers part of fixed cost.
근거: a loss when price exceeds average variable cost (손실이 나지만 가격이 평균가변비용을 넘는다)
풀이: 조업을 멈추면 고정비용 전체가 손실이다. 가격이 평균가변비용보다 높으면 조업했을 때 수입에서 가변비용을 빼고도 돈이 남는다. 그 돈으로 고정비용 일부를 메우므로 손실이 고정비용보다 작아진다.
오답 풀이
(A) 총비용보다 수입이 클 때는 이윤이 양수다. 손실이 난다는 전제에서 수입이 넘는 것은 가변비용뿐이다.
(B) 추가 생산으로 손실을 줄이는 일과 흑자를 내는 일은 다르다. 고정비용을 전부 충당하지 못한 만큼 경제적 이윤은 음수다.
(C) 조업을 계속해도 임차료 같은 고정비용을 내야 한다. 판매 수입으로 그 일부를 지불할 수 있어 유리한 것이다.
(E) 경쟁 기업이 마음대로 가격을 높이면 구매자는 같은 제품을 파는 다른 곳으로 간다. 주어진 가격에서 조업 여부를 판단한다.
[어휘] operate 조업하다, average variable cost 평균가변비용, fixed cost 고정비용', 38, '{"translation": "경쟁 기업의 최적 생산량에서 가격이 평균가변비용보다 높다. 적자에도 조업하는 이유는?\\n(A) 총비용이 수입보다 작다.\\n(B) 경제적 이윤이 양수다.\\n(C) 고정비용을 모두 피한다.\\n(D) 고정비용 일부를 충당한다.\\n(E) 마음대로 가격을 올린다.", "vocab": [["operate", "조업하다"], ["average variable cost", "평균가변비용"], ["fixed cost", "고정비용"]], "solution": "조업을 멈추면 고정비용 전체가 손실이다. 가격이 평균가변비용보다 높으면 조업했을 때 수입에서 가변비용을 빼고도 돈이 남는다. 그 돈으로 고정비용 일부를 메우므로 손실이 고정비용보다 작아진다.", "strategy": "1. 중단 시 부담하는 비용을 적는다.\\n2. 생산 시 수입으로 가변비용을 충당하는지 본다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Between its endpoints, Westmoor’s Lorenz curve lies farther from the line of equality at every point than Eastvale’s does. Which of the following must be true?', NULL, 'NONE', '["Westmoor has a lower Gini coefficient and a more equal income distribution.", "Westmoor has a higher average income than Eastvale.", "Westmoor has a lower Gini coefficient and a less equal income distribution.", "Westmoor has a higher Gini coefficient and a less equal income distribution.", "Every household in Westmoor earns less than every household in Eastvale."]', 'D', 1, '정답 (D) Westmoor has a higher Gini coefficient and a less equal income distribution.
근거: farther from the line of equality (완전평등선에서 더 멀다)
풀이: 로렌츠 곡선은 소득이 낮은 가구부터 쌓은 소득의 비율을 나타낸다. 완전평등선에서 멀수록 소득이 일부 가구에 몰려 있다. 지니계수는 완전평등선과 곡선 사이의 넓이를 완전평등선 아래 삼각형의 넓이로 나눈 값이므로, 곡선이 모든 곳에서 더 먼 웨스트무어의 지니계수가 더 크다.
오답 풀이
(A) 완전평등선에서 먼 것을 평등한 것으로 거꾸로 읽었다. 이 선에 가까울수록 소득이 고르게 나뉜 사회다.
(B) 로렌츠 곡선의 두 축은 모두 비율이라 소득이 얼마인지는 나타나지 않는다. 두 지역의 평균 소득은 이 그림으로 비교할 수 없다.
(C) 소득이 덜 평등하다는 말은 맞지만 지니계수의 방향이 틀렸다. 지니계수는 0에 가까울수록 평등하고 불평등할수록 커진다.
(E) 곡선은 한 지역 안에서 소득이 어떻게 나뉘었는지만 보여 준다. 두 지역의 가구 소득을 하나씩 견줄 수는 없다.
[어휘] Lorenz curve 로렌츠 곡선, Gini coefficient 지니계수, line of equality 완전평등선, income distribution 소득 분배', 39, '{"translation": "양 끝점을 뺀 모든 곳에서 웨스트무어의 로렌츠 곡선이 이스트베일의 곡선보다 완전평등선에서 더 멀리 있다. 반드시 옳은 것은?\\n(A) 웨스트무어의 지니계수가 더 작고 소득 분배가 더 평등하다.\\n(B) 웨스트무어의 평균 소득이 이스트베일보다 높다.\\n(C) 웨스트무어의 지니계수가 더 작고 소득 분배가 덜 평등하다.\\n(D) 웨스트무어의 지니계수가 더 크고 소득 분배가 덜 평등하다.\\n(E) 웨스트무어의 모든 가구가 이스트베일의 모든 가구보다 적게 번다.", "vocab": [["Lorenz curve", "로렌츠 곡선"], ["Gini coefficient", "지니계수"], ["line of equality", "완전평등선"], ["income distribution", "소득 분배"]], "solution": "로렌츠 곡선은 소득이 낮은 가구부터 쌓은 소득의 비율을 나타낸다. 완전평등선에서 멀수록 소득이 일부 가구에 몰려 있다. 지니계수는 완전평등선과 곡선 사이의 넓이를 완전평등선 아래 삼각형의 넓이로 나눈 값이므로, 곡선이 모든 곳에서 더 먼 웨스트무어의 지니계수가 더 크다.", "strategy": "1. 곡선이 완전평등선에서 멀어지는 방향이 무엇을 뜻하는지 먼저 정한다.\\n2. 비율만 나타낸 그림에서 금액을 끌어내지 않는다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'A per-unit tax is collected from sellers. Demand is less elastic than supply near equilibrium. Who bears more of a small tax?', NULL, 'NONE', '["Neither side", "Both equally", "Buyers", "Only the government", "Sellers"]', 'C', 1, '정답 (C) Buyers
근거: Demand is less elastic than supply near equilibrium (균형 근처에서 수요가 공급보다 덜 탄력적이다)
풀이: 세금이 생겼을 때 구매자는 판매자보다 거래량을 조절하기 어렵다. 그래서 세전 가격에서 구매자가 더 내는 금액이 판매자가 덜 받는 금액보다 크다. 종량세의 경제적 부담을 더 많이 지는 쪽은 구매자다.
오답 풀이
(A) 한 단위마다 낸 세금은 구매자가 지불한 값과 판매자가 손에 쥔 값 사이에 차이를 만든다. 양쪽 모두 피할 수는 없다.
(B) 세 부담을 반씩 나누려면 균형 근처의 수요와 공급 탄력성 크기가 같아야 한다. 문제에서는 수요 쪽이 더 작다.
(D) 정부는 거래 한 단위당 세금을 거두어 세수를 얻는다. 누가 그 돈을 받는지와 거래 당사자가 얼마씩 부담하는지는 구별한다.
(E) 판매자가 신고하고 송금한다고 해서 더 많이 부담하는 것은 아니다. 판매 가격을 올려 소비자에게 일부를 넘길 수 있다.
[어휘] per-unit tax 종량세, elastic 탄력적인, equilibrium 균형', 40, '{"translation": "판매자에게 종량세를 걷는다. 균형 주변에서 수요가 공급보다 덜 탄력적이다. 작은 세금의 더 큰 몫을 누가 부담하는가?\\n(A) 어느 쪽도 아님\\n(B) 동일 부담\\n(C) 구매자\\n(D) 정부만\\n(E) 판매자", "vocab": [["per-unit tax", "종량세"], ["elastic", "탄력적인"], ["equilibrium", "균형"]], "solution": "세금이 생겼을 때 구매자는 판매자보다 거래량을 조절하기 어렵다. 그래서 세전 가격에서 구매자가 더 내는 금액이 판매자가 덜 받는 금액보다 크다. 종량세의 경제적 부담을 더 많이 지는 쪽은 구매자다.", "strategy": "1. 세금을 정부에 내는 사람과 실제 부담하는 사람을 구분한다.\\n2. 가격이 달라질 때 어느 쪽이 거래량을 조절하기 더 어려운지 비교한다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Which pair identifies the unregulated profit-maximizing outcome?', 'A sole employer faces the labor supply curve S and the marginal factor cost curve MFC. MRP is the marginal revenue product of labor.

[[img:/testprep/img/ap_micro01_l.svg]]', 'NONE', '["Lc and Wc", "Lm and Wm", "Lc and Wm", "Lm and Wc", "Lm and the MFC at Lm"]', 'B', 1, '정답 (B) Lm and Wm
근거: MFC, MRP, S (한계요소비용과 한계수입생산의 교점에서 공급곡선까지 내려간다)
풀이: 고용주가 한 명을 더 쓸 때 늘어나는 비용은 MFC이고 추가 수입은 MRP다. 두 선이 만나는 고용량 Lm에서 이윤이 가장 크다. 그만큼의 인력이 일하겠다고 하는 임금을 공급곡선 S에서 읽으면 Wm이다.
오답 풀이
(A) Lc와 Wc는 공급곡선과 MRP가 만나는 경쟁 균형이다. 단일 고용주가 Lc까지 늘리면 마지막 인력의 비용이 기여 수입을 넘는다.
(C) Wm의 높이에서 공급곡선에 닿는 인원은 Lm뿐이다. 더 많은 인원인 Lc를 그 임금에 모을 수 없다.
(D) 고용량 Lm은 맞지만 Wc는 Lc명을 모집할 때 필요한 임금이다. Lm의 수직선과 S가 만나는 높이를 찾아야 한다.
(E) MFC에는 새 직원의 임금 외에 기존 직원들에게 더 지급할 돈도 들어간다. 이 전체 증가액이 한 명의 급여는 아니다.
[어휘] sole employer 유일한 고용주, labor supply 노동 공급, marginal factor cost 한계요소비용', 41, '{"translation": "자료 해석\\n유일한 고용주가 노동 공급곡선 S와 한계요소비용 곡선 MFC에 직면한다. MRP는 노동의 한계수입생산이다.\\n\\n규제가 없을 때 이윤 극대화 고용량과 임금의 조합은?\\n(A) Lc와 Wc\\n(B) Lm과 Wm\\n(C) Lc와 Wm\\n(D) Lm과 Wc\\n(E) Lm과 Lm에서의 MFC", "vocab": [["sole employer", "유일한 고용주"], ["labor supply", "노동 공급"], ["marginal factor cost", "한계요소비용"]], "solution": "고용주가 한 명을 더 쓸 때 늘어나는 비용은 MFC이고 추가 수입은 MRP다. 두 선이 만나는 고용량 Lm에서 이윤이 가장 크다. 그만큼의 인력이 일하겠다고 하는 임금을 공급곡선 S에서 읽으면 Wm이다.", "strategy": "1. 고용량을 정하는 두 선을 찾는다.\\n2. 같은 고용량에서 공급곡선까지 내려가 임금을 읽는다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Why does a profitable monopolistically competitive café face less demand over time?', NULL, 'NONE', '["Rivals permanently exit.", "Entry draws customers away.", "Fixed costs shift demand.", "Products become unrelated.", "Law requires a price cut."]', 'B', 1, '정답 (B) Entry draws customers away.
근거: profitable monopolistically competitive café (이윤을 얻는 독점적 경쟁 시장의 카페)
풀이: 카페가 경제적 이윤을 얻으면 비슷한 메뉴를 팔려는 가게가 새로 문을 연다. 기존 단골 일부가 새 가게로 옮겨 가므로 원래 카페는 가격을 그대로 둬도 덜 팔게 된다. 개별 카페의 수요를 줄인 원인은 경쟁 업체의 진입이다.
오답 풀이
(A) 장기에는 기업이 시장을 떠난다는 내용을 손실이 날 때와 혼동했다. 이 카페처럼 이윤이 나는 시장에는 오히려 새 가게가 들어온다.
(C) 가게의 월세는 운영 비용이다. 임대료가 달라졌다고 해서 손님들이 같은 가격의 커피를 덜 마시려는 것은 아니다.
(D) 두 카페의 메뉴가 전혀 관련이 없다면 새 카페가 들어와도 기존 손님이 옮겨 갈 이유가 약하다. 유사한 메뉴여야 경쟁이 생긴다.
(E) 법에서 가격 인하를 강제한다는 조건은 없다. 설령 값을 내리더라도 기존 수요곡선 위에서 구매량이 증가하는 효과가 먼저 생긴다.
[어휘] profitable 이윤을 내는, Entry 시장 진입, rivals 경쟁 업체', 42, '{"translation": "이윤을 내는 독점적 경쟁 카페의 수요가 장기적으로 감소하는 이유는?\\n(A) 경쟁자가 영구히 퇴출한다.\\n(B) 진입 기업이 고객을 나눠 가진다.\\n(C) 고정비용이 수요를 이동시킨다.\\n(D) 상품 간 관련이 사라진다.\\n(E) 법이 가격 인하를 강제한다.", "vocab": [["profitable", "이윤을 내는"], ["Entry", "시장 진입"], ["rivals", "경쟁 업체"]], "solution": "카페가 경제적 이윤을 얻으면 비슷한 메뉴를 팔려는 가게가 새로 문을 연다. 기존 단골 일부가 새 가게로 옮겨 가므로 원래 카페는 가격을 그대로 둬도 덜 팔게 된다. 개별 카페의 수요를 줄인 원인은 경쟁 업체의 진입이다.", "strategy": "1. 장기 진입 장벽을 확인한다.\\n2. 시장 전체와 개별 가게의 수요를 구분한다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Total output rises at a decreasing rate as labor increases with fixed capital. What must be true about marginal product?', NULL, 'NONE', '["Positive and rising", "Negative and rising", "Negative and falling", "Constant at zero", "Positive and falling"]', 'E', 1, '정답 (E) Positive and falling
근거: Total output rises at a decreasing rate (총생산량이 증가하되 증가폭은 작아진다)
풀이: 예를 들어 근로자를 한 명씩 더 쓸 때 총생산량이 10개, 16개, 20개가 된다면 추가 생산량은 6개에서 4개로 줄어든다. 생산은 여전히 늘지만 늘어나는 폭이 작아지므로 한계생산물은 양수이면서 감소한다.
오답 풀이
(A) 총생산량이 증가하니 한계생산물도 커진다고 본 것이다. 한계생산물이 커지면 총생산의 증가폭도 커져야 하는데, 문제에서는 증가폭이 작아진다.
(B) 추가 생산이 음수에서 0에 가까워져도 총생산은 계속 감소한다. 문제는 총생산이 증가하는 상황이다.
(C) 증가폭이 작아진다는 말을 총생산량이 감소한다는 뜻으로 읽은 것이다. 한계생산물이 음수라면 총생산량이 줄어야 하는데, 문제에서는 총생산량이 계속 증가한다.
(D) 한계생산물이 0으로 유지되면 사람을 더 써도 총생산은 일정하다. 증가폭이 작아지는 동안에는 여전히 새 생산물이 나온다.
[어휘] total output 총생산량, fixed capital 고정된 자본, marginal product 한계생산물', 43, '{"translation": "자본이 고정된 상태에서 노동이 늘 때 총생산은 점점 완만하게 증가한다. 한계생산물의 상태는?\\n(A) 양수이고 증가\\n(B) 음수이고 증가\\n(C) 음수이고 감소\\n(D) 0으로 일정\\n(E) 양수이고 감소", "vocab": [["total output", "총생산량"], ["fixed capital", "고정된 자본"], ["marginal product", "한계생산물"]], "solution": "예를 들어 근로자를 한 명씩 더 쓸 때 총생산량이 10개, 16개, 20개가 된다면 추가 생산량은 6개에서 4개로 줄어든다. 생산은 여전히 늘지만 늘어나는 폭이 작아지므로 한계생산물은 양수이면서 감소한다.", "strategy": "1. 총량이 늘어나는지 본다.\\n2. 그 증가분 자체가 어떻게 바뀌는지 따로 확인한다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'The price of cut roses rises by 15 percent and remains at the new level. The quantity supplied is 6 percent above its original level after one month and 24 percent above its original level after one year. Which of the following is true?', NULL, 'NONE', '["Supply is elastic after one month and inelastic after one year.", "Supply is unit elastic in both periods.", "Supply is inelastic in both periods.", "Supply is elastic in both periods.", "Supply is inelastic after one month and elastic after one year."]', 'E', 1, '정답 (E) Supply is inelastic after one month and elastic after one year.
근거: 15 percent (가격 15%), 6 percent … after one month (한 달 뒤 6%), 24 percent … after one year (1년 뒤 24%)
풀이: 공급의 가격탄력성은 공급량 변화율을 가격 변화율로 나눈 값이다. 한 달 뒤에는 6÷15=0.4로 1보다 작아 비탄력적이고, 1년 뒤에는 24÷15=1.6으로 1보다 커 탄력적이다. 시간이 지나면 장미를 더 심을 수 있어 공급이 더 크게 반응한다.
오답 풀이
(A) 나누는 순서를 뒤집어 15÷6과 15÷24로 계산하면 이렇게 보인다. 탄력성에서는 가격 변화율로 나눈다.
(B) 단위탄력적이려면 공급량도 15% 변해야 한다. 6%와 24%는 모두 15%와 다르다.
(C) 한 달 뒤의 0.4만 보고 1년 뒤에도 같다고 여겼다. 1년 뒤 공급량은 가격보다 큰 비율인 24% 늘었다.
(D) 공급량이 늘기만 하면 탄력적이라고 보았다. 한 달 뒤의 증가율 6%는 가격 상승률 15%보다 작다.
[어휘] quantity supplied 공급량, elastic 탄력적인, inelastic 비탄력적인, unit elastic 단위탄력적인', 44, '{"translation": "장미 가격이 15% 오른 뒤 그대로 유지된다. 공급량은 처음보다 한 달 뒤에는 6%, 1년 뒤에는 24% 많다. 옳은 것은?\\n(A) 공급은 한 달 뒤에는 탄력적이고 1년 뒤에는 비탄력적이다.\\n(B) 두 기간 모두 공급은 단위탄력적이다.\\n(C) 두 기간 모두 공급은 비탄력적이다.\\n(D) 두 기간 모두 공급은 탄력적이다.\\n(E) 공급은 한 달 뒤에는 비탄력적이고 1년 뒤에는 탄력적이다.", "vocab": [["quantity supplied", "공급량"], ["elastic", "탄력적인"], ["inelastic", "비탄력적인"], ["unit elastic", "단위탄력적인"]], "solution": "공급의 가격탄력성은 공급량 변화율을 가격 변화율로 나눈 값이다. 한 달 뒤에는 6÷15=0.4로 1보다 작아 비탄력적이고, 1년 뒤에는 24÷15=1.6으로 1보다 커 탄력적이다. 시간이 지나면 장미를 더 심을 수 있어 공급이 더 크게 반응한다.", "strategy": "1. 기간마다 공급량 변화율을 가격 변화율로 나눈다.\\n2. 나온 값을 1과 비교한다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Smoke from a smelter damages many nearby vineyards, but the smelter and the vineyard owners do not reach a private solution. Which of the following best explains why the external cost persists?', NULL, 'NONE', '["The marginal social cost of smelting is less than its marginal private cost.", "The vineyards’ losses are already included in the smelter’s private costs.", "Rights to clean air are not well defined, and bargaining among many parties is costly.", "The smelter produces less than the socially optimal quantity.", "The vineyards receive an external benefit from smelting."]', 'C', 1, '정답 (C) Rights to clean air are not well defined, and bargaining among many parties is costly.
근거: many nearby vineyards (근처의 많은 포도밭), do not reach a private solution (스스로 해결하지 못함)
풀이: 피해자와 가해자가 협상해 외부효과를 알맞은 수준으로 줄이려면 누구에게 권리가 있는지 분명하고 협상 비용이 작아야 한다. 여기서는 맑은 공기에 대한 권리가 분명하지 않고 포도밭이 많아 의견을 모으기 어렵다는 설명이 여기에 맞는다. 그러면 제련소는 포도밭의 손실을 계산에 넣지 않고 연기를 지나치게 많이 낸다.
오답 풀이
(A) 피해가 있으면 사회적 한계비용은 사적 한계비용에 포도밭의 손실을 더한 값이라 더 크다. 대소 관계가 반대다.
(B) 손실이 제련소의 비용에 들어 있다면 제련소가 생산량을 정할 때 이를 고려하므로 외부비용이 남지 않는다.
(D) 다른 사람의 피해를 고려하지 않으면 생산이 지나치게 많아진다. 적게 생산되는 것은 외부편익이 있을 때다.
(E) 연기는 포도밭에 피해를 준다. 포도밭이 이득을 본다면 외부비용이 아니라 외부편익이 생기는 상황이므로 문제의 조건과 맞지 않는다.
[어휘] external cost 외부비용, private solution 당사자끼리의 해결, bargaining 협상, socially optimal quantity 사회적 최적 수량', 45, '{"translation": "제련소의 연기가 근처의 많은 포도밭에 피해를 주지만 제련소와 포도밭 주인들은 스스로 해결하지 못했다. 외부비용이 계속되는 이유를 가장 잘 설명한 것은?\\n(A) 제련의 사회적 한계비용이 사적 한계비용보다 작다.\\n(B) 포도밭의 손실이 제련소의 사적 비용에 이미 들어 있다.\\n(C) 깨끗한 공기에 대한 권리가 분명하지 않고 여럿이 협상하는 데 비용이 많이 든다.\\n(D) 제련소가 사회적 최적 수량보다 적게 생산한다.\\n(E) 포도밭이 제련에서 외부편익을 얻는다.", "vocab": [["external cost", "외부비용"], ["private solution", "당사자끼리의 해결"], ["bargaining", "협상"], ["socially optimal quantity", "사회적 최적 수량"]], "solution": "피해자와 가해자가 협상해 외부효과를 알맞은 수준으로 줄이려면 누구에게 권리가 있는지 분명하고 협상 비용이 작아야 한다. 여기서는 맑은 공기에 대한 권리가 분명하지 않고 포도밭이 많아 의견을 모으기 어렵다는 설명이 여기에 맞는다. 그러면 제련소는 포도밭의 손실을 계산에 넣지 않고 연기를 지나치게 많이 낸다.", "strategy": "1. 외부효과가 비용인지 편익인지 먼저 정한다.\\n2. 당사자끼리 해결하려면 필요한 조건 중 빠진 것을 찾는다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Jae spends the entire budget on prints and pens with diminishing marginal utility. The last print costs $6 and adds 24 utils. The last pen costs $2 and adds 12 utils. With divisible goods, what small change improves utility?', NULL, 'NONE', '["Print purchases: increase; Pen purchases: decrease", "Print purchases: decrease; Pen purchases: decrease", "Print purchases: no change; Pen purchases: no change", "Print purchases: increase; Pen purchases: increase", "Print purchases: decrease; Pen purchases: increase"]', 'E', 1, '정답 (E) Print purchases: decrease; Pen purchases: increase
근거: $6 … 24 utils … $2 … 12 utils (판화와 펜의 가격 및 마지막 단위의 효용)
풀이: 판화에 쓴 마지막 1달러의 효용은 24÷6=4이고 펜은 12÷2=6이다. 판화에서 지출을 조금 덜어 펜에 쓰면 같은 돈으로 잃는 효용보다 얻는 효용이 크다. 판화 구매량을 줄이고 펜 구매량을 늘리면 된다.
오답 풀이
(A) 판화 한 장의 24가 펜 한 자루의 12보다 크지만 판화 가격도 세 배다. 한정된 돈을 어디에 쓸지는 달러당 효용으로 비교한다.
(B) 두 상품에서 모두 마지막 단위가 만족을 준다. 양쪽을 줄여 쓰지 않는 돈을 남기면 얻고 있던 효용만 잃는다.
(C) 예산을 전부 썼어도 달러당 얻는 효용이 4와 6으로 다르다. 두 상품 사이에 지출을 옮겨 만족을 더 얻을 여지가 있다.
(D) 두 상품 모두 돈을 내야 하므로 구매량을 함께 늘리려면 예산이 더 필요하다. 현재 쓸 수 있는 돈은 이미 다 썼다.
[어휘] entire budget 전체 예산, divisible goods 분할 가능한 재화, marginal utility 한계효용', 46, '{"translation": "재이는 한계효용이 체감하는 판화와 펜에 예산을 모두 쓴다. 마지막 판화는 6달러에 효용 24, 펜은 2달러에 효용 12를 준다. 분할 가능할 때 효용을 높이는 소폭 조정은?\\n(A) 판화 구입량 증가; 펜 구입량 감소\\n(B) 판화 구입량 감소; 펜 구입량 감소\\n(C) 판화 구입량 불변; 펜 구입량 불변\\n(D) 판화 구입량 증가; 펜 구입량 증가\\n(E) 판화 구입량 감소; 펜 구입량 증가", "vocab": [["entire budget", "전체 예산"], ["divisible goods", "분할 가능한 재화"], ["marginal utility", "한계효용"]], "solution": "판화에 쓴 마지막 1달러의 효용은 24÷6=4이고 펜은 12÷2=6이다. 판화에서 지출을 조금 덜어 펜에 쓰면 같은 돈으로 잃는 효용보다 얻는 효용이 크다. 판화 구매량을 줄이고 펜 구매량을 늘리면 된다.", "strategy": "1. 각 한계효용을 가격으로 나눈다.\\n2. 총지출을 유지하며 작은 금액을 옮긴다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'In a constant-cost competitive industry, demand rises permanently from long-run equilibrium. Compare the new long-run price and market output with their original levels.', NULL, 'NONE', '["Price: increases; Industry output: increases", "Price: no change; Industry output: no change", "Price: no change; Industry output: increases", "Price: decreases; Industry output: decreases", "Price: increases; Industry output: no change"]', 'C', 1, '정답 (C) Price: no change; Industry output: increases
근거: constant-cost competitive industry … demand rises permanently (비용 불변 경쟁 산업에서 수요가 영구적으로 증가한다)
풀이: 수요가 증가한 직후에는 가격 상승과 이윤이 새 기업을 끌어들인다. 산업이 커져도 단위당 최저비용이 같으므로 기업이 진입하면서 가격은 원래 수준으로 돌아온다. 이 가격에서 더 많은 기업이 생산해 장기 시장 생산량은 증가한다.
오답 풀이
(A) 수요가 늘자마자 기업 수가 고정된 동안에는 가격과 생산량이 함께 증가할 수 있다. 장기에는 이윤을 보고 새 기업이 들어온다.
(B) 장기 가격이 같아도 소비자는 그 가격에 예전보다 더 많이 산다. 개별 기업의 생산량이 그대로여도 산업 전체의 생산량은 증가한다.
(D) 수요가 계속 커진 상태에서 가격까지 낮아지면 구매량은 더 증가한다. 더 낮은 가격과 더 적은 거래량이 함께 나타날 수 없다.
(E) 가격이 올라도 공급량이 전혀 늘지 못한다고 본 결과다. 실제로는 기존 기업이 먼저 생산을 늘리고, 이윤을 보고 새 기업도 들어온다. 그래서 산업 생산량은 증가하고 가격은 원래 수준으로 돌아온다.
[어휘] constant-cost 비용 불변의, long-run equilibrium 장기 균형, market output 시장 생산량', 47, '{"translation": "비용 불변 완전경쟁 산업의 장기 균형에서 수요가 영구히 증가한다. 새 장기 균형의 가격과 시장 생산량을 처음과 비교하면?\\n(A) 가격 상승; 산업 생산량 증가\\n(B) 가격 불변; 산업 생산량 불변\\n(C) 가격 불변; 산업 생산량 증가\\n(D) 가격 하락; 산업 생산량 감소\\n(E) 가격 상승; 산업 생산량 불변", "vocab": [["constant-cost", "비용 불변의"], ["long-run equilibrium", "장기 균형"], ["market output", "시장 생산량"]], "solution": "수요가 증가한 직후에는 가격 상승과 이윤이 새 기업을 끌어들인다. 산업이 커져도 단위당 최저비용이 같으므로 기업이 진입하면서 가격은 원래 수준으로 돌아온다. 이 가격에서 더 많은 기업이 생산해 장기 시장 생산량은 증가한다.", "strategy": "1. 처음과 마지막의 장기 비용을 견준다.\\n2. 기업 한 곳과 산업 전체의 생산을 구분한다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'A mill hires labor and capital in perfectly competitive markets, and the two inputs can be substituted for each other. The marginal product of the last hour of labor is 90 units, and the wage is $10 per hour. The marginal product of the last hour of capital is 240 units, and the rental rate is $40 per hour. To produce the same output at a lower cost, how should the mill change its use of labor and capital?', NULL, 'NONE', '["Labor: increase; Capital: decrease", "Labor: increase; Capital: increase", "Labor: decrease; Capital: increase", "Labor: no change; Capital: no change", "Labor: decrease; Capital: decrease"]', 'A', 1, '정답 (A) Labor: increase; Capital: decrease
근거: 90 units / $10 (노동), 240 units / $40 (자본)
풀이: 1달러로 얻는 생산량을 비교한다. 노동은 90÷10=9단위, 자본은 240÷40=6단위다. 자본에 쓰던 1달러를 줄이면 6단위를 잃는데, 노동으로 6단위를 다시 얻는 데는 6÷9달러, 곧 약 0.67달러만 든다. 노동을 늘리고 자본을 줄이면 같은 양을 더 싸게 만들 수 있다.
오답 풀이
(B) 노동을 늘리는 방향은 맞다. 그러나 자본까지 늘리면 생산량이 늘고 비용도 커져 「같은 양을 더 적은 비용으로」라는 조건에 어긋난다.
(C) 한계생산물 240과 90만 비교하고 자본을 골랐다. 자본 한 시간은 노동의 네 배 값이라 1달러당으로는 6단위뿐이다.
(D) 바꿀 필요가 없으려면 1달러당 생산량이 같아야 한다. 9단위와 6단위로 차이가 나므로 지금 조합은 비용이 가장 작은 조합이 아니다.
(E) 둘 다 줄이면 비용은 줄지만 생산량도 함께 줄어든다. 문제는 같은 양을 만드는 방법을 묻는다.
[어휘] marginal product 한계생산물, rental rate 임대료, input 생산요소, substitute 대체하다', 48, '{"translation": "한 제분소가 완전경쟁시장에서 노동과 자본을 쓰며 두 요소는 서로 대체할 수 있다. 마지막 노동 한 시간의 한계생산물은 90단위이고 임금은 시간당 10달러다. 마지막 자본 한 시간의 한계생산물은 240단위이고 임대료는 시간당 40달러다. 같은 양을 더 적은 비용으로 만들려면 노동과 자본을 어떻게 바꿔야 하는가?\\n(A) 노동 증가; 자본 감소\\n(B) 노동 증가; 자본 증가\\n(C) 노동 감소; 자본 증가\\n(D) 노동 불변; 자본 불변\\n(E) 노동 감소; 자본 감소", "vocab": [["marginal product", "한계생산물"], ["rental rate", "임대료"], ["input", "생산요소"], ["substitute", "대체하다"]], "solution": "1달러로 얻는 생산량을 비교한다. 노동은 90÷10=9단위, 자본은 240÷40=6단위다. 자본에 쓰던 1달러를 줄이면 6단위를 잃는데, 노동으로 6단위를 다시 얻는 데는 6÷9달러, 곧 약 0.67달러만 든다. 노동을 늘리고 자본을 줄이면 같은 양을 더 싸게 만들 수 있다.", "strategy": "1. 요소마다 한계생산물을 가격으로 나눈다.\\n2. 1달러당 생산량이 큰 쪽으로 돈을 옮긴다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'A single-price monopolist faces a linear, downward-sloping demand curve and has positive marginal cost at every level of output. If the firm maximizes profit by producing a positive quantity, which of the following must be true at that quantity?', NULL, 'NONE', '["Demand is unit elastic, and total revenue is at its maximum.", "Demand is price inelastic, and marginal revenue is negative.", "Marginal revenue is zero, and price equals marginal cost.", "Demand is price elastic, and marginal revenue is positive.", "Price equals marginal cost, and marginal revenue exceeds price."]', 'D', 1, '정답 (D) Demand is price elastic, and marginal revenue is positive.
근거: positive marginal cost (한계비용이 0보다 크다), maximizes profit by producing a positive quantity (0보다 큰 수량을 생산해 이윤을 극대화한다)
풀이: 이윤을 극대화하는 기업은 한계수입과 한계비용이 같은 수량을 고른다. 한계비용이 0보다 크므로 이 수량의 한계수입도 0보다 크다. 한계수입이 양수라는 것은 가격을 낮춰 더 팔 때 총수입이 늘어난다는 뜻이고, 이는 수요가 탄력적인 구간이다.
오답 풀이
(A) 총수입이 가장 큰 수량은 한계수입이 0인 곳이다. 그 수량의 마지막 단위는 수입을 늘리지 않으면서 비용은 들게 하므로 이윤이 가장 크지 않다.
(B) 한계수입이 음수면 한 단위를 덜 팔 때 수입은 늘고 비용은 줄어든다. 기업은 그 수량에 머물지 않는다.
(C) 한계수입이 0이면 양수인 한계비용과 같을 수 없다. 가격과 한계비용이 같은 것도 완전경쟁 기업의 조건이다.
(E) 우하향하는 수요에서는 더 팔려면 모든 단위의 가격을 내려야 하므로 한계수입이 가격보다 작다.
[어휘] single-price monopolist 단일 가격 독점 기업, price elastic 가격에 탄력적인, marginal revenue 한계수입, total revenue 총수입', 49, '{"translation": "단일 가격 독점 기업의 수요곡선은 우하향하는 직선이고 한계비용은 어느 생산량에서나 0보다 크다. 0보다 큰 수량을 생산해 이윤을 극대화한다면 그 수량에서 반드시 옳은 것은?\\n(A) 수요가 단위탄력적이고 총수입이 가장 크다.\\n(B) 수요가 비탄력적이고 한계수입이 음수다.\\n(C) 한계수입이 0이고 가격이 한계비용과 같다.\\n(D) 수요가 탄력적이고 한계수입이 양수다.\\n(E) 가격이 한계비용과 같고 한계수입이 가격보다 크다.", "vocab": [["single-price monopolist", "단일 가격 독점 기업"], ["price elastic", "가격에 탄력적인"], ["marginal revenue", "한계수입"], ["total revenue", "총수입"]], "solution": "이윤을 극대화하는 기업은 한계수입과 한계비용이 같은 수량을 고른다. 한계비용이 0보다 크므로 이 수량의 한계수입도 0보다 크다. 한계수입이 양수라는 것은 가격을 낮춰 더 팔 때 총수입이 늘어난다는 뜻이고, 이는 수요가 탄력적인 구간이다.", "strategy": "1. 이윤이 가장 큰 수량의 조건에 한계비용의 부호를 넣는다.\\n2. 한계수입의 부호를 수요의 탄력성과 연결한다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Before a tax, a bulb sells for $14. With an $8 per-bulb tax, buyers pay $19 per bulb and 120 bulbs sell. How much of the total tax do sellers bear?', NULL, 'NONE', '["$3", "$360", "$600", "$960", "$1,320"]', 'B', 1, '정답 (B) $360
근거: $14, $8, $19, 120 (세전 가격, 개당 세금, 세후 구매 가격, 거래량)
풀이: 판매자가 받는 순가격은 19−8=11달러다. 판매자 부담은 과세 전보다 줄어든 14−11=3달러이며 120개가 거래되므로 총부담은 3×120=360달러다.
오답 풀이
(A) 한 개마다 판매자가 덜 받는 금액을 정확히 구했다. 전체 거래에 걸친 부담액은 전구 120개에 대해 합산해야 한다.
(C) 구매자는 전보다 19−14=5달러를 더 낸다. 여기에 120개를 곱해 얻은 600달러는 구매자 몫이다.
(D) 8×120=960달러는 정부가 거두는 세금 전액이다. 구매자가 더 낸 부분까지 판매자 부담에 포함했다.
(E) 11×120=1,320달러는 세금을 내고 판매자의 손에 남는 판매 대금이다. 과세 때문에 줄어든 금액과는 다르다.
[어휘] per-bulb tax 전구 한 개당 세금, bear 부담하다, total tax 총세액', 50, '{"translation": "세금이 없을 때 전구는 14달러에 팔린다. 전구 하나마다 8달러의 세금이 붙자 구매자는 하나에 19달러를 내고 120개가 팔린다. 전체 세금 중 판매자가 부담하는 금액은?\\n(A) $3\\n(B) $360\\n(C) $600\\n(D) $960\\n(E) $1,320", "vocab": [["per-bulb tax", "전구 한 개당 세금"], ["bear", "부담하다"], ["total tax", "총세액"]], "solution": "판매자가 받는 순가격은 19−8=11달러다. 판매자 부담은 과세 전보다 줄어든 14−11=3달러이며 120개가 거래되므로 총부담은 3×120=360달러다.", "strategy": "1. 세금만큼 벌어진 두 가격을 구한다.\\n2. 세전 가격과의 차이에 세후 수량을 곱한다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'A natural monopoly is required to charge a price equal to marginal cost at a quantity where its average total cost is still declining. Which of the following describes the result?', NULL, 'NONE', '["The firm earns zero economic profit because price equals marginal cost.", "The firm produces less than the allocatively efficient quantity.", "The firm earns positive economic profit because of barriers to entry.", "The firm incurs an economic loss and could be kept operating in the long run by a lump-sum subsidy.", "The firm produces the quantity at which marginal revenue equals marginal cost."]', 'D', 1, '정답 (D) The firm incurs an economic loss and could be kept operating in the long run by a lump-sum subsidy.
근거: price equal to marginal cost (가격=한계비용), average total cost is still declining (평균총비용이 아직 하락)
풀이: 평균총비용이 하락하고 있다면 마지막 단위의 비용이 평균보다 작다는 뜻이므로 한계비용이 평균총비용보다 작다. 가격을 한계비용에 맞추면 가격도 평균총비용보다 작아 한 단위마다 손실이 난다. 장기에 계속 운영하려면 손실을 메울 방법이 있어야 하고, 정액 보조금은 한계비용을 바꾸지 않으면서 손실을 메우는 대표적인 방법이다.
오답 풀이
(A) 이윤이 0이 되려면 가격이 평균총비용과 같아야 한다. 여기서는 가격이 한계비용과 같고, 한계비용은 평균총비용보다 작아 손실이 난다.
(B) 가격과 한계비용이 같은 수량이 바로 배분 면에서 효율적인 수량이다. 적게 생산하는 것은 규제가 없을 때의 독점이다.
(C) 진입장벽은 규제가 없을 때 이윤을 지켜 주지만, 여기서는 가격이 평균총비용보다 낮게 묶여 있어 이윤이 생길 수 없다.
(E) 규제가 없는 독점 기업이 고르는 수량이다. 가격이 한계비용과 같아지는 수량은 이보다 많다.
[어휘] natural monopoly 자연독점, economic loss 경제적 손실, lump-sum subsidy 정액 보조금, allocatively efficient 배분 면에서 효율적인', 51, '{"translation": "자연독점 기업이 평균총비용이 아직 하락하는 수량에서 한계비용과 같은 가격을 받아야 한다. 그 결과는?\\n(A) 가격이 한계비용과 같아 경제적 이윤이 0이다.\\n(B) 배분 면에서 효율적인 수량보다 적게 생산한다.\\n(C) 진입장벽 때문에 양의 경제적 이윤을 얻는다.\\n(D) 경제적 손실을 보며, 정액 보조금을 주면 장기에도 계속 운영할 수 있다.\\n(E) 한계수입과 한계비용이 같은 수량을 생산한다.", "vocab": [["natural monopoly", "자연독점"], ["economic loss", "경제적 손실"], ["lump-sum subsidy", "정액 보조금"], ["allocatively efficient", "배분 면에서 효율적인"]], "solution": "평균총비용이 하락하고 있다면 마지막 단위의 비용이 평균보다 작다는 뜻이므로 한계비용이 평균총비용보다 작다. 가격을 한계비용에 맞추면 가격도 평균총비용보다 작아 한 단위마다 손실이 난다. 장기에 계속 운영하려면 손실을 메울 방법이 있어야 하고, 정액 보조금은 한계비용을 바꾸지 않으면서 손실을 메우는 대표적인 방법이다.", "strategy": "1. 평균이 내려가고 있으면 한계는 평균보다 작다는 관계를 쓴다.\\n2. 정해진 가격을 평균총비용과 비교해 이윤의 부호를 정한다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Relative to a single-price monopoly that produces a positive quantity, what happens under perfect price discrimination with no resale, constant positive marginal cost, and downward-sloping demand?', NULL, 'NONE', '["Quantity: no change; Consumer surplus: no change", "Quantity: increases; Consumer surplus: decreases", "Quantity: decreases; Consumer surplus: increases", "Quantity: increases; Consumer surplus: increases", "Quantity: decreases; Consumer surplus: decreases"]', 'B', 1, '정답 (B) Quantity: increases; Consumer surplus: decreases
근거: perfect price discrimination with no resale (재판매가 불가능한 완전가격차별)
풀이: 한 사람에게 싸게 팔아도 먼저 산 사람의 가격을 낮춰 줄 필요가 없다. 그래서 지불 의사가 한계비용에 이를 때까지 거래량이 증가한다. 각 구매자에게 최대 지불 의사만큼 받으므로 소비자잉여는 0으로 감소한다.
오답 풀이
(A) 단일가격을 고수할 때 포기했던 손님에게도 따로 가격을 제시할 수 있다. 판매 범위와 구매자에게 남는 이득이 모두 달라진다.
(C) 가격을 높게 낼 수 있는 사람에게 더 받으면서 낮은 가격에만 사는 손님도 받아들인다. 기존 손님에게 할인 혜택을 나눠 주는 방식이 아니다.
(D) 더 많은 사람이 구매해 사회 전체의 잉여는 증가할 수 있다. 다만 추가로 생긴 이익까지 판매자가 가격에 반영해 가져간다.
(E) 기존 손님에게 더 받는다는 사실만 보면 판매량이 줄 것 같다. 그러나 이 기업은 각 손님에게 다른 값을 불러 추가 판매도 할 수 있다.
[어휘] single-price monopoly 단일가격 독점, price discrimination 가격차별, consumer surplus 소비자잉여', 52, '{"translation": "0보다 큰 수량을 생산하던 단일 가격 독점에서 완전 가격 차별로 전환한다. 재판매가 불가능하고 한계비용은 양의 상수이며 수요는 우하향한다. 변화는?\\n(A) 거래량 불변; 소비자잉여 불변\\n(B) 거래량 증가; 소비자잉여 감소\\n(C) 거래량 감소; 소비자잉여 증가\\n(D) 거래량 증가; 소비자잉여 증가\\n(E) 거래량 감소; 소비자잉여 감소", "vocab": [["single-price monopoly", "단일가격 독점"], ["price discrimination", "가격차별"], ["consumer surplus", "소비자잉여"]], "solution": "한 사람에게 싸게 팔아도 먼저 산 사람의 가격을 낮춰 줄 필요가 없다. 그래서 지불 의사가 한계비용에 이를 때까지 거래량이 증가한다. 각 구매자에게 최대 지불 의사만큼 받으므로 소비자잉여는 0으로 감소한다.", "strategy": "1. 추가 판매가 기존 구매자 가격에 미치는 영향을 본다.\\n2. 거래 후 잉여가 누구에게 가는지 따진다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Average total cost is $23 for 10 units and $22 for 11 units. Find marginal cost of the eleventh unit.', NULL, 'NONE', '["−$1", "$12", "$22", "$23", "$242"]', 'B', 1, '정답 (B) $12
근거: $23 for 10 units and $22 for 11 units (10개와 11개일 때 평균총비용)
풀이: 생산량마다 평균총비용에 수량을 곱해 총비용을 먼저 구한다. 10개일 때 23×10=230달러이고 11개일 때 22×11=242달러다. 열한 번째 제품의 한계비용은 (242−230)÷(11−10)=12달러다.
오답 풀이
(A) 22−23=−1달러는 평균이 하락한 폭이다. 평균이 낮아져도 수량을 곱한 총지출은 230달러에서 242달러로 증가한다.
(C) 22달러는 11개가 총비용을 똑같이 나누어 부담한 값이다. 새 제품 하나에 그만큼 더 썼다고 볼 수 없다.
(D) 23달러는 추가 생산을 결정하기 전의 평균이다. 다음 하나의 비용이 이 값과 같다면 새 평균도 23달러에 머물러야 한다.
(E) 22에 11을 곱하면 열한 개 전체에 들어간 비용이 나온다. 여기에는 열 개를 만드는 데 이미 쓴 230달러도 들어 있다.
[어휘] average total cost 평균총비용, marginal cost 한계비용, eleventh unit 열한 번째 제품', 53, '{"translation": "10개 생산 시 평균총비용은 23달러, 11개는 22달러다. 11번째 단위의 한계비용은?\\n(A) −$1\\n(B) $12\\n(C) $22\\n(D) $23\\n(E) $242", "vocab": [["average total cost", "평균총비용"], ["marginal cost", "한계비용"], ["eleventh unit", "열한 번째 제품"]], "solution": "생산량마다 평균총비용에 수량을 곱해 총비용을 먼저 구한다. 10개일 때 23×10=230달러이고 11개일 때 22×11=242달러다. 열한 번째 제품의 한계비용은 (242−230)÷(11−10)=12달러다.", "strategy": "1. 생산량별 평균값을 총액으로 바꾼다.\\n2. 두 총액의 차이를 추가 수량으로 나눈다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'A monopsonist that must pay all workers the same wage employs five workers at $18 each. To hire a sixth, it must raise the wage to $20. What is the marginal factor cost of the sixth worker?', NULL, 'NONE', '["$2", "$10", "$20", "$30", "$120"]', 'D', 1, '정답 (D) $30
근거: pay all workers the same wage (모든 근로자에게 같은 임금을 지급한다)
풀이: 다섯 명을 고용할 때 임금 총액은 5×18=90달러다. 여섯 번째 사람을 채용하면 기존 다섯 명도 20달러씩 받으므로 새 총액은 6×20=120달러다. 여섯 번째 근로자의 한계요소비용은 120−90=30달러다.
오답 풀이
(A) 20−18=2달러는 기존 직원 한 명당 인상액이다. 인상 대상이 다섯 명인 데다 한 명이 새로 합류한다.
(B) 5×2=10달러는 기존 직원에게 더 주는 임금만 모은 것이다. 새로 고용한 여섯 번째 사람의 급여가 빠져 있다.
(C) 20달러는 새로 온 사람에게 건네는 돈뿐이다. 같은 임금을 보장하려면 기존 다섯 명의 급여도 각각 2달러 올려야 한다.
(E) 120달러는 여섯 명 모두의 임금을 합한 액수다. 추가 고용을 하지 않아도 이미 지급하던 돈까지 포함돼 있다.
[어휘] monopsonist 수요독점자, wage 임금, marginal factor cost 한계요소비용', 54, '{"translation": "모든 근로자에게 같은 임금을 주어야 하는 수요독점 기업이 다섯 명을 각각 18달러에 고용하고 있다. 여섯 번째 근로자를 고용하려면 임금을 20달러로 올려야 한다. 여섯 번째 근로자의 한계요소비용은?\\n(A) $2\\n(B) $10\\n(C) $20\\n(D) $30\\n(E) $120", "vocab": [["monopsonist", "수요독점자"], ["wage", "임금"], ["marginal factor cost", "한계요소비용"]], "solution": "다섯 명을 고용할 때 임금 총액은 5×18=90달러다. 여섯 번째 사람을 채용하면 기존 다섯 명도 20달러씩 받으므로 새 총액은 6×20=120달러다. 여섯 번째 근로자의 한계요소비용은 120−90=30달러다.", "strategy": "1. 모든 근로자에게 같은 임금을 지급하는지 본다.\\n2. 추가 고용 전후 임금 총액을 비교한다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Cocoa is an input in the production of chocolate, and caramel is a substitute for chocolate in consumption. The supply curve for caramel is upward sloping. If a plant disease destroys much of the cocoa crop, how will the prices of chocolate and caramel and the quantity of caramel change?', NULL, 'NONE', '["Price of chocolate: decreases; Price of caramel: decreases; Quantity of caramel: decreases", "Price of chocolate: increases; Price of caramel: increases; Quantity of caramel: increases", "Price of chocolate: increases; Price of caramel: decreases; Quantity of caramel: decreases", "Price of chocolate: increases; Price of caramel: increases; Quantity of caramel: decreases", "Price of chocolate: decreases; Price of caramel: increases; Quantity of caramel: increases"]', 'B', 1, '정답 (B) Price of chocolate: increases; Price of caramel: increases; Quantity of caramel: increases
근거: Cocoa is an input (코코아는 원료), caramel is a substitute (캐러멜은 대체재)
풀이: 코코아가 줄면 원료 값이 올라 초콜릿 공급이 감소하고 초콜릿 가격이 상승한다. 초콜릿이 비싸지면 소비자는 대체재인 캐러멜을 더 찾으므로 캐러멜 수요가 증가한다. 공급곡선이 우상향하므로 캐러멜은 가격이 상승하고 거래량도 증가한다.
오답 풀이
(A) 코코아 수확 감소를 초콜릿 수요 감소로 보았다. 병이 든 것은 원료이므로 줄어드는 쪽은 초콜릿의 공급이다.
(C) 초콜릿이 비싸지면 캐러멜도 덜 산다고 보았다. 이는 두 상품을 함께 쓰는 보완재일 때의 결과다.
(D) 캐러멜 가격이 오르니 거래량이 준다고 보았다. 여기서는 수요가 늘어 가격이 오른 것이므로 공급곡선을 따라 거래량도 늘어난다.
(E) 캐러멜의 변화는 맞지만 그 원인이 되는 초콜릿 가격의 방향이 반대다. 원료가 귀해지면 초콜릿은 비싸진다.
[어휘] input 생산요소, 원료, substitute 대체재, upward sloping 우상향하는, crop 수확물, 작물', 55, '{"translation": "코코아는 초콜릿의 원료이고 캐러멜은 소비에서 초콜릿의 대체재다. 캐러멜의 공급곡선은 우상향한다. 식물 병으로 코코아 수확이 크게 줄면 초콜릿 가격, 캐러멜 가격, 캐러멜 거래량은 어떻게 변하는가?\\n(A) 초콜릿 가격 하락; 캐러멜 가격 하락; 캐러멜 거래량 감소\\n(B) 초콜릿 가격 상승; 캐러멜 가격 상승; 캐러멜 거래량 증가\\n(C) 초콜릿 가격 상승; 캐러멜 가격 하락; 캐러멜 거래량 감소\\n(D) 초콜릿 가격 상승; 캐러멜 가격 상승; 캐러멜 거래량 감소\\n(E) 초콜릿 가격 하락; 캐러멜 가격 상승; 캐러멜 거래량 증가", "vocab": [["input", "생산요소, 원료"], ["substitute", "대체재"], ["upward sloping", "우상향하는"], ["crop", "수확물, 작물"]], "solution": "코코아가 줄면 원료 값이 올라 초콜릿 공급이 감소하고 초콜릿 가격이 상승한다. 초콜릿이 비싸지면 소비자는 대체재인 캐러멜을 더 찾으므로 캐러멜 수요가 증가한다. 공급곡선이 우상향하므로 캐러멜은 가격이 상승하고 거래량도 증가한다.", "strategy": "1. 충격이 먼저 닿는 시장에서 어느 곡선이 움직이는지 정한다.\\n2. 바뀐 가격이 관련 상품의 수요를 어느 쪽으로 옮기는지 이어 간다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Two firms form a cartel and agree to restrict output and charge the monopoly price. Which of the following best explains why the agreement is difficult to sustain?', NULL, 'NONE', '["Each firm can increase its own profit by exceeding its agreed output while the other firm complies.", "The firms’ joint profit is lower under the agreement than when they compete.", "Each firm’s dominant strategy is to comply with the agreement.", "The market demand curve is perfectly elastic at the agreed price.", "The agreement raises industry output above the competitive level."]', 'A', 1, '정답 (A) Each firm can increase its own profit by exceeding its agreed output while the other firm complies.
근거: agree to restrict output (생산량을 줄이기로 약속), charge the monopoly price (독점 가격을 받음)
풀이: 독점 가격은 한 단위를 더 만드는 비용보다 높다. 상대가 약속대로 적게 팔고 있을 때 혼자 더 팔면 높은 가격을 받으며 이윤을 늘릴 수 있다. 두 기업 모두 같은 유혹을 받으므로 약속이 깨지기 쉽다.
오답 풀이
(B) 함께 독점처럼 행동하면 이윤의 합은 경쟁할 때보다 크다. 합이 커지는데도 각자 어길 이유가 있다는 점이 카르텔의 문제다.
(C) 지키는 것이 언제나 더 이익이라면 약속은 저절로 지켜진다. 어려운 까닭을 묻는 질문과 반대되는 말이다.
(D) 시장 수요가 완전탄력적이면 생산량을 줄여도 가격을 올릴 수 없다. 그러면 독점 가격을 받자는 약속 자체가 성립하지 않는다.
(E) 카르텔은 가격을 올리려고 생산량을 경쟁 수준보다 줄인다. 생산량이 많아진다면 가격은 오히려 내려간다.
[어휘] cartel 카르텔, restrict output 생산량을 제한하다, comply 약속을 지키다, sustain 유지하다', 56, '{"translation": "두 기업이 카르텔을 만들어 생산량을 줄이고 독점 가격을 받기로 했다. 이 약속을 지켜 나가기 어려운 이유를 가장 잘 설명한 것은?\\n(A) 상대가 약속을 지키는 동안 각 기업은 약속한 양보다 더 생산해 자기 이윤을 늘릴 수 있다.\\n(B) 경쟁할 때보다 약속을 지킬 때 두 기업의 이윤 합이 작다.\\n(C) 약속을 지키는 것이 두 기업의 우월전략이다.\\n(D) 약속한 가격에서 시장 수요곡선이 완전탄력적이다.\\n(E) 약속 때문에 산업 생산량이 경쟁 수준보다 많아진다.", "vocab": [["cartel", "카르텔"], ["restrict output", "생산량을 제한하다"], ["comply", "약속을 지키다"], ["sustain", "유지하다"]], "solution": "독점 가격은 한 단위를 더 만드는 비용보다 높다. 상대가 약속대로 적게 팔고 있을 때 혼자 더 팔면 높은 가격을 받으며 이윤을 늘릴 수 있다. 두 기업 모두 같은 유혹을 받으므로 약속이 깨지기 쉽다.", "strategy": "1. 두 기업의 이윤 합과 한 기업의 이윤을 나누어 생각한다.\\n2. 상대가 약속을 지킨다고 놓고 한 기업의 선택을 비교한다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'A temporary per-unit subsidy is paid to every competitive seller. Each has strictly rising marginal cost around its optimum. At a fixed market price, what changes for an operating firm?', NULL, 'NONE', '["Output: decreases; Profit: decreases", "Output: increases; Profit: increases", "Output: decreases; Profit: increases", "Output: no change; Profit: no change", "Output: increases; Profit: decreases"]', 'B', 1, '정답 (B) Output: increases; Profit: increases
근거: per-unit subsidy … strictly rising marginal cost … fixed market price (단위당 보조금, 우상향하는 한계비용, 시장 가격 고정)
풀이: 제품을 한 개 더 팔면 시장 가격에 보조금까지 받는다. 한계비용이 이 높아진 수취액과 같아지는 지점은 기존보다 오른쪽이다. 종전 수량만 팔아도 보조금만큼 이윤이 늘고 새 최적 수량에서는 더 유리하므로 생산량과 이윤이 모두 증가한다.
오답 풀이
(A) 생산을 줄일수록 받을 보조금도 줄어든다. 추가 판매 대금이 커지는 정책을 개당 세금처럼 생각하면 두 방향이 뒤집힌다.
(C) 이전 생산량에서 한 개를 더 팔아 얻는 금액은 이제 추가 비용보다 크다. 이윤을 더 얻으려는 기업이 감산할 이유가 없다.
(D) 구매자가 내는 가격만 고정돼 있다. 판매자는 매 단위마다 보조금도 받아 생산 결정을 내릴 때 따지는 수입이 달라진다.
(E) 증산하면 추가 비용도 커지지만 종전 수량만 만들어도 더 벌 수 있다. 기업이 자발적으로 그보다 불리한 수량을 택할 이유가 없다.
[어휘] per-unit subsidy 단위당 보조금, operating firm 조업 중인 기업, market price 시장 가격', 57, '{"translation": "경쟁 기업마다 임시 종량 보조금을 지급한다. 최적점 주위의 한계비용은 우상향하고 시장 가격은 고정이다. 조업 중인 기업의 변화는?\\n(A) 생산량 감소; 이윤 감소\\n(B) 생산량 증가; 이윤 증가\\n(C) 생산량 감소; 이윤 증가\\n(D) 생산량 불변; 이윤 불변\\n(E) 생산량 증가; 이윤 감소", "vocab": [["per-unit subsidy", "단위당 보조금"], ["operating firm", "조업 중인 기업"], ["market price", "시장 가격"]], "solution": "제품을 한 개 더 팔면 시장 가격에 보조금까지 받는다. 한계비용이 이 높아진 수취액과 같아지는 지점은 기존보다 오른쪽이다. 종전 수량만 팔아도 보조금만큼 이윤이 늘고 새 최적 수량에서는 더 유리하므로 생산량과 이윤이 모두 증가한다.", "strategy": "1. 개당 수취액을 보조금 포함 금액으로 바꾼다.\\n2. 기존 선택을 유지했을 때와 비교한다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'Bus travel is an inferior good, and the cross-price elasticity of demand for bus travel with respect to the price of downtown parking is positive. How will an increase in consumers’ incomes and a decrease in the price of parking each affect the demand for bus travel?', NULL, 'NONE', '["Higher incomes: demand increases; Cheaper parking: demand increases", "Higher incomes: demand increases; Cheaper parking: demand decreases", "Higher incomes: demand decreases; Cheaper parking: demand increases", "Higher incomes: demand does not change; Cheaper parking: demand decreases", "Higher incomes: demand decreases; Cheaper parking: demand decreases"]', 'E', 1, '정답 (E) Higher incomes: demand decreases; Cheaper parking: demand decreases
근거: inferior good (열등재), cross-price elasticity … is positive (교차가격탄력성이 양수)
풀이: 열등재는 소득이 늘면 수요가 감소한다. 교차가격탄력성이 양수면 두 상품은 대체재여서 한쪽 가격과 다른 쪽 수요가 같은 방향으로 움직인다. 주차 요금이 내리면 차를 가져가는 사람이 늘어 버스 이용 수요가 감소한다. 두 변화 모두 버스 수요를 줄인다.
오답 풀이
(A) 버스를 정상재로, 주차를 버스와 함께 쓰는 보완재로 보았다. 열등재라는 말과 양수라는 부호가 둘 다 반대쪽을 가리킨다.
(B) 주차 요금의 영향은 맞지만 소득이 늘면 무엇이든 더 산다고 보았다. 열등재는 형편이 나아지면 덜 찾는 상품이다.
(C) 소득의 영향은 맞다. 그러나 탄력성이 양수이므로 주차 요금이 내리면 버스 수요도 같은 방향으로 내려간다.
(D) 열등재를 소득과 상관없는 상품으로 보았다. 소득탄력성이 0인 상품이 아니라 0보다 작은 상품이 열등재다.
[어휘] inferior good 열등재, cross-price elasticity of demand 수요의 교차가격탄력성, income 소득, affect 영향을 주다', 58, '{"translation": "버스 이용은 열등재이고, 시내 주차 요금에 대한 버스 이용 수요의 교차가격탄력성은 양수다. 소비자의 소득 증가와 주차 요금 하락은 버스 이용 수요에 각각 어떤 영향을 주는가?\\n(A) 소득 증가: 수요 증가; 주차 요금 하락: 수요 증가\\n(B) 소득 증가: 수요 증가; 주차 요금 하락: 수요 감소\\n(C) 소득 증가: 수요 감소; 주차 요금 하락: 수요 증가\\n(D) 소득 증가: 수요 불변; 주차 요금 하락: 수요 감소\\n(E) 소득 증가: 수요 감소; 주차 요금 하락: 수요 감소", "vocab": [["inferior good", "열등재"], ["cross-price elasticity of demand", "수요의 교차가격탄력성"], ["income", "소득"], ["affect", "영향을 주다"]], "solution": "열등재는 소득이 늘면 수요가 감소한다. 교차가격탄력성이 양수면 두 상품은 대체재여서 한쪽 가격과 다른 쪽 수요가 같은 방향으로 움직인다. 주차 요금이 내리면 차를 가져가는 사람이 늘어 버스 이용 수요가 감소한다. 두 변화 모두 버스 수요를 줄인다.", "strategy": "1. 소득에 대한 반응과 다른 상품 가격에 대한 반응을 따로 정한다.\\n2. 탄력성의 부호는 두 변화가 같은 방향인지 반대 방향인지 알려 준다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'A visitor’s total utility is zero with no tea. The visitor’s total utility from consuming one, two, three, four, and five cups of tea is 14, 30, 44, 52, and 52 utils, respectively. Which of the following is true?', NULL, 'NONE', '["Diminishing marginal utility begins with the second cup.", "Diminishing marginal utility begins with the third cup.", "Total utility begins to fall with the third cup.", "The marginal utility of the fifth cup is negative.", "Marginal utility is greatest for the fourth cup."]', 'B', 1, '정답 (B) Diminishing marginal utility begins with the third cup.
근거: 14, 30, 44, 52, and 52 utils (총효용 14, 30, 44, 52, 52)
풀이: 한계효용은 한 잔을 더 마실 때 늘어나는 총효용이다. 차례대로 14, 30−14=16, 44−30=14, 52−44=8, 52−52=0이다. 둘째 잔까지는 14에서 16으로 커지고 셋째 잔에서 처음으로 14로 작아지므로, 한계효용은 셋째 잔부터 체감한다.
오답 풀이
(A) 둘째 잔의 한계효용은 16으로 첫 잔의 14보다 크다. 더 마시면 무조건 처음부터 만족이 줄어든다고 여긴 것이다.
(C) 총효용은 30에서 44로 늘어났다. 줄어들기 시작한 것은 한 잔이 더해 주는 만족이지 만족의 합계가 아니다.
(D) 다섯째 잔에서 총효용은 52로 그대로이므로 한계효용은 0이다. 음수가 되려면 총효용이 52보다 작아져야 한다.
(E) 총효용이 넷째 잔에서 가장 큰 값에 이른 것을 한계효용으로 읽었다. 넷째 잔이 더한 만족은 8로 둘째 잔의 16보다 작다.
[어휘] total utility 총효용, marginal utility 한계효용, diminishing 체감하는, 점점 줄어드는, respectively 차례대로, 각각', 59, '{"translation": "차를 마시지 않을 때 한 방문객의 총효용은 0이다. 이 방문객이 차를 한 잔, 두 잔, 세 잔, 네 잔, 다섯 잔 마실 때의 총효용은 차례대로 14, 30, 44, 52, 52다. 옳은 것은?\\n(A) 한계효용은 둘째 잔부터 체감한다.\\n(B) 한계효용은 셋째 잔부터 체감한다.\\n(C) 총효용은 셋째 잔부터 감소한다.\\n(D) 다섯째 잔의 한계효용은 음수다.\\n(E) 한계효용은 넷째 잔에서 가장 크다.", "vocab": [["total utility", "총효용"], ["marginal utility", "한계효용"], ["diminishing", "체감하는, 점점 줄어드는"], ["respectively", "차례대로, 각각"]], "solution": "한계효용은 한 잔을 더 마실 때 늘어나는 총효용이다. 차례대로 14, 30−14=16, 44−30=14, 52−44=8, 52−52=0이다. 둘째 잔까지는 14에서 16으로 커지고 셋째 잔에서 처음으로 14로 작아지므로, 한계효용은 셋째 잔부터 체감한다.", "strategy": "1. 이웃한 총효용을 빼서 한계효용을 차례대로 적는다.\\n2. 그 값이 처음으로 앞보다 작아지는 곳을 찾는다."}'),
(@ap, 'MC', 'AP_MICRO_MC', 'In a competitive market, the government already charges producers a fee per unit of output exactly equal to the constant marginal external cost. Demand slopes downward, supply slopes upward, and output remains positive. What happens if the fee is raised further?', NULL, 'NONE', '["Quantity: no change; Total surplus: no change", "Quantity: decreases; Total surplus: increases", "Quantity: decreases; Total surplus: decreases", "Quantity: increases; Total surplus: increases", "Quantity: increases; Total surplus: decreases"]', 'C', 1, '정답 (C) Quantity: decreases; Total surplus: decreases
근거: exactly equal to the constant marginal external cost (이미 일정한 한계외부비용과 정확히 같다)
풀이: 기존 부과금이 외부 피해를 정확히 반영하므로 현재 거래량에서 사회적 한계비용과 한계편익이 같다. 부과금을 더 올리면 편익이 사회적 비용보다 큰 거래까지 사라진다. 따라서 거래량이 감소하고 부과금 수입을 포함한 총잉여도 감소한다.
오답 풀이
(A) 이미 피해만큼 부과하고 있어도 추가 인상은 판매 조건을 바꾼다. 공급은 우상향하고 수요는 우하향하므로 거래량이 반응한다.
(B) 외부 피해를 충분히 반영하지 못한 상태라면 감산이 유익할 수 있다. 출발점에서 이미 피해 전액을 반영해 추가 감산은 손실을 낳는다.
(D) 부과금 수입이 생긴다고 거래 자체가 더 유리해지지는 않는다. 판매자가 한 단위마다 더 내면 기존 가격에서 공급할 유인이 약해진다.
(E) 총잉여가 줄어드는 원인을 과잉 생산에서 찾았다. 추가 부과금은 공급자의 순수취액을 낮춰 오히려 필요한 거래 일부를 막는다.
[어휘] fee 부과금, marginal external cost 한계외부비용, total surplus 총잉여', 60, '{"translation": "경쟁 시장에서 정부가 생산자에게 일정한 한계외부비용과 똑같은 금액을 산출량 한 단위마다 이미 부과하고 있다. 수요는 우하향, 공급은 우상향하며 생산은 계속된다. 부과금을 더 올리면?\\n(A) 거래량 불변; 사회적 총잉여 불변\\n(B) 거래량 감소; 사회적 총잉여 증가\\n(C) 거래량 감소; 사회적 총잉여 감소\\n(D) 거래량 증가; 사회적 총잉여 증가\\n(E) 거래량 증가; 사회적 총잉여 감소", "vocab": [["fee", "부과금"], ["marginal external cost", "한계외부비용"], ["total surplus", "총잉여"]], "solution": "기존 부과금이 외부 피해를 정확히 반영하므로 현재 거래량에서 사회적 한계비용과 한계편익이 같다. 부과금을 더 올리면 편익이 사회적 비용보다 큰 거래까지 사라진다. 따라서 거래량이 감소하고 부과금 수입을 포함한 총잉여도 감소한다.", "strategy": "1. 처음 부과한 금액과 외부피해를 비교한다.\\n2. 추가로 포기하는 거래의 순편익을 따진다."}'),
(@ap, 'ESSAY', 'AP_MICRO_FRQ', '(a) Draw a correctly labeled graph for Elmport Ferry and show each of the following.
(i) The demand, marginal revenue, marginal cost, and average total cost curves, labeled D, MR, MC, and ATC
(ii) The profit-maximizing quantity and fare, labeled Qm and Pm
(iii) The area of economic profit, shaded completely
(iv) The area of deadweight loss, labeled W

(b) Assume that Qm is 30 trips per day, Pm is $60 per trip, marginal cost is $30 per trip, and fixed cost is $500 per day. Calculate the firm’s daily economic profit. Show your work.

(c) Assume the town imposes a lump-sum tax of $100 per day on the firm, and the firm continues to operate. Will the profit-maximizing quantity increase, decrease, or stay the same? Explain.

(d) Assume instead that the town imposes a tax of $6 per trip on the firm. Will the profit-maximizing fare increase, decrease, or stay the same? Explain.

(e) Assume instead that there are no taxes and the town requires the firm to provide the larger quantity at which the demand curve intersects the average total cost curve and to charge the fare on the demand curve at that quantity.
(i) What is the firm’s economic profit?
(ii) Is this quantity allocatively efficient? Explain.', 'Elmport Ferry is a single-price monopoly that earns positive economic profit. It has a positive fixed cost and a constant marginal cost.', 'NONE', NULL, NULL, 0, '가로축에 하루 운항 횟수, 세로축에 운임과 비용(달러)을 적는다. 수요를 직선으로 그리면 한계수입은 같은 세로 절편에서 출발해 두 배 가파르게 내려간다. 한계비용이 일정하므로 MC는 수평선이다. 고정비용이 있으므로 평균총비용은 운항이 늘수록 내려가면서 MC에 가까워지지만 만나지는 않는다. 흔히 그리는 U자 모양의 ATC가 MC를 뚫고 지나가면 이 문제의 조건에 맞지 않는다. 수량은 MR과 MC가 만나는 자리에서 정하고, 운임은 그 수량에서 수요곡선까지 올라가 읽는다. MR 높이를 운임으로 적으면 점수를 잃는다. 이윤은 Pm과 평균총비용 사이의 직사각형이다. MC까지 칠하면 고정비용을 빼지 않은 것이 된다. 사중손실 W는 Qm부터 수요와 MC가 만나는 수량까지의 삼각형이다. (c)와 (d)의 두 세금은 각각 처음 상태와 비교한다. 정액세는 한 번 더 운항하는 비용을 바꾸지 않고, 1회당 세금은 MC를 그만큼 올린다. (c), (d), (e)(ii)는 방향이나 예·아니요와 이유를 함께 써야 1점이다. (e)에서는 이윤이 0인지와 배분이 효율적인지를 다른 기준으로 따로 확인한다.

채점 기준
(a)(i) [1점] Labels both axes and draws a downward-sloping D with MR below it. For a linear graph, MR starts at the same vertical intercept as D and falls more steeply. Do not accept parallel lines. — 두 축의 이름을 쓰고, D와 같은 절편에서 출발해 더 가파르게 내려가는 MR을 그린다.
(a)(i) [1점] Draws a horizontal MC and a downward-sloping ATC that lies above MC at every quantity. Do not accept an ATC that crosses MC. — MC는 수평으로, ATC는 MC 위에서 내려가며 MC와 만나지 않게 그린다.
(a)(ii) [1점] Shows Qm at the quantity where MR = MC and Pm on the demand curve at that quantity. Do not accept a fare read from the MR curve. — MR과 MC의 교점 아래에 Qm을, 그 수량의 수요곡선 높이에 Pm을 표시한다.
(a)(iii) [1점] Shades the rectangle between Pm and ATC from zero to Qm, consistent with part (a)(ii). Accept clear hatching. Do not accept a rectangle that extends down to MC. — 0부터 Qm까지 Pm과 ATC 사이의 직사각형을 칠한다. MC까지 칠하면 점수가 없다.
(a)(iv) [1점] Labels W as the area between the demand curve and MC from Qm to the quantity where demand intersects MC. Do not accept consumer surplus above the fare. — Qm부터 수요와 MC가 만나는 수량까지, 수요곡선과 MC 사이를 W로 표시한다.
(b) [1점] Calculates an economic profit of $400 and shows the work, such as $60(30) − $30(30) − $500 = $400. Accept quantity times profit per trip with an unrounded ATC. Do not accept $900, which omits fixed cost. — 60×30에서 30×30과 500을 빼는 식과 답 400달러를 함께 쓴다.
(c) [1점] States that the quantity will stay the same AND explains that the lump-sum tax does not change marginal cost, so the quantity where MR = MC is unchanged. Do not accept a statement that only marginal revenue is unchanged. Do not accept a statement about profit alone. — 그대로라고 답하고, 정액세가 한계비용을 바꾸지 않아 MR=MC인 수량이 그대로라는 이유를 쓴다.
(d) [1점] States that the fare will increase AND explains that the tax raises marginal cost, which lowers the profit-maximizing quantity and raises the fare on the demand curve. Do not accept a claim that the fare rises by the full $6. — 상승한다고 답하고, 한계비용이 올라 수량이 줄고 수요곡선 위의 운임이 오른다는 이유를 쓴다.
(e)(i) [1점] States that economic profit is zero. Accept “normal profit.” Do not accept zero accounting profit or zero revenue. — 경제적 이윤이 0이라고 쓴다. 운임이 평균총비용과 같기 때문이다.
(e)(ii) [1점] States that the quantity is not allocatively efficient AND explains that the fare (or marginal benefit) is greater than marginal cost at that quantity. Do not accept an answer based on zero profit. — 효율적이지 않다고 답하고, 그 수량에서 운임이 한계비용보다 크다는 이유를 쓴다.

만점 답안
(a)(i)–(iv) See graph.
(b) Total revenue is 30 × $60 = $1,800. Total cost is 30 × $30 + $500 = $1,400. Economic profit is $1,800 − $1,400 = $400.
(c) Stay the same. The lump-sum tax raises fixed cost only. Marginal cost and marginal revenue do not change, so MR = MC at the same quantity.
(d) Increase. The per-trip tax raises marginal cost, so MR = MC at a smaller quantity, and the firm charges a higher fare on the demand curve.
(e)(i) Zero.
(ii) No. At this quantity the fare is greater than marginal cost, so additional trips would add more benefit than cost.

[[img:/testprep/img/ap_micro01_frq1_key1.svg]]

답안 해설
(a)(i) 첫째 점은 두 축의 이름과, 같은 절편에서 출발해 MR이 더 가파른 D·MR로 얻는다.
(a)(i) 둘째 점은 수평인 MC와, 그 위에서 내려오며 MC에 닿지 않는 ATC로 얻는다.
(a)(ii) MR과 MC의 교점에서 내린 Qm과, 같은 수량의 수요곡선 높이에서 읽은 Pm으로 얻는다.
(a)(iii) 0부터 Qm까지 Pm과 ATC 사이를 칠한 직사각형으로 얻는다.
(a)(iv) Qm부터 Qe까지 D와 MC 사이에 적은 W로 얻는다.
(b) 총수입 1,800달러와 총비용 1,400달러를 구한 식, 그리고 답 400달러가 함께 있어 얻는다.
(c) “Stay the same”과, 고정비용만 늘고 한계비용은 그대로라는 이유가 함께 있어 얻는다.
(d) “Increase”와, 한계비용이 올라 수량이 줄고 운임이 오른다는 이유가 함께 있어 얻는다.
(e)(i) “Zero”로 얻는다.
(e)(ii) “No”와, 운임이 한계비용보다 크다는 비교가 함께 있어 얻는다.

해석
엘름포트 여객선은 양의 경제적 이윤을 얻는 단일 가격 독점 기업이다. 고정비용은 0보다 크고 한계비용은 일정하다.
(a) 엘름포트 여객선의 그래프를 정확한 이름표와 함께 그리고 다음을 표시하라.
(i) 수요, 한계수입, 한계비용, 평균총비용 곡선(D, MR, MC, ATC)
(ii) 이윤을 극대화하는 수량과 운임(Qm, Pm)
(iii) 경제적 이윤의 영역(모두 칠할 것)
(iv) 사중손실의 영역(W)
(b) Qm은 하루 30회, Pm은 1회 60달러, 한계비용은 1회 30달러, 고정비용은 하루 500달러라고 하자. 하루 경제적 이윤을 계산하라. 계산 과정을 보여라.
(c) 시가 이 기업에 하루 100달러의 정액세를 부과하고 기업은 계속 운영한다고 하자. 이윤을 극대화하는 수량은 증가하는가, 감소하는가, 그대로인가? 설명하라.
(d) 정액세 대신 이 기업에 1회당 6달러의 세금을 부과한다고 하자. 이윤을 극대화하는 운임은 상승하는가, 하락하는가, 그대로인가? 설명하라.
(e) 세금은 없고, 시가 수요곡선과 평균총비용 곡선이 만나는 두 수량 중 큰 쪽을 공급하고 그 수량의 수요곡선 위 운임을 받게 한다고 하자.
(i) 기업의 경제적 이윤은 얼마인가?
(ii) 이 수량은 배분 면에서 효율적인가? 설명하라.', 61, NULL),
(@ap, 'ESSAY', 'AP_MICRO_FRQ', '(a) With which worker do diminishing marginal returns begin? Explain using numbers from the table.

(b) Calculate the marginal revenue product of the third worker. Show your work.

(c) Identify the profit-maximizing number of workers.

(d) Assume the price of a lantern rises to $7 and the wage remains $48.
(i) Calculate the new marginal revenue product of the fourth worker. Show your work.
(ii) Will the profit-maximizing number of workers increase, decrease, or stay the same? Explain.', 'A lantern maker sells its output in a perfectly competitive market at $5 per lantern. It hires workers in a perfectly competitive labor market at a wage of $48 per worker per shift. Labor is the only variable input. The table shows the total number of lanterns produced per shift.
|Number of workers|0|1|2|3|4|5|
|Total lanterns per shift|0|16|29|40|48|53|', 'NONE', NULL, NULL, 0, '표의 아래 줄은 한 사람이 만든 양이 아니라 그 인원이 함께 만든 총생산량이다. 그래서 먼저 이웃한 두 값을 빼서 한계생산물 16, 13, 11, 8, 5를 표 옆에 적어 둔다. (a)는 총생산량이 줄기 시작하는 곳이 아니라 한계생산물이 처음 작아지는 곳을 묻는다. 총생산량은 다섯 번째까지 계속 늘어나므로 두 가지를 섞으면 점수를 잃는다. 답에는 몇 번째 근로자인지와 비교한 두 숫자를 모두 쓴다. (b)의 한계수입생산은 그 근로자가 더 만든 등불 수에 가격을 곱한 달러 금액이다. 세 명의 총생산량 40에 가격을 곱하지 않도록 한다. (c)는 한계수입생산이 임금 이상인 마지막 근로자까지 고용한다는 기준으로 정한다. 세 번째는 임금보다 크고 네 번째는 작은지 차례로 확인한다. (d)에서 가격이 올라도 근로자가 만드는 등불 수는 그대로이고 한계수입생산만 달라진다. (ii)는 증가·감소·불변 중 하나와, 네 번째 근로자의 새 한계수입생산을 임금과 비교한 이유를 함께 써야 1점이다. 가격이 올랐다는 말만으로는 이유가 되지 않는다.

채점 기준
(a) [1점] States that diminishing marginal returns begin with the second worker AND explains that marginal product falls from 16 to 13 lanterns. Do not accept “total output falls.” — 두 번째 근로자라고 답하고, 한계생산물이 16에서 13으로 줄었다는 숫자를 쓴다.
(b) [1점] Calculates the marginal revenue product of the third worker as $55 and shows the work, such as (40 − 29) × $5. Do not accept $200, which uses total output. — 추가 생산량 11개에 5달러를 곱한 식과 답 55달러를 쓴다.
(c) [1점] States that the profit-maximizing number of workers is three. Accept “3.” Do not accept four. — 세 명이라고 쓴다. 세 번째의 55달러는 임금보다 크고 네 번째의 40달러는 작다.
(d)(i) [1점] Calculates the new marginal revenue product of the fourth worker as $56 and shows the work, such as (48 − 40) × $7. Do not accept $40, which uses the old price. — 추가 생산량 8개에 새 가격 7달러를 곱한 식과 답 56달러를 쓴다.
(d)(ii) [1점] States that the number of workers will increase AND explains that the fourth worker’s marginal revenue product of $56 (or a value consistent with part (d)(i)) is greater than the $48 wage. A comparison with the fifth worker is not required. Do not accept a price increase alone. — 증가한다고 답하고, 네 번째 근로자의 56달러가 임금 48달러보다 크다는 이유를 쓴다. 다섯 번째까지 비교하지 않아도 된다.

만점 답안
(a) The second worker. The marginal product falls from 16 lanterns for the first worker to 29 − 16 = 13 for the second.
(b) (40 − 29) × $5 = 11 × $5 = $55.
(c) Three workers.
(d)(i) (48 − 40) × $7 = 8 × $7 = $56.
(ii) Increase. The fourth worker now adds $56 of revenue, which is more than the $48 wage, so the firm will hire the fourth worker.

답안 해설
(a) “The second worker”와, 16에서 13으로 줄었다는 두 숫자가 함께 있어 얻는다.
(b) 추가 생산량 11개에 5달러를 곱해 55달러를 구한 식으로 얻는다.
(c) “Three workers”로 얻는다.
(d)(i) 추가 생산량 8개에 7달러를 곱해 56달러를 구한 식으로 얻는다.
(d)(ii) “Increase”와, 56달러가 임금 48달러보다 크다는 비교가 함께 있어 얻는다.

해석
등불 업체가 완전경쟁시장에서 등불을 하나에 5달러에 판다. 근로자는 완전경쟁 노동 시장에서 한 교대에 한 사람당 48달러의 임금으로 고용한다. 노동이 유일한 가변 투입 요소다. 표는 한 교대에 만드는 등불의 총수를 나타낸다.
|근로자 수|0|1|2|3|4|5|
|교대당 총생산량|0|16|29|40|48|53|
(a) 한계생산물은 몇 번째 근로자부터 체감하는가? 표의 숫자를 써서 설명하라.
(b) 세 번째 근로자의 한계수입생산을 계산하라. 계산 과정을 보여라.
(c) 이윤을 극대화하는 근로자 수를 밝혀라.
(d) 등불 가격이 7달러로 오르고 임금은 48달러 그대로라고 하자.
(i) 네 번째 근로자의 새 한계수입생산을 계산하라. 계산 과정을 보여라.
(ii) 이윤을 극대화하는 근로자 수는 증가하는가, 감소하는가, 그대로인가? 설명하라.', 62, NULL),
(@ap, 'ESSAY', 'AP_MICRO_FRQ', '(a) Draw a correctly labeled graph of the market for roof gardens and show each of the following.
(i) The marginal private benefit, marginal social benefit, and marginal social cost curves, labeled MPB, MSB, and MSC
(ii) The market equilibrium quantity, labeled Qm, and the socially optimal quantity, labeled Qs

(b) Explain why the market produces too few gardens.

(c) Assume the government gives buyers a per-garden subsidy.
(i) What per-garden subsidy achieves the socially optimal quantity?
(ii) Explain how this subsidy leads buyers to choose the socially optimal quantity.', 'Roof gardens are sold in a perfectly competitive market. Each garden provides a constant external benefit of $12 to neighbors. There are no external costs. The marginal private benefit curve slopes downward, and the marginal cost curve slopes upward.', 'NONE', NULL, NULL, 0, '가로축에 정원 수, 세로축에 정원 하나당 편익과 비용(달러)을 적는다. 외부효과가 편익 쪽에 있으므로 비용 곡선은 하나이고 편익 곡선이 둘이다. MSB는 MPB보다 어느 수량에서나 12달러 위에 있으므로 두 선은 평행하다. 이 간격은 같은 수량에서 세로로 잰 거리다. MSB를 MPB 아래에 그리면 외부비용의 그래프가 되어 점수를 잃는다. 구매자는 자기 편익만 보므로 시장 수량 Qm은 MPB와 MSC가 만나는 곳, 사회적 최적 수량 Qs는 MSB와 MSC가 만나는 곳에서 가로축으로 내린다. (b)는 「적게 생산된다」는 말을 되풀이하면 점수가 없다. 구매자가 이웃의 편익을 빼고 결정한다는 점과, 그 결과 두 교점이 어떻게 달라지는지를 이어서 쓴다. (c)(i)의 보조금은 정원 값 전체가 아니라 이웃이 얻는 편익만큼이다. (ii)에서는 보조금을 받으면 구매자가 정원 하나에 더 내려고 하는 금액이 얼마나 커지고, 그래서 어느 편익 곡선과 같아지는지를 적는다. 구매자의 취향이 바뀐다고 쓰면 안 된다.

채점 기준
(a)(i) [1점] Labels both axes and draws a downward-sloping MPB, a parallel MSB above it, and an upward-sloping MSC. Accept a supply curve labeled S = MSC. Do not accept MSB below MPB. — 두 축의 이름, 우하향하는 MPB와 그 위의 평행한 MSB, 우상향하는 MSC를 그린다.
(a)(ii) [1점] Shows Qm where MPB = MSC and Qs to the right of Qm where MSB = MSC. Do not accept reversed quantities. — MPB와 MSC의 교점 아래에 Qm을, 그 오른쪽 MSB와 MSC의 교점 아래에 Qs를 표시한다.
(b) [1점] Explains that buyers ignore the external benefit, so the market quantity (MPB = MSC) is less than the efficient quantity (MSB = MSC). Also accept that MSB exceeds MSC at Qm. Do not accept a mere assertion of underproduction. — 구매자가 외부편익을 고려하지 않아 MPB가 MSB보다 낮고 수량이 적어진다는 이유를 쓴다. Qm에서 MSB가 MSC보다 크다는 설명도 받는다.
(c)(i) [1점] States that the subsidy is $12 per garden. Accept “12 per unit.” Do not accept a tax or a single total payment. — 정원 하나에 12달러라고 쓴다.
(c)(ii) [1점] Explains that the subsidy raises buyers’ willingness to pay (demand) by $12, up to MSB, so buyers choose the quantity where MSB = MSC. Also accept that the subsidy lowers the net price buyers pay by $12, or that it makes buyers take the external benefit into account. Do not accept a change in preferences. — 보조금만큼 구매자의 지불 의사가 높아져 수요가 MSB와 같아진다는 이유를 쓴다. 구매자가 실제로 내는 값이 12달러 낮아진다는 설명도 받는다.

만점 답안
(a)(i)–(ii) See graph.
(b) Buyers ignore the benefit to neighbors, so MPB is below MSB. The market produces where MPB = MSC, which is less than the quantity where MSB = MSC.
(c)(i) $12 per garden.
(ii) The subsidy raises the price buyers are willing to pay by $12 at every quantity, so demand shifts up to MSB and buyers choose Qs.

[[img:/testprep/img/ap_micro01_frq3_key1.svg]]

답안 해설
(a)(i) 두 축의 이름, 우하향하는 MPB와 그 위의 평행한 MSB, 우상향하는 MSC로 얻는다.
(a)(ii) MPB와 MSC의 교점에서 내린 Qm, 그 오른쪽 MSB와 MSC의 교점에서 내린 Qs로 얻는다.
(b) 구매자가 이웃의 편익을 빼고 결정한다는 문장과, 두 수량을 비교한 문장으로 얻는다.
(c)(i) “$12 per garden”으로 얻는다.
(c)(ii) 지불 의사가 12달러 높아져 수요가 MSB와 같아진다는 문장으로 얻는다.

해석
옥상 정원은 완전경쟁시장에서 거래된다. 정원 하나는 이웃에게 12달러의 일정한 외부편익을 준다. 외부비용은 없다. 사적 한계편익 곡선은 우하향하고 한계비용 곡선은 우상향한다.
(a) 옥상 정원 시장의 그래프를 정확한 이름표와 함께 그리고 다음을 표시하라.
(i) 사적 한계편익, 사회적 한계편익, 사회적 한계비용 곡선(MPB, MSB, MSC)
(ii) 시장 균형 수량(Qm)과 사회적 최적 수량(Qs)
(b) 시장이 정원을 너무 적게 생산하는 이유를 설명하라.
(c) 정부가 구매자에게 정원 하나마다 보조금을 준다고 하자.
(i) 사회적 최적 수량을 달성하는 정원당 보조금은 얼마인가?
(ii) 이 보조금이 어떻게 구매자로 하여금 사회적 최적 수량을 고르게 하는지 설명하라.', 63, NULL);
