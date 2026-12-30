"""중1 수학 용어 70개와 식 쓰기·풀기 28문항(첫 보기가 정답). build.py가 읽는다."""
# (영어, 한국어, 예)
G={
"수와 계산":[("prime number","소수(약수가 2개인 수)","2, 3, 5, 7"),("decimal","소수(소수점이 있는 수)","0.5"),("factor","약수, 인수","12에는 1, 2, 3, 4, 6, 12"),("multiple","배수","3에는 3, 6, 9"),("prime factorization","소인수분해","12 = 2 × 2 × 3"),("integer","정수","−3, 0, 5"),("rational number","유리수","두 정수의 분수 꼴로 쓸 수 있는 수: 1/2, −0.7, 6"),("positive","양의","+4"),("negative","음의","−4"),("absolute value","절댓값","|−4| = 4"),("number line","수직선","수를 점으로 나타낸 직선"),("fraction","분수","3/4"),("numerator","분자","3/4에서 3"),("denominator","분모","3/4에서 4"),("even number","짝수","2, 4, 6"),("odd number","홀수","1, 3, 5"),("sum","합","2 + 3 = 5에서 5"),("difference","차","7 − 3 = 4에서 4"),("product","곱","2 × 3 = 6에서 6"),("quotient","몫","12 ÷ 3 = 4에서 4"),("remainder","나머지","7 ÷ 3에서 1"),("exponent","지수","2³에서 3"),("squared","제곱한","5² = 25")],
"식과 방정식":[("variable","문자, 변수","x"),("expression","식","5x + 3"),("term","항","5x + 3에서 5x와 3"),("coefficient","계수","5x에서 5"),("constant term","상수항","5x + 3에서 3"),("like terms","동류항","2x와 5x"),("equation","방정식, 등식","2x − 5 = 11"),("both sides","양변","등호의 왼쪽과 오른쪽"),("solve","풀다","x의 값을 구하기"),("solution","해","2x − 5 = 11에서 x = 8"),("substitute","대입하다","x 자리에 2를 넣기"),("twice","두 배","2x"),("less than","~보다 작은, ~에서 뺀","5 less than x는 x − 5"),("more than","~보다 큰, ~에 더한","5 more than x는 x + 5"),("at least","~ 이상","x ≥ 3"),("at most","~ 이하","x ≤ 3")],
"좌표와 비례":[("coordinate","좌표","(3, 2)의 3과 2"),("ordered pair","순서쌍","(3, 2)"),("origin","원점","(0, 0)"),("axis","축","좌표평면의 가로축(x축)과 세로축(y축)"),("quadrant","사분면","좌표평면을 넷으로 나눈 한 칸"),("graph","그래프","두 양의 관계를 나타낸 그림"),("directly proportional","정비례하는","y = 3x"),("inversely proportional","반비례하는","y = 12/x"),("ratio","비","2 : 3"),("rate","비율(단위가 다른 두 양)","시간당 60km")],
"도형":[("angle","각","한 점에서 시작하는 두 반직선이 이루는 도형: ∠ABC"),("right angle","직각","90°"),("parallel","평행한","한 평면에서 만나지 않는 두 직선: ∥"),("perpendicular","수직인","직각으로 만나는 두 직선: ⊥"),("intersect","만나다","두 직선이 한 점을 함께 지난다"),("vertical angles","맞꼭지각","두 직선이 만날 때 마주 보는 두 각"),("corresponding angles","동위각","한 직선이 두 직선과 만날 때 같은 자리의 두 각"),("triangle","삼각형","변이 3개인 도형"),("polygon","다각형","세 개 이상의 선분으로 둘러싸인 도형"),("radius","반지름","원의 중심에서 원 위까지"),("diameter","지름","반지름의 두 배"),("perimeter","둘레의 길이","변의 길이를 모두 더한 것"),("area","넓이","가로 3, 세로 2인 직사각형은 6"),("volume","부피","직육면체는 가로 × 세로 × 높이")],
"자료":[("data","자료","2, 5, 5, 6, 12"),("mean","평균","모두 더해 개수로 나눈 값"),("median","중앙값","차례대로 놓았을 때 가운데 값(짝수 개면 가운데 두 값의 평균)"),("mode","최빈값","가장 자주 나온 값"),("frequency","도수","한 계급에 든 자료의 수"),("table","표","자료를 칸에 정리한 것"),("in order","차례대로","작은 것부터 큰 것으로")],
}
# 3걸음: 문장을 식으로 / 4걸음: 한국어 없이 풀기 (첫 보기가 정답)
W=[("Seven more than a number x",["x + 7","7x","x − 7","7 − x"],"7 more than x는 x에 7을 더한 것이다. x is more than 7은 이와 달리 x > 7이라는 비교이다."),
("Five less than a number x",["x − 5","5 − x","x + 5","5x"],"말이 나온 차례와 반대로, x에서 5를 뺀다."),
("The product of 4 and x",["4x","4 + x","x − 4","4/x"],"product는 곱이다."),
("The sum of x and 9",["x + 9","9x","x − 9","9/x"],"sum은 합이다."),
("Three more than twice a number x",["2x + 3","3x + 2","2(x + 3)","2x − 3"],"twice로 2배를 하고 3을 더한다."),
("Twice the sum of x and 3",["2(x + 3)","2x + 3","x + 6","3x + 2"],"합을 먼저 구하고 2배 하므로 괄호가 필요하다."),
("Half of a number x",["x/2","2x","x − 2","2/x"],"half는 절반이다."),
("A number x divided by 6",["x/6","6/x","6x","x − 6"],"x를 6으로 나누므로 x가 분자이다."),
("The square of a number x",["x²","2x","x + 2","x/2"],"square는 그 수에 그 수를 곱한 것, 곧 x × x이다."),
("x is at least 10",["x ≥ 10","x ≤ 10","x < 10","x = 10"],"적어도 10이므로 10이거나 10보다 크다."),
("x is at most 10",["x ≤ 10","x ≥ 10","x > 10","x = 10"],"많아야 10이므로 10이거나 10보다 작다."),
("Four times a number x is 20.",["4x = 20","x + 4 = 20","4 + 20 = x","x/4 = 20"],"is는 등호로 옮긴다."),
("Six less than three times a number x is 9.",["3x − 6 = 9","6 − 3x = 9","3(x − 6) = 9","3x + 6 = 9"],"3x에서 6을 뺀다."),
("The absolute value of x is 5.",["|x| = 5","x = 5","−x = 5","x² = 5"],"절댓값은 세로줄 두 개로 쓴다. x는 5도 될 수 있고 −5도 될 수 있다.")]
Z=[("What is the greatest prime number less than 20?",["19","17","18","20"],"20보다 작은 가장 큰 소수는 19이다."),
("What is the absolute value of −12?",["12","−12","0","1/12"],"0까지의 거리이므로 12이다."),
("What is the remainder when 29 is divided by 6?",["5","4","1","23"],"6 × 4 = 24이고 29 − 24 = 5이다."),
("How many integers are greater than −3 and less than 2?",["4","3","5","6"],"−2, −1, 0, 1로 네 개이다."),
("What is the coefficient of x in 7 − 4x?",["−4","4","7","3"],"빼기까지 함께 보아 −4이다."),
("Solve 5x − 2 = 18. What is x?",["4","16/5","20","3"],"양변에 2를 더하면 5x = 20, x = 4이다."),
("A number is 6 more than twice 5. What is the number?",["16","13","22","11"],"2 × 5 + 6 = 16이다."),
("What is the y-coordinate of the point (−3, 8)?",["8","−3","5","−8"],"순서쌍의 둘째 수이다."),
("y is directly proportional to x, and y = 12 when x = 3. What is y when x = 5?",["20","14","4","60"],"y = 4x이므로 4 × 5 = 20이다."),
("y is inversely proportional to x, and y = 6 when x = 2. What is y when x = 4?",["3","12","8","24"],"x와 y의 곱이 12이므로 12 ÷ 4 = 3이다."),
("The radius of a circle is 7. What is the diameter?",["14","7","3.5","49"],"지름은 반지름의 두 배이다."),
("A rectangle is 8 units long and 3 units wide. What is its perimeter, in units?",["22","24","11","5"],"8 + 3 + 8 + 3 = 22이다. 24는 넓이이다."),
("What is the median of 7, 2, 9, 4, 3?",["4","9","5","7"],"2, 3, 4, 7, 9로 놓으면 가운데가 4이다. 5는 평균이다."),
("The mean of 5, 8, and x is 7. What is x?",["8","21","7","13"],"합이 21이므로 21 − 13 = 8이다.")]
n=sum(map(len,G.values())); en=[a for v in G.values() for a,_,_ in v]
assert n==70 and len(set(en))==70,n
for s in(W,Z):
    assert all(len(set(c))==4 for _,c,_ in s) and len(s)==14
T=dict(groups=G,write=W,solve=Z)
