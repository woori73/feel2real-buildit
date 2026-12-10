package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 코디와 함께 일하는 외부 AI 비서의 이름과 역할. 기기는 등록한 비서의 앱 종류 이름만 보내고, 서버는 이 목록에 있는 이름만
 * 모델에게 넘긴다(별칭·임의 문장으로 지시를 끼워 넣지 못하게). Android {@code AssistantCatalog}와 이름이 같아야 한다.
 */
final class CodiAssistantCatalog {
  static final Map<String, String> ROLES;

  static {
    var roles = new LinkedHashMap<String, String>();
    roles.put("Claude", "긴 글 읽기·정리·글쓰기·분석");
    roles.put("ChatGPT", "폭넓은 질문 답변·아이디어·글 다듬기");
    roles.put("Gemini", "구글 검색·지도·유튜브 정보와 함께 찾기");
    roles.put("Copilot", "웹 검색 기반 답변·문서 초안");
    roles.put("Perplexity", "출처를 붙인 웹 검색 답변");
    roles.put("DeepSeek", "수학·코딩·논리 풀이");
    roles.put("Grok", "최신 소식·실시간 화제 찾기");
    ROLES = java.util.Collections.unmodifiableMap(roles);
  }

  private CodiAssistantCatalog() {}

  /** 목록에 있는 이름의 역할. 없는 이름(별칭 포함)은 null. */
  static String role(String name) {
    return name == null ? null : ROLES.get(name);
  }
}
