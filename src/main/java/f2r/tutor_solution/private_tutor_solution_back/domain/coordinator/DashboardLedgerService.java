package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.StudentGrade;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTuitionPayment;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyTuitionPaymentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.parentnotice.ParentNoticeService;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

/** Owner-scoped bindings for the existing coordinator tuition and ledger actions. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DashboardLedgerService {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final String SOURCE = "DASHBOARD";
  private final ParentNoticeService owners;
  private final EasyTutorAccessService access;
  private final CoordStudentIdentity identities;
  private final CoordTuitionActions tuition;
  private final EasyTuitionPaymentRepository payments;
  private final EasyStudentRepository students;
  private final CoordJobRepository jobs;
  private final CoordinatorService coordinator;

  @org.springframework.beans.factory.annotation.Autowired(required = false)
  private f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyFixedExpenseService fixedExpenses;

  @Value("${buildit.unified-assistant.write-enabled:false}")
  private boolean writeEnabled;

  public enum Action { BILL, PAY }

  public record Preview(String summary, Plan plan, boolean alreadyRecorded) {}
  public record Receipt(boolean alreadyRecorded) {}

  public static final class Plan {
    private final Long academy;
    private final Long business;
    private final long student;
    private final String studentRef;
    private final YearMonth month;
    private final Action action;
    private final String requestKey;
    private final Long paymentId;
    private final long billed;
    private final long paid;
    private final CoordActions.Draft draft;

    private Plan(Long academy, Long business, long student, String studentRef, YearMonth month, Action action,
        String requestKey, EasyTuitionPayment payment, CoordActions.Draft draft) {
      this.academy = academy;
      this.business = business;
      this.student = student;
      this.studentRef = studentRef;
      this.month = month;
      this.action = action;
      this.requestKey = requestKey;
      this.paymentId = payment == null ? null : payment.getPaymentId();
      this.billed = payment == null ? 0 : payment.getBilledAmount();
      this.paid = payment == null ? 0 : payment.getPaidAmount();
      this.draft = draft;
    }
  }

  public List<EasyBusinessResponse> businesses(AuthenticatedPrincipal p, Long academy) {
    requireOwner(p, academy);
    return access.allowedBusinesses(p);
  }

  public String summary(AuthenticatedPrincipal p, Long academy, Long business, String month,
      boolean includeTuition, boolean includeProfit) {
    requireOwner(p, academy);
    String name = access.requireAllowedBusiness(p, business).getName();
    LocalDate today = LocalDate.now(KstTime.ZONE);
    YearMonth target = month(month, today);
    StringBuilder summary = new StringBuilder(name).append(" · ").append(target);
    if (includeTuition) {
      var status = tuition.status(business, target.toString(), null);
      long billed = (long) status.get("totalBilled");
      long paid = (long) status.get("totalPaid");
      String rate = billed == 0 ? "—" : Math.round(100.0 * paid / billed) + "%";
      summary.append("\n수강료 수납 ").append(rate)
          .append(" · 미완납 ").append(status.get("notFullyPaidCount")).append("건")
          .append("\n청구 ").append(CoordTuitionActions.won(billed))
          .append(" · 납부 ").append(CoordTuitionActions.won(paid))
          .append(" · 잔액 ").append(CoordTuitionActions.won((long) status.get("totalBalance")));
    }
    if (includeProfit) {
      LocalDate from = target.atDay(1);
      LocalDate to = target.equals(YearMonth.from(today)) ? today : target.atEndOfMonth();
      var profit = tuition.ledgerSummary(business, from.toString(), to.toString());
      summary.append("\n장부 손익 (").append(from).append("~").append(to).append(")")
          .append("\n수입 ").append(CoordTuitionActions.won((long) profit.get("revenue")))
          .append(" · 비용 ").append(CoordTuitionActions.won((long) profit.get("expense")))
          .append(" · 순손익 ").append(CoordTuitionActions.won((long) profit.get("netIncome")));
      if (fixedExpenses != null) {
        // 예정은 손익에 넣지 않고 따로 보여 준다(원장 결정 2026-12-10).
        var upcoming = fixedExpenses.upcoming(business, target, today);
        upcoming.items().forEach(item -> summary.append("\n").append(item.label()));
        if (upcoming.total() > 0) {
          summary.append("\n예정 포함 예상 손익 ")
              .append(CoordTuitionActions.won((long) profit.get("netIncome") - upcoming.total()));
        }
      }
    }
    return summary.toString();
  }

  public Preview preview(AuthenticatedPrincipal p, Long academy, Long business, long student, String studentRef,
      Action action, String month, Long amount, String paidOn) {
    requireOwner(p, academy);
    requireWrites();
    String businessName = access.requireAllowedBusiness(p, business).getName();
    var target = identities.requireCurrentSelection(business, student, studentRef, p.requiresLinkedStudent());
    LocalDate today = LocalDate.now(KstTime.ZONE);
    YearMonth targetMonth = month(month, today);
    var payment = payments.findByStudent_StudentIdAndBusiness_BusinessIdAndTargetMonth(
        student, business, targetMonth.toString()).orElse(null);
    if (action == Action.BILL && payment != null) return new Preview("해당 월 수강료 청구가 이미 있습니다.", null, true);
    if (action == Action.BILL && amount == null) return new Preview("청구 금액을 원 단위로 알려 주세요.", null, false);
    if (action == Action.PAY && payment == null) return new Preview("해당 월 수강료 청구를 찾지 못했습니다. 먼저 청구를 등록해 주세요.", null, false);

    LocalDate date = action == Action.PAY ? paymentDate(paidOn, today) : null;
    long balance = payment == null ? 0 : payment.getBilledAmount() - payment.getPaidAmount();
    long won = amount == null ? balance : amount;
    String key = requestKey(business, student, action, targetMonth, won, date);
    String kind = action == Action.BILL ? CoordTuitionActions.TUITION_BILL : CoordTuitionActions.TUITION_PAY;
    if ((action == Action.PAY && balance <= 0) || alreadyRecorded(business, key, kind)) {
      return new Preview("해당 납부 기록이 이미 있습니다.", null, true);
    }
    if (won <= 0 || won > CoordTuitionActions.MAX_AMOUNT) {
      return new Preview("금액을 1원 이상 1억 원 이하로 알려 주세요.", null, false);
    }
    if (action == Action.PAY && won > balance) return new Preview("납부 금액이 남은 청구액을 초과합니다. 금액을 확인해 주세요.", null, false);

    var input = JSON.createObjectNode().put("studentId", student).put("studentRef", studentRef)
        .put("month", targetMonth.toString());
    if (action == Action.BILL) input.put("billedAmount", won);
    else input.put("paymentId", payment.getPaymentId()).put("amount", won).put("paidOn", date.toString());
    var candidate = tuition.prepare("TUITION", business, action.name(), input);
    // Coordinator stores the title in its job. The app must never put an unmasked identity there.
    var draft = new CoordActions.Draft(candidate.kind(), candidate.plan(), candidate.aiTitle(), candidate.aiTitle());
    String summary = businessName + "\n" + draft.aiTitle();
    String grade = StudentGrade.label(null, target.grade());
    if (grade != null) summary += "\n" + grade;
    if (!target.classes().isEmpty()) summary += " · " + String.join(", ", target.classes());
    if (date != null) summary += "\n납부일 " + date;
    return new Preview(summary, new Plan(academy, business, student, studentRef, targetMonth, action, key, payment, draft), false);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Receipt confirm(AuthenticatedPrincipal p, Plan plan) {
    requireOwner(p, plan.academy);
    requireWrites();
    access.requireAllowedBusiness(p, plan.business);
    // Serialize app approvals for the same student, including approvals from different accounts.
    students.findLockedByStudentId(plan.student).orElseThrow(() -> conflict("학생을 다시 확인해 주세요."));
    identities.requireCurrentSelection(plan.business, plan.student, plan.studentRef, p.requiresLinkedStudent());
    if (alreadyRecorded(plan.business, plan.requestKey, plan.draft.kind())) return new Receipt(true);
    if (plan.action == Action.BILL) {
      if (payments.existsByStudent_StudentIdAndBusiness_BusinessIdAndTargetMonth(
          plan.student, plan.business, plan.month.toString())) return new Receipt(true);
    } else {
      var payment = payments.findLockedByPaymentId(plan.paymentId)
          .orElseThrow(() -> conflict("승인할 청구를 다시 확인해 주세요."));
      if (!plan.business.equals(payment.getBusiness().getBusinessId())
          || !Objects.equals(plan.student, payment.getStudent().getStudentId())
          || !plan.month.toString().equals(payment.getTargetMonth())
          || plan.billed != payment.getBilledAmount() || plan.paid != payment.getPaidAmount()) {
        throw conflict("청구 또는 납부액이 달라졌습니다. 새 초안을 확인해 주세요.");
      }
    }
    var saved = coordinator.saveDraft(p, SOURCE, null, plan.requestKey, plan.business, plan.draft, "");
    var job = jobs.findLockedByJobIdAndUserIdAndKindAndSource(
        (String) saved.get("jobId"), p.userId(), plan.draft.kind(), SOURCE).orElseThrow();
    coordinator.confirmDashboardTuition(p, job, (String) saved.get("planHash"));
    if (!CoordJob.COMPLETED.equals(job.getStatus())) throw conflict("수강료 기록을 확인하지 못했습니다.");
    return new Receipt(false);
  }

  private boolean alreadyRecorded(Long business, String requestKey, String kind) {
    return jobs.existsByBusinessIdAndRequestIdAndKindAndSourceAndStatus(business, requestKey, kind, SOURCE, CoordJob.COMPLETED);
  }

  private static String requestKey(Long business, long student, Action action, YearMonth month, long won, LocalDate date) {
    return CoordinatorService.sha256("codi-tuition:" + business + ":" + student + ":" + action + ":" + month + ":" + won + ":" + date);
  }

  private void requireOwner(AuthenticatedPrincipal p, Long academy) {
    if (!Objects.equals(owners.ownerAcademyId(p), academy)) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "현재 학원의 장부를 확인해 주세요.");
    }
  }

  private void requireWrites() {
    if (!writeEnabled) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "학원 업무 쓰기가 비활성 상태입니다.");
  }

  private static YearMonth month(String value, LocalDate today) {
    try {
      if (value == null) return YearMonth.from(today);
      if (value.matches("0[1-9]|1[0-2]")) return YearMonth.of(today.getYear(), Month.of(Integer.parseInt(value)));
      return YearMonth.parse(value);
    } catch (DateTimeParseException invalid) {
      throw new IllegalArgumentException("대상 월을 YYYY-MM으로 확인해 주세요.");
    }
  }

  private static LocalDate paymentDate(String value, LocalDate today) {
    try {
      return value == null ? today : LocalDate.parse(value);
    } catch (DateTimeParseException invalid) {
      throw new IllegalArgumentException("납부일을 YYYY-MM-DD로 확인해 주세요.");
    }
  }

  private static ResponseStatusException conflict(String message) {
    return new ResponseStatusException(HttpStatus.CONFLICT, message);
  }
}
