package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 휴대폰 작업 하나의 비용 합계(원장 2026-12-17 「일마다 비용을 함께 적기」 — 눈 모델 비교 시험의 근거).
 * 달러는 API 요금으로 어림한다(terra는 2026-12 공개 요금 집계 기준, 원장 2026-12-18 「코디·스카이다이브 모두 terra」). 요금을 모르는 모델은 토큰만 적는다.
 */
final class PhoneSpendTally {
  /** 100만 토큰당 달러: 입력, 출력, 캐시 읽기, 캐시 쓰기. */
  private record Price(double input, double output, double read, double write) {}

  private static final Map<String, Price> PRICES = Map.of(
      "claude-haiku-5-5", new Price(0.10, 0.50, 0.01, 0.125),
      "claude-sonnet-5-5", new Price(2.00, 10.00, 0.10, 2.50),
      // OpenAI는 캐시 쓰기 요금이 따로 없고(쓰기 토큰 0으로 들어옴) 캐시 읽기는 입력의 1/20.
      "gpt-6.1-terra", new Price(1.00, 5.00, 0.05, 1.00));

  private String model;
  private int calls;
  private long input;
  private long output;
  private long cacheRead;
  private long cacheWrite;

  synchronized void add(PhoneBrain.Spend spend) {
    if (spend == null) return;
    if (spend.model() != null && !spend.model().isBlank()) model = spend.model();
    calls++;
    input += spend.input();
    output += spend.output();
    cacheRead += spend.cacheRead();
    cacheWrite += spend.cacheWrite();
  }

  synchronized int calls() {
    return calls;
  }

  /** 요금표에 있는 모델이면 달러, 없으면 null. */
  synchronized Double usd() {
    var price = model == null ? null : PRICES.get(model.toLowerCase(Locale.ROOT));
    if (price == null) return null;
    double usd = (input * price.input() + output * price.output() + cacheRead * price.read()
        + cacheWrite * price.write()) / 1_000_000d;
    return Math.round(usd * 10_000d) / 10_000d;
  }

  synchronized Map<String, Object> summary(String status, int steps, long millis) {
    var out = new LinkedHashMap<String, Object>();
    out.put("model", model == null ? "unknown" : model);
    out.put("status", status);
    out.put("steps", steps);
    out.put("modelCalls", calls);
    out.put("inputTokens", input);
    out.put("outputTokens", output);
    out.put("cacheReadTokens", cacheRead);
    out.put("cacheWriteTokens", cacheWrite);
    out.put("seconds", Math.round(millis / 100d) / 10d);
    Double usd = usd();
    if (usd != null) out.put("usd", usd);
    return out;
  }

  /** 기록용 한 줄(글 내용 없음). */
  static String line(Map<String, Object> summary) {
    var b = new StringBuilder();
    summary.forEach((k, v) -> b.append(b.isEmpty() ? "" : ";").append(k).append('=').append(v));
    return b.toString();
  }
}
