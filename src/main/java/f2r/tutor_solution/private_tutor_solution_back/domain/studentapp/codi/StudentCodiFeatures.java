package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 학원 전용 코디 기능 이름 목록. 사용 기록에는 이 목록의 이름만 남는다(임의 문자열·대화 원문 금지).
 * 화면 버튼(칩)은 누르면 서버가 정한 문장으로 바로 묻는다 — 학생이 무엇을 물어야 할지 몰라도 쓰이게.
 */
final class StudentCodiFeatures {
  private StudentCodiFeatures() {}

  static final String PHOTO = "PHOTO_SOLVE";
  static final String TODAY = "CHIP_TODAY";
  static final String PERFORMANCE = "CHIP_PERFORMANCE";
  static final String EXAM_DAYS = "CHIP_EXAM_DAYS";
  static final String WEAK = "CHIP_WEAK";
  static final String TYPED = "ASK_TYPED";
  /** 코디 스터디: 방금 푼 문제와 비슷한 문제 3개(만들고 다시 풀어 정답 확인). */
  static final String SIMILAR = "SIMILAR_PRACTICE";
  /** 연습 문제 채점(화면이 기록, 채점하면 OK). 문제·답은 남기지 않는다. */
  static final String PRACTICE_GRADE = "PRACTICE_GRADE";
  /** 오답노트 열기(화면이 기록, 오답노트는 학생 휴대폰에만 있음). */
  static final String WRONG_NOTE = "WRONG_NOTE_OPEN";
  /** 입시상담: 입시 자료(학교·전형·일정·해설 글)를 찾아 AI가 답한다. */
  static final String ADMISSIONS = "ADMISSIONS_ASK";
  /** 입시 뉴스 글 열기(화면이 기록). */
  static final String NEWS_OPEN = "ADMISSIONS_NEWS_OPEN";
  /** 수행평가 도움: 하이쿠가 먼저 단계별로 돕는다(질문·답은 학원 자료함에 기록). */
  static final String COACH = "PERFORMANCE_COACH";
  /** 수행평가 더 깊게: 일반 업무(사진이면 학원 핵심 업무) 자리가 이어서 돕는다. */
  static final String COACH_DEEP = "PERFORMANCE_DEEP";
  /** 「선생님과 이야기」 방에서 코디가 답함(서버가 기록). */
  static final String ROOM = "ROOM_CODI";
  /** 학교 자료 올리기: 사진을 학원 받은 자료함으로 보낸다(화면 기록 아님, 서버가 기록). */
  static final String MATERIAL = "MATERIAL_UPLOAD";
  /** 오늘 공부 정리: 사진·말을 배운 것과 숙제로 정리해 학생부에 적는다(서버가 기록). */
  static final String STUDY_LOG = "STUDY_LOG";
  /** 최근 채점으로 부족한 부분·공부한 것·숙제를 말해 준다(서버가 기록). */
  static final String GRADING_TALK = "GRADING_TALK";
  static final String VOICE = "ASK_VOICE";
  static final String FEEDBACK = "FEEDBACK";
  static final String HANDOFF = "HANDOFF";
  static final String VOTE = "VOTE";
  /** 학생 비서실장: 내 외부 AI 비서 두 곳의 답 비교(AI 호출, 서버가 기록). */
  static final String COMPARE = "ASSISTANT_COMPARE";
  /** 학생 도구 카드의 [실행]·[열기]·[공유로 보내기]를 누름(화면이 기록). */
  static final String PHONE_RUN = "PHONE_ACTION_RUN";
  /** 답 비교: 질문을 내 AI 앱에 보냄(공유창·비서 앱 열기, 화면이 기록). */
  static final String ASSISTANT_SEND = "ASSISTANT_SEND";
  /** 처음 안내 카드를 누름(화면이 기록). */
  static final String GUIDE_OPEN = "GUIDE_OPEN";
  /** 친구 초대하기: 카카오톡·공유·복사 중 하나를 누름(화면이 기록, 받는 사람은 남기지 않음). */
  static final String INVITE = "INVITE";

  /** 기능 이름 → 리포트에 보일 한국어 이름. */
  static final Map<String, String> LABELS;
  /** 칩 → 서버가 대신 묻는 문장. */
  static final Map<String, String> CHIP_PROMPTS = Map.of(
      TODAY, "오늘 할 공부를 정해 줘. 내 시험까지 남은 날, 학원 숙제, 약점을 보고 오늘 분량을 짧게 알려 줘.",
      PERFORMANCE, "수행평가 도와줘. 대신 써 주지 말고, 무엇부터 하면 좋을지 한 가지씩 물어보면서 같이 해 줘.",
      WEAK, "내 약점 하나를 골라서 지금 바로 풀 수 있는 연습 문제 3개를 내 줘. 답은 내가 풀고 나서 알려 줘.");

