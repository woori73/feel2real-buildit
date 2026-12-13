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
  void givenRoomWith35Posts_whenOwnerAndLinkPageReadRecent_thenNewest30FirstAndOlderPageContinues() throws Exception {
    // given
    var room = rooms.create(owner, "많은 글", "", UUID.randomUUID().toString());
    var ids = new java.util.ArrayList<Long>();
    for (int i = 1; i <= 35; i++)
      ids.add(rooms.postAsOwner(owner, room.roomId(), UUID.randomUUID().toString(), "글 " + i, null).postId());
    var pickle = links.issue(owner, room.roomId(), "피클");

    // when
    var first = rooms.recent(owner, room.roomId(), null, null);
    var older = rooms.recent(owner, room.roomId(), first.olderBeforePostId(), null);
    var html = Jsoup.parse(mvc.perform(get(pickle.path())).andReturn().getResponse().getContentAsString());
    var olderHtml = Jsoup.parse(mvc.perform(get(pickle.path() + "?before=" + first.olderBeforePostId()))
        .andReturn().getResponse().getContentAsString());

    // then
    assertThat(first.posts()).hasSize(30);
    assertThat(first.posts().getFirst().postId()).isEqualTo(ids.getLast());
    assertThat(first.posts().getLast().postId()).isEqualTo(ids.get(5));
    assertThat(first.hasOlder()).isTrue();
    assertThat(older.posts()).extracting(AssistantRoomService.PostView::postId)
        .containsExactly(ids.get(4), ids.get(3), ids.get(2), ids.get(1), ids.get(0));
    assertThat(older.hasOlder()).isFalse();
    assertThat(html.select(".posts > li")).hasSize(30);
    assertThat(html.select(".posts > li").first().id()).isEqualTo("post-" + ids.getLast());
    assertThat(html.select("#older-posts").attr("href")).isEqualTo("?before=" + ids.get(5));
    assertThat(olderHtml.select(".posts > li")).hasSize(5);
    assertThat(olderHtml.select("#older-posts")).isEmpty();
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

  @Test
  void givenRoomWithLinks_whenOwnerClosesRoom_thenLinksTurnedOffAnd404() throws Exception {
    // given
    var room = rooms.create(owner, "겨울 특강", "", UUID.randomUUID().toString());
    var issued = links.issue(owner, room.roomId(), "그록");

    // when
    rooms.close(owner, room.roomId());
    int status = mvc.perform(get(issued.path())).andReturn().getResponse().getStatus();

    // then
    assertThat(status).isEqualTo(404);
    assertThat(links.list(owner, room.roomId())).singleElement()
        .satisfies(link -> assertThat(link.status()).isEqualTo("REVOKED"));
  }

  @Test
  void givenLinksInTwoRoomsAndAnotherOwner_whenRevokingAll_thenOnlyThisOwnersLinksTurnedOff() throws Exception {
    // given
    var first = rooms.create(owner, "겨울 특강", "", UUID.randomUUID().toString());
    var second = rooms.create(owner, "상담", "", UUID.randomUUID().toString());
    var other = new AuthenticatedPrincipal(990_002L, "other-test", "TUTOR");
    var otherRoom = rooms.create(other, "남의 방", "", UUID.randomUUID().toString());
    links.issue(owner, first.roomId(), "그록");
    links.issue(owner, second.roomId(), "제미나이");
    var othersLink = links.issue(other, otherRoom.roomId(), "그록");

    // when
    int count = links.revokeAll(owner);

    // then
    assertThat(count).isEqualTo(2);
    assertThat(links.revokeAll(owner)).isZero();
    assertThat(mvc.perform(get(othersLink.path())).andReturn().getResponse().getStatus()).isEqualTo(200);
  }

  @Autowired AssistantRoomAttachments attachments;

  @Test
  void givenLinkPage_whenAssistantAttachesCsvWithMultipartForm_thenOwnerDownloadsItAndOthersCannot() throws Exception {
    // given
    var room = rooms.create(owner, "12월 장부", "", UUID.randomUUID().toString());
    var pickle = links.issue(owner, room.roomId(), "피클");
    var form = Jsoup.parse(mvc.perform(get(pickle.path())).andReturn().getResponse().getContentAsString()).selectFirst("form");
    byte[] csv = "승인일,금액\n2026-12-01,33000\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);

    // when
    var sent = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(pickle.path())
        .file(new org.springframework.mock.web.MockMultipartFile("files", "12월 카드.csv", "text/csv", csv))
        .param("requestId", form.selectFirst("input[name=requestId]").val())
        .param("nonce", form.selectFirst("input[name=nonce]").val())
        .param("body", "")).andReturn().getResponse();

    // then
    assertThat(form.attr("enctype")).isEqualTo("multipart/form-data");
    assertThat(sent.getStatus()).isEqualTo(302);
    var post = rooms.read(owner, room.roomId(), null).posts().getFirst();
    assertThat(post.body()).isEqualTo(AssistantRoomLinks.FILES_ONLY_BODY);
    assertThat(post.attachments()).singleElement().satisfies(file -> assertThat(file.filename()).isEqualTo("12월 카드.csv"));
    long attachmentId = post.attachments().getFirst().attachmentId();
    assertThat(attachments.download(owner, room.roomId(), attachmentId).bytes()).isEqualTo(csv);
    var stranger = new AuthenticatedPrincipal(990_002L, "other", "TUTOR");
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> attachments.download(stranger, room.roomId(), attachmentId))
        .hasMessageContaining("404");
    var page = mvc.perform(get(pickle.path())).andReturn().getResponse().getContentAsString();
    assertThat(page).contains("첨부 1개").doesNotContain("33000");
  }
}
