package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 코디 스터디 1단계(원장 승인 2026-12-20): 방금 푼 문제와 비슷한 문제 3개. 만든 뒤 다른 차례에서 처음부터 다시 풀어 정답이
 * 같은 문제만 학생에게 준다(답이 틀린 연습 문제를 주지 않기). 학생이 푼 결과·오답노트는 학생 휴대폰에만 남는다(서버는 저장하지 않음).
 */
final class StudentCodiPractice {
  private StudentCodiPractice() {}

  static final int COUNT = 3;
  static final int MAX_CHOICES = 5;
  private static final ObjectMapper JSON = new ObjectMapper();

  static final String MAKE = """
      방금 푼 문제와 같은 개념·같은 유형으로 새 연습 문제 3개를 만들어 줘. 숫자·상황·표현을 바꾸고 원래 문제 글을 그대로 옮기지 마.
      난이도는 원래 문제와 비슷하게, 마지막 하나는 조금 더 어렵게. 각 문제를 끝까지 직접 다시 풀어 정답을 확인해.
      객관식이면 보기 5개(①~⑤를 붙이지 말고 내용만), 주관식이면 보기 없이 짧은 값이 답이 되게 해.
      수식은 $…$로 써. 다른 말 없이 아래 JSON 하나만 답해:
      {"topic":"개념 이름(짧게)","problems":[{"question":"문제","choices":["보기1","보기2","보기3","보기4","보기5"],"answer":"객관식은 1~5 번호, 주관식은 값","explanation":"짧은 풀이"}]}
      """;

  /** 내 거울의 다시 틀리는 유형으로 만들 때(푼 문제 없이 유형 이름만 있음). 형식은 {@link #MAKE}와 같다. */
  static String makeFor(String type) {
    String name = type.strip().replaceAll("\\s+", " ");
    return "학생이 시험에서 자주 틀리는 유형: " + (name.length() <= 120 ? name : name.substring(0, 120)) + "\n"
        + MAKE.replace("방금 푼 문제와 같은 개념·같은 유형으로 새 연습 문제 3개를 만들어 줘. 숫자·상황·표현을 바꾸고 원래 문제 글을 그대로 옮기지 마.",
            "앞에 푼 문제는 없으니 되묻지 말고 이 유형의 새 연습 문제 3개를 만들어 줘. 지문·문장은 직접 새로 짓고, 문제만 읽고 풀 수 있게 필요한 글을 문제 안에 모두 넣어.")
            .replace("난이도는 원래 문제와 비슷하게", "난이도는 학생 학년의 시험 수준으로");
  }

  record Problem(String question, List<String> choices, String answer, String explanation) {}

  record Batch(String topic, List<Problem> problems) {}

  /** 모델 답에서 JSON을 꺼내 문제 묶음으로. 모양이 맞지 않는 문제는 뺀다. 하나도 없으면 null. */
  static Batch parse(String text) {
    JsonNode root = json(text);
    if (root == null) return null;
    List<Problem> out = new ArrayList<>();
    for (JsonNode p : root.path("problems")) {
      String q = p.path("question").asString("").strip();
      String a = p.path("answer").asString("").strip();
      if (q.isEmpty() || a.isEmpty()) continue;
      List<String> choices = new ArrayList<>();
      for (JsonNode c : p.path("choices")) {
        String s = c.asString("").strip();
        if (!s.isEmpty()) choices.add(s);
      }
      if (choices.size() > MAX_CHOICES) continue;
      if (!choices.isEmpty() && (choiceIndex(a) == null || choiceIndex(a) > choices.size())) continue;
      out.add(new Problem(q, List.copyOf(choices), a, p.path("explanation").asString("").strip()));
      if (out.size() == COUNT) break;
    }
    if (out.isEmpty()) return null;
    String topic = root.path("topic").asString("").strip();
    return new Batch(topic.isEmpty() ? "비슷한 문제" : topic, List.copyOf(out));
  }

  /** 검산 차례: 정답 없이 문제만 주고 처음부터 풀게 한다. */
  static String checkPrompt(Batch set) {
    StringBuilder sb = new StringBuilder("아래 문제들을 각각 처음부터 직접 풀어 줘. 다른 말 없이 JSON 하나만 답해: "
        + "{\"answers\":[\"1번 답\",\"2번 답\",…]} (객관식은 1~5 번호, 주관식은 값).\n");
    for (int i = 0; i < set.problems().size(); i++) {
      Problem p = set.problems().get(i);
      sb.append('\n').append(i + 1).append(". ").append(p.question()).append('\n');
      for (int c = 0; c < p.choices().size(); c++) sb.append("  ").append(c + 1).append(") ").append(p.choices().get(c)).append('\n');
    }
    return sb.toString();
  }

  /** 검산 답과 정답이 같은 문제만 남긴다. 검산 답을 읽지 못하면 빈 묶음. */
  static List<Problem> agreed(Batch set, String checkText) {
    JsonNode root = json(checkText);
    if (root == null) return List.of();
    JsonNode answers = root.path("answers");
    List<Problem> out = new ArrayList<>();
    for (int i = 0; i < set.problems().size(); i++) {
      Problem p = set.problems().get(i);
      if (i < answers.size() && same(p, answers.get(i).asString(""))) out.add(p);
    }
    return out;
  }

  static boolean same(Problem p, String other) {
    if (!p.choices().isEmpty()) {
      Integer a = choiceIndex(p.answer());
      return a != null && a.equals(choiceIndex(other));
    }
    String a = plain(p.answer());
    return !a.isEmpty() && a.equals(plain(other));
  }

  /** 「3」「③」「3번」「(3)」 → 3. 1~5가 아니면 null. */
  static Integer choiceIndex(String s) {
    String t = plain(s);
    if (t.length() == 1 && t.charAt(0) >= '①' && t.charAt(0) <= '⑤') return t.charAt(0) - '①' + 1;
    t = t.replaceAll("[()번]", "");
    if (t.length() == 1 && t.charAt(0) >= '1' && t.charAt(0) <= '5') return t.charAt(0) - '0';
    return null;
  }

  /** 비교용: 빈칸·$·끝 마침표를 없애고 소문자로. */
  static String plain(String s) {
    if (s == null) return "";
    return s.replace("$", "").replaceAll("\\s+", "").replaceAll("[.。]$", "").toLowerCase(java.util.Locale.ROOT);
  }

  /** 학생 화면 카드(type PRACTICE). 정답·풀이도 함께 준다 — 학생이 [채점]을 누른 뒤에만 보인다. */
  static Map<String, Object> card(String topic, List<Problem> problems) {
    List<Map<String, Object>> list = new ArrayList<>();
    for (Problem p : problems) {
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("question", p.question());
      m.put("choices", p.choices());
      m.put("answer", p.answer());
      m.put("explanation", p.explanation());
      list.add(m);
    }
    Map<String, Object> card = new LinkedHashMap<>();
    card.put("type", "PRACTICE");
    card.put("topic", topic);
    card.put("problems", list);
    return card;
  }

  private static JsonNode json(String text) {
    if (text == null) return null;
    int start = text.indexOf('{');
    int end = text.lastIndexOf('}');
    if (start < 0 || end <= start) return null;
    try {
      return JSON.readTree(text.substring(start, end + 1));
    } catch (RuntimeException e) {
      return null;
    }
  }
}
