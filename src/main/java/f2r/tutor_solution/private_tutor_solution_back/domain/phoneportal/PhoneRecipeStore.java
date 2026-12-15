package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.time.Instant;
import java.util.Optional;

/**
 * 공용 앱 사용법(V1236 {@code phone_app_recipes}). 사용자 id가 없다: 한 사용자가 성공한 길을 모든 사용자가 따라 한다.
 * 길(단계·화면 표지)과 성공·실패 수만 담고 글·답·화면 내용·이름·번호는 담지 않는다({@link PhoneRecipe}).
 */
interface PhoneRecipeStore {
  record Row(long id, String appPackage, String featureKey, String appVersion, String stepsJson, int successCount,
      int failCount, Instant lastSuccessAt) {
    @Override
    public String toString() {
      return "PhoneRecipe[" + id + "]";
    }
  }

  /** appPackage가 null이면 그 기능 열쇠에서 성공이 가장 많은 줄. */
  Optional<Row> find(String appPackage, String featureKey, String deviceFamily);

  /** 성공한 작업의 길을 넣거나 같은 열쇠 줄의 길을 바꾸고 성공 수를 하나 올린다. 줄 id를 준다. */
  long saveSuccess(String appPackage, String featureKey, String deviceFamily, String appVersion, String stepsJson, Instant now);

  /** 그 길을 따라 한 작업의 결과를 남긴다. */
  void outcome(long id, boolean success, Instant now);

  /** 저장소가 없는 구성(시험·기본값): 남기지도 따라 하지도 않는다. */
  PhoneRecipeStore NONE = new PhoneRecipeStore() {
    @Override public Optional<Row> find(String appPackage, String featureKey, String deviceFamily) { return Optional.empty(); }
    @Override public long saveSuccess(String appPackage, String featureKey, String deviceFamily, String appVersion,
        String stepsJson, Instant now) { return 0; }
    @Override public void outcome(long id, boolean success, Instant now) {}
  };
}
