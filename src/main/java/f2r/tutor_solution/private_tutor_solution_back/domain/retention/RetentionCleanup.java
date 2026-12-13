package f2r.tutor_solution.private_tutor_solution_back.domain.retention;

import f2r.tutor_solution.private_tutor_solution_back.infrastructure.storage.FileStorage;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.List;
import java.util.function.IntSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 기록 보관 기간(원장 승인 2026-12-13). 한 시간마다 기간이 지난 기록을 지운다.
 * <ul>
 *   <li>비서방 글(assistant_room_posts, RELAYED 포함) 1년 — 첨부 행은 CASCADE, 남은 저장소 파일도 지운다. 방은 남긴다.</li>
 *   <li>휴대폰 동작 기록(phone_portal_events) 90일.</li>
 *   <li>허용 AI 채널에 보낸 질문(phone_ai_channel_sends) 90일 — 행째 지운다(이 표를 세는 화면·감사가 없다).</li>
 *   <li>비서들에게 묻기(codi_ask_runs·codi_ask_answers) 글은 비서방 글과 같이 1년 뒤 비운다. 통계 칸(글 없음)은 계속 둔다.</li>
 * </ul>
 * MySQL 잠금을 짧게 하려고 batch-size 줄씩 나눠 지우고, 한 번 돌 때 표마다 max-batches 번까지만 지운다(나머지는 다음 시간).
 */
@Component
public class RetentionCleanup {
  private static final Logger log = LoggerFactory.getLogger(RetentionCleanup.class);

  /** 한 번 돌 때 표마다 지운 줄 수. */
  record Result(int assistantRoomPosts, int phonePortalEvents, int phoneAiChannelSends) {}

  private final RetentionStore store;
  private final FileStorage storage;
  private final InstantSource clock;
  private final Duration assistantRoomPostsKeep;
  private final Duration phonePortalEventsKeep;
  private final Duration phoneAiChannelSendsKeep;
  private final int batchSize;
  private final int maxBatches;

  @Autowired
  public RetentionCleanup(RetentionStore store, FileStorage storage,
      @Value("${buildit.retention.assistant-room-posts-days:365}") int assistantRoomPostsDays,
      @Value("${buildit.retention.phone-portal-events-days:90}") int phonePortalEventsDays,
      @Value("${buildit.retention.phone-ai-channel-sends-days:90}") int phoneAiChannelSendsDays,
      @Value("${buildit.retention.batch-size:1000}") int batchSize,
      @Value("${buildit.retention.max-batches:100}") int maxBatches) {
    this(store, storage, InstantSource.system(), assistantRoomPostsDays, phonePortalEventsDays, phoneAiChannelSendsDays,
        batchSize, maxBatches);
  }

  RetentionCleanup(RetentionStore store, FileStorage storage, InstantSource clock, int assistantRoomPostsDays,
      int phonePortalEventsDays, int phoneAiChannelSendsDays, int batchSize, int maxBatches) {
    if (assistantRoomPostsDays < 1 || phonePortalEventsDays < 1 || phoneAiChannelSendsDays < 1)
      throw new IllegalArgumentException("buildit.retention.*-days는 1 이상이어야 합니다.");
    if (batchSize < 1 || maxBatches < 1)
      throw new IllegalArgumentException("buildit.retention.batch-size·max-batches는 1 이상이어야 합니다.");
    this.store = store;
    this.storage = storage;
    this.clock = clock;
    this.assistantRoomPostsKeep = Duration.ofDays(assistantRoomPostsDays);
    this.phonePortalEventsKeep = Duration.ofDays(phonePortalEventsDays);
    this.phoneAiChannelSendsKeep = Duration.ofDays(phoneAiChannelSendsDays);
    this.batchSize = batchSize;
    this.maxBatches = maxBatches;
  }

  /** 이 시각보다 먼저 쓴 기록을 지운다. */
  static Instant cutoff(Instant now, Duration keep) {
    return now.minus(keep);
  }

  @Scheduled(fixedDelay = 3_600_000, initialDelay = 600_000)
  public void purgeScheduled() {
    purge();
  }

  Result purge() {
    Instant now = clock.instant();
    Instant postsCutoff = cutoff(now, assistantRoomPostsKeep);
    Instant eventsCutoff = cutoff(now, phonePortalEventsKeep);
    Instant sendsCutoff = cutoff(now, phoneAiChannelSendsKeep);
    var result = new Result(
        safely("assistant_room_posts", () -> drain(() -> deletePostBatch(postsCutoff))),
        safely("phone_portal_events", () -> drain(() -> store.deletePhonePortalEvents(eventsCutoff, batchSize))),
        safely("phone_ai_channel_sends", () -> drain(() -> store.deletePhoneAiChannelSends(sendsCutoff, batchSize))));
    int askTexts = safely("codi_ask_texts", () -> drain(() -> store.clearCodiAskTexts(postsCutoff, batchSize)));
    if (askTexts > 0) log.info("retention purge: codi_ask_texts={}", askTexts);
    if (result.assistantRoomPosts() + result.phonePortalEvents() + result.phoneAiChannelSends() > 0)
      log.info("retention purge: assistant_room_posts={} phone_portal_events={} phone_ai_channel_sends={}",
          result.assistantRoomPosts(), result.phonePortalEvents(), result.phoneAiChannelSends());
    return result;
  }

  /** batch가 batchSize보다 적게 지우면(남은 것이 없으면) 멈춘다. 많아도 maxBatches 번까지만. */
  int drain(IntSupplier batch) {
    int total = 0;
    for (int i = 0; i < maxBatches; i++) {
      int deleted = batch.getAsInt();
      total += deleted;
      if (deleted < batchSize) break;
    }
    return total;
  }

  private int deletePostBatch(Instant cutoff) {
    List<Long> ids = store.oldAssistantRoomPostIds(cutoff, batchSize);
    if (ids.isEmpty()) return 0;
    // 첨부 파일은 30일 뒤 AssistantRoomAttachments.purgeExpired가 먼저 지우지만, 그때 실패해 남은 파일도 함께 지운다.
    List<String> keys = store.attachmentStorageKeys(ids);
    store.deleteAssistantRoomPosts(ids);
    keys.forEach(key -> storage.deleteReported(key, "UNKNOWN"));
    return ids.size();
  }

  /** 한 표에서 실패해도 다른 표는 지운다. */
  private static int safely(String table, IntSupplier job) {
    try {
      return job.getAsInt();
    } catch (RuntimeException e) {
      log.warn("retention purge failed: {}", table, e);
      return 0;
    }
  }
}
