package f2r.tutor_solution.private_tutor_solution_back.domain.channel.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPlatform;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPost;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelSchedule;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelPostRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelScheduleRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.FactoryFiles;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 예약 → 영상 → 미리보기 카드 → 「올려」 흐름.
 * <ol>
 *   <li>runDue: 요일·시각이 된 예약을 하루 한 번 실행 → Claude가 이번 회차 주제·제목·설명·해시태그·콘티 초안 → 인강 작업 요청.
 *   <li>syncLectures: 인강이 완성되면 게시물을 REVIEW(미리보기 카드)로. 자동 발행을 켠 예약만 바로 APPROVED.
 *   <li>approve: 원장이 카드를 보고 「올려」 → APPROVED → ChannelPublisher가 올린다.
 * </ol>
 */
@Service
public class ChannelPipeline {

  private static final Logger log = LoggerFactory.getLogger(ChannelPipeline.class);
  static final int CATCH_UP_HOURS = 3;
  static final Set<ChannelPost.Status> ACTIVE_PUBLISH = EnumSet.of(ChannelPost.Status.APPROVED, ChannelPost.Status.PUBLISHING);

  private final ChannelScheduleRepository schedules;
  private final ChannelPostRepository posts;
  private final ChannelCopyWriter copy;
  private final ChannelLectureBridge lectures;
  private final ChannelPublisher publisher;
  private final ChannelAccountService accounts;
  private final TransactionTemplate tx;
  private final Clock clock;
  private final SecureRandom random = new SecureRandom();

  @Autowired
  public ChannelPipeline(ChannelScheduleRepository schedules, ChannelPostRepository posts, ChannelCopyWriter copy,
      ChannelLectureBridge lectures, ChannelPublisher publisher, ChannelAccountService accounts, TransactionTemplate tx) {
    this(schedules, posts, copy, lectures, publisher, accounts, tx,
        Clock.system(f2r.tutor_solution.private_tutor_solution_back.config.KstTime.ZONE));
  }

  ChannelPipeline(ChannelScheduleRepository schedules, ChannelPostRepository posts, ChannelCopyWriter copy,
      ChannelLectureBridge lectures, ChannelPublisher publisher, ChannelAccountService accounts, TransactionTemplate tx,
      Clock clock) {
    this.schedules = schedules;
    this.posts = posts;
    this.copy = copy;
    this.lectures = lectures;
    this.publisher = publisher;
    this.accounts = accounts;
    this.tx = tx;
    this.clock = clock;
  }

  // ---- 1. 예약 실행 ----

  public int runDue(LocalDateTime now) {
    int ran = 0;
    for (ChannelSchedule s : schedules.findByEnabledTrue()) {
      if (!isDue(s, now)) continue;
      Integer claimed = tx.execute(st -> schedules.claimRun(s.getId(), now.toLocalDate()));
      if (claimed == null || claimed != 1) continue;
      try {
        startRun(s, now.toLocalDate());
        ran++;
      } catch (RuntimeException e) {
        log.warn("[channel] 예약 {} 실행 오류: {}", s.getId(), e.getClass().getSimpleName());
      }
    }
    return ran;
  }

  static boolean isDue(ChannelSchedule s, LocalDateTime now) {
    if (!s.isEnabled()) return false;
    LocalDate today = now.toLocalDate();
    if (s.getLastRunOn() != null && !s.getLastRunOn().isBefore(today)) return false;
    if (!s.isScheduledOn(today)) return false;
    LocalTime t = now.toLocalTime();
    LocalTime start = s.getRunTime();
    LocalTime end = start.plusHours(CATCH_UP_HOURS);
    if (end.isBefore(start)) end = LocalTime.MAX;
    return !t.isBefore(start) && t.isBefore(end);
  }

  /** 「지금 한 번」 — 예약 시각과 별도로 오늘 회차를 바로 만든다(같은 날 두 번이면 있는 것을 돌려준다). */
  public List<ChannelPost> runNow(Long ownerId, ChannelSchedule schedule) {
    if (!schedule.getOwnerUserId().equals(ownerId)) throw new IllegalArgumentException("예약을 찾을 수 없습니다.");
    return startRun(schedule, LocalDate.now(clock));
  }

