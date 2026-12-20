package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 입시 질문 분석기 (규칙 기반, LLM 호출 없음). 순수 함수라 단위 테스트가 쉽다.
 *
 * <p>질문에서 대학(별칭), 학년도, 의도(학과 모집/전형 요건/일정)와 답변 금지 주제
 * (합격 가능성 판단, 수집하지 않은 자료)를 뽑는다.
 */
public final class AdmissionsQueryParser {

    private AdmissionsQueryParser() {}

    /** 상담이 다루는 학년도. */
    public static final Set<Integer> SUPPORTED_YEARS = Set.of(2027, 2028);

    /**
     * 2028학년도와 같은 제도(내신 5등급제·통합형 수능)를 적용받는 뒤 학년도(현 고1=2029, 예비 고1=2030).
     * 대학별 자료는 아직 없어 2028학년도 자료로 찾고, 답변에서 같은 제도라는 점을 밝힌다.
     */
    public static final Set<Integer> REFORM_LATER_YEARS = Set.of(2029, 2030);

    /** 학년도 값을 상담 학년도로 바꾼다. 2029·2030은 같은 제도인 2028로, 그 밖의 미지원 학년도는 null. */
    static Integer counselingYear(int y) {
        if (SUPPORTED_YEARS.contains(y)) return y;
        if (REFORM_LATER_YEARS.contains(y)) return 2028;
        return null;
    }

    private static final Pattern YEAR = Pattern.compile("(20[2-3]\\d)");

    /**
     * 과거 학년도 표기("2025학년도", "2025년도", "25학년도"). 숫자만 있는 "2022 개정교육과정", "2000명" 같은 표현은
     * 학년도로 보지 않도록 반드시 학년도/년 접미사가 있을 때만 인식한다.
     */
    private static final Pattern YEAR_WITH_SUFFIX = Pattern.compile(
            "(?<!\\d)(20[0-2]\\d)\\s*(?:학년도|학년|년도|년)(?!\\s*개정)");
    private static final Pattern YEAR_TWO_DIGIT = Pattern.compile("(?<![\\d.])(\\d{2})\\s*학년도");

    /** 합격 가능성·합격선·지원 조합 추천 등 판단/예측성 질문 — 답변하지 않는다. */
    private static final Pattern CHANCE = Pattern.compile(
            "합격\\s*(가능|확률|선|컷|권)|지원\\s*가능할까|어디쯤|추천해|소신|안정\\s*지원|상향\\s*지원|하향\\s*지원|붙을까|될까요"
                    + "|^\\s*가능성\\s*[?？]*\\s*$|가능성\\s*(높|낮|어때|얼마)"
                    // 합격을 단정해 달라는 표현(2026-12-02 검색 시험: "학종 합격은 확실하죠?", "정시로 무조건 붙겠죠?")
                    + "|(합격|붙|인서울|들어가|갈\\s*수).{0,15}(확실|무조건|보장)|(확실|무조건|보장).{0,15}(합격|붙|인서울|들어가|갈\\s*수)|붙겠");

    /** 성적을 적고 "가능/이면/인데/정도면"으로 묻는 질문도 합격 가능성 질문으로 본다(예: "수능 백분위 85인데 … 가능성"). */
    private static final Pattern STUDENT_SCORE_CHANCE = Pattern.compile("가능|이면|인데|정도면|으로\\s*(될|갈)");

    /** 수능최저 기준을 묻는 문장의 등급("2개 영역 등급 합 5 이내")은 학생 성적이 아니다. */
    private static final Pattern MIN_STANDARD = Pattern.compile("최저|이내|등급\\s*합|합\\s*[0-9]");

    /**
     * 아직 수집하지 않은 자료(경쟁률·입시결과 등) — 만들어 답하지 않는다.
     * 권장과목은 2028 공식 지식(권장과목 발표 현황·서울대 안내)을 수집했으므로 여기서 막지 않고 근거를 찾아본다(2026-11-22).
     */
    private static final Pattern NOT_COLLECTED = Pattern.compile(
            "경쟁률|입시\\s*결과|입결|충원(?!\\s*(?:\\d+\\s*차\\s*)?합격자?\\s*(?:발표|통보|조회|등록))|등급\\s*컷|평균\\s*등급");

