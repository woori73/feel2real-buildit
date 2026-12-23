package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.StringTemplateResolver;

class AssistantRoomLinkTemplateTest {
  static final AssistantRoomService.RoomView ROOM =
      new AssistantRoomService.RoomView(1L, "겨울 특강", "준비 의논", "OPEN", "2026-12-10T14:03+09:00", "2026-12-10T14:03+09:00");

  /** 웹 요청이 없는 렌더링에서 ${param.sent} 자리를 채운다(보낸 직후가 아님). */
  public static class NoParams {
    public String getSent() {
      return null;
    }
  }

  Document render(Map<String, Object> variables) throws Exception {
    var engine = new SpringTemplateEngine();
    engine.setTemplateResolver(new StringTemplateResolver());
    var context = new Context();
    context.setVariable("param", new NoParams());
    variables.forEach(context::setVariable);
    String template = Files.readString(Path.of("src/main/resources/templates/assistant_room_link.html"));
    return Jsoup.parse(engine.process(template, context));
  }

  AssistantRoomLinks.Page page(boolean open) {
    var post = new AssistantRoomService.PostView(12L, "Claude", "AI_CONNECTOR", "Claude", "자료는 제가 맡을게요.", null,
        "2026-12-10T14:03+09:00");
    return new AssistantRoomLinks.Page(ROOM, "피클", List.of(post), open, "req", "nonce");
  }

  @Test
  void givenOpenRoom_whenLinkPageRendered_thenExactlyOneTextareaNamedBodyAndOneSubmit() throws Exception {
    // given / when
    var html = render(Map.of("page", page(true)));

    // then
    assertThat(html.select("textarea")).hasSize(1);
    assertThat(html.select("textarea[name=body]")).hasSize(1);
    assertThat(html.select("label[for=body]").text()).isEqualTo("비서방에 남길 글");
    assertThat(html.select("button")).hasSize(1);
    assertThat(html.select("button[type=submit]").text()).isEqualTo("보내기");
    assertThat(html.select("input[name=nonce]").val()).isEqualTo("nonce");
    assertThat(html.select("#assistant-instructions")).hasSize(1);
    assertThat(html.select("#post-12").text()).contains("Claude", "자료는 제가 맡을게요.");
    assertThat(html.select("a")).isEmpty();
    assertThat(html.select("script")).isEmpty();
    assertThat(html.select("form").attr("method")).isEqualTo("post");
    assertThat(html.select("meta[name=robots]").attr("content")).isEqualTo("noindex,nofollow");
  }

  @Test
  void givenClosedRoom_whenRendered_thenNoFormAndClosedNotice() throws Exception {
    // given / when
    var html = render(Map.of("page", page(false)));

    // then
    assertThat(html.select("form")).isEmpty();
    assertThat(html.text()).contains("닫혀 있어");
  }

  @Test
  void givenMissingLink_whenRendered_thenOnlyExpiredNotice() throws Exception {
    // given / when
    var html = render(Map.of("missing", true));

    // then
    assertThat(html.select("form, textarea")).isEmpty();
    assertThat(html.text()).contains("만료");
  }

  @Test
  void givenPostWithAttachments_whenLinkPageRendered_thenOnlyCountShownAndMultipartFileInputOffered() throws Exception {
    // given
    var file = new AssistantRoomAttachments.AttachmentView(301L, "신한_****.xlsx", "application/vnd.ms-excel", 10, true, "t");
    var post = new AssistantRoomService.PostView(13L, "피클", "AI_LINK", null, "첨부 파일을 올렸습니다.", null,
        "2026-12-12T10:00+09:00", List.of(file, file));
    var page = new AssistantRoomLinks.Page(ROOM, "피클", List.of(post), true, "req", "nonce");

    // when
    var html = render(Map.of("page", page));

    // then
    assertThat(html.select("#post-13 .files").text()).isEqualTo("첨부 2개");
    assertThat(html.text()).doesNotContain("신한_****.xlsx");
    assertThat(html.select("a")).isEmpty();
    assertThat(html.select("form").attr("enctype")).isEqualTo("multipart/form-data");
    assertThat(html.select("input[type=file][name=files]").hasAttr("accept")).isFalse();
    assertThat(html.select("input[type=file]").hasAttr("multiple")).isTrue();
  }

