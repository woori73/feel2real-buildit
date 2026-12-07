package f2r.tutor_solution.private_tutor_solution_back.domain.channel.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelAccount;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelCommentReply;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPlatform;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPost;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelReport;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelCommentReplyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelPostRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelReportRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.youtube.YouTubeApi;
import f2r.tutor_solution.private_tutor_solution_back.domain.sns.instagram.InstagramApi;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * 관리: 올린 영상의 조회수·좋아요·댓글을 모아 주 1회 보고를 만들고, 새 댓글에는 답글 초안을 만든다.
 * 답글은 원장이 카드를 보고 승인해야 게시한다. 댓글 작성자 이름은 받지도 저장하지도 않는다.
 */
@Service
public class ChannelInsightsService {

  private static final Logger log = LoggerFactory.getLogger(ChannelInsightsService.class);
  private static final JsonMapper JSON = JsonMapper.builder().build();
  /** 통계를 다시 모으는 기간(게시 후). */
  static final int STATS_DAYS = 60;
  static final int COMMENTS_PER_POST = 20;

  private final ChannelPostRepository posts;
  private final ChannelCommentReplyRepository replies;
  private final ChannelReportRepository reports;
  private final ChannelAccountService accounts;
  private final ChannelCopyWriter copy;
  private final YouTubeApi youtube;
  private final InstagramApi instagram;
  private final Clock clock;

  @Autowired
  public ChannelInsightsService(ChannelPostRepository posts, ChannelCommentReplyRepository replies,
      ChannelReportRepository reports, ChannelAccountService accounts, ChannelCopyWriter copy, YouTubeApi youtube,
      InstagramApi instagram) {
    this(posts, replies, reports, accounts, copy, youtube, instagram,
        Clock.system(f2r.tutor_solution.private_tutor_solution_back.config.KstTime.ZONE));
  }

  ChannelInsightsService(ChannelPostRepository posts, ChannelCommentReplyRepository replies, ChannelReportRepository reports,
      ChannelAccountService accounts, ChannelCopyWriter copy, YouTubeApi youtube, InstagramApi instagram, Clock clock) {
    this.posts = posts;
    this.replies = replies;
    this.reports = reports;
    this.accounts = accounts;
    this.copy = copy;
    this.youtube = youtube;
    this.instagram = instagram;
    this.clock = clock;
  }

  /** 매주(월) 한 번: 모든 주인의 통계 갱신 → 답글 초안 → 보고서. */
  public int weeklyAll() {
    Set<Long> owners = new TreeSet<>();
    for (ChannelPost p : recentPublished()) owners.add(p.getOwnerUserId());
    for (Long owner : owners) {
      try {
        refresh(owner);
      } catch (RuntimeException e) {
        log.warn("[channel] 주간 보고 실패 owner={}: {}", owner, e.getClass().getSimpleName());
      }
    }
    return owners.size();
  }

  /** 한 주인: 통계·댓글 갱신 후 이번 주 보고서(같은 주면 덮어씀). */
  public ChannelReport refresh(Long ownerId) {
    List<ChannelPost> mine = recentPublished().stream().filter(p -> p.getOwnerUserId().equals(ownerId)).toList();
    for (ChannelPost p : mine) {
      try {
        ChannelAccount a = accounts.requireConnected(ownerId, p.getPlatform());
        String token = accounts.accessToken(a);
        collectStats(p, token);
        draftReplies(p, token);
      } catch (RuntimeException e) {
        log.warn("[channel] 통계 수집 실패 post={}: {}", p.getId(), e.getClass().getSimpleName());
      }
    }
    return report(ownerId, mine);
  }

  void collectStats(ChannelPost p, String token) {
    if (p.getPlatform() == ChannelPlatform.YOUTUBE) {
      YouTubeApi.Stats s = youtube.videoStats(token, p.getExternalId());
      p.setViews(s.views());
      p.setLikes(s.likes());
      p.setComments(s.comments());
    } else {
      InstagramApi.MediaStats s = instagram.mediaStats(p.getExternalId(), token);
      p.setViews(s.views());
      p.setLikes(s.likes());
      p.setComments(s.comments());
      if (p.getExternalUrl() == null && s.permalink() != null) p.setExternalUrl(s.permalink());
    }
    p.setStatsAt(now());
    posts.save(p);
  }

