package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import com.goterl.lazysodium.SodiumJava;
import com.goterl.lazysodium.interfaces.Box;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 비공개 GitHub 저장소(기본 woori73/f2r-worker)에 금고 값을 보내는 한 곳.
 *
 * <ul>
 *   <li>{@link #syncToGithub}: Actions secret 넣기(저장소 공개키 + libsodium sealed box, GitHub가 요구하는 방식).
 *   <li>{@link #putFile}/{@link #getFile}: 금고 백업 파일(암호문만) 올리기·읽기(contents API).
 *   <li>모든 쓰기 전에 저장소의 {@code private} 값을 확인하고, 공개 저장소면 아무것도 보내지 않는다(feel2real-buildit은 공개).
 *   <li>값·토큰은 로그·예외 메시지에 넣지 않는다. 실패는 원장이 읽을 이유 한 줄로 돌려준다.
 * </ul>
 *
 * <p>설계는 PR #1690(CodiWorkerConnection)의 sealed box 방식을 그대로 따른다. #1690이 합쳐지면 그쪽 secret 넣기도 이 도우미를 쓰면 된다.
 */
@Component
public class GithubPrivateRepo {
  public static final String REASON_PUBLIC = "공개 저장소라 보내지 않음(비공개 저장소만 허용)";
  public static final String REASON_AUTH = "GitHub 열쇠가 만료되었거나 맞지 않음";
  public static final String REASON_PERMISSION = "GitHub 열쇠 권한이 부족함(Contents·Secrets 읽기/쓰기 필요)";
  public static final String REASON_NOT_FOUND = "저장소를 찾지 못함(열쇠가 이 저장소를 볼 수 있는지 확인)";
  public static final String REASON_UNREACHABLE = "GitHub에 연결하지 못함 — 잠시 뒤 다시";
  public static final String REASON_NO_TOKEN = "GitHub 열쇠가 아직 없음";
  private static final Pattern REPO = Pattern.compile("[A-Za-z0-9_.-]{1,100}/[A-Za-z0-9_.-]{1,100}");
  private static final Pattern NAME = Pattern.compile("[A-Z_][A-Z0-9_]{0,99}");
  private static final JsonMapper JSON = JsonMapper.builder().build();

  /** GitHub REST 호출. 테스트에서 바꿔 끼운다. */
  public interface GitHub {
    record Reply(int status, String body) {}

    Reply call(String method, String path, String token, String body) throws Exception;
  }

  /** 실패 이유 한 줄을 담은 예외(값 없음). */
  public static final class Failure extends RuntimeException {
    public Failure(String reason) { super(reason); }
  }

  private final GitHub github;

  public GithubPrivateRepo() {
    this(new HttpGitHub());
  }

  GithubPrivateRepo(GitHub github) {
    this.github = github;
  }

  /** 비공개 저장소의 Actions secret {@code name}에 값을 넣는다. 성공이면 null, 아니면 이유 한 줄. */
  public String syncToGithub(String repo, String name, String value, String token) {
    if (name == null || !NAME.matcher(name).matches()) return "secret 이름이 맞지 않음";
    try {
      requirePrivate(repo, token);
      GitHub.Reply key = github.call("GET", "/repos/" + repo + "/actions/secrets/public-key", token, null);
      if (key.status() != 200) return reasonFor(key.status());
      JsonNode node = JSON.readTree(key.body());
      String keyId = node.path("key_id").asText("");
      String publicKey = node.path("key").asText("");
      if (keyId.isEmpty() || publicKey.isEmpty()) return REASON_UNREACHABLE;
      String body = JSON.writeValueAsString(Map.of("encrypted_value", sealedBox(publicKey, value), "key_id", keyId));
      GitHub.Reply put = github.call("PUT", "/repos/" + repo + "/actions/secrets/" + name, token, body);
      return put.status() == 201 || put.status() == 204 ? null : reasonFor(put.status());
    } catch (Failure f) {
      return f.getMessage();
    } catch (Exception e) {
      return REASON_UNREACHABLE;
    }
  }

  /**
   * 비공개 저장소에 파일을 올린다. 같은 내용이 이미 있으면 커밋하지 않는다(재시작 뒤 같은 백업을 다시 올리지 않음).
   *
   * @return 새로 커밋했으면 true
   * @throws Failure 공개 저장소·권한·연결 실패
   */
  public boolean putFile(String repo, String path, byte[] content, String message, String token) {
    requirePrivate(repo, token);
    try {
      GitHub.Reply current = github.call("GET", "/repos/" + repo + "/contents/" + path, token, null);
      String sha = null;
      if (current.status() == 200) {
        sha = JSON.readTree(current.body()).path("sha").asText(null);
        if (blobSha(content).equals(sha)) return false;
      } else if (current.status() != 404) {
        throw new Failure(reasonFor(current.status()));
      }
      Map<String, Object> body = new LinkedHashMap<>();
      body.put("message", message);
      body.put("content", Base64.getEncoder().encodeToString(content));
      if (sha != null) body.put("sha", sha);
      GitHub.Reply put = github.call("PUT", "/repos/" + repo + "/contents/" + path, token, JSON.writeValueAsString(body));
      if (put.status() != 200 && put.status() != 201) throw new Failure(reasonFor(put.status()));
      return true;
    } catch (Failure f) {
      throw f;
    } catch (Exception e) {
      throw new Failure(REASON_UNREACHABLE);
    }
  }

  /** 비공개 저장소의 파일 내용. 없으면 Failure(REASON_NOT_FOUND). */
  public byte[] getFile(String repo, String path, String token) {
    requirePrivate(repo, token);
    try {
      GitHub.Reply reply = github.call("GET", "/repos/" + repo + "/contents/" + path, token, null);
      if (reply.status() != 200) throw new Failure(reasonFor(reply.status()));
      String content = JSON.readTree(reply.body()).path("content").asText("");
      return Base64.getMimeDecoder().decode(content);
    } catch (Failure f) {
      throw f;
    } catch (Exception e) {
      throw new Failure(REASON_UNREACHABLE);
    }
  }

  /** 저장소가 비공개인지 GitHub에 물어본다. 공개이거나 확인하지 못하면 Failure. */
  void requirePrivate(String repo, String token) {
    if (repo == null || !REPO.matcher(repo).matches()) throw new Failure(REASON_NOT_FOUND);
    if (token == null || token.isBlank()) throw new Failure(REASON_NO_TOKEN);
    GitHub.Reply reply;
    try {
      reply = github.call("GET", "/repos/" + repo, token, null);
    } catch (Exception e) {
      throw new Failure(REASON_UNREACHABLE);
    }
    if (reply.status() != 200) throw new Failure(reasonFor(reply.status()));
    boolean isPrivate;
    try {
      isPrivate = JSON.readTree(reply.body()).path("private").asBoolean(false);
    } catch (RuntimeException e) {
      throw new Failure(REASON_UNREACHABLE);
    }
    if (!isPrivate) throw new Failure(REASON_PUBLIC);
  }

  static String reasonFor(int status) {
    return switch (status) {
      case 401 -> REASON_AUTH;
      case 403 -> REASON_PERMISSION;
      case 404 -> REASON_NOT_FOUND;
      default -> REASON_UNREACHABLE;
    };
  }

  /** git이 파일 내용에 붙이는 이름(blob SHA-1). contents API의 sha와 같으면 같은 파일이다. */
  static String blobSha(byte[] content) {
    try {
      MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
      sha1.update(("blob " + content.length + "\0").getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(sha1.digest(content));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  /** libsodium sealed box(crypto_box_seal). 저장소 공개키로만 봉인되고 GitHub만 연다. */
  static String sealedBox(String publicKeyBase64, String value) {
    byte[] pk = Base64.getDecoder().decode(publicKeyBase64);
    if (pk.length != Box.PUBLICKEYBYTES) throw new IllegalStateException("PUBLIC_KEY_INVALID");
    byte[] message = value.getBytes(StandardCharsets.UTF_8);
    byte[] sealed = new byte[message.length + Box.SEALBYTES];
    if (!Sodium.BOX.cryptoBoxSeal(sealed, message, message.length, pk)) throw new IllegalStateException("SEAL_FAILED");
    return Base64.getEncoder().encodeToString(sealed);
  }

  /** 네이티브 libsodium은 처음 쓸 때 한 번만 올린다(부팅에는 영향 없음). */
  static final class Sodium {
    static final Box.Native BOX = new com.goterl.lazysodium.LazySodiumJava(new SodiumJava());
  }

  static final class HttpGitHub implements GitHub {
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @Override
    public Reply call(String method, String path, String token, String body) throws Exception {
      var builder = HttpRequest.newBuilder(URI.create("https://api.github.com" + path))
          .timeout(Duration.ofSeconds(15))
          .header("Accept", "application/vnd.github+json")
          .header("Authorization", "Bearer " + token)
          .header("X-GitHub-Api-Version", "2022-11-28");
      if (body == null) builder.method(method, HttpRequest.BodyPublishers.noBody());
      else builder.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(body));
      HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
      return new Reply(response.statusCode(), response.body());
    }
  }
}
