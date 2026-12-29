-- AP 화학 실전 1회(객관식 60 + 서술형 7). 문항은 모두 새로 썼다. 만든 곳: ops/testprep-ap
INSERT INTO tp_exams (exam_code, kind, title, subtitle, description, difficulty, time_limit_sec, status, created_by)
VALUES ('TP-AP-CHEM-01', 'AP', 'AP Chemistry Practice 1', '60 multiple choice · 7 free response · 3 h 15 min', '2027년 AP 화학 시험처럼 객관식 60문항(90분)과 서술형 7문항(105분)을 봅니다. 과학용이나 그래프 계산기를 처음부터 끝까지 쓸 수 있습니다. 서술형 풀이는 종이에 써서 사진으로 냅니다. 제출하면 서술형을 항목별로 채점합니다.', NULL, 11700, 'PUBLISHED', NULL);
SET @ap = (SELECT exam_id FROM tp_exams WHERE exam_code = 'TP-AP-CHEM-01');

INSERT INTO tp_questions (exam_id, section, task_type, prompt, body_text, audio_mode, choices_json, answer_key, auto_score, explanation, order_no, ko_help_json) VALUES
(@ap, 'MC', 'AP_CHEM_MC', 'Based on the mass spectrum, which of the following is closest to the average atomic mass of gallium?', 'The mass spectrum of a pure sample of gallium is shown. The sample contains only the two naturally occurring isotopes of the element.

[[img:/testprep/img/ap_chem01_1.svg]]', 'NONE', '["69.8 amu", "70.0 amu", "70.2 amu", "71.0 amu"]', 'A', 1, '정답 (A) 69.8 amu
근거: mass spectrum
풀이: 질량 스펙트럼(mass spectrum)에서 봉우리의 가로 위치는 동위 원소의 질량이고, 높이는 그 동위 원소의 존재비다. 그래프에서 질량이 69 amu인 원자가 60%, 71 amu인 원자가 40%다. 평균 원자 질량은 각 질량에 존재비를 곱해 더한 값이므로 \\(69\\times 0.60+71\\times 0.40=41.4+28.4=69.8\\) amu이다. 69 amu인 원자가 더 많으므로 평균이 70보다 작아야 한다는 점과도 맞는다.
오답 풀이
(B) 두 봉우리의 높이가 다른데도 \\((69+71)/2=70.0\\)처럼 단순 평균을 구한 값이다.
(C) 존재비를 서로 바꾸어 \\(69\\times 0.40+71\\times 0.60=70.2\\)로 셈한 값이다.
(D) 더 무거운 동위 원소의 질량만 읽은 값이다. 평균 원자 질량은 두 동위 원소의 존재비를 모두 써서 구한다.
[어휘] mass spectrum 질량 스펙트럼, isotopes 동위 원소', 1, '{"translation": "순수한 갈륨 시료의 질량 스펙트럼이다. 시료에는 자연에 있는 두 동위 원소만 들어 있다. 가로축은 질량(amu), 세로축은 상대 존재비(%)다.\\n질량 스펙트럼을 바탕으로 할 때 갈륨의 평균 원자 질량에 가장 가까운 값은?\\n(A) 69.8 amu\\n(B) 70.0 amu\\n(C) 70.2 amu\\n(D) 71.0 amu", "vocab": [["mass spectrum", "질량 스펙트럼"], ["isotopes", "동위 원소"]], "solution": "질량 스펙트럼(mass spectrum)에서 봉우리의 가로 위치는 동위 원소의 질량이고, 높이는 그 동위 원소의 존재비다. 그래프에서 질량이 69 amu인 원자가 60%, 71 amu인 원자가 40%다. 평균 원자 질량은 각 질량에 존재비를 곱해 더한 값이므로 \\\\(69\\\\times 0.60+71\\\\times 0.40=41.4+28.4=69.8\\\\) amu이다. 69 amu인 원자가 더 많으므로 평균이 70보다 작아야 한다는 점과도 맞는다.", "strategy": "1. 봉우리마다 질량과 존재비를 짝지어 적는다.\\n2. 구한 평균이 더 흔한 동위 원소 쪽에 가까운지 본다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'Ethanol and dimethyl ether have the same molecular formula, \\(\\mathrm{C_2H_6O}\\), but the normal boiling point of pure ethanol is much higher than that of dimethyl ether. Which of the following best explains the difference?', NULL, 'NONE', '["Boiling ethanol requires breaking covalent bonds within its molecules.", "Only ethanol molecules are attracted to one another by London dispersion forces.", "Dimethyl ether molecules do not contain any polar covalent bonds.", "Ethanol molecules can form hydrogen bonds with one another."]', 'D', 1, '정답 (D) Ethanol molecules can form hydrogen bonds with one another.
근거: pure ethanol
풀이: 끓는점은 분자 사이의 힘이 클수록 높다. 에탄올(\\(\\mathrm{CH_3CH_2OH}\\))에는 산소에 직접 결합한 수소가 있어, 이 수소가 이웃한 에탄올 분자의 산소에 있는 비공유 전자쌍에 끌리는 수소 결합이 생긴다. 다이메틸 에터(\\(\\mathrm{CH_3OCH_3}\\))는 수소가 모두 탄소에 결합해 있어 분자끼리 수소 결합을 하지 못한다. 두 물질은 분자식이 같아 분산력의 크기는 비슷하므로, 끓는점의 큰 차이는 수소 결합 때문이다.
오답 풀이
(A) 끓을 때는 분자와 분자 사이가 멀어질 뿐이고, 분자 안의 공유 결합은 끊어지지 않는다.
(B) 분산력은 전자가 있는 모든 분자 사이에 작용하므로 다이메틸 에터에도 있다.
(C) 탄소와 산소는 전기 음성도가 다르므로 에터의 C-O 결합도 극성 공유 결합이다.
[어휘] normal boiling point 기준 끓는점(1 atm에서의 끓는점), hydrogen bonds 수소 결합, London dispersion forces 분산력', 2, '{"translation": "에탄올과 다이메틸 에터는 분자식이 \\\\(\\\\mathrm{C_2H_6O}\\\\)로 같지만 순수한 에탄올의 기준 끓는점이 다이메틸 에터보다 훨씬 높다. 이 차이를 가장 잘 설명한 것은?\\n(A) 에탄올이 끓으려면 분자 안의 공유 결합을 끊어야 한다.\\n(B) 에탄올 분자 사이에만 분산력이 작용한다.\\n(C) 다이메틸 에터 분자에는 극성 공유 결합이 없다.\\n(D) 에탄올 분자끼리 수소 결합을 할 수 있다.", "vocab": [["normal boiling point", "기준 끓는점(1 atm에서의 끓는점)"], ["hydrogen bonds", "수소 결합"], ["London dispersion forces", "분산력"]], "solution": "끓는점은 분자 사이의 힘이 클수록 높다. 에탄올(\\\\(\\\\mathrm{CH_3CH_2OH}\\\\))에는 산소에 직접 결합한 수소가 있어, 이 수소가 이웃한 에탄올 분자의 산소에 있는 비공유 전자쌍에 끌리는 수소 결합이 생긴다. 다이메틸 에터(\\\\(\\\\mathrm{CH_3OCH_3}\\\\))는 수소가 모두 탄소에 결합해 있어 분자끼리 수소 결합을 하지 못한다. 두 물질은 분자식이 같아 분산력의 크기는 비슷하므로, 끓는점의 큰 차이는 수소 결합 때문이다.", "strategy": "1. 분자 구조를 그려 N, O, F에 직접 결합한 수소가 있는지 본다.\\n2. 끓는점을 비교할 때는 분자 안의 결합이 아니라 분자 사이의 힘을 비교한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'Which of the following best describes the species present at the highest point of the energy profile?', 'At temperatures above about 500 K, nitrogen dioxide reacts with carbon monoxide in a single elementary step, as represented by \\(\\mathrm{NO_2}(g)+\\mathrm{CO}(g)\\rightarrow \\mathrm{NO}(g)+\\mathrm{CO_2}(g)\\). The energy profile for the reaction is shown.

[[img:/testprep/img/ap_chem01_3.svg]]', 'NONE', '["Separate \\\\(\\\\mathrm{NO_2}\\\\) and \\\\(\\\\mathrm{CO}\\\\) molecules that have not yet collided", "A stable intermediate that is formed in one step and consumed in a later step", "A transition state in which one bond to oxygen is breaking while another is forming", "Separate \\\\(\\\\mathrm{NO}\\\\) and \\\\(\\\\mathrm{CO_2}\\\\) molecules that have the maximum kinetic energy"]', 'C', 1, '정답 (C) A transition state in which one bond to oxygen is breaking while another is forming
근거: single elementary step
풀이: 에너지 곡선의 가장 높은 곳은 전이 상태(transition state), 곧 반응물이 생성물로 바뀌는 도중에 에너지가 가장 큰 순간이다. 이 반응은 한 단계로 일어나므로 산소 원자 하나가 질소에서 탄소로 바로 옮겨 간다. 그 순간에는 N과 O 사이의 결합이 끊어지는 중이고 C와 O 사이의 결합이 생기는 중이어서, 두 결합이 모두 완전하지 않다.
오답 풀이
(A) 아직 충돌하지 않은 반응물은 왼쪽 수평 구간에 있으며 꼭대기에 있지 않다.
(B) 한 단계 반응에는 중간체가 없고, 중간체는 봉우리 사이의 낮은 곳에 나타난다.
(D) 떨어진 생성물은 오른쪽 수평 구간에 있고, 세로축은 운동 에너지를 나타내지 않는다.
[어휘] elementary step 단일 단계, transition state 전이 상태, intermediate 중간체', 3, '{"translation": "약 500 K보다 높은 온도에서 이산화 질소와 일산화 탄소는 \\\\(\\\\mathrm{NO_2}(g)+\\\\mathrm{CO}(g)\\\\rightarrow \\\\mathrm{NO}(g)+\\\\mathrm{CO_2}(g)\\\\)처럼 하나의 단일 단계로 반응한다. 그림은 이 반응의 에너지 곡선이다. 가로축은 반응의 진행, 세로축은 상대 엔탈피(kJ/mol)다.\\n에너지 곡선의 가장 높은 곳에 있는 입자를 가장 잘 설명한 것은?\\n(A) 아직 충돌하지 않고 떨어져 있는 \\\\(\\\\mathrm{NO_2}\\\\)와 \\\\(\\\\mathrm{CO}\\\\) 분자\\n(B) 한 단계에서 생기고 뒤의 단계에서 없어지는 안정한 중간체\\n(C) 산소와의 결합 하나는 끊어지고 있고 다른 하나는 생기고 있는 전이 상태\\n(D) 운동 에너지가 가장 큰, 떨어져 있는 \\\\(\\\\mathrm{NO}\\\\)와 \\\\(\\\\mathrm{CO_2}\\\\) 분자", "vocab": [["elementary step", "단일 단계"], ["transition state", "전이 상태"], ["intermediate", "중간체"]], "solution": "에너지 곡선의 가장 높은 곳은 전이 상태(transition state), 곧 반응물이 생성물로 바뀌는 도중에 에너지가 가장 큰 순간이다. 이 반응은 한 단계로 일어나므로 산소 원자 하나가 질소에서 탄소로 바로 옮겨 간다. 그 순간에는 N과 O 사이의 결합이 끊어지는 중이고 C와 O 사이의 결합이 생기는 중이어서, 두 결합이 모두 완전하지 않다.", "strategy": "1. 반응이 몇 단계인지 먼저 확인한다.\\n2. 곡선의 수평 구간, 골짜기, 봉우리가 각각 무엇인지 구분한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'Based on the energy profile, which of the following is closest to the enthalpy change, \\(\\Delta H\\), for the reaction?', 'At temperatures above about 500 K, nitrogen dioxide reacts with carbon monoxide in a single elementary step, as represented by \\(\\mathrm{NO_2}(g)+\\mathrm{CO}(g)\\rightarrow \\mathrm{NO}(g)+\\mathrm{CO_2}(g)\\). The energy profile for the reaction is shown.

[[img:/testprep/img/ap_chem01_4.svg]]', 'NONE', '["-360 kJ/mol", "-225 kJ/mol", "+135 kJ/mol", "+225 kJ/mol"]', 'B', 1, '정답 (B) -225 kJ/mol
근거: enthalpy change
풀이: 반응의 엔탈피 변화 \\(\\Delta H\\)는 생성물의 엔탈피에서 반응물의 엔탈피를 뺀 값이다. 그래프에서 왼쪽 수평 구간(반응물)은 250 kJ/mol, 오른쪽 수평 구간(생성물)은 25 kJ/mol이므로 \\(\\Delta H=25-250=-225\\) kJ/mol이다. 생성물의 엔탈피가 더 낮으므로 열을 내놓는 발열 반응이고, 부호가 음수인 것과 맞는다.
오답 풀이
(A) 반응물 대신 봉우리에서 생성물까지를 재어 \\(25-385=-360\\)으로 셈한 값이다.
(C) 봉우리와 반응물의 차 \\(385-250=135\\)는 정반응의 활성화 에너지다.
(D) 반응물에서 생성물을 빼서 \\(250-25=225\\)로 셈하면 부호가 반대로 된다.
[어휘] enthalpy change 엔탈피 변화', 4, '{"translation": "에너지 곡선을 바탕으로 할 때 이 반응의 엔탈피 변화 \\\\(\\\\Delta H\\\\)에 가장 가까운 값은?\\n(A) -360 kJ/mol\\n(B) -225 kJ/mol\\n(C) +135 kJ/mol\\n(D) +225 kJ/mol", "vocab": [["enthalpy change", "엔탈피 변화"]], "solution": "반응의 엔탈피 변화 \\\\(\\\\Delta H\\\\)는 생성물의 엔탈피에서 반응물의 엔탈피를 뺀 값이다. 그래프에서 왼쪽 수평 구간(반응물)은 250 kJ/mol, 오른쪽 수평 구간(생성물)은 25 kJ/mol이므로 \\\\(\\\\Delta H=25-250=-225\\\\) kJ/mol이다. 생성물의 엔탈피가 더 낮으므로 열을 내놓는 발열 반응이고, 부호가 음수인 것과 맞는다.", "strategy": "1. 두 수평 구간의 값을 먼저 읽어 적는다.\\n2. 나중 값에서 처음 값을 빼고 부호가 곡선 모양과 맞는지 본다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A student mixes 100.0 mL of 0.100 M \\(\\mathrm{HCl}(aq)\\) with 100.0 mL of 0.120 M \\(\\mathrm{NaOH}(aq)\\) at 25°C. Assuming that the volumes are additive, what is the pH of the resulting solution?', NULL, 'NONE', '["2.00", "7.00", "12.00", "12.30"]', 'C', 1, '정답 (C) 12.00
근거: volumes are additive
풀이: 강산과 강염기는 1 대 1의 몰비로 중화한다. \\(\\mathrm{H^+}\\)은 \\(0.100\\times 0.1000=0.0100\\) mol, \\(\\mathrm{OH^-}\\)은 \\(0.120\\times 0.1000=0.0120\\) mol이므로 \\(\\mathrm{OH^-}\\)이 0.0020 mol 남는다. 섞은 뒤의 전체 부피는 0.2000 L이므로 \\([\\mathrm{OH^-}]=0.0020/0.2000=0.010\\) M이고 \\(pOH=2.00\\)이다. 25°C에서 \\(pH+pOH=14.00\\)이므로 \\(pH=14.00-2.00=12.00\\)이다.
오답 풀이
(A) 남은 \\(\\mathrm{OH^-}\\)의 농도 0.010 M에서 구한 2.00은 pOH다. 염기가 남았으므로 pH는 7보다 커야 한다.
(B) 산과 염기의 부피가 같다는 점만 보고 몰수도 같다고 생각한 값이다. 농도가 다르므로 염기가 남는다.
(D) 부피가 200.0 mL로 늘어난 것을 빠뜨려 \\(0.0020/0.1000=0.020\\) M로 셈하면 12.30이 나온다.
[어휘] volumes are additive 부피를 그대로 더할 수 있다, resulting solution 섞은 뒤의 용액', 5, '{"translation": "학생이 25°C에서 0.100 M \\\\(\\\\mathrm{HCl}(aq)\\\\) 100.0 mL와 0.120 M \\\\(\\\\mathrm{NaOH}(aq)\\\\) 100.0 mL를 섞는다. 섞은 용액의 부피가 두 부피의 합과 같다고 할 때 섞은 용액의 pH는?\\n(A) 2.00\\n(B) 7.00\\n(C) 12.00\\n(D) 12.30", "vocab": [["volumes are additive", "부피를 그대로 더할 수 있다"], ["resulting solution", "섞은 뒤의 용액"]], "solution": "강산과 강염기는 1 대 1의 몰비로 중화한다. \\\\(\\\\mathrm{H^+}\\\\)은 \\\\(0.100\\\\times 0.1000=0.0100\\\\) mol, \\\\(\\\\mathrm{OH^-}\\\\)은 \\\\(0.120\\\\times 0.1000=0.0120\\\\) mol이므로 \\\\(\\\\mathrm{OH^-}\\\\)이 0.0020 mol 남는다. 섞은 뒤의 전체 부피는 0.2000 L이므로 \\\\([\\\\mathrm{OH^-}]=0.0020/0.2000=0.010\\\\) M이고 \\\\(pOH=2.00\\\\)이다. 25°C에서 \\\\(pH+pOH=14.00\\\\)이므로 \\\\(pH=14.00-2.00=12.00\\\\)이다.", "strategy": "1. 산과 염기의 몰수를 각각 구해 어느 쪽이 남는지 정한다.\\n2. 남은 몰수를 섞은 뒤의 전체 부피로 나눈다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'In a certain molecule, the central atom forms three single bonds and has one lone pair of electrons. Based on VSEPR theory, what is the molecular geometry?', NULL, 'NONE', '["Bent", "Trigonal planar", "Tetrahedral", "Trigonal pyramidal"]', 'D', 1, '정답 (D) Trigonal pyramidal
근거: one lone pair of electrons
풀이: 전자쌍 반발 이론(VSEPR theory)에서는 중심 원자 주위의 전자쌍이 서로 가장 멀리 떨어지도록 놓인다고 본다. 이 분자의 중심 원자에는 결합 세 개와 비공유 전자쌍 하나, 모두 네 개의 전자쌍이 있으므로 전자쌍은 정사면체 방향으로 놓인다. 분자 모양은 비공유 전자쌍을 빼고 원자의 위치만으로 정하므로, 중심 원자와 주변 원자 세 개가 삼각뿔을 이룬다. 암모니아가 이런 모양이다.
오답 풀이
(A) 굽은 형은 중심 원자에 결합한 원자가 두 개이고 비공유 전자쌍이 있을 때의 모양이다. 여기서는 결합한 원자가 세 개다.
(B) 비공유 전자쌍이 없을 때의 모양이다. 비공유 전자쌍이 결합 전자쌍을 밀어내므로 네 원자가 한 평면에 놓이지 않는다.
(C) 네 전자쌍이 놓이는 방향은 정사면체이지만, 분자 모양을 말할 때는 비공유 전자쌍의 자리를 세지 않는다.
[어휘] lone pair 비공유 전자쌍, molecular geometry 분자 모양', 6, '{"translation": "어떤 분자의 중심 원자가 단일 결합 세 개를 만들고 비공유 전자쌍 하나를 가진다. 전자쌍 반발 이론(VSEPR)에 따르면 이 분자의 모양은?\\n(A) 굽은 형\\n(B) 평면 삼각형\\n(C) 정사면체형\\n(D) 삼각뿔형", "vocab": [["lone pair", "비공유 전자쌍"], ["molecular geometry", "분자 모양"]], "solution": "전자쌍 반발 이론(VSEPR theory)에서는 중심 원자 주위의 전자쌍이 서로 가장 멀리 떨어지도록 놓인다고 본다. 이 분자의 중심 원자에는 결합 세 개와 비공유 전자쌍 하나, 모두 네 개의 전자쌍이 있으므로 전자쌍은 정사면체 방향으로 놓인다. 분자 모양은 비공유 전자쌍을 빼고 원자의 위치만으로 정하므로, 중심 원자와 주변 원자 세 개가 삼각뿔을 이룬다. 암모니아가 이런 모양이다.", "strategy": "1. 중심 원자의 결합 수와 비공유 전자쌍 수를 더해 전자쌍이 놓이는 방향을 정한다.\\n2. 그 가운데 원자가 있는 자리만 이어 분자 모양의 이름을 붙인다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'Which of the following correctly predicts the direction in which the reaction will proceed to reach equilibrium and provides a correct justification?', '\\(\\mathrm{CO}(g)+2\\,\\mathrm{H_2}(g)\\rightleftharpoons \\mathrm{CH_3OH}(g)\\)
Methanol is produced in a high-pressure reactor according to the equation above. At the temperature of the reactor, \\(K_c=15\\). At a certain time, \\([\\mathrm{CO}]=0.10\\) M, \\([\\mathrm{H_2}]=2.0\\) M, and \\([\\mathrm{CH_3OH}]=4.0\\) M.', 'NONE', '["Toward the reactants, because \\\\(Q_c<K_c\\\\)", "Toward the products, because \\\\(Q_c<K_c\\\\)", "Toward the reactants, because \\\\(Q_c>K_c\\\\)", "In neither direction, because all three gases are already present"]', 'B', 1, '정답 (B) Toward the products, because \\(Q_c<K_c\\)
근거: \\(K_c=15\\)
풀이: 반응 지수(reaction quotient, \\(Q_c\\))는 평형식에 지금의 농도를 넣은 값이다. \\(Q_c=[\\mathrm{CH_3OH}]/([\\mathrm{CO}][\\mathrm{H_2}]^2)=4.0/(0.10\\times 2.0^2)=10\\)이고, 이는 \\(K_c=15\\)보다 작다. 평형에 이르려면 \\(Q_c\\)가 15까지 커져야 한다. 그러려면 생성물의 농도는 커지고 반응물의 농도는 작아져야 하므로 반응은 생성물 쪽으로 진행한다.
오답 풀이
(A) 반응 지수가 평형 상수보다 작다는 판단은 맞다. 그러나 지수가 커지려면 생성물이 늘어야 하므로 반응은 반응물 쪽이 아니라 생성물 쪽으로 진행한다.
(C) 수소 농도를 제곱하지 않고 \\(4.0/(0.10\\times 2.0)=20\\)으로 셈해 15보다 크다고 본 것이다.
(D) 세 물질이 모두 있어도 반응 지수가 평형 상수와 같지 않으면 아직 평형이 아니다. 여기서는 10과 15로 다르다.
[어휘] justification 근거, proceed 진행하다', 7, '{"translation": "\\\\(\\\\mathrm{CO}(g)+2\\\\,\\\\mathrm{H_2}(g)\\\\rightleftharpoons \\\\mathrm{CH_3OH}(g)\\\\)\\n위 반응식에 따라 고압 반응기에서 메탄올을 만든다. 반응기의 온도에서 \\\\(K_c=15\\\\)이다. 어떤 시각에 \\\\([\\\\mathrm{CO}]=0.10\\\\) M, \\\\([\\\\mathrm{H_2}]=2.0\\\\) M, \\\\([\\\\mathrm{CH_3OH}]=4.0\\\\) M이다.\\n평형에 이르기까지 반응이 진행하는 방향을 옳게 예측하고 그 근거도 옳게 든 것은?\\n(A) 반응물 쪽, \\\\(Q_c<K_c\\\\)이므로\\n(B) 생성물 쪽, \\\\(Q_c<K_c\\\\)이므로\\n(C) 반응물 쪽, \\\\(Q_c>K_c\\\\)이므로\\n(D) 어느 쪽도 아님, 세 기체가 이미 모두 있으므로", "vocab": [["justification", "근거"], ["proceed", "진행하다"]], "solution": "반응 지수(reaction quotient, \\\\(Q_c\\\\))는 평형식에 지금의 농도를 넣은 값이다. \\\\(Q_c=[\\\\mathrm{CH_3OH}]/([\\\\mathrm{CO}][\\\\mathrm{H_2}]^2)=4.0/(0.10\\\\times 2.0^2)=10\\\\)이고, 이는 \\\\(K_c=15\\\\)보다 작다. 평형에 이르려면 \\\\(Q_c\\\\)가 15까지 커져야 한다. 그러려면 생성물의 농도는 커지고 반응물의 농도는 작아져야 하므로 반응은 생성물 쪽으로 진행한다.", "strategy": "1. 계수를 지수로 써서 지금 농도로 반응 지수를 구한다.\\n2. 지수가 평형 상수에 가까워지려면 커져야 하는지 작아져야 하는지 본다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'Assuming that the reaction goes to completion, which of the following describes the molecules that would appear in a diagram of the same container after the reaction?', 'Nitrogen monoxide reacts with chlorine to form nitrosyl chloride, as represented by \\(2\\,\\mathrm{NO}(g)+\\mathrm{Cl_2}(g)\\rightarrow 2\\,\\mathrm{NOCl}(g)\\). The particle diagram represents the mixture of gases in a sealed, rigid container before any reaction takes place.

[[img:/testprep/img/ap_chem01_8.svg]]', 'NONE', '["6 molecules of \\\\(\\\\mathrm{NOCl}\\\\) only", "2 molecules of \\\\(\\\\mathrm{NOCl}\\\\) and 4 molecules of \\\\(\\\\mathrm{NO}\\\\)", "4 molecules of \\\\(\\\\mathrm{NOCl}\\\\) and 2 molecules of \\\\(\\\\mathrm{NO}\\\\)", "4 molecules of \\\\(\\\\mathrm{NOCl}\\\\) and 1 molecule of \\\\(\\\\mathrm{Cl_2}\\\\)"]', 'C', 1, '정답 (C) 4 molecules of \\(\\mathrm{NOCl}\\) and 2 molecules of \\(\\mathrm{NO}\\)
근거: goes to completion
풀이: 그림에는 \\(\\mathrm{NO}\\) 분자 6개와 \\(\\mathrm{Cl_2}\\) 분자 2개가 있다. 반응식에서 \\(\\mathrm{Cl_2}\\) 1개마다 \\(\\mathrm{NO}\\) 2개가 쓰이므로 \\(\\mathrm{Cl_2}\\) 2개는 \\(\\mathrm{NO}\\) 4개와 반응해 \\(\\mathrm{NOCl}\\) 4개를 만든다. \\(\\mathrm{NO}\\)는 \\(6-4=2\\)개가 남는다.
오답 풀이
(A) 한계 반응물을 따지지 않고 \\(\\mathrm{NO}\\) 6개가 모두 반응한다고 보면 \\(\\mathrm{NOCl}\\)이 6개가 된다.
(B) 계수 2를 빠뜨리고 \\(\\mathrm{Cl_2}\\) 1개가 \\(\\mathrm{NO}\\) 1개와 반응한다고 센 결과다.
(D) \\(\\mathrm{NO}\\)가 먼저 없어진다고 본 결과다. \\(\\mathrm{NO}\\) 6개가 모두 반응하려면 \\(\\mathrm{Cl_2}\\)가 3개 있어야 하는데 2개뿐이므로 먼저 없어지는 것은 \\(\\mathrm{Cl_2}\\)다.
[어휘] particle diagram 입자 그림, goes to completion 끝까지 일어나다', 8, '{"translation": "일산화 질소와 염소는 \\\\(2\\\\,\\\\mathrm{NO}(g)+\\\\mathrm{Cl_2}(g)\\\\rightarrow 2\\\\,\\\\mathrm{NOCl}(g)\\\\)처럼 반응해 염화 나이트로실이 된다. 입자 그림은 밀폐되어 부피가 변하지 않는 용기에서 반응이 일어나기 전의 기체 혼합물이다. 검은색은 N, 흰색은 O, 회색은 Cl이다.\\n반응이 끝까지 일어난다고 할 때, 반응 뒤의 같은 용기를 그린 그림에 나타날 분자를 옳게 설명한 것은?\\n(A) \\\\(\\\\mathrm{NOCl}\\\\) 분자 6개만\\n(B) \\\\(\\\\mathrm{NOCl}\\\\) 분자 2개와 \\\\(\\\\mathrm{NO}\\\\) 분자 4개\\n(C) \\\\(\\\\mathrm{NOCl}\\\\) 분자 4개와 \\\\(\\\\mathrm{NO}\\\\) 분자 2개\\n(D) \\\\(\\\\mathrm{NOCl}\\\\) 분자 4개와 \\\\(\\\\mathrm{Cl_2}\\\\) 분자 1개", "vocab": [["particle diagram", "입자 그림"], ["goes to completion", "끝까지 일어나다"]], "solution": "그림에는 \\\\(\\\\mathrm{NO}\\\\) 분자 6개와 \\\\(\\\\mathrm{Cl_2}\\\\) 분자 2개가 있다. 반응식에서 \\\\(\\\\mathrm{Cl_2}\\\\) 1개마다 \\\\(\\\\mathrm{NO}\\\\) 2개가 쓰이므로 \\\\(\\\\mathrm{Cl_2}\\\\) 2개는 \\\\(\\\\mathrm{NO}\\\\) 4개와 반응해 \\\\(\\\\mathrm{NOCl}\\\\) 4개를 만든다. \\\\(\\\\mathrm{NO}\\\\)는 \\\\(6-4=2\\\\)개가 남는다.", "strategy": "1. 붙어 있는 원자를 분자 하나로 보고 종류마다 센다.\\n2. 계수비로 어느 분자가 먼저 없어지는지 정하고 남는 수를 뺀다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'The initial total pressure in the container is 1.60 atm. If the reaction goes to completion and the temperature is returned to its initial value, what is the final total pressure?', 'Nitrogen monoxide reacts with chlorine to form nitrosyl chloride, as represented by \\(2\\,\\mathrm{NO}(g)+\\mathrm{Cl_2}(g)\\rightarrow 2\\,\\mathrm{NOCl}(g)\\). The particle diagram represents the mixture of gases in a sealed, rigid container before any reaction takes place.

[[img:/testprep/img/ap_chem01_9.svg]]', 'NONE', '["0.80 atm", "1.20 atm", "1.60 atm", "2.00 atm"]', 'B', 1, '정답 (B) 1.20 atm
근거: sealed, rigid container
풀이: 부피와 온도가 같으면 전체 압력은 기체 분자 수에 비례한다. 그림에서 처음 분자는 \\(\\mathrm{NO}\\) 6개와 \\(\\mathrm{Cl_2}\\) 2개로 모두 8개다. \\(\\mathrm{Cl_2}\\) 2개가 \\(\\mathrm{NO}\\) 4개와 반응해 \\(\\mathrm{NOCl}\\) 4개가 생기고 \\(\\mathrm{NO}\\) 2개가 남으므로 반응 뒤에는 모두 6개가 된다. 따라서 압력은 \\(1.60\\times 6/8=1.20\\) atm이다.
오답 풀이
(A) 남은 \\(\\mathrm{NO}\\)를 빼고 생성물 4개만 세어 \\(1.60\\times 4/8=0.80\\)으로 셈한 값이다.
(C) 원자 수가 변하지 않으므로 분자 수와 압력도 변하지 않는다고 생각한 값이다.
(D) 반응한 \\(\\mathrm{NO}\\)를 빼지 않고 \\(6+4=10\\)개로 세어 \\(1.60\\times 10/8=2.00\\)으로 셈한 값이다.
[어휘] rigid 부피가 변하지 않는, total pressure 전체 압력', 9, '{"translation": "용기의 처음 전체 압력은 1.60 atm이다. 반응이 끝까지 일어나고 온도가 처음 값으로 돌아왔을 때 전체 압력은?\\n(A) 0.80 atm\\n(B) 1.20 atm\\n(C) 1.60 atm\\n(D) 2.00 atm", "vocab": [["rigid", "부피가 변하지 않는"], ["total pressure", "전체 압력"]], "solution": "부피와 온도가 같으면 전체 압력은 기체 분자 수에 비례한다. 그림에서 처음 분자는 \\\\(\\\\mathrm{NO}\\\\) 6개와 \\\\(\\\\mathrm{Cl_2}\\\\) 2개로 모두 8개다. \\\\(\\\\mathrm{Cl_2}\\\\) 2개가 \\\\(\\\\mathrm{NO}\\\\) 4개와 반응해 \\\\(\\\\mathrm{NOCl}\\\\) 4개가 생기고 \\\\(\\\\mathrm{NO}\\\\) 2개가 남으므로 반응 뒤에는 모두 6개가 된다. 따라서 압력은 \\\\(1.60\\\\times 6/8=1.20\\\\) atm이다.", "strategy": "1. 반응 뒤에 남은 반응물까지 넣어 기체 분자를 모두 센다.\\n2. 부피와 온도가 같은지 확인하고 분자 수의 비를 압력에 곱한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A sample of a pure substance undergoes a phase change at constant temperature. For which of the following phase changes does the entropy of the substance increase?', NULL, 'NONE', '["Freezing", "Condensation", "Sublimation", "Deposition"]', 'C', 1, '정답 (C) Sublimation
근거: entropy
풀이: 엔트로피(entropy)는 입자와 에너지가 놓일 수 있는 경우의 수가 많을수록 큰 양이다. 고체에서는 입자가 정해진 자리에서 진동만 하지만, 기체에서는 입자가 용기 전체를 자유롭게 움직인다. 따라서 고체가 바로 기체로 바뀌는 승화에서는 가능한 배열이 크게 늘어나 엔트로피가 커진다. 엔트로피의 크기는 보통 고체, 액체, 기체의 순서로 커진다.
오답 풀이
(A) 액체가 고체로 바뀌면 입자가 정해진 자리에 묶여 가능한 배열이 줄어들므로 엔트로피가 작아진다.
(B) 기체가 액체로 바뀌면 넓게 퍼져 있던 입자가 좁은 부피에 모이므로 엔트로피가 작아진다.
(D) 기체가 바로 고체로 바뀌는 변화다. 승화와 반대 방향이므로 엔트로피가 크게 작아진다.
[어휘] entropy 엔트로피, phase change 상변화, Sublimation 승화(고체에서 기체), Condensation 응축', 10, '{"translation": "순수한 물질 시료가 일정한 온도에서 상변화를 한다. 물질의 엔트로피가 커지는 상변화는?\\n(A) 응고\\n(B) 응축\\n(C) 승화(고체에서 기체)\\n(D) 기체에서 고체로의 승화", "vocab": [["entropy", "엔트로피"], ["phase change", "상변화"], ["Sublimation", "승화(고체에서 기체)"], ["Condensation", "응축"]], "solution": "엔트로피(entropy)는 입자와 에너지가 놓일 수 있는 경우의 수가 많을수록 큰 양이다. 고체에서는 입자가 정해진 자리에서 진동만 하지만, 기체에서는 입자가 용기 전체를 자유롭게 움직인다. 따라서 고체가 바로 기체로 바뀌는 승화에서는 가능한 배열이 크게 늘어나 엔트로피가 커진다. 엔트로피의 크기는 보통 고체, 액체, 기체의 순서로 커진다.", "strategy": "1. 상변화마다 처음 상과 나중 상을 적는다.\\n2. 고체, 액체, 기체의 순서로 입자가 더 자유롭게 움직인다는 점을 써서 방향을 정한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A student uses a volumetric pipet to transfer 12.0 mL of 0.500 M glucose to a flask and adds water until the total volume is 60.0 mL. What is the concentration of the diluted solution?', NULL, 'NONE', '["0.0833 M", "0.100 M", "0.500 M", "2.50 M"]', 'B', 1, '정답 (B) 0.100 M
근거: total volume is 60.0 mL
풀이: 물을 넣어 묽혀도 녹아 있는 포도당의 몰수는 변하지 않는다. 옮긴 용액에 든 포도당은 \\(0.500\\times 0.0120=0.00600\\) mol이다. 묽힌 용액의 전체 부피는 60.0 mL, 곧 0.0600 L이므로 농도는 \\(0.00600/0.0600=0.100\\) M이다. 부피가 5배가 되었으므로 농도는 5분의 1이 된다고 보아도 같다.
오답 풀이
(A) 60.0 mL를 전체 부피가 아니라 넣은 물의 부피로 보고 \\(0.500\\times 12.0/72.0=0.0833\\)으로 셈한 값이다.
(C) 묽히기 전 용액의 농도를 그대로 적은 값이다. 용질의 몰수는 같아도 부피가 커지므로 농도는 작아진다.
(D) 부피의 비를 거꾸로 곱하여 \\(0.500\\times 60.0/12.0=2.50\\)으로 셈한 값이다. 묽힌 용액이 처음보다 진할 수는 없다.
[어휘] volumetric pipet 홀피펫, diluted solution 묽힌 용액', 11, '{"translation": "학생이 홀피펫으로 0.500 M 포도당 용액 12.0 mL를 플라스크에 옮기고 전체 부피가 60.0 mL가 될 때까지 물을 넣는다. 묽힌 용액의 농도는?\\n(A) 0.0833 M\\n(B) 0.100 M\\n(C) 0.500 M\\n(D) 2.50 M", "vocab": [["volumetric pipet", "홀피펫"], ["diluted solution", "묽힌 용액"]], "solution": "물을 넣어 묽혀도 녹아 있는 포도당의 몰수는 변하지 않는다. 옮긴 용액에 든 포도당은 \\\\(0.500\\\\times 0.0120=0.00600\\\\) mol이다. 묽힌 용액의 전체 부피는 60.0 mL, 곧 0.0600 L이므로 농도는 \\\\(0.00600/0.0600=0.100\\\\) M이다. 부피가 5배가 되었으므로 농도는 5분의 1이 된다고 보아도 같다.", "strategy": "1. 문제에 나온 부피가 넣은 물의 부피인지 묽힌 뒤의 전체 부피인지 먼저 확인한다.\\n2. 묽히기 전과 후의 용질 몰수가 같다는 식을 세우고, 답이 처음 농도보다 작은지 본다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A buffer solution contains significant amounts of a weak acid, \\(\\mathrm{HA}\\), and its conjugate base, \\(\\mathrm{A^{-}}\\). When a small amount of a strong acid is added, the pH changes only slightly. Which of the following best explains this observation?', NULL, 'NONE', '["\\\\(\\\\mathrm{A^{-}}\\\\) accepts protons from the added acid.", "\\\\(\\\\mathrm{HA}\\\\) releases additional protons into the solution.", "\\\\(\\\\mathrm{A^{-}}\\\\) loses protons to form \\\\(\\\\mathrm{HA}\\\\).", "The added acid does not ionize in water."]', 'A', 1, '정답 (A) \\(\\mathrm{A^{-}}\\) accepts protons from the added acid.
근거: conjugate base
풀이: 완충 용액(buffer)은 약산과 그 짝염기가 함께 있어, 산이나 염기를 조금 넣어도 pH가 거의 변하지 않는 용액이다. 강산을 넣으면 \\(\\mathrm{H_3O^{+}}\\)이 늘어나지만, 짝염기 \\(\\mathrm{A^{-}}\\)가 \\(\\mathrm{A^{-}}+\\mathrm{H_3O^{+}}\\rightarrow \\mathrm{HA}+\\mathrm{H_2O}\\)처럼 양성자를 받아 이를 없앤다. 넣어 준 강산이 약산 \\(\\mathrm{HA}\\)로 바뀌는 셈이므로 \\(\\mathrm{H_3O^{+}}\\)의 농도가 조금만 커지고 pH도 조금만 작아진다.
오답 풀이
(B) \\(\\mathrm{HA}\\)가 양성자를 더 내놓으면 \\(\\mathrm{H_3O^{+}}\\)이 늘어 pH가 더 많이 낮아진다. 이 작용은 강염기를 넣었을 때 필요하다.
(C) \\(\\mathrm{A^{-}}\\)가 \\(\\mathrm{HA}\\)가 되려면 양성자를 잃는 것이 아니라 하나 얻어야 한다.
(D) 강산은 물에서 거의 모두 이온화한다. 이온화하지 않아서 pH가 덜 변하는 것이 아니다.
[어휘] buffer 완충 용액, conjugate base 짝염기, accepts protons 양성자를 받다', 12, '{"translation": "완충 용액에 약산 \\\\(\\\\mathrm{HA}\\\\)와 그 짝염기 \\\\(\\\\mathrm{A^{-}}\\\\)가 충분히 들어 있다. 강산을 조금 넣어도 pH는 조금만 변한다. 이 관찰을 가장 잘 설명한 것은?\\n(A) \\\\(\\\\mathrm{A^{-}}\\\\)가 넣어 준 산에서 양성자를 받는다.\\n(B) \\\\(\\\\mathrm{HA}\\\\)가 용액에 양성자를 더 내놓는다.\\n(C) \\\\(\\\\mathrm{A^{-}}\\\\)가 양성자를 잃어 \\\\(\\\\mathrm{HA}\\\\)가 된다.\\n(D) 넣어 준 산이 물에서 이온화하지 않는다.", "vocab": [["buffer", "완충 용액"], ["conjugate base", "짝염기"], ["accepts protons", "양성자를 받다"]], "solution": "완충 용액(buffer)은 약산과 그 짝염기가 함께 있어, 산이나 염기를 조금 넣어도 pH가 거의 변하지 않는 용액이다. 강산을 넣으면 \\\\(\\\\mathrm{H_3O^{+}}\\\\)이 늘어나지만, 짝염기 \\\\(\\\\mathrm{A^{-}}\\\\)가 \\\\(\\\\mathrm{A^{-}}+\\\\mathrm{H_3O^{+}}\\\\rightarrow \\\\mathrm{HA}+\\\\mathrm{H_2O}\\\\)처럼 양성자를 받아 이를 없앤다. 넣어 준 강산이 약산 \\\\(\\\\mathrm{HA}\\\\)로 바뀌는 셈이므로 \\\\(\\\\mathrm{H_3O^{+}}\\\\)의 농도가 조금만 커지고 pH도 조금만 작아진다.", "strategy": "1. 넣은 물질이 산인지 염기인지 정하고, 늘어나는 이온을 적는다.\\n2. 완충 용액의 두 성분 가운데 그 이온과 반응하는 쪽을 골라 반응식을 써 본다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'The student then measures the absorbance of a dye solution of unknown concentration and obtains a value of 0.45. Based on the graph, what is the concentration of the dye in the solution?', 'A student measures the absorbance of four standard solutions of a food dye in matched cuvettes of equal path length. The spectrophotometer is set to the wavelength of maximum absorbance, and pure solvent is used as the blank. The calibration graph is shown.

[[img:/testprep/img/ap_chem01_13.svg]]', 'NONE', '["0.0675 mM", "0.75 mM", "1.8 mM", "3.0 mM"]', 'D', 1, '정답 (D) 3.0 mM
근거: 0.45
풀이: 비어-람베르트 법칙(Beer-Lambert law)에 따르면 빛이 지나는 길이와 파장이 같을 때 흡광도는 농도에 비례한다. 그래서 검정선은 원점을 지나는 직선이다. 기울기는 농도 1 mM마다 흡광도가 \\(0.60/4.0=0.15\\)씩 커진다는 뜻이다. 흡광도가 0.45인 용액의 농도는 \\(0.45/0.15=3.0\\) mM이다. 그래프의 세로축 0.45에서 검정선까지 가로로 간 다음 아래로 내려 읽어도 3.0 mM이다.
오답 풀이
(A) 흡광도를 기울기로 나누지 않고 곱하여 \\(0.45\\times 0.15=0.0675\\)로 셈한 값이다.
(B) 흡광도의 비 \\(0.45/0.60=0.75\\)만 구하고 가장 진한 표준 용액의 농도 4.0 mM을 곱하지 않은 값이다.
(C) 가장 진한 표준 용액의 농도에 흡광도를 바로 곱하여 \\(4.0\\times 0.45=1.8\\)로 셈한 값이다. 농도 1.8 mM에서 검정선의 흡광도는 0.27이다.
[어휘] absorbance 흡광도, calibration graph 검정선, blank 바탕 시료, standard solutions 표준 용액', 13, '{"translation": "학생이 식용 염료의 표준 용액 네 가지의 흡광도를 빛이 지나는 길이가 같은 시료 셀로 잰다. 분광광도계는 흡광도가 가장 큰 파장에 맞추었고 바탕 시료로 순수한 용매를 썼다. 그림은 검정선이다. 가로축은 농도, 세로축은 흡광도다.\\n이어 농도를 모르는 염료 용액의 흡광도를 재었더니 0.45가 나왔다. 그래프를 바탕으로 할 때 이 용액의 염료 농도는?\\n(A) 0.0675 mM\\n(B) 0.75 mM\\n(C) 1.8 mM\\n(D) 3.0 mM", "vocab": [["absorbance", "흡광도"], ["calibration graph", "검정선"], ["blank", "바탕 시료"], ["standard solutions", "표준 용액"]], "solution": "비어-람베르트 법칙(Beer-Lambert law)에 따르면 빛이 지나는 길이와 파장이 같을 때 흡광도는 농도에 비례한다. 그래서 검정선은 원점을 지나는 직선이다. 기울기는 농도 1 mM마다 흡광도가 \\\\(0.60/4.0=0.15\\\\)씩 커진다는 뜻이다. 흡광도가 0.45인 용액의 농도는 \\\\(0.45/0.15=3.0\\\\) mM이다. 그래프의 세로축 0.45에서 검정선까지 가로로 간 다음 아래로 내려 읽어도 3.0 mM이다.", "strategy": "1. 검정선의 가로축과 세로축이 각각 무엇인지, 단위가 무엇인지 읽는다.\\n2. 기울기로 구한 농도가 검정선 위의 점과 맞는지 그래프에서 다시 확인한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'While handling the cuvette that contains the unknown solution, the student leaves a fingerprint on its clear side. The fingerprint reduces the transmitted light. Which of the following describes the effect on the concentration that the student reports for the unknown?', 'A student measures the absorbance of four standard solutions of a food dye in matched cuvettes of equal path length. The spectrophotometer is set to the wavelength of maximum absorbance, and pure solvent is used as the blank. The calibration graph is shown.

[[img:/testprep/img/ap_chem01_14.svg]]', 'NONE', '["Too low, because the slope of the calibration graph increases.", "Too low, because the reduced transmission lowers the absorbance.", "Unchanged, because the blank corrects for the fingerprint.", "Too high, because the measured absorbance increases."]', 'D', 1, '정답 (D) Too high, because the measured absorbance increases.
근거: reduces the transmitted light
풀이: 흡광도(absorbance)는 셀을 지나는 동안 빛이 얼마나 줄었는지를 나타내므로, 투과한 빛이 적을수록 크다. 지문이 빛을 가리면 검출기에 닿는 빛이 줄어드는데, 분광광도계는 이 빛도 염료가 흡수한 것으로 여긴다. 그래서 흡광도가 실제보다 크게 측정된다. 검정선은 농도가 클수록 흡광도가 큰 직선이므로, 커진 흡광도로 읽은 농도도 실제보다 크다.
오답 풀이
(A) 검정선은 표준 용액을 재어 이미 만들어 두었다. 미지 용액의 셀에 묻은 지문은 검정선의 기울기를 바꾸지 않는다.
(B) 투과한 빛이 줄면 흡광도는 작아지는 것이 아니라 커진다. 투과한 빛의 양과 흡광도의 관계를 거꾸로 본 것이다.
(C) 바탕 시료는 지문이 묻기 전의 깨끗한 셀로 쟀으므로, 나중에 다른 셀에 묻은 지문의 영향은 빠지지 않는다.
[어휘] transmitted light 투과한 빛, fingerprint 지문', 14, '{"translation": "학생이 농도를 모르는 용액이 든 셀을 만지다가 투명한 면에 지문을 남겼다. 지문 때문에 셀을 투과하는 빛이 줄어든다. 학생이 보고하는 이 용액의 농도에 미치는 영향을 옳게 설명한 것은?\\n(A) 검정선의 기울기가 커지므로 실제보다 작게 나온다.\\n(B) 투과한 빛이 줄어 흡광도가 작아지므로 실제보다 작게 나온다.\\n(C) 바탕 시료가 지문의 영향을 바로잡으므로 달라지지 않는다.\\n(D) 측정한 흡광도가 커지므로 실제보다 크게 나온다.", "vocab": [["transmitted light", "투과한 빛"], ["fingerprint", "지문"]], "solution": "흡광도(absorbance)는 셀을 지나는 동안 빛이 얼마나 줄었는지를 나타내므로, 투과한 빛이 적을수록 크다. 지문이 빛을 가리면 검출기에 닿는 빛이 줄어드는데, 분광광도계는 이 빛도 염료가 흡수한 것으로 여긴다. 그래서 흡광도가 실제보다 크게 측정된다. 검정선은 농도가 클수록 흡광도가 큰 직선이므로, 커진 흡광도로 읽은 농도도 실제보다 크다.", "strategy": "1. 실수가 어느 측정에만 영향을 주었는지 먼저 정한다. 표준 용액, 바탕 시료, 미지 용액을 나누어 본다.\\n2. 투과한 빛, 흡광도, 농도의 차례로 커지는지 작아지는지를 하나씩 적는다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'Chlorine and sulfur are in the same period of the periodic table, but the atomic radius of chlorine is smaller than that of sulfur. Which of the following best explains the difference?', NULL, 'NONE', '["Chlorine has a greater effective nuclear charge, which pulls its valence electrons closer to the nucleus.", "Chlorine has one fewer occupied electron shell, so its valence electrons are closer to the nucleus.", "Chlorine has more neutrons, which directly attract its valence electrons toward the nucleus.", "Chlorine has fewer protons, so its inner electrons shield its valence electrons more effectively."]', 'A', 1, '정답 (A) Chlorine has a greater effective nuclear charge, which pulls its valence electrons closer to the nucleus.
근거: same period
풀이: 황(원자 번호 16)과 염소(원자 번호 17)의 원자가 전자는 모두 셋째 전자 껍질에 있다. 염소는 양성자가 하나 더 많고, 늘어난 전자는 같은 껍질에 들어가므로 다른 전자를 잘 가리지 못한다. 그래서 원자가 전자가 실제로 느끼는 핵의 전하인 유효 핵전하(effective nuclear charge)는 염소가 더 크다. 핵이 전자를 더 세게 당기므로 염소의 원자 반지름이 더 작다.
오답 풀이
(B) 황과 염소는 같은 3주기 원소이므로 전자가 들어 있는 전자 껍질 수가 셋으로 같다.
(C) 중성자는 전하가 없으므로 전자를 전기적으로 당기지 못한다. 원자 반지름은 양성자와 전자 사이의 인력으로 설명한다.
(D) 원자 번호는 염소가 17, 황이 16이므로 양성자는 염소가 더 많다. 안쪽 전자의 수는 두 원자가 10개로 같다.
[어휘] atomic radius 원자 반지름, effective nuclear charge 유효 핵전하, valence electrons 원자가 전자, shield 가리다', 15, '{"translation": "염소와 황은 주기율표에서 같은 주기에 있지만 염소의 원자 반지름이 황보다 작다. 이 차이를 가장 잘 설명한 것은?\\n(A) 염소의 유효 핵전하가 더 커서 원자가 전자를 핵 쪽으로 더 세게 당긴다.\\n(B) 염소는 전자가 들어 있는 전자 껍질이 하나 적어서 원자가 전자가 핵에 더 가깝다.\\n(C) 염소에는 중성자가 더 많고, 중성자가 원자가 전자를 핵 쪽으로 직접 당긴다.\\n(D) 염소는 양성자 수가 더 적어서 안쪽 전자가 원자가 전자를 더 잘 가린다.", "vocab": [["atomic radius", "원자 반지름"], ["effective nuclear charge", "유효 핵전하"], ["valence electrons", "원자가 전자"], ["shield", "가리다"]], "solution": "황(원자 번호 16)과 염소(원자 번호 17)의 원자가 전자는 모두 셋째 전자 껍질에 있다. 염소는 양성자가 하나 더 많고, 늘어난 전자는 같은 껍질에 들어가므로 다른 전자를 잘 가리지 못한다. 그래서 원자가 전자가 실제로 느끼는 핵의 전하인 유효 핵전하(effective nuclear charge)는 염소가 더 크다. 핵이 전자를 더 세게 당기므로 염소의 원자 반지름이 더 작다.", "strategy": "1. 두 원자의 원자가 전자가 같은 전자 껍질에 있는지 먼저 확인한다.\\n2. 껍질이 같으면 유효 핵전하를, 껍질이 다르면 핵과의 거리를 이유로 든다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'Assuming that \\(\\Delta H^{\\circ}\\) and \\(\\Delta S^{\\circ}\\) do not change with temperature, which of the following is closest to the value of \\(\\Delta G^{\\circ}\\) for the reaction at 1200. K?', '\\(\\mathrm{CaCO_3}(s)\\rightarrow \\mathrm{CaO}(s)+\\mathrm{CO_2}(g)\\)
For the decomposition of calcium carbonate represented above, \\(\\Delta H^{\\circ}=+178\\) kJ/mol and \\(\\Delta S^{\\circ}=+161\\) J/(mol K).', 'NONE', '["\\\\(-1.93\\\\times 10^5\\\\) kJ/mol", "-15 kJ/mol", "+29 kJ/mol", "+371 kJ/mol"]', 'B', 1, '정답 (B) -15 kJ/mol
근거: 1200. K
풀이: 깁스 자유 에너지(Gibbs free energy) 변화는 일정한 온도와 압력에서 반응이 열역학적으로 유리한지를 알려 주는 값이고, 음수이면 유리하다. \\(\\Delta G^{\\circ}=\\Delta H^{\\circ}-T\\Delta S^{\\circ}\\)로 구하는데, \\(\\Delta H^{\\circ}\\)는 kJ, \\(\\Delta S^{\\circ}\\)는 J로 주어졌으므로 단위를 맞추어야 한다. \\(\\Delta S^{\\circ}=161\\) J/(mol K) \\(=0.161\\) kJ/(mol K)이므로 \\(\\Delta G^{\\circ}=178-1200\\times 0.161=178-193=-15\\) kJ/mol이다.
오답 풀이
(A) 엔트로피 단위 J를 kJ로 바꾸지 않고 \\(178-1200\\times 161\\)로 셈한 값이다.
(C) 온도를 섭씨 927도로 바꾸어 넣어 \\(178-927\\times 0.161=29\\)로 셈한 값이다.
(D) 빼야 할 항을 더하여 \\(178+1200\\times 0.161=371\\)로 셈한 값이다.
[어휘] decomposition 분해', 16, '{"translation": "\\\\(\\\\mathrm{CaCO_3}(s)\\\\rightarrow \\\\mathrm{CaO}(s)+\\\\mathrm{CO_2}(g)\\\\)\\n위와 같은 탄산 칼슘의 분해 반응에서 \\\\(\\\\Delta H^{\\\\circ}=+178\\\\) kJ/mol, \\\\(\\\\Delta S^{\\\\circ}=+161\\\\) J/(mol K)이다.\\n\\\\(\\\\Delta H^{\\\\circ}\\\\)와 \\\\(\\\\Delta S^{\\\\circ}\\\\)가 온도에 따라 변하지 않는다고 할 때 1200. K에서 이 반응의 \\\\(\\\\Delta G^{\\\\circ}\\\\)에 가장 가까운 값은?\\n(A) \\\\(-1.93\\\\times 10^5\\\\) kJ/mol\\n(B) -15 kJ/mol\\n(C) +29 kJ/mol\\n(D) +371 kJ/mol", "vocab": [["decomposition", "분해"]], "solution": "깁스 자유 에너지(Gibbs free energy) 변화는 일정한 온도와 압력에서 반응이 열역학적으로 유리한지를 알려 주는 값이고, 음수이면 유리하다. \\\\(\\\\Delta G^{\\\\circ}=\\\\Delta H^{\\\\circ}-T\\\\Delta S^{\\\\circ}\\\\)로 구하는데, \\\\(\\\\Delta H^{\\\\circ}\\\\)는 kJ, \\\\(\\\\Delta S^{\\\\circ}\\\\)는 J로 주어졌으므로 단위를 맞추어야 한다. \\\\(\\\\Delta S^{\\\\circ}=161\\\\) J/(mol K) \\\\(=0.161\\\\) kJ/(mol K)이므로 \\\\(\\\\Delta G^{\\\\circ}=178-1200\\\\times 0.161=178-193=-15\\\\) kJ/mol이다.", "strategy": "1. 엔탈피와 엔트로피의 에너지 단위를 먼저 맞춘다.\\n2. 온도가 켈빈인지 확인하고 식의 부호대로 넣는다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'Based on the data in the table, which of the following is the rate law for the reaction?', '\\(2\\,\\mathrm{NO}(g)+2\\,\\mathrm{H_2}(g)\\rightarrow \\mathrm{N_2}(g)+2\\,\\mathrm{H_2O}(g)\\)
A student studies the reaction represented above at a constant high temperature. The initial rate of formation of nitrogen is measured in three trials, and the results are recorded in the table.
|Trial|\\([\\mathrm{NO}]\\) (M)|\\([\\mathrm{H_2}]\\) (M)|Initial rate (M/s)|
|1|0.0040|0.0030|\\(2.4\\times 10^{-5}\\)|
|2|0.0120|0.0030|\\(2.16\\times 10^{-4}\\)|
|3|0.0120|0.0060|\\(4.32\\times 10^{-4}\\)|', 'NONE', '["rate \\\\(=k[\\\\mathrm{NO}][\\\\mathrm{H_2}]\\\\)", "rate \\\\(=k[\\\\mathrm{NO}]^2[\\\\mathrm{H_2}]\\\\)", "rate \\\\(=k[\\\\mathrm{NO}]^2[\\\\mathrm{H_2}]^2\\\\)", "rate \\\\(=k[\\\\mathrm{NO}]^3[\\\\mathrm{H_2}]\\\\)"]', 'B', 1, '정답 (B) rate \\(=k[\\mathrm{NO}]^2[\\mathrm{H_2}]\\)
근거: initial rate
풀이: 반응 속도식(rate law)의 차수는 농도를 하나만 바꾼 두 실험을 비교해 정한다. 실험 1과 2에서 NO가 3배일 때 속도는 \\(2.16\\times 10^{-4}/2.4\\times 10^{-5}=9=3^2\\)배이므로 2차다. 실험 2와 3에서 \\(\\mathrm{H_2}\\)가 2배일 때 속도도 2배이므로 1차다.
오답 풀이
(A) NO 농도가 3배이면 속도도 3배일 것으로 보았지만 표에서는 9배가 된다.
(C) 반응식의 계수 2와 2를 그대로 차수로 옮긴 식이다. 수소에 대해 2차라면 실험 3의 속도는 실험 2의 4배여야 하지만 실제로는 2배다.
(D) 농도가 3배가 되었다는 배수 3을 그대로 차수로 적은 식이다. 3차라면 속도는 9배가 아니라 27배가 되어야 한다.
[어휘] rate law 반응 속도식, trials 실험(회차), Initial rate 초기 속도', 17, '{"translation": "\\\\(2\\\\,\\\\mathrm{NO}(g)+2\\\\,\\\\mathrm{H_2}(g)\\\\rightarrow \\\\mathrm{N_2}(g)+2\\\\,\\\\mathrm{H_2O}(g)\\\\)\\n학생이 온도를 높고 일정하게 유지하며 위 반응을 조사한다. 세 번의 실험에서 질소가 생기는 초기 속도를 재어 표에 적었다.\\n|실험|\\\\([\\\\mathrm{NO}]\\\\) (M)|\\\\([\\\\mathrm{H_2}]\\\\) (M)|초기 속도 (M/s)|\\n|1|0.0040|0.0030|\\\\(2.4\\\\times 10^{-5}\\\\)|\\n|2|0.0120|0.0030|\\\\(2.16\\\\times 10^{-4}\\\\)|\\n|3|0.0120|0.0060|\\\\(4.32\\\\times 10^{-4}\\\\)|\\n표의 자료를 바탕으로 할 때 이 반응의 반응 속도식은?\\n(A) 속도 \\\\(=k[\\\\mathrm{NO}][\\\\mathrm{H_2}]\\\\)\\n(B) 속도 \\\\(=k[\\\\mathrm{NO}]^2[\\\\mathrm{H_2}]\\\\)\\n(C) 속도 \\\\(=k[\\\\mathrm{NO}]^2[\\\\mathrm{H_2}]^2\\\\)\\n(D) 속도 \\\\(=k[\\\\mathrm{NO}]^3[\\\\mathrm{H_2}]\\\\)", "vocab": [["rate law", "반응 속도식"], ["trials", "실험(회차)"], ["Initial rate", "초기 속도"]], "solution": "반응 속도식(rate law)의 차수는 농도를 하나만 바꾼 두 실험을 비교해 정한다. 실험 1과 2에서 NO가 3배일 때 속도는 \\\\(2.16\\\\times 10^{-4}/2.4\\\\times 10^{-5}=9=3^2\\\\)배이므로 2차다. 실험 2와 3에서 \\\\(\\\\mathrm{H_2}\\\\)가 2배일 때 속도도 2배이므로 1차다.", "strategy": "1. 한 물질의 농도만 다른 두 실험을 고른다.\\n2. 농도의 배수를 몇 제곱해야 속도의 배수가 되는지 찾는다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'The student wants to confirm the order of the reaction with respect to \\(\\mathrm{H_2}\\) by running one more trial and comparing it with trial 1 only. Which of the following sets of initial concentrations is best for the new trial?', '\\(2\\,\\mathrm{NO}(g)+2\\,\\mathrm{H_2}(g)\\rightarrow \\mathrm{N_2}(g)+2\\,\\mathrm{H_2O}(g)\\)
A student studies the reaction represented above at a constant high temperature. The initial rate of formation of nitrogen is measured in three trials, and the results are recorded in the table.
|Trial|\\([\\mathrm{NO}]\\) (M)|\\([\\mathrm{H_2}]\\) (M)|Initial rate (M/s)|
|1|0.0040|0.0030|\\(2.4\\times 10^{-5}\\)|
|2|0.0120|0.0030|\\(2.16\\times 10^{-4}\\)|
|3|0.0120|0.0060|\\(4.32\\times 10^{-4}\\)|', 'NONE', '["\\\\([\\\\mathrm{NO}]=0.0080\\\\) M and \\\\([\\\\mathrm{H_2}]=0.0030\\\\) M", "\\\\([\\\\mathrm{NO}]=0.0120\\\\) M and \\\\([\\\\mathrm{H_2}]=0.0090\\\\) M", "\\\\([\\\\mathrm{NO}]=0.0040\\\\) M and \\\\([\\\\mathrm{H_2}]=0.0090\\\\) M", "\\\\([\\\\mathrm{NO}]=0.0040\\\\) M and \\\\([\\\\mathrm{H_2}]=0.0030\\\\) M"]', 'C', 1, '정답 (C) \\([\\mathrm{NO}]=0.0040\\) M and \\([\\mathrm{H_2}]=0.0090\\) M
근거: comparing it with trial 1 only
풀이: 한 물질의 반응 차수를 알려면 그 물질의 농도만 바꾸고 다른 물질의 농도와 온도는 그대로 두어야 한다. 실험 1과만 비교하므로 NO의 농도는 실험 1과 같은 0.0040 M로 두고, \\(\\mathrm{H_2}\\)의 농도만 0.0030 M에서 0.0090 M로 3배로 바꾼다. 그러면 속도가 달라진 까닭은 \\(\\mathrm{H_2}\\)뿐이고, 속도가 3배가 되면 1차임을 확인할 수 있다.
오답 풀이
(A) 실험 1과 비교하면 수소의 농도는 그대로이고 NO의 농도만 2배다. 이 실험으로는 수소가 아니라 NO의 차수를 알게 된다.
(B) 두 농도가 모두 3배가 되므로 속도가 달라져도 어느 물질 때문인지 나누어 말할 수 없다.
(D) 실험 1과 똑같은 조건이므로 재현성은 볼 수 있지만 수소의 영향은 드러나지 않는다.
[어휘] order of the reaction 반응 차수, with respect to ~에 대한', 18, '{"translation": "학생이 실험을 한 번 더 하고 실험 1과만 비교해 \\\\(\\\\mathrm{H_2}\\\\)에 대한 반응 차수를 확인하려 한다. 새 실험의 초기 농도로 가장 알맞은 것은?\\n(A) \\\\([\\\\mathrm{NO}]=0.0080\\\\) M, \\\\([\\\\mathrm{H_2}]=0.0030\\\\) M\\n(B) \\\\([\\\\mathrm{NO}]=0.0120\\\\) M, \\\\([\\\\mathrm{H_2}]=0.0090\\\\) M\\n(C) \\\\([\\\\mathrm{NO}]=0.0040\\\\) M, \\\\([\\\\mathrm{H_2}]=0.0090\\\\) M\\n(D) \\\\([\\\\mathrm{NO}]=0.0040\\\\) M, \\\\([\\\\mathrm{H_2}]=0.0030\\\\) M", "vocab": [["order of the reaction", "반응 차수"], ["with respect to", "~에 대한"]], "solution": "한 물질의 반응 차수를 알려면 그 물질의 농도만 바꾸고 다른 물질의 농도와 온도는 그대로 두어야 한다. 실험 1과만 비교하므로 NO의 농도는 실험 1과 같은 0.0040 M로 두고, \\\\(\\\\mathrm{H_2}\\\\)의 농도만 0.0030 M에서 0.0090 M로 3배로 바꾼다. 그러면 속도가 달라진 까닭은 \\\\(\\\\mathrm{H_2}\\\\)뿐이고, 속도가 3배가 되면 1차임을 확인할 수 있다.", "strategy": "1. 비교할 기준 실험의 농도를 먼저 적는다.\\n2. 알고 싶은 물질의 농도만 달라졌는지 하나씩 대조한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'Based on the graph, at approximately what internuclear distance is the diatomic molecule most stable?', 'The graph shows the potential energy of a pair of atoms as a function of the distance between their nuclei. The potential energy is defined as zero when the atoms are completely separated.

[[img:/testprep/img/ap_chem01_19.svg]]', 'NONE', '["80 pm", "120 pm", "240 pm", "300 pm"]', 'B', 1, '정답 (B) 120 pm
근거: most stable
풀이: 퍼텐셜 에너지가 낮을수록 두 원자는 안정하다. 그래프에서 에너지가 가장 낮은 점의 세로축 값은 약 -200 kJ/mol이고, 그 점에서 가로축까지 내려가 읽으면 핵 사이 거리는 약 120 pm이다. 이 거리에서 두 원자 사이의 인력과 반발력이 균형을 이루며, 이 거리를 결합 길이라고 한다.
오답 풀이
(A) 곡선이 에너지 0을 지나는 거리다. 두 원자가 떨어져 있을 때와 에너지가 같으므로 안정한 상태가 아니다.
(C) 120 pm을 원자 반지름으로 여겨 두 배로 한 값이다. 가로축은 이미 두 핵 사이의 거리이므로 두 배로 할 필요가 없다.
(D) 그래프에서 두 원자가 가장 멀리 떨어진 곳이다. 이때 에너지는 0에 가까워 두 원자가 거의 결합하지 않은 상태다.
[어휘] internuclear distance 핵 사이 거리, potential energy 퍼텐셜 에너지, stable 안정한', 19, '{"translation": "그래프는 두 원자의 퍼텐셜 에너지를 두 핵 사이의 거리에 따라 나타낸 것이다. 두 원자가 완전히 떨어져 있을 때의 퍼텐셜 에너지를 0으로 둔다. 가로축은 거리(pm), 세로축은 에너지(kJ/mol)다.\\n그래프를 바탕으로 할 때 이 이원자 분자가 가장 안정한 때의 핵 사이 거리에 가장 가까운 값은?\\n(A) 80 pm\\n(B) 120 pm\\n(C) 240 pm\\n(D) 300 pm", "vocab": [["internuclear distance", "핵 사이 거리"], ["potential energy", "퍼텐셜 에너지"], ["stable", "안정한"]], "solution": "퍼텐셜 에너지가 낮을수록 두 원자는 안정하다. 그래프에서 에너지가 가장 낮은 점의 세로축 값은 약 -200 kJ/mol이고, 그 점에서 가로축까지 내려가 읽으면 핵 사이 거리는 약 120 pm이다. 이 거리에서 두 원자 사이의 인력과 반발력이 균형을 이루며, 이 거리를 결합 길이라고 한다.", "strategy": "1. 퍼텐셜 에너지 곡선에서 가장 낮은 점을 찾는다.\\n2. 그 점의 가로축 값은 결합 길이, 세로축 값의 크기는 결합을 끊는 데 드는 에너지로 읽는다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'As the internuclear distance decreases from 120 pm to 70 pm, the potential energy increases sharply. Which of the following best explains this part of the graph?', 'The graph shows the potential energy of a pair of atoms as a function of the distance between their nuclei. The potential energy is defined as zero when the atoms are completely separated.

[[img:/testprep/img/ap_chem01_20.svg]]', 'NONE', '["The nuclei lose positive charge as they approach each other.", "All electrostatic interactions between the atoms vanish at short distances.", "The net attraction between the atoms becomes stronger at short distances.", "Repulsions between the atoms are greater than attractions at short distances."]', 'D', 1, '정답 (D) Repulsions between the atoms are greater than attractions at short distances.
근거: potential energy increases sharply
풀이: 두 원자 사이에는 한 원자의 핵과 다른 원자의 전자가 당기는 인력, 그리고 핵끼리와 전자끼리 밀어내는 반발력이 함께 작용한다. 에너지가 가장 낮은 120 pm에서는 두 힘이 균형을 이룬다. 그보다 가까워지면 반발력이 인력보다 훨씬 커진다. 밀어내는 힘을 거슬러 두 원자를 더 가까이 옮기려면 에너지가 들어가므로 퍼텐셜 에너지가 가파르게 커진다.
오답 풀이
(A) 핵의 양전하는 양성자 수로 정해진다. 두 핵이 가까워진다고 양성자가 없어지지는 않는다.
(B) 상호 작용이 모두 사라지면 거리가 바뀌어도 에너지가 달라지지 않아 곡선이 수평이 되어야 한다.
(C) 서로 당기는 두 원자가 가까워지면 퍼텐셜 에너지는 작아진다. 에너지가 커지는 구간은 인력이 아니라 반발력으로 설명한다.
[어휘] Repulsions 반발력, attractions 인력, electrostatic interactions 정전기적 상호 작용', 20, '{"translation": "핵 사이 거리가 120 pm에서 70 pm로 줄어들 때 퍼텐셜 에너지가 급격히 커진다. 그래프의 이 부분을 가장 잘 설명한 것은?\\n(A) 두 핵은 서로 가까워지면서 양전하를 잃는다.\\n(B) 짧은 거리에서는 두 원자 사이의 정전기적 상호 작용이 모두 사라진다.\\n(C) 짧은 거리에서는 두 원자 사이의 알짜 인력이 더 강해진다.\\n(D) 짧은 거리에서는 두 원자 사이의 반발력이 인력보다 크다.", "vocab": [["Repulsions", "반발력"], ["attractions", "인력"], ["electrostatic interactions", "정전기적 상호 작용"]], "solution": "두 원자 사이에는 한 원자의 핵과 다른 원자의 전자가 당기는 인력, 그리고 핵끼리와 전자끼리 밀어내는 반발력이 함께 작용한다. 에너지가 가장 낮은 120 pm에서는 두 힘이 균형을 이룬다. 그보다 가까워지면 반발력이 인력보다 훨씬 커진다. 밀어내는 힘을 거슬러 두 원자를 더 가까이 옮기려면 에너지가 들어가므로 퍼텐셜 에너지가 가파르게 커진다.", "strategy": "1. 묻는 구간이 에너지가 가장 낮은 점의 왼쪽인지 오른쪽인지 확인한다.\\n2. 가장 낮은 점보다 가까우면 반발력이, 멀면 인력이 더 크다는 점으로 판단한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'Based on the information in the table, which of the following is closest to the enthalpy change for the reaction?', '\\(\\mathrm{C_2H_4}(g)+\\mathrm{HCl}(g)\\rightarrow \\mathrm{C_2H_5Cl}(g)\\)
In the reaction represented above, the double bond in ethene is converted to a single bond as HCl adds to the molecule. Average bond enthalpies are given in the table.
|Bond|\\(\\mathrm{C{-}C}\\)|\\(\\mathrm{C{=}C}\\)|\\(\\mathrm{C{-}H}\\)|\\(\\mathrm{C{-}Cl}\\)|\\(\\mathrm{H{-}Cl}\\)|
|Average bond enthalpy (kJ/mol)|348|614|413|328|431|', 'NONE', '["-310 kJ/mol", "-44 kJ/mol", "+44 kJ/mol", "+304 kJ/mol"]', 'B', 1, '정답 (B) -44 kJ/mol
근거: double bond in ethene is converted to a single bond
풀이: 결합 엔탈피(bond enthalpy)는 기체 상태의 결합 1몰을 끊는 데 드는 에너지다. 끊는 결합은 C=C와 H-Cl로 \\(614+431=1045\\) kJ, 생기는 결합은 C-C, C-H, C-Cl로 \\(348+413+328=1089\\) kJ이다. \\(\\Delta H=1045-1089=-44\\) kJ/mol이다.
오답 풀이
(A) 이중 결합이 단일 결합으로 바뀐 것을 빠뜨리고 \\(431-413-328=-310\\)으로 셈한 값이다.
(C) 생기는 결합에서 끊는 결합을 빼서 \\(1089-1045=44\\)로 부호가 반대로 된 값이다.
(D) 남는 C-C 단일 결합을 생기는 결합에 넣지 않아 \\(1045-413-328=304\\)로 셈한 값이다.
[어휘] bond enthalpy 결합 엔탈피, double bond 이중 결합', 21, '{"translation": "\\\\(\\\\mathrm{C_2H_4}(g)+\\\\mathrm{HCl}(g)\\\\rightarrow \\\\mathrm{C_2H_5Cl}(g)\\\\)\\n위 반응에서는 HCl이 에텐 분자에 첨가되면서 이중 결합이 단일 결합으로 바뀐다. 평균 결합 엔탈피는 표와 같다.\\n|결합|\\\\(\\\\mathrm{C{-}C}\\\\)|\\\\(\\\\mathrm{C{=}C}\\\\)|\\\\(\\\\mathrm{C{-}H}\\\\)|\\\\(\\\\mathrm{C{-}Cl}\\\\)|\\\\(\\\\mathrm{H{-}Cl}\\\\)|\\n|평균 결합 엔탈피 (kJ/mol)|348|614|413|328|431|\\n표의 정보를 바탕으로 할 때 이 반응의 엔탈피 변화에 가장 가까운 값은?\\n(A) -310 kJ/mol\\n(B) -44 kJ/mol\\n(C) +44 kJ/mol\\n(D) +304 kJ/mol", "vocab": [["bond enthalpy", "결합 엔탈피"], ["double bond", "이중 결합"]], "solution": "결합 엔탈피(bond enthalpy)는 기체 상태의 결합 1몰을 끊는 데 드는 에너지다. 끊는 결합은 C=C와 H-Cl로 \\\\(614+431=1045\\\\) kJ, 생기는 결합은 C-C, C-H, C-Cl로 \\\\(348+413+328=1089\\\\) kJ이다. \\\\(\\\\Delta H=1045-1089=-44\\\\) kJ/mol이다.", "strategy": "1. 반응 전후의 구조를 그려 달라진 결합만 표시한다.\\n2. 끊는 결합의 합에서 생기는 결합의 합을 뺀다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'What is the value of \\(K_c\\) for the reaction at this temperature?', '\\(\\mathrm{SO_2Cl_2}(g)\\rightleftharpoons \\mathrm{SO_2}(g)+\\mathrm{Cl_2}(g)\\)
A 0.0500 mol sample of \\(\\mathrm{SO_2Cl_2}(g)\\) is placed in a previously evacuated, rigid 0.500 L container and heated. When the system represented above reaches equilibrium at a certain temperature, the container holds 0.0400 mol of \\(\\mathrm{Cl_2}(g)\\).', 'NONE', '["0.0064", "0.064", "0.16", "0.32"]', 'D', 1, '정답 (D) 0.32
근거: reaches equilibrium
풀이: 반응식의 계수가 모두 1이므로 \\(\\mathrm{Cl_2}\\)가 0.0400 mol 생기면 \\(\\mathrm{SO_2}\\)도 0.0400 mol 생기고, \\(\\mathrm{SO_2Cl_2}\\)는 \\(0.0500-0.0400=0.0100\\) mol 남는다. \\(K_c\\)에는 몰 농도를 넣어야 하므로 각각 부피 0.500 L로 나누면 \\([\\mathrm{SO_2}]=[\\mathrm{Cl_2}]=0.0800\\) M, \\([\\mathrm{SO_2Cl_2}]=0.0200\\) M이다. 따라서 \\(K_c=[\\mathrm{SO_2}][\\mathrm{Cl_2}]/[\\mathrm{SO_2Cl_2}]=0.0800^2/0.0200=0.32\\)이다.
오답 풀이
(A) 두 생성물의 농도만 곱하고 남은 반응물의 농도 0.0200 M로 나누지 않은 값이다.
(B) 분모에 평형 농도 대신 처음 농도 0.100 M를 넣어 \\(0.0800^2/0.100\\)으로 셈한 값이다.
(C) 부피로 나누지 않고 몰수를 그대로 넣어 \\(0.0400^2/0.0100\\)으로 셈한 값이다.
[어휘] evacuated 진공으로 만든', 22, '{"translation": "\\\\(\\\\mathrm{SO_2Cl_2}(g)\\\\rightleftharpoons \\\\mathrm{SO_2}(g)+\\\\mathrm{Cl_2}(g)\\\\)\\n진공으로 만든, 부피가 변하지 않는 0.500 L 용기에 \\\\(\\\\mathrm{SO_2Cl_2}(g)\\\\) 0.0500 mol을 넣고 가열한다. 어떤 온도에서 위 반응이 평형에 이르렀을 때 용기에는 \\\\(\\\\mathrm{Cl_2}(g)\\\\)가 0.0400 mol 있다.\\n이 온도에서 반응의 \\\\(K_c\\\\) 값은?\\n(A) 0.0064\\n(B) 0.064\\n(C) 0.16\\n(D) 0.32", "vocab": [["evacuated", "진공으로 만든"]], "solution": "반응식의 계수가 모두 1이므로 \\\\(\\\\mathrm{Cl_2}\\\\)가 0.0400 mol 생기면 \\\\(\\\\mathrm{SO_2}\\\\)도 0.0400 mol 생기고, \\\\(\\\\mathrm{SO_2Cl_2}\\\\)는 \\\\(0.0500-0.0400=0.0100\\\\) mol 남는다. \\\\(K_c\\\\)에는 몰 농도를 넣어야 하므로 각각 부피 0.500 L로 나누면 \\\\([\\\\mathrm{SO_2}]=[\\\\mathrm{Cl_2}]=0.0800\\\\) M, \\\\([\\\\mathrm{SO_2Cl_2}]=0.0200\\\\) M이다. 따라서 \\\\(K_c=[\\\\mathrm{SO_2}][\\\\mathrm{Cl_2}]/[\\\\mathrm{SO_2Cl_2}]=0.0800^2/0.0200=0.32\\\\)이다.", "strategy": "1. 처음, 변화, 평형의 양을 한 줄씩 표로 적는다.\\n2. 몰수를 부피로 나눈 뒤 평형식에 넣는다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'Separate samples of \\(\\mathrm{Ne}(g)\\) and \\(\\mathrm{Ar}(g)\\) are at the same temperature, and both gases behave ideally. Which of the following correctly compares the atoms in the two samples?', NULL, 'NONE', '["Neon has a higher average speed but equal average kinetic energy.", "Both have equal average speeds because temperatures match.", "Argon has greater average kinetic energy because it is heavier.", "Argon atoms have a higher root-mean-square speed because a greater mass requires a higher speed for the same kinetic energy."]', 'A', 1, '정답 (A) Neon has a higher average speed but equal average kinetic energy.
근거: same temperature
풀이: 기체 입자의 평균 운동 에너지는 절대 온도에 비례한다. 두 시료의 온도가 같으므로 평균 운동 에너지도 같다. 운동 에너지는 \\(\\frac{1}{2}mv^2\\)이므로 에너지가 같을 때 질량이 작은 네온이 평균적으로 더 빠르게 움직인다.
오답 풀이
(B) 온도가 같을 때 같은 것은 평균 운동 에너지다. 원자의 질량이 다르므로 속력은 같지 않다.
(C) 이상 기체에서 입자 하나의 평균 운동 에너지는 온도만으로 정해지며 질량과 관계없다.
(D) 같은 운동 에너지를 가지려면 질량이 큰 원자는 오히려 더 느려야 한다. 질량과 속력의 관계를 거꾸로 본 것이다.
[어휘] root-mean-square speed 제곱평균제곱근 속력, behave ideally 이상 기체처럼 행동하다, average kinetic energy 평균 운동 에너지', 23, '{"translation": "\\\\(\\\\mathrm{Ne}(g)\\\\)와 \\\\(\\\\mathrm{Ar}(g)\\\\) 시료가 따로 있으며, 온도가 같고 두 기체 모두 이상 기체처럼 행동한다. 두 시료의 원자를 옳게 비교한 것은?\\n(A) 네온은 평균 속력이 더 크고 평균 운동 에너지는 같다.\\n(B) 온도가 같으므로 평균 속력도 같다.\\n(C) 아르곤은 무거우므로 평균 운동 에너지가 더 크다.\\n(D) 질량이 크면 같은 운동 에너지를 갖는 데 더 큰 속력이 필요하므로 아르곤 원자의 제곱평균제곱근 속력이 더 크다.", "vocab": [["root-mean-square speed", "제곱평균제곱근 속력"], ["behave ideally", "이상 기체처럼 행동하다"], ["average kinetic energy", "평균 운동 에너지"]], "solution": "기체 입자의 평균 운동 에너지는 절대 온도에 비례한다. 두 시료의 온도가 같으므로 평균 운동 에너지도 같다. 운동 에너지는 \\\\(\\\\frac{1}{2}mv^2\\\\)이므로 에너지가 같을 때 질량이 작은 네온이 평균적으로 더 빠르게 움직인다.", "strategy": "1. 온도가 같으면 기체의 종류와 관계없이 평균 운동 에너지가 같다는 점을 먼저 적는다.\\n2. 운동 에너지 식에 질량을 넣어 가벼운 입자와 무거운 입자의 속력을 비교한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'In aqueous solution, chlorous acid, \\(\\mathrm{HClO_2}\\), is a stronger acid than hypochlorous acid, \\(\\mathrm{HClO}\\). Which of the following provides the best justification for this observation?', NULL, 'NONE', '["The additional oxygen atom stabilizes the conjugate base by helping to spread out its negative charge.", "The additional oxygen atom supplies a second hydrogen atom that can ionize.", "Additional oxygen atoms always make the conjugate base better at accepting a proton.", "An acid with a larger molar mass is always stronger in aqueous solution."]', 'A', 1, '정답 (A) The additional oxygen atom stabilizes the conjugate base by helping to spread out its negative charge.
근거: is a stronger acid than hypochlorous acid
풀이: 산은 양성자를 내놓고 짝염기가 되므로, 짝염기가 안정할수록 양성자를 잘 내놓는 강한 산이다. \\(\\mathrm{HClO_2}\\)의 짝염기 \\(\\mathrm{ClO_2^{-}}\\)는 산소가 두 개여서 음전하가 두 산소에 나뉘어 퍼진다. \\(\\mathrm{HClO}\\)의 짝염기 \\(\\mathrm{ClO^{-}}\\)는 산소가 하나뿐이어서 음전하가 한곳에 몰린다. 또 전기 음성도가 큰 산소가 하나 더 있으면 O-H 결합의 전자를 더 끌어당겨 양성자가 쉽게 떨어진다. 그래서 \\(\\mathrm{HClO_2}\\)가 더 강한 산이다.
오답 풀이
(B) 두 산의 화학식에는 수소가 모두 하나뿐이다. 산소가 하나 더 있다고 이온화할 수소가 늘지는 않는다.
(C) 짝염기가 양성자를 잘 받으면 산은 양성자를 잘 내놓지 않으므로 약한 산이 된다. 관찰과 반대되는 근거다.
(D) 산의 세기는 몰 질량으로 정해지지 않는다. 예를 들어 \\(\\mathrm{HI}\\)보다 가벼운 \\(\\mathrm{HNO_3}\\)도 강산이고, 더 무거운 약산도 많다.
[어휘] conjugate base 짝염기, stabilizes 안정하게 하다, ionize 이온화하다', 24, '{"translation": "수용액에서 아염소산 \\\\(\\\\mathrm{HClO_2}\\\\)는 하이포아염소산 \\\\(\\\\mathrm{HClO}\\\\)보다 강한 산이다. 이 관찰의 근거로 가장 알맞은 것은?\\n(A) 하나 더 있는 산소 원자가 짝염기의 음전하를 퍼뜨려 짝염기를 안정하게 한다.\\n(B) 하나 더 있는 산소 원자가 이온화할 수 있는 수소 원자를 하나 더 제공한다.\\n(C) 산소 원자가 더 있으면 짝염기는 언제나 양성자를 더 잘 받는다.\\n(D) 몰 질량이 더 큰 산은 수용액에서 언제나 더 강하다.", "vocab": [["conjugate base", "짝염기"], ["stabilizes", "안정하게 하다"], ["ionize", "이온화하다"]], "solution": "산은 양성자를 내놓고 짝염기가 되므로, 짝염기가 안정할수록 양성자를 잘 내놓는 강한 산이다. \\\\(\\\\mathrm{HClO_2}\\\\)의 짝염기 \\\\(\\\\mathrm{ClO_2^{-}}\\\\)는 산소가 두 개여서 음전하가 두 산소에 나뉘어 퍼진다. \\\\(\\\\mathrm{HClO}\\\\)의 짝염기 \\\\(\\\\mathrm{ClO^{-}}\\\\)는 산소가 하나뿐이어서 음전하가 한곳에 몰린다. 또 전기 음성도가 큰 산소가 하나 더 있으면 O-H 결합의 전자를 더 끌어당겨 양성자가 쉽게 떨어진다. 그래서 \\\\(\\\\mathrm{HClO_2}\\\\)가 더 강한 산이다.", "strategy": "1. 두 산에서 양성자를 하나씩 떼어 낸 짝염기를 적는다.\\n2. 음전하가 더 많은 원자에 퍼져 안정한 짝염기 쪽이 더 강한 산이라고 판단한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'Based on the standard reduction potentials in the table, what is the standard cell potential, \\(E^{\\circ}_{cell}\\)?', 'A student constructs a galvanic cell at 25°C. One half-cell contains an iron electrode in 1.0 M \\(\\mathrm{Fe(NO_3)_2}(aq)\\), and the other contains a copper electrode in 1.0 M \\(\\mathrm{Cu(NO_3)_2}(aq)\\). The half-cells are connected by a wire and a salt bridge containing \\(\\mathrm{KNO_3}(aq)\\).
|Half-reaction|\\(E^{\\circ}\\) (V)|
|\\(\\mathrm{Cu^{2+}}(aq)+2e^-\\rightarrow \\mathrm{Cu}(s)\\)|+0.34|
|\\(\\mathrm{Fe^{2+}}(aq)+2e^-\\rightarrow \\mathrm{Fe}(s)\\)|-0.44|', 'NONE', '["-0.78 V", "+0.10 V", "+0.78 V", "+1.56 V"]', 'C', 1, '정답 (C) +0.78 V
근거: standard reduction potentials
풀이: 갈바니 전지(galvanic cell)에서는 표준 환원 전위가 큰 쪽이 환원된다. 구리 이온이 환원되고 철이 산화되므로 \\(E^{\\circ}_{cell}=0.34-(-0.44)=+0.78\\) V이다. 갈바니 전지의 반응은 자발적으로 일어나므로 값이 양수여야 한다.
오답 풀이
(A) 철이 환원되고 구리가 산화된다고 보아 \\(-0.44-0.34=-0.78\\)로 뺀 값이다.
(B) 두 전위의 부호를 보지 않고 크기의 차 \\(0.44-0.34=0.10\\)을 구한 값이다. 철의 전위는 음수이므로 빼면 더하는 셈이 된다.
(D) 전자가 2개 오간다는 까닭으로 0.78에 2를 곱했지만 전위에는 계수를 곱하지 않는다.
[어휘] galvanic cell 갈바니 전지, salt bridge 염다리', 25, '{"translation": "학생이 25°C에서 갈바니 전지를 만든다. 한쪽 반쪽 전지에는 1.0 M \\\\(\\\\mathrm{Fe(NO_3)_2}(aq)\\\\)에 담근 철 전극이, 다른 쪽에는 1.0 M \\\\(\\\\mathrm{Cu(NO_3)_2}(aq)\\\\)에 담근 구리 전극이 있다. 두 반쪽 전지는 도선과 \\\\(\\\\mathrm{KNO_3}(aq)\\\\)이 든 염다리로 이어져 있다.\\n|반쪽 반응|\\\\(E^{\\\\circ}\\\\) (V)|\\n|\\\\(\\\\mathrm{Cu^{2+}}(aq)+2e^-\\\\rightarrow \\\\mathrm{Cu}(s)\\\\)|+0.34|\\n|\\\\(\\\\mathrm{Fe^{2+}}(aq)+2e^-\\\\rightarrow \\\\mathrm{Fe}(s)\\\\)|-0.44|\\n표의 표준 환원 전위를 바탕으로 할 때 표준 전지 전위 \\\\(E^{\\\\circ}_{cell}\\\\)은?\\n(A) -0.78 V\\n(B) +0.10 V\\n(C) +0.78 V\\n(D) +1.56 V", "vocab": [["galvanic cell", "갈바니 전지"], ["salt bridge", "염다리"]], "solution": "갈바니 전지(galvanic cell)에서는 표준 환원 전위가 큰 쪽이 환원된다. 구리 이온이 환원되고 철이 산화되므로 \\\\(E^{\\\\circ}_{cell}=0.34-(-0.44)=+0.78\\\\) V이다. 갈바니 전지의 반응은 자발적으로 일어나므로 값이 양수여야 한다.", "strategy": "1. 환원 전위가 큰 반쪽 반응을 환원 쪽으로 정한다.\\n2. 환원 쪽에서 산화 쪽을 빼고 계수는 곱하지 않는다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'Which of the following best describes the changes that take place at the electrodes as the cell operates?', 'A student constructs a galvanic cell at 25°C. One half-cell contains an iron electrode in 1.0 M \\(\\mathrm{Fe(NO_3)_2}(aq)\\), and the other contains a copper electrode in 1.0 M \\(\\mathrm{Cu(NO_3)_2}(aq)\\). The half-cells are connected by a wire and a salt bridge containing \\(\\mathrm{KNO_3}(aq)\\).
|Half-reaction|\\(E^{\\circ}\\) (V)|
|\\(\\mathrm{Cu^{2+}}(aq)+2e^-\\rightarrow \\mathrm{Cu}(s)\\)|+0.34|
|\\(\\mathrm{Fe^{2+}}(aq)+2e^-\\rightarrow \\mathrm{Fe}(s)\\)|-0.44|', 'NONE', '["The iron electrode gains mass as \\\\(\\\\mathrm{Fe^{2+}}\\\\) ions are reduced, and the copper electrode loses mass as Cu atoms are oxidized.", "Both electrodes gain mass as electrons flow into them through the salt bridge.", "The iron electrode loses mass as Fe atoms are oxidized, and the copper electrode gains mass as \\\\(\\\\mathrm{Cu^{2+}}\\\\) ions are reduced.", "Both electrodes lose mass as metal atoms at each electrode are oxidized to ions."]', 'C', 1, '정답 (C) The iron electrode loses mass as Fe atoms are oxidized, and the copper electrode gains mass as \\(\\mathrm{Cu^{2+}}\\) ions are reduced.
근거: electrodes as the cell operates
풀이: 환원 전위는 구리가 +0.34 V, 철이 -0.44 V로 구리가 더 크므로, \\(\\mathrm{Cu^{2+}}\\)이 전자를 받아 구리 전극 표면에 구리로 석출된다. 철은 전자를 잃고 \\(\\mathrm{Fe^{2+}}\\)이 되어 용액으로 녹아 나간다. 따라서 철 전극의 질량은 줄고 구리 전극의 질량은 늘어난다. 전자는 도선을 따라 철에서 구리로 흐르고, 염다리에서는 전자가 아니라 이온이 움직인다.
오답 풀이
(A) 산화되는 금속을 거꾸로 고른 설명이다. 이 방향이면 전지 전위가 음수가 되므로 반응이 자발적으로 일어나지 않는다.
(B) 전자는 도선을 지나며, 염다리에서 움직이는 것은 칼륨 이온과 질산 이온이다.
(D) 한 전극에서 산화가 일어나 전자를 내놓으면 다른 전극에서는 그 전자를 받는 환원이 일어나야 한다. 두 전극이 모두 산화될 수는 없다.
[어휘] electrode 전극, oxidized 산화된, reduced 환원된', 26, '{"translation": "전지가 작동할 때 전극에서 일어나는 변화를 가장 잘 설명한 것은?\\n(A) \\\\(\\\\mathrm{Fe^{2+}}\\\\) 이온이 환원되어 철 전극의 질량이 늘고, 구리 원자가 산화되어 구리 전극의 질량이 준다.\\n(B) 전자가 염다리를 지나 들어오므로 두 전극의 질량이 모두 는다.\\n(C) 철 원자가 산화되어 철 전극의 질량이 줄고, \\\\(\\\\mathrm{Cu^{2+}}\\\\) 이온이 환원되어 구리 전극의 질량이 는다.\\n(D) 두 전극에서 모두 금속 원자가 이온으로 산화되어 질량이 준다.", "vocab": [["electrode", "전극"], ["oxidized", "산화된"], ["reduced", "환원된"]], "solution": "환원 전위는 구리가 +0.34 V, 철이 -0.44 V로 구리가 더 크므로, \\\\(\\\\mathrm{Cu^{2+}}\\\\)이 전자를 받아 구리 전극 표면에 구리로 석출된다. 철은 전자를 잃고 \\\\(\\\\mathrm{Fe^{2+}}\\\\)이 되어 용액으로 녹아 나간다. 따라서 철 전극의 질량은 줄고 구리 전극의 질량은 늘어난다. 전자는 도선을 따라 철에서 구리로 흐르고, 염다리에서는 전자가 아니라 이온이 움직인다.", "strategy": "1. 두 환원 전위를 비교해 산화되는 금속을 정한다.\\n2. 고체에서 이온이 나오는지, 이온이 고체가 되는지로 질량 변화를 판단한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'The simplified photoelectron spectrum of a neutral atom of a period 2 element is shown. The peaks have equal widths, and the height of each peak is proportional to the number of electrons in the corresponding subshell. The binding-energy axis is not drawn to scale. What is the valence electron configuration of the element?', '[[img:/testprep/img/ap_chem01_27.svg]]', 'NONE', '["\\\\(2s^2 2p^5\\\\)", "\\\\(2s^2 2p^2\\\\)", "\\\\(2s^2 2p^4\\\\)", "\\\\(2s^2 2p^3\\\\)"]', 'D', 1, '정답 (D) \\(2s^2 2p^3\\)
근거: height of each peak is proportional to the number of electrons
풀이: 광전자 스펙트럼(photoelectron spectrum)은 원자에서 전자를 떼어 내는 데 드는 에너지, 곧 결합 에너지를 부껍질마다 봉우리로 나타낸 것이다. 핵에 가까운 전자일수록 결합 에너지가 크다. 결합 에너지가 가장 큰 9의 봉우리는 \\(1s\\), 2의 봉우리는 \\(2s\\), 1의 봉우리는 \\(2p\\)다. 높이가 차례로 2, 2, 3이므로 전자 배치는 \\(1s^2 2s^2 2p^3\\)이고 이 원소는 질소다. 원자가 전자는 둘째 껍질에 있는 \\(2s^2 2p^3\\)이다.
오답 풀이
(A) 둘째 껍질의 전자 수 \\(2+3=5\\)를 모두 \\(2p\\)의 전자 수로 적은 것이다. 이 가운데 2개는 \\(2s\\)에 있다.
(B) 높이가 2인 봉우리를 \\(2p\\)로 본 것이다. 결합 에너지가 가장 작은 \\(2p\\) 봉우리의 높이는 3이다.
(C) 높이가 2인 두 봉우리를 더해 \\(2p\\) 전자를 4개로 본 것이다. 그 두 봉우리는 \\(1s\\)와 \\(2s\\)다.
[어휘] photoelectron spectrum 광전자 스펙트럼, valence electron configuration 원자가 전자 배치, subshell 부껍질', 27, '{"translation": "그림은 2주기 원소의 중성 원자에 대한 광전자 스펙트럼을 단순하게 나타낸 것이다. 봉우리의 폭은 모두 같고, 각 봉우리의 높이는 해당하는 부껍질에 든 전자 수에 비례한다. 가로축은 결합 에너지(상댓값), 세로축은 세기다. 결합 에너지 축의 간격은 실제 비율과 다르다. 이 원소의 원자가 전자 배치는?\\n(A) \\\\(2s^2 2p^5\\\\)\\n(B) \\\\(2s^2 2p^2\\\\)\\n(C) \\\\(2s^2 2p^4\\\\)\\n(D) \\\\(2s^2 2p^3\\\\)", "vocab": [["photoelectron spectrum", "광전자 스펙트럼"], ["valence electron configuration", "원자가 전자 배치"], ["subshell", "부껍질"]], "solution": "광전자 스펙트럼(photoelectron spectrum)은 원자에서 전자를 떼어 내는 데 드는 에너지, 곧 결합 에너지를 부껍질마다 봉우리로 나타낸 것이다. 핵에 가까운 전자일수록 결합 에너지가 크다. 결합 에너지가 가장 큰 9의 봉우리는 \\\\(1s\\\\), 2의 봉우리는 \\\\(2s\\\\), 1의 봉우리는 \\\\(2p\\\\)다. 높이가 차례로 2, 2, 3이므로 전자 배치는 \\\\(1s^2 2s^2 2p^3\\\\)이고 이 원소는 질소다. 원자가 전자는 둘째 껍질에 있는 \\\\(2s^2 2p^3\\\\)이다.", "strategy": "1. 결합 에너지가 큰 봉우리부터 1s, 2s, 2p의 차례로 이름을 붙인다. 가로축이 어느 쪽으로 커지는지 먼저 확인한다.\\n2. 봉우리의 높이를 전자 수로 읽고, 가장 바깥 껍질의 전자만 골라 적는다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A student mixes aqueous solutions of calcium nitrate and sodium carbonate, and a white precipitate forms. Which of the following is the balanced net ionic equation for the reaction?', NULL, 'NONE', '["\\\\(\\\\mathrm{Na^{+}}(aq)+\\\\mathrm{NO_3^{-}}(aq)\\\\rightarrow \\\\mathrm{NaNO_3}(s)\\\\)", "\\\\(\\\\mathrm{Ca^{2+}}(aq)+\\\\mathrm{CO_3^{2-}}(aq)\\\\rightarrow \\\\mathrm{CaCO_3}(s)\\\\)", "\\\\(\\\\mathrm{Ca^{2+}}(aq)+2\\\\mathrm{CO_3^{2-}}(aq)\\\\rightarrow \\\\mathrm{CaCO_3}(s)\\\\)", "\\\\(\\\\mathrm{CaCO_3}(s)\\\\rightarrow \\\\mathrm{Ca^{2+}}(aq)+\\\\mathrm{CO_3^{2-}}(aq)\\\\)"]', 'B', 1, '정답 (B) \\(\\mathrm{Ca^{2+}}(aq)+\\mathrm{CO_3^{2-}}(aq)\\rightarrow \\mathrm{CaCO_3}(s)\\)
근거: white precipitate forms
풀이: 질산 칼슘과 탄산 나트륨은 물에 녹아 모두 이온으로 나뉜다. 섞었을 때 만날 수 있는 새 짝은 질산 나트륨과 탄산 칼슘인데, 나트륨염과 질산염은 물에 잘 녹으므로 흰 앙금은 탄산 칼슘이다. 알짜 이온 반응식에는 실제로 반응한 이온만 적고, 반응에 참여하지 않은 구경꾼 이온 \\(\\mathrm{Na^{+}}\\)과 \\(\\mathrm{NO_3^{-}}\\)은 뺀다. \\(\\mathrm{Ca^{2+}}\\)과 \\(\\mathrm{CO_3^{2-}}\\)은 전하의 크기가 같으므로 1 대 1로 결합해 \\(\\mathrm{CaCO_3}(s)\\)이 된다.
오답 풀이
(A) 질산 나트륨은 물에 잘 녹으므로 앙금이 되지 않는다. 나트륨 이온과 질산 이온은 용액에 그대로 남는 구경꾼 이온이다.
(C) 왼쪽에는 탄소가 2개인데 오른쪽에는 1개다. 왼쪽 전하의 합도 \\(2-4=-2\\)로 오른쪽의 0과 다르므로 균형이 맞지 않는다.
(D) 고체 탄산 칼슘이 이온으로 녹는 과정을 나타낸 식이다. 앙금이 생기는 반응과 방향이 반대다.
[어휘] precipitate 앙금, net ionic equation 알짜 이온 반응식, aqueous solutions 수용액', 28, '{"translation": "학생이 질산 칼슘 수용액과 탄산 나트륨 수용액을 섞으니 흰 앙금이 생긴다. 이 반응의 균형을 맞춘 알짜 이온 반응식은?\\n(A) \\\\(\\\\mathrm{Na^{+}}(aq)+\\\\mathrm{NO_3^{-}}(aq)\\\\rightarrow \\\\mathrm{NaNO_3}(s)\\\\)\\n(B) \\\\(\\\\mathrm{Ca^{2+}}(aq)+\\\\mathrm{CO_3^{2-}}(aq)\\\\rightarrow \\\\mathrm{CaCO_3}(s)\\\\)\\n(C) \\\\(\\\\mathrm{Ca^{2+}}(aq)+2\\\\mathrm{CO_3^{2-}}(aq)\\\\rightarrow \\\\mathrm{CaCO_3}(s)\\\\)\\n(D) \\\\(\\\\mathrm{CaCO_3}(s)\\\\rightarrow \\\\mathrm{Ca^{2+}}(aq)+\\\\mathrm{CO_3^{2-}}(aq)\\\\)", "vocab": [["precipitate", "앙금"], ["net ionic equation", "알짜 이온 반응식"], ["aqueous solutions", "수용액"]], "solution": "질산 칼슘과 탄산 나트륨은 물에 녹아 모두 이온으로 나뉜다. 섞었을 때 만날 수 있는 새 짝은 질산 나트륨과 탄산 칼슘인데, 나트륨염과 질산염은 물에 잘 녹으므로 흰 앙금은 탄산 칼슘이다. 알짜 이온 반응식에는 실제로 반응한 이온만 적고, 반응에 참여하지 않은 구경꾼 이온 \\\\(\\\\mathrm{Na^{+}}\\\\)과 \\\\(\\\\mathrm{NO_3^{-}}\\\\)은 뺀다. \\\\(\\\\mathrm{Ca^{2+}}\\\\)과 \\\\(\\\\mathrm{CO_3^{2-}}\\\\)은 전하의 크기가 같으므로 1 대 1로 결합해 \\\\(\\\\mathrm{CaCO_3}(s)\\\\)이 된다.", "strategy": "1. 양이온과 음이온의 짝을 바꾸어 보고, 어느 물질이 물에 녹지 않는지 정한다.\\n2. 구경꾼 이온을 지운 다음 원자 수와 전하의 합이 양쪽에서 같은지 확인한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A student sets up a paper chromatography experiment to separate the dyes in a sample of ink. When the paper is placed in the developing chamber, the spot of ink is below the surface of the solvent. Which of the following changes would best allow the dyes to separate on the paper without dissolving directly into the solvent at the bottom of the chamber?', NULL, 'NONE', '["Suspending the paper so that only solvent vapor touches it", "Immersing the entire sheet of paper in the solvent", "Adding more solvent before the separation begins", "Lowering the solvent so that only the paper''s edge is in it"]', 'D', 1, '정답 (D) Lowering the solvent so that only the paper''s edge is in it
근거: below the surface
풀이: 종이 크로마토그래피(paper chromatography)에서는 용매가 종이를 타고 올라가면서 염료를 함께 옮긴다. 염료마다 종이와 용매에 끌리는 정도가 달라 이동하는 거리가 달라지므로 서로 나뉜다. 그러려면 종이의 아래쪽 끝은 용매에 잠겨야 하고, 잉크 점은 용매의 표면보다 위에 있어야 한다. 점이 용매에 잠기면 염료가 종이를 타고 올라가기 전에 용기 바닥의 용매에 녹아 버린다.
오답 풀이
(A) 종이가 액체 용매에 닿지 않으면 용매가 종이를 타고 올라갈 수 없으므로 염료가 나뉘지 않는다.
(B) 종이를 모두 담그면 잉크 점도 용매에 잠긴다. 염료가 용매에 바로 녹아 나오는 문제가 그대로 남는다.
(C) 용매를 더 넣으면 이미 잠겨 있는 점이 더 깊이 잠긴다. 해결하려면 용매의 높이를 낮추어야 한다.
[어휘] paper chromatography 종이 크로마토그래피, solvent 용매, developing chamber 전개 용기', 29, '{"translation": "학생이 잉크에 든 염료를 나누려고 종이 크로마토그래피 실험을 준비한다. 종이를 전개 용기에 넣으니 잉크 점이 용매의 표면보다 아래에 있다. 염료가 용기 바닥의 용매에 바로 녹아 나오지 않으면서 종이 위에서 분리되게 하는 가장 좋은 변경은?\\n(A) 용매의 증기만 종이에 닿도록 종이를 매단다.\\n(B) 종이 전체를 용매에 담근다.\\n(C) 분리를 시작하기 전에 용매를 더 넣는다.\\n(D) 종이 끝만 용매에 잠기도록 용매의 높이를 낮춘다.", "vocab": [["paper chromatography", "종이 크로마토그래피"], ["solvent", "용매"], ["developing chamber", "전개 용기"]], "solution": "종이 크로마토그래피(paper chromatography)에서는 용매가 종이를 타고 올라가면서 염료를 함께 옮긴다. 염료마다 종이와 용매에 끌리는 정도가 달라 이동하는 거리가 달라지므로 서로 나뉜다. 그러려면 종이의 아래쪽 끝은 용매에 잠겨야 하고, 잉크 점은 용매의 표면보다 위에 있어야 한다. 점이 용매에 잠기면 염료가 종이를 타고 올라가기 전에 용기 바닥의 용매에 녹아 버린다.", "strategy": "1. 용매가 종이의 어디에서 어디로 움직이는지 그려 본다.\\n2. 종이 끝, 용매의 표면, 시료 점의 높이를 차례로 비교한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'At a certain temperature, \\(K_c=4\\) for the reaction \\(\\mathrm{D}(g)\\rightleftharpoons 2\\,\\mathrm{E}(g)\\). What is the value of \\(K_c\\) for the reaction \\(4\\,\\mathrm{E}(g)\\rightleftharpoons 2\\,\\mathrm{D}(g)\\) at the same temperature?', NULL, 'NONE', '["0.0625", "0.25", "8", "16"]', 'A', 1, '정답 (A) 0.0625
근거: \\(4\\,\\mathrm{E}(g)\\rightleftharpoons 2\\,\\mathrm{D}(g)\\)
풀이: 처음 반응의 평형 상수는 \\(K_c=[\\mathrm{E}]^2/[\\mathrm{D}]=4\\)다. 반응을 뒤집은 \\(2\\,\\mathrm{E}\\rightleftharpoons \\mathrm{D}\\)에서는 반응물과 생성물의 자리가 바뀌므로 평형 상수가 역수인 \\(1/4\\)이 된다. 여기에 계수를 모두 2배로 한 \\(4\\,\\mathrm{E}\\rightleftharpoons 2\\,\\mathrm{D}\\)에서는 각 농도의 지수가 2배가 되므로 평형 상수를 제곱한다. 따라서 \\([\\mathrm{D}]^2/[\\mathrm{E}]^4=(1/4)^2=1/16=0.0625\\)이다.
오답 풀이
(B) 반응을 뒤집어 역수 \\(1/4=0.25\\)로 바꾸었지만, 계수가 2배가 된 것을 반영해 제곱하지 않은 값이다.
(C) 계수가 2배라고 평형 상수에도 2를 곱하여 \\(4\\times 2=8\\)로 셈한 값이다. 계수는 지수로 들어가며, 반응을 뒤집은 것도 빠졌다.
(D) 계수가 2배인 것은 \\(4^2=16\\)으로 반영했지만, 반응의 방향이 반대가 된 것을 빠뜨린 값이다.
[어휘] at the same temperature 같은 온도에서', 30, '{"translation": "어떤 온도에서 \\\\(\\\\mathrm{D}(g)\\\\rightleftharpoons 2\\\\,\\\\mathrm{E}(g)\\\\) 반응의 \\\\(K_c\\\\)는 4이다. 같은 온도에서 \\\\(4\\\\,\\\\mathrm{E}(g)\\\\rightleftharpoons 2\\\\,\\\\mathrm{D}(g)\\\\) 반응의 \\\\(K_c\\\\) 값은?\\n(A) 0.0625\\n(B) 0.25\\n(C) 8\\n(D) 16", "vocab": [["at the same temperature", "같은 온도에서"]], "solution": "처음 반응의 평형 상수는 \\\\(K_c=[\\\\mathrm{E}]^2/[\\\\mathrm{D}]=4\\\\)다. 반응을 뒤집은 \\\\(2\\\\,\\\\mathrm{E}\\\\rightleftharpoons \\\\mathrm{D}\\\\)에서는 반응물과 생성물의 자리가 바뀌므로 평형 상수가 역수인 \\\\(1/4\\\\)이 된다. 여기에 계수를 모두 2배로 한 \\\\(4\\\\,\\\\mathrm{E}\\\\rightleftharpoons 2\\\\,\\\\mathrm{D}\\\\)에서는 각 농도의 지수가 2배가 되므로 평형 상수를 제곱한다. 따라서 \\\\([\\\\mathrm{D}]^2/[\\\\mathrm{E}]^4=(1/4)^2=1/16=0.0625\\\\)이다.", "strategy": "1. 새 반응식이 처음 반응식을 뒤집은 것인지 먼저 보고, 그렇다면 역수로 바꾼다.\\n2. 계수가 몇 배가 되었는지 보고 평형 상수를 그 수만큼 거듭제곱한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A 20.0 mL sample of a 0.100 M solution of a weak monoprotic acid is titrated with 0.100 M \\(\\mathrm{NaOH}(aq)\\) at 25°C. The titration curve is shown. Based on the curve, what is the approximate \\(pK_a\\) of the acid?', '[[img:/testprep/img/ap_chem01_31.svg]]', 'NONE', '["2.51", "4.00", "4.18", "8.35"]', 'B', 1, '정답 (B) 4.00
근거: weak monoprotic acid
풀이: 산과 염기의 농도가 같으므로 당량점은 염기를 20.0 mL 넣은 곳이고, 그래프에서도 pH가 이 부근에서 급격히 오른다. 당량점 부피의 절반인 10.0 mL를 넣으면 약산의 절반이 짝염기로 바뀌어 약산과 짝염기의 양이 같아진다. 헨더슨-하셀바흐 식 \\(pH=pK_a+\\log([\\mathrm{A^-}]/[\\mathrm{HA}])\\)에서 두 농도가 같으면 로그 항이 0이 되어 \\(pH=pK_a\\)다. 곡선에서 10.0 mL일 때 pH를 읽으면 약 4.0이므로 \\(pK_a\\)는 약 4.00이다.
오답 풀이
(A) 염기를 넣기 전, 부피가 0 mL일 때의 pH를 읽은 값이다. 이때는 짝염기가 거의 없어 pH가 \\(pK_a\\)와 같지 않다.
(C) 당량점의 pH를 반으로 나누어 \\(8.35/2\\approx 4.18\\)로 셈한 값이다. 반으로 나눌 것은 pH가 아니라 당량점의 부피다.
(D) 당량점인 20.0 mL에서 읽은 pH다. 이 점에서는 약산이 모두 짝염기로 바뀌어 pH가 \\(pK_a\\)와 같지 않다.
[어휘] monoprotic acid 일양성자산, titration curve 적정 곡선', 31, '{"translation": "25°C에서 0.100 M 약한 일양성자산 용액 20.0 mL를 0.100 M \\\\(\\\\mathrm{NaOH}(aq)\\\\)로 적정한다. 그림은 적정 곡선이다. 가로축은 넣은 염기의 부피(mL), 세로축은 pH다. 곡선을 바탕으로 할 때 이 산의 \\\\(pK_a\\\\)에 가장 가까운 값은?\\n(A) 2.51\\n(B) 4.00\\n(C) 4.18\\n(D) 8.35", "vocab": [["monoprotic acid", "일양성자산"], ["titration curve", "적정 곡선"]], "solution": "산과 염기의 농도가 같으므로 당량점은 염기를 20.0 mL 넣은 곳이고, 그래프에서도 pH가 이 부근에서 급격히 오른다. 당량점 부피의 절반인 10.0 mL를 넣으면 약산의 절반이 짝염기로 바뀌어 약산과 짝염기의 양이 같아진다. 헨더슨-하셀바흐 식 \\\\(pH=pK_a+\\\\log([\\\\mathrm{A^-}]/[\\\\mathrm{HA}])\\\\)에서 두 농도가 같으면 로그 항이 0이 되어 \\\\(pH=pK_a\\\\)다. 곡선에서 10.0 mL일 때 pH를 읽으면 약 4.0이므로 \\\\(pK_a\\\\)는 약 4.00이다.", "strategy": "1. pH가 급격히 오르는 구간의 가운데에서 당량점의 부피를 찾는다.\\n2. 그 부피의 절반이 되는 곳의 pH를 곡선에서 읽는다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A student determines the enthalpy change of an exothermic reaction in an insulated cup. In the calculation, the student uses only the thermal energy gained by the solution and neglects the thermal energy absorbed by the cup. Which of the following describes the effect of this error on the calculated result?', NULL, 'NONE', '["There is no effect, because the cup is insulated.", "The calculated magnitude of the heat released is too large.", "The reaction is incorrectly classified as endothermic.", "The calculated magnitude of the heat released is too small."]', 'D', 1, '정답 (D) The calculated magnitude of the heat released is too small.
근거: neglects the thermal energy absorbed by the cup
풀이: 발열 반응이 내놓은 열은 용액의 온도를 높이는 데도 쓰이고 컵의 온도를 높이는 데도 쓰인다. 그래서 반응이 내놓은 열의 크기는 \\(|q_{rxn}|=q_{soln}+q_{cup}\\)이다. 학생은 컵이 흡수한 열 \\(q_{cup}\\)을 빼고 용액이 얻은 열 \\(q_{soln}\\)만 썼으므로 셈한 값이 실제보다 작다. 예를 들어 용액이 5.0 kJ, 컵이 0.2 kJ을 얻었다면 실제로는 5.2 kJ이지만 5.0 kJ로 셈하게 된다.
오답 풀이
(A) 컵 바깥과 열을 교환하지 않아도 컵 자체가 열을 흡수할 수 있다.
(B) 더해야 할 열을 하나 빠뜨렸으므로 합은 실제보다 커질 수 없고 작아진다.
(C) 용액의 온도가 올라간 사실은 그대로이므로 열을 내놓는 발열 반응이라는 판단은 바뀌지 않는다.
[어휘] insulated 단열된, exothermic 발열의, neglects 무시하다', 32, '{"translation": "학생이 단열된 컵에서 발열 반응의 엔탈피 변화를 구한다. 셈할 때 용액이 얻은 열만 쓰고 컵이 흡수한 열은 무시한다. 이 오차가 셈한 결과에 미치는 영향을 옳게 설명한 것은?\\n(A) 컵이 단열되어 있으므로 영향이 없다.\\n(B) 방출한 열의 크기가 실제보다 크게 나온다.\\n(C) 반응이 흡열 반응으로 잘못 분류된다.\\n(D) 방출한 열의 크기가 실제보다 작게 나온다.", "vocab": [["insulated", "단열된"], ["exothermic", "발열의"], ["neglects", "무시하다"]], "solution": "발열 반응이 내놓은 열은 용액의 온도를 높이는 데도 쓰이고 컵의 온도를 높이는 데도 쓰인다. 그래서 반응이 내놓은 열의 크기는 \\\\(|q_{rxn}|=q_{soln}+q_{cup}\\\\)이다. 학생은 컵이 흡수한 열 \\\\(q_{cup}\\\\)을 빼고 용액이 얻은 열 \\\\(q_{soln}\\\\)만 썼으므로 셈한 값이 실제보다 작다. 예를 들어 용액이 5.0 kJ, 컵이 0.2 kJ을 얻었다면 실제로는 5.2 kJ이지만 5.0 kJ로 셈하게 된다.", "strategy": "1. 반응이 내놓은 열을 받는 것을 용액, 컵처럼 모두 적어 더하는 식을 만든다.\\n2. 빠뜨린 항이 양수인지 음수인지 보고 합이 커지는지 작아지는지 정한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A sample of nitrogen gas in a sealed, rigid steel cylinder has a pressure of 1.50 atm at 27°C. The cylinder is heated until the temperature of the gas is 177°C. Assuming ideal behavior, what is the final pressure of the gas?', NULL, 'NONE', '["1.00 atm", "1.50 atm", "2.25 atm", "9.83 atm"]', 'C', 1, '정답 (C) 2.25 atm
근거: sealed, rigid steel cylinder
풀이: 용기가 밀폐되어 있고 부피가 변하지 않으므로 기체의 몰수와 부피가 일정하다. 이때 \\(PV=nRT\\)에서 압력은 절대 온도에 비례한다. 온도를 켈빈으로 바꾸면 27°C는 300. K, 177°C는 450. K이다. 온도가 \\(450/300=1.5\\)배가 되므로 압력도 1.5배가 되어 \\(1.50\\times 450/300=2.25\\) atm이다.
오답 풀이
(A) 온도의 비를 거꾸로 곱하여 \\(1.50\\times 300/450=1.00\\)으로 셈한 값이다.
(B) 부피와 몰수가 일정하면 압력도 일정하다고 보고 온도의 영향을 빠뜨린 값이다.
(D) 섭씨 온도를 켈빈으로 바꾸지 않고 \\(1.50\\times 177/27=9.83\\)으로 셈한 값이다.
[어휘] rigid 부피가 변하지 않는, ideal behavior 이상 기체로서의 거동', 33, '{"translation": "밀폐되어 부피가 변하지 않는 강철 용기에 든 질소 기체의 압력이 27°C에서 1.50 atm이다. 기체의 온도가 177°C가 될 때까지 용기를 가열한다. 이상 기체로 볼 때 기체의 나중 압력은?\\n(A) 1.00 atm\\n(B) 1.50 atm\\n(C) 2.25 atm\\n(D) 9.83 atm", "vocab": [["rigid", "부피가 변하지 않는"], ["ideal behavior", "이상 기체로서의 거동"]], "solution": "용기가 밀폐되어 있고 부피가 변하지 않으므로 기체의 몰수와 부피가 일정하다. 이때 \\\\(PV=nRT\\\\)에서 압력은 절대 온도에 비례한다. 온도를 켈빈으로 바꾸면 27°C는 300. K, 177°C는 450. K이다. 온도가 \\\\(450/300=1.5\\\\)배가 되므로 압력도 1.5배가 되어 \\\\(1.50\\\\times 450/300=2.25\\\\) atm이다.", "strategy": "1. 변하지 않는 양을 먼저 찾아 식을 줄인다.\\n2. 온도를 켈빈으로 바꾼 뒤 비를 셈한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A student titrates an acid sample with a base of known concentration. Before the titration, the tip of the buret contains an air bubble. During the titration, the bubble escapes and the tip fills with base. The student uses the difference between the two buret readings as the volume of base added. Which of the following describes the effect on the calculated amount of acid?', NULL, 'NONE', '["Too high, because some of the measured base stayed in the buret tip.", "Too low, because the base that fills the tip is added to the flask.", "Correct, because subtracting the initial reading cancels the effect of the bubble.", "Too low, because the air in the tip dilutes the base."]', 'A', 1, '정답 (A) Too high, because some of the measured base stayed in the buret tip.
근거: the tip fills with base
풀이: 뷰렛의 눈금은 뷰렛에서 줄어든 염기의 부피를 보여 준다. 그런데 줄어든 염기 가운데 일부는 플라스크로 가지 않고 기포가 있던 뷰렛 끝을 채웠다. 그래서 눈금의 차는 산과 실제로 반응한 염기의 부피보다 크다. 이 부피에 염기의 농도를 곱하면 염기의 몰수가 실제보다 크게 나오고, 당량점에서 염기의 몰수로 구하는 산의 양도 실제보다 크게 나온다.
오답 풀이
(B) 뷰렛 끝을 채운 염기는 플라스크로 떨어지지 않고 뷰렛 안에 남는다. 플라스크에 들어간 양은 눈금의 차보다 적다.
(C) 처음에는 기포가 있었고 끝에는 없었으므로 두 눈금의 조건이 다르다. 그래서 빼도 기포의 부피만큼 차이가 남는다.
(D) 염기를 묽히는 것은 공기가 아니라 물이다. 기포가 빠져나간 자리를 염기가 채워도 농도는 변하지 않는다.
[어휘] buret 뷰렛, air bubble 기포, readings 눈금값', 34, '{"translation": "학생이 농도를 아는 염기로 산 시료를 적정한다. 적정 전에 뷰렛 끝에 기포가 있었고, 적정하는 동안 기포가 빠져나가 끝이 염기로 채워졌다. 학생은 뷰렛의 두 눈금 차를 넣은 염기의 부피로 쓴다. 셈한 산의 양에 미치는 영향을 옳게 설명한 것은?\\n(A) 측정한 염기의 일부가 뷰렛 끝에 남았으므로 실제보다 크게 나온다.\\n(B) 뷰렛 끝을 채운 염기가 플라스크에 더해지므로 실제보다 작게 나온다.\\n(C) 처음 눈금을 빼면 기포의 영향이 없어지므로 정확하다.\\n(D) 뷰렛 끝의 공기가 염기를 묽히므로 실제보다 작게 나온다.", "vocab": [["buret", "뷰렛"], ["air bubble", "기포"], ["readings", "눈금값"]], "solution": "뷰렛의 눈금은 뷰렛에서 줄어든 염기의 부피를 보여 준다. 그런데 줄어든 염기 가운데 일부는 플라스크로 가지 않고 기포가 있던 뷰렛 끝을 채웠다. 그래서 눈금의 차는 산과 실제로 반응한 염기의 부피보다 크다. 이 부피에 염기의 농도를 곱하면 염기의 몰수가 실제보다 크게 나오고, 당량점에서 염기의 몰수로 구하는 산의 양도 실제보다 크게 나온다.", "strategy": "1. 눈금에서 줄어든 염기가 어디로 갔는지 플라스크와 뷰렛 끝으로 나누어 본다.\\n2. 셈에 쓴 부피가 실제로 반응한 부피보다 큰지 작은지 정한 뒤 몰수까지 이어 간다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'In an alloy, atoms that are much smaller than the metal atoms occupy some of the spaces between the metal atoms. The alloy is harder than the pure metal. Which of the following best explains this property?', NULL, 'NONE', '["The small atoms make it harder for layers of metal atoms to slide past one another.", "All of the valence electrons become localized in separate molecules within the alloy.", "Each small atom takes the place of one of the larger metal atoms in the structure.", "The spaces between the metal atoms allow the layers to slide more easily than before."]', 'A', 1, '정답 (A) The small atoms make it harder for layers of metal atoms to slide past one another.
근거: spaces between the metal atoms
풀이: 금속에 힘을 주면 금속 원자의 층이 서로 미끄러지면서 모양이 바뀐다. 문제의 합금처럼 작은 원자가 금속 원자 사이의 틈에 들어간 것을 침입형 합금(interstitial alloy)이라고 한다. 틈에 낀 작은 원자가 층이 미끄러지는 것을 막으므로, 같은 힘을 주어도 모양이 잘 바뀌지 않는다. 그래서 순수한 금속보다 단단하다. 철에 탄소를 넣은 강철이 이런 합금이다.
오답 풀이
(B) 합금에서도 원자가 전자는 여러 금속 원자 사이에 퍼져 있으며 고립된 분자에 묶이지 않는다.
(C) 큰 원자의 자리를 다른 원자가 대신한 것은 치환형 합금이다. 문제에서는 작은 원자가 금속 원자 사이의 틈에 있다고 했다.
(D) 층이 더 쉽게 미끄러지면 모양이 잘 바뀌어 무른 금속이 된다. 더 단단해졌다는 사실과 반대다.
[어휘] alloy 합금, slide past one another 서로 미끄러지다', 35, '{"translation": "어떤 합금에서는 금속 원자보다 훨씬 작은 원자가 금속 원자 사이의 틈 일부를 차지한다. 이 합금은 순수한 금속보다 단단하다. 이 성질을 가장 잘 설명한 것은?\\n(A) 작은 원자 때문에 금속 원자의 층이 서로 미끄러지기 어렵다.\\n(B) 모든 원자가 전자가 합금 속의 따로 떨어진 분자에 묶인다.\\n(C) 작은 원자가 구조 속에서 더 큰 금속 원자의 자리를 하나씩 대신한다.\\n(D) 금속 원자 사이의 틈 때문에 층이 전보다 더 쉽게 미끄러진다.", "vocab": [["alloy", "합금"], ["slide past one another", "서로 미끄러지다"]], "solution": "금속에 힘을 주면 금속 원자의 층이 서로 미끄러지면서 모양이 바뀐다. 문제의 합금처럼 작은 원자가 금속 원자 사이의 틈에 들어간 것을 침입형 합금(interstitial alloy)이라고 한다. 틈에 낀 작은 원자가 층이 미끄러지는 것을 막으므로, 같은 힘을 주어도 모양이 잘 바뀌지 않는다. 그래서 순수한 금속보다 단단하다. 철에 탄소를 넣은 강철이 이런 합금이다.", "strategy": "1. 작은 원자가 금속 원자 사이의 틈에 있는지, 금속 원자의 자리를 대신했는지 확인한다.\\n2. 단단하다는 것은 원자의 층이 잘 미끄러지지 않는다는 뜻임을 떠올리고 까닭을 찾는다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A student weighs a 9.00 g sample of glucose, \\(\\mathrm{C_6H_{12}O_6}\\) (molar mass 180. g/mol). What is the number of moles of oxygen atoms in the sample?', NULL, 'NONE', '["0.0500 mol", "0.300 mol", "0.600 mol", "1.20 mol"]', 'B', 1, '정답 (B) 0.300 mol
근거: 9.00 g
풀이: 먼저 질량을 몰 질량으로 나누어 포도당의 몰수를 구하면 \\(9.00/180.=0.0500\\) mol이다. 화학식 \\(\\mathrm{C_6H_{12}O_6}\\)에서 포도당 분자 하나에는 산소 원자가 6개 들어 있다. 따라서 산소 원자의 몰수는 \\(0.0500\\times 6=0.300\\) mol이다.
오답 풀이
(A) 포도당 분자의 몰수 \\(9.00/180.=0.0500\\)까지만 구하고, 분자 하나에 든 산소 원자 수 6을 곱하지 않은 값이다.
(C) 산소가 아니라 수소의 원자 수 12를 곱하여 \\(0.0500\\times 12=0.600\\)으로 셈한 값이다.
(D) 분자 하나에 든 모든 원자 수 \\(6+12+6=24\\)를 곱하여 \\(0.0500\\times 24=1.20\\)으로 셈한 값이다.
[어휘] molar mass 몰 질량, number of moles 몰수', 36, '{"translation": "학생이 포도당 \\\\(\\\\mathrm{C_6H_{12}O_6}\\\\)(몰 질량 180. g/mol) 시료 9.00 g을 잰다. 시료에 든 산소 원자의 몰수는?\\n(A) 0.0500 mol\\n(B) 0.300 mol\\n(C) 0.600 mol\\n(D) 1.20 mol", "vocab": [["molar mass", "몰 질량"], ["number of moles", "몰수"]], "solution": "먼저 질량을 몰 질량으로 나누어 포도당의 몰수를 구하면 \\\\(9.00/180.=0.0500\\\\) mol이다. 화학식 \\\\(\\\\mathrm{C_6H_{12}O_6}\\\\)에서 포도당 분자 하나에는 산소 원자가 6개 들어 있다. 따라서 산소 원자의 몰수는 \\\\(0.0500\\\\times 6=0.300\\\\) mol이다.", "strategy": "1. 묻는 것이 분자의 몰수인지 원자의 몰수인지 확인한다.\\n2. 질량을 분자의 몰수로 바꾼 뒤, 화학식에서 그 원소의 아래 첨자를 찾아 곱한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A student claims that the decomposition of A is first order with respect to A. Which of the following observations about the graph best supports the student’s claim?', 'A substance, A, decomposes at constant temperature. The graph shows the concentration of A as a function of time.

[[img:/testprep/img/ap_chem01_37.svg]]', 'NONE', '["The concentration of A is halved in each successive 2-minute interval.", "The concentration of A decreases by the same amount in each 2-minute interval.", "The slope of the curve remains constant throughout the reaction.", "The time required for the concentration to be halved doubles each time."]', 'A', 1, '정답 (A) The concentration of A is halved in each successive 2-minute interval.
근거: first order with respect to A
풀이: 1차 반응에서는 농도가 절반이 되는 데 걸리는 시간인 반감기(half-life)가 처음 농도와 관계없이 일정하다. 그래프에서 A의 농도를 2분 간격으로 읽으면 0.80, 0.40, 0.20, 0.10 M이다. 농도가 달라져도 절반이 되는 데 늘 2분이 걸리므로, 이 반응이 A에 대해 1차라는 주장을 뒷받침한다.
오답 풀이
(B) 처음 2분 동안에는 0.40 M, 다음 2분 동안에는 0.20 M이 줄어 줄어드는 양이 다르다. 줄어드는 양이 일정하면 0차 반응이다.
(C) 그래프는 시간이 지날수록 완만해지므로 기울기가 일정하지 않다. 기울기가 일정한 직선은 0차 반응에서 나타난다.
(D) 0.80 M에서 0.40 M로, 0.40 M에서 0.20 M로 줄어드는 데 모두 2분이 걸린다. 반감기가 두 배로 늘어나는 것은 2차 반응이다.
[어휘] decomposes 분해된다, first order 1차, successive 잇따른, halved 절반이 된', 37, '{"translation": "일정한 온도에서 물질 A가 분해된다. 그림은 A의 농도를 시간에 따라 나타낸 것이다. 가로축은 시간(min), 세로축은 농도(M)다.\\n학생이 A의 분해는 A에 대해 1차라고 주장한다. 그래프에 대한 관찰 가운데 학생의 주장을 가장 잘 뒷받침하는 것은?\\n(A) 2분이 지날 때마다 A의 농도가 절반이 된다.\\n(B) 2분이 지날 때마다 A의 농도가 같은 양만큼 줄어든다.\\n(C) 반응하는 동안 곡선의 기울기가 일정하다.\\n(D) 농도가 절반이 되는 데 걸리는 시간이 매번 두 배가 된다.", "vocab": [["decomposes", "분해된다"], ["first order", "1차"], ["successive", "잇따른"], ["halved", "절반이 된"]], "solution": "1차 반응에서는 농도가 절반이 되는 데 걸리는 시간인 반감기(half-life)가 처음 농도와 관계없이 일정하다. 그래프에서 A의 농도를 2분 간격으로 읽으면 0.80, 0.40, 0.20, 0.10 M이다. 농도가 달라져도 절반이 되는 데 늘 2분이 걸리므로, 이 반응이 A에 대해 1차라는 주장을 뒷받침한다.", "strategy": "1. 같은 시간 간격으로 농도를 읽어 표로 적는다.\\n2. 이웃한 두 값의 차가 일정한지, 비가 일정한지 나누어 확인한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A student prepares an aqueous solution of a weak acid, \\(\\mathrm{HX}\\), at a certain temperature. The table shows the concentrations of the major dissolved species at equilibrium. What is the value of \\(K_a\\) for \\(\\mathrm{HX}\\)?', '|Species|\\(\\mathrm{HX}\\)|\\(\\mathrm{H_3O^{+}}\\)|\\(\\mathrm{X^{-}}\\)|
|Concentration (M)|0.100|0.0010|0.0010|', 'NONE', '["\\\\(1.0\\\\times 10^{-6}\\\\)", "\\\\(1.0\\\\times 10^{-5}\\\\)", "\\\\(1.0\\\\times 10^{-2}\\\\)", "\\\\(1.0\\\\times 10^{5}\\\\)"]', 'B', 1, '정답 (B) \\(1.0\\times 10^{-5}\\)
근거: 0.100
풀이: 약산은 \\(\\mathrm{HX}(aq)+\\mathrm{H_2O}(l)\\rightleftharpoons \\mathrm{H_3O^{+}}(aq)+\\mathrm{X^{-}}(aq)\\)처럼 일부만 이온화한다. 산의 이온화 상수(acid dissociation constant, \\(K_a\\))는 평형에서 두 이온의 농도를 곱해 남아 있는 산의 농도로 나눈 값이고, 용매인 물은 넣지 않는다. 표의 값은 이미 평형 농도이므로 그대로 넣으면 \\(K_a=0.0010\\times 0.0010/0.100=1.0\\times 10^{-5}\\)이다.
오답 풀이
(A) 두 이온의 농도만 곱하여 \\(0.0010\\times 0.0010=1.0\\times 10^{-6}\\)으로 셈하고, 남은 산의 농도 0.100 M로 나누지 않은 값이다.
(C) 이온의 농도를 하나만 넣어 \\(0.0010/0.100=1.0\\times 10^{-2}\\)으로 셈한 값이다. 생성된 두 이온의 농도를 모두 곱해야 한다.
(D) 평형식을 뒤집어 \\(0.100/(0.0010\\times 0.0010)=1.0\\times 10^{5}\\)으로 셈한 값이다. 약산의 이온화 상수는 1보다 작다.
[어휘] weak acid 약산, at equilibrium 평형에서, species 화학종', 38, '{"translation": "|화학종|\\\\(\\\\mathrm{HX}\\\\)|\\\\(\\\\mathrm{H_3O^{+}}\\\\)|\\\\(\\\\mathrm{X^{-}}\\\\)|\\n|농도 (M)|0.100|0.0010|0.0010|\\n학생이 어떤 온도에서 약산 \\\\(\\\\mathrm{HX}\\\\)의 수용액을 만든다. 표는 평형에서 용액에 녹아 있는 주요 화학종의 농도다. \\\\(\\\\mathrm{HX}\\\\)의 \\\\(K_a\\\\) 값은?\\n(A) \\\\(1.0\\\\times 10^{-6}\\\\)\\n(B) \\\\(1.0\\\\times 10^{-5}\\\\)\\n(C) \\\\(1.0\\\\times 10^{-2}\\\\)\\n(D) \\\\(1.0\\\\times 10^{5}\\\\)", "vocab": [["weak acid", "약산"], ["at equilibrium", "평형에서"], ["species", "화학종"]], "solution": "약산은 \\\\(\\\\mathrm{HX}(aq)+\\\\mathrm{H_2O}(l)\\\\rightleftharpoons \\\\mathrm{H_3O^{+}}(aq)+\\\\mathrm{X^{-}}(aq)\\\\)처럼 일부만 이온화한다. 산의 이온화 상수(acid dissociation constant, \\\\(K_a\\\\))는 평형에서 두 이온의 농도를 곱해 남아 있는 산의 농도로 나눈 값이고, 용매인 물은 넣지 않는다. 표의 값은 이미 평형 농도이므로 그대로 넣으면 \\\\(K_a=0.0010\\\\times 0.0010/0.100=1.0\\\\times 10^{-5}\\\\)이다.", "strategy": "1. 표에 적힌 농도가 처음 농도인지 평형 농도인지 확인한다.\\n2. 이온화 반응식을 쓰고 물을 뺀 평형식을 만든 뒤 값을 넣는다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'At low temperature and moderate pressure, the measured pressure of a sample of a real gas in a rigid container is lower than the pressure predicted by the ideal gas law. Which of the following best explains the difference?', NULL, 'NONE', '["Elastic collisions between the gas particles permanently reduce their kinetic energy.", "The volume of the gas particles increases the space in which they can move.", "Attractions between the gas particles reduce the force of their collisions with the walls.", "Attractions between the gas particles increase the force of their collisions with the walls."]', 'C', 1, '정답 (C) Attractions between the gas particles reduce the force of their collisions with the walls.
근거: lower than the pressure predicted by the ideal gas law
풀이: 이상 기체 법칙은 입자 사이에 인력이 없다고 본다. 실제 기체에서는 벽으로 다가가는 입자를 안쪽의 다른 입자들이 끌어당기므로 입자가 벽에 더 약하게 부딪친다. 압력은 입자가 벽에 부딪치는 힘에서 생기므로, 잰 압력이 이상 기체 법칙으로 구한 값보다 낮아진다. 온도가 낮으면 입자가 느려 인력의 영향을 더 크게 받는다.
오답 풀이
(A) 탄성 충돌에서는 충돌 전후에 운동 에너지의 합이 변하지 않는다. 온도가 일정하면 평균 운동 에너지도 그대로다.
(B) 입자 자체가 부피를 차지하면 움직일 수 있는 공간은 오히려 줄어든다. 이 효과는 매우 높은 압력에서 압력을 예측값보다 높인다.
(D) 입자가 벽에 더 세게 부딪치면 압력이 예측값보다 높아져야 한다. 측정한 압력이 더 낮다는 관찰과 반대다.
[어휘] Attractions 인력, real gas 실제 기체, ideal gas law 이상 기체 법칙', 39, '{"translation": "낮은 온도와 중간 정도의 압력에서 부피가 변하지 않는 용기에 든 실제 기체의 압력을 재니 이상 기체 법칙으로 예측한 값보다 낮다. 이 차이를 가장 잘 설명한 것은?\\n(A) 기체 입자 사이의 탄성 충돌로 운동 에너지가 영구히 줄어든다.\\n(B) 기체 입자 자체의 부피 때문에 입자가 움직일 수 있는 공간이 늘어난다.\\n(C) 기체 입자 사이의 인력 때문에 입자가 벽에 충돌하는 힘이 약해진다.\\n(D) 기체 입자 사이의 인력 때문에 입자가 벽에 충돌하는 힘이 강해진다.", "vocab": [["Attractions", "인력"], ["real gas", "실제 기체"], ["ideal gas law", "이상 기체 법칙"]], "solution": "이상 기체 법칙은 입자 사이에 인력이 없다고 본다. 실제 기체에서는 벽으로 다가가는 입자를 안쪽의 다른 입자들이 끌어당기므로 입자가 벽에 더 약하게 부딪친다. 압력은 입자가 벽에 부딪치는 힘에서 생기므로, 잰 압력이 이상 기체 법칙으로 구한 값보다 낮아진다. 온도가 낮으면 입자가 느려 인력의 영향을 더 크게 받는다.", "strategy": "1. 잰 값이 이상 기체의 예측값보다 큰지 작은지 먼저 적는다.\\n2. 작으면 입자 사이의 인력을, 크면 입자 자체의 부피를 까닭으로 살펴본다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'Based on the results of the experiment, what is the value of \\(K_{sp}\\) for \\(\\mathrm{MX_2}\\) at this temperature?', 'A student prepares a saturated solution of a slightly soluble ionic compound with the formula \\(\\mathrm{MX_2}\\) in pure water at a certain temperature and filters out the undissolved solid. The student then evaporates all of the water from a 50.0 mL sample of the filtrate and finds that \\(5.00\\times 10^{-4}\\) mol of \\(\\mathrm{MX_2}(s)\\) remains.', 'NONE', '["\\\\(1.00\\\\times 10^{-6}\\\\)", "\\\\(2.00\\\\times 10^{-6}\\\\)", "\\\\(4.00\\\\times 10^{-6}\\\\)", "\\\\(2.00\\\\times 10^{-4}\\\\)"]', 'C', 1, '정답 (C) \\(4.00\\times 10^{-6}\\)
근거: saturated solution
풀이: 녹지 않은 고체를 거른 뒤 물을 증발시켰으므로, 남은 \\(\\mathrm{MX_2}\\)는 포화 용액 50.0 mL에 녹아 있던 양이다. 몰 용해도는 \\(5.00\\times 10^{-4}/0.0500=0.0100\\) M이다. \\(\\mathrm{MX_2}\\)가 녹으면 \\(\\mathrm{M^{2+}}\\) 하나와 \\(\\mathrm{X^-}\\) 둘이 생기므로 \\([\\mathrm{M^{2+}}]=0.0100\\) M, \\([\\mathrm{X^-}]=0.0200\\) M이다. 용해도곱(solubility product) \\(K_{sp}=[\\mathrm{M^{2+}}][\\mathrm{X^-}]^2=0.0100\\times 0.0200^2=4.00\\times 10^{-6}\\)이다.
오답 풀이
(A) 음이온 농도를 두 배로 하지 않고 \\(0.0100\\times 0.0100^2\\)으로 셈한 값이다.
(B) 음이온의 농도를 용해도의 2배로 보았지만, 제곱할 때 2는 제곱하지 않아 \\(2\\times 0.0100^3\\)으로 셈한 값이다.
(D) 음이온 농도 0.0200 M를 제곱하지 않고 \\(0.0100\\times 0.0200\\)으로 셈한 값이다.
[어휘] saturated solution 포화 용액, filtrate 거른 용액', 40, '{"translation": "학생이 어떤 온도에서 조금만 녹는 이온 화합물 \\\\(\\\\mathrm{MX_2}\\\\)를 순수한 물에 녹여 포화 용액을 만들고 녹지 않은 고체를 거른다. 거른 용액 50.0 mL에서 물을 모두 증발시켰더니 \\\\(\\\\mathrm{MX_2}(s)\\\\)가 \\\\(5.00\\\\times 10^{-4}\\\\) mol 남았다.\\n실험 결과를 바탕으로 할 때 이 온도에서 \\\\(\\\\mathrm{MX_2}\\\\)의 \\\\(K_{sp}\\\\) 값은?\\n(A) \\\\(1.00\\\\times 10^{-6}\\\\)\\n(B) \\\\(2.00\\\\times 10^{-6}\\\\)\\n(C) \\\\(4.00\\\\times 10^{-6}\\\\)\\n(D) \\\\(2.00\\\\times 10^{-4}\\\\)", "vocab": [["saturated solution", "포화 용액"], ["filtrate", "거른 용액"]], "solution": "녹지 않은 고체를 거른 뒤 물을 증발시켰으므로, 남은 \\\\(\\\\mathrm{MX_2}\\\\)는 포화 용액 50.0 mL에 녹아 있던 양이다. 몰 용해도는 \\\\(5.00\\\\times 10^{-4}/0.0500=0.0100\\\\) M이다. \\\\(\\\\mathrm{MX_2}\\\\)가 녹으면 \\\\(\\\\mathrm{M^{2+}}\\\\) 하나와 \\\\(\\\\mathrm{X^-}\\\\) 둘이 생기므로 \\\\([\\\\mathrm{M^{2+}}]=0.0100\\\\) M, \\\\([\\\\mathrm{X^-}]=0.0200\\\\) M이다. 용해도곱(solubility product) \\\\(K_{sp}=[\\\\mathrm{M^{2+}}][\\\\mathrm{X^-}]^2=0.0100\\\\times 0.0200^2=4.00\\\\times 10^{-6}\\\\)이다.", "strategy": "1. 녹은 몰수를 용액 부피로 나누어 몰 용해도를 구한다.\\n2. 이온마다 농도를 따로 적은 뒤 지수를 붙인다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'The heating curve for a sample of a pure substance that is initially a solid is shown. Heat is added at constant pressure. Which of the following describes what happens during the first horizontal segment of the curve?', '[[img:/testprep/img/ap_chem01_41.svg]]', 'NONE', '["The liquid boils after all of the solid has melted.", "Only solid is present and its temperature rises.", "The sample releases heat while it freezes.", "Solid and liquid coexist as the solid melts."]', 'D', 1, '정답 (D) Solid and liquid coexist as the solid melts.
근거: first horizontal segment
풀이: 처음에 고체인 시료를 가열하면 고체의 온도가 오르다가 녹는점에서 온도가 일정해진다. 그래프에서는 300 K인 첫 수평 구간이 여기에 해당한다. 이 구간에서 가한 열은 온도를 높이는 데 쓰이지 않고, 입자 사이의 인력을 이겨 고체를 액체로 바꾸는 데 쓰인다. 고체가 모두 녹을 때까지 고체와 액체가 함께 있다. 400 K인 둘째 수평 구간에서는 액체가 끓는다.
오답 풀이
(A) 액체가 끓는 것은 더 높은 온도인 400 K의 둘째 수평 구간에서 일어난다.
(B) 고체만 있고 온도가 오르는 것은 첫 수평 구간보다 앞에 있는 기울어진 구간이다. 수평 구간에서는 온도가 일정하다.
(C) 얼 때는 열을 내놓지만 여기서는 열을 가하고 있다. 가열 곡선에서는 고체가 액체로 바뀐다.
[어휘] heating curve 가열 곡선, horizontal segment 수평 구간, coexist 함께 있다', 41, '{"translation": "처음에 고체인 순수한 물질 시료의 가열 곡선이다. 일정한 압력에서 열을 가한다. 가로축은 가한 열(kJ), 세로축은 온도(K)다. 곡선의 첫 수평 구간에서 일어나는 일을 옳게 설명한 것은?\\n(A) 고체가 모두 녹은 뒤 액체가 끓는다.\\n(B) 고체만 있고 온도가 오른다.\\n(C) 시료가 얼면서 열을 방출한다.\\n(D) 고체가 녹는 동안 고체와 액체가 함께 있다.", "vocab": [["heating curve", "가열 곡선"], ["horizontal segment", "수평 구간"], ["coexist", "함께 있다"]], "solution": "처음에 고체인 시료를 가열하면 고체의 온도가 오르다가 녹는점에서 온도가 일정해진다. 그래프에서는 300 K인 첫 수평 구간이 여기에 해당한다. 이 구간에서 가한 열은 온도를 높이는 데 쓰이지 않고, 입자 사이의 인력을 이겨 고체를 액체로 바꾸는 데 쓰인다. 고체가 모두 녹을 때까지 고체와 액체가 함께 있다. 400 K인 둘째 수평 구간에서는 액체가 끓는다.", "strategy": "1. 시료가 처음에 어떤 상인지 적고, 기울어진 구간과 수평 구간을 차례로 짝짓는다.\\n2. 기울어진 구간은 온도 변화, 수평 구간은 상변화로 읽는다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'Which of the following claims about the reaction at 298 K is best supported by this information?', '\\(\\mathrm{N_2}(g)+\\mathrm{O_2}(g)\\rightleftharpoons 2\\,\\mathrm{NO}(g)\\)
At 298 K the equilibrium constant for the reaction represented above is on the order of \\(10^{-31}\\).', 'NONE', '["\\\\(\\\\Delta G^{\\\\circ}\\\\) is zero, because the reaction is able to reach equilibrium.", "\\\\(\\\\Delta G^{\\\\circ}\\\\) is negative, because the equilibrium constant is greater than zero.", "\\\\(\\\\Delta G^{\\\\circ}\\\\) is positive, because the natural logarithm of the equilibrium constant is negative.", "\\\\(\\\\Delta G^{\\\\circ}\\\\) is negative, because the equilibrium mixture contains mostly product."]', 'C', 1, '정답 (C) \\(\\Delta G^{\\circ}\\) is positive, because the natural logarithm of the equilibrium constant is negative.
근거: \\(10^{-31}\\)
풀이: 표준 깁스 자유 에너지(Gibbs free energy) 변화와 평형 상수의 관계는 \\(\\Delta G^{\\circ}=-RT\\ln K\\)다. \\(K\\)가 1보다 훨씬 작은 \\(10^{-31}\\) 정도이므로 \\(\\ln K\\)는 음수다. 식의 앞에 음의 부호가 있으므로 \\(\\Delta G^{\\circ}\\)는 양수가 된다. 평형 상수가 이렇게 작으면 평형에서 거의 모두 반응물로 있다는 뜻이며, \\(\\Delta G^{\\circ}\\)가 양수여서 정반응이 열역학적으로 불리하다는 것과 맞는다.
오답 풀이
(A) 평형에서 0이 되는 것은 그때의 농도나 압력에 대한 \\(\\Delta G\\)다. 표준 상태에서 정한 \\(\\Delta G^{\\circ}\\)는 \\(K=1\\)일 때만 0이다.
(B) 평형 상수는 언제나 0보다 크므로 부호는 0이 아니라 1과 비교해 정해야 한다.
(D) 평형 상수가 매우 작다는 것은 생성물이 아니라 반응물이 대부분이라는 뜻이다.
[어휘] on the order of ~ 정도의, natural logarithm 자연로그', 42, '{"translation": "\\\\(\\\\mathrm{N_2}(g)+\\\\mathrm{O_2}(g)\\\\rightleftharpoons 2\\\\,\\\\mathrm{NO}(g)\\\\)\\n298 K에서 위 반응의 평형 상수는 \\\\(10^{-31}\\\\) 정도다.\\n이 정보로 가장 잘 뒷받침되는, 298 K에서의 반응에 대한 주장은?\\n(A) 반응이 평형에 이를 수 있으므로 \\\\(\\\\Delta G^{\\\\circ}\\\\)는 0이다.\\n(B) 평형 상수가 0보다 크므로 \\\\(\\\\Delta G^{\\\\circ}\\\\)는 음수다.\\n(C) 평형 상수의 자연로그가 음수이므로 \\\\(\\\\Delta G^{\\\\circ}\\\\)는 양수다.\\n(D) 평형 혼합물이 대부분 생성물이므로 \\\\(\\\\Delta G^{\\\\circ}\\\\)는 음수다.", "vocab": [["on the order of", "~ 정도의"], ["natural logarithm", "자연로그"]], "solution": "표준 깁스 자유 에너지(Gibbs free energy) 변화와 평형 상수의 관계는 \\\\(\\\\Delta G^{\\\\circ}=-RT\\\\ln K\\\\)다. \\\\(K\\\\)가 1보다 훨씬 작은 \\\\(10^{-31}\\\\) 정도이므로 \\\\(\\\\ln K\\\\)는 음수다. 식의 앞에 음의 부호가 있으므로 \\\\(\\\\Delta G^{\\\\circ}\\\\)는 양수가 된다. 평형 상수가 이렇게 작으면 평형에서 거의 모두 반응물로 있다는 뜻이며, \\\\(\\\\Delta G^{\\\\circ}\\\\)가 양수여서 정반응이 열역학적으로 불리하다는 것과 맞는다.", "strategy": "1. 평형 상수를 1과 비교한다.\\n2. 자유 에너지와 평형 상수를 잇는 식의 부호를 따라간다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A student observes that iodine, \\(\\mathrm{I_2}\\), dissolves readily in a nonpolar solvent but that \\(\\mathrm{NaCl}\\) barely dissolves in it. Which of the following best explains the student’s observations in terms of the interactions between particles?', NULL, 'NONE', '["Iodine molecules must become ions before solvent molecules can surround them.", "The solvent molecules form strong ion-dipole attractions with both the cations and the anions.", "The solvent attracts iodine through dispersion forces but attracts the ions only weakly.", "Sodium chloride dissolves only if its ions are converted to neutral atoms."]', 'C', 1, '정답 (C) The solvent attracts iodine through dispersion forces but attracts the ions only weakly.
근거: nonpolar solvent
풀이: 용질이 녹으려면 용질 입자와 용매 입자 사이의 인력이 용질 입자끼리의 인력을 이겨 낼 만큼 커야 한다. \\(\\mathrm{I_2}\\)와 무극성 용매는 모두 무극성 분자여서 비슷한 크기의 분산력으로 서로 끌어당기므로 잘 섞인다. \\(\\mathrm{NaCl}\\)에서는 양이온과 음이온이 강하게 결합해 있는데, 쌍극자가 없는 무극성 용매는 이온을 약하게만 끌어당기므로 이온을 떼어 내지 못해 거의 녹지 않는다.
오답 풀이
(A) 아이오딘은 분자 그대로 녹는다. 분산력은 전하가 없는 분자 사이에도 작용하므로 이온이 될 필요가 없다.
(B) 강한 이온-쌍극자 인력은 물처럼 극성인 용매에서 생긴다. 이런 인력이 있다면 염화 나트륨이 잘 녹아야 하므로 관찰과도 맞지 않는다.
(D) 염화 나트륨이 녹을 때 이온은 전하를 띤 채로 흩어진다. 중성 원자로 바뀌는 것은 용해가 아니라 화학 반응이다.
[어휘] nonpolar solvent 무극성 용매, dispersion forces 분산력, ion-dipole attractions 이온-쌍극자 인력', 43, '{"translation": "학생이 관찰하니 아이오딘 \\\\(\\\\mathrm{I_2}\\\\)는 무극성 용매에 잘 녹지만 \\\\(\\\\mathrm{NaCl}\\\\)은 거의 녹지 않는다. 입자 사이의 상호 작용으로 이 관찰을 가장 잘 설명한 것은?\\n(A) 아이오딘 분자가 먼저 이온이 되어야 용매 분자가 둘러쌀 수 있다.\\n(B) 용매가 분리된 두 이온과 강한 이온-쌍극자 인력을 만든다.\\n(C) 용매는 분산력으로 아이오딘을 끌어당기지만 이온은 약하게만 끌어당긴다.\\n(D) 염화 나트륨은 이온이 중성 원자로 바뀌어야만 녹는다.", "vocab": [["nonpolar solvent", "무극성 용매"], ["dispersion forces", "분산력"], ["ion-dipole attractions", "이온-쌍극자 인력"]], "solution": "용질이 녹으려면 용질 입자와 용매 입자 사이의 인력이 용질 입자끼리의 인력을 이겨 낼 만큼 커야 한다. \\\\(\\\\mathrm{I_2}\\\\)와 무극성 용매는 모두 무극성 분자여서 비슷한 크기의 분산력으로 서로 끌어당기므로 잘 섞인다. \\\\(\\\\mathrm{NaCl}\\\\)에서는 양이온과 음이온이 강하게 결합해 있는데, 쌍극자가 없는 무극성 용매는 이온을 약하게만 끌어당기므로 이온을 떼어 내지 못해 거의 녹지 않는다.", "strategy": "1. 용질과 용매가 각각 극성인지, 무극성인지, 이온으로 되어 있는지 적는다.\\n2. 용질과 용매 사이에 생길 인력이 용질끼리의 인력을 이길 만큼 큰지 비교한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A magnesium atom in its ground state forms the \\(\\mathrm{Mg^{2+}}\\) ion. Which of the following describes the change in the electron configuration of the atom?', NULL, 'NONE', '["One electron is removed from the \\\\(3s\\\\) subshell.", "Two electrons are removed from the \\\\(2p\\\\) subshell.", "Two electrons are added to the \\\\(3p\\\\) subshell.", "Two electrons are removed from the \\\\(3s\\\\) subshell."]', 'D', 1, '정답 (D) Two electrons are removed from the \\(3s\\) subshell.
근거: \\(\\mathrm{Mg^{2+}}\\)
풀이: 원자 번호가 12인 마그네슘 원자의 바닥상태 전자 배치는 \\(1s^2 2s^2 2p^6 3s^2\\)이다. 이온의 전하가 2+이므로 원자가 전자를 두 개 잃은 것이다. 전자는 핵에서 가장 멀어 약하게 붙들린 바깥 껍질에서 먼저 떨어지므로 \\(3s\\) 전자 두 개가 떨어진다. \\(\\mathrm{Mg^{2+}}\\)의 전자 배치는 네온과 같은 \\(1s^2 2s^2 2p^6\\)이다.
오답 풀이
(A) 전자를 하나만 잃으면 전하가 1+인 \\(\\mathrm{Mg^{+}}\\)이 된다. 2+가 되려면 두 개를 잃어야 한다.
(B) \\(2p\\) 전자는 안쪽 껍질에 있어 핵에 더 세게 붙들려 있다. 바깥 껍질의 \\(3s\\) 전자가 먼저 떨어진다.
(C) 전자를 얻으면 음전하를 띤 \\(\\mathrm{Mg^{2-}}\\)이 된다. 양이온은 전자를 잃어서 생긴다.
[어휘] ground state 바닥상태, electron configuration 전자 배치, subshell 부껍질', 44, '{"translation": "바닥상태의 마그네슘 원자가 \\\\(\\\\mathrm{Mg^{2+}}\\\\) 이온이 된다. 원자의 전자 배치가 어떻게 변하는지 옳게 설명한 것은?\\n(A) \\\\(3s\\\\) 부껍질에서 전자 하나가 떨어진다.\\n(B) \\\\(2p\\\\) 부껍질에서 전자 두 개가 떨어진다.\\n(C) \\\\(3p\\\\) 부껍질에 전자 두 개가 더해진다.\\n(D) \\\\(3s\\\\) 부껍질에서 전자 두 개가 떨어진다.", "vocab": [["ground state", "바닥상태"], ["electron configuration", "전자 배치"], ["subshell", "부껍질"]], "solution": "원자 번호가 12인 마그네슘 원자의 바닥상태 전자 배치는 \\\\(1s^2 2s^2 2p^6 3s^2\\\\)이다. 이온의 전하가 2+이므로 원자가 전자를 두 개 잃은 것이다. 전자는 핵에서 가장 멀어 약하게 붙들린 바깥 껍질에서 먼저 떨어지므로 \\\\(3s\\\\) 전자 두 개가 떨어진다. \\\\(\\\\mathrm{Mg^{2+}}\\\\)의 전자 배치는 네온과 같은 \\\\(1s^2 2s^2 2p^6\\\\)이다.", "strategy": "1. 중성 원자의 전자 배치를 먼저 적는다.\\n2. 양이온이면 가장 바깥 껍질에서부터 전하의 수만큼 전자를 뺀다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A buffer solution is prepared from a weak acid, \\(\\mathrm{HA}\\), with \\(pK_a=5.00\\) and its conjugate base, \\(\\mathrm{A^{-}}\\). In the solution, \\([\\mathrm{HA}]=0.20\\) M and \\([\\mathrm{A^{-}}]=0.020\\) M. What is the pH of the buffer?', NULL, 'NONE', '["4.00", "5.00", "5.10", "6.00"]', 'A', 1, '정답 (A) 4.00
근거: \\(pK_a=5.00\\)
풀이: 헨더슨-하셀바흐 식(Henderson-Hasselbalch equation)은 완충 용액의 pH를 약산의 \\(pK_a\\)와 두 성분의 농도비로 구하는 식으로, \\(pH=pK_a+\\log([\\mathrm{A^{-}}]/[\\mathrm{HA}])\\)이다. 농도비는 \\(0.020/0.20=0.10\\)이고 \\(\\log 0.10=-1.00\\)이므로 \\(pH=5.00-1.00=4.00\\)이다. 산이 짝염기보다 많으므로 pH가 \\(pK_a\\)보다 작아야 한다는 점과도 맞는다.
오답 풀이
(B) 두 성분의 농도가 같을 때의 값이다. 농도비가 1이면 로그 항이 0이 되어 pH가 \\(pK_a\\)와 같지만, 여기서는 농도가 10배 다르다.
(C) 농도비의 로그를 구하지 않고 비를 그대로 더하여 \\(5.00+0.10=5.10\\)으로 셈한 값이다.
(D) 농도비를 뒤집어 \\(5.00+\\log(0.20/0.020)=6.00\\)으로 셈한 값이다. 짝염기의 농도가 분수의 위에 와야 한다.
[어휘] buffer solution 완충 용액, conjugate base 짝염기', 45, '{"translation": "\\\\(pK_a=5.00\\\\)인 약산 \\\\(\\\\mathrm{HA}\\\\)와 그 짝염기 \\\\(\\\\mathrm{A^{-}}\\\\)로 완충 용액을 만든다. 용액에서 \\\\([\\\\mathrm{HA}]=0.20\\\\) M, \\\\([\\\\mathrm{A^{-}}]=0.020\\\\) M이다. 이 완충 용액의 pH는?\\n(A) 4.00\\n(B) 5.00\\n(C) 5.10\\n(D) 6.00", "vocab": [["buffer solution", "완충 용액"], ["conjugate base", "짝염기"]], "solution": "헨더슨-하셀바흐 식(Henderson-Hasselbalch equation)은 완충 용액의 pH를 약산의 \\\\(pK_a\\\\)와 두 성분의 농도비로 구하는 식으로, \\\\(pH=pK_a+\\\\log([\\\\mathrm{A^{-}}]/[\\\\mathrm{HA}])\\\\)이다. 농도비는 \\\\(0.020/0.20=0.10\\\\)이고 \\\\(\\\\log 0.10=-1.00\\\\)이므로 \\\\(pH=5.00-1.00=4.00\\\\)이다. 산이 짝염기보다 많으므로 pH가 \\\\(pK_a\\\\)보다 작아야 한다는 점과도 맞는다.", "strategy": "1. 식에서 짝염기의 농도를 위에, 산의 농도를 아래에 놓는다.\\n2. 산이 더 많으면 pH가 산의 세기를 나타내는 값보다 작고, 짝염기가 더 많으면 크다는 점으로 답을 확인한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'Which of the following best predicts what happens after the plunger is pushed in, as the system returns to equilibrium?', '\\(2\\,\\mathrm{NO_2}(g)\\rightleftharpoons \\mathrm{N_2O_4}(g)\\)
A sealed syringe contains an equilibrium mixture of brown \\(\\mathrm{NO_2}(g)\\) and colorless \\(\\mathrm{N_2O_4}(g)\\), as represented above. A student quickly pushes in the plunger so that the volume of the gas is halved and then holds the plunger in place. The temperature remains constant.', 'NONE', '["Some \\\\(\\\\mathrm{NO_2}\\\\) is converted to \\\\(\\\\mathrm{N_2O_4}\\\\), and the value of \\\\(K\\\\) stays the same.", "Some \\\\(\\\\mathrm{N_2O_4}\\\\) is converted to \\\\(\\\\mathrm{NO_2}\\\\), and the value of \\\\(K\\\\) stays the same.", "Some \\\\(\\\\mathrm{NO_2}\\\\) is converted to \\\\(\\\\mathrm{N_2O_4}\\\\), and the value of \\\\(K\\\\) increases.", "No net reaction occurs, because the concentrations of both gases are doubled."]', 'A', 1, '정답 (A) Some \\(\\mathrm{NO_2}\\) is converted to \\(\\mathrm{N_2O_4}\\), and the value of \\(K\\) stays the same.
근거: volume of the gas is halved
풀이: 부피가 절반이 되면 두 기체의 농도가 모두 2배가 된다. 이때 반응 지수 \\(Q=[\\mathrm{N_2O_4}]/[\\mathrm{NO_2}]^2\\)은 \\(2/2^2=1/2\\)배가 되어 \\(K\\)보다 작아진다. \\(Q\\)가 다시 \\(K\\)와 같아지려면 생성물이 늘어야 하므로 \\(\\mathrm{NO_2}\\) 일부가 \\(\\mathrm{N_2O_4}\\)로 바뀐다. 평형 상수는 온도가 변할 때만 달라지는데 온도가 일정하므로 \\(K\\)는 그대로다.
오답 풀이
(B) 기체 분자 수가 늘어나는 쪽으로 반응한다고 본 것이다. 압축하면 반대로 분자 수가 줄어드는 쪽으로 반응이 진행한다.
(C) 반응이 진행하는 방향은 맞지만, 평형 상수는 온도가 바뀔 때만 달라진다.
(D) 농도가 같은 배수로 커져도 \\(\\mathrm{NO_2}\\) 농도는 제곱되므로 반응 지수가 그대로 있지 않다.
[어휘] syringe 주사기, plunger 피스톤', 46, '{"translation": "\\\\(2\\\\,\\\\mathrm{NO_2}(g)\\\\rightleftharpoons \\\\mathrm{N_2O_4}(g)\\\\)\\n밀폐된 주사기에 위와 같이 갈색 \\\\(\\\\mathrm{NO_2}(g)\\\\)와 무색 \\\\(\\\\mathrm{N_2O_4}(g)\\\\)의 평형 혼합물이 들어 있다. 학생이 피스톤을 빠르게 밀어 기체의 부피를 절반으로 만든 뒤 피스톤을 그 자리에 고정한다. 온도는 일정하다.\\n피스톤을 민 뒤 계가 다시 평형에 이르는 동안 일어나는 일을 가장 잘 예측한 것은?\\n(A) \\\\(\\\\mathrm{NO_2}\\\\) 일부가 \\\\(\\\\mathrm{N_2O_4}\\\\)로 바뀌고 \\\\(K\\\\) 값은 그대로다.\\n(B) \\\\(\\\\mathrm{N_2O_4}\\\\) 일부가 \\\\(\\\\mathrm{NO_2}\\\\)로 바뀌고 \\\\(K\\\\) 값은 그대로다.\\n(C) \\\\(\\\\mathrm{NO_2}\\\\) 일부가 \\\\(\\\\mathrm{N_2O_4}\\\\)로 바뀌고 \\\\(K\\\\) 값이 커진다.\\n(D) 두 기체의 농도가 모두 2배가 되므로 알짜 반응이 없다.", "vocab": [["syringe", "주사기"], ["plunger", "피스톤"]], "solution": "부피가 절반이 되면 두 기체의 농도가 모두 2배가 된다. 이때 반응 지수 \\\\(Q=[\\\\mathrm{N_2O_4}]/[\\\\mathrm{NO_2}]^2\\\\)은 \\\\(2/2^2=1/2\\\\)배가 되어 \\\\(K\\\\)보다 작아진다. \\\\(Q\\\\)가 다시 \\\\(K\\\\)와 같아지려면 생성물이 늘어야 하므로 \\\\(\\\\mathrm{NO_2}\\\\) 일부가 \\\\(\\\\mathrm{N_2O_4}\\\\)로 바뀐다. 평형 상수는 온도가 변할 때만 달라지는데 온도가 일정하므로 \\\\(K\\\\)는 그대로다.", "strategy": "1. 압축 직후의 농도로 반응 지수가 어떻게 달라지는지 셈한다.\\n2. 온도가 바뀌었는지 확인해 평형 상수의 변화를 따로 판단한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'If 0.60 mol of \\(\\mathrm{Cu}(s)\\) reacts completely, what is the amount of \\(\\mathrm{NO}(g)\\) produced?', '\\(\\mathrm{Cu}(s)\\rightarrow \\mathrm{Cu^{2+}}(aq)+2e^-\\)
\\(\\mathrm{NO_3^-}(aq)+4\\,\\mathrm{H^+}(aq)+3e^-\\rightarrow \\mathrm{NO}(g)+2\\,\\mathrm{H_2O}(l)\\)
In a fume hood, a piece of copper metal is added to excess dilute nitric acid. The half-reactions for the process that occurs are represented above.', 'NONE', '["0.20 mol", "0.30 mol", "0.40 mol", "0.90 mol"]', 'C', 1, '정답 (C) 0.40 mol
근거: half-reactions
풀이: 산화에서 잃은 전자 수와 환원에서 얻은 전자 수는 같아야 한다. Cu 0.60 mol은 전자 \\(0.60\\times 2=1.2\\) mol을 내놓는다. NO 1 mol이 생길 때 전자 3 mol이 필요하므로 NO는 \\(1.2/3=0.40\\) mol 생긴다. 전체 반응의 Cu와 NO의 몰비는 3 대 2다.
오답 풀이
(A) 구리 한 개가 전자 두 개를 내놓는 것을 빠뜨리고 \\(0.60/3=0.20\\)으로 셈한 값이다.
(B) 구리 반쪽 반응의 전자 수 2로만 나누어 \\(0.60/2=0.30\\)으로 셈한 값이다.
(D) 몰비를 거꾸로 써서 \\(0.60\\times 3/2=0.90\\)으로 셈한 값이다.
[어휘] half-reactions 반쪽 반응, excess 과량의', 47, '{"translation": "\\\\(\\\\mathrm{Cu}(s)\\\\rightarrow \\\\mathrm{Cu^{2+}}(aq)+2e^-\\\\)\\n\\\\(\\\\mathrm{NO_3^-}(aq)+4\\\\,\\\\mathrm{H^+}(aq)+3e^-\\\\rightarrow \\\\mathrm{NO}(g)+2\\\\,\\\\mathrm{H_2O}(l)\\\\)\\n후드 안에서 구리 조각을 과량의 묽은 질산에 넣는다. 이때 일어나는 과정의 반쪽 반응은 위와 같다.\\n\\\\(\\\\mathrm{Cu}(s)\\\\) 0.60 mol이 모두 반응하면 생기는 \\\\(\\\\mathrm{NO}(g)\\\\)의 양은?\\n(A) 0.20 mol\\n(B) 0.30 mol\\n(C) 0.40 mol\\n(D) 0.90 mol", "vocab": [["half-reactions", "반쪽 반응"], ["excess", "과량의"]], "solution": "산화에서 잃은 전자 수와 환원에서 얻은 전자 수는 같아야 한다. Cu 0.60 mol은 전자 \\\\(0.60\\\\times 2=1.2\\\\) mol을 내놓는다. NO 1 mol이 생길 때 전자 3 mol이 필요하므로 NO는 \\\\(1.2/3=0.40\\\\) mol 생긴다. 전체 반응의 Cu와 NO의 몰비는 3 대 2다.", "strategy": "1. 두 반쪽 반응의 전자 수가 같아지도록 계수를 곱한다.\\n2. 전자를 거쳐 한 물질의 몰수를 다른 물질의 몰수로 바꾼다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A student uses a spectrophotometer to determine the concentration of a blue dye in a sports drink. The other ingredients of the drink also absorb a small amount of light at the wavelength selected. Which of the following should the student use as the blank so that the absorbance reading is due only to the blue dye?', NULL, 'NONE', '["A solution of all the ingredients of the drink except the blue dye, in a matching cuvette", "Distilled water, in a matching cuvette", "The most concentrated standard solution of the blue dye, in a matching cuvette", "No cuvette, so that light passes directly to the detector"]', 'A', 1, '정답 (A) A solution of all the ingredients of the drink except the blue dye, in a matching cuvette
근거: due only to the blue dye
풀이: 바탕 시료(blank)는 분석하려는 물질만 빼고 나머지는 시료와 똑같이 만든 것으로, 분광광도계의 흡광도를 0으로 맞출 때 쓴다. 이 음료에서는 파란 염료뿐 아니라 다른 성분도 빛을 조금 흡수한다. 파란 염료만 뺀 용액으로 0을 맞추면 다른 성분과 시료 셀이 흡수한 몫이 미리 빠지므로, 시료를 쟀을 때 나오는 흡광도는 파란 염료 때문에 생긴 값이다.
오답 풀이
(B) 물로 맞추면 셀의 영향은 없어지지만 음료의 다른 성분이 흡수한 빛이 측정값에 남는다.
(C) 염료가 든 용액을 0으로 잡으면 재려던 염료의 흡광도까지 함께 빠져 버린다.
(D) 셀을 빼고 맞추면 셀의 벽과 용액이 빛을 줄인 몫이 모두 염료의 흡광도로 잡힌다.
[어휘] blank 바탕 시료, cuvette 시료 셀, wavelength 파장', 48, '{"translation": "학생이 분광광도계로 스포츠 음료에 든 파란 염료의 농도를 구하려 한다. 고른 파장에서 음료의 다른 성분도 빛을 조금 흡수한다. 흡광도 측정값이 파란 염료 때문에만 나오도록 하려면 바탕 시료로 무엇을 써야 하는가?\\n(A) 파란 염료만 빼고 음료의 성분을 모두 넣은 용액을 같은 규격의 시료 셀에 담은 것\\n(B) 증류수를 같은 규격의 시료 셀에 담은 것\\n(C) 파란 염료의 가장 진한 표준 용액을 같은 규격의 시료 셀에 담은 것\\n(D) 셀 없이 빛이 검출기로 바로 가게 한 것", "vocab": [["blank", "바탕 시료"], ["cuvette", "시료 셀"], ["wavelength", "파장"]], "solution": "바탕 시료(blank)는 분석하려는 물질만 빼고 나머지는 시료와 똑같이 만든 것으로, 분광광도계의 흡광도를 0으로 맞출 때 쓴다. 이 음료에서는 파란 염료뿐 아니라 다른 성분도 빛을 조금 흡수한다. 파란 염료만 뺀 용액으로 0을 맞추면 다른 성분과 시료 셀이 흡수한 몫이 미리 빠지므로, 시료를 쟀을 때 나오는 흡광도는 파란 염료 때문에 생긴 값이다.", "strategy": "1. 빛을 흡수하는 성분을 모두 적는다.\\n2. 재려는 성분 하나만 빠지고 나머지는 그대로인 것을 찾는다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'Experimental data show that all three nitrogen-oxygen bonds in the nitrate ion, \\(\\mathrm{NO_3^{-}}\\), have the same length, which is between the lengths of typical N-O single and double bonds. Which of the following claims is best supported by the data?', NULL, 'NONE', '["Only one oxygen atom is bonded to the nitrogen atom at any given time.", "One fixed double bond is always shorter than the other two bonds.", "All three bonds are ordinary single bonds with no double-bond character.", "Resonance spreads the double-bond character equally over all three bonds."]', 'D', 1, '정답 (D) Resonance spreads the double-bond character equally over all three bonds.
근거: have the same length
풀이: \\(\\mathrm{NO_3^{-}}\\)의 루이스 구조를 그리면 N=O 이중 결합 하나와 N-O 단일 결합 두 개가 있고, 이중 결합의 위치가 다른 구조가 세 가지 나온다. 실제 이온은 이 가운데 하나가 아니라 세 구조를 고르게 섞은 것과 같으며, 이를 공명(resonance)이라고 한다. 이중 결합의 성질이 세 결합에 똑같이 나뉘므로 세 결합의 길이가 같고, 단일 결합보다 짧고 이중 결합보다 길다. 자료와 맞는다.
오답 풀이
(A) 공명 구조에서 달라지는 것은 전자의 위치뿐이다. 산소 원자 세 개는 언제나 질소 원자에 결합해 있다.
(B) 이중 결합 하나가 한자리에 고정되어 있다면 그 결합만 짧아야 한다. 세 결합의 길이가 같다는 자료와 맞지 않는다.
(C) 세 결합이 보통의 단일 결합이라면 길이도 단일 결합과 같아야 한다. 자료에서는 단일 결합보다 짧다.
[어휘] Resonance 공명, nitrate ion 질산 이온, double-bond character 이중 결합의 성질', 49, '{"translation": "실험 자료에 따르면 질산 이온 \\\\(\\\\mathrm{NO_3^{-}}\\\\)의 질소와 산소 사이 세 결합은 길이가 모두 같고, 그 길이는 보통의 N-O 단일 결합과 이중 결합 사이다. 이 자료로 가장 잘 뒷받침되는 주장은?\\n(A) 어느 순간에나 산소 원자 하나만 질소 원자에 결합해 있다.\\n(B) 고정된 이중 결합 하나가 다른 두 결합보다 항상 짧다.\\n(C) 세 결합은 모두 이중 결합의 성질이 전혀 없는 보통의 단일 결합이다.\\n(D) 공명 때문에 이중 결합의 성질이 세 결합에 고르게 퍼져 있다.", "vocab": [["Resonance", "공명"], ["nitrate ion", "질산 이온"], ["double-bond character", "이중 결합의 성질"]], "solution": "\\\\(\\\\mathrm{NO_3^{-}}\\\\)의 루이스 구조를 그리면 N=O 이중 결합 하나와 N-O 단일 결합 두 개가 있고, 이중 결합의 위치가 다른 구조가 세 가지 나온다. 실제 이온은 이 가운데 하나가 아니라 세 구조를 고르게 섞은 것과 같으며, 이를 공명(resonance)이라고 한다. 이중 결합의 성질이 세 결합에 똑같이 나뉘므로 세 결합의 길이가 같고, 단일 결합보다 짧고 이중 결합보다 길다. 자료와 맞는다.", "strategy": "1. 결합 길이가 서로 같은지, 단일 결합과 이중 결합 가운데 어디쯤인지 자료에서 확인한다.\\n2. 루이스 구조 하나로 설명되지 않으면 이중 결합의 위치가 다른 구조를 더 그려 본다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'Hydrogen peroxide decomposes according to the equation \\(2\\,\\mathrm{H_2O_2}(l)\\rightarrow 2\\,\\mathrm{H_2O}(l)+\\mathrm{O_2}(g)\\). Based on the information in the table, what is the value of \\(\\Delta H^{\\circ}\\) for the decomposition reaction?', '|Reaction|\\(\\Delta H^{\\circ}\\) (kJ/mol)|
|\\(\\mathrm{H_2}(g)+\\mathrm{O_2}(g)\\rightarrow \\mathrm{H_2O_2}(l)\\)|-188|
|\\(2\\,\\mathrm{H_2}(g)+\\mathrm{O_2}(g)\\rightarrow 2\\,\\mathrm{H_2O}(l)\\)|-572|', 'NONE', '["-948 kJ/mol", "-384 kJ/mol", "-196 kJ/mol", "+196 kJ/mol"]', 'C', 1, '정답 (C) -196 kJ/mol
근거: decomposition reaction
풀이: 헤스 법칙(Hess’s law)에 따라 반응식을 더하면 엔탈피 변화도 더한다. 첫 반응을 뒤집고 2배 하면 \\(\\Delta H^{\\circ}=+376\\) kJ이다. 여기에 둘째 반응 -572 kJ을 더하면 수소가 지워지고 목표 반응이 된다. \\(376-572=-196\\) kJ/mol이다.
오답 풀이
(A) 첫 반응을 뒤집을 때 부호를 바꾸지 않고 \\(-572-376=-948\\)로 더한 값이다.
(B) 첫 반응을 뒤집었지만 2배 하지 않아 \\(-572+188=-384\\)로 셈한 값이다.
(D) 첫 반응은 뒤집지 않고 2배만 하고 둘째 반응을 뒤집어 \\(-376+572=196\\)으로 셈한 값으로, 목표 반응의 역반응에 해당한다.
[어휘] decomposes 분해된다', 50, '{"translation": "|반응|\\\\(\\\\Delta H^{\\\\circ}\\\\) (kJ/mol)|\\n|\\\\(\\\\mathrm{H_2}(g)+\\\\mathrm{O_2}(g)\\\\rightarrow \\\\mathrm{H_2O_2}(l)\\\\)|-188|\\n|\\\\(2\\\\,\\\\mathrm{H_2}(g)+\\\\mathrm{O_2}(g)\\\\rightarrow 2\\\\,\\\\mathrm{H_2O}(l)\\\\)|-572|\\n과산화 수소는 \\\\(2\\\\,\\\\mathrm{H_2O_2}(l)\\\\rightarrow 2\\\\,\\\\mathrm{H_2O}(l)+\\\\mathrm{O_2}(g)\\\\)에 따라 분해된다. 표의 정보를 바탕으로 할 때 이 분해 반응의 \\\\(\\\\Delta H^{\\\\circ}\\\\) 값은?\\n(A) -948 kJ/mol\\n(B) -384 kJ/mol\\n(C) -196 kJ/mol\\n(D) +196 kJ/mol", "vocab": [["decomposes", "분해된다"]], "solution": "헤스 법칙(Hess’s law)에 따라 반응식을 더하면 엔탈피 변화도 더한다. 첫 반응을 뒤집고 2배 하면 \\\\(\\\\Delta H^{\\\\circ}=+376\\\\) kJ이다. 여기에 둘째 반응 -572 kJ을 더하면 수소가 지워지고 목표 반응이 된다. \\\\(376-572=-196\\\\) kJ/mol이다.", "strategy": "1. 목표 반응식에 있는 물질이 왼쪽과 오른쪽 가운데 어디에 있는지 표시한다.\\n2. 반응을 뒤집으면 부호를 바꾸고 계수를 곱하면 값도 곱한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'Which of the following identifies a solute that is consistent with the diagram and gives the molarity of that solute?', 'The particle diagram represents the ions in a 100. mL sample of an aqueous solution of a strong electrolyte. Each ion shown represents 0.010 mol of that ion. Water molecules are omitted.

[[img:/testprep/img/ap_chem01_51.svg]]', 'NONE', '["\\\\(\\\\mathrm{NaCl}\\\\), 0.30 M", "\\\\(\\\\mathrm{CaCl_2}\\\\), 0.30 M", "\\\\(\\\\mathrm{CaCl_2}\\\\), 0.90 M", "\\\\(\\\\mathrm{Na_2SO_4}\\\\), 0.30 M"]', 'B', 1, '정답 (B) \\(\\mathrm{CaCl_2}\\), 0.30 M
근거: strong electrolyte
풀이: 그림에는 양이온이 3개, 음이온이 6개 있어 두 이온의 비가 1 대 2다. \\(\\mathrm{CaCl_2}\\)는 물에서 \\(\\mathrm{Ca^{2+}}\\) 하나와 \\(\\mathrm{Cl^-}\\) 둘로 나뉘므로 이 비와 맞는다. 녹은 \\(\\mathrm{CaCl_2}\\)는 \\(3\\times 0.010=0.030\\) mol이고 부피가 0.100 L이므로 0.30 M이다.
오답 풀이
(A) 염화 나트륨은 두 이온이 1 대 1로 나와 양이온 3개에 음이온도 3개여야 한다.
(C) 이온 9개를 모두 용질의 양으로 세어 \\(0.090/0.100=0.90\\)으로 셈한 값이다.
(D) 황산 나트륨은 양이온이 2, 음이온이 1의 비로 나와 그림과 개수가 반대다.
[어휘] strong electrolyte 강전해질, molarity 몰 농도, solute 용질', 51, '{"translation": "입자 그림은 강전해질 수용액 100. mL에 든 이온을 나타낸다. 그림의 이온 하나는 그 이온 0.010 mol을 나타낸다. 물 분자는 그리지 않았다. 검은색은 양이온, 흰색은 음이온이다.\\n그림과 맞는 용질과 그 용질의 몰 농도를 옳게 짝지은 것은?\\n(A) \\\\(\\\\mathrm{NaCl}\\\\), 0.30 M\\n(B) \\\\(\\\\mathrm{CaCl_2}\\\\), 0.30 M\\n(C) \\\\(\\\\mathrm{CaCl_2}\\\\), 0.90 M\\n(D) \\\\(\\\\mathrm{Na_2SO_4}\\\\), 0.30 M", "vocab": [["strong electrolyte", "강전해질"], ["molarity", "몰 농도"], ["solute", "용질"]], "solution": "그림에는 양이온이 3개, 음이온이 6개 있어 두 이온의 비가 1 대 2다. \\\\(\\\\mathrm{CaCl_2}\\\\)는 물에서 \\\\(\\\\mathrm{Ca^{2+}}\\\\) 하나와 \\\\(\\\\mathrm{Cl^-}\\\\) 둘로 나뉘므로 이 비와 맞는다. 녹은 \\\\(\\\\mathrm{CaCl_2}\\\\)는 \\\\(3\\\\times 0.010=0.030\\\\) mol이고 부피가 0.100 L이므로 0.30 M이다.", "strategy": "1. 양이온과 음이온을 따로 세어 비를 구한다.\\n2. 이온 수를 화학식 한 단위의 수로 바꾼 뒤 부피로 나눈다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'Buffers P and R are made from the same weak acid and its conjugate base and have equal volumes. A small amount of strong acid or strong base is added to each buffer. Which of the buffers better resists a change in pH, and why?', 'The table gives the composition of two buffers, P and R, at the same temperature.
|Buffer|\\([\\mathrm{HA}]\\) (M)|\\([\\mathrm{A^{-}}]\\) (M)|
|P|0.10|0.10|
|R|0.30|0.30|', 'NONE', '["Both resist equally, because the ratio of base to acid is the same in both buffers.", "Buffer P, because its weak acid has a smaller acid dissociation constant.", "Buffer R, because it contains more moles of both the acid and its conjugate base.", "Buffer P, because its lower concentrations provide more particles to neutralize the added acid or base."]', 'C', 1, '정답 (C) Buffer R, because it contains more moles of both the acid and its conjugate base.
근거: equal volumes
풀이: 완충 용량(buffer capacity)은 pH를 크게 바꾸지 않고 받아들일 수 있는 산이나 염기의 양이다. 넣어 준 산은 짝염기가, 넣어 준 염기는 약산이 없애므로 두 성분의 몰수가 많을수록 완충 용량이 크다. 두 용액의 부피가 같고 R의 농도는 P의 3배이므로 R에는 산과 짝염기가 각각 3배 들어 있다. 농도비가 같아 처음 pH는 같지만, 산이나 염기를 넣었을 때 농도비가 덜 변하는 R의 pH가 더 적게 변한다.
오답 풀이
(A) 농도비가 같으면 처음 pH가 같을 뿐이다. 산이나 염기를 넣었을 때 얼마나 견디는지는 두 성분의 양으로 정해진다.
(B) 두 용액은 같은 약산으로 만들었고 온도도 같으므로 산의 이온화 상수가 같다.
(D) 부피가 같을 때 농도가 낮으면 들어 있는 입자의 수도 적다. P는 산과 짝염기가 R의 3분의 1뿐이다.
[어휘] resists 견디다, conjugate base 짝염기, neutralize 중화하다', 52, '{"translation": "표는 같은 온도에 있는 두 완충 용액 P와 R의 조성이다.\\n|완충 용액|\\\\([\\\\mathrm{HA}]\\\\) (M)|\\\\([\\\\mathrm{A^{-}}]\\\\) (M)|\\n|P|0.10|0.10|\\n|R|0.30|0.30|\\n완충 용액 P와 R은 같은 약산과 그 짝염기로 만들었고 부피가 같다. 각 용액에 강산이나 강염기를 조금 넣는다. pH 변화에 더 잘 견디는 완충 용액과 그 까닭은?\\n(A) 두 용액에서 짝염기와 산의 농도비가 같으므로 똑같이 잘 견딘다.\\n(B) 완충 용액 P, 약산의 이온화 상수가 더 작기 때문이다.\\n(C) 완충 용액 R, 산과 짝염기의 몰수가 모두 더 많기 때문이다.\\n(D) 완충 용액 P, 농도가 낮을수록 넣어 준 산이나 염기를 중화할 입자가 더 많기 때문이다.", "vocab": [["resists", "견디다"], ["conjugate base", "짝염기"], ["neutralize", "중화하다"]], "solution": "완충 용량(buffer capacity)은 pH를 크게 바꾸지 않고 받아들일 수 있는 산이나 염기의 양이다. 넣어 준 산은 짝염기가, 넣어 준 염기는 약산이 없애므로 두 성분의 몰수가 많을수록 완충 용량이 크다. 두 용액의 부피가 같고 R의 농도는 P의 3배이므로 R에는 산과 짝염기가 각각 3배 들어 있다. 농도비가 같아 처음 pH는 같지만, 산이나 염기를 넣었을 때 농도비가 덜 변하는 R의 pH가 더 적게 변한다.", "strategy": "1. 농도비는 처음 pH를, 두 성분의 몰수는 pH 변화에 견디는 정도를 정한다는 점을 나누어 생각한다.\\n2. 부피가 같은지 확인하고 농도로 몰수를 비교한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A catalyst is added to a reversible reaction at constant temperature, and the rate of the reaction increases. Which of the following is changed by the catalyst?', NULL, 'NONE', '["The enthalpy difference between the reactants and the products", "The equilibrium constant of the reaction", "The reaction pathway and its activation energy", "The identities of the substances present at equilibrium"]', 'C', 1, '정답 (C) The reaction pathway and its activation energy
근거: rate of the reaction increases
풀이: 촉매는 활성화 에너지(activation energy)가 더 낮은 다른 반응 경로를 만들어 준다. 그러면 충분한 에너지를 가지고 충돌하는 입자의 비율이 커져 정반응과 역반응이 모두 빨라진다. 반응물과 생성물 자체는 달라지지 않으므로 둘의 엔탈피 차이와 평형 상수는 그대로다. 촉매가 바꾸는 것은 반응이 지나가는 경로와 그 경로의 활성화 에너지다.
오답 풀이
(A) 반응물과 생성물이 그대로이므로 둘의 엔탈피 차이도 그대로다. 에너지 곡선에서는 양 끝의 높이가 아니라 봉우리의 높이가 달라진다.
(B) 촉매는 정반응과 역반응을 같은 배수로 빠르게 하므로 평형 상수는 변하지 않는다. 평형에 더 빨리 이를 뿐이다.
(D) 촉매는 같은 반응물과 생성물 사이의 경로만 바꾸므로 평형에 있는 물질의 종류는 그대로다.
[어휘] catalyst 촉매, reversible reaction 가역 반응, activation energy 활성화 에너지', 53, '{"translation": "일정한 온도에서 가역 반응에 촉매를 넣으니 반응 속도가 커진다. 촉매 때문에 달라지는 것은?\\n(A) 반응물과 생성물의 엔탈피 차이\\n(B) 반응의 평형 상수\\n(C) 반응 경로와 활성화 에너지\\n(D) 평형에서 존재하는 물질의 종류", "vocab": [["catalyst", "촉매"], ["reversible reaction", "가역 반응"], ["activation energy", "활성화 에너지"]], "solution": "촉매는 활성화 에너지(activation energy)가 더 낮은 다른 반응 경로를 만들어 준다. 그러면 충분한 에너지를 가지고 충돌하는 입자의 비율이 커져 정반응과 역반응이 모두 빨라진다. 반응물과 생성물 자체는 달라지지 않으므로 둘의 엔탈피 차이와 평형 상수는 그대로다. 촉매가 바꾸는 것은 반응이 지나가는 경로와 그 경로의 활성화 에너지다.", "strategy": "1. 에너지 곡선을 그려 양 끝의 높이와 봉우리의 높이를 나누어 본다.\\n2. 반응 속도와 관계있는 값인지, 평형과 관계있는 값인지 구별한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A student is given a 5.00 g mixture that contains only sand and salt. The student stirs the mixture with water until all of the salt dissolves, filters the mixture, and dries the sand. The mass of the dry sand is 3.20 g. What is the percent by mass of salt in the original mixture?', NULL, 'NONE', '["0.360 %", "36.0 %", "56.3 %", "64.0 %"]', 'B', 1, '정답 (B) 36.0 %
근거: mass of the dry sand is 3.20 g
풀이: 물에 녹은 소금은 거름종이를 지나 빠져나가고 녹지 않는 모래만 남는다. 처음 혼합물 5.00 g에서 모래가 3.20 g이므로 소금은 \\(5.00-3.20=1.80\\) g이다. 질량 백분율은 구하는 성분의 질량을 처음 혼합물 전체의 질량으로 나누어 100을 곱한 값이므로 \\(1.80/5.00\\times 100=36.0\\)%다.
오답 풀이
(A) \\(1.80/5.00=0.360\\)까지 구하고 100을 곱하지 않은 채 퍼센트 기호만 붙인 값이다.
(C) 소금의 질량을 전체가 아니라 모래의 질량으로 나누어 \\(1.80/3.20\\times 100=56.3\\)으로 셈한 값이다.
(D) 소금이 아니라 모래의 질량 백분율을 구하여 \\(3.20/5.00\\times 100=64.0\\)으로 셈한 값이다.
[어휘] percent by mass 질량 백분율, filters 거르다, mixture 혼합물', 54, '{"translation": "학생이 모래와 소금만 든 혼합물 5.00 g을 받는다. 소금이 모두 녹을 때까지 물에 넣어 젓고, 거른 뒤 모래를 말린다. 마른 모래의 질량은 3.20 g이다. 처음 혼합물에 든 소금의 질량 백분율은?\\n(A) 0.360 %\\n(B) 36.0 %\\n(C) 56.3 %\\n(D) 64.0 %", "vocab": [["percent by mass", "질량 백분율"], ["filters", "거르다"], ["mixture", "혼합물"]], "solution": "물에 녹은 소금은 거름종이를 지나 빠져나가고 녹지 않는 모래만 남는다. 처음 혼합물 5.00 g에서 모래가 3.20 g이므로 소금은 \\\\(5.00-3.20=1.80\\\\) g이다. 질량 백분율은 구하는 성분의 질량을 처음 혼합물 전체의 질량으로 나누어 100을 곱한 값이므로 \\\\(1.80/5.00\\\\times 100=36.0\\\\)%다.", "strategy": "1. 거른 뒤 남은 물질과 물에 녹아 빠져나간 물질이 각각 무엇인지 적는다.\\n2. 나누는 수에 처음 혼합물 전체의 질량을 넣었는지 확인한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A student electroplates a metal key with copper by passing a constant current of 2.00 A through a solution of \\(\\mathrm{CuSO_4}(aq)\\) for 965 s. Assuming that the only reaction at the key is the reduction of \\(\\mathrm{Cu^{2+}}(aq)\\), which of the following is closest to the mass of copper (molar mass 63.55 g/mol) deposited on the key?', NULL, 'NONE', '["0.318 g", "0.636 g", "1.27 g", "2.54 g"]', 'B', 1, '정답 (B) 0.636 g
근거: constant current of 2.00 A
풀이: 흐른 전하는 \\(2.00\\times 965=1930\\) C이다. 패러데이 상수(Faraday’s constant)는 전자 1몰의 전하량 96,485 C이므로 전자는 0.0200 mol이다. \\(\\mathrm{Cu^{2+}}\\) 하나에 전자 2개가 필요해 구리는 0.0100 mol이고 질량은 \\(0.0100\\times 63.55=0.636\\) g이다.
오답 풀이
(A) 전자의 몰수를 2로 한 번 나누어야 하는데 두 번 나누어 구리를 0.00500 mol로 보고 질량을 구한 값이다.
(C) \\(\\mathrm{Cu^{2+}}\\) 하나에 전자 2개가 필요하다는 점을 빠뜨리고, 전자의 몰수 0.0200을 구리의 몰수로 써서 \\(0.0200\\times 63.55\\)로 셈한 값이다.
(D) 2로 나누어야 할 곳에 2를 곱해 구리를 0.0400 mol로 잡고 질량을 구한 값이다.
[어휘] electroplates 전기 도금하다, current 전류', 55, '{"translation": "학생이 \\\\(\\\\mathrm{CuSO_4}(aq)\\\\)에 2.00 A의 일정한 전류를 965초 동안 흘려 금속 열쇠에 구리를 도금한다. 열쇠에서 일어나는 반응이 \\\\(\\\\mathrm{Cu^{2+}}(aq)\\\\)의 환원뿐이라고 할 때 열쇠에 석출된 구리(몰 질량 63.55 g/mol)의 질량에 가장 가까운 값은?\\n(A) 0.318 g\\n(B) 0.636 g\\n(C) 1.27 g\\n(D) 2.54 g", "vocab": [["electroplates", "전기 도금하다"], ["current", "전류"]], "solution": "흐른 전하는 \\\\(2.00\\\\times 965=1930\\\\) C이다. 패러데이 상수(Faraday’s constant)는 전자 1몰의 전하량 96,485 C이므로 전자는 0.0200 mol이다. \\\\(\\\\mathrm{Cu^{2+}}\\\\) 하나에 전자 2개가 필요해 구리는 0.0100 mol이고 질량은 \\\\(0.0100\\\\times 63.55=0.636\\\\) g이다.", "strategy": "1. 전류와 시간을 곱해 전하량을 구하고 전자의 몰수로 바꾼다.\\n2. 이온의 전하로 전자와 금속의 몰비를 정한 뒤 질량을 구한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'Molten sodium chloride is a good conductor of electricity, but solid sodium chloride is not. Which of the following best explains this difference?', NULL, 'NONE', '["The solid does not contain any charged particles.", "Melting converts the ions into neutral atoms.", "The ions are free to move in the molten state.", "Only covalent molecules can carry an electric current in a liquid."]', 'C', 1, '정답 (C) The ions are free to move in the molten state.
근거: Molten sodium chloride
풀이: 전류가 흐르려면 전하를 띤 입자가 움직일 수 있어야 한다. 고체 염화 나트륨에는 \\(\\mathrm{Na^{+}}\\)과 \\(\\mathrm{Cl^{-}}\\)이 있지만 강한 이온 결합으로 정해진 자리에 묶여 있어 전류가 흐르지 않는다. 열을 가해 녹이면 이온이 자리를 벗어나 자유롭게 움직인다. 전압을 걸면 양이온과 음이온이 서로 반대쪽으로 이동하므로 전기가 통한다.
오답 풀이
(A) 고체 염화 나트륨도 \\(\\mathrm{Na^{+}}\\)과 \\(\\mathrm{Cl^{-}}\\)으로 되어 있다. 이온이 없는 것이 아니라 움직이지 못하는 것이다.
(B) 녹는 것은 상변화이므로 이온은 전하를 그대로 띤다. 중성 원자가 되면 오히려 전하를 나를 이온이 없어진다.
(D) 염화 나트륨은 분자가 아니라 이온으로 되어 있다. 전하가 없는 공유 결합 분자는 보통 전류를 나르지 못한다.
[어휘] Molten 용융된(열로 녹은), conductor 도체, electric current 전류', 56, '{"translation": "용융된 염화 나트륨은 전기를 잘 통하지만 고체 염화 나트륨은 전기를 통하지 않는다. 이 차이를 가장 잘 설명한 것은?\\n(A) 고체에는 전하를 띤 입자가 없다.\\n(B) 녹으면 이온이 중성 원자로 바뀐다.\\n(C) 용융 상태에서는 이온이 자유롭게 움직일 수 있다.\\n(D) 액체에서는 공유 결합 분자만 전류를 나를 수 있다.", "vocab": [["Molten", "용융된(열로 녹은)"], ["conductor", "도체"], ["electric current", "전류"]], "solution": "전류가 흐르려면 전하를 띤 입자가 움직일 수 있어야 한다. 고체 염화 나트륨에는 \\\\(\\\\mathrm{Na^{+}}\\\\)과 \\\\(\\\\mathrm{Cl^{-}}\\\\)이 있지만 강한 이온 결합으로 정해진 자리에 묶여 있어 전류가 흐르지 않는다. 열을 가해 녹이면 이온이 자리를 벗어나 자유롭게 움직인다. 전압을 걸면 양이온과 음이온이 서로 반대쪽으로 이동하므로 전기가 통한다.", "strategy": "1. 그 물질에서 전하를 나를 수 있는 입자가 이온인지 전자인지 찾는다.\\n2. 고체와 액체에서 그 입자가 자유롭게 움직일 수 있는지 비교한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A saturated solution of a slightly soluble salt is in contact with excess solid, as represented by \\(\\mathrm{MX}(s)\\rightleftharpoons \\mathrm{M^{+}}(aq)+\\mathrm{X^{-}}(aq)\\). A small amount of a very soluble salt that contains \\(\\mathrm{X^{-}}\\) is added at constant temperature and volume. Assuming that no other reactions occur, which of the following describes what happens?', NULL, 'NONE', '["The value of \\\\(K_{sp}\\\\) increases because more \\\\(\\\\mathrm{X^{-}}\\\\) is present.", "More \\\\(\\\\mathrm{MX}(s)\\\\) dissolves because \\\\(Q\\\\) is greater than \\\\(K_{sp}\\\\).", "Some \\\\(\\\\mathrm{MX}(s)\\\\) precipitates, and the concentration of \\\\(\\\\mathrm{M^{+}}\\\\) decreases.", "Nothing changes because \\\\(\\\\mathrm{MX}(s)\\\\) is not included in the equilibrium expression."]', 'C', 1, '정답 (C) Some \\(\\mathrm{MX}(s)\\) precipitates, and the concentration of \\(\\mathrm{M^{+}}\\) decreases.
근거: very soluble salt
풀이: 포화 용액에서는 \\([\\mathrm{M^{+}}][\\mathrm{X^{-}}]=K_{sp}\\)다. \\(\\mathrm{X^{-}}\\)가 든 염을 넣으면 \\([\\mathrm{X^{-}}]\\)가 커져 이온 농도의 곱 \\(Q\\)가 \\(K_{sp}\\)보다 커진다. 그러면 \\(\\mathrm{M^{+}}\\)과 \\(\\mathrm{X^{-}}\\)가 결합해 고체 \\(\\mathrm{MX}\\)로 석출되면서 \\(Q\\)가 다시 \\(K_{sp}\\)와 같아진다. 이 과정에서 \\(\\mathrm{M^{+}}\\)이 쓰이므로 농도가 작아진다. 이처럼 같은 이온을 넣었을 때 염의 용해도가 작아지는 것을 공통 이온 효과(common-ion effect)라고 한다.
오답 풀이
(A) \\(K_{sp}\\)는 온도가 변할 때만 달라진다. 온도가 일정하므로 이온을 더 넣어도 값은 그대로다.
(B) \\(Q\\)가 \\(K_{sp}\\)보다 크다는 판단은 맞다. 그러나 고체가 더 녹으면 \\(Q\\)가 더 커지므로, 반대로 고체가 석출되어야 한다.
(D) 고체는 평형식에 들어가지 않지만 \\(\\mathrm{X^{-}}\\)의 농도는 들어간다. \\(\\mathrm{X^{-}}\\)를 넣었으므로 평형이 이동한다.
[어휘] saturated solution 포화 용액, precipitates 석출되다, slightly soluble 조금만 녹는', 57, '{"translation": "조금만 녹는 염의 포화 용액이 녹지 않은 고체와 함께 있으며 \\\\(\\\\mathrm{MX}(s)\\\\rightleftharpoons \\\\mathrm{M^{+}}(aq)+\\\\mathrm{X^{-}}(aq)\\\\)로 나타낸다. 온도와 부피를 일정하게 하고 \\\\(\\\\mathrm{X^{-}}\\\\)가 든 아주 잘 녹는 염을 조금 넣는다. 다른 반응은 없다고 할 때 일어나는 일을 옳게 설명한 것은?\\n(A) \\\\(\\\\mathrm{X^{-}}\\\\)가 많아지므로 \\\\(K_{sp}\\\\) 값이 커진다.\\n(B) \\\\(Q\\\\)가 \\\\(K_{sp}\\\\)보다 크므로 \\\\(\\\\mathrm{MX}(s)\\\\)가 더 녹는다.\\n(C) \\\\(\\\\mathrm{MX}(s)\\\\) 일부가 석출되고 \\\\(\\\\mathrm{M^{+}}\\\\)의 농도가 작아진다.\\n(D) \\\\(\\\\mathrm{MX}(s)\\\\)가 평형식에 들어가지 않으므로 아무 변화가 없다.", "vocab": [["saturated solution", "포화 용액"], ["precipitates", "석출되다"], ["slightly soluble", "조금만 녹는"]], "solution": "포화 용액에서는 \\\\([\\\\mathrm{M^{+}}][\\\\mathrm{X^{-}}]=K_{sp}\\\\)다. \\\\(\\\\mathrm{X^{-}}\\\\)가 든 염을 넣으면 \\\\([\\\\mathrm{X^{-}}]\\\\)가 커져 이온 농도의 곱 \\\\(Q\\\\)가 \\\\(K_{sp}\\\\)보다 커진다. 그러면 \\\\(\\\\mathrm{M^{+}}\\\\)과 \\\\(\\\\mathrm{X^{-}}\\\\)가 결합해 고체 \\\\(\\\\mathrm{MX}\\\\)로 석출되면서 \\\\(Q\\\\)가 다시 \\\\(K_{sp}\\\\)와 같아진다. 이 과정에서 \\\\(\\\\mathrm{M^{+}}\\\\)이 쓰이므로 농도가 작아진다. 이처럼 같은 이온을 넣었을 때 염의 용해도가 작아지는 것을 공통 이온 효과(common-ion effect)라고 한다.", "strategy": "1. 염을 넣은 직후 어느 이온의 농도가 커졌는지 적고 이온 농도의 곱을 용해도곱과 비교한다.\\n2. 이온 농도의 곱이 더 크면 고체가 생기고, 더 작으면 고체가 녹는다고 판단한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'Assuming ideal behavior, what is the partial pressure of helium in the container?', 'The particle diagram represents a mixture of helium, neon, and argon in a rigid container. The total pressure of the mixture is 3.00 atm.

[[img:/testprep/img/ap_chem01_58.svg]]', 'NONE', '["0.75 atm", "1.00 atm", "1.25 atm", "1.50 atm"]', 'B', 1, '정답 (B) 1.00 atm
근거: total pressure of the mixture is 3.00 atm
풀이: 이상 기체 혼합물에서 한 기체의 분압(partial pressure)은 전체 압력에 그 기체의 몰 분율을 곱한 값이다. 그림에는 헬륨 4개, 네온 5개, 아르곤 3개로 모두 12개가 있다. 헬륨의 분압은 \\(3.00\\times 4/12=1.00\\) atm이다.
오답 풀이
(A) 범례를 바꾸어 읽어 아르곤 3개로 \\(3.00\\times 3/12=0.75\\)를 구한 값이다.
(C) 범례를 바꾸어 읽어 네온 5개로 \\(3.00\\times 5/12=1.25\\)를 구한 값이다.
(D) 전체 입자 수에 헬륨을 넣지 않고 \\(3.00\\times 4/8=1.50\\)으로 셈한 값이다.
[어휘] partial pressure 분압, mixture 혼합물', 58, '{"translation": "입자 그림은 부피가 변하지 않는 용기에 든 헬륨, 네온, 아르곤의 혼합물이다. 혼합물의 전체 압력은 3.00 atm이다. 검은색은 He, 흰색은 Ne, 회색은 Ar이다.\\n이상 기체로 볼 때 용기에 든 헬륨의 분압은?\\n(A) 0.75 atm\\n(B) 1.00 atm\\n(C) 1.25 atm\\n(D) 1.50 atm", "vocab": [["partial pressure", "분압"], ["mixture", "혼합물"]], "solution": "이상 기체 혼합물에서 한 기체의 분압(partial pressure)은 전체 압력에 그 기체의 몰 분율을 곱한 값이다. 그림에는 헬륨 4개, 네온 5개, 아르곤 3개로 모두 12개가 있다. 헬륨의 분압은 \\\\(3.00\\\\times 4/12=1.00\\\\) atm이다.", "strategy": "1. 범례를 확인하고 종류마다 입자를 센다.\\n2. 구하는 기체의 수를 전체 입자 수로 나누어 전체 압력에 곱한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A student makes observations of four samples in the laboratory. Which of the following observations provides the best evidence that a chemical change took place?', NULL, 'NONE', '["Water is heated to 100°C at 1 atm, and bubbles form throughout the liquid.", "Solid iodine is warmed, and the purple vapor forms gray crystals on a cold surface.", "Sugar dissolves in water, and the solid is recovered after the water evaporates.", "A green powder is heated, and it turns black as it releases a gas that makes limewater cloudy."]', 'D', 1, '정답 (D) A green powder is heated, and it turns black as it releases a gas that makes limewater cloudy.
근거: chemical change
풀이: 화학 변화에서는 원자 사이의 결합이 달라져 새로운 물질이 생긴다. 초록색 가루가 검게 변하면서 석회수를 흐리게 하는 기체, 곧 이산화 탄소가 나왔다면 처음에 없던 물질이 생긴 것이다. 끓음, 승화, 용해에서는 물질의 종류가 그대로다.
오답 풀이
(A) 끓는점에서 생기는 기포는 물이 수증기로 바뀐 것이며 물 분자는 그대로 남아 있다.
(B) 아이오딘이 승화했다가 다시 고체가 된 것이어서 색이 달라 보여도 같은 물질이다.
(C) 물을 증발시켜 설탕을 되찾았으므로 녹는 동안 설탕 분자가 바뀌지 않았다.
[어휘] chemical change 화학 변화, limewater 석회수, vapor 증기', 59, '{"translation": "학생이 실험실에서 네 시료를 관찰한다. 화학 변화가 일어났다는 가장 좋은 증거가 되는 관찰은?\\n(A) 1 atm에서 물을 100°C까지 가열하니 액체 전체에서 기포가 생긴다.\\n(B) 고체 아이오딘을 데우니 보라색 증기가 나오고, 이 증기가 차가운 표면에서 회색 결정이 된다.\\n(C) 설탕이 물에 녹고, 물이 증발한 뒤 고체를 되찾는다.\\n(D) 초록색 가루를 가열하니 검게 변하면서 석회수를 흐리게 하는 기체가 나온다.", "vocab": [["chemical change", "화학 변화"], ["limewater", "석회수"], ["vapor", "증기"]], "solution": "화학 변화에서는 원자 사이의 결합이 달라져 새로운 물질이 생긴다. 초록색 가루가 검게 변하면서 석회수를 흐리게 하는 기체, 곧 이산화 탄소가 나왔다면 처음에 없던 물질이 생긴 것이다. 끓음, 승화, 용해에서는 물질의 종류가 그대로다.", "strategy": "1. 변화가 끝난 뒤의 물질이 처음과 같은 물질인지 묻는다.\\n2. 상태가 바뀌거나 녹은 것과 새 물질이 생긴 것을 구분한다."}'),
(@ap, 'MC', 'AP_CHEM_MC', 'A student titrates a weak acid with a strong base. The pH at the equivalence point is 8.4, and the pH rises sharply from 7.6 to 9.2 near that point. For which of the following indicators does the entire color change occur within the sharp rise in pH?', '|Indicator|pH range of color change|
|L|4.0–5.6|
|M|6.7–8.5|
|N|7.9–8.9|
|P|8.7–10.3|', 'NONE', '["L", "M", "N", "P"]', 'C', 1, '정답 (C) N
근거: changes color entirely within the sharp rise in pH
풀이: 지시약은 정해진 pH 범위에서 색이 변한다. 색이 변하는 범위 전체가 pH가 급격히 오르는 구간에 들어 있으면, 염기 한두 방울에 색이 완전히 바뀌어 당량점을 정확히 찾을 수 있다. 그러려면 변색 범위의 시작이 7.6 이상이고 끝이 9.2 이하여야 한다. N의 변색 범위 7.9–8.9는 \\(7.6<7.9<8.9<9.2\\)이므로 이 조건에 맞고, 당량점의 pH인 8.4도 들어 있다.
오답 풀이
(A) 변색이 끝나는 5.6도 급격한 상승이 시작되는 7.6보다 낮아 당량점보다 훨씬 먼저 색이 변한다.
(B) 당량점 8.4는 들어 있지만 변색이 시작되는 6.7이 7.6보다 낮아 상승 구간을 벗어난다.
(D) 변색이 시작되는 8.7은 안에 있지만 끝나는 10.3이 9.2보다 높아 상승 구간을 벗어난다.
[어휘] indicator 지시약, equivalence point 당량점', 60, '{"translation": "|지시약|색이 변하는 pH 범위|\\n|L|4.0–5.6|\\n|M|6.7–8.5|\\n|N|7.9–8.9|\\n|P|8.7–10.3|\\n학생이 약산을 강염기로 적정한다. 당량점의 pH는 8.4이고 그 부근에서 pH가 7.6에서 9.2로 급격히 오른다. 표의 지시약 가운데 색이 변하는 구간 전체가 이 급격한 상승 안에 드는 것은?\\n(A) L\\n(B) M\\n(C) N\\n(D) P", "vocab": [["indicator", "지시약"], ["equivalence point", "당량점"]], "solution": "지시약은 정해진 pH 범위에서 색이 변한다. 색이 변하는 범위 전체가 pH가 급격히 오르는 구간에 들어 있으면, 염기 한두 방울에 색이 완전히 바뀌어 당량점을 정확히 찾을 수 있다. 그러려면 변색 범위의 시작이 7.6 이상이고 끝이 9.2 이하여야 한다. N의 변색 범위 7.9–8.9는 \\\\(7.6<7.9<8.9<9.2\\\\)이므로 이 조건에 맞고, 당량점의 pH인 8.4도 들어 있다.", "strategy": "1. pH가 급격히 오르는 구간의 시작값과 끝값을 적는다.\\n2. 지시약마다 변색 범위의 시작과 끝이 모두 그 안에 드는지 확인한다. 당량점의 pH가 들어 있는 것만으로는 충분하지 않다."}'),
(@ap, 'ESSAY', 'AP_CHEM_FRQ', '(a) Write the balanced equation for the dissolution of \\(\\mathrm{NaD}(s)\\) in water. Include the state of each species.

(b) Describe how the student should prepare the diluted sample from the original solution using volumetric glassware.

(c) Draw a set of labeled axes, plot the data for the five standard solutions, and draw a best-fit line.

(d) The absorbance of the diluted sample is 0.64. Determine the concentration of \\(\\mathrm{D^{-}}\\) in the diluted sample, in mM.

(e) Calculate the concentration of \\(\\mathrm{D^{-}}\\) in the original solution, in M.

(f) Calculate the percent by mass of \\(\\mathrm{NaD}\\) in the powder.

(g) The pipet used to transfer the aliquot was wet with water, which diluted the aliquot. Explain whether the calculated percent by mass of \\(\\mathrm{NaD}\\) is greater than or less than the actual value.

(h) A small region of a dilute solution of \\(\\mathrm{NaD}\\) contains the ions from exactly three formula units of \\(\\mathrm{NaD}\\). Draw all of the solute ions in the region and include a key. Do not include water or the filler.', 'A student determines the percent by mass of a soluble dye salt, \\(\\mathrm{NaD}\\) (molar mass 250.0 g/mol), in a powder. The salt dissociates completely in water, and only \\(\\mathrm{D^{-}}\\) absorbs light at the wavelength used. A 0.125 g sample of the powder, which contains \\(\\mathrm{NaD}\\) and an inert, colorless filler, is completely dissolved in water and diluted to 250.0 mL. The student then transfers a 10.00 mL aliquot of this original solution and dilutes it to 100.0 mL. The absorbances of the standard solutions and the diluted sample are measured in identical 1.00 cm cuvettes.
|Standard concentration (mM)|0.00|0.05|0.10|0.15|0.20|
|Absorbance|0.00|0.20|0.40|0.60|0.80|', 'NONE', NULL, NULL, 0, '가루를 녹이고 묽힌 뒤 흡광도를 재어, 가루에 염료 염이 얼마나 들었는지 구하는 실험이다. 셈은 묽힌 시료의 농도, 처음 용액의 농도, 염의 몰수, 염의 질량, 질량 백분율의 차례로 거슬러 올라간다.
(a) 고체 한 단위가 어떤 이온 몇 개로 나뉘는지 쓰고, 이온의 전하와 상태 (s), (aq)를 빠뜨리지 않는다.
(b) 홀피펫으로 옮기는 부피 10.00 mL와 부피 플라스크에서 맞추는 전체 부피 100.0 mL를 나누어 쓴다. 물을 100 mL 넣는다고 쓰면 전체 부피가 110 mL가 되므로 틀린다.
(c) 가로축은 농도(mM), 세로축은 흡광도다. 흡광도에는 단위가 없다. 원점도 표준 용액의 자료이므로 점으로 찍는다.
(d) 비어-람베르트 법칙(Beer-Lambert law)에 따르면 빛이 지나는 길이와 파장이 같을 때 흡광도는 농도에 비례한다. 그래서 흡광도를 검정선의 기울기로 나누면 농도가 나온다.
(e) 10.00 mL를 100.0 mL로 묽혔으므로 처음 용액은 10배 진하다. mM를 M로 바꾸려면 1000으로 나눈다.
(f) 처음 용액의 전체 부피는 0.2500 L다. 옮긴 부피인 10.00 mL를 쓰는 실수가 많다. 염의 질량을 가루 전체의 질량 0.125 g으로 나눈다.
(g) 피펫에 남은 물이 용액이 들어갈 자리를 차지하므로 옮겨진 염료가 줄어든다. 염료의 양, 흡광도, 농도, 백분율의 차례로 이어서 써야 점수를 얻는다. 부피 플라스크에 물이 조금 남아 있는 것은 어차피 물로 표선까지 채우므로 영향이 없다는 점과 구별한다.
(h) 녹은 염은 이온으로 나뉘어 있으므로 두 종류의 이온을 세 개씩 서로 떨어뜨려 그린다.

채점 기준
(a) [1점] Writes a balanced equation showing \\(\\mathrm{NaD}(s)\\) forming one \\(\\mathrm{Na^{+}}(aq)\\) and one \\(\\mathrm{D^{-}}(aq)\\), with correct charges and states. An equation that shows undissociated \\(\\mathrm{NaD}(aq)\\) as the product does not earn the point. — \\(\\mathrm{NaD}(s)\\)가 \\(\\mathrm{Na^{+}}(aq)\\) 하나와 \\(\\mathrm{D^{-}}(aq)\\) 하나로 나뉘는 식을 전하와 상태까지 옳게 쓴다. 생성물을 이온으로 나누지 않고 \\(\\mathrm{NaD}(aq)\\)로 쓰면 점수가 없다.
(b) [1점] States that 10.00 mL is transferred with a volumetric pipet and diluted to a total volume of 100.0 mL in a volumetric flask. A response that adds 100 mL of water does not earn the point. — 홀피펫으로 10.00 mL를 옮기고, 부피 플라스크에서 전체 부피를 100.0 mL로 맞춘다고 쓴다. 물 100 mL를 넣는다고 쓰면 점수가 없다.
(c) [1점] Plots all five standards on correctly labeled axes, with concentration in mM. A graph that omits the point at the origin or the unit of concentration does not earn the point. — 두 축에 이름과 농도 단위(mM)를 쓰고 표준 용액 다섯 개를 모두 점으로 찍는다. 원점의 점이나 농도 단위를 빠뜨리면 점수가 없다.
(c) [1점] Draws a straight best-fit line that passes through the origin and (0.20, 0.80). Points without a line do not earn the point. — 원점과 (0.20, 0.80)을 지나는 곧은 최적선을 긋는다. 점만 찍고 선을 긋지 않으면 점수가 없다.
(d) [1점] Accept 0.16 mM, or a value read correctly from the student’s line. Restating the absorbance, 0.64, as the concentration does not earn the point. — 0.16 mM을 구하거나, 자신이 그린 선에서 옳게 읽은 값을 쓴다. 흡광도 0.64를 그대로 농도로 적으면 점수가 없다.
(e) [1점] Accept 0.0016 M, or the concentration from part (d) multiplied by ten and converted to M. Dividing by the dilution factor does not earn the point. — 0.0016 M를 구하거나, (d)에서 구한 농도에 10을 곱하고 M로 바꾼다. 묽힌 배수로 나누면 점수가 없다.
(f) [1점] Accept 0.100 g, or a mass calculated correctly from the concentration in part (e) and 0.2500 L. Using the volume of the aliquot does not earn the point. — 염의 질량 0.100 g을 구하거나, (e)의 농도와 전체 부피 0.2500 L로 옳게 셈한 질량을 쓴다. 옮긴 부피 10.00 mL를 쓰면 점수가 없다.
(f) [1점] Accept 80.0, 80. or 80 percent, or a consistent carried mass over 0.125 g times 100. A mass fraction alone fails. Assess significant figures only here, and fail answers reported with more than three significant figures. — 80%를 구하거나, 앞에서 구한 염의 질량을 0.125 g으로 나누고 100을 곱한다. 0.80처럼 백분율로 바꾸지 않으면 점수가 없다. 유효숫자는 시험 전체에서 이 항목에서만 보며 두 자리나 세 자리를 받는다.
(g) [1점] Link less transferred solute to a low absorbance or a low calculated concentration, and conclude that the percentage is underestimated. Direction alone fails. — 옮겨진 용질이 줄어 흡광도가 작아지고 백분율이 실제보다 작게 나온다고 설명한다. 까닭 없이 작다고만 쓰면 점수가 없다.
(h) [1점] Draws three of each ion, all separated, with a key that identifies the ions and their charges. Three bonded pairs do not earn the point. — 두 이온을 세 개씩 모두 떨어뜨려 그리고, 이온의 종류와 전하를 알 수 있는 범례를 붙인다. 두 이온이 붙은 쌍 세 개로 그리면 점수가 없다.

만점 답안
(a) \\(\\mathrm{NaD}(s)\\rightarrow \\mathrm{Na^{+}}(aq)+\\mathrm{D^{-}}(aq)\\)
(b) Rinse a 10.00 mL volumetric pipet with the original solution. Use the pipet to transfer 10.00 mL of the original solution to a 100.0 mL volumetric flask. Add water until the bottom of the meniscus is at the mark. Then stopper the flask and invert it several times to mix the solution.
(c) The horizontal axis is labeled "Concentration (mM)" and the vertical axis is labeled "Absorbance." The five points are plotted, and a straight line is drawn through them from (0, 0) to (0.20, 0.80). The slope of the line is 4.0 per mM.
(d) The concentration is \\(0.64/4.0=0.16\\) mM.
(e) The original solution is \\(100.0/10.00=10.00\\) times as concentrated as the diluted sample, so its concentration is \\(0.16\\times 10.00=1.6\\) mM, which is 0.0016 M.
(f) The mass of \\(\\mathrm{NaD}\\) is \\(0.0016\\times 0.2500\\times 250.0=0.100\\) g. The percent by mass is \\((0.100/0.125)\\times 100=80.0\\)%.
(g) The calculated percent by mass is less than the actual value. Water in the pipet takes the place of some of the original solution, so fewer moles of \\(\\mathrm{D^{-}}\\) are transferred to the flask. The absorbance and the concentration determined from it are too low, so the calculated mass of \\(\\mathrm{NaD}\\) is also too low.
(h) The drawing shows three \\(\\mathrm{Na^{+}}\\) ions and three \\(\\mathrm{D^{-}}\\) ions, all separated from one another, with a key that identifies each ion.

[[img:/testprep/img/ap_chem01_frq1_key1.svg]]

[[img:/testprep/img/ap_chem01_frq1_key2.svg]]

답안 해설
1. (a) 고체 한 단위가 \\(\\mathrm{Na^{+}}\\) 하나와 \\(\\mathrm{D^{-}}\\) 하나로 나뉘는 식을 쓰고 전하와 상태를 모두 적어 1점을 얻는다.
2. (b) 홀피펫으로 10.00 mL를 옮기고 100.0 mL 부피 플라스크의 표선까지 물을 채운다고 써서 1점을 얻는다.
3. (c) 두 축에 이름과 농도 단위를 쓰고 원점을 포함한 다섯 점을 찍어 1점을 얻는다.
4. (c) 다섯 점을 지나는 곧은 선을 그어 1점을 얻는다.
5. (d) 흡광도 0.64를 기울기 4.0으로 나누어 0.16 mM을 구한 데서 1점을 얻는다.
6. (e) 묽힌 배수 10을 곱하고 mM를 M로 바꾸어 0.0016 M를 구한 데서 1점을 얻는다.
7. (f) 처음 용액의 전체 부피 0.2500 L와 몰 질량을 곱해 염의 질량 0.100 g을 구한 첫 문장이 1점이다.
8. (f) 염의 질량을 가루의 질량 0.125 g으로 나누고 100을 곱한 둘째 문장이 1점이다. 유효숫자는 시험 전체에서 이 항목에서만 본다.
9. (g) 옮겨진 염료가 줄어 흡광도가 작아지고, 그래서 백분율이 실제보다 작아진다고 이어 써서 1점을 얻는다.
10. (h) 두 이온을 세 개씩 서로 떨어뜨려 그리고 범례를 붙여 1점을 얻는다.

해석
학생이 가루에 든 수용성 염료 염 \\(\\mathrm{NaD}\\)(몰 질량 250.0 g/mol)의 질량 백분율을 구한다. 이 염은 물에서 완전히 이온으로 나뉘고, 사용한 파장의 빛은 \\(\\mathrm{D^{-}}\\)만 흡수한다. \\(\\mathrm{NaD}\\)와, 반응하지 않고 색이 없는 첨가제가 섞인 가루 시료 0.125 g을 물에 완전히 녹인 뒤 전체 부피를 250.0 mL로 맞춘다. 학생은 이 처음 용액에서 10.00 mL를 옮겨 100.0 mL로 묽힌다. 표준 용액과 묽힌 시료의 흡광도는 똑같은 1.00 cm 시료 셀에서 잰다.
|표준 용액의 농도 (mM)|0.00|0.05|0.10|0.15|0.20|
|흡광도|0.00|0.20|0.40|0.60|0.80|
(a) \\(\\mathrm{NaD}(s)\\)가 물에 녹는 과정의 균형 반응식을 쓰시오. 각 화학종의 상태도 쓰시오.
(b) 부피를 정확히 재는 실험 기구를 써서 처음 용액으로 묽힌 시료를 만드는 방법을 설명하시오.
(c) 이름을 붙인 두 축을 그리고, 표준 용액 다섯 개의 자료를 점으로 찍은 뒤 최적선을 그리시오.
(d) 묽힌 시료의 흡광도는 0.64이다. 묽힌 시료에서 \\(\\mathrm{D^{-}}\\)의 농도를 mM 단위로 구하시오.
(e) 처음 용액에서 \\(\\mathrm{D^{-}}\\)의 농도를 M 단위로 계산하시오.
(f) 가루에 든 \\(\\mathrm{NaD}\\)의 질량 백분율을 계산하시오.
(g) 용액을 옮길 때 쓴 피펫이 물에 젖어 있어 옮긴 용액이 묽어졌다. 계산한 \\(\\mathrm{NaD}\\)의 질량 백분율이 실제 값보다 큰지 작은지 설명하시오.
(h) \\(\\mathrm{NaD}\\)의 묽은 용액 가운데 작은 구역에 \\(\\mathrm{NaD}\\) 화학식 단위 세 개에서 나온 이온이 들어 있다. 이 구역에 있는 용질 이온을 모두 그리고 범례를 붙이시오. 물과 첨가제는 그리지 않는다.', 61, NULL),
(@ap, 'ESSAY', 'AP_CHEM_FRQ', '(a) Calculate the initial concentration of \\(\\mathrm{X_2}\\), in M.

(b) Using the graph, determine the equilibrium concentration of \\(\\mathrm{X_2}\\), in M.

(c) Write the expression for the equilibrium constant, \\(K_c\\), and calculate its value at 500 K.

(d) Calculate the total pressure in the vessel at equilibrium, in atm.

(e) At equilibrium, \\(\\mathrm{X_2}\\) molecules continue to dissociate. Explain why the composition of the mixture nevertheless remains constant.

(f) Calculate the value of \\(\\Delta G^{\\circ}\\) at 500 K, in kJ/mol, from the thermodynamic data.

(g) A student claims that raising the temperature at constant volume increases the amount of \\(\\mathrm{X}\\) present at equilibrium. Do you agree or disagree with the claim? Justify your answer.

(h) The experiment is repeated at 500 K with the same initial amount of \\(\\mathrm{X_2}\\) and a catalyst. Explain how the catalyst affects the time required to reach equilibrium, and explain how it affects the composition of the equilibrium mixture.', 'A sealed, rigid 2.00 L vessel initially contains 0.800 mol of a hypothetical gas, \\(\\mathrm{X_2}(g)\\), and no \\(\\mathrm{X}(g)\\). At 500 K the system reaches equilibrium according to the equation \\(\\mathrm{X_2}(g)\\rightleftharpoons 2\\,\\mathrm{X}(g)\\). The graph shows the concentration of \\(\\mathrm{X}\\) as a function of time. At this temperature the forward reaction has \\(\\Delta H^{\\circ}=+60.0\\) kJ/mol and \\(\\Delta S^{\\circ}=+149.1\\) J/(mol K). Assume that the gases behave ideally, and use \\(R=0.0821\\) L atm/(mol K).

[[img:/testprep/img/ap_chem01_frq2.svg]]', 'NONE', NULL, NULL, 0, '기체 \\(\\mathrm{X_2}\\)가 분해되어 평형에 이르는 과정을 농도, 압력, 자유 에너지, 온도, 촉매의 차례로 묻는다.
(a) 몰수를 용기의 부피 2.00 L로 나눈다. 몰수 0.800을 그대로 농도로 쓰는 실수가 많다.
(b) 그래프에서 더 변하지 않는 수평 부분의 높이가 X의 평형 농도다. \\(\\mathrm{X_2}\\) 하나가 분해되면 X가 두 개 생기므로, 줄어든 \\(\\mathrm{X_2}\\)의 농도는 늘어난 X 농도의 절반이다. 늘어난 값을 모두 빼면 0이 되어 틀린다.
(c) 식을 쓰는 데 1점, 값을 구하는 데 1점이다. 계수 2를 지수로 쓰고, 처음 농도가 아니라 평형 농도를 넣는다.
(d) 전체 압력에는 \\(\\mathrm{X_2}\\)와 X가 모두 들어간다. 두 농도를 더한 값에 \\(RT\\)를 곱한다.
(e) 평형은 반응이 멈춘 상태가 아니다. 정반응과 역반응의 속도가 같아 각 물질이 없어지는 만큼 다시 생긴다고 쓴다. 농도가 서로 같다고 쓰면 틀린다.
(f) 깁스 자유 에너지(Gibbs free energy) 변화는 \\(\\Delta G^{\\circ}=\\Delta H^{\\circ}-T\\Delta S^{\\circ}\\)로 구한다. \\(\\Delta S^{\\circ}\\)의 단위 J를 kJ로 바꾼 뒤 뺀다. 여기서는 열역학 자료로 구하라고 했으므로 (c)의 \\(K_c\\)를 쓰지 않는다. 기체 반응에서 \\(\\Delta G^{\\circ}\\)와 이어지는 평형 상수는 압력으로 나타낸 \\(K_p\\)이므로 \\(K_c\\)를 넣으면 다른 값이 나온다.
(g) 동의한다고 쓰고 정반응이 흡열 반응이라는 근거를 반드시 함께 쓴다. 온도가 높으면 충돌이 빨라진다는 말은 평형의 이동을 설명하지 못한다.
(h) 시간과 조성에 1점씩 있다. 촉매는 정반응과 역반응의 활성화 에너지를 모두 낮추어 평형에 빨리 이르게 하지만, 평형 상수를 바꾸지 않으므로 조성은 같다.

채점 기준
(a) [1점] Accept 0.400 M from moles divided by volume. An answer of 0.800 M does not earn the point. — 몰수를 부피로 나누어 0.400 M를 구한다. 부피로 나누지 않고 0.800 M라고 쓰면 점수가 없다.
(b) [1점] Accept 0.200 M, or the concentration from part (a) minus half the concentration of X read from the plateau of the graph (0.400 M). Subtracting the entire concentration of X does not earn the point. — 그래프의 수평 부분에서 X의 농도 0.400 M를 읽고, 그 절반을 (a)의 농도에서 빼어 0.200 M를 구한다. X의 농도를 모두 빼면 점수가 없다.
(c) [1점] Writes \\(K_c=[\\mathrm{X}]^2/[\\mathrm{X_2}]\\). An expression without the exponent does not earn the point. — \\(K_c=[\\mathrm{X}]^2/[\\mathrm{X_2}]\\)로 쓴다. 지수 2를 빠뜨리면 점수가 없다.
(c) [1점] Accept 0.800, or a value calculated correctly from the concentrations in part (b). Substituting initial concentrations does not earn the point. — 평형 농도를 넣어 0.800을 구하거나, (b)에서 구한 농도로 옳게 셈한 값을 쓴다. 처음 농도를 넣으면 점수가 없다.
(d) [1점] Accept 24.6 atm, or the total concentration of gas from earlier parts multiplied by RT. The partial pressure of only one gas does not earn the point. — 두 기체의 농도를 더해 24.6 atm을 구하거나, 앞에서 구한 농도의 합에 RT를 곱한다. 한 기체의 분압만 구하면 점수가 없다.
(e) [1점] States that the forward and reverse reactions occur at equal rates. Stating that the concentrations are equal or that the reactions have stopped does not earn the point. — 정반응과 역반응의 속도가 같다고 쓴다. 농도가 서로 같다거나 반응이 멈추었다고 쓰면 점수가 없다.
(f) [1점] Accept -14.55 or -14.6 kJ/mol, or the same value in J/mol with its unit. Using 149.1 as kJ per mole per kelvin fails. — 에너지 단위를 맞추어 -14.55 또는 -14.6 kJ/mol을 구한다. \\(\\Delta S^{\\circ}\\)의 J를 kJ로 바꾸지 않으면 점수가 없다.
(g) [1점] Agrees with the claim and states that the forward reaction is endothermic, so a higher temperature favors the formation of X. Agreement without a reason, or a reason based only on faster collisions, does not earn the point. — 동의한다고 쓰고, 정반응이 흡열 반응이므로 온도를 높이면 X가 더 생긴다고 설명한다. 근거가 없거나 충돌이 빨라진다는 말만 쓰면 점수가 없다.
(h) [1점] State that the catalyst lowers the activation energy or speeds the reaction by another pathway, so equilibrium is reached sooner. Stating that only one direction is faster fails. — 활성화 에너지가 낮아져 정반응과 역반응이 모두 빨라지므로 시간이 짧아진다고 설명한다. 한쪽만 빨라진다고 쓰면 점수가 없다.
(h) [1점] State that the final composition is the same, because the equilibrium constant is unchanged or because the catalyst increases the forward and reverse rates by the same factor. A prediction of extra product fails. — 평형 상수가 그대로이거나 양쪽 속도가 같은 배수로 커져 최종 조성이 같다고 썼다.

만점 답안
(a) The initial concentration is \\(0.800/2.00=0.400\\) M.
(b) The graph levels off at \\([\\mathrm{X}]=0.400\\) M. Because 2 mol of X form for every 1 mol of \\(\\mathrm{X_2}\\) that dissociates, the concentration of \\(\\mathrm{X_2}\\) decreases by \\(0.400/2=0.200\\) M. At equilibrium, \\([\\mathrm{X_2}]=0.400-0.200=0.200\\) M.
(c) \\(K_c=[\\mathrm{X}]^2/[\\mathrm{X_2}]=0.400^2/0.200=0.800\\)
(d) The total concentration of gas is \\(0.200+0.400=0.600\\) M, so \\(P=(n/V)RT=0.600\\times 0.0821\\times 500=24.6\\) atm.
(e) At equilibrium the forward and reverse reactions occur at equal rates. \\(\\mathrm{X_2}\\) forms from X atoms as fast as \\(\\mathrm{X_2}\\) dissociates, so there is no net change in the concentrations.
(f) \\(\\Delta G^{\\circ}=\\Delta H^{\\circ}-T\\Delta S^{\\circ}=60.0-500\\times 0.1491=-14.6\\) kJ/mol
(g) I agree. The forward reaction is endothermic, so raising the temperature increases the equilibrium constant and shifts the equilibrium toward the products. The amount of X at equilibrium increases.
(h) The catalyst provides a pathway with a lower activation energy, which increases the rates of both the forward and reverse reactions, so equilibrium is reached in less time. The catalyst does not change the equilibrium constant, so the composition of the equilibrium mixture is the same.

답안 해설
1. (a) 처음 몰수를 부피 2.00 L로 나누어 0.400 M를 구한 데서 1점을 얻는다.
2. (b) 그래프의 수평 부분에서 0.400 M를 읽고 그 절반을 처음 농도에서 빼어 0.200 M를 구한 데서 1점을 얻는다.
3. (c) X의 농도를 제곱한 평형식을 써서 1점을 얻는다.
4. (c) 두 평형 농도를 식에 넣어 0.800을 구한 데서 1점을 얻는다.
5. (d) \\(\\mathrm{X_2}\\)와 X의 농도를 더해 24.6 atm을 구한 데서 1점을 얻는다.
6. (e) 정반응과 역반응의 속도가 같다고 쓴 첫 문장에서 1점을 얻는다.
7. (f) \\(\\Delta S^{\\circ}\\)를 0.1491 kJ/(mol K)로 바꾸어 -14.6 kJ/mol을 구한 데서 1점을 얻는다.
8. (g) 동의한다고 쓰고, 정반응이 흡열 반응이어서 온도를 높이면 생성물이 늘어난다는 근거를 들어 1점을 얻는다.
9. (h) 활성화 에너지가 낮아져 두 방향의 반응이 모두 빨라지므로 시간이 짧아진다고 쓴 첫 문장이 1점이다.
10. (h) 평형 상수가 변하지 않으므로 조성이 같다고 쓴 둘째 문장이 1점이다.

해석
밀폐되어 부피가 변하지 않는 2.00 L 용기에 처음에는 가상의 기체 \\(\\mathrm{X_2}(g)\\) 0.800 mol만 있고 \\(\\mathrm{X}(g)\\)는 없다. 500 K에서 이 계는 \\(\\mathrm{X_2}(g)\\rightleftharpoons 2\\,\\mathrm{X}(g)\\)에 따라 평형에 이른다. 그래프는 \\(\\mathrm{X}\\)의 농도를 시간에 따라 나타낸 것이다. 가로축은 시간(s), 세로축은 \\(\\mathrm{X}\\)의 농도(M)다. 이 온도에서 정반응의 \\(\\Delta H^{\\circ}=+60.0\\) kJ/mol, \\(\\Delta S^{\\circ}=+149.1\\) J/(mol K)이다. 기체는 이상 기체처럼 행동한다고 보고 \\(R=0.0821\\) L atm/(mol K)을 쓰시오.
(a) \\(\\mathrm{X_2}\\)의 처음 농도를 M 단위로 계산하시오.
(b) 그래프를 이용해 평형에서 \\(\\mathrm{X_2}\\)의 농도를 M 단위로 구하시오.
(c) 평형 상수 \\(K_c\\)의 식을 쓰고 500 K에서 그 값을 계산하시오.
(d) 평형에서 용기 속 전체 압력을 atm 단위로 계산하시오.
(e) 평형에서도 \\(\\mathrm{X_2}\\) 분자는 계속 분해된다. 그런데도 혼합물의 조성이 일정한 까닭을 설명하시오.
(f) 열역학 자료를 써서 500 K에서 \\(\\Delta G^{\\circ}\\)의 값을 kJ/mol 단위로 계산하시오.
(g) 학생이 부피를 일정하게 하고 온도를 높이면 평형에서 \\(\\mathrm{X}\\)의 양이 늘어난다고 주장한다. 이 주장에 동의하는가, 동의하지 않는가? 근거를 쓰시오.
(h) 500 K에서 처음 \\(\\mathrm{X_2}\\)의 양을 같게 하고 촉매를 넣어 실험을 되풀이한다. 촉매가 평형에 이르는 데 걸리는 시간에 어떤 영향을 주는지 설명하고, 평형 혼합물의 조성에 어떤 영향을 주는지 설명하시오.', 62, NULL),
(@ap, 'ESSAY', 'AP_CHEM_FRQ', '(a) Identify the metal that is oxidized as the cell operates.

(b) Write the balanced net ionic equation for the reaction that occurs as the cell operates.

(c) Calculate the standard cell potential, in V.

(d) Calculate the standard Gibbs free energy change for the reaction, in kJ per mole of reaction.

(e) Identify the half-cell (M or R) into which anions from the salt bridge move, and explain why they move into that half-cell.

(f) The cell delivers a constant current of 0.500 A for 1,930 s, and no side reactions occur. Calculate the charge transferred, in C, and the mass of M lost from the strip, in g.

(g) Explain how decreasing only the concentration of \\(\\mathrm{R^{+}}\\) affects the cell potential at constant temperature.

(h) After the cell operates, the student weighs the M strip without drying it. The only extra substance on the strip is water. Explain whether the measured mass loss is greater than or less than the actual mass loss.', 'A student constructs a galvanic cell from two hypothetical metals, M (molar mass 64.0 g/mol) and R. A strip of each metal is placed in a separate solution that contains its own ions, and the two solutions are connected by a salt bridge. Only the two half-reactions in the table occur. The cell is initially at standard conditions. Use \\(F=96{,}500\\) C/mol.
|Reduction half-reaction|\\(E^{\\circ}\\) (V)|
|\\(\\mathrm{M^{2+}}(aq)+2e^-\\rightarrow \\mathrm{M}(s)\\)|-0.20|
|\\(\\mathrm{R^{+}}(aq)+e^-\\rightarrow \\mathrm{R}(s)\\)|+0.50|', 'NONE', NULL, NULL, 0, '표준 환원 전위로 전지의 반응을 정하고, 전위, 자유 에너지, 전류와 질량, 농도의 영향까지 차례로 묻는다.
(a), (b) 환원 전위가 큰 R 쪽은 표의 식 그대로 환원이 일어나고, 작은 M 쪽은 식을 뒤집어 산화가 일어난다. M은 전자 2개를 내놓고 \\(\\mathrm{R^{+}}\\)은 1개를 받으므로 R의 식에 2를 곱해 전자를 없앤다.
(c) 환원되는 쪽의 전위에서 산화되는 쪽의 전위를 뺀다. 반응식에 2를 곱했어도 전위에는 2를 곱하지 않는다.
(d) \\(\\Delta G^{\\circ}=-nFE^{\\circ}\\)를 쓴다. 깁스 자유 에너지(Gibbs free energy) 변화가 음수이면 반응이 열역학적으로 유리하다. 이동하는 전자는 2몰이고, 셈한 값의 단위는 J이므로 1000으로 나누어 kJ로 바꾼다.
(e) 염다리에서는 전자가 아니라 이온이 움직인다. 산화가 일어나는 M 쪽 용액에 양이온이 늘어나므로, 전기적으로 중성을 유지하려고 음이온이 그쪽으로 들어간다. 어느 쪽인지와 까닭을 모두 써야 한다.
(f) 전하량은 전류에 시간을 곱한 값이다. 전하량을 \\(F\\)로 나누면 전자의 몰수가 나오고, M 1몰이 전자 2몰을 내놓으므로 다시 2로 나누어 M의 몰수를 구한다.
(g) 네른스트 식(Nernst equation)은 농도가 표준 상태와 다를 때의 전지 전위를 나타내는 식으로, 반응 지수 \\(Q\\)가 커지면 전위가 낮아진다. \\(\\mathrm{R^{+}}\\)은 반응물이므로 농도가 줄면 \\(Q\\)가 커진다.
(h) 질량 감소량은 처음 질량에서 나중 질량을 뺀 값이다. 물이 묻어 나중 질량이 크게 측정되면 뺀 값이 어떻게 되는지 식으로 확인한다.

채점 기준
(a) [1점] Identify M. A reason is not required. R fails. — 표준 환원 전위가 더 작은 M을 쓴다. R이라고 쓰면 점수가 없다.
(b) [1점] Shows \\(\\mathrm{M}(s)\\) and \\(\\mathrm{R^{+}}(aq)\\) as reactants and \\(\\mathrm{M^{2+}}(aq)\\) and \\(\\mathrm{R}(s)\\) as products. The reverse reaction does not earn the point. — 반응물에 \\(\\mathrm{M}(s)\\)와 \\(\\mathrm{R^{+}}(aq)\\), 생성물에 \\(\\mathrm{M^{2+}}(aq)\\)와 \\(\\mathrm{R}(s)\\)를 쓴다. 방향을 반대로 쓰면 점수가 없다.
(b) [1점] Balances atoms and charge with two \\(\\mathrm{R^{+}}\\) and two \\(\\mathrm{R}\\) for each \\(\\mathrm{M}\\). An equation that still contains electrons does not earn the point. — M 하나에 \\(\\mathrm{R^{+}}\\) 둘과 R 둘을 써서 원자 수와 전하를 맞춘다. 식에 전자가 남아 있으면 점수가 없다.
(c) [1점] Accept 0.70 V, or a potential calculated correctly for the direction chosen in part (a). Multiplying a potential by a coefficient does not earn the point. — 0.70 V를 구하거나, (a)에서 고른 방향에 맞게 뺀 값을 쓴다. 전위에 계수를 곱하면 점수가 없다.
(d) [1점] Accept -135.1, -135, or -140 kJ, or a value calculated correctly from \\(-nFE^{\\circ}\\) with earlier answers. An answer without the conversion from J to kJ does not earn the point. — \\(-nFE^{\\circ}\\)로 -135.1, -135 또는 -140 kJ을 구하거나, 앞에서 구한 값을 식에 옳게 넣는다. J를 kJ로 바꾸지 않으면 점수가 없다.
(e) [1점] States that anions move into the half-cell in which oxidation occurs and that they balance the charge of the cations formed there. Claiming that electrons pass through the salt bridge does not earn the point. — 산화가 일어나는 M 반쪽 전지로 음이온이 이동하며, 새로 생긴 양이온의 전하를 맞추기 위해서라고 설명한다. 염다리로 전자가 지나간다고 쓰면 점수가 없다.
(f) [1점] Accept 965 C from current multiplied by time in seconds. Restating the current does not earn the point. — 전류에 시간(초)을 곱해 965 C를 구한다. 전류값만 다시 쓰면 점수가 없다.
(f) [1점] Accept 0.320 g, or the charge from the first step divided by 2F and multiplied by the molar mass. Using one mole of electrons per mole of M does not earn the point. — 0.320 g을 구하거나, 앞에서 구한 전하량을 2F로 나누고 몰 질량을 곱한다. M 1몰이 전자 1몰을 내놓는다고 보면 점수가 없다.
(g) [1점] States that the lower concentration of the reactant \\(\\mathrm{R^{+}}\\) makes \\(Q\\) larger, or brings the cell closer to equilibrium, and concludes that the cell potential decreases. Claiming that the standard potential changes, or citing Le Châtelier’s principle without further explanation, does not earn the point. — 반응물인 \\(\\mathrm{R^{+}}\\)의 농도가 줄어 \\(Q\\)가 커지거나 전지가 평형에 더 가까워지므로 전위가 낮아진다고 설명한다. 표준 전위가 변한다고 쓰거나 르샤틀리에 원리의 이름만 들면 점수가 없다.
(h) [1점] States that the measured final mass is too large, so the calculated mass loss is too small. Mentioning the water without stating the direction of the error does not earn the point. — 나중 질량이 크게 측정되어 질량 감소량이 실제보다 작게 나온다고 설명한다. 물이 묻었다고만 쓰고 큰지 작은지를 쓰지 않으면 점수가 없다.

만점 답안
(a) M is oxidized.
(b) \\(\\mathrm{M}(s)+2\\,\\mathrm{R^{+}}(aq)\\rightarrow \\mathrm{M^{2+}}(aq)+2\\,\\mathrm{R}(s)\\)
(c) \\(E^{\\circ}_{cell}=0.50-(-0.20)=0.70\\) V
(d) \\(\\Delta G^{\\circ}=-nFE^{\\circ}=-2\\times 96500\\times 0.70=-135100\\) J, which is -135 kJ per mole of reaction.
(e) Anions move into the M half-cell. The oxidation of M adds \\(\\mathrm{M^{2+}}\\) ions to that solution, and the anions balance this positive charge so that the solution remains electrically neutral.
(f) \\(q=It=0.500\\times 1930=965\\) C. The amount of electrons is \\(965/96500=0.0100\\) mol. Because 2 mol of electrons are released for every 1 mol of M, the mass of M lost is \\((0.0100/2)\\times 64.0=0.320\\) g.
(g) The reaction quotient is \\(Q=[\\mathrm{M^{2+}}]/[\\mathrm{R^{+}}]^2\\). Decreasing \\([\\mathrm{R^{+}}]\\) increases \\(Q\\). According to the Nernst equation, the cell potential decreases as \\(Q\\) increases, so the cell potential becomes lower.
(h) The measured mass loss is less than the actual mass loss. The water makes the measured final mass too large. The mass loss is the initial mass minus the final mass, so the calculated difference is too small.

답안 해설
1. (a) 환원 전위가 더 작은 M을 골라 1점을 얻는다.
2. (b) M이 산화되어 \\(\\mathrm{M^{2+}}\\)이 되고 \\(\\mathrm{R^{+}}\\)이 환원되어 R이 되는 방향을 옳게 써서 1점을 얻는다.
3. (b) \\(\\mathrm{R^{+}}\\)과 R의 계수를 2로 맞추어 원자 수와 전하가 같고 전자가 남지 않으므로 1점을 얻는다.
4. (c) 전위에 계수를 곱하지 않고 빼어 0.70 V를 구한 데서 1점을 얻는다.
5. (d) 전자 2몰을 쓰고 J를 kJ로 바꾸어 -135 kJ을 구한 데서 1점을 얻는다.
6. (e) M 반쪽 전지를 고르고, 늘어난 \\(\\mathrm{M^{2+}}\\)의 양전하를 음이온이 맞춘다고 설명해 1점을 얻는다.
7. (f) 전류와 시간을 곱해 965 C를 구한 첫 식이 1점이다.
8. (f) 전자의 몰수를 2로 나누어 M의 몰수를 구하고 질량 0.320 g을 구한 데서 1점을 얻는다.
9. (g) \\([\\mathrm{R^{+}}]\\)가 줄어 \\(Q\\)가 커지고 그래서 전위가 낮아진다고 이어 써서 1점을 얻는다.
10. (h) 물 때문에 나중 질량이 크게 측정되어 뺀 값인 질량 감소량이 작아진다고 써서 1점을 얻는다.

해석
학생이 두 가지 가상 금속 M(몰 질량 64.0 g/mol)과 R로 갈바니 전지를 만든다. 각 금속판을 그 금속의 이온이 든 서로 다른 용액에 넣고, 두 용액을 염다리로 연결한다. 표에 있는 두 반쪽 반응만 일어난다. 전지는 처음에 표준 상태다. \\(F=96{,}500\\) C/mol을 쓰시오.
|환원 반쪽 반응|\\(E^{\\circ}\\) (V)|
|\\(\\mathrm{M^{2+}}(aq)+2e^-\\rightarrow \\mathrm{M}(s)\\)|-0.20|
|\\(\\mathrm{R^{+}}(aq)+e^-\\rightarrow \\mathrm{R}(s)\\)|+0.50|
(a) 전지가 작동할 때 산화되는 금속을 쓰시오.
(b) 전지가 작동할 때 일어나는 반응의 균형을 맞춘 알짜 이온 반응식을 쓰시오.
(c) 표준 전지 전위를 V 단위로 계산하시오.
(d) 이 반응의 표준 깁스 자유 에너지 변화를 반응 1몰당 kJ 단위로 계산하시오.
(e) 염다리의 음이온이 이동해 들어가는 반쪽 전지(M 또는 R)를 쓰고, 그쪽으로 이동하는 까닭을 설명하시오.
(f) 전지가 0.500 A의 일정한 전류를 1,930초 동안 내보내며 다른 반응은 일어나지 않는다. 이동한 전하량을 C 단위로, 금속판에서 줄어든 M의 질량을 g 단위로 계산하시오.
(g) 온도를 일정하게 하고 \\(\\mathrm{R^{+}}\\)의 농도만 줄이면 전지 전위가 어떻게 달라지는지 설명하시오.
(h) 전지가 작동한 뒤 학생이 M 금속판을 말리지 않고 질량을 쟀다. 금속판에 더 묻어 있는 물질은 물뿐이다. 측정한 질량 감소량이 실제 질량 감소량보다 큰지 작은지 설명하시오.', 63, NULL),
(@ap, 'ESSAY', 'AP_CHEM_FRQ', '(a) Draw a complete Lewis diagram of \\(\\mathrm{OCS}\\) in which every atom has an octet and a formal charge of zero. Show all bonding and nonbonding electron pairs.

(b) Determine the bond angle in \\(\\mathrm{OCS}\\) and the hybridization of the valence orbitals of the carbon atom.

(c) \\(\\mathrm{CS_2}\\) is nonpolar, but \\(\\mathrm{OCS}\\) is polar. Explain this difference in terms of molecular geometry and bond dipoles.

(d) Using principles of atomic structure and Coulomb’s law, explain why the first ionization energy of sulfur is less than that of oxygen.', 'The molecules \\(\\mathrm{OCS}\\) and \\(\\mathrm{CS_2}\\) each have a central carbon atom. The first ionization energies of oxygen and sulfur are given in the table.
|Element|First ionization energy (kJ/mol)|
|O|1314|
|S|1000|', 'NONE', NULL, NULL, 0, '루이스 구조, 분자 모양과 극성, 이온화 에너지를 차례로 묻는다.
(a)는 원자가 전자 수를 먼저 더한다. 산소 6개, 탄소 4개, 황 6개로 모두 16개이고 전자쌍은 8개다. 가운데 탄소가 양쪽 원자와 이중 결합을 하나씩 만들면 네 쌍이 쓰이고, 남은 네 쌍은 산소와 황에 두 쌍씩 놓는다. 단일 결합과 삼중 결합으로 그린 구조는 옥텟은 되지만 형식 전하가 0이 아니므로 문제의 조건에 맞지 않는다.
(b)는 결합각과 혼성을 모두 써야 점수를 얻는다. 탄소는 이중 결합 두 개를 만들고 비공유 전자쌍이 없으므로 전자가 놓인 방향이 두 곳뿐이다. 두 방향이 서로 가장 멀리 떨어지면 180도가 되고, 방향이 두 곳이면 sp 혼성이다.
(c)는 두 분자가 모두 직선형이라는 점을 먼저 쓴 다음, 양쪽 결합 쌍극자의 크기가 같은지 다른지를 두 분자에서 비교한다. 산소의 전기 음성도가 크다는 말만 쓰고 두 쌍극자가 상쇄되는지를 쓰지 않으면 점수를 얻지 못한다.
(d)는 떼어 낼 전자가 몇째 껍질에 있는지, 핵과의 거리가 얼마나 다른지, 그래서 인력이 어떻게 다른지를 이어서 쓴다. 주기율표에서 아래에 있다는 말은 경향일 뿐 까닭이 아니다.

채점 기준
(a) [1점] Draws O=C=S with two lone pairs on O, two lone pairs on S, and no lone pairs on C, for a total of 16 valence electrons. A structure with a single bond and a triple bond does not earn the point because the formal charges are not all zero. — 가운데 탄소에 이중 결합 두 개를 그리고 산소와 황에 비공유 전자쌍을 두 쌍씩 그린다. 단일 결합과 삼중 결합으로 그리면 형식 전하가 0이 아니므로 점수가 없다.
(b) [1점] Accept 180 degrees and sp, or answers consistent with the diagram in part (a). Giving only one of the two answers does not earn the point. — 결합각 180도와 sp 혼성을 모두 쓴다. (a)에서 그린 구조와 맞으면 받는다. 하나만 쓰면 점수가 없다.
(c) [1점] States that both molecules are linear and that the equal and opposite bond dipoles cancel in \\(\\mathrm{CS_2}\\), while the unequal bond dipoles in \\(\\mathrm{OCS}\\) do not cancel. Naming only the more electronegative atom does not earn the point. — 두 분자가 모두 직선형이고, \\(\\mathrm{CS_2}\\)에서는 크기가 같고 방향이 반대인 결합 쌍극자가 상쇄되지만 \\(\\mathrm{OCS}\\)에서는 크기가 달라 상쇄되지 않는다고 설명한다. 전기 음성도가 큰 원자만 쓰면 점수가 없다.
(d) [1점] States that the outermost electrons of S are in the third shell, farther from the nucleus, so the Coulombic attraction is weaker. Citing only the positions of the elements in the periodic table does not earn the point. — 황의 바깥 전자가 셋째 껍질에 있어 핵에서 더 멀고, 그래서 핵이 당기는 힘이 약하다고 설명한다. 주기율표에서의 위치만 쓰면 점수가 없다.

만점 답안
(a) The diagram shows carbon in the center with a double bond to oxygen and a double bond to sulfur. Oxygen has two lone pairs, sulfur has two lone pairs, and carbon has none. The total number of valence electrons shown is 16.
(b) The bond angle is 180 degrees, and the carbon atom is sp hybridized.
(c) Both molecules are linear. In \\(\\mathrm{CS_2}\\) the two bond dipoles are equal in magnitude and opposite in direction, so they cancel. In \\(\\mathrm{OCS}\\) the C-O and C-S bond dipoles are not equal in magnitude, so they do not cancel, and the molecule has a net dipole moment.
(d) The outermost electrons of sulfur are in the third shell, and those of oxygen are in the second shell. The outermost electrons of sulfur are farther from the nucleus and are shielded by more inner electrons. By Coulomb’s law the attraction is weaker at a greater distance, so less energy is needed to remove an electron from sulfur.

답안 해설
1. (a) 가운데 탄소가 산소, 황과 이중 결합을 하나씩 만들고 산소와 황에 비공유 전자쌍이 두 쌍씩 있어, 옥텟과 형식 전하 0의 조건에 모두 맞으므로 1점을 얻는다.
2. (b) 180도와 sp 혼성을 모두 써서 1점을 얻는다.
3. (c) 두 분자가 모두 직선형임을 밝히고, 결합 쌍극자가 한쪽에서는 상쇄되고 다른 쪽에서는 상쇄되지 않는다고 비교해 1점을 얻는다.
4. (d) 황의 바깥 전자가 셋째 껍질에 있어 핵에서 더 멀고, 그래서 인력이 약하다고 이어 써서 1점을 얻는다.

해석
\\(\\mathrm{OCS}\\)와 \\(\\mathrm{CS_2}\\) 분자는 모두 탄소 원자가 가운데에 있다. 산소와 황의 제1 이온화 에너지는 표와 같다.
|원소|제1 이온화 에너지 (kJ/mol)|
|O|1314|
|S|1000|
(a) 모든 원자가 옥텟을 이루고 형식 전하가 0인 \\(\\mathrm{OCS}\\)의 루이스 구조를 완성하시오. 공유 전자쌍과 비공유 전자쌍을 모두 나타내시오.
(b) \\(\\mathrm{OCS}\\)의 결합각을 구하고, 탄소 원자의 원자가 오비탈이 이루는 혼성 오비탈의 종류를 쓰시오.
(c) \\(\\mathrm{CS_2}\\)는 무극성이지만 \\(\\mathrm{OCS}\\)는 극성이다. 이 차이를 분자 모양과 결합 쌍극자로 설명하시오.
(d) 원자 구조의 원리와 쿨롱 법칙을 써서 황의 제1 이온화 에너지가 산소의 제1 이온화 에너지보다 작은 까닭을 설명하시오.', 64, NULL),
(@ap, 'ESSAY', 'AP_CHEM_FRQ', '(a) Write the balanced equation for the overall reaction.

(b) Identify the intermediate in the mechanism. Justify your answer.

(c) Write the rate law for the overall reaction that is consistent with the mechanism.

(d) In a second experiment at the same temperature, the initial concentration of \\(\\mathrm{H_2}\\) is tripled and the initial concentration of \\(\\mathrm{ICl}\\) is halved. Calculate the factor by which the initial rate changes.', 'Hydrogen gas reacts with iodine monochloride gas. The following two-step mechanism has been proposed for the reaction.
Step 1 (slow): \\(\\mathrm{H_2}(g)+\\mathrm{ICl}(g)\\rightarrow \\mathrm{HI}(g)+\\mathrm{HCl}(g)\\)
Step 2 (fast): \\(\\mathrm{HI}(g)+\\mathrm{ICl}(g)\\rightarrow \\mathrm{I_2}(g)+\\mathrm{HCl}(g)\\)', 'NONE', NULL, NULL, 0, '두 단계 메커니즘에서 전체 반응식, 중간체, 반응 속도식을 차례로 이끌어 내는 문항이다. 반응 메커니즘은 반응이 실제로 어떤 단계를 거쳐 일어나는지 나타낸 것이다.
(a) 두 단계의 식을 더한 뒤, 양쪽에 모두 있는 HI를 지운다. ICl은 두 단계에서 하나씩 쓰이고 HCl도 하나씩 생기므로 계수가 각각 2가 된다.
(b) 중간체는 앞 단계에서 생겨 뒤 단계에서 없어지는 물질이다. HI라고만 쓰거나 전체 반응식에 없다고만 쓰면 부족하다. 1단계에서 생기고 2단계에서 없어진다고 써야 한다. 촉매는 순서가 반대여서 먼저 쓰이고 나중에 다시 생긴다.
(c) 전체 반응의 속도는 가장 느린 단계가 정한다. 1단계는 느린 단계이면서 더 나눌 수 없는 단일 단계이므로 반응물의 계수가 그대로 차수가 된다. 전체 반응식의 계수 2를 ICl의 차수로 쓰는 실수가 가장 많다.
(d) 온도가 같으면 속도 상수 \\(k\\)가 같으므로 농도가 바뀐 배수만 속도식에 넣어 곱한다. \\(\\mathrm{H_2}\\)는 3배, ICl은 0.5배다. 두 배수를 더하지 않는다. 답은 몇 배인지를 나타내므로 단위를 붙이지 않는다.

채점 기준
(a) [1점] Shows one \\(\\mathrm{H_2}\\) and two \\(\\mathrm{ICl}\\) forming one \\(\\mathrm{I_2}\\) and two \\(\\mathrm{HCl}\\). State symbols are not required. An equation that includes \\(\\mathrm{HI}\\) does not earn the point. — \\(\\mathrm{H_2}\\) 하나와 ICl 둘이 반응해 \\(\\mathrm{I_2}\\) 하나와 HCl 둘이 되는 식을 쓴다. 상태는 쓰지 않아도 된다. HI가 식에 남아 있으면 점수가 없다.
(b) [1점] Identifies HI and states that it is produced in step 1 and consumed in step 2. Calling HI a catalyst does not earn the point. — HI라고 쓰고 1단계에서 생기고 2단계에서 없어진다고 설명한다. HI를 촉매라고 쓰면 점수가 없다.
(c) [1점] Writes a rate law that is first order in \\(\\mathrm{H_2}\\) and first order in \\(\\mathrm{ICl}\\), based on step 1. A rate law that is second order in \\(\\mathrm{ICl}\\), based on the overall equation, does not earn the point. — 느린 1단계를 근거로 \\(\\mathrm{H_2}\\)에 대해 1차, ICl에 대해 1차인 속도식을 쓴다. 전체 반응식의 계수를 써서 ICl의 농도를 제곱하면 점수가 없다.
(d) [1점] Accept a factor of 1.5 without units, or a value consistent with the rate law in part (c). Adding the two factors does not earn the point. — 1.5배라고 쓰거나, (c)에서 쓴 속도식에 농도의 배수를 옳게 넣은 값을 쓴다. 두 배수를 더하면 점수가 없다.

만점 답안
(a) \\(\\mathrm{H_2}(g)+2\\,\\mathrm{ICl}(g)\\rightarrow \\mathrm{I_2}(g)+2\\,\\mathrm{HCl}(g)\\)
(b) HI is the intermediate because it is produced in step 1 and consumed in step 2, and it does not appear in the overall equation.
(c) Step 1 is the slow, rate-determining elementary step, so the orders are equal to the coefficients of its reactants: rate \\(=k[\\mathrm{H_2}][\\mathrm{ICl}]\\).
(d) The rate is first order in each reactant, and \\(k\\) is the same because the temperature is the same. The rate changes by a factor of \\(3\\times 0.5=1.5\\), so the new initial rate is 1.5 times the original initial rate.

답안 해설
1. (a) 양쪽에 있는 HI를 지우고 ICl과 HCl의 계수를 각각 2로 합쳐 1점을 얻는다.
2. (b) HI라고 쓰고, 1단계에서 생기고 2단계에서 없어진다는 근거를 들어 1점을 얻는다.
3. (c) 느린 1단계의 반응물인 \\(\\mathrm{H_2}\\)와 ICl의 농도를 각각 한 번씩 곱한 식을 써서 1점을 얻는다.
4. (d) 농도가 바뀐 배수 3과 0.5를 속도식에 넣어 곱하고 1.5배라고 답해 1점을 얻는다.

해석
수소 기체가 일염화 아이오딘 기체와 반응한다. 이 반응에 대해 다음과 같은 두 단계 반응 메커니즘이 제안되었다.
1단계(느림): \\(\\mathrm{H_2}(g)+\\mathrm{ICl}(g)\\rightarrow \\mathrm{HI}(g)+\\mathrm{HCl}(g)\\)
2단계(빠름): \\(\\mathrm{HI}(g)+\\mathrm{ICl}(g)\\rightarrow \\mathrm{I_2}(g)+\\mathrm{HCl}(g)\\)
(a) 전체 반응의 균형 반응식을 쓰시오.
(b) 이 메커니즘의 중간체가 무엇인지 쓰고, 그 근거를 쓰시오.
(c) 이 메커니즘과 맞는 전체 반응의 반응 속도식을 쓰시오.
(d) 같은 온도에서 두 번째 실험을 할 때 \\(\\mathrm{H_2}\\)의 초기 농도는 3배로, \\(\\mathrm{ICl}\\)의 초기 농도는 절반으로 한다. 초기 속도가 몇 배가 되는지 계산하시오.', 65, NULL),
(@ap, 'ESSAY', 'AP_CHEM_FRQ', '(a) Write the balanced equation for the reaction of \\(\\mathrm{HZ}\\) with water.

(b) Calculate the percent ionization of \\(\\mathrm{HZ}\\) in the solution.

(c) Calculate the value of \\(K_a\\) for \\(\\mathrm{HZ}\\). Do not assume that the amount of \\(\\mathrm{HZ}\\) that ionizes is negligible compared with the initial concentration.

(d) The solution is diluted with water at constant temperature. Explain how the dilution affects the percent ionization of \\(\\mathrm{HZ}\\).', 'At a certain temperature, a 0.0800 M aqueous solution of a weak monoprotic acid, \\(\\mathrm{HZ}\\), has \\([\\mathrm{H_3O^{+}}]=0.00200\\) M. Assume that the autoionization of water is negligible.', 'NONE', NULL, NULL, 0, '약산의 이온화 반응식, 이온화 백분율, 이온화 상수, 묽힐 때의 변화를 묻는 문항이다.
(a) 산이 물에 양성자를 주어 \\(\\mathrm{H_3O^{+}}\\)과 짝염기 \\(\\mathrm{Z^{-}}\\)가 생기는 식을 쓴다. 약산은 일부만 이온화하므로 한쪽 화살표가 아니라 가역 반응 기호를 쓴다.
(b) 이온화 백분율은 처음 녹인 산 가운데 이온화한 산의 비율이다. 산 하나가 이온화할 때 \\(\\mathrm{H_3O^{+}}\\) 하나가 생기므로 \\(\\mathrm{H_3O^{+}}\\)의 농도를 처음 농도 0.0800 M로 나누고 100을 곱한다.
(c) 산의 이온화 상수(acid dissociation constant, \\(K_a\\))에는 평형 농도를 넣는다. 이온화한 만큼 산이 줄었으므로 나누는 값은 처음 농도가 아니라 \\(0.0800-0.00200=0.0780\\) M다. 문제에서 이온화한 양을 무시하지 말라고 했으므로 0.0800 M를 쓰면 점수를 얻지 못한다. (b)에서는 처음 농도로, (c)에서는 남은 농도로 나눈다는 차이를 기억한다.
(d) 물을 넣으면 모든 농도가 같은 비율로 줄어든다. 예를 들어 부피를 2배로 하면 두 이온의 농도는 각각 절반이 되어 곱이 4분의 1이 되지만, 산의 농도는 절반만 된다. 그래서 \\(Q\\)가 절반이 되어 \\(K_a\\)보다 작아지고, \\(\\mathrm{HZ}\\)가 더 이온화한다. \\(\\mathrm{H_3O^{+}}\\)의 농도 자체는 묽히기 전보다 작아지므로, 농도와 이온화한 비율을 헷갈리지 않는다. 온도가 같으므로 \\(K_a\\)가 커진다고 쓰면 틀린다.

채점 기준
(a) [1점] Require proton transfer to water forming both \\(\\mathrm{H_3O^{+}}\\) and \\(\\mathrm{Z^{-}}\\). Accept a single or a reversible arrow. State symbols are not required. Missing the conjugate base fails. — 물에 양성자를 주어 짝염기와 하이드로늄 이온이 모두 생기는 반응식을 썼다.
(b) [1점] Accept 2.5 or 2.50 percent using original concentration. A fraction without conversion fails. — 처음 농도로 나누어 2.50%를 구한다. 0.0250처럼 백분율로 바꾸지 않으면 점수가 없다.
(c) [1점] Accept \\(5.13\\times 10^{-5}\\), calculated with 0.0780 M as the equilibrium concentration of \\(\\mathrm{HZ}\\), or a value consistent with earlier work. Using 0.0800 M in the denominator does not earn the point. — 평형에서 남은 산의 농도 0.0780 M로 나누어 \\(5.13\\times 10^{-5}\\)을 구하거나, 앞에서 쓴 값으로 옳게 셈한다. 처음 농도 0.0800 M로 나누면 점수가 없다.
(d) [1점] States that the percent ionization increases and gives a valid reason: \\(Q\\) becomes less than \\(K_a\\), the equilibrium shifts toward the side with more dissolved particles, or a constant \\(K_a\\) with a smaller initial concentration requires a larger ionized fraction. Claiming that \\(K_a\\) increases does not earn the point. — 이온화 백분율이 커진다고 쓰고 옳은 까닭을 든다. \\(Q\\)가 \\(K_a\\)보다 작아진다, 녹아 있는 입자 수가 많아지는 쪽으로 평형이 이동한다, \\(K_a\\)가 일정한데 처음 농도가 작으면 이온화한 비율이 커야 한다 가운데 하나면 된다. \\(K_a\\)가 커진다고 쓰면 점수가 없다.

만점 답안
(a) \\(\\mathrm{HZ}(aq)+\\mathrm{H_2O}(l)\\rightleftharpoons \\mathrm{H_3O^{+}}(aq)+\\mathrm{Z^{-}}(aq)\\)
(b) The percent ionization is \\((0.00200/0.0800)\\times 100=2.50\\)%.
(c) At equilibrium, \\([\\mathrm{H_3O^{+}}]=[\\mathrm{Z^{-}}]=0.00200\\) M and \\([\\mathrm{HZ}]=0.0800-0.00200=0.0780\\) M. \\(K_a=[\\mathrm{H_3O^{+}}][\\mathrm{Z^{-}}]/[\\mathrm{HZ}]=0.00200^2/0.0780=5.13\\times 10^{-5}\\)
(d) The percent ionization increases. Immediately after water is added, all of the concentrations are lower by the same factor. The numerator of \\(Q\\) contains the product of two ion concentrations, and the denominator contains only one concentration, so \\(Q<K_a\\). More \\(\\mathrm{HZ}\\) ionizes to restore equilibrium, so a larger fraction of the acid is ionized.

답안 해설
1. (a) 가역 반응 기호를 쓰고 \\(\\mathrm{H_3O^{+}}\\)과 짝염기 \\(\\mathrm{Z^{-}}\\)를 모두 적어 1점을 얻는다.
2. (b) 이온화한 농도를 처음 농도 0.0800 M로 나누고 100을 곱해 2.50%를 구한 데서 1점을 얻는다.
3. (c) 남은 산의 농도 0.0780 M로 나누어 \\(5.13\\times 10^{-5}\\)을 구한 데서 1점을 얻는다.
4. (d) 묽힌 직후 \\(Q<K_a\\)가 되어 산이 더 이온화하므로 이온화 백분율이 커진다고 이어 써서 1점을 얻는다.

해석
어떤 온도에서 약한 일양성자산 \\(\\mathrm{HZ}\\)의 0.0800 M 수용액은 \\([\\mathrm{H_3O^{+}}]=0.00200\\) M이다. 물의 자동 이온화는 무시한다.
(a) \\(\\mathrm{HZ}\\)와 물의 반응을 나타내는 균형 반응식을 쓰시오.
(b) 이 용액에서 \\(\\mathrm{HZ}\\)의 이온화 백분율을 계산하시오.
(c) \\(\\mathrm{HZ}\\)의 \\(K_a\\) 값을 계산하시오. 이온화한 \\(\\mathrm{HZ}\\)의 양이 처음 농도에 비해 무시할 만큼 작다고 가정하지 않는다.
(d) 온도를 일정하게 하고 물을 넣어 용액을 묽힌다. 묽히면 \\(\\mathrm{HZ}\\)의 이온화 백분율이 어떻게 달라지는지 설명하시오.', 66, NULL),
(@ap, 'ESSAY', 'AP_CHEM_FRQ', '(a) Write the balanced equation for the complete combustion of \\(\\mathrm{C_3H_7OH}(l)\\) in oxygen to form \\(\\mathrm{CO_2}(g)\\) and \\(\\mathrm{H_2O}(l)\\).

(b) Using the graph, determine the maximum temperature change of the water and calculate the thermal energy, in kJ, absorbed by the water.

(c) Calculate the experimental value of the molar enthalpy of combustion of 1-propanol, in kJ/mol. Include the sign in your answer.

(d) After the flame was put out, some 1-propanol evaporated from the wick before the student measured the final mass of the burner. Explain how this error affects the magnitude of the value calculated in part (c).', 'A student uses a small burner to determine the molar enthalpy of combustion of liquid 1-propanol, \\(\\mathrm{C_3H_7OH}(l)\\) (molar mass 60.10 g/mol). The burner heats a metal can that contains 150.0 g of water. The student lights the burner, later puts out the flame, and records the temperature of the water throughout the experiment, as shown in the graph. The specific heat capacity of water is 4.18 J/(g °C).
|Mass of burner and 1-propanol before burning|142.385 g|
|Mass of burner and 1-propanol after burning|141.784 g|

[[img:/testprep/img/ap_chem01_frq7.svg]]', 'NONE', NULL, NULL, 0, '연료를 태워 물을 데우고 그 열로 몰 연소 엔탈피를 구하는 실험이다. 몰 연소 엔탈피는 물질 1몰이 완전 연소할 때의 엔탈피 변화다.
(a)는 탄소, 수소, 산소의 차례로 계수를 맞춘다. 1-프로판올 분자 안에 산소 원자가 하나 있으므로 산소의 계수를 정할 때 이를 빼야 한다.
(b)는 그래프에서 처음 수평 부분의 온도와 가장 높은 온도를 읽어 차를 구한다. 물의 질량 150.0 g을 쓰고 연료의 질량은 쓰지 않는다. J로 나온 값을 1000으로 나누어 kJ로 바꾼다.
(c)는 버너의 질량 차로 탄 연료의 질량을 구하고 몰수로 바꾼 뒤, 열을 몰수로 나눈다. 물이 열을 얻었으므로 반응은 열을 내놓은 것이고 부호는 음수다. 부호를 빠뜨리면 점수를 얻지 못한다.
(d)는 결론만 쓰지 말고 질량, 몰수, 1몰당 값의 차례로 이어서 쓴다. 증발한 양이 탄 양에 함께 들어가 어느 값이 달라지는지를 먼저 밝히는 것이 핵심이다. 물이 흡수한 열은 이 오차로 달라지지 않는다는 점도 함께 적으면 뜻이 분명해진다.

채점 기준
(a) [1점] Accept the coefficients 2, 9, 6, 8 or any correct multiple, including 1, 9/2, 3, 4. State symbols are not required. An equation that does not account for the oxygen atom in 1-propanol does not earn the point. — 계수를 2, 9, 6, 8로 맞춘다. 1, 9/2, 3, 4처럼 같은 비율이면 받는다. 상태는 쓰지 않아도 된다. 1-프로판올 안의 산소를 세지 않아 산소 수가 맞지 않으면 점수가 없다.
(b) [1점] Accept 12.5 kJ (or 12.54 kJ) from a temperature change of 20.0 °C. A temperature change between 19.5 °C and 20.5 °C, giving 12.2 to 12.9 kJ, is also accepted. Using the mass of the fuel instead of the water fails. — 온도 변화 20.0 °C로 12.5 kJ을 구한다. 그래프에서 읽은 온도 변화가 19.5 °C에서 20.5 °C 사이이면 그 값으로 셈한 답도 받는다. 물이 아니라 연료의 질량을 쓰면 점수가 없다.
(c) [1점] Accept -1250 kJ/mol, or the energy in part (b) divided by 0.0100 mol with a negative sign. A positive answer does not earn the point. — -1250 kJ/mol을 구하거나, (b)에서 구한 열을 0.0100 mol로 나누고 음의 부호를 붙인다. 부호가 양수이면 점수가 없다.
(d) [1점] States that the calculated number of moles burned is too large while the energy is unchanged, so the magnitude is too small. Stating the direction of the error without a reason does not earn the point. — 탄 연료의 몰수가 실제보다 크게 나오고 열은 그대로이므로 1몰당 값의 크기가 작아진다고 설명한다. 까닭 없이 작다고만 쓰면 점수가 없다.

만점 답안
(a) \\(2\\,\\mathrm{C_3H_7OH}(l)+9\\,\\mathrm{O_2}(g)\\rightarrow 6\\,\\mathrm{CO_2}(g)+8\\,\\mathrm{H_2O}(l)\\)
(b) The temperature of the water rises from 20.0 °C to a maximum of 40.0 °C, so \\(\\Delta T=20.0\\) °C. \\(q=mc\\Delta T=150.0\\times 4.18\\times 20.0=12500\\) J, which is 12.5 kJ.
(c) The mass burned is \\(142.385-141.784=0.601\\) g, which is \\(0.601/60.10=0.0100\\) mol. The reaction releases the energy that the water absorbs, so \\(\\Delta H=-12.5/0.0100=-1250\\) kJ/mol.
(d) The 1-propanol that evaporated is counted as if it had burned, so the calculated number of moles burned is too large. The thermal energy absorbed by the water is unchanged. Dividing the same energy by too many moles gives a magnitude that is too small.

답안 해설
1. (a) 1-프로판올 분자 안의 산소까지 세어 양쪽의 원자 수가 같은 식을 써서 1점을 얻는다.
2. (b) 그래프에서 온도 변화 20.0 °C를 읽고 물의 질량 150.0 g으로 열을 구해 12.5 kJ로 바꾸어 1점을 얻는다.
3. (c) 탄 연료의 몰수 0.0100 mol로 열을 나누고, 열을 내놓는 반응이므로 음의 부호를 붙여 1점을 얻는다.
4. (d) 증발한 양이 탄 양에 더해져 몰수가 커지고, 열은 그대로이므로 1몰당 값의 크기가 작아진다고 이어 써서 1점을 얻는다.

해석
학생이 작은 버너로 액체 1-프로판올 \\(\\mathrm{C_3H_7OH}(l)\\)(몰 질량 60.10 g/mol)의 몰 연소 엔탈피를 구한다. 버너는 물 150.0 g이 든 금속 깡통을 가열한다. 학생은 버너에 불을 붙였다가 나중에 불을 끄고, 실험하는 동안 물의 온도를 그래프처럼 기록한다. 가로축은 시간(s), 세로축은 물의 온도(°C)다. 물의 비열은 4.18 J/(g °C)이다.
|태우기 전 버너와 1-프로판올의 질량|142.385 g|
|태운 뒤 버너와 1-프로판올의 질량|141.784 g|
(a) \\(\\mathrm{C_3H_7OH}(l)\\)이 산소와 완전 연소하여 \\(\\mathrm{CO_2}(g)\\)와 \\(\\mathrm{H_2O}(l)\\)이 되는 균형 반응식을 쓰시오.
(b) 그래프를 이용해 물의 최대 온도 변화를 구하고, 물이 흡수한 열을 kJ 단위로 계산하시오.
(c) 실험에서 얻은 1-프로판올의 몰 연소 엔탈피를 kJ/mol 단위로 계산하시오. 답에 부호도 쓰시오.
(d) 불을 끈 뒤 학생이 버너의 나중 질량을 재기 전에 1-프로판올 일부가 심지에서 증발했다. 이 오차가 (c)에서 계산한 값의 크기에 어떤 영향을 주는지 설명하시오.', 67, NULL);
