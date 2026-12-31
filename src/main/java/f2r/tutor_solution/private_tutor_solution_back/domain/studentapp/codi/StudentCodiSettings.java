package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 학원 전용 코디 설정값(application.yaml buildit.student-codi.*). 모두 환경변수로 바꿀 수 있다.
 * <ul>
 *   <li>dailyLimit: 학생 1명의 하루 AI 질문 수(사진 풀이 포함). 재원생 파일럿은 무료이고 10~15명 규모라 넉넉히 둔다.</li>
 *   <li>pilotEnd·retentionDays: 원본 사용 기록은 파일럿 끝 + retentionDays일까지 둔다. 주간 집계 숫자는 남는다.</li>
 *   <li>won-per-mtok-*: 1인당 AI 비용 추정용 단가(100만 토큰당 원). haiku = 하이쿠, light = 짧은 대화(예전 자리), deep = 사진 풀이.</li>
 *   <li>monthlyCostCapKrw: 학원(사업체) 전체 학생의 한 달(한국 시간 달력 월) 추정 AI 비용 상한(원). 0이면 바로 막힌다.</li>
 *   <li>studentDailyCostKrw·studentMonthlyCostKrw: 학생 1명의 하루·한 달 추정 AI 비용 한도(원). 원장 확정 2026-12-20:
 *   학생 1명 월 2만 원(학원 부담), 하루 약 700원. 학원 월 상한은 이 값 × 코디 쓰는 학생 수보다 작아지지 않는다.</li>
 *   <li>haikuSolFrom·strongModel: 이날부터 글 질문은 하이쿠가 먼저, 어려운 질문·사진 풀이·비슷한 문제는 센 모델(클로드 소넷, 원장 지시 2026-12-25)이 답한다. 비우면 예전 자리 그대로.</li>
 *   <li>performanceChip: 「수행평가 도와줘」 버튼을 첫 화면에 보일지. 방학(수행평가 없음)에는 false로 숨긴다. 기능 자체는 그대로 둔다.</li>
 * </ul>
 */
@Component
public class StudentCodiSettings {
  final int dailyLimit;
  final LocalDate pilotEnd;
  final int retentionDays;
  final long monthlyCostCapKrw;
  final Rates haiku;
  final Rates light;
  final Rates deep;
  /** 클로드 소넷 5.6 공식 단가($2/$10, 캐시 읽기 $0.10, 1달러 1,500원, 2026-12-25 확인). */
  final Rates sonnet = new Rates(3000, 15000, 150);
  final boolean performanceChip;
  final long studentDailyCostKrw;
  final long studentMonthlyCostKrw;
  final LocalDate haikuSolFrom;
  final String strongModel;

  /** 100만 토큰당 원. cacheRead는 캐시에서 읽은 입력 토큰 단가. */
  record Rates(long input, long output, long cacheRead) {
    long milliwon(long inputTokens, long outputTokens, long cacheReadTokens) {
      // 원/100만 토큰 × 토큰 = 원 × 10^-6 → 밀리원은 × 10^-3
      return (inputTokens * input + outputTokens * output + cacheReadTokens * cacheRead) / 1000;
    }
  }

  public StudentCodiSettings(
      @Value("${buildit.student-codi.daily-limit:50}") int dailyLimit,
      @Value("${buildit.student-codi.pilot-end:2027-02-28}") String pilotEnd,
      @Value("${buildit.student-codi.retention-days:90}") int retentionDays,
      @Value("${buildit.student-codi.monthly-cost-cap-krw:130000}") long monthlyCostCapKrw,
      @Value("${buildit.student-codi.won-per-mtok.haiku-input:150}") long haikuIn,
      @Value("${buildit.student-codi.won-per-mtok.haiku-output:750}") long haikuOut,
      @Value("${buildit.student-codi.won-per-mtok.light-input:1500}") long lightIn,
      @Value("${buildit.student-codi.won-per-mtok.light-output:7500}") long lightOut,
      @Value("${buildit.student-codi.won-per-mtok.deep-input:4500}") long deepIn,
      @Value("${buildit.student-codi.won-per-mtok.deep-output:22500}") long deepOut,
      @Value("${buildit.student-codi.performance-chip:false}") boolean performanceChip,
      @Value("${buildit.student-codi.student-daily-cost-krw:700}") long studentDailyCostKrw,
      @Value("${buildit.student-codi.student-monthly-cost-krw:20000}") long studentMonthlyCostKrw,
      @Value("${buildit.student-codi.haiku-sol-from:}") String haikuSolFrom,
      @Value("${buildit.student-codi.strong-model:claude-sonnet-5-6}") String strongModel) {
    this.dailyLimit = Math.max(1, dailyLimit);
    this.pilotEnd = LocalDate.parse(pilotEnd);
    this.retentionDays = Math.max(1, retentionDays);
    this.monthlyCostCapKrw = Math.max(0, monthlyCostCapKrw);
    this.haiku = new Rates(haikuIn, haikuOut, haikuIn / 10);
    this.light = new Rates(lightIn, lightOut, lightIn / 10);
    this.deep = new Rates(deepIn, deepOut, deepIn / 10);
    this.performanceChip = performanceChip;
    this.studentDailyCostKrw = Math.max(0, studentDailyCostKrw);
    this.studentMonthlyCostKrw = Math.max(0, studentMonthlyCostKrw);
    this.haikuSolFrom = haikuSolFrom == null || haikuSolFrom.isBlank() ? null : LocalDate.parse(haikuSolFrom.strip());
    this.strongModel = strongModel.strip();
  }

  /** 이날(한국 날짜)부터 「하이쿠 먼저 → 어려우면 솔」인가. 날짜를 비우면 꺼진다. */
  boolean haikuSol(LocalDate todayKst) {
    return haikuSolFrom != null && !todayKst.isBefore(haikuSolFrom);
  }

  static StudentCodiSettings defaults() {
    return new StudentCodiSettings(60, "2027-02-28", 90, 30000, 150, 750, 1500, 7500, 4500, 22500, false, 700, 20000, "", "sol-model");
  }
}
