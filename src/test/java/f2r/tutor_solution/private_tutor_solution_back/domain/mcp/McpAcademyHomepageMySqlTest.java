package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.dto.AcademyRegionRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.dto.AcademyUpsertRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.AcademyPageSettings;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.TargetGroup;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyService;
import f2r.tutor_solution.private_tutor_solution_back.domain.subject.entity.Subject;
import f2r.tutor_solution.private_tutor_solution_back.domain.subject.repository.SubjectRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 코디로 홈페이지 만들고 고치기(시연 12번) — 실제 MySQL·실제 서비스로 처음부터 만들기 → 디자인 수정 → 되돌리기를 확인한다.
 * 핵심 불변식: 모든 수정은 작업본에만 들어가고 공개 홈페이지(academies)는 게시 전까지 그대로다. 가명 학원만 쓴다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
    "spring.datasource.url=${SPRING_DATASOURCE_URL:jdbc:mysql://127.0.0.1:3318/f2r_studio_test?connectionCollation=utf8mb4_unicode_ci}",
    "spring.datasource.username=${SPRING_DATASOURCE_USERNAME:f2r_test}",
    "spring.datasource.password=${SPRING_DATASOURCE_PASSWORD:isolated_test_password}",
    "app.jwt.secret=12345678901234567890123456789012",
    "app.jwt.expiration-seconds=86400",
    "app.jwt.cookie-name=ACCESS_TOKEN",
    "app.jwt.secure-cookie=false"
})
@DisplayName("코디 홈페이지 MySQL 통합 — 만들기·고치기·되돌리기는 작업본에만")
class McpAcademyHomepageMySqlTest {

  static final JsonMapper JSON = JsonMapper.builder().build();
  static final String BASE = "https://f2r.test";

  @Autowired private McpAcademyTools tools;
  @Autowired private AcademyService academyService;
  @Autowired private UserRepository userRepository;
  @Autowired private SubjectRepository subjectRepository;
  @Autowired private JwtTokenProvider tokenProvider;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private MockMvc mockMvc;
  @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager em;

  private User tutor;
  private JwtTokenProvider.AuthenticatedPrincipal principal;

  @BeforeEach
  void setUp() {
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    tutor = userRepository.save(new User("hp_" + suffix, "pw", "가명원장", "별명", null, null, Role.TUTOR));
    principal = new JwtTokenProvider.AuthenticatedPrincipal(tutor.getUserId(), tutor.getLoginId(), "TUTOR");
    Subject subject = subjectRepository.findByNameKo("영어")
        .orElseGet(() -> subjectRepository.save(new Subject("ENGLISH", "영어")));
    SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    academyService.createDraft(principal,
        new AcademyUpsertRequest("가나다영어학원", null, "공개 소개문",
            Set.of(subject.getSubjectId()), Set.of(TargetGroup.MIDDLE),
            List.of(new AcademyRegionRequest("서울특별시", "강남구")),
            new AcademyPageSettings(null, null, null, null, null, null, Map.of("designPreset", "EXAM"), null)),
        "hp-key-" + suffix);
    em.flush();
    jdbc.update("UPDATE academies SET status = 'PUBLISHED', is_visible = true WHERE tutor_user_id = ?", tutor.getUserId());
    em.clear();
    SecurityContextHolder.clearContext();
  }

  @AfterEach
  void tearDown() {
    SecurityContextHolder.clearContext();
  }

  private String livePageSettings() {
    em.flush();
    return jdbc.queryForObject("SELECT CAST(page_settings AS CHAR) FROM academies WHERE tutor_user_id = ?", String.class,
        tutor.getUserId());
  }

  private long revision() {
    return ((Number) tools.homepageRead(principal, BASE).get("revision")).longValue();
  }

