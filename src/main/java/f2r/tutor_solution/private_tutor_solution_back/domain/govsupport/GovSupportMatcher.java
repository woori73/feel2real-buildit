package f2r.tutor_solution.private_tutor_solution_back.domain.govsupport;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 규칙 기반 프로필 매칭(LLM 없음). 「볼 만한 후보」를 고를 뿐 자격 판정이 아니다.
 * 키워드 목록은 이 상수가 단일 출처다(설정 파일·관리 화면 없음). 테스트로 고정한다.
 */
public final class GovSupportMatcher {

  public static final String ACADEMY = "ACADEMY";
  public static final String STARTUP = "STARTUP";

  /** 포함 키워드: 제목·대상·요약·해시태그에서 찾는다. 띄어쓰기는 무시한다. 영문만인 키워드는 단어 단위로 찾는다. */
  public static final Map<String, List<String>> INCLUDE = includeKeywords();

  /** 제외 키워드: 제목·대상에서 찾는다. 두 프로필에 같이 적용한다. */
  public static final List<String> EXCLUDE = List.of(
      "농업", "어업", "수출 전용", "수출기업 전용", "제조 전용", "제조업 전용", "제조기업 전용");

  /** 서울 외 광역 시·도. 소관기관·제목에 이것만 있고 「전국」「서울」이 없으면 지역 한정 공고로 보고 뺀다. */
  public static final List<String> OTHER_REGIONS = List.of(
      "부산", "대구", "인천", "광주", "대전", "울산", "세종", "강원", "충북", "충남", "충청북도", "충청남도",
      "전북", "전남", "전라북도", "전라남도", "경북", "경남", "경상북도", "경상남도", "제주", "경기도", "[경기]");

  private static final Pattern ASCII_ONLY = Pattern.compile("[A-Za-z&]+");

  private GovSupportMatcher() {}

  public record Match(List<String> profiles, List<String> keywords) {
    static final Match NONE = new Match(List.of(), List.of());
  }

  private static Map<String, List<String>> includeKeywords() {
    Map<String, List<String>> map = new LinkedHashMap<>();
    map.put(ACADEMY, List.of("소상공인", "자영업", "교육서비스", "학원", "교습소", "경영안정", "바우처", "판로",
        "디지털 전환", "스마트상점", "고용", "서울", "혁신 소상공인", "스마트서비스"));
    map.put(STARTUP, List.of("창업", "예비창업", "초기창업", "스타트업", "AI", "인공지능", "에듀테크", "SW", "데이터",
        "바우처", "R&D", "클라우드", "AI바우처", "AI 바우처", "데이터바우처", "데이터 바우처", "클라우드 바우처",
        "AI 통합 바우처", "AX", "원스톱 바우처", "모두의 창업", "공급기업", "희망리턴", "재기사업화", "재창업", "TIPS", "POOL"));
    return java.util.Collections.unmodifiableMap(map);
  }

  public static Match match(BizinfoParser.Notice notice) {
    String content = join(notice.title(), notice.targetText(), notice.summaryText(), notice.hashtags());
    if (containsAny(join(notice.title(), notice.targetText()), EXCLUDE)) return Match.NONE;
    if (otherRegionOnly(join(notice.ministry(), notice.title()))) return Match.NONE;

    List<String> profiles = new ArrayList<>();
    Set<String> keywords = new LinkedHashSet<>();
    Set<String> seen = new LinkedHashSet<>();
    for (var entry : INCLUDE.entrySet()) {
      boolean hit = false;
      for (String keyword : entry.getValue()) {
        if (contains(content, keyword)) {
          hit = true;
          if (seen.add(squash(keyword))) keywords.add(keyword);
        }
      }
      if (hit) profiles.add(entry.getKey());
    }
    return profiles.isEmpty() ? Match.NONE : new Match(List.copyOf(profiles), List.copyOf(keywords));
  }

  static boolean otherRegionOnly(String text) {
    String squashed = squash(text);
    if (squashed.contains("전국") || squashed.contains("서울")) return false;
    return OTHER_REGIONS.stream().anyMatch(region -> squashed.contains(squash(region)));
  }

  static boolean contains(String text, String keyword) {
    if (ASCII_ONLY.matcher(keyword).matches()) {
      // 「AX」「AI」처럼 짧은 영문은 다른 영단어 안(예: TAX, MAIL)에서 잡히지 않게 단어 단위로 찾는다.
      String upper = text.toUpperCase(Locale.ROOT);
      return Pattern.compile("(?<![A-Z])" + Pattern.quote(keyword.toUpperCase(Locale.ROOT)) + "(?![A-Z])")
          .matcher(upper).find();
    }
    return squash(text).contains(squash(keyword));
  }

  private static boolean containsAny(String text, List<String> keywords) {
    return keywords.stream().anyMatch(keyword -> contains(text, keyword));
  }

  private static String squash(String text) {
    return text.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
  }

  private static String join(String... parts) {
    StringBuilder sb = new StringBuilder();
    for (String part : parts) if (part != null) sb.append(part).append('\n');
    return sb.toString();
  }
}
