package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 서버 작업별 모델 사용량과 원화 추정 금액(server_task_usage, V1222). 단가는 설정값(100만 토큰당 원)이다.
 * server-worker.billing.enabled=false면 금액은 「청구 예정」 표시만 하고 청구하지 않는다.
 */
@Service
public class ServerTaskUsage {
  public record Tokens(long input, long output, long cacheRead, long cacheWrite) {
    public static final Tokens ZERO = new Tokens(0, 0, 0, 0);

    public Tokens plus(Tokens other) {
      return new Tokens(input + other.input, output + other.output, cacheRead + other.cacheRead,
          cacheWrite + other.cacheWrite);
    }
  }

  private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000);
  private final JdbcTemplate db;
  private final BigDecimal inputPrice;
  private final BigDecimal outputPrice;
  private final BigDecimal cacheReadPrice;
  private final BigDecimal cacheWritePrice;
  private final boolean billing;
  private final Clock clock;

  @Autowired
  public ServerTaskUsage(JdbcTemplate db,
      @Value("${server-worker.price.input-krw-per-mtok:4500}") BigDecimal inputPrice,
      @Value("${server-worker.price.output-krw-per-mtok:22500}") BigDecimal outputPrice,
      @Value("${server-worker.price.cache-read-krw-per-mtok:450}") BigDecimal cacheReadPrice,
      @Value("${server-worker.price.cache-write-krw-per-mtok:5625}") BigDecimal cacheWritePrice,
      @Value("${server-worker.billing.enabled:false}") boolean billing) {
    this(db, inputPrice, outputPrice, cacheReadPrice, cacheWritePrice, billing, Clock.system(KstTime.ZONE));
  }

  ServerTaskUsage(JdbcTemplate db, BigDecimal inputPrice, BigDecimal outputPrice, BigDecimal cacheReadPrice,
      BigDecimal cacheWritePrice, boolean billing, Clock clock) {
    this.db = db;
    this.inputPrice = inputPrice;
    this.outputPrice = outputPrice;
    this.cacheReadPrice = cacheReadPrice;
    this.cacheWritePrice = cacheWritePrice;
    this.billing = billing;
    this.clock = clock;
  }

  /** 토큰 수 → 원(소수 둘째 자리). */
  public BigDecimal cost(Tokens t) {
    return per(t.input(), inputPrice).add(per(t.output(), outputPrice)).add(per(t.cacheRead(), cacheReadPrice))
        .add(per(t.cacheWrite(), cacheWritePrice)).setScale(2, RoundingMode.HALF_UP);
  }

  private static BigDecimal per(long tokens, BigDecimal price) {
    return BigDecimal.valueOf(tokens).multiply(price).divide(MILLION, 6, RoundingMode.HALF_UP);
  }

  /** 한 단계 사용량을 그 작업 줄에 더한다(없으면 만든다). */
  public void add(String jobId, long userId, Tokens t) {
    var now = Timestamp.valueOf(LocalDateTime.now(clock));
    db.update("INSERT INTO server_task_usage(job_id,user_id,input_tokens,output_tokens,cache_read_tokens,cache_write_tokens,"
            + "steps,cost_krw,created_at,updated_at) VALUES (?,?,?,?,?,?,1,?,?,?) ON DUPLICATE KEY UPDATE"
            + " input_tokens=input_tokens+VALUES(input_tokens), output_tokens=output_tokens+VALUES(output_tokens),"
            + " cache_read_tokens=cache_read_tokens+VALUES(cache_read_tokens),"
            + " cache_write_tokens=cache_write_tokens+VALUES(cache_write_tokens), steps=steps+1,"
            + " cost_krw=cost_krw+VALUES(cost_krw), updated_at=VALUES(updated_at)",
        jobId, userId, t.input(), t.output(), t.cacheRead(), t.cacheWrite(), cost(t), now, now);
  }

  public BigDecimal jobCost(String jobId) {
    var rows = db.queryForList("SELECT cost_krw FROM server_task_usage WHERE job_id=?", BigDecimal.class, jobId);
    return rows.isEmpty() || rows.getFirst() == null ? BigDecimal.ZERO : rows.getFirst();
  }

  /** 이번 달(한국 시각) 이 사용자의 합계. */
  public BigDecimal monthTotal(long userId) {
    var month = YearMonth.now(clock);
    BigDecimal sum = db.queryForObject("SELECT COALESCE(SUM(cost_krw),0) FROM server_task_usage WHERE user_id=?"
            + " AND created_at>=? AND created_at<?", BigDecimal.class, userId,
        Timestamp.valueOf(month.atDay(1).atStartOfDay()), Timestamp.valueOf(month.plusMonths(1).atDay(1).atStartOfDay()));
    return sum == null ? BigDecimal.ZERO : sum;
  }

  public boolean billing() {
    return billing;
  }

  /** 카드 펼침에 보이는 한 줄: 이번 일 금액 · 이번 달 합계(청구 예정). 청구 전이면 무료 표시. */
  public String label(BigDecimal job, BigDecimal month) {
    return "이번 일 약 " + won(job) + " · 이번 달 " + (billing ? "청구 금액 " : "청구 예정 ") + won(month)
        + (billing ? "" : " (MVP 기간 무료)");
  }

  static String won(BigDecimal value) {
    return NumberFormat.getIntegerInstance(Locale.KOREA).format(value.setScale(0, RoundingMode.HALF_UP)) + "원";
  }
}
