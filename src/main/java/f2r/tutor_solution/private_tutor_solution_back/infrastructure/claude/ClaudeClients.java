package f2r.tutor_solution.private_tutor_solution_back.infrastructure.claude;

import com.anthropic.aws.backends.AwsBackend;
import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.ServiceKey;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.ServiceKeys;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Claude 클라이언트를 만드는 한 곳.
 *
 * <p>ANTHROPIC_BACKEND 환경변수로 통로를 고른다. 비었거나 direct면 지금처럼 Anthropic API(ANTHROPIC_API_KEY),
 * aws면 Claude Platform on AWS(AWS 결제·IAM, 기능은 Anthropic API와 같음 — MCP 연결·웹 검색·웹 문서 열기 포함).
 * aws는 AWS_REGION·ANTHROPIC_AWS_WORKSPACE_ID와 AWS 자격 증명(EC2 IAM 역할)이 필요하다. Amazon Bedrock은 MCP 연결·웹
 * 검색을 지원하지 않아 코디 능력을 깎으므로 쓰지 않는다.
 */
public final class ClaudeClients {
  public static final String ENV = "ANTHROPIC_BACKEND";

  public enum Backend {
    DIRECT,
    AWS
  }

  private ClaudeClients() {}

  public static Backend backend() {
    return parse(System.getenv(ENV));
  }

  static Backend parse(String value) {
    if (value == null || value.isBlank()) return Backend.DIRECT;
    return switch (value.strip().toLowerCase(Locale.ROOT)) {
      case "direct", "anthropic" -> Backend.DIRECT;
      case "aws" -> Backend.AWS;
      default -> throw new IllegalStateException(ENV + "는 direct 또는 aws만 쓸 수 있습니다.");
    };
  }

  /**
   * 기존 AnthropicOkHttpClient.fromEnv() 자리. direct 통로는 「열쇠 한곳」(금고)에 Claude 열쇠가 있으면 그 열쇠로, 없으면 지금처럼
   * ANTHROPIC_API_KEY로 부른다. 금고 열쇠를 바꾸면 다음 호출부터 새 열쇠를 쓴다(재시작 없음).
   */
  public static AnthropicClient fromEnv() {
    if (backend() == Backend.AWS) return AnthropicOkHttpClient.builder().backend(AwsBackend.fromEnv()).build();
    return keyed(AnthropicOkHttpClient.fromEnv(), () -> ServiceKeys.lookup(ServiceKey.ANTHROPIC_API_KEY, null),
        key -> AnthropicOkHttpClient.builder().fromEnv().apiKey(key).build());
  }

  /**
   * 호출마다 지금 열쇠를 보고 맞는 클라이언트로 넘기는 얇은 대리. 금고 열쇠가 없으면 envClient(지금 동작 그대로),
   * 있으면 그 열쇠로 만든 클라이언트(열쇠가 바뀔 때만 새로 만든다).
   */
  static AnthropicClient keyed(AnthropicClient envClient, Supplier<String> vaultKey,
      Function<String, AnthropicClient> build) {
    final class Holder {
      String key;
      AnthropicClient client;

      synchronized AnthropicClient current() {
        String k = vaultKey.get();
        if (k == null || k.isBlank()) return envClient;
        if (!k.equals(key)) {
          client = build.apply(k);
          key = k;
        }
        return client;
      }
    }
    Holder holder = new Holder();
    return (AnthropicClient) Proxy.newProxyInstance(AnthropicClient.class.getClassLoader(),
        new Class<?>[] {AnthropicClient.class}, (proxy, method, args) -> {
          switch (method.getName()) {
            case "equals" -> { return proxy == args[0]; }
            case "hashCode" -> { return System.identityHashCode(proxy); }
            case "toString" -> { return "AnthropicClient[keyed]"; }
            case "close" -> {
              envClient.close();
              AnthropicClient c = holder.client;
              if (c != null && !Objects.equals(c, envClient)) c.close();
              return null;
            }
            default -> { }
          }
          try {
            return method.invoke(holder.current(), args);
          } catch (InvocationTargetException e) {
            throw e.getCause();
          }
        });
  }
}
