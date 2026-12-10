package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * 대화 중 학생이 말한 불편·요청을 「요구 후보」로 분류한다(규칙만). 대화 원문은 저장하지 않고 분류 이름만 남긴다.
 * existing=false인 분류는 「요청은 많은데 아직 없는 기능」으로 리포트에 모인다.
 */
final class StudentCodiDemand {
  private StudentCodiDemand() {}

  record Category(String key, String label, boolean existing) {}

  private static final Pattern SIGNAL = Pattern.compile(
      "불편|느려|느리|안 ?돼|안 ?되|오류|에러|이상해|별로|짜증|좋겠|줬으면|됐으면|바라|추가해|만들어 ?줘|기능");

  /** 순서대로 먼저 맞는 분류. */
  private static final Map<Category, Pattern> RULES = new LinkedHashMap<>();

  static {
    RULES.put(new Category("SPEED", "더 빠르게", true), Pattern.compile("느려|느리|오래 ?걸|빨리"));
    RULES.put(new Category("PHOTO_QUALITY", "사진 풀이 정확도·인식", true), Pattern.compile("사진|인식|못 ?읽|글씨"));
    RULES.put(new Category("SUBJECT_MORE", "과목·학교 자료 추가", false), Pattern.compile("과목|국어|수학|과학|사회|역사|자료|교과서|기출"));
    RULES.put(new Category("PLANNER", "공부 계획표·일정 관리", false), Pattern.compile("계획|플래너|일정|스케줄|캘린더|달력"));
    RULES.put(new Category("REMINDER", "알림·리마인더", false), Pattern.compile("알림|알려 ?줘|깨워|리마인"));
    RULES.put(new Category("VOICE", "음성으로 대화", false), Pattern.compile("음성|말로|목소리|듣기"));
    RULES.put(new Category("FRIENDS", "친구와 같이 쓰기", false), Pattern.compile("친구|같이|스터디|공유"));
    RULES.put(new Category("UI", "화면·사용법", true), Pattern.compile("화면|버튼|글씨 ?크|어디|못 ?찾|복잡"));
    RULES.put(new Category("PERFORMANCE", "수행평가 도움", true), Pattern.compile("수행|발표|보고서|에세이"));
  }

  static final Category OTHER = new Category("OTHER", "기타 요청", false);

  static List<Category> all() {
    var list = new java.util.ArrayList<>(RULES.keySet());
    list.add(OTHER);
    return list;
  }

  static Optional<Category> byKey(String key) {
    return all().stream().filter(c -> c.key().equals(key)).findFirst();
  }

  /** 불편·요청 신호가 있으면 분류, 없으면 빈 값. */
  static Optional<Category> detect(String text) {
    if (text == null || text.isBlank() || !SIGNAL.matcher(text).find()) return Optional.empty();
    for (var rule : RULES.entrySet()) {
      if (rule.getValue().matcher(text).find()) return Optional.of(rule.getKey());
    }
    return Optional.of(OTHER);
  }
}