  /** 한 회차: 문구·콘티 초안 → 인강 요청 → 채널별 게시물(PREPARING). */
  public List<ChannelPost> startRun(ChannelSchedule s, LocalDate date) {
    List<ChannelPost> existing = posts.findTop20ByScheduleIdOrderByIdDesc(s.getId()).stream()
        .filter(p -> date.equals(p.getPlannedOn())).toList();
    if (!existing.isEmpty()) return existing;
    ChannelCopyWriter.Copy c = copy.draft(s, recentTopics(s));
    String jobId = null;
    String note = c.note();
    try {
      // 화면 형식(쇼츠는 세로 9:16)은 concept에 적어 렌더 작업자가 따른다. 렌더 방식은 인강 기본값(칠판·모션 그래픽).
      Map<String, Object> job = lectures.start(s.getOwnerUserId(), "channel-" + s.getId() + "-" + date,
          concept(s, c), s.getLengthSec(), "CHALK", c.scenes());
      jobId = String.valueOf(job.get("jobId"));
      if (!Boolean.TRUE.equals(job.get("approved"))) {
        note = join(note, "인강 콘티가 비어 있습니다. 코디에게 「채널 인강 콘티 채워 줘」라고 하시면 이어서 만듭니다.");
      }
    } catch (RuntimeException e) {
      note = join(note, "인강 요청 실패: " + e.getMessage());
    }
    List<ChannelPost> out = new ArrayList<>();
    for (ChannelPlatform platform : s.platformSet()) {
      ChannelPost p = ChannelPost.of(s.getOwnerUserId(), s.getId(), platform, date);
      p.setEpisodeTopic(ChannelCopyWriter.clip(c.episodeTopic(), 300));
      applyCopy(p, c);
      p.setLectureJobId(jobId);
      p.setNote(note == null ? null : ChannelCopyWriter.clip(note, 500));
      if (jobId == null) p.fail(note);
      out.add(posts.save(p));
    }
    return out;
  }

  static String concept(ChannelSchedule s, ChannelCopyWriter.Copy c) {
    String kind = s.getFormat() == ChannelSchedule.Format.SHORTS ? "세로 9:16 쇼츠" : "인강";
    return "[채널 " + kind + "] " + c.episodeTopic() + " — 채널 주제: " + s.getTopic();
  }

  private List<String> recentTopics(ChannelSchedule s) {
    Set<String> out = new LinkedHashSet<>();
    for (ChannelPost p : posts.findTop20ByScheduleIdOrderByIdDesc(s.getId())) {
      if (p.getEpisodeTopic() != null) out.add(p.getEpisodeTopic());
    }
    return new ArrayList<>(out);
  }

  private static void applyCopy(ChannelPost p, ChannelCopyWriter.Copy c) {
    p.setTitle(ChannelCopyWriter.clip(c.title(), 150));
    p.setDescription(c.description());
    p.setHashtags(String.join(" ", c.hashtags()));
    p.setCopySource(c.source());
  }

  // ---- 2. 인강 완성 확인 ----

  public int syncLectures() {
    int changed = 0;
    Map<String, ChannelLectureBridge.LectureState> cache = new LinkedHashMap<>();
    for (ChannelPost p : posts.findByStatusIn(List.of(ChannelPost.Status.PREPARING))) {
      if (p.getLectureJobId() == null) continue;
      try {
        var st = cache.computeIfAbsent(p.getLectureJobId(), id -> lectures.state(p.getOwnerUserId(), id));
        if (applyLecture(p, st)) changed++;
      } catch (RuntimeException e) {
        log.warn("[channel] 인강 상태 확인 실패 post={}: {}", p.getId(), e.getClass().getSimpleName());
      }
    }
    return changed;
  }

