package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AdminSessionValidator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

@DisplayName("McpWorkerCredentials — 원장이 만든 클라우드 작업자 열쇠(해시 저장·대기열 도구만·폐기)")
class McpWorkerCredentialsTest {

  static final AuthenticatedPrincipal ADMIN = new AuthenticatedPrincipal(1L, "owner", "ADMIN");
  static final AuthenticatedPrincipal TUTOR = new AuthenticatedPrincipal(9L, "tutor", "TUTOR");
  /** 저장된 행(token_hash → row). 실제 DB 대신 해시만 들고 있는지 확인한다. */
  final Map<String, Map<String, Object>> rows = new HashMap<>();
  final List<Object[]> inserts = new ArrayList<>();
  JdbcTemplate db;
  UserRepository users;
  AdminSessionValidator stamps;
  User owner;
  McpWorkerCredentials credentials;

  @BeforeEach
  void setUp() {
    db = mock(JdbcTemplate.class);
    users = mock(UserRepository.class);
    stamps = mock(AdminSessionValidator.class);
    owner = mock(User.class);
    when(owner.getRole()).thenReturn(Role.ADMIN);
    when(owner.getLoginId()).thenReturn("owner");
    when(users.findById(1L)).thenReturn(Optional.of(owner));
    when(stamps.stampFor(1L)).thenReturn("stamp-1");
    when(db.queryForObject(startsWith("SELECT COUNT(*)"), eq(Long.class), anyLong())).thenReturn(0L);
    when(db.update(startsWith("INSERT INTO mcp_worker_credentials"), any(), any(), any(), any(), any())).thenAnswer(i -> {
      Object[] args = i.getArguments();
      inserts.add(args);
      Map<String, Object> row = new HashMap<>();
      row.put("id", 7L);
      row.put("user_id", args[1]);
      row.put("user_role", args[4]);
      row.put("credential_stamp", args[5]);
      rows.put((String) args[2], row);
      return 1;
    });
    when(db.queryForObject(startsWith("SELECT id FROM"), eq(Long.class), anyString())).thenReturn(7L);
    when(db.queryForList(startsWith("SELECT id,user_id"), anyString())).thenAnswer(i -> {
      var row = rows.get(i.<String>getArgument(1));
      return row == null ? List.of() : List.of(row);
    });
    when(db.update(startsWith("UPDATE mcp_worker_credentials SET revoked_at"), any(), anyLong(), anyLong())).thenAnswer(i -> {
      int before = rows.size();
      rows.values().removeIf(r -> ((Number) r.get("id")).longValue() == i.<Long>getArgument(2));
      return before - rows.size();
    });
    credentials = new McpWorkerCredentials(db, users, stamps);
  }

  @Test
  @DisplayName("given 관리자 / when 열쇠를 만들면 / then f2rw_ 열쇠를 한 번 돌려주고 DB에는 해시만 저장한다")
  void createReturnsTokenOnceAndStoresHashOnly() {
    // given + when
    var out = credentials.create(ADMIN, null);

    // then
    String token = (String) out.get("token");
    assertThat(token).startsWith(McpWorkerCredentials.PREFIX);
    assertThat(inserts).singleElement().satisfies(args -> {
      assertThat(args[2]).isEqualTo(McpOAuth.hash(token));
      assertThat(List.of(args)).doesNotContain(token);
    });
  }

  @Test
  @DisplayName("given 학원 원장(TUTOR) / when 열쇠를 만들려 하면 / then 403")
  void onlyAdminCanCreate() {
    // given + when + then
    assertThatThrownBy(() -> credentials.create(TUTOR, "x"))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("admin_required");
  }

