package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiWorkAgent.Card;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiWorkAgent.Choice;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 「비서방 열어줘」「받은 자료 보여줘」처럼 코디 화면을 열어 달라는 말에, 같은 모델 답 끝의 [[화면: 키]] 줄을
 * 떼어 「○○ 열기」 버튼 카드(type=SCREEN)로 바꾼다(모델 추가 호출 없음). 메뉴 경로·주소를 글로 설명하지 않게 한다.
 * 허용한 키만 카드가 되고, 모르는 키는 버린다. 카드는 저장하지 않는다(지난 대화를 다시 열어도 화면이 저절로 열리지 않음).
 */
final class CodiScreens {
  static final String CARD = "SCREEN";
  static final int MAX = 2;

  /** 화면 키(클라이언트 codi_screens.js와 같은 목록)와 버튼 글. academy=true면 학원 업무 공간에서만 보인다. */
  enum Screen {
    ROOM("room", "비서방 열기", false),
    HISTORY("history", "지난 대화 보기", false),
    ASSISTANTS("assistants", "비서 설정 열기", false),
    SETTINGS("settings", "설정 열기", false),
    VOICE("voice", "목소리 바꾸기", false),
    MORNING("morning", "아침 알림 설정", false),
    MEMORIES("memories", "코디 기억 보기", false),
    NEW_CHAT("newChat", "새 대화 시작", false),
    VAULT("vault", "코디 금고 열기", true),
    CONTACTS("contacts", "연락처 열기", true),
    INBOX("inbox", "다른 AI가 보낸 자료 보기", true),
    CONNECT("connect", "내 AI 연결하기", true),
    SETUP("setup", "학원 설정 열기", true),
    EXPLORE("explore", "맡길 수 있는 일 보기", true),
    MEETING("meeting", "회의 기록 시작", true);

    final String key;
    final String label;
    final boolean academy;

    Screen(String key, String label, boolean academy) {
      this.key = key;
      this.label = label;
      this.academy = academy;
    }

    static Screen of(String key) {
      for (var screen : values()) if (screen.key.equals(key)) return screen;
      return null;
    }
  }

  /** 두 모델(Claude·ChatGPT)이 같이 쓰는 시스템 지시. 고정 문구라 캐시되는 시스템 블록에 들어간다. */
  static final String INSTRUCTION = """
      사용자가 코디 화면을 열어 달라고 하거나 그 화면에서만 할 수 있는 일을 부탁하면(예: 「비서방 열어줘」「받은 자료 보여줘」「다른 AI가 보낸 자료」「회의 기록 시작해」「목소리 바꿔」「아침 알림 켜줘」「기억 설정」「둘러보기」) 메뉴 위치·주소를 설명하지 말고 짧게 한 문장으로 답한 뒤 맨 마지막 줄에 [[화면: 키]]를 붙입니다.
      키: room(비서방) history(지난 대화) assistants(비서 설정) settings(설정) voice(목소리) morning(아침 알림) memories(코디 기억) newChat(새 대화) vault(코디 금고) contacts(연락처·초대) inbox(받은 자료·다른 AI가 보낸 자료) connect(내 AI 연결하기) setup(학원 처음 설정) explore(둘러보기·맡길 수 있는 일) meeting(회의·강의 녹음 기록).
      이 줄은 화면 글에서 지워지고 「열기」 버튼으로만 보입니다. 도구로 바로 할 수 있는 일(출결 기록, 휴대폰 알람·일정 등)은 도구를 먼저 쓰고, 화면은 도구가 없을 때만 엽니다. 화면을 열 일이 없으면 붙이지 않습니다.
      """;

  record Split(String text, List<Screen> screens) {}

  private static final Pattern BLOCK = Pattern.compile("\\[\\[\\s*화면\\s*[:：]\\s*([A-Za-z]{1,20})\\s*\\]\\]");

  private CodiScreens() {}

  /** 답에서 화면 줄을 모두 지우고, 허용한 키만 순서대로 최대 {@link #MAX}개 돌려준다. personal이면 학원 전용 화면은 뺀다. */
  static Split split(String reply, boolean personal) {
    if (reply == null || reply.isEmpty()) return new Split(reply == null ? "" : reply, List.of());
    var matcher = BLOCK.matcher(reply);
    var kept = new LinkedHashSet<Screen>();
    boolean found = false;
    while (matcher.find()) {
      found = true;
      var screen = Screen.of(matcher.group(1));
      if (screen != null && !(personal && screen.academy) && kept.size() < MAX) kept.add(screen);
    }
    if (!found) return new Split(reply, List.of());
    String text = BLOCK.matcher(reply).replaceAll("").replaceAll("[ \\t]+(\\r?\\n)", "$1").strip();
    return new Split(text, List.copyOf(kept));
  }

  /** 화면 카드: type=SCREEN, summary=버튼 글, choices 하나(id=화면 키). 승인할 것이 없어 status=screen. */
  static List<Card> withScreenCards(List<Card> cards, List<Screen> screens) {
    if (screens == null || screens.isEmpty()) return cards;
    var all = new ArrayList<Card>(cards == null ? List.of() : cards);
    for (var screen : screens)
      all.add(new Card(UUID.randomUUID().toString(), CARD, screen.label,
          List.of(new Choice(screen.key, screen.label)), "screen", false));
    return List.copyOf(all);
  }
}
