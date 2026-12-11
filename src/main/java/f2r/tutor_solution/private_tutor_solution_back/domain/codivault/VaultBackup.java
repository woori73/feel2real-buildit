package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 금고 백업(비공개 작업자 저장소의 {@value #PATH}).
 *
 * <ul>
 *   <li>파일에는 DB에 이미 저장된 AES-256-GCM 암호문과 이름·메타만 담는다. 평문 값은 없고 마스터 키(CODI_VAULT_KEY)는 어느 저장소에도 없다.
 *   <li>열쇠·금고 항목이 바뀌면 올린다. 화면에서 바꾸면 바로, 그 밖의 금고 변경(웹사이트 로그인 등)은 1분 안에 같은 파일 내용을 비교해 올린다.
 *       내용이 같으면 커밋하지 않는다. 로그인 유지(SESSION)는 자주 바뀌고 90일이면 사라지므로 넣지 않는다.
 *   <li>공개 저장소에는 올리지 않는다({@link GithubPrivateRepo}가 저장소 private 값을 확인).
 *   <li>{@link ServiceKey}에 있는 열쇠만 넣고 되살린다. Claude 구독 토큰(CLAUDE_CODE_OAUTH_TOKEN)처럼 목록에 없는 이름은
 *       DB에 남아 있거나 예전 백업에 들어 있어도 백업·되살리기 모두에서 빠진다(F2R은 그 토큰을 보관하지 않는다).
 *   <li>「백업에서 되살리기」는 빈(또는 새) DB에 없는 줄만 넣는다. 이미 있는 줄은 덮어쓰지 않는다. 같은 마스터 키로 열리는지 먼저 확인한다.
 * </ul>
 */
@Service
public class VaultBackup {
  public static final String PATH = "vault/backup.enc";
  static final String FORMAT = "f2r-vault-backup";
  private static final Logger LOG = LoggerFactory.getLogger(VaultBackup.class);
  private static final JsonMapper JSON = JsonMapper.builder().build();
  static final List<String> ITEM_COLUMNS = List.of("id", "academy_id", "kind", "label", "hint", "expires_on", "key_version",
      "cipher_text", "created_by", "created_at", "field", "site", "expires_at", "updated_at", "site_code");
  static final List<String> KEY_COLUMNS = List.of("key_name", "key_version", "cipher_text", "updated_by", "updated_at");

  private final JdbcTemplate db;
  private final CodiVaultCipher cipher;
  private final GithubPrivateRepo github;
  private final ServiceKeys keys;
  private volatile String lastStatus = "아직 백업하지 않음";
  private volatile byte[] lastPushed;

  public VaultBackup(JdbcTemplate db, CodiVaultCipher cipher, GithubPrivateRepo github, ServiceKeys keys) {
    this.db = db;
    this.cipher = cipher;
    this.github = github;
    this.keys = keys;
  }

  public record Status(String repo, String path, String status) {}

  public record Restored(int serviceKeys, int vaultItems, int skipped) {}

  public Status status(AuthenticatedPrincipal principal) {
    ServiceKeys.requireAdmin(principal);
    return new Status(keys.workerRepo(), PATH, lastStatus);
  }

  /** 백업 파일 내용. 순서를 고정해 같은 금고면 같은 바이트가 나온다. */
  byte[] snapshot() {
    Map<String, Object> doc = new LinkedHashMap<>();
    doc.put("format", FORMAT);
    doc.put("version", 1);
    doc.put("cipher", "AES-256-GCM (CODI_VAULT_KEY, key_version)");
    doc.put("service_keys", rows("SELECT " + String.join(",", KEY_COLUMNS)
        + " FROM service_keys WHERE cipher_text IS NOT NULL ORDER BY key_name", KEY_COLUMNS).stream()
        .filter(r -> known(r.get("key_name"))).toList());
    doc.put("codi_vault_items", rows("SELECT " + String.join(",", ITEM_COLUMNS)
        + " FROM codi_vault_items WHERE kind <> 'SESSION' ORDER BY id", ITEM_COLUMNS));
    return JSON.writeValueAsBytes(doc);
  }

  private List<Map<String, Object>> rows(String sql, List<String> columns) {
    List<Map<String, Object>> out = new ArrayList<>();
    for (Map<String, Object> row : db.queryForList(sql)) {
      Map<String, Object> clean = new LinkedHashMap<>();
      for (String c : columns) {
        Object v = null;
        for (Map.Entry<String, Object> e : row.entrySet()) {
          if (e.getKey().equalsIgnoreCase(c)) v = e.getValue();
        }
        clean.put(c, plain(v));
      }
      out.add(clean);
    }
    return out;
  }

  private static Object plain(Object v) {
    if (v instanceof Timestamp t) return t.toLocalDateTime().toString();
    if (v instanceof java.sql.Date d) return d.toLocalDate().toString();
    if (v instanceof LocalDateTime || v instanceof LocalDate) return v.toString();
    if (v instanceof Number n) return n.longValue();
    return v;
  }

  /** 바뀌었으면 올린다. 실패해도 저장은 그대로이고, 이유 한 줄만 남긴다. */
  public String pushQuietly() {
    try {
      byte[] bytes = snapshot();
      if (lastPushed != null && java.util.Arrays.equals(bytes, lastPushed)) return lastStatus;
      boolean committed = github.putFile(keys.workerRepo(), PATH, bytes, "vault backup (ciphertext only)", keys.githubToken());
      lastPushed = bytes;
      lastStatus = committed ? "백업함 " + LocalDateTime.now().withNano(0) : "백업 최신";
    } catch (GithubPrivateRepo.Failure f) {
      lastStatus = "백업 못 함 — " + f.getMessage();
    } catch (RuntimeException e) {
      lastStatus = "백업 못 함 — " + e.getClass().getSimpleName();
    }
    if (lastStatus.startsWith("백업 못 함")) LOG.warn("vault backup skipped: {}", lastStatus);
    return lastStatus;
  }

  /** 웹사이트 로그인처럼 다른 화면에서 바뀐 금고도 1분 안에 백업한다. GitHub 열쇠가 없으면 아무것도 하지 않는다. */
  @Scheduled(fixedDelay = 60_000, initialDelay = 120_000)
  void scheduled() {
    String token = keys.githubToken();
    if (token == null || token.isBlank() || !cipher.ready()) return;
    pushQuietly();
  }

  /** 「백업에서 되살리기」. githubToken이 비면 금고·환경의 GitHub 열쇠(빈 DB에서는 보통 직접 붙여 넣는다). */
  @Transactional
  public Restored restoreFromGithub(AuthenticatedPrincipal principal, String githubToken) {
    ServiceKeys.requireAdmin(principal);
    String token = githubToken == null || githubToken.isBlank() ? keys.githubToken() : githubToken.strip();
    byte[] bytes;
    try {
      bytes = github.getFile(keys.workerRepo(), PATH, token);
    } catch (GithubPrivateRepo.Failure f) {
      throw new IllegalArgumentException("백업을 읽지 못했습니다: " + f.getMessage());
    }
    return restore(bytes);
  }

  /** 백업 내용을 넣는다. 같은 마스터 키로 열리지 않는 줄이 하나라도 있으면 아무것도 넣지 않는다. */
  @Transactional
  public Restored restore(byte[] bytes) {
    JsonNode doc = JSON.readTree(bytes);
    if (!FORMAT.equals(doc.path("format").asText())) throw new IllegalArgumentException("금고 백업 파일이 아닙니다.");
    for (JsonNode k : doc.path("service_keys")) {
      if (!known(k.path("key_name").asText())) continue;
      verify(k.path("cipher_text").asText(), ServiceKeySecret.aad(k.path("key_name").asText()));
    }
    for (JsonNode i : doc.path("codi_vault_items")) {
      verify(i.path("cipher_text").asText(), "codi-vault:v1:" + i.path("academy_id").asLong() + ":"
          + i.path("kind").asText() + ":" + i.path("id").asText());
    }
    int keysIn = 0, itemsIn = 0, skipped = 0;
    for (JsonNode k : doc.path("service_keys")) {
      if (known(k.path("key_name").asText()) && insert("service_keys", "key_name", KEY_COLUMNS, k)) keysIn++; else skipped++;
    }
    for (JsonNode i : doc.path("codi_vault_items")) {
      if (insert("codi_vault_items", "id", ITEM_COLUMNS, i)) itemsIn++; else skipped++;
    }
    LOG.info("vault restored serviceKeys={} items={} skipped={}", keysIn, itemsIn, skipped);
    return new Restored(keysIn, itemsIn, skipped);
  }

  /** 「열쇠 한곳」 목록에 있는 이름인가. 목록에 없는 열쇠(예: 예전 Claude 구독 토큰)는 백업·되살리기에서 뺀다. */
  static boolean known(Object keyName) {
    if (keyName == null) return false;
    for (ServiceKey key : ServiceKey.values()) {
      if (key.name().equals(keyName.toString())) return true;
    }
    return false;
  }

  private void verify(String sealed, String aad) {
    try {
      cipher.open(sealed, aad);
    } catch (RuntimeException e) {
      throw new IllegalArgumentException("이 서버의 금고 키로 열리지 않는 백업입니다. 같은 CODI_VAULT_KEY인지 확인해 주세요.");
    }
  }

  private boolean insert(String table, String idColumn, List<String> columns, JsonNode row) {
    Integer exists = db.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + idColumn + " = ?", Integer.class,
        row.path(idColumn).asText());
    if (exists != null && exists > 0) return false;
    Object[] args = columns.stream().map(c -> value(row.get(c))).toArray();
    db.update("INSERT INTO " + table + " (" + String.join(",", columns) + ") VALUES ("
        + String.join(",", columns.stream().map(c -> "?").toList()) + ")", args);
    return true;
  }

  private static Object value(JsonNode n) {
    if (n == null || n.isNull()) return null;
    if (n.isNumber()) return n.longValue();
    return n.asText();
  }
}
