package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;

import f2r.tutor_solution.private_tutor_solution_back.config.JpaConfig;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
@Import(JpaConfig.class)
@TestPropertySource(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "spring.datasource.url=jdbc:h2:mem:jipijigirecords;MODE=MySQL;DB_CLOSE_DELAY=-1"})
class JipijigiRecordsTest {
  static final AuthenticatedPrincipal OWNER = new AuthenticatedPrincipal(1L, "owner", "ADMIN");
  static final AuthenticatedPrincipal MEMBER = new AuthenticatedPrincipal(70L, "member", "STUDENT");
  @Autowired JipijigiRecordRepository rows;
  @Autowired CodiMemberConsentRepository consents;
  JipijigiRecords records;
  static final Instant OPEN = JipijigiRecords.MEMBERS_FROM;

  @BeforeEach void setUp() {
    records = new JipijigiRecords(rows, consents);
  }

  private void consent(boolean improve, int version) {
    consentAt(improve, version, OPEN.minusSeconds(60));
  }

  private void consentAt(boolean improve, int version, Instant at) {
    var c = new CodiMemberConsent(70, improve, true, true, at);
    c.noticeVersion = version;
    consents.saveAndFlush(c);
  }

  @Test void givenConsentStates_whenAsked_thenOnlyCurrentImproveConsentCollects() {
    // given / when / then
    assertThat(records.collects(OWNER)).isTrue();
    assertThat(records.collects(MEMBER, OPEN)).isFalse();
    consent(true, CodiMemberConsent.NOTICE_VERSION - 1);
    assertThat(records.collects(MEMBER, OPEN)).isFalse();
    consent(true, CodiMemberConsent.NOTICE_VERSION);
    assertThat(records.collects(MEMBER, OPEN)).isTrue();
    assertThat(records.collects(MEMBER, OPEN.minusSeconds(1))).isFalse();
    assertThat(records.collects(MEMBER, OPEN.plus(JipijigiRecords.KEEP))).isFalse();
    consent(false, CodiMemberConsent.NOTICE_VERSION);
    assertThat(records.collects(MEMBER, OPEN)).isFalse();
  }

  @Test void givenSearchAndResult_whenListed_thenMaskedCountedAndNoUser() {
    // given
    records.searched(MEMBER, "Muse", "지역공제 010-1234-5678", List.of(7L, 7L, 8L));
    records.searched(MEMBER, null, "없는 질문", List.of());
    records.result(MEMBER, "Muse", "지역공제", List.of(7L), "해결됨", "하나만 적용된다는 것을 알았음");
    // when
    var out = records.recent(7);
    // then
    assertThat(out).containsEntry("searches", 2L).containsEntry("notFound", 1L).containsEntry("해결됨", 1L).containsEntry("아직", 0L);
    assertThat(out.toString()).doesNotContain("1234", "userId", "member").contains("knowledgeIds=7,8", "assistant=비서");
  }

  @Test void givenUnknownOutcomeOrEmptyQuestion_whenSavingResult_thenRefused() {
    // given / when / then
    assertThatThrownBy(() -> records.result(MEMBER, "Muse", "질문", List.of(), "모름", null)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> records.result(MEMBER, "Muse", " ", List.of(), "아직", null)).isInstanceOf(IllegalArgumentException.class);
    assertThat(rows.count()).isZero();
  }

  @Test void givenOldRowsAndExpiredConsent_whenSaving_thenRemoved() {
    // given: 3년 넘은 줄, 그리고 3년 전에 한 번 동의하고 다시 답하지 않은 회원의 최근 줄
    rows.saveAndFlush(new JipijigiRecord(1, "Muse", "SEARCH", "옛 질문", "", null, null, Instant.now().minus(JipijigiRecords.KEEP).minus(Duration.ofDays(1))));
    rows.saveAndFlush(new JipijigiRecord(70, "Muse", "SEARCH", "동의 끝난 질문", "", null, null, Instant.now()));
    consentAt(true, CodiMemberConsent.NOTICE_VERSION, Instant.now().minus(JipijigiRecords.KEEP).minus(Duration.ofDays(1)));
    // when
    records.searched(OWNER, "010-1234-5678", "원장 질문", List.of());
    // then
    assertThat(rows.findAll()).extracting(r -> r.question).containsExactly("원장 질문");
    assertThat(rows.findAll().get(0).assistant).doesNotContain("1234");
  }

  @Test void givenMemberUnchecksImprove_whenAnswering_thenRecordsDeleted() {
    // given
    var api = new CodiMemberConsentController(consents, records, List.of("https://site"));
    records.searched(MEMBER, "Muse", "질문", List.of());
    // when
    api.answer(MEMBER, "https://site", CodiMemberConsent.NOTICE_VERSION, true, false, false);
    long kept = rows.count();
    api.answer(MEMBER, "https://site", CodiMemberConsent.NOTICE_VERSION, false, true, true);
    // then
    assertThat(kept).isEqualTo(1);
    assertThat(rows.count()).isZero();
    assertThat(records.recent(7)).containsEntry("items", List.<Map<String, Object>>of());
  }
}
