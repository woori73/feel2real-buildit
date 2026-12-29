package f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class DrainingTest {
  @TempDir Path dir;
  final List<Object> told = new ArrayList<>();
  Draining draining;

  @BeforeEach
  void start() {
    draining = new Draining(dir.toString(), 8080, told::add);
  }

  private String connectionHeader() throws Exception {
    var response = new MockHttpServletResponse();
    var chain = new MockFilterChain();
    draining.doFilter(new MockHttpServletRequest("GET", "/study"), response, chain);
    assertThat(chain.getRequest()).as("요청은 언제나 끝까지 답한다").isNotNull();
    return response.getHeader("Connection");
  }

  @Test
  void givenNoMark_whenAnswering_thenConnectionIsKept() throws Exception {
    // when
    draining.check();

    // then
    assertThat(connectionHeader()).isNull();
    assertThat(told).isEmpty();
  }

  @Test
  void givenMarkForThisPort_whenAnswering_thenConnectionIsClosedAndSocketsAreToldOnce() throws Exception {
    // given
    Files.createFile(dir.resolve("8080"));

    // when
    draining.check();
    draining.check();

    // then
    assertThat(connectionHeader()).isEqualTo("close");
    assertThat(told).containsExactly(new Draining.Started());
  }

  @Test
  void givenMarkForTheOtherServerOrMarkRemoved_whenChecking_thenThisServerKeepsServing() throws Exception {
    // given
    Files.createFile(dir.resolve("8083"));
    draining.check();
    assertThat(connectionHeader()).isNull();
    Files.createFile(dir.resolve("8080"));
    draining.check();

    // when
    Files.delete(dir.resolve("8080"));
    draining.check();

    // then
    assertThat(connectionHeader()).isNull();
    assertThat(told).hasSize(1);
  }
}