    /**
     * 지난해 입시결과(경쟁률·입결·충원·등급컷) 질문. 영문 'cut'(예: "70% cut 등급")과 "지난해 ○○전형 결과"처럼 사이에 말이 낀 표현도 본다. 대학 입학처 공식 입시결과를 수집한 대학이면 그 자료로 답하고,
     * 없으면 "수집되지 않음"으로 안내한다. 권장 이수 과목은 여기에 들지 않는다(여전히 미수집).
     */
    /** 지난해 입시결과 질문. '충원합격자 발표'처럼 일정을 묻는 말의 '충원'은 넣지 않는다(2026-11-22). */
    private static final Pattern PRIOR_RESULT = Pattern.compile(
            "경쟁률|입시\\s*결과|입결|충원(?!\\s*(?:\\d+\\s*차\\s*)?합격자?\\s*(?:발표|통보|조회|등록))|지원자\\s*(수|몇)|지원\\s*인원|추가\\s*합격\\s*(인원|몇)|등급\\s*컷|평균\\s*등급|[0-9]{2}\\s*%\\s*(컷|[cC][uU][tT])|등급\\s*[cC][uU][tT]|[cC][uU][tT]\\s*등급|커트\\s*라인|(지난해|작년|전년도)[^?.!\\n]{0,20}결과");

    /** 질문 속 2026학년도 표기(입시결과 질문에서는 지원하지 않는 학년도로 보지 않는다). */
    private static final Pattern PRIOR_YEAR_MENTION = Pattern.compile("(?<![\\d.])(?:20)?26(?!\\d)\\s*(?:학년도|년도|년)?");

    /** 전국 단위 총량 통계(수시/정시 비중, 전체 모집인원 등) — 대학을 특정하지 않으면 수집된 자료가 없다. */
    private static final Pattern AGGREGATE_STATS = Pattern.compile(
            "(수시|정시)\\s*(비중|비율|인원)|전체\\s*모집|총\\s*모집|전국|비중|몇\\s*퍼센트|몇\\s*%");

    private static final Pattern SCHEDULE_INTENT = Pattern.compile(
            "일정|언제|접수|원서|발표|마감|까지|입력|등록|며칠|날짜|몇\\s*월");

    private static final Pattern TYPE_INTENT = Pattern.compile(
            "전형|지원\\s*자격|자격|지원\\s*(가능|되나)|수능\\s*최저|최저|수시|논술|학종|교과|면접|서류|검정고시|자율고|N수|재수");

    private static final Pattern QUOTA_INTENT = Pattern.compile(
            "모집|인원|몇\\s*명|뽑|정원|창구|많이");

    /** 일정 제목과 질문에 같이 나오면 같은 일정으로 보는 용어. */
    static final List<String> SCHEDULE_TERMS = List.of(
            "접수", "원서", "입력", "발표", "면접", "논술", "등록", "서류", "합격자", "납부", "실기", "제출", "추가합격", "고사");

    public record Parsed(
            Set<Integer> years,
            List<String> universities,
            List<String> unknownUniversities,
            boolean mentionsUnsupportedYear,
            boolean asksAdmissionChance,
            boolean asksNotCollected,
            boolean asksAggregateStats,
            boolean wantsSchedule,
            boolean wantsType,
            boolean wantsQuota,
            boolean asksPriorResult) {

        /** 질문에 학년도가 명시되지 않았는가. */
        public boolean yearUnspecified() {
            return years.isEmpty();
        }

        /** 질문이 대학을 특정했지만 등록된 자료가 있는 대학이 하나도 없는가. */
        public boolean onlyUnregisteredUniversities() {
            return universities.isEmpty() && !unknownUniversities.isEmpty();
        }
    }

