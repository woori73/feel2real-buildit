package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.entity.AdmissionsArticle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 「바뀌는 입시」 글 찾기. 질문마다 공개된 글 전체를 읽으므로 매일 올라오는 글은 공개되는 순간부터 찾아진다(따로 넣는 일 없음).
 *
 * <p>점수(BM25): 여러 글에 흔한 말("대입"·"수능")은 낮게, 몇 편에만 나오는 말("학점은행제")은 높게 친다. 제목 4배·요약 2배.
 * 학생 말투("생기부"·"추합"·"미대")는 글에 쓰는 말로 바꿔 함께 찾는다. 모델이 공식 용어를 함께 넘기면 그 말도 같이 쓴다.
 */
final class AdmissionsArticleSearch {
    private AdmissionsArticleSearch() {}

    /** 찾은 글. confident는 제목·요약에 질문의 중요한 말이 있어, 공식 근거가 없을 때 이 글만으로 답해도 되는지. */
    record Hit(AdmissionsArticle article, String text, double score, boolean confident) {}

    record Found(List<Hit> hits, List<String> terms) {}

    static final int LIMIT = 3;
    /** 가장 잘 맞는 글 점수의 이 비율보다 낮은 글은 뺀다. */
    private static final double KEEP = 0.4;
    private static final double MIN_SCORE = 2.0;
    private static final double MIN_HEAD_SHARE = 0.2;
    /** 상담 화면이 질문 뒤에 붙이는 앞 대화 표시. */
    static final String CONTEXT_MARK = "\n상담 문맥:";

    /** 질문 말투라 주제를 가리지 못하는 말. */
    private static final Set<String> NOISE = Set.of(("뭐가 뭐야 뭔가 무슨 어때 어떡해 어떡하 얼마나 얼마 많이 요즘 보통 우리 아이 아이가 애가 애들 진짜 그냥 이제 이번 올해 작년 내년 되면 되나 "
            + "되는 하는 하면 해야 해요 하려 싶은 싶으 싶어요 가려 가려면 가면 가는 가고 가기 나와 나오 넣어 쓰는 써도 받을 받은 받으 보는 보고 봐야 보면 있어 있어요 있는 없어 "
            + "없으 없어지 바뀌 바뀌면 바뀐 바뀌는 달라 달라져 달라지 바꾸 괜찮 유리 불리 불리한 많다 많아 많아요 좋아 나아 알려줘 알려줄래 뭐예요 거예요 학생 학교 대학 대학교 학과 "
            + "정보 내용 설명 질문 방법 정리 자세히 상담 문맥 입시 대입 학년도 모집 요강 모집요강 언제부터 언제까지 언제 어떻게 어디 어디서 어떤 이거 그거 저거 "
            + "이렇게 그렇게 다시 사람 사람이 나서 말고 꼭 아직 필요 준비 저희 제가 그럼 그러면 선생님 엄마 아빠 아들 "
            + "궁금 궁금합니다 알려주세요 관련 경우 정말 혹시 지금 현재 그리고 하지만 합니다 입니다 있습니다 대한 위해 통해 가능").split(" "));

    private static final Pattern ENDING = Pattern.compile(
            "(이에요|예요|인가요|이죠|나요|까요|되나요|있나요|하나요|어요|아요|해요|돼요|대요|데요|던데|는데|인데|려면|으면|죠|요|야|니|냐)$");
    private static final Pattern VERB = Pattern.compile("^(들어가|골라|고르|시작|쓰이|늘어나|줄어|없어진).{0,2}$");
    private static final Pattern NUMBER = Pattern.compile("\\d+(학년도|년|월|일)?");

    /** 학생 말 → 글에 쓰는 말. */
    private record Same(Pattern said, List<String> written) {}

    private static Same same(String said, String... written) {
        return new Same(Pattern.compile(said), List.of(written));
    }

