package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.util.function.Consumer;

/**
 * 자유대화 자리(CHAT)의 넘기기 약속. 두 공급자(OpenAI·Claude)와 원장·학생 코디가 같은 표시를 쓴다.
 * 표시는 사용자에게 보이지 않는다(흘려보내는 글에서도 붙잡아 둔다).
 */
public final class CodiEscalation {
  private CodiEscalation() {}

  public static final String MARKER = "<<ESCALATE>>";

  /** 원장·개인 코디 자유대화 지시(도구는 웹 검색만). 지시문 맨 끝에 붙여 앞부분 캐시는 그대로 둔다. */
  static final String RULE = "[자유대화] 이 답에서는 웹 검색만 쓸 수 있다. 요청에 F2R·학원 기록, 보관함(vault)·연락처·일정, "
      + "휴대폰·앱 조작, 파일, 여러 단계의 일이 필요하면 다른 말 없이 정확히 " + MARKER + " 만 답한다.";

  /**
   * OpenAI 원장·개인 코디 자유대화 지시: 웹 검색에 더해 휴대폰 앱 카드(phone_action)도 바로 쓴다(기본 동작은 누구나 허용, 실행은 카드 승인).
   * 그 밖의 도구가 필요한 요청만 넘긴다.
   */
  static final String PHONE_RULE = "[자유대화] 이 답에서는 웹 검색과 휴대폰 앱 카드(phone_action)만 쓸 수 있다. 알람·타이머·일정 추가·"
      + "지도·길 안내·유튜브·전화·문자·메일·카카오톡·다른 비서에게 맡기기 같은 휴대폰 앱 일은 phone_action으로 바로 준비한다. "
      + "요청에 F2R·학원 기록, 보관함(vault)·연락처·저장된 일정 조회, 파일, 여러 단계의 일이 필요하면 다른 말 없이 정확히 "
      + MARKER + " 만 답한다.";

  /** 학생 코디 자유대화 지시. 학생 맥락·학교 자료·웹 검색으로 답하고, 길고 여러 단계인 문제 풀이 설명만 넘긴다. */
  public static final String STUDENT_RULE = "[자유대화] 위 학생 맥락·우리 학교 자료와 웹 검색으로 답해. 문제 사진·첨부 풀이나 "
      + "길고 여러 단계인 문제 풀이 설명이 필요하면 다른 말 없이 정확히 " + MARKER + " 만 답해.";

  /** 넘길 답인가: 표시가 들어 있거나 비었다(거절은 공급자 쪽에서 빈 글로 바꾼다). */
  public static boolean escalates(String text) {
    return text == null || text.isBlank() || text.contains(MARKER);
  }

  /** 자유대화 글을 화면에 흘리되, 표시일 수 있는 앞부분은 붙잡아 둔다. */
  static final class Guard implements Consumer<String> {
    private final Consumer<String> next;
    private final StringBuilder held = new StringBuilder();
    private boolean open;

    Guard(Consumer<String> next) {
      this.next = next;
    }

    @Override
    public void accept(String delta) {
      if (open) {
        next.accept(delta);
        return;
      }
      held.append(delta);
      String head = held.toString().stripLeading();
      if (head.length() < MARKER.length() ? MARKER.startsWith(head) : head.startsWith(MARKER)) return;
      open = true;
      next.accept(held.toString());
      held.setLength(0);
    }
  }
}