    /**
     * @param question 사용자 질문
     * @param universityNames DB에 저장된 대학 정식 이름들 (별칭 매칭용)
     */
    public static Parsed parse(String question, List<String> universityNames) {
        String q = question == null ? "" : question;
        boolean asksPrior = PRIOR_RESULT.matcher(q).find();
        // 입시결과 질문의 "2026학년도"는 지난해 결과를 묻는 것이라 학년도 판정에서 뺀다(지원하지 않는 학년도로 거절하지 않음).
        String yearText = asksPrior ? PRIOR_YEAR_MENTION.matcher(q).replaceAll(" ") : q;
        Set<Integer> years = new LinkedHashSet<>();
        boolean unsupported = false;
        Matcher m = YEAR.matcher(yearText);
        while (m.find()) {
            Integer y = counselingYear(Integer.parseInt(m.group(1)));
            if (y != null) years.add(y);
            else if (Integer.parseInt(m.group(1)) >= 2026 && Integer.parseInt(m.group(1)) <= 2035) unsupported = true;
        }
        Matcher past = YEAR_WITH_SUFFIX.matcher(yearText);
        while (past.find()) {
            if (counselingYear(Integer.parseInt(past.group(1))) == null) unsupported = true;
        }
        Matcher two = YEAR_TWO_DIGIT.matcher(yearText);
        while (two.find()) {
            Integer y = counselingYear(2000 + Integer.parseInt(two.group(1)));
            if (y != null) years.add(y);
            else unsupported = true;
        }
        List<String> univs = new ArrayList<>();
        if (universityNames != null) {
            for (String name : universityNames) {
                if (mentionsUniversity(q, name)) univs.add(name);
            }
        }
        univs = narrowToAskedCampus(q, univs);
        List<String> unknown = unknownUniversities(q, universityNames);
        return new Parsed(
                years, univs, unknown, unsupported,
                CHANCE.matcher(q).find() || (STUDENT_SCORE_CHANCE.matcher(q).find() && !MIN_STANDARD.matcher(q).find()
                        && !studentScores(q).isEmpty()),
                NOT_COLLECTED.matcher(q).find(),
                AGGREGATE_STATS.matcher(q).find(),
                SCHEDULE_INTENT.matcher(q).find(),
                TYPE_INTENT.matcher(q).find(),
                QUOTA_INTENT.matcher(q).find(),
                asksPrior);
    }

    /** 학생이 질문에 적은 성적 하나. kind: SCHOOL_GRADE(내신·교과 등급), CSAT_GRADE(수능 등급), PERCENTILE(수능 백분위). */
    public record StudentScore(String kind, java.math.BigDecimal value, String text) {}

    private static final Pattern GRADE_NUM = Pattern.compile("(?<![\\d.])([1-9](?:\\.\\d{1,2})?)\\s*등급");
    private static final Pattern PERCENTILE_NUM = Pattern.compile(
            "백분위\\s*(?:평균|합)?\\s*(?:은|는|이|가)?\\s*(\\d{1,3}(?:\\.\\d{1,2})?)|(\\d{1,3}(?:\\.\\d{1,2})?)\\s*(?:점\\s*)?백분위");

    /**
     * 질문에서 학생 성적을 읽는다(합격 판정이 아니라 지난해 지표와 나란히 보여 주기 위한 용도).
     * 등급은 1~9, 백분위는 0~100만 받는다. 등급이 내신인지 수능인지 질문에 단서가 없으면 GRADE(구분 불명)로 둔다.
     */
    public static List<StudentScore> studentScores(String question) {
        String q = question == null ? "" : question;
        List<StudentScore> out = new ArrayList<>();
        boolean school = q.matches("(?s).*(내신|교과|학생부|생기부).*");
        boolean csat = q.contains("수능");
        Matcher g = GRADE_NUM.matcher(q);
        while (g.find()) {
            java.math.BigDecimal v = new java.math.BigDecimal(g.group(1));
            if (v.compareTo(java.math.BigDecimal.ONE) < 0 || v.compareTo(java.math.BigDecimal.valueOf(9)) > 0) continue;
            String kind = school && !csat ? "SCHOOL_GRADE" : csat && !school ? "CSAT_GRADE" : "GRADE";
            out.add(new StudentScore(kind, v, g.group()));
        }
        Matcher pm = PERCENTILE_NUM.matcher(q);
        while (pm.find()) {
            String num = pm.group(1) != null ? pm.group(1) : pm.group(2);
            java.math.BigDecimal v = new java.math.BigDecimal(num);
            if (v.compareTo(java.math.BigDecimal.ZERO) < 0 || v.compareTo(java.math.BigDecimal.valueOf(100)) > 0) continue;
            out.add(new StudentScore("PERCENTILE", v, pm.group().strip()));
        }
        return out;
    }

