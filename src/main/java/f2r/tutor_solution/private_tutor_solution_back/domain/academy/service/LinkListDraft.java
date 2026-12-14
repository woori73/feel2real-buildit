package f2r.tutor_solution.private_tutor_solution_back.domain.academy.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Iterator;
import java.util.Set;

/**
 * 링크 목록(sec-linklist) 데이터 검증(2026-12-12). 값은 {@code builderDraft.linkListJson}(JSON 객체 문자열)에 담긴다.
 *
 * <pre>{"title":"섹션 제목","heroButton":"첫 화면 버튼 글(선택)",
 *  "columns":[{"heading":"칸 제목","items":[{"label":"항목 이름","meta":"보조 글(선택)","url":"https://..."}]}],
 *  "notes":["안내 한 줄"]}</pre>
 *
 * <p>여러 칸으로 나눈 바로가기 목록을 보여 주는 범용 섹션이다. 회원이 입력한 값만 저장하고 형식·길이만 검사한다.
 * 비어 있으면 섹션은 렌더되지 않는다. 주소는 https:// 또는 같은 사이트 경로(/로 시작)만 허용한다.
 * HTML 이스케이프는 렌더러가 항상 한다(저장 값은 원문). 순수 정적 유틸리티라 컨테이너 없이 단위 테스트할 수 있다.
 */
final class LinkListDraft {

  static final int MAX_JSON_LENGTH = 8000;
  static final int MAX_TITLE = 60;
  static final int MAX_HERO_BUTTON = 40;
  static final int MAX_COLUMNS = 4;
  static final int MAX_HEADING = 40;
  static final int MAX_ITEMS = 12;
  static final int MAX_LABEL = 60;
  static final int MAX_META = 30;
  static final int MAX_URL = 300;
  static final int MAX_NOTES = 3;
  static final int MAX_NOTE = 100;
  private static final Set<String> ROOT_KEYS = Set.of("title", "heroButton", "columns", "notes");
  private static final Set<String> COLUMN_KEYS = Set.of("heading", "items");
  private static final Set<String> ITEM_KEYS = Set.of("label", "meta", "url");
  private static final ObjectMapper MAPPER = new ObjectMapper();

  private LinkListDraft() {}

  /** linkListJson 검증. 비어 있으면 통과(링크 목록 없음). 잘못된 값은 IllegalArgumentException(메시지는 사용자에게 보인다). */
  static void validate(String json) {
    if (json == null || json.isBlank()) return;
    if (json.length() > MAX_JSON_LENGTH) {
      throw new IllegalArgumentException("링크 목록 데이터는 " + MAX_JSON_LENGTH + "자 이하로 입력해야 합니다.");
    }
    JsonNode root;
    try {
      root = MAPPER.readTree(json);
    } catch (JsonProcessingException e) {
      throw new IllegalArgumentException("링크 목록 데이터 형식이 올바르지 않습니다.");
    }
    if (root == null || !root.isObject()) {
      throw new IllegalArgumentException("링크 목록 데이터는 JSON 객체여야 합니다.");
    }
    onlyKeys(root, ROOT_KEYS, "링크 목록");
    text(root, "title", MAX_TITLE, "링크 목록 제목");
    text(root, "heroButton", MAX_HERO_BUTTON, "첫 화면 버튼 글");
    JsonNode columns = root.get("columns");
    if (columns == null || !columns.isArray() || columns.isEmpty() || columns.size() > MAX_COLUMNS) {
      throw new IllegalArgumentException("링크 목록 칸은 1~" + MAX_COLUMNS + "개여야 합니다.");
    }
    for (JsonNode column : columns) validateColumn(column);
    JsonNode notes = root.get("notes");
    if (notes != null && !notes.isNull()) {
      if (!notes.isArray() || notes.size() > MAX_NOTES) {
        throw new IllegalArgumentException("링크 목록 안내는 최대 " + MAX_NOTES + "줄까지 입력할 수 있습니다.");
      }
      for (JsonNode note : notes) {
        if (!note.isTextual() || note.asText().length() > MAX_NOTE) {
          throw new IllegalArgumentException("링크 목록 안내 한 줄은 " + MAX_NOTE + "자 이하의 문자열이어야 합니다.");
        }
      }
    }
  }

  private static void validateColumn(JsonNode column) {
    if (column == null || !column.isObject()) {
      throw new IllegalArgumentException("링크 목록 칸 형식이 올바르지 않습니다.");
    }
    onlyKeys(column, COLUMN_KEYS, "링크 목록 칸");
    text(column, "heading", MAX_HEADING, "링크 목록 칸 제목");
    JsonNode items = column.get("items");
    if (items == null || !items.isArray() || items.isEmpty() || items.size() > MAX_ITEMS) {
      throw new IllegalArgumentException("링크 목록 칸마다 항목은 1~" + MAX_ITEMS + "개여야 합니다.");
    }
    for (JsonNode item : items) {
      if (item == null || !item.isObject()) {
        throw new IllegalArgumentException("링크 목록 항목 형식이 올바르지 않습니다.");
      }
      onlyKeys(item, ITEM_KEYS, "링크 목록 항목");
      if (text(item, "label", MAX_LABEL, "링크 목록 항목 이름").isBlank()) {
        throw new IllegalArgumentException("링크 목록 항목 이름은 비워둘 수 없습니다.");
      }
      text(item, "meta", MAX_META, "링크 목록 항목 보조 글");
      if (!isAllowedUrl(text(item, "url", MAX_URL, "링크 목록 주소"))) {
        throw new IllegalArgumentException("링크 목록 주소는 https:// 또는 /로 시작해야 합니다.");
      }
    }
  }

  /** https 주소 또는 같은 사이트 경로(/..., //는 제외)만 허용한다. 렌더러도 같은 규칙으로 한 번 더 거른다. */
  static boolean isAllowedUrl(String url) {
    if (url == null) return false;
    String u = url.trim();
    boolean https = u.regionMatches(true, 0, "https://", 0, 8) && u.length() > 8;
    boolean path = u.startsWith("/") && !u.startsWith("//");
    if (!https && !path) return false;
    return u.chars().noneMatch(c -> c <= 0x20 || c == '"' || c == '\'' || c == '<' || c == '>' || c == '`' || c == '\\');
  }

  private static void onlyKeys(JsonNode node, Set<String> allowed, String label) {
    Iterator<String> names = node.fieldNames();
    while (names.hasNext()) {
      if (!allowed.contains(names.next())) {
        throw new IllegalArgumentException(label + "에 허용되지 않는 필드가 있습니다.");
      }
    }
  }

  private static String text(JsonNode node, String field, int max, String label) {
    JsonNode value = node.get(field);
    if (value == null || value.isNull()) return "";
    if (!value.isTextual()) {
      throw new IllegalArgumentException(label + "은(는) 문자열이어야 합니다.");
    }
    String s = value.asText().trim();
    if (s.length() > max) {
      throw new IllegalArgumentException(label + "은(는) " + max + "자 이하로 입력해야 합니다.");
    }
    return s;
  }
}