  boolean applyLecture(ChannelPost p, ChannelLectureBridge.LectureState st) {
    if (st.dead()) {
      p.fail("인강 제작이 끝나지 못했습니다(" + st.status() + ")" + (st.error() == null ? "" : ": " + st.error()));
      posts.save(p);
      return true;
    }
    if (!st.completed() || st.fileId() == null) return false;
    p.setVideoFileId(st.fileId());
    p.setMediaToken(newMediaToken());
    p.setStatus(ChannelPost.Status.REVIEW);
    if (p.getScheduleId() != null && schedules.findById(p.getScheduleId()).map(ChannelSchedule::isAutoPublish).orElse(false)) {
      p.setStatus(ChannelPost.Status.APPROVED);
      p.setApprovedAt(LocalDateTime.now(clock).withNano(0));
      p.setNote(ChannelCopyWriter.clip(join(p.getNote(), "자동 발행 설정에 따라 승인 없이 올립니다."), 500));
    }
    posts.save(p);
    return true;
  }

  /** 이미 완성된 인강을 이 게시물 영상으로 붙인다(시연·재사용). */
  public ChannelPost attachLecture(Long ownerId, Long postId, String lectureJobId) {
    ChannelPost p = requireOwn(ownerId, postId);
    if (!ChannelPost.EDITABLE.contains(p.getStatus())) throw new IllegalStateException("올리기 전 게시물만 영상을 바꿀 수 있습니다.");
    var st = lectures.state(ownerId, lectureJobId);
    if (!st.completed() || st.fileId() == null) throw new IllegalStateException("완성된 인강만 붙일 수 있습니다(현재: " + st.status() + ").");
    p.setLectureJobId(lectureJobId);
    p.setStatus(ChannelPost.Status.PREPARING);
    p.setFailReason(null);
    p.setPublishAttempts(0);
    applyLecture(p, st);
    return requireOwn(ownerId, postId);
  }

  // ---- 3. 검토·승인·발행 ----

  public List<ChannelPost> list(Long ownerId, ChannelPost.Status status) {
    return status == null ? posts.findTop50ByOwnerUserIdOrderByIdDesc(ownerId)
        : posts.findTop50ByOwnerUserIdAndStatusOrderByIdDesc(ownerId, status);
  }

  public ChannelPost requireOwn(Long ownerId, Long postId) {
    ChannelPost p = posts.findById(postId).orElse(null);
    if (p == null || !p.getOwnerUserId().equals(ownerId)) throw new IllegalArgumentException("게시물을 찾을 수 없습니다.");
    return p;
  }

  /** 미리보기 카드(코디 화면·도구 공통). 영상은 로그인한 원장만 여는 F2R 주소. */
  public Map<String, Object> card(ChannelPost p) {
    Map<String, Object> v = new LinkedHashMap<>();
    v.put("id", p.getId());
    v.put("platform", p.getPlatform().name());
    v.put("platformLabel", p.getPlatform().label());
    v.put("status", p.getStatus().name());
    v.put("plannedOn", p.getPlannedOn() == null ? null : p.getPlannedOn().toString());
    v.put("episodeTopic", p.getEpisodeTopic());
    v.put("title", p.getTitle());
    v.put("description", p.getDescription());
    v.put("hashtags", ChannelPublisher.tags(p));
    v.put("copySource", p.getCopySource() == null ? null : p.getCopySource().name());
    v.put("lectureJobId", p.getLectureJobId());
    v.put("videoUrl", p.getVideoFileId() == null ? null : FactoryFiles.DOWNLOAD_PATH + p.getVideoFileId());
    v.put("note", p.getNote());
    v.put("failReason", p.getFailReason());
    v.put("externalUrl", p.getExternalUrl());
    if (p.getStatsAt() != null) {
      v.put("stats", Map.of("views", nz(p.getViews()), "likes", nz(p.getLikes()), "comments", nz(p.getComments()),
          "at", p.getStatsAt().toString()));
    }
    if (p.getStatus() == ChannelPost.Status.REVIEW || p.getStatus() == ChannelPost.Status.FAILED) {
      v.put("confirmToken", confirmToken(p));
    }
    return v;
  }