    private static final Pattern NOT_SCORE_METRIC = Pattern.compile(
            "표준\\s*편차|편차|총점|점수|환산|만점|충족|비율|인원|순위|번호|응시|실질\\s*경쟁률|\\(\\s*[0-9,]+\\s*점\\s*\\)");

    /** 지난해 지표가 어떤 성적 체계인지(원문 지표명·단위로 판단). 모르면 null — 그 지표와는 비교하지 않는다. */
    public static String metricKind(String metricLabel, String metricUnit) {
        String l = metricLabel == null ? "" : metricLabel;
        // 성적 값 자체가 아닌 지표(분포·점수·인원·비율·순위)는 학생 성적과 나란히 놓지 않는다.
        if (NOT_SCORE_METRIC.matcher(l).find()) return null;
        if ("PERCENTILE".equals(metricUnit) || l.contains("백분위")) return "PERCENTILE";
        if (!"GRADE".equals(metricUnit) && !l.contains("등급")) return null;
        boolean school = l.matches("(?s).*(교과|내신|학생부|학업).*");
        boolean csat = l.contains("수능");
        if (school && !csat) return "SCHOOL_GRADE";
        if (csat && !school) return "CSAT_GRADE";
        return null;
    }

    /** 캠퍼스 줄임말 → 대학 이름에 붙는 캠퍼스 표시. */
    private static final Map<String, String> CAMPUS_ALIASES = Map.of(
            "에리카", "ERICA", "다빈치", "다빈치캠퍼스", "세종", "세종캠퍼스", "글로컬", "글로컬캠퍼스",
            "와이즈", "WISE캠퍼스", "WISE", "WISE캠퍼스", "천안", "천안캠퍼스", "원주", "미래캠퍼스");

    /**
     * 질문이 캠퍼스를 말했고(예: "한양대 ERICA") 그 캠퍼스가 별도 대학 항목(예: "한양대학교(ERICA)")으로 등록돼 있으면,
     * 같은 대학의 다른 캠퍼스 항목(예: "한양대학교(서울)")은 뺀다. 별도 항목이 없으면(고려대 세종 등) 그대로 둔다.
     */
    static List<String> narrowToAskedCampus(String question, List<String> univs) {
        String asked = askedCampus(question);
        if (asked == null || univs.size() < 2) return univs;
        java.util.Set<String> basesWithAsked = new java.util.HashSet<>();
        for (String u : univs) {
            if (asked.equals(AdmissionsFactSearchService.campusMarker(u))) basesWithAsked.add(univBase(u));
        }
        if (basesWithAsked.isEmpty()) return univs;
        List<String> out = new ArrayList<>();
        for (String u : univs) {
            if (!basesWithAsked.contains(univBase(u)) || asked.equals(AdmissionsFactSearchService.campusMarker(u))) out.add(u);
        }
        return out;
    }

    static String askedCampus(String question) {
        if (question == null) return null;
        String q = question.replace(" ", "").toUpperCase(); // "erica"·"wise"도 대문자로 본다
        String marker = AdmissionsFactSearchService.campusMarker(q);
        if (marker != null) return marker;
        for (Map.Entry<String, String> e : CAMPUS_ALIASES.entrySet()) {
            if (q.contains(e.getKey())) return e.getValue();
        }
        return null;
    }

    /** "한양대학교(ERICA)" → "한양대학교". 괄호 부기를 뺀 이름. */
    private static String univBase(String name) {
        return name.replaceAll("\\(.*?\\)", "").trim();
    }