  int draftReplies(ChannelPost p, String token) {
    List<Comment> comments = new ArrayList<>();
    if (p.getPlatform() == ChannelPlatform.YOUTUBE) {
      youtube.recentComments(token, p.getExternalId(), COMMENTS_PER_POST).forEach(c -> comments.add(new Comment(c.id(), c.text())));
    } else {
      instagram.comments(p.getExternalId(), token, COMMENTS_PER_POST).forEach(c -> comments.add(new Comment(c.id(), c.text())));
    }
    int made = 0;
    for (Comment c : comments) {
      if (c.id() == null || c.id().isBlank() || c.text() == null || c.text().isBlank()) continue;
      if (replies.existsByPostIdAndCommentId(p.getId(), c.id())) continue;
      ChannelCopyWriter.Reply r = copy.draftReply(c.text(), p.getEpisodeTopic());
      replies.save(ChannelCommentReply.draft(p, c.id(), c.text(), r.text(), r.source()));
      made++;
    }
    return made;
  }

  private record Comment(String id, String text) {}

  ChannelReport report(Long ownerId, List<ChannelPost> mine) {
    LocalDate weekStart = LocalDate.now(clock).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    LocalDateTime lastWeekStart = weekStart.minusWeeks(1).atStartOfDay();
    Map<String, Object> json = new LinkedHashMap<>();
    StringBuilder text = new StringBuilder("지난주 채널 보고 (" + weekStart.minusWeeks(1) + " ~ " + weekStart.minusDays(1) + ")\n");
    for (ChannelPlatform platform : ChannelPlatform.values()) {
      List<ChannelPost> list = mine.stream().filter(p -> p.getPlatform() == platform).toList();
      long newPosts = list.stream().filter(p -> p.getPublishedAt() != null && !p.getPublishedAt().isBefore(lastWeekStart)
          && p.getPublishedAt().isBefore(weekStart.atStartOfDay())).count();
      long views = list.stream().mapToLong(p -> nz(p.getViews())).sum();
      long likes = list.stream().mapToLong(p -> nz(p.getLikes())).sum();
      long comments = list.stream().mapToLong(p -> nz(p.getComments())).sum();
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("newPosts", newPosts);
      row.put("videos", list.size());
      row.put("views", views);
      row.put("likes", likes);
      row.put("comments", comments);
      json.put(platform.name(), row);
      if (list.isEmpty()) continue;
      text.append("- ").append(platform.label()).append(": 새 영상 ").append(newPosts).append("편 · 최근 ")
          .append(STATS_DAYS).append("일 영상 ").append(list.size()).append("편 누적 조회 ").append(String.format("%,d", views))
          .append(" · 좋아요 ").append(String.format("%,d", likes)).append(" · 댓글 ").append(String.format("%,d", comments)).append('\n');
    }
    mine.stream().filter(p -> p.getViews() != null).max(Comparator.comparingLong(ChannelPost::getViews)).ifPresent(top -> {
      json.put("top", Map.of("postId", top.getId(), "title", String.valueOf(top.getTitle()), "views", top.getViews(),
          "platform", top.getPlatform().name()));
      text.append("- 가장 많이 본 영상: ").append(top.getTitle()).append(" (").append(top.getPlatform().label()).append(", 조회 ")
          .append(String.format("%,d", top.getViews())).append(")\n");
    });
    int pending = replies.findTop50ByOwnerUserIdAndStatusOrderByIdDesc(ownerId, ChannelCommentReply.Status.DRAFT).size();
    json.put("pendingReplies", pending);
    if (pending > 0) text.append("- 답글 초안 ").append(pending).append("개가 승인을 기다립니다.\n");
    if (mine.isEmpty()) text.append("- 최근 올린 영상이 없습니다.\n");
    ChannelReport r = reports.findByOwnerUserIdAndWeekStart(ownerId, weekStart)
        .orElseGet(() -> ChannelReport.of(ownerId, weekStart, "", "{}"));
    r.setSummaryText(text.toString().strip());
    r.setSummaryJson(JSON.writeValueAsString(json));
    return reports.save(r);
  }

  public static Map<String, Object> view(ChannelReport r) {
    Map<String, Object> v = new LinkedHashMap<>();
    v.put("weekStart", r.getWeekStart().toString());
    v.put("text", r.getSummaryText());
    v.put("summary", JSON.readValue(r.getSummaryJson(), Map.class));
    v.put("createdAt", r.getCreatedAt() == null ? null : r.getCreatedAt().toString());
    return v;
  }

  public java.util.Optional<ChannelReport> latest(Long ownerId) {
    return reports.findFirstByOwnerUserIdOrderByWeekStartDesc(ownerId);
  }

  // ---- 답글 초안 ----

  public List<ChannelCommentReply> drafts(Long ownerId) {
    return replies.findTop50ByOwnerUserIdAndStatusOrderByIdDesc(ownerId, ChannelCommentReply.Status.DRAFT);
  }

