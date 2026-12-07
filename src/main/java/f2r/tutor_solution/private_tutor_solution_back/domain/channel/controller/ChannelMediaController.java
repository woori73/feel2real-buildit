package f2r.tutor_solution.private_tutor_solution_back.domain.channel.controller;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.config.ChannelProperties;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPost;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelPostRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.service.ChannelLectureBridge;
import java.io.IOException;
import java.util.Set;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 인스타 서버가 릴스 video_url로 가져가는 영상. 로그인 없이 열리지만 추측할 수 없는 토큰(24바이트) 주소이고,
 * 승인 뒤 발행 중인 게시물만 내준다(발행이 끝나면 토큰을 지워 닫힌다). 검색엔진 수집은 막는다.
 */
@RestController
public class ChannelMediaController {

  private static final Set<ChannelPost.Status> SERVABLE = Set.of(ChannelPost.Status.APPROVED, ChannelPost.Status.PUBLISHING);

  private final ChannelProperties properties;
  private final ChannelPostRepository posts;
  private final ChannelLectureBridge lectures;

  public ChannelMediaController(ChannelProperties properties, ChannelPostRepository posts, ChannelLectureBridge lectures) {
    this.properties = properties;
    this.posts = posts;
    this.lectures = lectures;
  }

  @GetMapping("/api/codi/channel/media/{token}.mp4")
  public ResponseEntity<InputStreamResource> video(@PathVariable String token) throws IOException {
    if (!properties.isEnabled() || !token.matches("[A-Za-z0-9_-]{16,64}")) return ResponseEntity.notFound().build();
    ChannelPost post = posts.findByMediaToken(token).orElse(null);
    if (post == null || !SERVABLE.contains(post.getStatus()) || post.getVideoFileId() == null) {
      return ResponseEntity.notFound().build();
    }
    var video = lectures.open(post.getOwnerUserId(), post.getVideoFileId());
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("video/mp4"))
        .contentLength(video.size())
        .cacheControl(CacheControl.noStore())
        .header("X-Robots-Tag", "noindex, nofollow")
        .body(new InputStreamResource(video.stream()));
  }
}
