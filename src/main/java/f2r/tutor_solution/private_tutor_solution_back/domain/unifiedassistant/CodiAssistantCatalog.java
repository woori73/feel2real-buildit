package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 코디와 함께 일하는 외부 AI 비서의 이름과 역할. 기기는 등록한 비서의 앱 종류 이름만 보내고, 서버는 이 목록에 있는 이름만
 * 모델에게 넘긴다(별칭·임의 문장으로 지시를 끼워 넣지 못하게). 이름은 한국 사용자가 부르는 한국어 이름이 기준이고,
 * 영문 이름 등 별칭으로 와도 한국어 이름으로 바꿔 받는다. Android {@code AssistantCatalog}와 이름·별칭이 같아야 한다.
 */
final class CodiAssistantCatalog {
  /** 한국어 이름 → 역할(고르기 창과 같은 순서). */
  static final Map<String, String> ROLES;
  /** 별칭 → 한국어 이름. */
  static final Map<String, String> ALIASES;

  static {
    var roles = new LinkedHashMap<String, String>();
    var aliases = new LinkedHashMap<String, String>();
    add(roles, aliases, "제미나이", "구글 검색·지도·유튜브 정보와 함께 찾기", "Gemini");
    add(roles, aliases, "뮤즈", "개인 일정·할 일·예약을 챙기는 개인 에이전트(학원 맥락은 코디가 정리해 건넴)", "Muse");
    add(roles, aliases, "피클", "전화 대행·예약·주문 같은 심부름(학원 맥락은 코디가 정리해 건넴)", "Pickle");
    // 출시 예정 공공 AI 비서: 역할은 출시 후 공식 기능을 확인해 고친다.
    add(roles, aliases, "모두의 AI 비서", "공공 서비스·정부 지원 안내", "모두의 AI", "모두의AI");
    add(roles, aliases, "챗GPT", "폭넓은 질문 답변·아이디어·글 다듬기", "ChatGPT");
    add(roles, aliases, "클로드", "긴 글 읽기·정리·글쓰기·분석", "Claude");
    add(roles, aliases, "코파일럿", "웹 검색 기반 답변·문서 초안", "Copilot");
    add(roles, aliases, "퍼플렉시티", "출처를 붙인 웹 검색 답변", "Perplexity");
    add(roles, aliases, "딥시크", "수학·코딩·논리 풀이", "DeepSeek");
    add(roles, aliases, "그록", "최신 소식·실시간 화제 찾기", "Grok");
    ROLES = Collections.unmodifiableMap(roles);
    ALIASES = Collections.unmodifiableMap(aliases);
  }

  private static void add(Map<String, String> roles, Map<String, String> aliases, String name, String role, String... others) {
    roles.put(name, role);
    for (String other : others) aliases.put(other, name);
  }

  private CodiAssistantCatalog() {}

  /** 목록의 한국어 이름. 별칭이면 한국어 이름으로 바꾸고, 목록에 없는 이름은 null. */
  static String name(String called) {
    if (called == null) return null;
    return ROLES.containsKey(called) ? called : ALIASES.get(called);
  }

  /** 목록에 있는 이름(별칭 포함)의 역할. 없는 이름은 null. */
  static String role(String called) {
    String name = name(called);
    return name == null ? null : ROLES.get(name);
  }
}
