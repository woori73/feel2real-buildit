package f2r.tutor_solution.private_tutor_solution_back.domain.studio;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.problemgenerator.service.WikiIdentitySigner;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * 수능영어 Wiki ⑥ 유형별 문제은행의 쓰기 경로(문항 넣기·변형·해설 넣기·key로 mp3 넣기)와 내신 Wiki 학교
 * 자료 등록(기출·기출 분석·학습자료)만 부르는 전달기.
 *
 * <p>제작소 작업 열쇠 경로({@link CsatBankAgentController})와 MCP 업로드 표 경로가 함께 쓴다. 부른 사람의 신원을
 * 서명해 넘기고, 쓰기 권한(원장 작업 공간)은 Wiki가 판단한다. 지우기는 제목이 같은 학습자료 하나만 되고, 다른 Wiki 경로는 열지 않는다.
 */
@Component
public class CsatBankWiki {
  static final String WIKI = "http://127.0.0.1:8000";
  private static final Duration TIMEOUT = Duration.ofSeconds(120);

  private final WikiIdentitySigner signer;
  private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  public CsatBankWiki(WikiIdentitySigner signer) {
    this.signer = signer;
  }

  /** 문항 JSON({"items":[...]})을 넣는다. */
  public ResponseEntity<byte[]> items(byte[] json, AuthenticatedPrincipal p) throws Exception {
    return send(build("POST", "/api/csat/bank/items", MediaType.APPLICATION_JSON_VALUE, json, p));
  }

  /** 변형 문항·정답해설 묶음({"items":[{bank_key, variant}]})을 넣는다. 원문 문항은 그대로 둔다. */
  public ResponseEntity<byte[]> variants(byte[] json, AuthenticatedPrincipal p) throws Exception {
    return send(build("POST", "/api/csat/bank/variants", MediaType.APPLICATION_JSON_VALUE, json, p));
  }