  public ChannelCommentReply requireOwnReply(Long ownerId, Long id) {
    ChannelCommentReply r = replies.findById(id).orElse(null);
    if (r == null || !r.getOwnerUserId().equals(ownerId)) throw new IllegalArgumentException("답글 초안을 찾을 수 없습니다.");
    return r;
  }

  public ChannelCommentReply editReply(Long ownerId, Long id, String text) {
    ChannelCommentReply r = requireOwnReply(ownerId, id);
    if (r.getStatus() != ChannelCommentReply.Status.DRAFT) throw new IllegalStateException("초안 상태의 답글만 고칠 수 있습니다.");
    String t = text == null ? "" : text.strip();
    if (t.isEmpty() || t.length() > 1000) throw new IllegalArgumentException("답글은 1~1,000자입니다.");
    ChannelCopyWriter.validate(t);
    r.setDraftReply(t);
    r.setDraftSource(ChannelPost.CopySource.EDITED);
    return replies.save(r);
  }

  /** 원장 승인 후 게시. confirmToken 없이 부르면 카드만 돌려준다. */
  public Map<String, Object> approveReply(Long ownerId, Long id, String confirmToken) {
    ChannelCommentReply r = requireOwnReply(ownerId, id);
    if (r.getStatus() != ChannelCommentReply.Status.DRAFT && r.getStatus() != ChannelCommentReply.Status.FAILED) {
      throw new IllegalStateException("초안 상태의 답글만 게시할 수 있습니다.");
    }
    if (confirmToken == null || confirmToken.isBlank()) {
      Map<String, Object> out = replyView(r);
      out.put("needsConfirm", true);
      out.put("message", "이 답글을 원장님 이름으로 게시할까요?");
      return out;
    }
    if (!confirmToken.equals(replyToken(r))) throw new IllegalStateException("답글이 바뀌었습니다. 새 카드를 확인해 주세요.");
    ChannelPost post = posts.findById(r.getPostId()).orElseThrow(() -> new IllegalStateException("영상을 찾을 수 없습니다."));
    try {
      String token = accounts.accessToken(accounts.requireConnected(ownerId, r.getPlatform()));
      String replyId = r.getPlatform() == ChannelPlatform.YOUTUBE
          ? youtube.reply(token, r.getCommentId(), r.getDraftReply())
          : instagram.replyToComment(r.getCommentId(), token, r.getDraftReply());
      r.setExternalReplyId(replyId);
      r.setStatus(ChannelCommentReply.Status.POSTED);
      r.setFailReason(null);
    } catch (RuntimeException e) {
      r.setStatus(ChannelCommentReply.Status.FAILED);
      r.setFailReason(ChannelCopyWriter.clip("게시 실패: " + e.getMessage(), 500));
    }
    replies.save(r);
    Map<String, Object> out = replyView(r);
    out.put("postTitle", post.getTitle());
    return out;
  }

  public ChannelCommentReply discardReply(Long ownerId, Long id) {
    ChannelCommentReply r = requireOwnReply(ownerId, id);
    if (r.getStatus() == ChannelCommentReply.Status.POSTED) throw new IllegalStateException("이미 게시한 답글입니다.");
    r.setStatus(ChannelCommentReply.Status.DISCARDED);
    return replies.save(r);
  }

  public Map<String, Object> replyView(ChannelCommentReply r) {
    Map<String, Object> v = new LinkedHashMap<>();
    v.put("id", r.getId());
    v.put("postId", r.getPostId());
    v.put("platform", r.getPlatform().name());
    v.put("comment", r.getCommentText());
    v.put("reply", r.getDraftReply());
    v.put("source", r.getDraftSource().name());
    v.put("status", r.getStatus().name());
    v.put("failReason", r.getFailReason());
    if (r.getStatus() == ChannelCommentReply.Status.DRAFT || r.getStatus() == ChannelCommentReply.Status.FAILED) {
      v.put("confirmToken", replyToken(r));
    }
    return v;
  }

  static String replyToken(ChannelCommentReply r) {
    String raw = r.getId() + "|" + r.getCommentId() + "|" + r.getDraftReply();
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8))).substring(0, 24);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private List<ChannelPost> recentPublished() {
    return posts.findByStatusAndPublishedAtAfter(ChannelPost.Status.PUBLISHED, now().minusDays(STATS_DAYS));
  }

  private LocalDateTime now() {
    return LocalDateTime.now(clock).withNano(0);
  }

  private static long nz(Long v) {
    return v == null ? 0 : v;
  }
}
