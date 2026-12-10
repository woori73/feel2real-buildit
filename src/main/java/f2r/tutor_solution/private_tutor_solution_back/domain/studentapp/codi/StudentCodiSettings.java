package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 학원 전용 코디 설정값(application.yaml buildit.student-codi.*). 모두 환경변수로 바꿀 수 있다.
 * <ul>
 *   <li>dailyLimit: 학생 1명의 하루 AI 질문 수(사진 풀이 포함). 재원생 파일럿은 무료이고 10~15명 규모라 넉넉히 둔다.</li>
 *   <li>pilotEnd·retentionDays: 원본 사용 기록은 파일럿 끝 + retentionDays일까지 둔다. 주간 집계 숫자는 남는다.</li>
 *   <li>won-per-mtok-*: 1인당 AI 비용 추정용 단가(100만 토큰당 원). light = 짧은 대화, deep = 사진 풀이.</li>
 * </ul>
 */
@Component
public class StudentCodiSettings {
  final int dailyLimit;
  final LocalDate pilotEnd;
  final int retentionDays;
  final Rates light;
  final Rates deep;

  /** 100만 토큰당 원. cacheRead는 캐시에서 읽은 입력 토큰 단가. */
  record Rates(long input, long output, long cacheRead) {
    long milliwon(long inputTokens, long outputTokens, long cacheReadTokens) {
      // 원/100만 토큰 × 토큰 = 원 × 10^-6 → 밀리원은 × 10^-3
      return (inputTokens * input + outputTokens * output + cacheReadTokens * cacheRead) / 1000;
    }
  }

  public StudentCodiSettings(
      @Value("${buildit.student-codi.daily-limit:60}") int dailyLimit,
      @Value("${buildit.student-codi.pilot-end:2027-02-28}") String pilotEnd,
      @Value("${buildit.student-codi.retention-days:90}") int retentionDays,
      @Value("${buildit.student-codi.won-per-mtok.light-input:1500}") long lightIn,
      @Value("${buildit.student-codi.won-per-mtok.light-output:7500}") long lightOut,
      @Value("${buildit.student-codi.won-per-mtok.deep-input:4500}") long deepIn,
      @Value("${buildit.student-codi.won-per-mtok.deep-output:22500}") long deepOut) {
    this.dailyLimit = Math.max(1, dailyLimit);
    this.pilotEnd = LocalDate.parse(pilotEnd);
    this.retentionDays = Math.max(1, retentionDays);
    this.light = new Rates(lightIn, lightOut, lightIn / 10);
    this.deep = new Rates(deepIn, deepOut, deepIn / 10);
  }

  static StudentCodiSettings defaults() {
    return new StudentCodiSettings(60, "2027-02-28", 90, 1500, 7500, 4500, 22500);
  }
}