  @Test
  @DisplayName("given 만든 열쇠 / when 그 열쇠로 인증 / then 원장 계정·coord:draft만, 대기열 도구는 허용하고 다른 도구는 거절한다")
  void credentialScopeAllowsQueueToolsOnly() {
    // given
    String token = (String) credentials.create(ADMIN, "클라우드").get("token");

    // when
    var identity = credentials.authenticate("Bearer " + token);

    // then
    assertThat(identity.principal().userId()).isEqualTo(1L);
    assertThat(identity.scopes()).isEqualTo(Set.of(McpOAuth.COORD_DRAFT));
    assertThat(McpWorkerCredentials.isWorker(identity)).isTrue();
    for (String allowed : List.of("f2r_pc_task_list", "f2r_pc_task_claim", "f2r_pc_task_brief", "f2r_pc_task_stage",
        "f2r_pc_task_upload_begin", "f2r_pc_task_review", "f2r_pc_task_finish", "f2r_pc_task_publish",
        "f2r_lecture_claim", "f2r_lecture_finish")) {
      assertThat(McpWorkerCredentials.allows(identity, allowed)).as(allowed).isTrue();
    }
    for (String denied : List.of("f2r_attendance_mark", "f2r_confirm", "f2r_student_search", "f2r_tuition_change",
        "f2r_pc_task_request", "f2r_pc_task_cancel", "f2r_lecture_order", "read_admin_dashboard", "publish_cafe_article")) {
      assertThat(McpWorkerCredentials.allows(identity, denied)).as(denied).isFalse();
    }
    verify(db).update(startsWith("UPDATE mcp_worker_credentials SET last_used_at"), any(), eq(7L));
  }

  @Test
  @DisplayName("given 작업자 열쇠가 아닌 일반 연결 / when 도구 허용을 물으면 / then 기존 규칙 그대로 둔다(제한 없음)")
  void ordinaryConnectionsAreUnaffected() {
    // given
    var oauthIdentity = new McpOAuth.Identity("grant-uuid", ADMIN, Set.of(McpOAuth.COORD_DRAFT));

    // when + then
    assertThat(McpWorkerCredentials.allows(oauthIdentity, "f2r_attendance_mark")).isTrue();
  }

  @Test
  @DisplayName("given 폐기한 열쇠 / when 그 열쇠로 인증 / then 401")
  void revokedCredentialIsDenied() {
    // given
    String token = (String) credentials.create(ADMIN, null).get("token");
    credentials.revoke(ADMIN, 7L);

    // when + then
    assertThatThrownBy(() -> credentials.authenticate("Bearer " + token))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("invalid_token");
  }

  @Test
  @DisplayName("given 비밀번호를 바꿔 stamp가 달라짐 / when 예전 열쇠로 인증 / then 401")
  void credentialStampChangeIsDenied() {
    // given
    String token = (String) credentials.create(ADMIN, null).get("token");
    when(stamps.stampFor(1L)).thenReturn("stamp-2");

    // when + then
    assertThatThrownBy(() -> credentials.authenticate("Bearer " + token))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("invalid_token");
  }

  @Test
  @DisplayName("given 모르는 열쇠·OAuth 형식 토큰 / when 인증 / then 401")
  void unknownTokenIsDenied() {
    // given + when + then
    assertThatThrownBy(() -> credentials.authenticate("Bearer f2rw_unknown"))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("invalid_token");
    assertThatThrownBy(() -> credentials.authenticate("Bearer some-oauth-token"))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("invalid_token");
  }

  @Test
  @DisplayName("given 작업자 연결의 도구 목록 / when tools/list를 거르면 / then 대기열 도구만 남고 일반 연결은 그대로다")
  void toolsListIsFilteredForWorkers() {
    // given
    var worker = new McpOAuth.Identity("worker-7", ADMIN, Set.of(McpOAuth.COORD_DRAFT));
    var oauthIdentity = new McpOAuth.Identity("grant-uuid", ADMIN, Set.of(McpOAuth.COORD_DRAFT));
    List<Map<String, Object>> all = List.of(Map.of("name", "f2r_pc_task_claim"), Map.of("name", "f2r_attendance_mark"));

    // when
    var forWorker = McpController.workerTools(worker, all);
    var forOwner = McpController.workerTools(oauthIdentity, all);

    // then
    assertThat(forWorker).extracting(t -> t.get("name")).containsExactly("f2r_pc_task_claim");
    assertThat(forOwner).hasSize(2);
  }
}
