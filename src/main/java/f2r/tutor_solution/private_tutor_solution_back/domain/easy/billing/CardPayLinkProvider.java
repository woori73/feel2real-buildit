package f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing;

import java.util.Optional;

/**
 * 청구 안내 화면의 「카드 결제」 버튼 주소를 주는 자리. 공개 저장소에는 구현이 없다 —
 * 결제 모듈(비공개)이 함께 빌드되면 그 모듈이 구현을 등록하고, 없으면 버튼이 보이지 않는다.
 */
public interface CardPayLinkProvider {

  /** 이 청구 링크 토큰에서 카드 결제를 시작할 주소. 결제를 열 수 없으면 비어 있다. */
  Optional<String> cardPayUrl(String payToken);
}
