package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * 「내 거울」 계산(저장·화면·AI와 무관). 기록이 모자라면 판정하지 않고 null 또는 NONE을 준다.
 * 익힘 정도는 pyBKT(MIT, CAHLR/pyBKT)가 쓰는 표준 BKT 식이고, 습관 판정(지표 하나 + 기준값 두 개 + 근거 문장)의 틀은
 * Vibe-Trading(MIT, HKUDS)의 매매 습관 진단에서 가져왔다. 두 프로젝트의 코드는 옮기지 않았다.
 */
final class MirrorMath {
  static final int RECENT = 3;
  static final int FORECAST_POINTS = 4;
  static final int FORECAST_DAYS = 60;
  static final int MASTERY_SEEN = 3;
  static final int REVIEW_ITEMS = 5;
  static final int BLANK_ITEMS = 20;

  record Score(LocalDate on, String title, int score) {}

  enum State { GOOD, LOOK, CHANGE, NONE }

  record Habit(String key, String name, State state, String line) {}

  private MirrorMath() {}

  static int percent(int correct, int total) {
    return Math.round(correct * 100f / total);
  }

  /** 최근 세 번의 평균. scores는 오래된 것부터. */
  static Integer recent(List<Score> scores) {
    if (scores.isEmpty()) return null;
    return (int) Math.round(scores.subList(Math.max(0, scores.size() - RECENT), scores.size()).stream()
        .mapToInt(Score::score).average().orElseThrow());
  }

  /** 지금 흐름(최소제곱 직선)대로일 때 시험날 점수. 서로 다른 세 날 이상, 네 번 이상 본 뒤 두 달 안의 시험만 추정한다. */
  static Integer forecast(List<Score> scores, LocalDate exam, LocalDate today) {
    if (exam == null || exam.isBefore(today) || ChronoUnit.DAYS.between(today, exam) > FORECAST_DAYS) return null;
    if (scores.size() < FORECAST_POINTS || scores.stream().map(Score::on).distinct().count() < 3) return null;
    LocalDate zero = scores.getFirst().on();
    double n = scores.size(), sx = 0, sy = 0, sxx = 0, sxy = 0;
    for (var s : scores) {
      double x = ChronoUnit.DAYS.between(zero, s.on());
      sx += x;
      sy += s.score();
      sxx += x * x;
      sxy += x * s.score();
    }
    double slope = (n * sxy - sx * sy) / (n * sxx - sx * sx);
    double at = (sy - slope * sx) / n + slope * ChronoUnit.DAYS.between(zero, exam);
    return (int) Math.round(Math.clamp(at, 0, 100));
  }

  /** 맞음·틀림을 차례로 본 뒤 그 유형을 익혔을 확률. 세 문항보다 적으면 null. */
  static Double mastery(List<Boolean> answers) {
    if (answers.size() < MASTERY_SEEN) return null;
    double known = .4, learn = .1, guess = .2, slip = .1;
    for (boolean ok : answers) {
      double right = known * (1 - slip) + (1 - known) * guess;
      double seen = ok ? known * (1 - slip) / right : known * slip / (1 - right);
      known = seen + (1 - seen) * learn;
    }
    return known;
  }

  static String level(Double mastery) {
    return mastery == null ? null : mastery >= .85 ? "높음" : mastery >= .5 ? "보통" : "낮음";
  }

  /** 수능 영어는 절대평가라 점수만으로 등급이 정해진다(90점부터 10점마다 한 등급). */
  static int englishGrade(int score) {
    return score >= 90 ? 1 : Math.min(9, 10 - score / 10);
  }

  /** 틀린 문항을 다시 보기까지 걸린 날(아직이면 지금까지 지난 날)의 가운데 값. */
  static Habit reviewDelay(List<Integer> days) {
    String key = "REVIEW_DELAY", name = "오답 다시 보기";
    if (days.size() < REVIEW_ITEMS) return new Habit(key, name, State.NONE, "아직 살펴볼 기록이 부족해.");
    int middle = days.stream().sorted().toList().get(days.size() / 2);
    return new Habit(key, name, middle <= 3 ? State.GOOD : middle <= 7 ? State.LOOK : State.CHANGE,
        middle == 0 ? "틀린 문항 " + days.size() + "개를 거의 그날 바로 다시 봤어."
            : "틀린 문항 " + days.size() + "개를 다시 보기까지 보통 " + middle + "일 걸렸어.");
  }

  /** 답을 못 쓴 문항의 비율. */
  static Habit blanks(int blank, int total) {
    String key = "BLANK", name = "시간 안에 다 풀기";
    if (total < BLANK_ITEMS) return new Habit(key, name, State.NONE, "아직 살펴볼 기록이 부족해.");
    double rate = blank / (double) total;
    return new Habit(key, name, rate < .03 ? State.GOOD : rate < .1 ? State.LOOK : State.CHANGE,
        blank == 0 ? "최근 " + total + "문항에 모두 답을 썼어." : "최근 " + total + "문항 중 " + blank + "문항은 답을 못 썼어.");
  }
}
