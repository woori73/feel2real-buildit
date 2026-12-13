package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.util.function.Supplier;

/**
 * 코디 공급자·도구 실패가 502·503·504로 바뀔 때 원인을 WARN 한 줄로 남긴다(운영 로그만으로 원인을 가리기 위함).
 * 고정 분류·모델 이름·숫자·요청 id만 남긴다. 대화 글·프롬프트·키·토큰·개인정보는 넣지 않는다.
 */
final class CodiFailureLog {
  private CodiFailureLog() {}

  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(CodiFailureLog.class);
  private static final ThreadLocal<String> REQUEST = new ThreadLocal<>();

  /** 공급자 호출 한 번의 진단 값: 공급자·모델, 시작 시각, 도구 호출·실패 수. 같은 스레드에서만 쓴다. */
  static final class Call {
    final String provider;
    final String model;
    private final long started;
    private int tools;
    private int toolErrors;

    Call(String provider, String model) {
      this(provider, model, System.nanoTime());
    }

    private Call(String provider, String model, long started) {
      this.provider = provider;
      this.model = model;
      this.started = started;
    }

    /** 호출 전(설정 없음 등)이나 호출 정보를 모르는 곳: 걸린 시간·도구 수는 「-」로 남는다. */
    static Call before(String provider, String model) {
      return new Call(provider, model, -1);
    }

    void tool() { tools++; }

    void toolError() { toolErrors++; }

    String elapsedMs() { return started < 0 ? "-" : Long.toString((System.nanoTime() - started) / 1_000_000); }
  }

  /** 이미 실패 한 줄을 남긴 503 안내(설정 없음·한도 소진). 대화 단계에서 다시 남기지 않는다. 화면 문구는 그대로다. */
  static final class Logged extends org.springframework.web.server.ResponseStatusException {
    Logged(String reason) {
      super(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, reason);
    }
  }

  /** 이 스레드에서 call 이 끝날 때까지 실패 줄에 요청 id(화면이 만든 UUID)를 붙인다. */
  static <T> T withRequest(Object requestId, Supplier<T> call) {
    String previous = REQUEST.get();
    REQUEST.set(requestId == null ? null : safe(requestId.toString()));
    try {
      return call.get();
    } finally {
      if (previous == null) REQUEST.remove(); else REQUEST.set(previous);
    }
  }

  /**
   * 한 줄 기록. kind: 고정 분류(예: provider_http_401, empty_response), detail: 공급자 오류 type/code 또는 내부 사유,
   * providerRequest: 공급자가 준 요청 id(지원 문의용). call·cause 는 없으면 null.
   */
  static void warn(int status, String route, String kind, Call call, String detail, String providerRequest,
      Throwable cause) {
    boolean known = call != null && call.started >= 0;
    write(status, route, kind, call == null ? null : call.provider, call == null ? null : call.model, detail,
        call == null ? "-" : call.elapsedMs(), known ? Integer.toString(call.tools) : "-",
        known ? Integer.toString(call.toolErrors) : "-", providerRequest, cause);
  }

  /** 공급자 호출 밖(대화 단계)에서 걸린 시간·도구 단계 수를 직접 아는 경우. */
  static void warn(int status, String route, String kind, String provider, long elapsedMs, int toolCalls,
      Throwable cause) {
    write(status, route, kind, provider, null, null, Long.toString(elapsedMs), Integer.toString(toolCalls), "-", null,
        cause);
  }

  /**
   * 실패가 아닌 「기다렸다 다시 묻기」 한 줄. reason: 고정 분류(예: rate_limit), detail: 공급자 오류 code, attempt: 이 턴의 몇 번째
   * 다시 묻기인지. 공급자 오류 문장·대화 글은 넣지 않는다.
   */
  static void retry(String reason, Call call, String detail, long waitMs, int attempt) {
    LOG.warn("Codi model retry={} wait_ms={} attempt={} provider={} model={} error_type={} elapsed_ms={} tool_calls={}"
            + " request={}",
        safe(reason), waitMs, attempt, safe(call.provider), safe(call.model), safe(detail), call.elapsedMs(),
        call.started < 0 ? "-" : Integer.toString(call.tools), safe(REQUEST.get()));
  }

  private static void write(int status, String route, String kind, String provider, String model, String detail,
      String elapsedMs, String toolCalls, String toolErrors, String providerRequest, Throwable cause) {
    LOG.warn("Codi model HTTP {} route={} code={} provider={} model={} error_type={} elapsed_ms={} tool_calls={}"
            + " tool_errors={} request={} provider_request={} cause={}",
        status, route, safe(kind), safe(provider), safe(model), safe(detail), elapsedMs, toolCalls, toolErrors,
        safe(REQUEST.get()), safe(providerRequest), cause == null ? "-" : cause.getClass().getSimpleName());
  }

  /** 호출 실패의 원인 사슬에 시간 초과가 있는가(SocketTimeoutException·HttpTimeoutException 등). */
  static boolean timedOut(Throwable failure) {
    for (Throwable t = failure; t != null; t = t.getCause() == t ? null : t.getCause())
      if (t instanceof java.io.InterruptedIOException || t instanceof java.net.http.HttpTimeoutException
          || t instanceof java.util.concurrent.TimeoutException) return true;
    return false;
  }

  /** 공급자가 준 고정 분류 값만 통과시킨다. 그 밖(문장·따옴표·공백이 든 값)은 원문이 섞일 수 있어 버린다. */
  static String safe(String value) {
    if (value == null || value.isBlank()) return "-";
    String v = value.strip();
    return v.matches("[A-Za-z0-9][A-Za-z0-9._:/-]{0,79}") ? v : "other";
  }
}
