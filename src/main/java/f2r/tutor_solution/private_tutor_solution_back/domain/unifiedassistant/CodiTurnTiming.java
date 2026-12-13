package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.util.function.LongSupplier;

/**
 * 코디 한 턴이 어디서 시간을 쓰는지(원장 실사용 2026-12-13: 다른 비서 앱보다 답이 늦다). 턴 작업이 끝날 때 INFO 한 줄을 남긴다.
 *
 * <p>모든 값은 턴 시작(서버가 턴을 받은 때)부터의 ms다. prep = 기억·도구 연결·압축 등 모델을 부르기 전 준비,
 * first_byte = 공급자 첫 응답, tools_listed = 공급자가 F2R·Wiki 도구 목록을 받아 온 때(OpenAI 원격 MCP),
 * first_text = 화면으로 흐른 첫 글, first_tool = 첫 도구 호출. 대화 글·프롬프트·키·개인정보는 넣지 않는다(숫자·모델 이름만).
 *
 * <p>공급자 호출은 턴 작업 스레드에서 돈다. 그 스레드에 지금 턴을 걸어 두고({@link #begin}) 공급자 쪽은 정적 메서드로 표시한다.
 * 걸린 턴이 없으면(시험·백그라운드 호출) 아무것도 하지 않는다.
 */
final class CodiTurnTiming {
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(CodiTurnTiming.class);
  private static final ThreadLocal<CodiTurnTiming> CURRENT = new ThreadLocal<>();

  private final LongSupplier nanos;
  private final long started;
  private long modelStart = -1, firstByte = -1, toolsListed = -1, firstText = -1, firstTool = -1;
  private int requests, toolCalls;
  private long input, cached, output, reasoning;
  private String provider = "-", model = "-";

  CodiTurnTiming() {
    this(System::nanoTime);
  }

  CodiTurnTiming(LongSupplier nanos) {
    this.nanos = nanos;
    this.started = nanos.getAsLong();
  }

  /** 이 스레드에서 도는 공급자 호출을 timing 에 적는다. {@link #end} 로 푼다. */
  static void begin(CodiTurnTiming timing) {
    CURRENT.set(timing);
  }

  static void end() {
    CURRENT.remove();
  }

  /** 이번 턴을 받은 공급자·모델. 처음 부를 때가 모델 시작(prep 끝)이다. */
  static void model(String provider, String model) {
    var timing = CURRENT.get();
    if (timing != null) timing.modelStarted(provider, model);
  }

  /** 공급자에 요청 하나를 보냈다(도구 결과를 붙여 다시 묻는 라운드 포함). */
  static void request() {
    var timing = CURRENT.get();
    if (timing != null) timing.requested();
  }

  /** 공급자 스트림의 첫 이벤트를 받았다. */
  static void firstByte() {
    var timing = CURRENT.get();
    if (timing != null) timing.byteArrived();
  }

  /** 공급자가 원격 도구 목록(F2R·Wiki)을 받아 왔다. 마지막 목록 시각을 남긴다. */
  static void toolsListed() {
    var timing = CURRENT.get();
    if (timing != null) timing.listed();
  }

  /** 공급자가 도구 하나를 부르기 시작했다. */
  static void toolCall() {
    var timing = CURRENT.get();
    if (timing != null) timing.called();
  }

  /** 공급자 응답 하나의 토큰 수(reasoning 은 출력 토큰 중 생각에 쓴 수). */
  static void usage(long input, long cached, long output, long reasoning) {
    var timing = CURRENT.get();
    if (timing != null) timing.used(input, cached, output, reasoning);
  }

  synchronized void modelStarted(String provider, String model) {
    if (modelStart >= 0) return;
    modelStart = elapsed();
    this.provider = CodiFailureLog.safe(provider);
    this.model = CodiFailureLog.safe(model);
  }

  synchronized void requested() {
    requests++;
  }

  synchronized void byteArrived() {
    if (firstByte < 0) firstByte = elapsed();
  }

  synchronized void listed() {
    toolsListed = elapsed();
  }

  synchronized void called() {
    toolCalls++;
    if (firstTool < 0) firstTool = elapsed();
  }

  /** 화면으로 첫 글이 흘렀다(턴 작업이 직접 부른다. 사진 나눠 읽기처럼 다른 스레드에서 와도 된다). */
  synchronized void text() {
    if (firstText < 0) firstText = elapsed();
  }

  synchronized void used(long input, long cached, long output, long reasoning) {
    this.input += input;
    this.cached += cached;
    this.output += output;
    this.reasoning += reasoning;
  }

  private long elapsed() {
    return Math.max(0, (nanos.getAsLong() - started) / 1_000_000);
  }

  private static String ms(long value) {
    return value < 0 ? "-" : Long.toString(value);
  }

  /** 한 줄. outcome: done·failed. */
  synchronized String line(String outcome) {
    return "Codi turn timing outcome=" + CodiFailureLog.safe(outcome) + " total_ms=" + elapsed()
        + " prep_ms=" + ms(modelStart) + " first_byte_ms=" + ms(firstByte) + " tools_listed_ms=" + ms(toolsListed)
        + " first_text_ms=" + ms(firstText) + " first_tool_ms=" + ms(firstTool) + " requests=" + requests
        + " tool_calls=" + toolCalls + " provider=" + provider + " model=" + model + " input_tokens=" + input
        + " cached_tokens=" + cached + " output_tokens=" + output + " reasoning_tokens=" + reasoning;
  }

  void log(String outcome) {
    LOG.info(line(outcome));
  }
}
