package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * 학생용 「먼저 알리기」 카드와 시험 대비 하루 분량(규칙만, AI 비용 없음).
 * 카드 모양은 학원용 먼저 알리기와 같은 「종류·제목·설명·버튼」이라 나중에 한 엔진으로 합칠 수 있다.
 * 학원용 구현(feat/codi-proactive-alerts)은 건드리지 않고 학생용은 이 클래스로 따로 둔다.
 */
final class StudentCodiBriefing {
  private StudentCodiBriefing() {}

  record Action(String label, String feature) {}
  record Card(String kind, String title, String body, Action action) {}
  record Input(String callName, String examTitle, LocalDate examDate, LocalDate today, String nextHomework,
      String lessonRange, List<String> weakTopics) {}

  static Long daysLeft(LocalDate examDate, LocalDate today) {
    if (examDate == null || examDate.isBefore(today)) return null;
    return ChronoUnit.DAYS.between(today, examDate);
  }

  /** 오늘 할 일 1~3개. 근거가 없으면 사진 풀이로 시작하자는 카드 하나. */
  static List<Card> cards(Input in) {
    List<Card> out = new ArrayList<>();
    Long left = daysLeft(in.examDate(), in.today());
    String weak = in.weakTopics() == null || in.weakTopics().isEmpty() ? null : in.weakTopics().get(0);
    if (left != null) {
      String exam = blank(in.examTitle()) ? "시험" : in.examTitle();
      String body = left == 0 ? "오늘이 " + exam + "이야. 마지막으로 헷갈리는 것만 짧게 보자."
          : in.callName() + ", " + exam + " " + left + "일 남았어. " + dailyPlan(left, weak, in.lessonRange());
      out.add(new Card("EXAM", left == 0 ? "오늘 시험" : "시험 D-" + left, body,
          new Action("오늘 할 공부 보기", StudentCodiFeatures.TODAY)));
    }
    if (!blank(in.nextHomework())) {
      out.add(new Card("HOMEWORK", "학원 숙제", clip(in.nextHomework(), 80),
          new Action("숙제 모르는 문제 찍기", StudentCodiFeatures.PHOTO)));
    }
    if (weak != null) {
      out.add(new Card("WEAKNESS", "약점 노트", "요즘 자주 틀린 건 「" + weak + "」야. 3문제만 풀어 볼까?",
          new Action("약점 3문제", StudentCodiFeatures.WEAK)));
    }
    if (out.isEmpty()) {
      out.add(new Card("START", "처음이면 이것부터", in.callName() + ", 모르는 문제 하나만 찍어 봐. 바로 풀어 줄게.",
          new Action("📷 모르는 문제 찍기", StudentCodiFeatures.PHOTO)));
    }
    return out.size() > 3 ? out.subList(0, 3) : out;
  }

  /** 남은 날로 하루 분량을 정한다: 멀면 진도+약점 조금, 가까우면 약점·기출 위주. */
  static String dailyPlan(long daysLeft, String weakTopic, String lessonRange) {
    String weak = weakTopic == null ? "헷갈리는 단원" : "약점인 " + weakTopic;
    String range = blank(lessonRange) ? "학원 진도" : clip(lessonRange, 30);
    if (daysLeft <= 3) return "오늘은 " + weak + " 5문제랑 틀린 문제 다시 보기만 하자.";
    if (daysLeft <= 14) return "오늘은 " + weak + " 5문제 + " + range + " 복습 20분.";
    return "오늘은 " + range + " 복습 15분 + " + weak + " 3문제.";
  }

  static boolean blank(String s) {
    return s == null || s.isBlank();
  }

  static String clip(String s, int max) {
    String t = s.strip().replaceAll("\\s+", " ");
    return t.length() <= max ? t : t.substring(0, max) + "…";
  }
}