    private static final List<Same> SAME = List.of(
            same("생기부|생활기록부|세특|행특", "학생부"), same("행특", "행동특성"), same("세특", "세부능력"),
            same("(생기부|학생부|생활기록부).{0,8}(들어가|적|쓰|써|남)", "기재", "기록"),
            same("정시.{0,8}(생기부|학생부|내신)", "정시에도", "학생부", "반영"),
            same("학폭", "학교폭력"), same("학종", "학생부종합", "서류평가"), same("자공고", "자율형", "공립고"), same("자사고", "고입"),
            same("추합|이월", "추가합격", "수시 이월"), same("미대|음대|체대", "예체능", "실기"), same("학원비", "학원", "교습비"), same("환불", "돌려받"),
            same("모고|모의고사", "학력평가", "모의평가"), same("이비에스|(?i)ebs", "EBS"), same("카이스트", "KAIST", "과학기술원"),
            same("과탐|사탐", "탐구"), same("(과탐|사탐|탐구).{0,4}(선택|없어)", "통합형", "통합사회", "통합과학"),
            same("알오티씨|학군단", "ROTC"), same("영재고|과고", "영재학교", "과학고"), same("전문대", "전문대학"),
            same("봉사", "창의적 체험활동", "봉사활동"), same("상 받|수상|경시", "교외", "수상"), same("자퇴", "학업중단"), same("전학", "학교를 옮기"),
            same("최저", "수능 최저"), same("고대", "고려대"), same("연대", "연세대"), same("아이비|바칼로레아", "IB"), same("핸드폰|폰", "휴대폰"),
            same("전자기기|스마트워치|에어팟", "부정행위", "시험장"), same("반도체|계약학과", "첨단학과", "계약학과"),
            same("농어촌|기초수급|차상위", "기회균형", "고른기회"), same("특례", "재외국민", "특별전형"), same("독서", "독서활동"),
            same("몇 ?장", "6장"), same("[nN]수|다시 수능", "재수", "졸업생"), same("입결", "입시 결과"),
            same("선택과목|과목.{0,4}(골라|고르|선택)", "과목 선택", "권장과목"), same("논술", "논술전형"), same("[5오]등급|5단계", "내신", "5등급제"),
            same("(고등학교|고교).{0,8}(공짜|무료|등록금|학비)", "고교 무상교육", "학비"), same("고교 선택|고등학교 선택", "고등학교를 고를", "고입"));