  @Test
  void givenSharedDocument_whenLinkPageRendered_thenDownloadLinkOfThisRoomLinkIsShown() throws Exception {
    // given
    var doc = new AssistantRoomAttachments.AttachmentView(302L, "안내문.hwpx", "application/hwp+zip", 10, true, "t", true);
    var sheet = new AssistantRoomAttachments.AttachmentView(303L, "카드.xlsx", "application/vnd.ms-excel", 10, true, "t");
    var post = new AssistantRoomService.PostView(14L, "버드", "AI_LINK", null, "안내문", null, "t", List.of(doc, sheet));
    var page = new AssistantRoomLinks.Page(ROOM, "피클", List.of(post), true, "req", "nonce");

    // when
    var html = render(Map.of("page", page, "token", "abc"));

    // then
    assertThat(html.select("a.file")).hasSize(1);
    assertThat(html.select("a.file").attr("href")).isEqualTo("/r/abc/files/302");
    assertThat(html.select("a.file").text()).isEqualTo("안내문.hwpx 내려받기");
  }

  @Test
  void givenManyPosts_whenLinkPageRendered_thenRawHtmlHasNewestFirstDigestWithoutScript() throws Exception {
    // given: 웹 화면을 읽기만 하는 도구(자바스크립트 없음, 앞부분만 읽기)도 새 글을 보게
    var posts = new java.util.ArrayList<AssistantRoomService.PostView>();
    for (long id = 1; id <= 25; id++)
      posts.add(new AssistantRoomService.PostView(id, "원장", "OWNER", null, "글 본문 " + id, null, "2026-12-12T10:00+09:00"));
    var page = new AssistantRoomLinks.Page(ROOM, "퍼플렉시티", posts, true, "req", "nonce");

    // when
    var html = render(Map.of("page", page));
    String digest = html.select("#room-digest pre").first().wholeText();

    // then
    assertThat(html.select("script")).isEmpty();
    assertThat(digest).startsWith("#25 원장").contains("글 본문 25", "글 본문 6").doesNotContain("글 본문 5\n");
    assertThat(digest.indexOf("#25")).isLessThan(digest.indexOf("#24"));
    assertThat(html.select("#room-digest").first().elementSiblingIndex())
        .isLessThan(html.select("#assistant-instructions").first().elementSiblingIndex());
    assertThat(html.select("#assistant-instructions").text()).contains("reply in your chat");
  }

  @Test
  void givenOlderPostsRemain_whenLinkPageRendered_thenOneOlderLinkWithCursor() throws Exception {
    // given
    var post = new AssistantRoomService.PostView(554L, "뮤즈", "AI_LINK", null, "새 질문", null, "2026-12-14T09:00+09:00");
    var page = new AssistantRoomLinks.Page(ROOM, "피클", List.of(post), true, "req", "nonce", 505L, true);

    // when
    var html = render(Map.of("page", page));

    // then
    assertThat(html.select("a#older-posts")).hasSize(1);
    assertThat(html.select("a#older-posts").attr("href")).isEqualTo("?before=505");
    assertThat(html.select("#room-digest")).hasSize(1);
  }

  @Test
  void givenOlderPage_whenLinkPageRendered_thenDigestHiddenAndMarkedOlder() throws Exception {
    // given
    var post = new AssistantRoomService.PostView(300L, "원장", "OWNER", null, "옛 글", null, "2026-12-12T09:00+09:00");
    var page = new AssistantRoomLinks.Page(ROOM, "피클", List.of(post), true, "req", "nonce", null, false);

    // when
    var html = render(Map.of("page", page));

    // then
    assertThat(html.select("#room-digest")).isEmpty();
    assertThat(html.select("a#older-posts")).isEmpty();
    assertThat(html.select(".meta").text()).contains("이전 글 1개");
  }

  @Test
  void givenEmptyRoom_whenLinkPageRendered_thenDigestSaysNoPostsAndHowToStart() throws Exception {
    // given / when
    var html = render(Map.of("page", new AssistantRoomLinks.Page(ROOM, "퍼플렉시티", List.of(), true, "req", "nonce")));

    // then
    assertThat(html.select("#room-digest pre")).isEmpty();
    assertThat(html.select("#room-digest").text()).contains("아직 글이 없습니다", "맡을 수 있는 일");
  }
}
