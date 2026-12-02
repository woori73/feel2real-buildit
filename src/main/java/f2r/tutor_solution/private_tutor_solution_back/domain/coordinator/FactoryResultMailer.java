package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AccountMailService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 문제제작 완료 메일(원장 지시 2026-12-01: 폰에서 맡긴 문제제작 결과를 원하는 이메일로 받기).
 *
 * <p>받는 곳은 요청 때 적은 deliverTo, 없으면 요청한 계정의 이메일. 본문에는 제목·요약·다운로드 링크만 넣는다(학생 정보 없음).
 * 메일이 안 나가도 작업 완료는 그대로 두고 결과에 이유만 남긴다. 받는 주소는 가려서 남긴다.
 */
@Component
public class FactoryResultMailer {
  private final AccountMailService mail;
  private final UserRepository users;

  public FactoryResultMailer(AccountMailService mail, UserRepository users) {
    this.mail = mail;
    this.users = users;
  }

  public Map<String, Object> deliver(Long userId, String deliverTo, String title, String summary,
      List<Map<String, String>> downloads) {
    return deliver(userId, deliverTo, title, summary, downloads, "문제제작");
  }

  /** kindLabel: 메일 제목·본문에 쓸 종류(문제제작·인강 등). 2026-12-02 인강 완료 메일을 위해 추가. */
  public Map<String, Object> deliver(Long userId, String deliverTo, String title, String summary,
      List<Map<String, String>> downloads, String kindLabel) {
    Map<String, Object> out = new LinkedHashMap<>();
    String to = deliverTo == null || deliverTo.isBlank()
        ? users.findById(userId).map(u -> u.getEmail()).orElse(null) : deliverTo;
    if (to == null || to.isBlank()) {
      out.put("emailed", false);
      out.put("reason", "받을 이메일이 없습니다(계정 이메일 미등록).");
      return out;
    }
    StringBuilder text = new StringBuilder("요청하신 " + kindLabel + "이 끝났습니다.\n\n").append(title).append("\n\n")
        .append(summary).append("\n");
    if (!downloads.isEmpty()) {
      text.append("\n내려받기:\n");
      for (var d : downloads) text.append("- ").append(d.get("label")).append(": ").append(d.get("url")).append("\n");
    }
    // 제작 현황판 링크는 문제제작 메일에만(인강 등 다른 종류 메일에는 넣지 않는다 — 차원연산4 검수 2026-12-02).
    if (!"인강".equals(kindLabel)) {
      text.append("\n제작 현황판: https://feel2real.co.kr/dashboard/factory\n");
    }
    try {
      mail.sendNotice(to, "[F2R] " + kindLabel + " 완료 — " + title, text.toString());
      out.put("emailed", true);
      out.put("to", masked(to));
    } catch (RuntimeException e) {
      out.put("emailed", false);
      out.put("reason", e instanceof AccountMailService.DeliveryException || e instanceof IllegalArgumentException
          ? e.getMessage() : "이메일을 보내지 못했습니다.");
    }
    return out;
  }

  /** ab***@naver.com — 결과·로그에 받는 주소를 그대로 남기지 않는다. */
  static String masked(String email) {
    int at = email.indexOf('@');
    if (at <= 0) return "***";
    return email.substring(0, Math.min(2, at)) + "***" + email.substring(at);
  }
}
