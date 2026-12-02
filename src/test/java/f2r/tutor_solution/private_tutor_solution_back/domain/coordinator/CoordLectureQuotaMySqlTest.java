package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.AcademyStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyBusinessRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@TestPropertySource(properties = {
    "app.jwt.secret=12345678901234567890123456789012",
    "app.jwt.expiration-seconds=86400",
    "app.jwt.cookie-name=ACCESS_TOKEN",
    "app.jwt.secure-cookie=false"
})
class CoordLectureQuotaMySqlTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Autowired CoordLectureService lectures;
  @Autowired UserRepository users;
  @Autowired AcademyRepository academies;
  @Autowired EasyBusinessRepository businesses;
  @Autowired EasyTutorAccessService access;
  @Autowired JdbcTemplate jdbc;
  @Autowired PlatformTransactionManager transactions;

  private AuthenticatedPrincipal tutor;
  private Long academyId;
  private Long businessId;

  @BeforeEach
  void createAcademy() {
    String slug = "lecture-quota-" + UUID.randomUUID().toString().substring(0, 12);
    var user = users.saveAndFlush(User.builder().loginId(slug).password("encoded").name("인강 테스트").role(Role.TUTOR).build());
    tutor = new AuthenticatedPrincipal(user.getUserId(), slug, "TUTOR");
    academyId = academies.saveAndFlush(Academy.builder().tutor(user).slug(slug).name("인강 테스트")
        .logoStorageKey("test-logo").intro("test").status(AcademyStatus.PUBLISHED).visible(true).build()).getAcademyId();
    businessId = businesses.saveAndFlush(EasyBusiness.builder().code(slug).name("인강 테스트").active(true)
        .sortOrder(1).build()).getBusinessId();
    access.link(academyId, businessId);
  }

  @AfterEach
  void deleteAcademy() {
    SecurityContextHolder.clearContext();
    if (tutor != null) {
      jdbc.update("DELETE e FROM coord_job_events e JOIN coord_jobs j ON j.job_id=e.job_id WHERE j.user_id=?", tutor.userId());
      jdbc.update("DELETE FROM coord_jobs WHERE user_id=?", tutor.userId());
    }
    if (academyId != null) {
      jdbc.update("DELETE FROM codi_usage_counter WHERE academy_id=?", academyId);
      if (businessId != null) access.unlink(academyId, businessId);
      academies.deleteById(academyId);
    }
    if (businessId != null) businesses.deleteById(businessId);
    if (tutor != null) users.deleteById(tutor.userId());
  }

  @Test
  void givenTwoLecturesAndNoCounterRow_whenApprovedConcurrently_thenOnlyOneFitsTheMonthlyLimit() throws Exception {
    // given
    jdbc.update("UPDATE academies SET lecture_minute_limit=1 WHERE academy_id=?", academyId);
    Draft first = draft(40);
    Draft second = draft(40);

    // when
    List<String> outcomes = approveConcurrently(first, second);

    // then
    assertThat(outcomes).contains(CoordJob.APPROVED);
    assertThat(outcomes).anySatisfy(outcome -> assertThat(outcome).startsWith("이번 달 인강 한도(1분)를 넘습니다."));
    assertThat(reservedSeconds()).containsExactly(40L);
    assertThat(List.of(lectures.status(tutor, first.id()).get("status"), lectures.status(tutor, second.id()).get("status")))
        .containsExactlyInAnyOrder(CoordJob.APPROVED, CoordLectureService.CONTI);
  }

  @Test
  void givenOneLecture_whenSameTokenIsConfirmedConcurrently_thenReservedOnceAndFullyReturnedOnCancel() throws Exception {
    // given
    Draft lecture = draft(40);

    // when
    List<String> outcomes = approveConcurrently(lecture, lecture);

    // then
    assertThat(outcomes).containsExactlyInAnyOrder(CoordJob.APPROVED, "콘티 상태의 인강만 승인할 수 있습니다(현재: approved).");
    assertThat(reservedSeconds()).containsExactly(40L);
    lectures.cancel(tutor, lecture.id());
    assertThat(reservedSeconds()).containsExactly(0L);
  }

  private Draft draft(int seconds) {
    SecurityContextHolder.getContext()
        .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(tutor, null, List.of()));
    String id = (String) lectures.request(tutor, "test", JSON.createObjectNode()
        .put("requestId", UUID.randomUUID().toString()).put("concept", "인강 테스트").put("lengthSec", seconds)).get("jobId");
    var conti = JSON.createObjectNode();
    conti.putArray("scenes").addObject().put("sec", seconds).put("narration", "테스트입니다.");
    lectures.contiSave(tutor, id, conti);
    return new Draft(id, (String) lectures.approve(tutor, id, null).get("confirm_token"));
  }

  private List<String> approveConcurrently(Draft first, Draft second) throws Exception {
    var snapshotsReady = new CountDownLatch(2);
    try (var pool = Executors.newFixedThreadPool(2)) {
      var firstApproval = pool.submit(() -> approveAfterSnapshot(first, snapshotsReady));
      var secondApproval = pool.submit(() -> approveAfterSnapshot(second, snapshotsReady));
      return List.of(firstApproval.get(15, TimeUnit.SECONDS), secondApproval.get(15, TimeUnit.SECONDS));
    }
  }

  private String approveAfterSnapshot(Draft draft, CountDownLatch snapshotsReady) {
    var tx = new TransactionTemplate(transactions);
    tx.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
    try {
      return tx.execute(status -> {
        // Both transactions see the pre-approval state in ordinary snapshot reads.
        reservedSeconds();
        snapshotsReady.countDown();
        try {
          if (!snapshotsReady.await(5, TimeUnit.SECONDS)) throw new AssertionError("동시 승인 준비 시간 초과");
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
          throw new AssertionError(e);
        }
        return (String) lectures.approve(tutor, draft.id(), draft.token()).get("status");
      });
    } catch (IllegalStateException e) {
      return e.getMessage();
    }
  }

  private List<Long> reservedSeconds() {
    return jdbc.queryForList("SELECT reserved_qty FROM codi_usage_counter WHERE academy_id=? AND task_type='LECTURE_MINUTE'",
        Long.class, academyId);
  }

  private record Draft(String id, String token) {}
}
