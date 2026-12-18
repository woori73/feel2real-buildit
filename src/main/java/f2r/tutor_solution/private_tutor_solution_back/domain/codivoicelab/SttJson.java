package f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.Locale;

/** 받아쓰기 엔진들이 함께 쓰는 작은 도우미. */
final class SttJson {
  private SttJson() {}

  /** 응답 본문을 JSON으로. 비었거나 깨졌으면 빈 객체. */
  static JsonNode parse(ObjectMapper json, String body) {
    try {
      return body == null || body.isBlank() ? json.createObjectNode() : json.readTree(body);
    } catch (IOException e) {
      return json.createObjectNode();
    }
  }

  /** 실패 분류: 「http_상태」 + 공급자 고정 코드(영문 낱말일 때만). 본문 문장은 담지 않는다. */
  static String failure(int status, String code) {
    String c = code == null ? "" : code.strip();
    return "http_" + status + (c.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,59}") ? ":" + c : "");
  }

  /** Content-Type의 앞부분(소문자). */
  static String mediaType(String contentType) {
    return contentType == null ? "" : contentType.split(";", 2)[0].strip().toLowerCase(Locale.ROOT);
  }
}
