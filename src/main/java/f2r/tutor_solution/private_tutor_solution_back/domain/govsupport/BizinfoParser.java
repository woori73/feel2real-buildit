package f2r.tutor_solution.private_tutor_solution_back.domain.govsupport;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * 기업마당 공고 API(bizinfoApi.do, dataType=json) 응답을 공고 목록으로 바꾼다.
 * 쓰는 필드만 읽고 모르는 필드는 무시한다. 응답 모양이 다르면 예외 대신 실패 결과를 돌려준다.
 */
public final class BizinfoParser {

  static final String SITE = "https://www.bizinfo.go.kr";
  static final int SUMMARY_MAX = 2000;

  private static final ObjectMapper JSON = JsonMapper.builder().build();
  private static final Pattern DATE = Pattern.compile("(\\d{4})[-./]?(\\d{2})[-./]?(\\d{2})");

  private BizinfoParser() {}

  /** 공고 한 건(저장 전, 매칭 전). summaryText는 HTML을 지운 2,000자 이하 글이다. */
  public record Notice(String externalId, String title, String url, String ministry, String agency,
      String applyPeriodText, LocalDate applyEndDate, String targetText, String summaryText, String field,
      String hashtags, LocalDateTime postedAt) {}

  /** error가 null이면 성공이다. */
  public record Parsed(List<Notice> notices, String error) {
    static Parsed ok(List<Notice> notices) { return new Parsed(notices, null); }
    static Parsed failed(String error) { return new Parsed(List.of(), error); }
    public boolean success() { return error == null; }
  }

  public static Parsed parse(String body) {
    JsonNode root;
    try {
      root = JSON.readTree(body == null ? "" : body);
    } catch (JacksonException e) {
      return Parsed.failed("JSON이 아닌 응답");
    }
    JsonNode items = root == null ? null : root.get("jsonArray");
    if (items == null || !items.isArray()) return Parsed.failed("jsonArray 배열이 없는 응답");
    List<Notice> notices = new ArrayList<>();
    for (JsonNode item : items) {
      String id = text(item, "pblancId");
      String title = text(item, "pblancNm");
      if (id == null || title == null) continue;
      String period = text(item, "reqstBeginEndDe");
      notices.add(new Notice(id, title, absoluteUrl(text(item, "pblancUrl")), text(item, "jrsdInsttNm"),
          text(item, "excInsttNm"), period, applyEndDate(period), text(item, "trgetNm"),
          summary(text(item, "bsnsSumryCn")), text(item, "pldirSportRealmLclasCodeNm"), text(item, "hashtags"),
          postedAt(text(item, "creatPnttm"))));
    }
    return Parsed.ok(notices);
  }

  /** 신청 기간 글에서 마지막 날짜를 마감일로 본다. 「상시」「예산 소진 시」처럼 날짜가 없으면 null. */
  public static LocalDate applyEndDate(String period) {
    if (period == null) return null;
    Matcher m = DATE.matcher(period);
    LocalDate last = null;
    while (m.find()) {
      try {
        last = LocalDate.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
      } catch (DateTimeException ignored) {
        // 날짜가 아닌 숫자는 건너뛴다.
      }
    }
    return last;
  }

  static String absoluteUrl(String url) {
    if (url == null) return null;
    if (url.startsWith("http://") || url.startsWith("https://")) return url;
    return SITE + (url.startsWith("/") ? url : "/" + url);
  }

  static String summary(String html) {
    if (html == null) return null;
    String plain = Jsoup.parse(html).text().strip();
    if (plain.isEmpty()) return null;
    return plain.length() <= SUMMARY_MAX ? plain : plain.substring(0, SUMMARY_MAX);
  }

  static LocalDateTime postedAt(String value) {
    if (value == null) return null;
    try {
      if (value.length() >= 19) return LocalDateTime.parse(value.substring(0, 19).replace(' ', 'T'));
      if (value.length() >= 10) return LocalDate.parse(value.substring(0, 10)).atStartOfDay();
    } catch (DateTimeException ignored) {
      // 모르는 형식이면 등록 시각을 비워 둔다.
    }
    return null;
  }

  private static String text(JsonNode item, String field) {
    JsonNode node = item.get(field);
    if (node == null || node.isNull()) return null;
    String value = node.isValueNode() ? node.asString() : node.toString();
    value = value == null ? null : value.strip();
    return value == null || value.isEmpty() ? null : value;
  }
}