    /** 질문에서 글 찾기에 쓸 말. extra는 모델이 함께 넘긴 공식 용어. */
    static List<String> terms(String question, List<String> extra) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        String q = question == null ? "" : question;
        for (String raw : q.replaceAll("[^가-힣a-zA-Z0-9]", " ").split("\\s+")) {
            String stripped = AdmissionsResearchService.stripParticle(raw);
            String t = ENDING.matcher(stripped).replaceAll("");
            if (t.length() < 2) t = stripped;
            if (t.length() >= 3 && (t.endsWith("하") || t.endsWith("되"))) t = t.substring(0, t.length() - 1);
            if (raw.endsWith("평가")) t = raw; // "수행평가"의 "가"는 조사가 아니다.
            if (t.length() < 2 || NOISE.contains(t) || NOISE.contains(raw) || VERB.matcher(t).matches() || NUMBER.matcher(t).matches()) continue;
            out.add(t);
        }
        for (Same s : SAME) if (s.said().matcher(q).find()) out.addAll(s.written());
        if (extra != null) for (String e : extra) {
            if (e != null && e.strip().length() >= 2 && !NUMBER.matcher(e.strip()).matches() && !NOISE.contains(e.strip())) out.add(e.strip());
        }
        return out.stream().limit(24).toList();
    }

    static Found find(List<AdmissionsArticle> published, String question, List<String> extra) {
        String q = question == null ? "" : question;
        int mark = q.indexOf(CONTEXT_MARK);
        List<String> terms = terms(mark < 0 ? q : q.substring(0, mark), extra);
        // "그건 언제야?"처럼 이번 말에 주제가 없으면 앞 대화에서 찾는다.
        if (terms.isEmpty() && mark >= 0) terms = terms(q.substring(mark + CONTEXT_MARK.length()), extra);
        if (terms.isEmpty() || published == null || published.isEmpty()) return new Found(List.of(), terms);

        int n = published.size();
        List<String> bodies = new ArrayList<>(n);
        List<String[]> fields = new ArrayList<>(n);
        double[] length = new double[n];
        double average = 0;
        for (int i = 0; i < n; i++) {
            AdmissionsArticle a = published.get(i);
            String body = org.jsoup.Jsoup.parse(a.getBodyHtml() == null ? "" : a.getBodyHtml()).text();
            bodies.add(body);
            String[] f = {compact(a.getTitle()), compact(a.getSummary()), compact(body)};
            fields.add(f);
            length[i] = f[0].length() * 4.0 + f[1].length() * 2.0 + f[2].length();
            average += length[i] / n;
        }
        double[] total = new double[n];
        double[] head = new double[n];
        double weights = 0;
        for (String term : terms) {
            String k = compact(term);
            int[] tf = counts(fields, k);
            double idf = idf(tf);
            weights += idf;
            for (int i = 0; i < n; i++) if (fields.get(i)[0].contains(k) || fields.get(i)[1].contains(k)) head[i] += idf;
            if (java.util.Arrays.stream(tf).anyMatch(x -> x > 0)) {
                add(total, tf, idf, 1, length, average);
            } else if (k.length() >= 3) {
                // 글에 그대로는 없는 말("지역인재전형")은 두 글자씩 나눠 약하게 찾는다.
                int parts = k.length() - 1;
                for (int j = 0; j < parts; j++) {
                    int[] part = counts(fields, k.substring(j, j + 2));
                    add(total, part, idf(part), 0.6 / parts, length, average);
                }
            }
        }
        double best = java.util.Arrays.stream(total).max().orElse(0);
        double allWeights = weights;
        java.util.function.Predicate<AdmissionsArticle> related = aboutNamedUniversity(q, terms);
        List<Hit> hits = java.util.stream.IntStream.range(0, n).boxed()
                .filter(i -> total[i] >= MIN_SCORE && total[i] >= best * KEEP && related.test(published.get(i)))
                .sorted(Comparator.comparingDouble((Integer i) -> -total[i]))
                .limit(LIMIT)
                .map(i -> new Hit(published.get(i), bodies.get(i), total[i], head[i] >= allWeights * MIN_HEAD_SHARE))
                .toList();
        return new Found(hits, terms);
    }

    /** 특정 대학 이름("서울대")이 아닌 대학 종류. */
    private static final java.util.Set<String> NOT_A_UNIVERSITY = java.util.Set.of("사범대", "간호대", "국립대", "거점국립대", "전문대", "지방대", "의과대", "치과대", "한의대", "이공계대");
    private static final java.util.regex.Pattern UNIVERSITY = java.util.regex.Pattern.compile("[가-힣]{2,}대(학교)?");
    private static final java.util.regex.Pattern YEAR = java.util.regex.Pattern.compile("20\\d\\d");

    /**
     * 대학을 말한 질문이면 제목이 그 대학(물은 학년도와 어긋나지 않는 글)이나 질문 주제를 담은 글만 고른다.
     * "서울대 2027 경영학과 모집 정보"에 다른 이야기인 추가합격 글이 참고로 붙지 않게 한다.
     */
    private static java.util.function.Predicate<AdmissionsArticle> aboutNamedUniversity(String question, List<String> terms) {
        List<String> names = terms.stream().filter(t -> UNIVERSITY.matcher(t).matches() && !NOT_A_UNIVERSITY.contains(t))
                .map(t -> t.endsWith("대학교") ? t.substring(0, t.length() - 2) : t).toList();
        if (names.isEmpty()) return a -> true;
        List<String> topic = terms.stream().filter(t -> !UNIVERSITY.matcher(t).matches() && !t.startsWith("모집")).map(AdmissionsArticleSearch::compact).toList();
        List<String> years = YEAR.matcher(question).results().map(java.util.regex.MatchResult::group).toList();
        return a -> {
            String title = compact(a.getTitle());
            boolean otherYear = !years.isEmpty() && YEAR.matcher(title).find() && years.stream().noneMatch(title::contains);
            return !otherYear && names.stream().anyMatch(title::contains) || topic.stream().anyMatch(title::contains);
        };
    }

    private static String compact(String s) {
        return s == null ? "" : s.replaceAll("\\s+", "");
    }

    private static int[] counts(List<String[]> fields, String k) {
        return fields.stream().mapToInt(f -> 4 * count(f[0], k) + 2 * count(f[1], k) + count(f[2], k)).toArray();
    }

    private static int count(String text, String k) {
        int c = 0;
        for (int i = text.indexOf(k); i >= 0; i = text.indexOf(k, i + k.length())) c++;
        return c;
    }

    private static double idf(int[] tf) {
        long df = java.util.Arrays.stream(tf).filter(x -> x > 0).count();
        return Math.log(1 + (tf.length - df + 0.5) / (df + 0.5));
    }

    private static void add(double[] total, int[] tf, double idf, double weight, double[] length, double average) {
        for (int i = 0; i < total.length; i++) {
            if (tf[i] == 0) continue;
            total[i] += weight * idf * tf[i] * 2.2 / (tf[i] + 1.2 * (0.25 + 0.75 * length[i] / average));
        }
    }
}
