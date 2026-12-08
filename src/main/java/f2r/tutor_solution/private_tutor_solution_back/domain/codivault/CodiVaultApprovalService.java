package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiVaultService.Owner;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 「홈택스에 공동인증서로 들어갈까요?」 승인 한 번. 학원 PC가 요청하면 코디 앱에 [승인]/[거절] 카드가 뜬다.
 * 같은 날(KST) 같은 site는 다시 묻지 않고 자동 승인으로 남긴다. 15분 무응답이면 EXPIRED — 작업은 「승인을 기다려요」로 멈춘다.
 * 간편인증·문자·OTP와 제출·결제 마지막 버튼은 여전히 원장님이 한다.
 */
@Service
public class CodiVaultApprovalService {
  private final CodiVaultService vault;
  private final CodiVaultItemRepository items;
  private final CodiVaultApprovalRepository approvals;
  private final CodiVaultEventRepository events;
  private final Clock clock;

  @Autowired
  public CodiVaultApprovalService(CodiVaultService vault, CodiVaultItemRepository items,
      CodiVaultApprovalRepository approvals, CodiVaultEventRepository events) {
    this(vault, items, approvals, events, Clock.system(KstTime.ZONE));
  }

  CodiVaultApprovalService(CodiVaultService vault, CodiVaultItemRepository items, CodiVaultApprovalRepository approvals,
      CodiVaultEventRepository events, Clock clock) {
    this.vault = vault;
    this.items = items;
    this.approvals = approvals;
    this.events = events;
    this.clock = clock;
  }

  /** needsBiometric: 오늘 첫 승인이면 앱에서 지문·얼굴 확인 뒤 보낸다(웹은 버튼만). */
  public record ApprovalView(String id, String site, String siteLabel, String purpose, String purposeLabel,
      String question, String status, boolean autoApproved, boolean needsBiometric, LocalDateTime createdAt,
      LocalDateTime expiresAt, LocalDateTime decidedAt, String message) {}

  // ───────────── 학원 PC(워커) ─────────────

  /**
   * 승인 요청. itemId를 주면 그 항목의 site로 묻고, 없으면 site 코드로 묻는다(로그인 유지 등).
   * 오늘 같은 site를 원장이 승인했으면 바로 APPROVED(자동 승인)를 돌려준다.
   */
  @Transactional
  public ApprovalView workerRequest(String deviceToken, String itemId, String rawSite, String purpose, String jobId) {
    return request(vault.device(deviceToken), itemId, rawSite, purpose, jobId);
  }

