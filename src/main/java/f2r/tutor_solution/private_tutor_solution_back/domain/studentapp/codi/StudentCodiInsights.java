package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 주간 리포트의 판단 부분(규칙만, 모델 호출 없음 — 비용 0·같은 입력이면 같은 결과).
 * 기능별 사용 순위·이탈 지점·없는 기능 요청으로 「다음 주 개선 후보 3개」를 고르고, 사업계획서용 실증 요약 3줄을 만든다.
 */
final class StudentCodiInsights {
  private StudentCodiInsights() {}

  record FeatureUse(String feature, String label, int uses, int fails, int abandons, long avgLatencyMs) {
    double troubleRate() {
      return uses == 0 ? 0 : (double) (fails + abandons) / uses;
    }
  }

  record Demand(String key, String label, boolean existing, int count) {}

  record Candidate(int priority, String key, String title, String reason, int votes) {}

  /** 이탈 지점: 3번 이상 시도됐고 실패·중단이 20% 이상인 기능, 문제 비율 높은 순. */
  static List<FeatureUse> dropoffs(List<FeatureUse> uses) {
    return uses.stream().filter(u -> u.uses() >= 3 && u.troubleRate() >= 0.2)
        .sorted(Comparator.comparingDouble(FeatureUse::troubleRate).reversed().thenComparing(FeatureUse::feature)).toList();
  }

  /**
   * 후보 점수: 이탈 = 문제 건수 × 2, 없는 기능 요청 = 요청 수 × 3, 있는 기능 개선 요청 = 요청 수 × 2, 학생 투표 = 표 × 1.
   * 점수가 같으면 키 이름순. 상위 3개에 우선순위 1~3.
   */
  static List<Candidate> candidates(List<FeatureUse> uses, List<Demand> demands, Map<String, Integer> votes) {
    record Scored(String key, String title, String reason, int score) {}
    List<Scored> all = new ArrayList<>();
    for (FeatureUse d : dropoffs(uses)) {
      String key = "FIX:" + d.feature();
      int trouble = d.fails() + d.abandons();
      all.add(new Scored(key, "「" + d.label() + "」 끊김 줄이기",
          d.uses() + "번 중 " + trouble + "번 실패·중단", trouble * 2 + votes.getOrDefault(key, 0)));
    }
    for (Demand m : demands) {
      if (m.count() == 0) continue;
      String key = (m.existing() ? "IMPROVE:" : "BUILD:") + m.key();
      all.add(new Scored(key, (m.existing() ? "「" + m.label() + "」 개선" : "새 기능: " + m.label()),
          "학생 요청 " + m.count() + "건", m.count() * (m.existing() ? 2 : 3) + votes.getOrDefault(key, 0)));
    }
    all.sort(Comparator.comparingInt(Scored::score).reversed().thenComparing(Scored::key));
    List<Candidate> out = new ArrayList<>();
    for (int i = 0; i < Math.min(3, all.size()); i++) {
      var s = all.get(i);
      out.add(new Candidate(i + 1, s.key(), s.title(), s.reason(), votes.getOrDefault(s.key(), 0)));
    }
    return out;
  }

  record Numbers(int invited, int joined, int activeWeek, int active3, Integer retention4wPct, long costPerPersonWon,
      Integer firstUseMedianMin, int buttonPct, int reflected) {}

  /** 사업계획서에 그대로 옮길 실증 요약 3줄(숫자만, 학생 실명 없음). */
  static List<String> summary(Numbers n) {
    String retention = n.retention4wPct() == null ? "4주 잔존은 집계 중" : "4주 잔존 " + n.retention4wPct() + "%";
    String firstUse = n.firstUseMedianMin() == null ? "" : ", 가입부터 첫 사용까지 중앙값 " + n.firstUseMedianMin() + "분";
    return List.of(
        "재원생 " + n.invited() + "명 중 " + n.joined() + "명이 무료 「F2R 학원 전용 코디」를 시작했고, 이번 주 "
            + n.activeWeek() + "명이 썼으며 주 3회 이상 쓴 학생은 " + n.active3() + "명입니다(" + retention + ").",
        "AI를 잘 쓰지 않던 청소년도 질문 없이 버튼·사진으로 시작하게 설계해 사용의 " + n.buttonPct()
            + "%가 버튼·사진에서 나왔습니다" + firstUse + ". 휴대폰 사용 안내와 비서 앱 연동으로 첫 진입 장벽을 낮췄습니다.",
        "1인당 주간 AI 비용은 약 " + n.costPerPersonWon() + "원이며, 학생이 함께 만드는 개선 루프(제안·투표→반영)로 "
            + n.reflected() + "건을 반영했습니다.");
  }
}
