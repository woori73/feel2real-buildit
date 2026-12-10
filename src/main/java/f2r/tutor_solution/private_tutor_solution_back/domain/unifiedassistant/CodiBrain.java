package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 코디 답변 모델 스위치(원장 결정 2026-12-10, docs/codi/CODI_MODEL_POLICY_r1.md §3-1).
 *
 * <p>codi.default-brain(CODI_DEFAULT_BRAIN)이 「자동」·값 없음의 답변 모델과 자동·백그라운드 호출(압축 요약·기억 후보·회의 정리·화면 조작·비서 비교)의
 * 공급자를 정한다. 화면에서 Claude/ChatGPT를 직접 고르면 그 선택을 따른다. 한 줄로 되돌릴 수 있다(CODI_DEFAULT_BRAIN=claude).
 */
@Component
final class CodiBrain {
  static final String CLAUDE = "claude";
  static final String CHATGPT = "chatgpt";

  private final String defaultBrain;

  CodiBrain(@Value("${codi.default-brain:chatgpt}") String defaultBrain) {
    String value = defaultBrain == null ? "" : defaultBrain.strip().toLowerCase(java.util.Locale.ROOT);
    if (!CLAUDE.equals(value) && !CHATGPT.equals(value))
      throw new IllegalArgumentException("codi.default-brain은 claude 또는 chatgpt여야 합니다.");
    this.defaultBrain = value;
  }

  String defaultBrain() {
    return defaultBrain;
  }

  /** 자동·백그라운드 호출을 ChatGPT(가벼운 모델)로 보낼지. */
  boolean chatGptByDefault() {
    return CHATGPT.equals(defaultBrain);
  }

  /** 화면 선택(auto·claude·chatgpt·없음)을 실제 공급자 이름으로 바꾼다. */
  String provider(String requested) {
    String brain = CLAUDE.equals(requested) || CHATGPT.equals(requested) ? requested : defaultBrain;
    return CHATGPT.equals(brain) ? "ChatGPT" : "Claude";
  }

  /**
   * 학원 업무 턴이면 작업 모델(sol), 아니면 가벼운 모델(terra).
   * 학원 업무 = 학원 원장·관리자에게 F2R 학원 도구가 붙은 턴, 사진·첨부(채점 포함), 승인 카드에 답하는 턴.
   */
  static boolean work(boolean academyTools, boolean attachments, boolean approvalReply) {
    return academyTools || attachments || approvalReply;
  }
}
