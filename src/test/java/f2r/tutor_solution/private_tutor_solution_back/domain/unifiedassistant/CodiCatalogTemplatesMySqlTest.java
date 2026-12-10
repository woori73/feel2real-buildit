package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiCatalogTemplate.Visibility.*;
import static f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiTemplateOutline.Kind.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.dto.CreateTutorRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.UserService;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest(properties = {
    "spring.datasource.url=${CODI_ONBOARDING_TEST_URL:jdbc:mysql://127.0.0.1:3318/f2r_studio_test}",
    "spring.datasource.username=${CODI_ONBOARDING_TEST_USER:f2r_test}",
    "spring.datasource.password=${CODI_ONBOARDING_TEST_PASSWORD:isolated_test_password}",
    "spring.flyway.locations=classpath:db/migration"
})
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
class CodiCatalogTemplatesMySqlTest {
  @Autowired UserService users;
  @Autowired AcademyRepository academies;
  @Autowired JdbcTemplate db;
  @Autowired CodiAppAccess access;
  @Autowired CodiCatalogTemplates templates;
  @MockitoBean AcademyAssistantAdapter academyScope;
  @MockitoBean ClaudeCodiChatEngine model;

  @Test void givenNoticeWithPrivateDetails_whenSharedAndAdapted_thenOnlyTheOutlineAndTheDestinationCopyRemain() {
    // given
    var source = owner("파랑 가명 학원");
    var destination = owner("초록 가명 학원");
    var outsider = owner("다른 가명 학원");
    enable(source, destination, outsider);
    String account = "0".repeat(6) + "2468";
    String original = "12월 22일 피칭대회 참여로 학원 수업을 6시 이후에 합니다\n"
        + "파랑 가명 학원 학생 시험푸름·보호자 시험하늘, 수납 31만원, 계좌 " + account;
    var privateDraft = templates.save(source.principal(), null, new CodiCatalogTemplates.PublishRequest(PARENT_NOTICE, original, null));
    var id = UUID.fromString(privateDraft.id());
    assertThat(templates.list(destination.principal()).cards()).noneMatch(card -> card.id().equals(privateDraft.id()));
    assertThatThrownBy(() -> templates.get(destination.principal(), id)).isInstanceOf(ResponseStatusException.class);
    // when
    var published = templates.save(source.principal(), id, new CodiCatalogTemplates.PublishRequest(null, null, PUBLIC));
    String persisted = db.queryForObject("SELECT outline FROM codi_catalog_templates WHERE id=?", String.class, privateDraft.id());
    assertThat(persisted).doesNotContain("파랑 가명 학원", "시험푸름", "시험하늘", account, "31만원", "피칭대회");
    when(model.adaptCatalogOutline(eq("학부모 안내문"), eq(published.outline()), any())).thenAnswer(call -> {
      var facts = ((Supplier<?>) call.getArgument(2)).get().toString();
      assertThat(facts).contains("초록 가명 학원").doesNotContain("파랑 가명 학원", account, "시험하늘", "12월 22일");
      return "초록 가명 학원입니다. [확인 필요] 일정에는 수업 시간을 조정합니다.";
    });
    var draft = templates.adapt(destination.principal(), id);
    assertThat(templates.list(destination.principal()).saved()).isEmpty();
    assertThat(templates.get(destination.principal(), id).count()).isNull();
    var request = new CodiCatalogTemplates.ApproveRequest(draft.body(), draft.approval());
    assertThatThrownBy(() -> templates.approve(outsider.principal(), id, request)).isInstanceOf(ResponseStatusException.class);
    var copy = templates.approve(destination.principal(), id, request);
    assertThat(templates.approve(destination.principal(), id, request)).isEqualTo(copy);
    templates.save(source.principal(), id, new CodiCatalogTemplates.PublishRequest(CHECKLIST, "- 상담 확인", PRIVATE));
    // then
    assertThat(published.outline()).doesNotContain(original).contains("{일정}에 {사유}로 수업 시간을 {변경 시간}으로 조정합니다.");
    assertThat(templates.list(destination.principal()).saved()).containsExactly(copy);
    assertThat(copy.sourceUrl()).endsWith(id.toString());
    assertThat(copy.body()).contains("초록 가명 학원").doesNotContain("파랑 가명 학원", account, "31만원", "피칭대회");
    assertThat(templates.list(outsider.principal()).saved()).isEmpty();
  }

  @Test void givenTwoContracts_whenHeadquartersPinsAnOutline_thenOnlyItsBranchesSeeItFirst() {
    // given
    var head = owner("본사 가명 학원");
    var branch = owner("지점 가명 학원");
    var different = owner("다른 계약 학원");
    enable(head, branch, different);
    String contract = UUID.randomUUID().toString();
    db.update("INSERT INTO codi_template_contract_members VALUES (?,?,TRUE)", head.academy(), contract);
    db.update("INSERT INTO codi_template_contract_members VALUES (?,?,FALSE)", branch.academy(), contract);
    db.update("INSERT INTO codi_template_contract_members VALUES (?,?,FALSE)", different.academy(), UUID.randomUUID().toString());
    // when
    var pinned = templates.save(head.principal(), null, new CodiCatalogTemplates.PublishRequest(HOMEPAGE, "# 수업 소개", CONTRACT));
    templates.save(head.principal(), null, new CodiCatalogTemplates.PublishRequest(CHECKLIST, "- 준비물", PUBLIC));
    // then
    assertThat(templates.list(branch.principal()).cards().getFirst().id()).isEqualTo(pinned.id());
    assertThat(templates.list(different.principal()).cards()).noneMatch(card -> card.id().equals(pinned.id()));
    assertThatThrownBy(() -> templates.adapt(different.principal(), UUID.fromString(pinned.id()))).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> templates.save(branch.principal(), null, new CodiCatalogTemplates.PublishRequest(HOMEPAGE, "# 소개", CONTRACT)))
        .isInstanceOf(ResponseStatusException.class);
  }

  private record Fixture(AuthenticatedPrincipal principal, long academy) {}

  private Fixture owner(String name) {
    String login = "outline" + UUID.randomUUID().toString().substring(0, 8);
    var created = users.createTutor(new CreateTutorRequest(login, "sample-Test-123", "시험원장", login, login + "@example.test", null, name));
    long academy = academies.findByTutor_UserId(created.userId()).orElseThrow().getAcademyId();
    var principal = new AuthenticatedPrincipal(created.userId(), login, "TUTOR");
    when(academyScope.codiOwnerAcademyId(principal)).thenReturn(academy);
    return new Fixture(principal, academy);
  }

  private void enable(Fixture... fixtures) {
    ReflectionTestUtils.setField(access, "academyIds", java.util.Arrays.stream(fixtures)
        .map(Fixture::academy).collect(java.util.stream.Collectors.toUnmodifiableSet()));
  }
}