  static {
    var labels = new LinkedHashMap<String, String>();
    labels.put(PHOTO, "📷 모르는 문제 찍기");
    labels.put(TODAY, "오늘 할 공부");
    labels.put(PERFORMANCE, "수행평가 도와줘");
    labels.put(EXAM_DAYS, "시험까지 며칠?");
    labels.put(WEAK, "약점 3문제");
    labels.put(TYPED, "직접 입력");
    labels.put(SIMILAR, "비슷한 문제 3개");
    labels.put(PRACTICE_GRADE, "연습 문제 채점");
    labels.put(WRONG_NOTE, "오답노트 열기");
    labels.put(ADMISSIONS, "입시상담 묻기");
    labels.put(NEWS_OPEN, "입시 뉴스 열기");
    labels.put(COACH, "수행평가 도움");
    labels.put(COACH_DEEP, "수행평가 더 깊게");
    labels.put(ROOM, "선생님과 이야기: 코디 답");
    labels.put(MATERIAL, "학교 자료 올리기");
    labels.put(STUDY_LOG, "오늘 공부 정리");
    labels.put(GRADING_TALK, "채점 결과 듣기");
    labels.put(VOICE, "말로 묻기");
    labels.put("BRIEF_OPEN", "먼저 알리기 카드 누름");
    labels.put("BRIEF_HIDE", "먼저 알리기 카드 숨김");
    labels.put(HANDOFF, "비서 앱에 맡기기");
    labels.put("PHONE_HOME", "휴대폰 안내: 홈 화면 추가");
    labels.put("PHONE_NOTIFY", "휴대폰 안내: 알림 켜기");
    labels.put("PHONE_ASSISTANT", "휴대폰 안내: 비서 앱 연결");
    labels.put("PHONE_FOCUS", "휴대폰 안내: 집중 모드");
    labels.put("PHONE_CALENDAR", "휴대폰 안내: 캘린더에 시험 일정");
    labels.put(FEEDBACK, "바라는 점·제안");
    labels.put(VOTE, "개선 후보 투표");
    labels.put(COMPARE, "비서 답 비교");
    labels.put(PHONE_RUN, "휴대폰 카드 실행");
    labels.put(ASSISTANT_SEND, "답 비교: AI 앱에 질문 보내기");
    labels.put(GUIDE_OPEN, "처음 안내 카드 누름");
    labels.put(INVITE, "친구 초대하기");
    labels.put("EXAM_APP", "배정 시험 열기");
    labels.put("HOME", "첫 화면 열기");
    LABELS = Map.copyOf(labels);
  }

  /** AI를 부르는 기능(서버가 직접 기록). */
  static final Set<String> AI = Set.of(PHOTO, TODAY, PERFORMANCE, WEAK, TYPED, VOICE, SIMILAR, COACH, COACH_DEEP);

  /** 화면이 보고하는 기능(AI 비용 없음). */
  static final Set<String> CLIENT = Set.of(EXAM_DAYS, "BRIEF_OPEN", "BRIEF_HIDE", HANDOFF, "PHONE_HOME", "PHONE_NOTIFY",
      "PHONE_ASSISTANT", "PHONE_FOCUS", "PHONE_CALENDAR", "EXAM_APP", "HOME", PHOTO, PHONE_RUN, ASSISTANT_SEND, GUIDE_OPEN,
      INVITE, PRACTICE_GRADE, WRONG_NOTE, NEWS_OPEN);

  /**
   * 학생별로 켜고 끄는 기능 묶음(원장 화면). 키 → 이름. 기본값은 DEFAULT_ON에 있으면 켜짐.
   * 새 기능을 몇몇 학생에게만 먼저 주려면 여기에 키를 넣고 DEFAULT_ON에서 빼면 된다.
   */
  static final Map<String, String> SWITCHES;
  static final Set<String> DEFAULT_ON = Set.of("STUDY", "ADMISSIONS", "MATERIALS", "COACH");

  static {
    var sw = new LinkedHashMap<String, String>();
    sw.put("STUDY", "비슷한 문제·오답노트");
    sw.put("ADMISSIONS", "입시상담·입시 뉴스");
    sw.put("MATERIALS", "학교 자료 올리기");
    sw.put("COACH", "수행평가 도움");
    SWITCHES = java.util.Collections.unmodifiableMap(sw);
  }

  /** 저장값("+KEY,-KEY")에서 기능이 켜졌는지. 저장값에 없으면 기본값. */
  static boolean on(String flags, String key) {
    if (flags != null) {
      for (String f : flags.split(",")) {
        if (f.equals("+" + key)) return true;
        if (f.equals("-" + key)) return false;
      }
    }
    return DEFAULT_ON.contains(key);
  }

  /** 기능 하나를 켜거나 끈 새 저장값. 기본값과 같으면 저장값에서 뺀다(없으면 null). */
  static String withSwitch(String flags, String key, boolean on) {
    if (!SWITCHES.containsKey(key)) throw new IllegalArgumentException("알 수 없는 기능입니다.");
    var kept = new java.util.ArrayList<String>();
    if (flags != null) {
      for (String f : flags.split(",")) {
        if (!f.isBlank() && !f.substring(1).equals(key)) kept.add(f);
      }
    }
    if (on != DEFAULT_ON.contains(key)) kept.add((on ? "+" : "-") + key);
    return kept.isEmpty() ? null : String.join(",", kept);
  }

  /** 화면에 줄 기능별 켜짐 여부. */
  static Map<String, Boolean> switches(String flags) {
    var out = new LinkedHashMap<String, Boolean>();
    SWITCHES.keySet().forEach(k -> out.put(k, on(flags, k)));
    return out;
  }

  static String channel(String feature) {
    if (PHOTO.equals(feature)) return "PHOTO";
    if (TYPED.equals(feature) || ADMISSIONS.equals(feature) || COACH.equals(feature)) return "TYPED";
    if (VOICE.equals(feature)) return "VOICE";
    if (feature.startsWith("CHIP_") || SIMILAR.equals(feature) || COACH_DEEP.equals(feature)) return "BUTTON";
    if (MATERIAL.equals(feature)) return "PHOTO";
    return null;
  }

  static String label(String feature) {
    return LABELS.getOrDefault(feature, feature);
  }
}