  /**
   * mp3 한 개를 문항 key에 넣는다. 본문은 mp3 원본(audio/mpeg 등) 또는 multipart(file) 둘 다 받는다. 원본이면 Wiki가
   * 받는 multipart로 감싸 보낸다.
   */
  public ResponseEntity<byte[]> audio(String bankKey, String contentType, byte[] body, AuthenticatedPrincipal p)
      throws Exception {
    if (bankKey == null || bankKey.isBlank())
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "bank_key가 필요합니다.");
    if (body == null || body.length == 0)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "mp3 내용이 비어 있습니다.");
    if (contentType == null || !contentType.startsWith("multipart/form-data")) {
      String boundary = "csatbank" + java.util.UUID.randomUUID().toString().replace("-", "");
      body = wrapMp3(boundary, body);
      contentType = "multipart/form-data; boundary=" + boundary;
    }
    String path = "/api/csat/bank/audio?bank_key=" + URLEncoder.encode(bankKey, StandardCharsets.UTF_8);
    return send(build("PUT", path, contentType, body, p));
  }

  /** 내신 Wiki에 등록할 학교 자료 한 건의 시험 Context. */
  public record ExamMaterial(
      String type, String school, String grade, int year, String semester, String exam, String subject,
      String title, String filename) {}

  static final java.util.Set<String> MATERIAL_TYPES = java.util.Set.of("PAST_EXAM", "EXAM_ANALYSIS", "SCHOOL_PRINT");

  /** 기출·기출 분석·학습자료 파일 한 개를 내신 Wiki에 새 자료로 등록한다. 고치기는 없다. */
  public ResponseEntity<byte[]> examMaterial(ExamMaterial m, byte[] file, AuthenticatedPrincipal p) throws Exception {
    if (!MATERIAL_TYPES.contains(m.type()))
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid_material_type");
    for (String v : new String[] {m.school(), m.grade(), m.semester(), m.exam(), m.subject(), m.filename()})
      if (v == null || v.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid_exam_context");
    String boundary = "exammaterial" + java.util.UUID.randomUUID().toString().replace("-", "");
    return send(build("POST", "/api/exam-materials", "multipart/form-data; boundary=" + boundary,
        wrapMaterial(boundary, m, file), p));
  }

  /** 학습자료(SCHOOL_PRINT) 하나를 지운다. 제목과 종류가 맞는지는 Wiki가 지우기 직전에 확인한다. */
  public ResponseEntity<byte[]> removeExamMaterial(long id, String title, AuthenticatedPrincipal p) throws Exception {
    if (title == null || title.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "title_required");
    return send(removeRequest(id, title, p));
  }

  HttpRequest removeRequest(long id, String title, AuthenticatedPrincipal p) {
    return build("DELETE", "/api/exam-materials/" + id + "?title=" + URLEncoder.encode(title, StandardCharsets.UTF_8),
        MediaType.APPLICATION_JSON_VALUE, new byte[0], p);
  }

  /** 시험 Context 필드와 원본 파일을 Wiki가 받는 multipart 본문으로 만든다. */
  static byte[] wrapMaterial(String boundary, ExamMaterial m, byte[] file) {
    var fields = new java.util.LinkedHashMap<String, String>();
    fields.put("core_type", "school_print");
    fields.put("material_type", m.type());
    fields.put("school", m.school());
    fields.put("grade", m.grade());
    fields.put("year", String.valueOf(m.year()));
    fields.put("semester", m.semester());
    fields.put("exam", m.exam());
    fields.put("subject", m.subject());
    fields.put("title", m.title() == null ? "" : m.title());
    var out = new java.io.ByteArrayOutputStream();
    fields.forEach((name, value) -> out.writeBytes(
        ("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n")
            .getBytes(StandardCharsets.UTF_8)));
    out.writeBytes(
        ("--" + boundary + "\r\nContent-Disposition: form-data; name=\"original\"; filename=\""
                + m.filename().replaceAll("[\"\\\\\\p{Cntrl}]", "_") + "\"\r\nContent-Type: application/octet-stream\r\n\r\n")
            .getBytes(StandardCharsets.UTF_8));
    out.writeBytes(file);
    out.writeBytes(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
    return out.toByteArray();
  }

  /** mp3 원본을 file 필드 하나짜리 multipart 본문으로 감싼다. */
  static byte[] wrapMp3(String boundary, byte[] mp3) {
    byte[] head =
        ("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"audio.mp3\"\r\n"
                + "Content-Type: audio/mpeg\r\n\r\n")
            .getBytes(StandardCharsets.UTF_8);
    byte[] tail = ("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8);
    byte[] out = new byte[head.length + mp3.length + tail.length];
    System.arraycopy(head, 0, out, 0, head.length);
    System.arraycopy(mp3, 0, out, head.length, mp3.length);
    System.arraycopy(tail, 0, out, head.length + mp3.length, tail.length);
    return out;
  }

  /**
   * 주소의 bank_key를 본문을 건드리지 않고 읽는다. multipart 요청에서 getParameter를 부르면 본문 전체가 먼저 읽혀
   * 비어 버리므로 쿼리 문자열을 직접 푼다.
   */
  public static String bankKey(String queryString) {
    if (queryString == null) return null;
    for (String pair : queryString.split("&")) {
      int eq = pair.indexOf('=');
      if (eq > 0 && pair.substring(0, eq).equals("bank_key"))
        return java.net.URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
    }
    return null;
  }

  /** Wiki로 보낼 요청: 정해진 경로 + 부른 사람 신원 서명. */
  HttpRequest build(String method, String path, String contentType, byte[] body, AuthenticatedPrincipal p) {
    var builder =
        HttpRequest.newBuilder(URI.create(WIKI + path))
            .timeout(TIMEOUT)
            .header(HttpHeaders.CONTENT_TYPE, contentType)
            .method(method, HttpRequest.BodyPublishers.ofByteArray(body));
    signer.sign(builder, p);
    return builder.build();
  }

  ResponseEntity<byte[]> send(HttpRequest request) throws Exception {
    HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
    var out = ResponseEntity.status(response.statusCode());
    response.headers().firstValue("content-type").ifPresent(v -> out.header(HttpHeaders.CONTENT_TYPE, v));
    return out.body(response.body());
  }
}
