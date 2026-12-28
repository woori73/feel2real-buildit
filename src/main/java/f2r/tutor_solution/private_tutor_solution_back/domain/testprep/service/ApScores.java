package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.SectionScore;
import java.util.List;

/**
 * AP 실전 점수. 실제 배점 비율(객관식 45 : 에세이 55)로 100점 만점 환산만 낸다.
 * AP 1~5점 구간은 해마다 달라 공개된 환산표가 없으므로 등급은 내지 않는다.
 */
final class ApScores {
  static final String MC = "MC", ESSAY = "ESSAY";
  static final int MC_MAX = 45, ESSAY_MAX = 55;

  private ApScores() {}

  /** essayRaw = 에세이 원점수 합, essayRawMax = 그 만점(3편이면 18). 에세이가 없는 시험은 essayRawMax 0. */
  static List<SectionScore> scaled(List<SectionScore> sections, int essayRaw, int essayRawMax) {
    return sections.stream().map(s -> ESSAY.equals(s.section()) ? with(s, share(essayRaw, essayRawMax, ESSAY_MAX), ESSAY_MAX)
        : MC.equals(s.section()) ? with(s, share(s.correct(), s.autoCount(), MC_MAX), MC_MAX) : s).toList();
  }

  private static Integer share(int got, int of, int points) {
    return of <= 0 ? null : (int) Math.round((double) points * got / of);
  }

  private static SectionScore with(SectionScore s, Integer scaled, int max) {
    return new SectionScore(s.section(), s.totalCount(), s.autoCount(), s.answered(), s.correct(), s.accuracy(), s.band(), scaled, max);
  }
}
