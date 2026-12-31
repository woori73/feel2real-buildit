package f2r.tutor_solution.private_tutor_solution_back.domain.phonebrowser;

import java.net.URI;
import java.util.Locale;

/**
 * 코디가 사용자와 함께 끝까지 하는 두 사이트의 순서(원장 지시 2026-12-25). 그 사이트를 열거나 읽을 때만 결과에 붙인다.
 *
 * <p>금감원 앞쪽 화면은 2026-09-24 실제 화면 기록(NEWSTART_FSS_AGENT_HANDOFF), 인증 뒤 화면은 카페 #2961 안내,
 * 새출발기금은 A to Z 4단계와 캠코 공식 신청 절차(newstartfund.or.kr/Contents/Prod.do, 2026-12-26 검색 결과로 확인. 실제 화면은 아직 못 봄)에서 가져왔다. 화면이 다르면 코디는 지금 읽은 화면을 따른다.
 */
public final class SiteGuides {
  static final String FSS_URL = "https://www.fss.or.kr/fss/minwon/search.jsp";
  static final String NEWSTART_URL = "https://www.newstartfund.or.kr/";

  private static final String COMMON = """
      아래는 지난 화면 기록입니다. 지금 읽은 화면과 다르면 지금 화면을 따르세요.
      - 이름·생년월일·주민등록번호·연락처·주소 같은 본인 정보와 본인인증은 사용자가 직접 합니다. 한 번에 짧게 부탁하고, 마치면 위쪽 「다 했어요」를 누르라고 하세요. 인증 창은 건드리지 마세요.
      - 동의 화면에서는 무엇에 동의하는지 한 줄로 알리고, 사용자가 동의한다고 하면 대신 고르세요.
      - 나머지 고르기·글 넣기·다음 누르기는 코디가 합니다. 화면의 notice는 사이트가 띄운 안내 글입니다.
      - 사용자가 말하지 않은 사실을 만들지 마세요. 모르는 칸은 한 가지씩 물어보세요.
      - 마지막 제출 전에 넣은 내용을 짧게 보여 주고 제출 단추를 누르세요. 승인 카드가 뜨고, 사용자가 누르면 그때 제출됩니다. 제출 뒤 화면에서 접수번호를 읽어 알려 주세요. 접수번호를 보기 전에는 접수됐다고 말하지 마세요.
      """;

  private static final java.util.regex.Pattern APPLY = java.util.regex.Pattern.compile(
      "(금감원|금융감독원|새출발기금|부실차주)[\\s\\S]*(열|신청|접수|넣어|제출|같이|함께)");

  /**
   * 회원이 금융감독원 민원이나 새출발기금 신청을 함께 하자고 했을 때 이번 턴에 붙이는 한 줄. 「금감원 화면을 열어」를 지도 찾기로
   * 고른 일이 있었다(2026-12-26 실사용). 해당 없으면 빈 글.
   */
  public static String hint(String question, java.util.List<String> earlier) {
    if (question == null || !APPLY.matcher(question).find()) {
      // 답만 이어 쓰는 턴(「세 번 왔어요」)에서도 신청이 끝까지 이어지게 한다(2026-12-27 실사용: 질문하고 답만 나옴).
      return earlier.stream().anyMatch(q -> q != null && APPLY.matcher(q).find())
          ? "\n[함께 하던 신청] 앞에서 시작한 신청·민원의 답이면 " + BrowserTools.READ + "로 지금 화면을 읽고(닫혔으면 " + BrowserTools.OPEN
              + "로 다시 엽니다: 금융감독원 민원 " + FSS_URL + ", 새출발기금 " + NEWSTART_URL
              + ") 다음 칸을 이어서 넣습니다. 다른 이야기면 그 말에 답합니다.\n" : "";
    }
    return "\n[신청 사이트 열기] 사이트를 열거나 신청·민원을 함께 하자는 말이면 앱 안 브라우저 도구 " + BrowserTools.OPEN
        + "로 엽니다(금융감독원 민원 " + FSS_URL + ", 새출발기금 " + NEWSTART_URL
        + "). 지도 찾기나 공유 카드로 대신하지 않습니다. 궁금한 것만 물었으면 그대로 답합니다.\n";
  }

