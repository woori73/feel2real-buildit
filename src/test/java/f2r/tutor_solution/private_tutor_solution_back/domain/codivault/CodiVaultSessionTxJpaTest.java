package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.config.JpaConfig;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiVaultService.Owner;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

/**
 * 실제 트랜잭션(임베디드 H2, MySQL 모드)으로 본다. 테스트 자체 트랜잭션은 끄고(NOT_SUPPORTED) 서비스 트랜잭션이 커밋·롤백하게 한다.
 * 값은 모두 가짜(fake-*)다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
@Import({JpaConfig.class, CodiVaultSessionTxJpaTest.Beans.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@TestPropertySource(properties = {
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "spring.datasource.url=jdbc:h2:mem:codivaultsessiontx;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
class CodiVaultSessionTxJpaTest {
  static final Owner OWNER = new Owner(7L, 70L);
  static final Instant NOW = Instant.parse("2026-12-07T01:00:00Z");

  /** 테스트가 앞으로 돌릴 수 있는 시계. */
  static final class MovableClock extends Clock {
    Instant now = NOW;

    @Override public ZoneId getZone() { return ZoneId.of("Asia/Seoul"); }
    @Override public Clock withZone(ZoneId zone) { return this; }
    @Override public Instant instant() { return now; }
  }

  @TestConfiguration
  static class Beans {
    @Bean MovableClock movableClock() { return new MovableClock(); }

    @Bean CodiVaultCipher codiVaultCipher() { return new CodiVaultCipher(CodiVaultCipherTest.TEST_KEY); }

    @Bean CodiVaultService codiVaultService(CodiVaultSettingRepository settings, CodiVaultItemRepository items,
        CodiVaultEventRepository events, CodiVaultDeviceRepository devices, CodiVaultSiteRepository sites,
        CodiVaultApprovalRepository approvals, CodiVaultCipher cipher, MovableClock clock) {
      return new CodiVaultService(settings, items, events, devices, sites, approvals, cipher, org.mockito.Mockito.mock(CodiVaultSecurityNotices.class), clock);
    }

    @Bean CodiVaultMemoryService codiVaultMemoryService(CodiVaultService vault, CodiVaultItemRepository items,
        CodiVaultSiteRepository sites, CodiVaultEventRepository events, CodiVaultApprovalRepository approvals,
        CodiVaultCipher cipher, MovableClock clock, PlatformTransactionManager transactions) {
      return new CodiVaultMemoryService(vault, items, sites, approvals, cipher, clock,
          new TransactionTemplate(transactions));
    }
  }

  static tools.jackson.databind.JsonNode state() {
    return JsonMapper.builder().build().readTree("{\"cookies\":[{\"name\":\"fake-0\",\"value\":\"fake-cookie\","
        + "\"domain\":\".example.com\",\"path\":\"/\",\"expires\":-1}],\"origins\":[]}");
  }

  @Autowired CodiVaultService vault;
  @Autowired CodiVaultMemoryService memory;
  @Autowired CodiVaultItemRepository items;
  @Autowired CodiVaultSiteRepository sites;
  @Autowired CodiVaultEventRepository events;
  @Autowired MovableClock clock;

  @Test
  @DisplayName("a) given 만료된 로그인 상태 when 워커가 열면 then 404를 받아도 삭제와 EXPIRE 기록은 커밋된다(롤백 없음)")
  void expiredDeleteSurvives404() {
    // given
    String token = vault.issueDevice(OWNER, "학원 데스크 PC").token();
    memory.workerSaveSession(token, "shop.example.com", null, state());
    assertThat(items.findFirstByAcademyIdAndKindAndSite(7L, CodiVaultKind.SESSION, "shop.example.com")).isPresent();
    clock.now = NOW.plus(Duration.ofDays(91));
    // when
    assertThatThrownBy(() -> memory.workerOpenSession(token, "shop.example.com", "ORDER_FILL", null))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND))
        .hasMessageContaining("기간이 끝났습니다");
    // then: 다른 트랜잭션에서 다시 읽어도 지워져 있고 EXPIRE가 남아 있다.
    assertThat(items.findFirstByAcademyIdAndKindAndSite(7L, CodiVaultKind.SESSION, "shop.example.com")).isEmpty();
    assertThat(events.findAll()).anySatisfy(e -> assertThat(e.getAction()).isEqualTo("EXPIRE"));
  }

  @Test
  @DisplayName("b) given 사이트 주소만 있고 이름이 없는 100자 이내 긴 주소 when 실제 표에 저장하면 then 이름 칸(60자)에 맞게 들어간다")
  void longHostLabelFitsColumn() {
    // given
    String token = vault.issueDevice(OWNER, "학원 노트북").token();
    String longHost = "a".repeat(60) + ".b" + "c".repeat(20) + ".example.com";
    // when
    var out = memory.workerSaveSession(token, longHost, null,
        state());
    // then
    assertThat(out).containsEntry("saved", true);
    assertThat(sites.findByAcademyIdAndSite(7L, longHost)).hasValueSatisfying(s -> assertThat(s.getLabel()).hasSize(60));
  }
}
