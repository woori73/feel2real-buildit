package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpPersonalInfoMask;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 뮤즈·제미나이 등이 지피지기로 일한 기록을 F2R에 모은다(원장 지시 2026-12-23).
 *
 * <p>찾은 질문은 서버가 저절로 남기고, 해결됐는지는 비서가 사용자에게 듣고 남긴다. 회원은 지금 안내문으로 「코디 고치기」에 동의한
 * 경우만 모은다. 지피지기 자료에는 넣지 않는다 — 원장이 보고 따로 등록한다.
 */
@Service
public class JipijigiRecords {
  public static final List<String> OUTCOMES = List.of("해결됨", "아직");
  /** 동의 안내문의 보관 기간(3년). */
  static final Duration KEEP = Duration.ofDays(3 * 365);

  private final JipijigiRecordRepository records;
  private final CodiMemberConsentRepository consents;

  JipijigiRecords(JipijigiRecordRepository records, CodiMemberConsentRepository consents) {
    this.records = records;
    this.consents = consents;
  }

  /** 이 사람의 기록을 모아도 되는가: 원장 자신의 연결, 또는 지금 안내문으로 동의한 회원. */
  public boolean collects(AuthenticatedPrincipal p) {
    if ("ADMIN".equals(p.role())) return true;
    return consents.findFirstByUserIdOrderByIdDesc(p.userId())
        .filter(c -> c.improveOk && c.noticeVersion == CodiMemberConsent.NOTICE_VERSION).isPresent();
  }

  @Transactional
  public void searched(AuthenticatedPrincipal p, String assistant, String question, List<Long> found) {
    save(p, assistant, "SEARCH", question, found, null, null);
  }

  @Transactional
  public void result(AuthenticatedPrincipal p, String assistant, String question, List<Long> used, String outcome, String note) {
    if (!OUTCOMES.contains(outcome)) throw new IllegalArgumentException("outcome은 해결됨·아직 중 하나입니다.");
    if (question == null || question.isBlank()) throw new IllegalArgumentException("question을 적어 주세요.");
    save(p, assistant, "RESULT", question, used, outcome, note == null || note.isBlank() ? null : masked(note, 1200));
  }

  private void save(AuthenticatedPrincipal p, String assistant, String kind, String question, List<Long> ids, String outcome, String note) {
    var now = Instant.now();
    records.deleteByCreatedAtBefore(now.minus(KEEP));
    records.save(new JipijigiRecord(p.userId(), assistant == null || assistant.isBlank() ? "비서" : cut(assistant.strip(), 80), kind,
        masked(question, 400), ids.stream().distinct().limit(10).map(String::valueOf).collect(Collectors.joining(",")), outcome, note, now));
  }

  /** 동의를 거둔 회원의 기록을 지운다. */
  @Transactional
  public void forget(long userId) {
    records.deleteByUserId(userId);
  }

  /** 원장이 보는 최근 기록. 누구의 것인지는 주지 않는다. */
  @Transactional(readOnly = true)
  public Map<String, Object> recent(int days) {
    var rows = records.findTop200ByCreatedAtAfterOrderByIdDesc(Instant.now().minus(Duration.ofDays(Math.clamp(days, 1, 90))));
    var out = new LinkedHashMap<String, Object>();
    out.put("searches", rows.stream().filter(r -> "SEARCH".equals(r.kind)).count());
    out.put("notFound", rows.stream().filter(r -> "SEARCH".equals(r.kind) && r.knowledgeIds.isEmpty()).count());
    for (String outcome : OUTCOMES) out.put(outcome, rows.stream().filter(r -> outcome.equals(r.outcome)).count());
    out.put("items", rows.stream().map(JipijigiRecords::view).toList());
    return out;
  }

  private static Map<String, Object> view(JipijigiRecord r) {
    var row = new LinkedHashMap<String, Object>();
    row.put("at", r.createdAt.atZone(KstTime.ZONE).toOffsetDateTime().withNano(0).toString());
    row.put("assistant", r.assistant);
    row.put("kind", "SEARCH".equals(r.kind) ? "찾은 질문" : "결과");
    row.put("question", r.question);
    row.put("knowledgeIds", r.knowledgeIds);
    if (r.outcome != null) row.put("outcome", r.outcome);
    if (r.note != null) row.put("note", r.note);
    return row;
  }

  private static String masked(String text, int max) {
    return cut(McpPersonalInfoMask.maskCase(text.strip()), max);
  }

  private static String cut(String text, int max) {
    return text.length() > max ? text.substring(0, max) : text;
  }
}