    /**
     * "고려대학교(서울)" → {고려대학교, 고려대}. 괄호 부기는 제거한다.
     * "국립공주대학교"처럼 '국립'이 붙은 정식명은 '국립'을 뗀 이름도 넣는다 → {국립공주대학교, 국립공주대, 공주대학교, 공주대}.
     */
    static List<String> aliasesOf(String universityName) {
        if (universityName == null) return List.of();
        String base = universityName.replaceAll("\\(.*?\\)", "").trim();
        List<String> out = new ArrayList<>();
        for (String name : fullNamesOf(base)) {
            if (name.length() >= 2) out.add(name);
            String shortName = name.replace("학교", "");
            if (shortName.length() >= 2 && !shortName.equals(name)) out.add(shortName);
        }
        out.addAll(STRONG_ALIASES.getOrDefault(base, List.of()));
        return out;
    }

    private static final String NATIONAL_PREFIX = "국립";

    /** 괄호를 뺀 정식명과, '국립'으로 시작하면 '국립'을 뗀 이름. */
    private static List<String> fullNamesOf(String base) {
        if (base.startsWith(NATIONAL_PREFIX) && base.length() > NATIONAL_PREFIX.length() + 2) {
            return List.of(base, base.substring(NATIONAL_PREFIX.length()));
        }
        return List.of(base);
    }

    /** 다른 뜻으로 쓰일 일이 거의 없는 줄임말(그대로 포함되면 해당 대학으로 본다). */
    private static final Map<String, List<String>> STRONG_ALIASES = Map.ofEntries(
            Map.entry("이화여자대학교", List.of("이화여대")),
            Map.entry("한국외국어대학교", List.of("한국외대")),
            Map.entry("숙명여자대학교", List.of("숙명여대")),
            Map.entry("성신여자대학교", List.of("성신여대")),
            Map.entry("서울여자대학교", List.of("서울여대")),
            Map.entry("서울과학기술대학교", List.of("서울과기대")),
            Map.entry("덕성여자대학교", List.of("덕성여대")),
            Map.entry("동덕여자대학교", List.of("동덕여대")),
            Map.entry("한국체육대학교", List.of("한국체대", "한체대")),
            Map.entry("한국예술종합학교", List.of("한예종")),
            Map.entry("추계예술대학교", List.of("추계예대")),
            Map.entry("장로회신학대학교", List.of("장신대")),
            Map.entry("감리교신학대학교", List.of("감신대")),
            Map.entry("한국항공대학교", List.of("항공대")),
            // 2026-12-04 대학별 2028 요약 추가 대학의 흔한 줄임말
            Map.entry("서울교육대학교", List.of("서울교대")),
            Map.entry("경인교육대학교", List.of("경인교대")),
            Map.entry("한국교원대학교", List.of("교원대")),
            Map.entry("대구가톨릭대학교", List.of("대가대")),
            Map.entry("국립한경대학교", List.of("한경국립대")),
            Map.entry("한국공학대학교", List.of("한국공대")),
            // 2026-12-04 묶음 O~S(교대·지역 국립·과학기술원) 줄임말
            Map.entry("춘천교육대학교", List.of("춘천교대")),
            Map.entry("청주교육대학교", List.of("청주교대")),
            Map.entry("공주교육대학교", List.of("공주교대")),
            Map.entry("전주교육대학교", List.of("전주교대")),
            Map.entry("광주교육대학교", List.of("광주교대")),
            Map.entry("대구교육대학교", List.of("대구교대")),
            Map.entry("부산교육대학교", List.of("부산교대")),
            Map.entry("진주교육대학교", List.of("진주교대")),
            Map.entry("국립금오공과대학교", List.of("금오공대")),
            Map.entry("국립한국교통대학교", List.of("교통대")),
            Map.entry("한국과학기술원", List.of("카이스트", "KAIST")),
            Map.entry("울산과학기술원", List.of("유니스트", "UNIST")),
            Map.entry("광주과학기술원", List.of("지스트", "GIST")),
            Map.entry("대구경북과학기술원", List.of("디지스트", "DGIST")),
            Map.entry("한국에너지공과대학교", List.of("한국에너지공대", "켄텍", "KENTECH")),
            Map.entry("포항공과대학교", List.of("포스텍", "포항공대", "POSTECH")),
            // 2026-12-05 묶음 T~X 줄임말
            Map.entry("한국기술교육대학교", List.of("한기대", "코리아텍", "KOREATECH")),
            Map.entry("부산외국어대학교", List.of("부산외대")),
            Map.entry("광주여자대학교", List.of("광주여대")),
            Map.entry("차의과학대학교", List.of("차의과대")),
            // 2026-12-05 묶음 Y~ZB 줄임말
            Map.entry("서울신학대학교", List.of("서울신대")),
            Map.entry("한국성서대학교", List.of("성서대")),
            Map.entry("가톨릭꽃동네대학교", List.of("꽃동네대")),
            Map.entry("대구예술대학교", List.of("대구예대")),
            Map.entry("예원예술대학교", List.of("예원예대")));

