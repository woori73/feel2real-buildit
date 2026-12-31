package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * 비서 전용 글쓰기 링크 화면(/r/{token}, 로그인 없음). 웹 화면을 읽고 쓰는 비서가 쓰기 쉽게 글 목록과 글쓰기 칸 하나만 둔다.
 * 검색 제외·리퍼러 차단·캐시 금지. 사이트의 다른 메뉴로 가는 링크는 두지 않는다.
 * 글에 파일(종류 제한 없음, 하나 300MB, 20개)을 붙일 수 있다(V1219). 문서(한글·워드·PDF 등)는 이 방의 비서도 내려받고, 그 밖의 파일은 원장만 받는다.
 */
@Controller
@RequiredArgsConstructor
class AssistantRoomLinkPage {
  static final String VIEW = "assistant_room_link";
  private final AssistantRoomLinks links;

  @GetMapping("/r/{token}")
  String page(@PathVariable String token, @RequestParam(required = false) Long before, Model model,
      HttpServletResponse response) {
    headers(response);
    try {
      model.addAttribute("page", links.page(token, before));
      model.addAttribute("token", token);
    } catch (ResponseStatusException e) {
      response.setStatus(e.getStatusCode().value());
      model.addAttribute("missing", true);
    }
    return VIEW;
  }

  @PostMapping("/r/{token}")
  String post(@PathVariable String token, @RequestParam(required = false) String body,
      @RequestParam(required = false) String requestId, @RequestParam(required = false) String nonce,
      @RequestParam(name = "files", required = false) List<MultipartFile> files,
      Model model, HttpServletResponse response) {
    headers(response);
    try {
      var saved = links.post(token, requestId, nonce, body, files);
      return "redirect:/r/" + token + "?sent=1#post-" + saved.postId();
    } catch (ResponseStatusException e) {
      response.setStatus(e.getStatusCode().value());
      if (e.getStatusCode().value() == 404) {
        model.addAttribute("missing", true);
        return VIEW;
      }
      model.addAttribute("error", e.getReason());
      model.addAttribute("draft", body);
      try {
        model.addAttribute("page", links.page(token));
        model.addAttribute("token", token);
      } catch (ResponseStatusException gone) {
        model.addAttribute("missing", true);
      }
      return VIEW;
    }
  }

  /** 이 링크를 가진 비서가 그 방의 문서를 내려받는다. */
  @GetMapping("/r/{token}/files/{attachmentId}")
  void file(@PathVariable String token, @PathVariable long attachmentId,
      @RequestHeader(value = HttpHeaders.RANGE, required = false) String range, HttpServletResponse response) throws IOException {
    send(links.file(token, attachmentId), range, response);
  }

  /** 연결된 AI(MCP)가 assistant_room_read에서 받은 한 시간짜리 주소로 내려받는다. */
  @GetMapping("/r/file/{key}")
  void fileByKey(@PathVariable String key, @RequestHeader(value = HttpHeaders.RANGE, required = false) String range,
      HttpServletResponse response) throws IOException {
    send(links.fileByKey(key), range, response);
  }

  private void send(AssistantRoomAttachments.Stored file, String range, HttpServletResponse response) throws IOException {
    headers(response);
    AssistantRoomApi.send(links.attachments(), file, false, range, response);
  }

  static void headers(HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    response.setHeader("X-Robots-Tag", "noindex, nofollow");
    response.setHeader("Referrer-Policy", "no-referrer");
  }
}