  private static final String FSS = """
      [금융감독원 민원 순서]
      0. 이 화면을 열어 둔 채 민원 글부터 정합니다. 아직 없으면 채권사 이름, 추심한 사람의 연락처(알면 이름), 언제 몇 번 어떤 연락이 왔는지, 새출발기금 신청 전인지 심사 중인지, 바라는 것을 물어 제목(40자 안)·요지·본문을 쓰고 맞는지 확인받으세요. 위법이라고 단정하지 말고 「적절한 절차인지 확인해 주시기 바랍니다」처럼 쓰세요.
      1. 유사사례 검색 화면 맨 아래 [신청](이름은 「민원신청 버튼」)을 누릅니다.
      2. 「금융회사에 사실확인이 필요한 민원입니까?」를 물으면 추심 중단을 바라는 본인 거래 민원인지 사용자에게 확인해 고르고 [다음]. 카페 안내는 [아니요]였습니다.
      3. 개인정보·민감정보·고유식별정보 동의 → [다음] → 뜨는 창의 [민원신청](아직 제출이 아닙니다).
      4. 본인 정보 화면: 사용자가 성명·연락처·주소·이메일을 넣고 [본인인증받기]를 합니다. 「과거 동일 내용 민원」은 사용자에게 물어 고르고, 회신 방법은 전자통지(카카오톡)를 권하세요.
      5. 금융회사 고르기(카드사는 기타 → 카드), 상품·유형 고르기, 유형에 맞는 것이 없으면 기타에 「추심 중단 요청」.
      6. 제목·요지·본문에 확인받은 글을 넣습니다. 첨부는 선택입니다.
      7. [등록]이 마지막 제출입니다.
      신용보증재단·신용보증기금은 금융감독원 소관이 아니니 국민신문고를 안내하세요.
      """;

  private static final String NEWSTART = """
      [새출발기금 부실차주 신청 순서]
      0. 신청 전에 확인하세요: 3개월(90일) 이상 연체인가, 사업을 한 기간이 맞는가(2026년 12월 31일 신청분까지는 2020년 4월~2025년 6월, 2027년 1월 1일 신청분부터는 2020년 4월~2026년 6월이고, 개업일부터 신청일까지 쉰 기간을 빼고 6개월 이상 영업), 최근 6개월 안에 새로 받은 대출이 전체 대출의 30%를 넘는가. 연체 90일 미만(부실우려차주)이면 신용회복위원회(1600-5500)로 신청합니다. 신청은 원칙적으로 한 번뿐이라, 하나라도 불확실하면 제출하지 말고 새출발기금 1660-1378에 먼저 확인하도록 하세요.
      - 서비스 중단 화면이 나오면 그 화면의 기간과 시간을 알려 주고, 열리는 시간에 다시 하자고 하세요. 2027년 1월 10일까지는 평일 9~18시에만 열립니다(2026-12-25 화면 확인).
      1. 준비물: 사업자번호, 폐업했으면 폐업사실증명, 임대차계약서, 은행·제2금융권·증권사 계좌 내역. 사람마다 다르니 화면이 달라는 것만 준비합니다.
      - 캠코 공식 순서: 본인인증 → 정보제공 동의 → 신청자격 확인 → 채무내역 조회 → 추가정보 작성 → 신청접수 완료. 지금 몇 번째인지 짧게 알려 주며 함께 갑니다. 미리 보고 싶다면 캠코TV 공식 영상 「새출발기금 홈페이지 신청 방법」(https://www.youtube.com/watch?v=GALYPhiZLaw)을 알려 주세요.
      2. 채무조정 신청으로 들어가 유의사항을 읽고 사용자에게 중요한 것만 알려 준 뒤, 본인인증은 사용자가 합니다. 신청은 사업자 대표 본인만 합니다.
      3. 정보제공 동의: 무엇에 동의하는지 한 줄로 알리고 사용자 뜻대로 고릅니다.
      4. 신청자격 확인과 채무내역 조회: 조회된 채무를 화면에 나온 대로 하나씩 확인하고 조정할 것을 사용자가 고릅니다.
      5. 추가정보 작성: 재산·소득·채무는 사용자가 말한 사실 그대로 넣습니다. 빠뜨리면 나중에 약정이 취소될 수 있다고 알리고, 재산을 숨기거나 줄이는 방법은 돕지 마세요.
      6. 마지막 [신청]이 제출입니다. 누르기 전에 채무 목록·재산·연락처를 한 번에 보여 주세요.
      7. 접수번호가 나오면 알려 주고, 추심하는 금융회사에 번호를 알리라고 하세요.
      """;

  private SiteGuides() {}

  /** 그 주소의 순서 안내. 모르는 사이트면 빈 글. */
  static String of(String url) {
    String host;
    try {
      host = URI.create(url == null ? "" : url.strip()).getHost();
    } catch (IllegalArgumentException malformed) {
      return "";
    }
    if (host == null) return "";
    host = host.toLowerCase(Locale.ROOT);
    if (under(host, "fss.or.kr")) return FSS + COMMON;
    if (under(host, "newstartfund.or.kr") || under(host, "xn--jj0bzcx22cxqefnt.kr")) return NEWSTART + COMMON;
    return "";
  }

  private static boolean under(String host, String site) {
    return host.equals(site) || host.endsWith("." + site);
  }
}