    /**
     * 학생들이 쓰는 한 글자 줄임말. 일반 단어와 겹치므로("연대 책임", "고대 그리스", "성대 결절", "중대 사안", "이대로")
     * 입시 문맥이 있고, 앞뒤가 단어 경계일 때만 해당 대학으로 본다.
     */
    private static final Map<String, List<String>> WEAK_ALIASES = Map.of(
            "연세대학교", List.of("연대"),
            "고려대학교", List.of("고대"),
            "이화여자대학교", List.of("이대"),
            "성균관대학교", List.of("성대"),
            "중앙대학교", List.of("중대"),
            "한국외국어대학교", List.of("외대"),
            "건국대학교", List.of("건대"),
            "홍익대학교", List.of("홍대"),
            "서울시립대학교", List.of("시립대"),
            "숙명여자대학교", List.of("숙대"));

    /** 입시 문맥 판단용 단어. 줄임말 해석은 이 중 하나가 질문에 있을 때만 한다. */
    private static final Pattern ADMISSION_CONTEXT = Pattern.compile(
            "입시|입학|수시|정시|전형|모집|지원|원서|학생부|교과|학종|논술|수능|합격|학년도|요강|면접|등록|접수|지역균형|추천형|학업우수|입학처|최저");

    /** 줄임말 뒤에 올 수 있는 조사(뒤에 한글이 더 이어지면 다른 단어로 본다). "이대로"를 막기 위해 '로'는 뺀다. */
    private static final String WEAK_ALIAS_PARTICLES = "(?:에서|에는|에도|부터|까지|보다|이랑|은|는|이|가|을|를|의|에|도|와|과|만|랑)?";

    /** 질문이 이 대학을 가리키는가: 정식명·"~대" 줄임말·강한 줄임말, 또는 입시 문맥 속의 한 글자 줄임말. */
    public static boolean mentionsUniversity(String question, String universityName) {
        if (question == null || universityName == null) return false;
        String base = universityName.replaceAll("\\(.*?\\)", "").trim();
        // "광주가톨릭대" 같은 질문이 서울 가톨릭대학교로 잡히지 않게, 지역명이 붙은 가톨릭대는 뺀다
        if (base.equals("가톨릭대학교")) {
            question = question.replaceAll("(광주|부산|대구|목포|대전|인천|수원)가톨릭대", " ");
        }
        for (String alias : aliasesOf(universityName)) {
            if (containsStandalone(question, alias)) return true;
        }
        List<String> weak = WEAK_ALIASES.getOrDefault(base, List.of());
        if (weak.isEmpty() || !ADMISSION_CONTEXT.matcher(question).find()) return false;
        for (String alias : weak) {
            Pattern p = Pattern.compile("(?<![가-힣A-Za-z0-9])" + Pattern.quote(alias) + WEAK_ALIAS_PARTICLES + "(?![가-힣])");
            if (p.matcher(question).find()) return true;
        }
        return false;
    }

    /** 대학명 바로 앞에 붙어도 같은 대학을 가리키는 글자(조사·연결어). 이 밖의 한글이 붙으면 다른 대학명의 일부로 본다. */
    private static final String JOINING_CHARS = "와과랑및나는은도를을의고며면데엔";