  @Test
  @DisplayName("given 공개된 가명 학원 when 처음부터 만들기 → 색·섹션 수정 → 되돌리기 then 작업본만 바뀌고 직전 작업본으로 돌아간다")
  void generateDesignUndo() {
    // given
    String liveBefore = livePageSettings();
    ObjectNode gen = JSON.createObjectNode().put("revision", revision()).put("preset", "WARM")
        .put("intro", "가나다영어학원은 중학생 영어를 끝까지 챙깁니다.");
    gen.putObject("texts").put("heroAccent", "말하는 영어, 끝까지");

    // when: 처음부터 만들기
    Map<String, Object> generated = tools.homepageGenerate(principal, gen, BASE);

    // then
    @SuppressWarnings("unchecked")
    var design = (Map<String, Object>) generated.get("design");
    assertThat(design).containsEntry("preset", "WARM");
    assertThat(generated).containsEntry("intro", "가나다영어학원은 중학생 영어를 끝까지 챙깁니다.").containsEntry("dirty", true);
    assertThat((List<?>) generated.get("changes")).isNotEmpty();

    // when: 색·섹션·상담 버튼 수정
    ObjectNode des = JSON.createObjectNode().put("revision", ((Number) generated.get("revision")).longValue());
    des.putObject("colors").put("primary", "#2e7d32");
    des.putObject("sections").putArray("order").add("상담 신청").add("sec-intro");
    des.putObject("cta").put("title", "무료 레벨 상담");
    Map<String, Object> designed = tools.homepageDesign(principal, des, BASE);

    // then
    @SuppressWarnings("unchecked")
    var colors = (Map<String, String>) ((Map<String, Object>) designed.get("design")).get("colors");
    assertThat(colors).containsEntry("primary", "#2e7d32");
    @SuppressWarnings("unchecked")
    var sections = (List<Map<String, Object>>) designed.get("sections");
    assertThat(sections.get(0)).containsEntry("id", "sec-cta").containsEntry("shown", true);
    assertThat(designed).containsEntry("undoDepth", 2);

    // when: 되돌리기
    Map<String, Object> undone = tools.homepageUndo(principal,
        JSON.createObjectNode().put("revision", ((Number) designed.get("revision")).longValue()), BASE);

    // then: 직전(처음 만든) 작업본으로, 공개본은 처음 그대로
    @SuppressWarnings("unchecked")
    var undoneColors = (Map<String, String>) ((Map<String, Object>) undone.get("design")).get("colors");
    assertThat(undoneColors).containsEntry("primary", "");
    @SuppressWarnings("unchecked")
    var cta = (Map<String, String>) undone.get("cta");
    assertThat(cta.get("title")).isNotEqualTo("무료 레벨 상담");
    assertThat(undone).containsEntry("undoDepth", 1);
    assertThat(livePageSettings()).isEqualTo(liveBefore);
    assertThat(jdbc.queryForObject("SELECT intro FROM academies WHERE tutor_user_id = ?", String.class, tutor.getUserId()))
        .isEqualTo("공개 소개문");
  }

  @Test
  @DisplayName("given 잘못된 색·지난 revision when 디자인 수정 then 거절하고 작업본·공개본 모두 그대로")
  void rejectsInvalidAndStale() {
    // given
    long rev = revision();
    ObjectNode badColor = JSON.createObjectNode().put("revision", rev);
    badColor.putObject("colors").put("primary", "초록");
    ObjectNode stale = JSON.createObjectNode().put("revision", rev + 5).put("preset", "DARK");

    // when & then
    assertThatThrownBy(() -> tools.homepageDesign(principal, badColor, BASE)).hasMessageContaining("색상");
    assertThatThrownBy(() -> tools.homepageDesign(principal, stale, BASE)).hasMessageContaining("먼저 수정");
    assertThat(revision()).isEqualTo(rev);
  }

  @Test
  @DisplayName("given 원장 로그인 when 미리보기 revision을 묻고 사진 자리를 잘못 주면 then revision을 주고 사진은 400으로 거절한다")
  void revisionEndpointAndPhotoGuard() throws Exception {
    // given
    long rev = revision();
    Cookie cookie = new Cookie("ACCESS_TOKEN", tokenProvider.issue(tutor.getUserId(), tutor.getLoginId(), "TUTOR"));

    // when
    var res = mockMvc.perform(get("/api/tutor/academy/working-copy/revision").cookie(cookie)).andReturn();
    var bad = mockMvc.perform(multipart("/api/tutor/academy/working-copy/photo")
        .file(new MockMultipartFile("image", "a.png", "image/png", new byte[] {1, 2, 3}))
        .param("slot", "hero").param("revision", String.valueOf(rev)).cookie(cookie)).andReturn();

    // then
    assertThat(res.getResponse().getStatus()).isEqualTo(200);
    assertThat(res.getResponse().getContentAsString()).contains("\"revision\":" + rev);
    assertThat(bad.getResponse().getStatus()).isEqualTo(400);
  }
}
