package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.dto.CreateTutorRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AdminSessionValidator;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.UserService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * 2026-12-15 운영 실사용 회귀: 「셋에게 물어봐」 승인 카드 [비서들에게 묻기]를 세 번 눌러도 409 「업무 상태가 달라졌습니다」,
 * 다시 물으면 「이미 대기 중」이라며 새 카드가 없었다. 시작이 서버 오류(저장 막힘)로 실패하면 카드가 그대로 남아 같은 409가 되풀이됐다.
 */
@SpringBootTest(
    properties = {
      "app.jwt.secret=12345678901234567890123456789012",
      "spring.datasource.url=${CODI_AGENT_TEST_URL}",
      "spring.datasource.username=${CODI_ONBOARDING_TEST_USER:f2r_test}",
      "spring.datasource.password=${CODI_ONBOARDING_TEST_PASSWORD:isolated_test_password}",
      "spring.flyway.locations=classpath:db/migration"
    })
@EnabledIfEnvironmentVariable(named = "CODI_AGENT_TEST_URL", matches = ".+")
class CodiAgentCardFailureMySqlTest {
  @Autowired CodiAgentConversation pilot;
  @Autowired UserService users;
  @Autowired AcademyRepository academies;
  @Autowired AdminSessionValidator stamps;
  @Autowired JdbcTemplate db;
  @Autowired tools.jackson.databind.ObjectMapper json;
  @MockitoBean CodiAgentMcp mcp;

  @Test
  void givenAskCardWhoseStartFailsOnServer_whenOwnerApproves_thenCardIsClearedWithSpecificMessageInsteadOfRepeating409()
      throws Exception {
    // given: 대화에 「비서들에게 묻기」 승인 카드 하나, 시작은 DB 저장에서 막힌다
    String login = "askfail" + UUID.randomUUID().toString().substring(0, 8);
    var user = users.createTutor(new CreateTutorRequest(login, "sample-Test-123", "가명 원장", login,
        login + "@example.test", null, "가명 학원"));
    var owner = new AuthenticatedPrincipal(user.userId(), login, "TUTOR", stamps.stampFor(user.userId()));
    long academy = academies.findByTutor_UserId(owner.userId()).orElseThrow().getAcademyId();
    String cardId = UUID.randomUUID().toString();
    var card = new CodiAgentMcp.Decision(cardId, null, CodiAgentMcp.ASK_START,
        json.createObjectNode().put("question", "학원 난방비 아끼는 법"), "비서들에게 묻기\n질문: 학원 난방비 아끼는 법");
    pilot.store(owner, academy, List.of(card));
    when(mcp.approve(any(), anyLong(), any(), any()))
        .thenThrow(new DataIntegrityViolationException("Check constraint 'ck_codi_ask_answer_route' is violated."));
    String room = db.queryForObject("SELECT id FROM codi_agent_rooms WHERE owner_id=? AND academy_id=?", String.class,
        owner.userId(), academy);
    UUID conversation = UUID.fromString(db.queryForObject(
        "SELECT COALESCE(conversation_id,id) FROM codi_agent_rooms WHERE id=?", String.class, room));
    var approve = new CodiWorkAgent.Request(UUID.randomUUID(), conversation, null,
        new CodiWorkAgent.Action("APPROVE", cardId, null));
    try {
      // when
      var answer = pilot.send(owner, academy, approve, null);

      // then: 409 대신 무엇이 안 됐는지 한 줄, 카드는 정리되어 승인 대기에 남지 않는다(새로 물으면 새 카드)
      assertThat(answer.message()).startsWith("「비서들에게 묻기」").contains("시작하지 못했습니다");
      assertThat(answer.cards()).isEmpty();
      assertThat(pilot.pendingCards(owner, academy)).isEmpty();
      assertThat(db.queryForObject("SELECT COUNT(*) FROM codi_agent_turns WHERE room_id=? AND decisions LIKE ?",
          Integer.class, room, "%" + cardId + "%")).isZero();
      // 같은 요청을 다시 보내면(다시 붙기) 저장된 같은 답이 온다
      assertThat(pilot.send(owner, academy, approve, null).message()).isEqualTo(answer.message());
      // 옛 화면에 남은 카드를 또 누르면 더는 실행하지 않는다
      var again = new CodiWorkAgent.Request(UUID.randomUUID(), conversation, null,
          new CodiWorkAgent.Action("APPROVE", cardId, null));
      assertThatThrownBy(() -> pilot.send(owner, academy, again, null)).hasMessageContaining("409");
      // 방 차례(lease)도 풀려 있다
      assertThat(db.queryForObject("SELECT inflight_id FROM codi_agent_rooms WHERE id=?", String.class, room)).isNull();
    } finally {
      db.update("DELETE FROM codi_agent_turns WHERE room_id=?", room);
      db.update("DELETE FROM codi_agent_rooms WHERE id=?", room);
    }
  }

  @Test
  void givenMigratedSchema_whenSavingRelayAnswer_thenRouteCheckAcceptsIt() {
    // given: 묻기 한 번
    long owner = 9_300_000L + new java.util.Random().nextInt(100_000);
    db.update("INSERT INTO codi_ask_runs(owner_user_id,academy_id,code,request_id,question,status,wait_seconds,cap_seconds,"
        + "created_at) VALUES (?,1,'abc123',?,'질문','ASKING',10,480,NOW(6))", owner, UUID.randomUUID().toString());
    Long run = db.queryForObject("SELECT id FROM codi_ask_runs WHERE owner_user_id=?", Long.class, owner);
    try {
      // when
      int saved = db.update("INSERT INTO codi_ask_answers(run_id,assistant_id,assistant_name,route,state) VALUES (?,?,?,?,?)",
          run, "adot-all", "에이닷올", "RELAY", "WAITING");
      // then
      assertThat(saved).isEqualTo(1);
    } finally {
      db.update("DELETE FROM codi_ask_runs WHERE id=?", run);
    }
  }
}
