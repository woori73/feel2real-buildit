package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * 예전에 F2R이 작업자 저장소에 넣었던 Claude 구독 토큰 secret({@value CodiWorkerConnection#CLAUDE_SECRET}) 한 번 치우기.
 *
 * <p>PR #1690·#1691은 원장이 붙여 넣은 Claude 토큰을 F2R이 GitHub secret으로 넣었다. 이제 F2R은 그 토큰을 다루지 않는다(원장 결정 2026-12-11).
 * 마이그레이션 V1214가 DB의 토큰을 지우면서, F2R이 마지막으로 그 secret을 넣은 시각만 이 표({@value #TABLE})에 남겼다.
 *
 * <ul>
 *   <li>GitHub의 secret 변경 시각이 F2R이 넣은 시각(+{@link #TOLERANCE}) 이하면 지금 값은 F2R이 넣은 값이다 → 지운다(DELETED).
 *       원장에게 「GitHub에 직접 다시 넣어 주세요」 한 줄을 보인다.</li>
 *   <li>그 뒤에 바뀌었으면 원장이 직접 넣은 값이다 → 건드리지 않는다(OWNER_KEPT).</li>
 *   <li>secret이 없으면 할 일 없음(ABSENT).</li>
 *   <li>확인할 수 없으면(GitHub 토큰 없음·Secrets 권한 없음·연결 실패) 자동으로 지우지 않고 원장에게 한 줄만 보인다.
 *       권한 문제(401·403·404)는 더 묻지 않고(UNKNOWN), 토큰 없음·일시 오류는 다음 확인 때 다시 본다(PENDING).</li>
 *   <li>F2R이 넣은 기록이 없으면 이 표에 줄이 없고 아무것도 하지 않는다.</li>
 * </ul>
 */
@Service
public class CodiWorkerLegacySecretCleanup {
  static final String TABLE = "codi_worker_legacy_claude_secret";
  static final String PENDING = "PENDING";
  static final String DELETED = "DELETED";
  static final String OWNER_KEPT = "OWNER_KEPT";
  static final String ABSENT = "ABSENT";
  static final String UNKNOWN = "UNKNOWN";
  /** GitHub의 updated_at과 F2R 기록 시각 사이의 여유(기록은 GitHub 응답 뒤 초 단위로 남았다). */
  static final Duration TOLERANCE = Duration.ofMinutes(2);
  static final String NOTE_DELETED = "예전에 F2R이 GitHub에 넣었던 Claude 토큰(" + CodiWorkerConnection.CLAUDE_SECRET
      + ")을 지웠습니다. GitHub 작업자 저장소 secret에 직접 다시 넣어 주세요.";
  static final String NOTE_UNKNOWN = "예전에 F2R이 GitHub 작업자 저장소에 넣은 Claude 토큰(" + CodiWorkerConnection.CLAUDE_SECRET
      + ")이 남아 있을 수 있습니다. GitHub에서 직접 지우고 새로 넣어 주세요.";
  private static final Logger LOG = LoggerFactory.getLogger(CodiWorkerLegacySecretCleanup.class);

  private final JdbcTemplate db;
  private final CodiWorkerConnection connection;
  private final ServiceKeys keys;
  private final GithubPrivateRepo github;
  private final Clock clock;

  @Autowired
  public CodiWorkerLegacySecretCleanup(JdbcTemplate db, CodiWorkerConnection connection, ServiceKeys keys,
      GithubPrivateRepo github) {
    this(db, connection, keys, github, Clock.system(KstTime.ZONE));
  }

  CodiWorkerLegacySecretCleanup(JdbcTemplate db, CodiWorkerConnection connection, ServiceKeys keys, GithubPrivateRepo github,
      Clock clock) {
    this.db = db;
    this.connection = connection;
    this.keys = keys;
    this.github = github;
    this.clock = clock;
  }

  /** 부팅 1분 뒤 한 번, 그 뒤 6시간마다. 끝난 상태(PENDING이 아님)면 아무것도 하지 않는다. */
  @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT6H")
  public void scheduled() {
    try {
      run();
    } catch (DataAccessException e) {
      LOG.warn("legacy claude secret cleanup skipped: {}", e.getClass().getSimpleName());
    }
  }

  /** 한 번 확인한다. 끝난 상태를 돌려준다(할 일이 없으면 null). */
  String run() {
    var rows = db.queryForList("SELECT f2r_synced_at,state FROM " + TABLE + " WHERE id=1");
    if (rows.isEmpty() || !PENDING.equals(rows.getFirst().get("state"))) return null;
    Instant f2rSynced = instant(rows.getFirst().get("f2r_synced_at"));
    String token = connection.anyGithubToken().orElseGet(keys::githubToken);
    if (token == null || token.isBlank()) return finish(PENDING, NOTE_UNKNOWN);
    String repo = connection.repo();
    String name = CodiWorkerConnection.CLAUDE_SECRET;
    try {
      Instant updated = github.secretUpdatedAt(repo, name, token);
      if (updated == null) return finish(ABSENT, null);
      if (f2rSynced == null) return finish(UNKNOWN, NOTE_UNKNOWN);
      if (updated.isAfter(f2rSynced.plus(TOLERANCE))) return finish(OWNER_KEPT, null);
      github.deleteSecret(repo, name, token);
      return finish(DELETED, NOTE_DELETED);
    } catch (GithubPrivateRepo.Failure f) {
      boolean retry = GithubPrivateRepo.REASON_UNREACHABLE.equals(f.getMessage());
      return finish(retry ? PENDING : UNKNOWN, NOTE_UNKNOWN);
    }
  }

  /** 시험 실행이 성공하면(원장이 GitHub에 새 토큰을 넣었다) 「지웠습니다」 안내를 거둔다. */
  static void clearDeletedNote(JdbcTemplate db) {
    try {
      db.update("UPDATE " + TABLE + " SET note=NULL WHERE id=1 AND state=?", DELETED);
    } catch (DataAccessException ignored) {
      // 표가 없으면(테스트·이전 스키마) 할 일 없음.
    }
  }

  private String finish(String state, String note) {
    db.update("UPDATE " + TABLE + " SET state=?, note=?, checked_at=? WHERE id=1", state, note,
        Timestamp.valueOf(LocalDateTime.now(clock).withNano(0)));
    LOG.info("codi-metric worker_legacy_claude_secret state={}", state);
    return state;
  }

  /** DB 시각은 서버가 KST 벽시계로 남겼다. */
  private static Instant instant(Object at) {
    if (at instanceof Timestamp t) return t.toLocalDateTime().atZone(KstTime.ZONE).toInstant();
    if (at instanceof LocalDateTime l) return l.atZone(KstTime.ZONE).toInstant();
    return null;
  }

  /** 테스트·화면용: 지금 상태 한 줄. */
  Map<String, Object> current() {
    var rows = db.queryForList("SELECT state,note FROM " + TABLE + " WHERE id=1");
    return rows.isEmpty() ? null : rows.getFirst();
  }
}
