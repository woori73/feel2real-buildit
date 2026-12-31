package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;

import f2r.tutor_solution.private_tutor_solution_back.config.JpaConfig;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.server.ResponseStatusException;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.StringTemplateResolver;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
@Import(JpaConfig.class)
@TestPropertySource(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "spring.datasource.url=jdbc:h2:mem:memberconsent;MODE=MySQL;DB_CLOSE_DELAY=-1"})
class CodiMemberConsentTest {
  static final String SITE = "https://feel2real.co.kr";
  @Autowired CodiMemberConsentRepository consents;
  @Autowired JipijigiRecordRepository rows;

  private static AuthenticatedPrincipal member(long id) {
    return new AuthenticatedPrincipal(id, "member" + id, "STUDENT");
  }

  @Test void givenAnswersAndChange_whenSaved_thenLatestCountsAndHistoryStays() {
    // given
    var api = new CodiMemberConsentController(consents, new JipijigiRecords(rows, consents), List.of(SITE));
    assertThat(api.summary()).isEqualTo(Map.of("answered", 0L, "improve", 0L, "report", 0L, "train", 0L));
    // when: 70번은 모두 동의했다가 학습을 거두고, 71번은 하나도 고르지 않음
    var reply = api.answer(member(70), SITE, CodiMemberConsent.NOTICE_VERSION, true, true, true);
    api.answer(member(70), SITE, CodiMemberConsent.NOTICE_VERSION, true, true, false);
    api.answer(member(71), SITE, CodiMemberConsent.NOTICE_VERSION, false, false, false);
    // then
    assertThat(reply.getStatusCode().value()).isEqualTo(303);
    assertThat(reply.getHeaders().getLocation()).hasToString("/codi");
    var latest = consents.findFirstByUserIdOrderByIdDesc(70L).orElseThrow();
    assertThat(latest.trainOk).isFalse();
    assertThat(latest.noticeVersion).isEqualTo(CodiMemberConsent.NOTICE_VERSION);
    assertThat(consents.count()).isEqualTo(3);
    assertThat(api.summary()).isEqualTo(Map.of("answered", 2L, "improve", 1L, "report", 1L, "train", 0L));
  }

  @Test void givenOldNoticeOrOtherSite_whenPosting_thenRefusedAndNothingSaved() {
    // given
    var api = new CodiMemberConsentController(consents, new JipijigiRecords(rows, consents), List.of(SITE));
    // when: 예전 안내문을 띄워 둔 채 보낸 답
    assertThat(api.answer(member(70), SITE, 0, true, true, true).getStatusCode().value()).isEqualTo(303);
    // then
    assertThatThrownBy(() -> api.answer(member(70), "https://evil.example", CodiMemberConsent.NOTICE_VERSION, true, true, true))
        .isInstanceOf(ResponseStatusException.class);
    assertThat(consents.count()).isZero();
  }

  private static Document render(CodiMemberConsent answer) throws Exception {
    var engine = new SpringTemplateEngine();
    engine.setTemplateResolver(new StringTemplateResolver());
    var context = new Context();
    context.setVariable("picked", answer == null ? null : answer.picked());
    return Jsoup.parse(engine.process(Files.readString(Path.of("src/main/resources/templates/codi_member_consent.html")), context));
  }

  @Test void givenFirstVisitAndLaterChange_whenRendered_thenNothingIsPreCheckedAndSavedChoicesReturn() throws Exception {
    // given / when
    var first = render(null);
    var later = render(new CodiMemberConsent(70, true, false, true, Instant.EPOCH));
    // then
    assertThat(first.select("input[type=checkbox]").eachAttr("name")).containsExactly("improve", "report", "train");
    assertThat(first.select("input[checked]")).isEmpty();
    assertThat(first.selectFirst("button").text()).isEqualTo("고른 대로 시작하기");
    assertThat(later.select("input[checked]").eachAttr("name")).containsExactly("improve", "train");
    assertThat(later.selectFirst("button").text()).isEqualTo("저장하기");
  }
}
