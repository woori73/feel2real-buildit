package f2r.tutor_solution.private_tutor_solution_back.domain.channel.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.config.ChannelProperties;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelAccount;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPlatform;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPost;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelPostRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.youtube.YouTubeApi;
import f2r.tutor_solution.private_tutor_solution_back.domain.sns.instagram.InstagramApi;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 승인된 영상을 올린다. 유튜브: videos.insert 한 번에 끝. 인스타: 릴스 컨테이너 → (인스타가 영상 처리) → media_publish를
 * 매분 한 단계씩 진행한다. 실패하면 한 번만 다시 시도하고(무한 재시도 금지), 그다음은 FAILED에 사유를 남긴다.
 */
@Service
public class ChannelPublisher {

  private static final Logger log = LoggerFactory.getLogger(ChannelPublisher.class);
  static final int MAX_ATTEMPTS = 2;
  /** 인스타 영상 처리 대기 한도. */
  static final int IG_PROCESSING_MINUTES = 30;

  private final ChannelPostRepository posts;
  private final ChannelAccountService accounts;
  private final ChannelLectureBridge lectures;
  private final YouTubeApi youtube;
  private final InstagramApi instagram;
  private final ChannelProperties properties;
  private final Clock clock;

  @Autowired
  public ChannelPublisher(ChannelPostRepository posts, ChannelAccountService accounts, ChannelLectureBridge lectures,
      YouTubeApi youtube, InstagramApi instagram, ChannelProperties properties) {
    this(posts, accounts, lectures, youtube, instagram, properties,
        Clock.system(f2r.tutor_solution.private_tutor_solution_back.config.KstTime.ZONE));
  }

  ChannelPublisher(ChannelPostRepository posts, ChannelAccountService accounts, ChannelLectureBridge lectures,
      YouTubeApi youtube, InstagramApi instagram, ChannelProperties properties, Clock clock) {
    this.posts = posts;
    this.accounts = accounts;
    this.lectures = lectures;
    this.youtube = youtube;
    this.instagram = instagram;
    this.properties = properties;
    this.clock = clock;
  }

  /** 한 단계 진행. 반환: 바뀐 게시물. */
  public ChannelPost advance(ChannelPost post) {
    if (post.getStatus() != ChannelPost.Status.APPROVED && post.getStatus() != ChannelPost.Status.PUBLISHING) return post;
    try {
      ChannelAccount account = accounts.requireConnected(post.getOwnerUserId(), post.getPlatform());
      String token = accounts.accessToken(account);
      if (post.getPlatform() == ChannelPlatform.YOUTUBE) return uploadYouTube(post, token);
      return post.getStatus() == ChannelPost.Status.APPROVED ? startReels(post, account, token) : finishReels(post, account, token);
    } catch (RuntimeException e) {
      String reason = e instanceof YouTubeApi.YouTubeApiException || e instanceof InstagramApi.InstagramApiException
          || e instanceof IllegalStateException || e instanceof IllegalArgumentException ? e.getMessage() : "발행 중 오류";
      log.warn("[channel] 발행 실패 post={} platform={}: {}", post.getId(), post.getPlatform(), reason);
      post.setPublishAttempts(post.getPublishAttempts() + 1);
      if (post.getPublishAttempts() >= MAX_ATTEMPTS) {
        post.fail("발행 실패(" + post.getPublishAttempts() + "회): " + reason);
      } else {
        post.setStatus(ChannelPost.Status.APPROVED); // 다음 분에 한 번 더(인스타는 컨테이너부터 다시)
        post.setContainerId(null);
        post.setFailReason(reason);
      }
      return posts.save(post);
    }
  }

  private ChannelPost uploadYouTube(ChannelPost post, String token) {
    requireVideo(post);
    String videoId;
    try (var video = lectures.open(post.getOwnerUserId(), post.getVideoFileId())) {
      videoId = youtube.uploadVideo(token, youtubeTitle(post), withHashtags(post), tags(post),
          properties.getYoutube().getPrivacyStatus(), video.stream(), video.size());
    } catch (java.io.IOException e) {
      throw new IllegalStateException("완성 인강 파일을 열 수 없습니다.");
    }
    post.setExternalId(videoId);
    post.setExternalUrl("https://www.youtube.com/watch?v=" + videoId);
    return published(post);
  }

  private ChannelPost startReels(ChannelPost post, ChannelAccount account, String token) {
    requireVideo(post);
    String container = instagram.createReelsContainer(account.getExternalId(), token,
        properties.mediaUrl(post.getMediaToken()), withHashtags(post));
    post.setContainerId(container);
    post.setStatus(ChannelPost.Status.PUBLISHING);
    return posts.save(post);
  }

  private ChannelPost finishReels(ChannelPost post, ChannelAccount account, String token) {
    String status = instagram.containerStatus(post.getContainerId(), token);
    if ("ERROR".equals(status) || "EXPIRED".equals(status)) {
      throw new IllegalStateException("인스타그램이 영상을 처리하지 못했습니다(" + status + ").");
    }
    if (!"FINISHED".equals(status) && !"PUBLISHED".equals(status)) {
      LocalDateTime since = post.getApprovedAt() == null ? now() : post.getApprovedAt();
      if (since.plusMinutes(IG_PROCESSING_MINUTES).isBefore(now())) {
        throw new IllegalStateException("인스타그램 영상 처리가 " + IG_PROCESSING_MINUTES + "분 안에 끝나지 않았습니다.");
      }
      return post; // 다음 분에 다시 확인
    }
    String mediaId = instagram.publish(account.getExternalId(), token, post.getContainerId());
    post.setExternalId(mediaId);
    try {
      post.setExternalUrl(instagram.mediaStats(mediaId, token).permalink());
    } catch (RuntimeException e) {
      // 주소는 다음 통계 갱신 때 채운다.
    }
    return published(post);
  }

  private ChannelPost published(ChannelPost post) {
    post.setStatus(ChannelPost.Status.PUBLISHED);
    post.setPublishedAt(now());
    post.setFailReason(null);
    post.setMediaToken(null); // 공개 영상 주소 닫기
    return posts.save(post);
  }

  private static void requireVideo(ChannelPost post) {
    if (post.getVideoFileId() == null) throw new IllegalStateException("완성 인강 영상이 없습니다.");
  }

  static String youtubeTitle(ChannelPost post) {
    String t = post.getTitle() == null ? "" : post.getTitle();
    return t.length() > 100 ? t.substring(0, 100) : t;
  }

  /** 본문 + 빈 줄 + #태그들. */
  static String withHashtags(ChannelPost post) {
    String body = post.getDescription() == null ? "" : post.getDescription().strip();
    List<String> tags = tags(post);
    if (tags.isEmpty()) return body;
    return body + "\n\n" + String.join(" ", tags.stream().map(t -> "#" + t).toList());
  }

  static List<String> tags(ChannelPost post) {
    if (post.getHashtags() == null || post.getHashtags().isBlank()) return List.of();
    return Arrays.stream(post.getHashtags().split("[\\s,]+")).map(t -> t.replace("#", "")).filter(t -> !t.isBlank()).toList();
  }

  private LocalDateTime now() {
    return LocalDateTime.now(clock).withNano(0);
  }
}
