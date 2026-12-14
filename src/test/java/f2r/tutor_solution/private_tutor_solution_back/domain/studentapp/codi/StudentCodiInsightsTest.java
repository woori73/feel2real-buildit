package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class StudentCodiInsightsTest {
  @Test
  @DisplayName("given 실패·중단이 많은 기능 when 이탈 지점을 고르면 then 3번 이상·20% 이상만 남는다")
  void dropoffs() {
    // given
    var photo = new StudentCodiInsights.FeatureUse("PHOTO_SOLVE", "사진", 10, 2, 3, 900);
    var chip = new StudentCodiInsights.FeatureUse("CHIP_TODAY", "오늘", 10, 1, 0, 500);
    var rare = new StudentCodiInsights.FeatureUse("HANDOFF", "비서", 2, 2, 0, 0);
    // when
    var out = StudentCodiInsights.dropoffs(List.of(photo, chip, rare));
    // then
    assertThat(out).containsExactly(photo);
  }

  @Test
  @DisplayName("given 이탈·없는 기능 요청·투표 when 다음 주 후보를 고르면 then 점수순 3개에 우선순위 1~3")
  void candidates() {
    // given
    var photo = new StudentCodiInsights.FeatureUse("PHOTO_SOLVE", "사진", 10, 2, 3, 900);
    var demands = List.of(new StudentCodiInsights.Demand("PLANNER", "계획표", false, 2),
        new StudentCodiInsights.Demand("SPEED", "더 빠르게", true, 1),
        new StudentCodiInsights.Demand("VOICE", "음성", false, 1),
        new StudentCodiInsights.Demand("UI", "화면", true, 0));
    // when
    var out = StudentCodiInsights.candidates(List.of(photo), demands, Map.of("BUILD:VOICE", 5));
    // then: FIX 10, BUILD:VOICE 3+5=8, BUILD:PLANNER 6
    assertThat(out).extracting(StudentCodiInsights.Candidate::key).containsExactly("FIX:PHOTO_SOLVE", "BUILD:VOICE", "BUILD:PLANNER");
    assertThat(out).extracting(StudentCodiInsights.Candidate::priority).containsExactly(1, 2, 3);
    assertThat(out.get(1).votes()).isEqualTo(5);
  }

  @Test
  @DisplayName("given 이번 주 숫자 when 실증 요약을 만들면 then 3줄이고 청소년 사용 방식·1인당 비용·반영 건수가 들어간다")
  void summary() {
    // given
    var n = new StudentCodiInsights.Numbers(12, 10, 8, 5, null, 320, 4, 78, 2);
    // when
    var lines = StudentCodiInsights.summary(n);
    // then
    assertThat(lines).hasSize(3);
    assertThat(lines.get(0)).contains("12명 중 10명", "주 3회 이상 쓴 학생은 5명", "집계 중");
    assertThat(lines.get(1)).contains("78%", "4분", "휴대폰 사용 안내");
    assertThat(lines.get(2)).contains("320원", "2건");
  }
}