  /**
   * 원장 「올려」. confirmToken 없이 부르면 카드만 돌려준다(상태 그대로). 카드를 본 뒤 같은 토큰으로 부르면 APPROVED.
   * 문구나 영상이 그사이 바뀌면 토큰이 달라져 다시 확인해야 한다. FAILED는 다시 시도로 쓴다.
   */
  public Map<String, Object> approve(Long ownerId, Long postId, String confirmToken) {
    ChannelPost p = requireOwn(ownerId, postId);
    if (p.getStatus() != ChannelPost.Status.REVIEW && p.getStatus() != ChannelPost.Status.FAILED) {
      throw new IllegalStateException("미리보기(검토 대기) 상태의 게시물만 올릴 수 있습니다(현재: " + p.getStatus() + ").");
    }
    if (p.getVideoFileId() == null) throw new IllegalStateException("아직 영상이 없습니다. 인강이 완성되면 다시 알려 드립니다.");
    if (confirmToken == null || confirmToken.isBlank()) {
      Map<String, Object> out = card(p);
      out.put("needsConfirm", true);
      out.put("message", p.getPlatform().label() + "에 이대로 올릴까요? 「올려」라고 하시면 같은 confirmToken으로 다시 부릅니다.");
      return out;
    }
    if (!confirmToken.equals(confirmToken(p))) {
      throw new IllegalStateException("카드를 본 뒤 내용이 바뀌었습니다. 새 카드를 확인해 주세요.");
    }
    accounts.requireConnected(ownerId, p.getPlatform());
    p.setStatus(ChannelPost.Status.APPROVED);
    p.setApprovedAt(LocalDateTime.now(clock).withNano(0));
    p.setPublishAttempts(0);
    p.setFailReason(null);
    p.setContainerId(null);
    if (p.getMediaToken() == null) p.setMediaToken(newMediaToken());
    posts.save(p);
    Map<String, Object> out = card(p);
    out.put("message", p.getPlatform().label() + "에 올리는 중입니다. 1~2분 안에 결과를 알려 드립니다.");
    return out;
  }

  /** 제목·설명·해시태그 고치기(올리기 전만). 검사를 통과해야 바꾼다. */
  public ChannelPost edit(Long ownerId, Long postId, String title, String description, String hashtags) {
    ChannelPost p = requireOwn(ownerId, postId);
    if (!ChannelPost.EDITABLE.contains(p.getStatus())) throw new IllegalStateException("올리기 전 게시물만 고칠 수 있습니다.");
    String newTitle = title == null ? p.getTitle() : title.strip();
    String newDescription = description == null ? p.getDescription() : description.strip();
    if (newTitle == null || newTitle.isEmpty() || newTitle.length() > 100) throw new IllegalArgumentException("제목은 1~100자입니다.");
    if (newDescription != null && newDescription.length() > 2000) throw new IllegalArgumentException("설명은 2,000자 이하입니다.");
    ChannelCopyWriter.validate(newTitle + "\n" + (newDescription == null ? "" : newDescription));
    p.setTitle(newTitle);
    p.setDescription(newDescription);
    if (hashtags != null) p.setHashtags(String.join(" ", ChannelCopyWriter.hashtags(List.of(hashtags.split("[\\s,]+")), null)));
    p.setCopySource(ChannelPost.CopySource.EDITED);
    return posts.save(p);
  }

  public ChannelPost discard(Long ownerId, Long postId) {
    ChannelPost p = requireOwn(ownerId, postId);
    if (!ChannelPost.EDITABLE.contains(p.getStatus())) throw new IllegalStateException("올리기 전 게시물만 버릴 수 있습니다.");
    p.setStatus(ChannelPost.Status.DISCARDED);
    p.setMediaToken(null);
    return posts.save(p);
  }

  public int publishApproved() {
    int n = 0;
    for (ChannelPost p : posts.findByStatusIn(ACTIVE_PUBLISH)) {
      publisher.advance(p);
      n++;
    }
    return n;
  }

  static String confirmToken(ChannelPost p) {
    String raw = String.join("|", String.valueOf(p.getId()), String.valueOf(p.getVideoFileId()), String.valueOf(p.getTitle()),
        String.valueOf(p.getDescription()), String.valueOf(p.getHashtags()));
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8))).substring(0, 24);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private String newMediaToken() {
    byte[] b = new byte[24];
    random.nextBytes(b);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
  }

  private static long nz(Long v) {
    return v == null ? 0 : v;
  }

  private static String join(String a, String b) {
    if (a == null || a.isBlank()) return b;
    return a + " " + b;
  }
}