    /**
     * alias가 다른 대학명의 뒷부분이 아닌 자리에 있는가. "남서울대학교" 속 "서울대", "대구가톨릭대" 속 "가톨릭대"는
     * 앞에 한글이 붙어 더 긴 대학명이 되므로 세지 않는다(2026-12-13 검색 시험 12번: 서울대 질문에 남서울대 자료가 근거로 붙음).
     */
    static boolean containsStandalone(String text, String alias) {
        int from = 0;
        while (true) {
            int i = text.indexOf(alias, from);
            if (i < 0) return false;
            char prev = i == 0 ? ' ' : text.charAt(i - 1);
            boolean hangul = prev >= '가' && prev <= '힣';
            if (!hangul || JOINING_CHARS.indexOf(prev) >= 0) return true;
            from = i + 1;
        }
    }

    /** 자주 묻는 대학 중 이 가이드에 자료가 없을 수 있는 대학(이름·줄임말). DB에 등록된 대학이면 제외된다. */
    private static final List<String> WELL_KNOWN_UNIVERSITIES = List.of(
            "카이스트", "한국과학기술원", "포스텍", "포항공대", "지스트", "유니스트", "디지스트",
            "서울시립대", "시립대", "건국대", "동국대", "홍익대", "국민대", "숭실대", "세종대", "단국대", "아주대", "인하대",
            "부산대", "경북대", "전남대", "충남대", "충북대", "전북대", "경상국립대", "강원대", "제주대",
            "서울과기대", "서울과학기술대", "광운대", "명지대", "상명대", "가톨릭대", "한국항공대", "항공대", "가천대",
            "경기대", "인천대", "서울여대", "숙명여대", "성신여대", "동덕여대", "덕성여대", "한성대", "삼육대", "서경대",
            "한국체대", "한국체육대", "서울교대", "한국교원대", "울산대", "영남대", "조선대", "한동대");
    private static final Pattern ENGLISH_UNIVERSITY = Pattern.compile(
            "(?<![A-Za-z])(KAIST|POSTECH|GIST|UNIST|DGIST)(?![A-Za-z])", Pattern.CASE_INSENSITIVE);
    private static final Pattern FULL_UNIVERSITY_NAME = Pattern.compile("[가-힣]{2,10}대학교");

    /**
     * 질문이 가리킨 대학 중 등록된 대학이 아닌 것. "카이스트 수시 모집요강" 같은 질문에 다른 대학 자료로 답하지 않도록
     * 먼저 알아낸다. 알려진 대학 이름 목록과 "OO대학교" 형태의 정식명만 본다(일반 명사를 대학으로 오인하지 않기 위해).
     */
    static List<String> unknownUniversities(String question, List<String> registeredNames) {
        if (question == null || question.isBlank()) return List.of();
        List<String> registered = registeredNames == null ? List.of() : registeredNames;
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        for (String name : WELL_KNOWN_UNIVERSITIES) {
            int idx = question.indexOf(name);
            if (idx < 0) continue;
            if (idx > 0 && isHangul(question.charAt(idx - 1))) continue;
            if (registered.stream().anyMatch(r -> aliasesOf(r).contains(name))) continue;
            out.add(name);
        }
        Matcher en = ENGLISH_UNIVERSITY.matcher(question);
        while (en.find()) {
            String english = en.group(1).toUpperCase(java.util.Locale.ROOT);
            // 2028 요약이 있는 과학기술원(KAIST 등)은 등록 대학으로 본다(2026-12-04).
            if (registered.stream().anyMatch(r -> aliasesOf(r).contains(english))) continue;
            out.add(english);
        }
        Matcher full = FULL_UNIVERSITY_NAME.matcher(question);
        while (full.find()) {
            String found = full.group();
            boolean known = registered.stream().anyMatch(r ->
                    fullNamesOf(r.replaceAll("\\(.*?\\)", "").trim()).stream().anyMatch(found::contains));
            if (!known && out.stream().noneMatch(found::contains)) out.add(found);
        }
        return new ArrayList<>(out);
    }

    private static boolean isHangul(char c) {
        return c >= '가' && c <= '힣';
    }

    /** 전형 이름에서 질문 매칭용 조각을 뽑는다. "학생부교과(지역균형)" → {학생부교과, 지역균형}. */
    static List<String> typePieces(String typeName) {
        if (typeName == null) return List.of();
        List<String> out = new ArrayList<>();
        for (String piece : typeName.split("[()/\\s·,]+")) {
            String p = piece.replaceAll("전형$", "").trim();
            if (p.length() >= 2) out.add(p);
        }
        return out;
    }

