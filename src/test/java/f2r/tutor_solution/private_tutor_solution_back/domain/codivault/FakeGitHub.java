package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

/** 테스트용 GitHub: 저장소 공개 여부·secret 공개키·contents 파일을 메모리에 둔다. */
class FakeGitHub implements GithubPrivateRepo.GitHub {
  static final JsonMapper JSON = JsonMapper.builder().build();
  final Map<String, Boolean> privateRepos = new HashMap<>();
  final Map<String, byte[]> files = new HashMap<>();
  final List<String> calls = new ArrayList<>();
  final Map<String, String> secretBodies = new HashMap<>();
  /** libsodium 공개키 자리(32바이트). 봉인만 하고 여는 것은 GitHub 몫이라 값은 아무거나. */
  String publicKey = Base64.getEncoder().encodeToString(new byte[32]);

  @Override
  public Reply call(String method, String path, String token, String body) {
    calls.add(method + " " + path);
    String[] p = path.split("/");
    String repo = p.length > 3 ? p[2] + "/" + p[3] : "";
    if (path.equals("/repos/" + repo)) {
      Boolean priv = privateRepos.get(repo);
      return priv == null ? new Reply(404, "{}") : new Reply(200, "{\"private\":" + priv + "}");
    }
    if (path.endsWith("/actions/secrets/public-key")) return new Reply(200, "{\"key_id\":\"k1\",\"key\":\"" + publicKey + "\"}");
    if (path.contains("/actions/secrets/")) {
      secretBodies.put(p[p.length - 1], body);
      return new Reply(201, "");
    }
    if (path.contains("/contents/")) {
      String file = repo + ":" + path.substring(path.indexOf("/contents/") + 10);
      if (method.equals("GET")) {
        byte[] content = files.get(file);
        if (content == null) return new Reply(404, "{}");
        return new Reply(200, JSON.writeValueAsString(Map.of("sha", GithubPrivateRepo.blobSha(content),
            "content", Base64.getMimeEncoder().encodeToString(content))));
      }
      String b64 = JSON.readTree(body).path("content").asText();
      files.put(file, Base64.getDecoder().decode(b64));
      return new Reply(201, "{}");
    }
    return new Reply(404, "{}");
  }

  long puts() {
    return calls.stream().filter(c -> c.startsWith("PUT")).count();
  }

  static String text(byte[] b) {
    return new String(b, StandardCharsets.UTF_8);
  }
}
