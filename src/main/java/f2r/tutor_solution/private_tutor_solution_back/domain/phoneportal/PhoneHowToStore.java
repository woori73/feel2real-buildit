package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** 휴대폰 사용법 기억(V1229 {@code phone_howtos}). 모든 읽기·쓰기는 사용자 id로 묶인다. */
public interface PhoneHowToStore {
  /** 기억 한 줄. lastSuccess: 이 사용법으로 한 다음 휴대폰 작업이 끝났으면 true, 멈췄으면 false, 아직 모르면 null. */
  record Row(long id, String question, List<String> steps, String answer, String source, Boolean lastSuccess,
      int successCount, int failCount, Instant updatedAt) {
    public Row {
      steps = steps == null ? List.of() : List.copyOf(steps);
    }

    @Override
    public String toString() {
      return "PhoneHowTo[" + id + "]";
    }
  }

  Optional<Row> find(long userId, String deviceKey, String featureKey);

  /** 새로 배운 사용법을 넣거나 같은 기능 줄을 바꾼다(결과는 다시 모름으로). 줄 id를 준다. */
  long save(long userId, String deviceKey, String featureKey, String question, List<String> steps, String answer,
      String source, Instant now);

  /** 이 사용법으로 한 휴대폰 작업의 결과를 남긴다(본인 줄만). */
  void outcome(long userId, long id, boolean success, Instant now);

  /** 저장소가 없는 구성(시험·기본값): 기억하지 않는다. */
  PhoneHowToStore NONE = new PhoneHowToStore() {
    @Override public Optional<Row> find(long userId, String deviceKey, String featureKey) { return Optional.empty(); }
    @Override public long save(long userId, String deviceKey, String featureKey, String question, List<String> steps,
        String answer, String source, Instant now) { return 0; }
    @Override public void outcome(long userId, long id, boolean success, Instant now) {}
  };
}