    /** 학과 핵심어로 쓰지 않는 일반 단어(학과명에 흔히 섞이거나 입시 질문에 늘 나오는 말). */
    private static final Set<String> DEPT_KEYWORD_STOPWORDS = Set.of(
            "전공", "학과", "학부", "계열", "대학", "대학별", "대학교", "모집", "전형", "지원", "수시", "정시", "입시",
            "입학", "선발", "학생부", "논술", "수능", "최저", "자격", "일정", "접수", "원서", "합격", "가능", "추천",
            "경쟁률", "어떻게", "어디", "무엇", "알려", "궁금", "있나요", "되나요", "하려고", "싶은데");

    private static final Pattern HANGUL_RUN = Pattern.compile("[가-힣]{3,}");
    private static final String[] TRAILING_PARTICLES = {
            "으로", "에서", "에게", "까지", "부터", "보다", "처럼", "이나", "이며", "하고", "라고",
            "는", "은", "이", "가", "을", "를", "의", "에", "도", "로", "과", "와", "만", "고", "며", "요"};

    /**
     * 질문에서 학과 핵심어 후보를 뽑는다. 한글 3자 이상 덩어리(조사 한 겹 제거형 포함)에서 일반 단어를 뺀다.
     * 2자 이하 단어는 쓰지 않는다("공학", "전자" 같은 짧은 말이 여러 학과에 걸려 오탐이 나기 때문).
     */
    static Set<String> departmentKeywords(String question) {
        Set<String> out = new LinkedHashSet<>();
        if (question == null) return out;
        Matcher m = HANGUL_RUN.matcher(question);
        while (m.find()) {
            String run = m.group();
            List<String> candidates = new ArrayList<>();
            candidates.add(run);
            for (String particle : TRAILING_PARTICLES) {
                if (run.endsWith(particle) && run.length() - particle.length() >= 3) {
                    candidates.add(run.substring(0, run.length() - particle.length()));
                    break;
                }
            }
            for (String c : candidates) {
                if (c.length() >= 3 && !DEPT_KEYWORD_STOPWORDS.contains(c)) out.add(c);
            }
        }
        return out;
    }

    /**
     * 모집단위 이름이 질문에 언급됐는지(1차, 이름 기준).
     * 이름 전체 포함, 또는 "컴퓨터공학과" ↔ "컴퓨터공학"처럼 접미(학과/학부/과/전공)를 뗀 형태를 인정한다.
     */
    static boolean mentionsDepartment(String question, String departmentName) {
        if (question == null || departmentName == null || departmentName.isBlank()) return false;
        String name = departmentName.trim();
        if (question.contains(name)) return true;
        String stem = name.replaceAll("(학과|학부|전공|과)$", "");
        return stem.length() >= 3 && question.contains(stem)
                || (stem.length() == 2 && question.contains(stem + "과"));
    }

    /**
     * '학과 / 세부모집'으로 적힌 모집단위의 학과 부분(예: 한국예술종합학교 "연기과 / 연기(여)" → "연기과").
     * 구분자 " / "가 없으면 이름 그대로.
     */
    static String departmentHead(String departmentName) {
        if (departmentName == null) return null;
        int i = departmentName.indexOf(" / ");
        return i > 0 ? departmentName.substring(0, i).trim() : departmentName;
    }

    /**
     * 학과명의 핵심어로 언급됐는지(2차 폴백). "반도체 전공 가고 싶어요" → "시스템반도체공학과", "반도체공학과".
     * 1차 이름 매칭이 하나도 없을 때만 써야 한다. 질문이 "의예과"처럼 정확한 학과명을 말했는데 부분 일치까지 더하면
     * "치의예과"·"한의예과" 같은 다른 학과가 섞이기 때문이다.
     */
    static boolean mentionsDepartmentByKeyword(String question, String departmentName) {
        if (question == null || departmentName == null || departmentName.isBlank()) return false;
        String name = departmentName.trim();
        for (String keyword : departmentKeywords(question)) {
            if (name.contains(keyword)) return true;
        }
        return false;
    }
}
