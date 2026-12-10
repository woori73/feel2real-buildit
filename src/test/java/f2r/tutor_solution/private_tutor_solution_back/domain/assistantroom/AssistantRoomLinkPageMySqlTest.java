package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.UUID;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** 실제 보안 필터·템플릿으로 링크 화면을 연다: 로그인 없이 열리고, 자바스크립트 없는 폼 하나로 글이 올라가고, 끄면 404. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
    "app.jwt.secret=12345678901234567890123456789012",
    "app.jwt.expiration-seconds=86400",
    "app.jwt.cookie-name=ACCESS_TOKEN",
    "app.jwt.secure-cookie=false"
})
class AssistantRoomLinkPageMySqlTest {
  @Autowired MockMvc mvc;
  @Autowired AssistantRoomService rooms;
  @Autowired AssistantRoomLinks links;

  private final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(990_001L, "owner-test", "TUTOR");

  @Test
  void givenDefaultLinks_whenAssistantOpensAndSubmitsPlainForm_thenPostSavedUnderItsLabel() throws Exception {
    // given
    var room = rooms.create(owner, "겨울 특강", "", UUID.randomUUID().toString());
    var pickle = links.issueDefaults(owner, room.roomId()).getFirst();

    // when
    var page = mvc.perform(get(pickle.path())).andReturn().getResponse();
    var form = Jsoup.parse(page.getContentAsString()).selectFirst("form");
    var sent = mvc.perform(post(pickle.path())
        .param("requestId", form.selectFirst("input[name=requestId]").val())
        .param("nonce", form.selectFirst("input[name=nonce]").val())
        .param("body", "자료 정리는 제가 맡을게요.")).andReturn().getResponse();

    // then
    assertThat(page.getStatus()).isEqualTo(200);
    assertThat(page.getHeader("Referrer-Policy")).isEqualTo("no-referrer");
    assertThat(page.getHeader("X-Robots-Tag")).contains("noindex");
    assertThat(form.select("textarea[name=body]")).hasSize(1);
    assertThat(Jsoup.parse(page.getContentAsString()).select("script")).isEmpty();
    assertThat(sent.getStatus()).isEqualTo(302);
    var transcript = rooms.read(owner, room.roomId(), null);
    assertThat(transcript.posts()).singleElement().satisfies(post -> {
      assertThat(post.authorLabel()).isEqualTo("피클");
      assertThat(post.authorKind()).isEqualTo("AI_LINK");
    });
  }

  @Test
  void givenTurnedOffLink_whenOpened_then404() throws Exception {
    // given
    var room = rooms.create(owner, "겨울 특강", "", UUID.randomUUID().toString());
    var issued = links.issue(owner, room.roomId(), "그록");
    links.revoke(owner, room.roomId(), issued.linkId());

    // when
    int status = mvc.perform(get(issued.path())).andReturn().getResponse().getStatus();

    // then
    assertThat(status).isEqualTo(404);
  }
}
