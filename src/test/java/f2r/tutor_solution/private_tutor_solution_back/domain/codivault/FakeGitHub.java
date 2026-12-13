package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

/** 테스트용 GitHub: 저장소 공개 여부·secret 변경 시각·contents 파일을 메모리에 둔다. */
class FakeGitHub implements GithubPrivateRepo.GitHub {
  static final JsonMapper JSON = JsonMapper.builder().build();
  final Map<String, Boolean> privateRepos = new HashMap<>();
  final Map<String, byte[]> files = new HashMap<>();
  final List<String> calls = new ArrayList<>();
  /** secret 이름 → GitHub가 돌려주는 updated_at. 값은 GitHub도 돌려주지 않으므로 두지 않는다. */
  final Map<String, String> secretUpdatedAt = new HashMap<>();
  /** secret 경로에 강제로 돌려줄 상태(예: 403). 0이면 정상. */
  int secretStatus;

  @Override
  public Reply call(String method, String path, String token, String body) {
    calls.add(method + " " + path);
    String[] p = path.split("/");
    String repo = p.length > 3 ? p[2] + "/" + p[3] : "";
    if (path.equals("/repos/" + repo)) {
      Boolean priv = privateRepos.get(repo);
      return priv == null ? new Reply(404, "{}") : new Reply(200, "{\"private\":" + priv + "}");
    }
    if (path.contains("/actions/secrets/")) {
      if (secretStatus != 0) return new Reply(secretStatus, "{}");
      String name = p[p.length - 1];
      String at = secretUpdatedAt.get(name);
      if (at == null) return new Reply(404, "{}");
      if (method.equals("DELETE")) {
        secretUpdatedAt.remove(name);
        return new Reply(204, "");
      }
      return new Reply(200, "{\"name\":\"" + name + "\",\"updated_at\":\"" + at + "\"}");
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
