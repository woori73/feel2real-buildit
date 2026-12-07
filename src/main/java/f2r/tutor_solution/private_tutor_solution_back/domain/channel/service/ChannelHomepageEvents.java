package f2r.tutor_solution.private_tutor_solution_back.domain.channel.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelAccount;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPlatform;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPost;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelAccountRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelPostRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 홈페이지 게시 → 유튜브·인스타 함께 올리기(세션 D 연동, 계약은 docs/API.md 「홈페이지 게시 이벤트」).
 * 원장이 게시 화면에서 「인스타·유튜브에도 함께 올리기」를 켠 채 게시를 누른 것이 승인이다 → 영상이 있으면 채널별 APPROVED로 바로 발행.
 * 문구가 규칙(과장·근거 없는 수치)에 걸리면 REVIEW(미리보기 카드)로 멈춘다. 영상이 없는 글(상품·공지)은 이번 범위에서 건너뛰고 이유를 돌려준다.
 */
@Service
public class ChannelHomepageEvents {

  public enum Kind { LECTURE, CLASS_VIDEO, PRODUCT, NOTICE }

  /** D가 보내는 이벤트. lectureJobId(완성 인강) 또는 videoFileId(coord_job_files)가 있어야 SNS로 간다. */
  public record Published(String eventId, Kind kind, String title, String summary, String url, String lectureJobId,
      boolean crossPost, Set<ChannelPlatform> platforms) {}

  private final ChannelPostRepository posts;
  private final ChannelAccountRepository accounts;
  private final ChannelLectureBridge lectures;
  private final ChannelPipeline pipeline;
  private final Clock clock;

  @Autowired
  public ChannelHomepageEvents(ChannelPostRepository posts, ChannelAccountRepository accounts, ChannelLectureBridge lectures,
      ChannelPipeline pipeline) {
    this(posts, accounts, lectures, pipeline, Clock.system(f2r.tutor_solution.private_tutor_solution_back.config.KstTime.ZONE));
  }

  ChannelHomepageEvents(ChannelPostRepository posts, ChannelAccountRepository accounts, ChannelLectureBridge lectures,
      ChannelPipeline pipeline, Clock clock) {
    this.posts = posts;
    this.accounts = accounts;
    this.lectures = lectures;
    this.pipeline = pipeline;
    this.clock = clock;
  }

  /** 홈페이지 게시 화면의 체크 기본값: 연결된 채널이 하나라도 있으면 켜짐. */
  public Map<String, Object> crossPostDefault(Long ownerId) {
    List<String> connected = accounts.findByOwnerUserId(ownerId).stream().filter(ChannelAccount::connected)
        .map(a -> a.getPlatform().name()).toList();
    return Map.of("defaultOn", !connected.isEmpty(), "connected", connected,
        "label", "인스타·유튜브에도 함께 올리기");
  }

  public Map<String, Object> onPublished(Long ownerId, Published e) {
    if (e.eventId() == null || e.eventId().isBlank() || e.eventId().length() > 100) {
      throw new IllegalArgumentException("eventId(1~100자)가 필요합니다.");
    }
    if (e.kind() == null) throw new IllegalArgumentException("kind(LECTURE·CLASS_VIDEO·PRODUCT·NOTICE)가 필요합니다.");
    if (e.title() == null || e.title().isBlank()) throw new IllegalArgumentException("title이 필요합니다.");
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("eventId", e.eventId());
    List<ChannelPost> existing = posts.findBySourceEventIdAndOwnerUserId(e.eventId(), ownerId);
    if (!existing.isEmpty()) {
      out.put("duplicate", true);
      out.put("posts", existing.stream().map(pipeline::card).toList());
      return out;
    }
    List<Map<String, String>> skipped = new ArrayList<>();
    out.put("skipped", skipped);
    if (!e.crossPost()) {
      out.put("posts", List.of());
      return out;
    }
    if (e.kind() == Kind.PRODUCT || e.kind() == Kind.NOTICE || e.lectureJobId() == null) {
      skipped.add(Map.of("reason", "영상이 없는 글은 아직 SNS로 함께 올리지 않습니다(영상 게시물만 지원)."));
      out.put("posts", List.of());
      return out;
    }
    var st = lectures.state(ownerId, e.lectureJobId());
    if (!st.completed() || st.fileId() == null) throw new IllegalStateException("완성된 인강·수업 영상만 함께 올릴 수 있습니다.");
    Set<ChannelPlatform> wanted = e.platforms() == null || e.platforms().isEmpty()
        ? EnumSet.allOf(ChannelPlatform.class) : EnumSet.copyOf(e.platforms());
    String description = description(e);
    String reviewReason = null;
    try {
      ChannelCopyWriter.validate(e.title() + "\n" + description);
    } catch (IllegalStateException ex) {
      reviewReason = "문구 확인 필요: " + ex.getMessage();
    }
    List<ChannelPost> created = new ArrayList<>();
    for (ChannelPlatform platform : wanted) {
      ChannelAccount a = accounts.findByOwnerUserIdAndPlatform(ownerId, platform).orElse(null);
      if (a == null || !a.connected()) {
        skipped.add(Map.of("platform", platform.name(), "reason", platform.label() + " 계정이 연결되지 않았습니다."));
        continue;
      }
      ChannelPost p = ChannelPost.of(ownerId, null, platform, LocalDate.now(clock));
      p.setSourceEventId(e.eventId());
      p.setEpisodeTopic(ChannelCopyWriter.clip(e.title(), 300));
      p.setTitle(ChannelCopyWriter.clip(e.title().strip(), 100));
      p.setDescription(description);
      p.setHashtags(String.join(" ", ChannelCopyWriter.hashtags(List.of(), e.kind() == Kind.LECTURE
          ? f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelSchedule.Format.SHORTS : null)));
      p.setCopySource(ChannelPost.CopySource.TEMPLATE);
      p.setLectureJobId(e.lectureJobId());
      p.setVideoFileId(st.fileId());
      p.setMediaToken(java.util.UUID.randomUUID().toString().replace("-", "") + Long.toHexString(System.nanoTime()));
      if (reviewReason == null) {
        p.setStatus(ChannelPost.Status.APPROVED); // 홈페이지 게시 버튼 = 원장 승인
        p.setApprovedAt(LocalDateTime.now(clock).withNano(0));
        p.setNote("홈페이지 게시와 함께 올립니다.");
      } else {
        p.setStatus(ChannelPost.Status.REVIEW);
        p.setNote(reviewReason);
      }
      created.add(posts.save(p));
    }
    out.put("posts", created.stream().map(pipeline::card).toList());
    return out;
  }

  /** 채널 설명: 요약 + 홈페이지 링크(feel2real 주소만). */
  static String description(Published e) {
    StringBuilder sb = new StringBuilder();
    if (e.summary() != null && !e.summary().isBlank()) sb.append(ChannelCopyWriter.clip(e.summary().strip(), 1500));
    if (e.url() != null && e.url().matches("https://([a-z0-9-]+\\.)*feel2real\\.co\\.kr(/[^\\s]*)?")) {
      if (sb.length() > 0) sb.append("\n\n");
      sb.append("자세히 보기: ").append(e.url());
    }
    return sb.length() == 0 ? e.title().strip() : sb.toString();
  }
}
