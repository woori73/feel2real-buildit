package kr.co.feel2real.codi;

import java.util.*;

/**
 * 「카톡 화면 진단」(시연 앱 메뉴). 원장이 카톡 방을 연 상태에서 누르면 제목 줄 주변 노드의 text·contentDescription 만 화면에 보인다.
 * 「나와의 채팅」 본인 방 표시와 단체방 인원 숫자를 실기에서 확정하려는 용도다.
 *
 * <p>읽는 범위: 화면 위쪽 제목 줄 띠 안의, 입력칸이 아닌 노드만(대화 내용·친구 목록은 읽지 않음). 결과는 화면에만 보이고 서버·Claude 로 보내지
 * 않으며 저장하지 않는다. 캡처에 사람 이름이 남지 않게 이름처럼 보이는 글(한글 2~4자 낱말)은 가린다.
 */
final class KakaoDiagnosis {
  /** 제목 줄 띠: 화면 높이의 이 비율보다 위에서 끝나는 노드만. */
  static final double TITLE_BAND = 0.16;

  static final int MAX_ROWS = 24;
  /** 화면 글자인 기능 낱말(가리지 않음). */
  private static final Set<String> KEEP =
      Set.of("나와의", "채팅", "채팅방", "검색", "메뉴", "뒤로", "서랍", "통화", "더보기", "알림", "단체", "대화",
          "친구", "설정", "프로필", "전화", "음성", "영상", "보이스톡", "페이스톡", "이전", "닫기", "버튼", "열기", "톡서랍",
          "오픈채팅", "멤버", "참여자", "인원", "명");

  record Row(String id, String cls, String text, String desc, int top, int bottom, boolean editable) {}

  private KakaoDiagnosis() {}

  /** 이름처럼 보이는 한글 낱말을 가린다. 숫자·한 글자(「나」)·기능 낱말은 그대로 둔다. */
  static String mask(String value) {
    if (value == null || value.isBlank()) return "";
    var out = new StringBuilder();
    for (String token : value.trim().split("\\s+")) {
      String bare = token.replaceAll("[()\\[\\]·,.:!?]", "");
      boolean nameLike = bare.matches("[가-힣]{2,4}") && !KEEP.contains(bare);
      out.append(out.length() == 0 ? "" : " ").append(nameLike ? "○".repeat(bare.length()) : token);
    }
    String s = out.toString();
    return s.length() > 40 ? s.substring(0, 40) + "…" : s;
  }

  /** 띠 안·입력칸 아님·글이나 설명이 있는 노드만 고른다. */
  static List<Row> titleBand(List<Row> all, int screenHeight) {
    int limit = (int) (screenHeight * TITLE_BAND);
    var out = new ArrayList<Row>();
    for (Row r : all) {
      if (r.editable() || r.bottom() > limit || r.top() < 0) continue;
      if ((r.text() == null || r.text().isBlank()) && (r.desc() == null || r.desc().isBlank())) continue;
      out.add(r);
      if (out.size() >= MAX_ROWS) break;
    }
    return out;
  }

  /** 화면에 보일 진단 결과. 지금 코드가 이 방을 어떻게 판단하는지도 함께 보인다. */
  static String report(List<Row> band) {
    var lines = new ArrayList<String>();
    var beside = new ArrayList<String>();
    for (Row r : band) {
      beside.add(Objects.toString(r.text(), ""));
      beside.add(Objects.toString(r.desc(), ""));
      String id = r.id() == null ? "" : r.id().replaceFirst("^.*:id/", "");
      String cls = r.cls() == null ? "" : r.cls().replaceFirst("^.*\\.", "");
      lines.add("· " + (id.isEmpty() ? "-" : id) + " [" + cls + "] 글=「" + mask(r.text()) + "」 설명=「" + mask(r.desc()) + "」");
    }
    int members = PhoneTask.memberCount(beside);
    boolean self = PhoneTask.selfChat(beside);
    String verdict = PhoneTask.sendableRoom(members, self)
        ? (self ? "나와의 채팅으로 판단 → 보낼 수 있음" : "단체방(인원 " + members + ")으로 판단 → 보낼 수 있음")
        : "1:1 또는 판단 불가 → 보내지 않음";
    return "카톡 화면 진단 (제목 줄 " + band.size() + "개, 서버로 보내지 않음)\n"
        + String.join("\n", lines)
        + (lines.isEmpty() ? "제목 줄에서 글을 찾지 못했어요. 카톡 방을 연 상태에서 눌러 주세요." : "")
        + "\n지금 판단(제목 줄 전체 기준): " + verdict;
  }
}
