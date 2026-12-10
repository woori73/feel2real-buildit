package f2r.tutor_solution.private_tutor_solution_back.infrastructure.claude;

import com.anthropic.aws.backends.AwsBackend;
import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import java.util.Locale;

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

  /** 기존 AnthropicOkHttpClient.fromEnv() 자리. */
  public static AnthropicClient fromEnv() {
    return backend() == Backend.AWS
        ? AnthropicOkHttpClient.builder().backend(AwsBackend.fromEnv()).build()
        : AnthropicOkHttpClient.fromEnv();
  }
}
