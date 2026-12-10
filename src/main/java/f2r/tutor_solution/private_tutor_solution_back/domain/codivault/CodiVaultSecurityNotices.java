package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AccountMailService;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class CodiVaultSecurityNotices {
  static final String VAULT = "VAULT";
  private final CodiVaultEventRepository events;
  private final CodiVaultDailyNoticeRepository notices;
  private final CodiVaultDeviceRepository devices;
  private final CodiVaultItemRepository items;
  private final CodiVaultApprovalRepository approvals;
  private final AcademyRepository academies;
  private final AccountMailService mail;
  private final io.micrometer.core.instrument.MeterRegistry meters;

  void record(CodiVaultEvent event) {
    events.save(event);
    count(event);
  }

  void count(CodiVaultEvent event) {
    var at = event.getCreatedAt();
    notices.countEvent(event.getAcademyId(), event.noticeSite(), at.toLocalDate(),
        "DEVICE_DENIED".equals(event.getAction()) ? 1 : 0, at);
  }

  /** Authorization failure rolls back its caller. Record separately using only known ownership. */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void denied(String tokenHash, String itemId, String approvalId) {
    meters.counter("codi.vault.worker.denied").increment();
    var device = tokenHash == null ? Optional.<CodiVaultDevice>empty() : devices.findByTokenHash(tokenHash);
    if (device.isPresent()) {
      deniedAt(device.get().getAcademyId(), VAULT);
      return;
    }
    if (isId(itemId)) {
      var target = items.findNoticeTarget(itemId);
      if (target.isPresent()) {
        deniedAt(target.get().getAcademyId(),
            site(target.get().getSiteCode(), target.get().getSite()));
        return;
      }
    }
    if (isId(approvalId)) {
      approvals.findById(approvalId).ifPresent(approval ->
          deniedAt(approval.getAcademyId(), approval.getSite()));
    }
  }

  private void deniedAt(long academyId, String site) {
    record(new CodiVaultEvent(academyId, null, "DEVICE_DENIED", null, null, "WORKER", now())
        .forNotice(site));
  }

  @Scheduled(fixedDelay = 15000)
  @Transactional
  public void sendNext() {
    var now = now();
    notices.claim(now).ifPresent(notice -> {
      var email = academies.findById(notice.getAcademyId())
          .map(academy -> academy.getTutor().getEmail()).orElse(null);
      try {
        mail.sendNotice(email, "[F2R] 코디 금고 보안 알림",
            notice.getNoticeDay() + " 코디 금고 활동이 기록되었습니다.\n"
                + "대상: " + label(notice.getSite()) + "\n"
                + (notice.getBlockedCount() > 0 ? "등록되지 않은 기기의 요청을 차단했습니다.\n" : "")
                + "같은 날의 활동은 코디 설정의 금고 기록에서 확인해 주세요.");
        notice.sent(now);
      } catch (AccountMailService.DeliveryException | IllegalArgumentException failure) {
        notice.defer(now);
      }
    });
  }

  static String site(String code, String host) {
    if (code != null && !code.equals(CodiVaultSiteCode.ETC)) return code;
    if (host == null) return code == null ? VAULT : code;
    String known = CodiVaultSiteCode.fromHost(host);
    return known.equals(CodiVaultSiteCode.ETC) ? host : known;
  }

  private static String label(String site) {
    if (VAULT.equals(site)) return "코디 금고";
    return site.contains(".") ? site : CodiVaultSiteCode.label(site);
  }

  private static boolean isId(String id) {
    if (id == null || id.length() != 36) return false;
    try {
      return UUID.fromString(id).toString().equals(id);
    } catch (IllegalArgumentException invalid) {
      return false;
    }
  }

  private static LocalDateTime now() {
    return LocalDateTime.now(KstTime.ZONE);
  }
}
