package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.SectionScore;
import java.util.List;

/**
 * AP 실전 점수. 과목마다 실제 배점 비율(영어 45 : 55, 경제 67 : 33, 심리학 67 : 33, 미적분·통계·화학·물리 50 : 50)로 100점 만점 환산만 낸다.
 * AP 1~5점 구간은 해마다 달라 공개된 환산표가 없으므로 등급은 내지 않는다.
 */
final class ApScores {
  static final String MC = "MC", ESSAY = "ESSAY";

  private ApScores() {}

  /** 100점 가운데 객관식의 몫. 미시·거시경제와 심리학은 공식 66.65%, 미적분·통계·화학·물리는 50%, 영어(언어와 작문)는 45%. */
  static int mcMax(String essayTaskType) {
    if (essayTaskType != null && essayTaskType.matches("AP_(CALCAB|CALCBC|STAT|CHEM|PHYS1)_FRQ")) return 50;
    return essayTaskType != null && essayTaskType.matches("AP_(MICRO|MACRO|PSYCH)_FRQ") ? 67 : 45;
  }

  /** essayRaw = 에세이·서술형 원점수 합, essayRawMax = 그 만점(영어 3편이면 18, 경제면 20). 에세이가 없는 시험은 essayRawMax 0. */
  static List<SectionScore> scaled(List<SectionScore> sections, int essayRaw, int essayRawMax, int mcMax) {
    return sections.stream().map(s -> ESSAY.equals(s.section()) ? with(s, share(essayRaw, essayRawMax, 100 - mcMax), 100 - mcMax)
        : MC.equals(s.section()) ? with(s, share(s.correct(), s.autoCount(), mcMax), mcMax) : s).toList();
  }

  private static Integer share(int got, int of, int points) {
    return of <= 0 ? null : (int) Math.round((double) points * got / of);
  }

  private static SectionScore with(SectionScore s, Integer scaled, int max) {
    return new SectionScore(s.section(), s.totalCount(), s.autoCount(), s.answered(), s.correct(), s.accuracy(), s.band(), scaled, max);
  }
}
