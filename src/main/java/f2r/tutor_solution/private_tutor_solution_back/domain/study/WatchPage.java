package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.ui.Model;

/** 고등 강의의 영상 한 편을 보는 화면({@code public/study/high_watch})과 그 파일 응답. */
final class WatchPage {
  /** 단추 하나. */
  public record Link(String name, String href) {}

  private WatchPage() {}

  /** {@code next}가 없으면 {@code null}. */
  static String show(Model model, String title, String video, String poster, List<Link> files, Link back, Link next) {
    model.addAttribute("title", title);
    model.addAttribute("video", video);
    model.addAttribute("poster", poster);
    model.addAttribute("files", files);
    model.addAttribute("back", back);
    model.addAttribute("next", next);
    return "public/study/high_watch";
  }

  /** 스프링이 Range 요청을 나눠 보내므로 휴대폰에서도 바로 재생되고 앞뒤로 옮길 수 있다. */
  static ResponseEntity<Resource> video(String path) {
    return video(new ClassPathResource(path));
  }

  static ResponseEntity<Resource> video(Resource file) {
    return ResponseEntity.ok().contentType(MediaType.valueOf("video/mp4"))
        .header(HttpHeaders.CACHE_CONTROL, "private, max-age=3600").body(file);
  }

  static ResponseEntity<Resource> pdf(String path, String name) {
    return pdf(new ClassPathResource(path), name);
  }

  static ResponseEntity<Resource> pdf(Resource file, String name) {
    return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
        .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
        .header(HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment().filename(name, StandardCharsets.UTF_8).build().toString())
        .body(file);
  }
}