  private ApprovalView request(CodiVaultDevice d, String itemId, String rawSite, String purpose, String jobId) {
    String job = CodiVaultRules.jobId(jobId);
    CodiVaultItem item = null;
    String site;
    if (itemId != null && !itemId.isBlank()) {
      item = items.findByIdAndAcademyId(itemId, d.getAcademyId())
          .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "금고 항목을 찾을 수 없습니다."));
      site = CodiVaultSiteCode.of(item);
      if (rawSite != null && !rawSite.isBlank() && !CodiVaultSiteCode.parse(rawSite).equals(site)) {
        throw new IllegalArgumentException("이 항목은 " + CodiVaultSiteCode.label(site) + "용입니다.");
      }
      if (!CodiVaultService.needsApproval(item)) throw new IllegalArgumentException("이 항목은 승인 없이 쓸 수 있어요.");
    } else {
      site = CodiVaultSiteCode.parse(rawSite);
      if (!CodiVaultSiteCode.needsApproval(site)) throw new IllegalArgumentException("site(예: HOMETAX)를 적어 주세요.");
    }
    String why = CodiVaultSiteCode.purpose(site, purpose);
    LocalDateTime now = now();
    CodiVaultApproval a = new CodiVaultApproval(d.getAcademyId(), item == null ? null : item.getId(), site, why, job,
        question(site, item), "DEVICE:" + d.getName(), now);
    boolean auto = approvals.existsByAcademyIdAndSiteAndStatusAndAutoApprovedFalseAndDecidedAtGreaterThanEqual(
        d.getAcademyId(), site, CodiVaultApproval.APPROVED, startOfToday(now));
    if (auto) a.autoApprove(now);
    approvals.save(a);
    d.used(now);
    log(a, auto ? "APPROVE_AUTO" : "APPROVE_ASK", a.getRequestedBy(), now);
    return view(a, false);
  }

  /** Caller holds the leased cloud job lock, so repeated requests share a single approval. */
  ApprovalView cloudRequest(CodiVaultDevice d, String site, String purpose, String jobId) {
    var current = approvals
        .findFirstByAcademyIdAndJobIdAndSiteAndPurposeAndItemIdIsNullOrderByCreatedAtDesc(
            d.getAcademyId(), jobId, site, purpose);
    if (current.isPresent()) {
      var approval = current.get();
      LocalDateTime now = now();
      expire(approval, now);
      if (!CodiVaultApproval.APPROVED.equals(approval.getStatus()) || approval.allowsSite(site, purpose, now)) {
        return view(approval, false);
      }
    }
    return request(d, null, site, purpose, jobId);
  }

  ApprovalView cloudStatus(CodiVaultDevice d, String id, String site, String purpose, String job) {
    var approval = cloudApproval(d, id, site, purpose, job);
    expire(approval, now());
    return view(approval, false);
  }

  void requireCloudApproval(CodiVaultDevice d, String id, String site, String purpose, String job) {
    if (!cloudApproval(d, id, site, purpose, job).allowsSite(site, purpose, now())) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "원장님 승인이 필요해요.");
    }
  }

  private CodiVaultApproval cloudApproval(CodiVaultDevice d, String id, String site, String purpose, String job) {
    var approval = find(d.getAcademyId(), id);
    if (approval.getItemId() != null || !job.equals(approval.getJobId())
        || !site.equals(approval.getSite()) || !purpose.equals(approval.getPurpose())) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "작업의 승인을 찾을 수 없습니다.");
    }
    return approval;
  }

  /** 워커가 몇 초마다 묻는다. 15분이 지나면 이 자리에서 EXPIRED로 바꾼다. */
  @Transactional
  public ApprovalView workerStatus(String deviceToken, String approvalId) {
    CodiVaultDevice d = vault.device(deviceToken);
    CodiVaultApproval a = find(d.getAcademyId(), approvalId);
    expire(a, now());
    return view(a, false);
  }

  // ───────────── 원장 화면 ─────────────

  /** 코디 앱 카드에 띄울 대기 중 승인. */
  @Transactional
  public List<ApprovalView> pending(Owner o) {
    LocalDateTime now = now();
    boolean first = firstToday(o.academyId(), now);
    return approvals.findByAcademyIdAndStatusOrderByCreatedAtAsc(o.academyId(), CodiVaultApproval.PENDING).stream()
        .filter(a -> !expire(a, now)).map(a -> view(a, first)).toList();
  }

  /** [승인]/[거절]. 15분이 지났거나 이미 답한 요청은 409. */
  @Transactional
  public ApprovalView decide(Owner o, String approvalId, String decision) {
    String v = decision == null ? "" : decision.strip().toUpperCase(Locale.ROOT);
    if (!v.equals("APPROVE") && !v.equals("DENY")) throw new IllegalArgumentException("decision은 APPROVE 또는 DENY입니다.");
    CodiVaultApproval a = find(o.academyId(), approvalId);
    LocalDateTime now = now();
    if (expire(a, now)) throw new ResponseStatusException(HttpStatus.CONFLICT, "15분이 지나 요청이 끝났어요. 작업을 다시 시작해 주세요.");
    if (!CodiVaultApproval.PENDING.equals(a.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 답한 요청이에요.");
    boolean approve = v.equals("APPROVE");
    a.decide(approve ? CodiVaultApproval.APPROVED : CodiVaultApproval.DENIED, o.actor(), now);
    log(a, approve ? "APPROVE" : "DENY", o.actor(), now);
    return view(a, false);
  }

  /** 승인 기록(언제·어느 사이트·무슨 목적·자동 여부). 최근 30건. */
  @Transactional(readOnly = true)
  public List<ApprovalView> history(Owner o) {
    return approvals.findTop30ByAcademyIdOrderByCreatedAtDesc(o.academyId()).stream().map(a -> view(a, false)).toList();
  }

  /** 15분 무응답 정리(매분). 화면을 안 열어도 기록이 EXPIRED로 남는다. */
  @Scheduled(fixedDelayString = "${codi.vault.approval-expire-ms:60000}", initialDelayString = "${codi.vault.approval-expire-ms:60000}")
  @Transactional
  public int expireStale() {
    LocalDateTime now = now();
    List<CodiVaultApproval> late = approvals.findByStatusAndExpiresAtLessThanEqual(CodiVaultApproval.PENDING, now);
    late.forEach(a -> expire(a, now));
    return late.size();
  }

  // ───────────── 내부 ─────────────

  private CodiVaultApproval find(long academyId, String id) {
    return approvals.findByIdAndAcademyId(id == null ? "" : id, academyId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "승인 요청을 찾을 수 없습니다."));
  }

  private boolean expire(CodiVaultApproval a, LocalDateTime now) {
    if (!a.expireIfLate(now)) return false;
    log(a, "APPROVE_EXPIRE", "SYSTEM", now);
    return true;
  }

  private boolean firstToday(long academyId, LocalDateTime now) {
    return !approvals.existsByAcademyIdAndStatusAndAutoApprovedFalseAndDecidedAtGreaterThanEqual(academyId,
        CodiVaultApproval.APPROVED, startOfToday(now));
  }

  private void log(CodiVaultApproval a, String action, String actor, LocalDateTime now) {
    CodiVaultKind kind = a.getItemId() == null ? null
        : items.findByIdAndAcademyId(a.getItemId(), a.getAcademyId()).map(CodiVaultItem::getKind).orElse(null);
    events.save(new CodiVaultEvent(a.getAcademyId(), kind, CodiVaultSiteCode.label(a.getSite()), action, a.getPurpose(),
        a.getJobId(), actor, now));
  }

  static String question(String site, CodiVaultItem item) {
    String how = item == null ? "" : switch (item.getKind()) {
      case CERTIFICATE -> "공동인증서로 ";
      case PASSWORD -> "저장된 비밀번호로 ";
      case CARD -> "저장된 카드로 ";
      default -> "";
    };
    return CodiVaultSiteCode.label(site) + "에 " + how + "들어갈까요?";
  }

  private static ApprovalView view(CodiVaultApproval a, boolean firstToday) {
    String message = switch (a.getStatus()) {
      case CodiVaultApproval.PENDING -> "원장님 승인을 기다려요.";
      case CodiVaultApproval.APPROVED -> a.isAutoApproved() ? "자동 승인(오늘 승인됨)" : "원장님이 승인했어요.";
      case CodiVaultApproval.DENIED -> "원장님이 거절했어요. 작업을 멈춰 주세요.";
      default -> "승인을 기다려요 — 15분 동안 답이 없어 작업을 멈췄어요. 다시 요청하면 이어서 해요.";
    };
    return new ApprovalView(a.getId(), a.getSite(), CodiVaultSiteCode.label(a.getSite()), a.getPurpose(),
        CodiVaultSiteCode.purposeLabel(a.getPurpose()), a.getQuestion(), a.getStatus(), a.isAutoApproved(),
        firstToday && CodiVaultApproval.PENDING.equals(a.getStatus()), a.getCreatedAt(), a.getExpiresAt(),
        a.getDecidedAt(), message);
  }

  private static LocalDateTime startOfToday(LocalDateTime now) {
    return now.toLocalDate().atStartOfDay();
  }

  private LocalDateTime now() {
    return LocalDateTime.now(clock);
  }
}
