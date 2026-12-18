package f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab;

/** 받아쓰기 비교 시험의 엔진 하나. 녹음 한 번을 받아 글만 돌려준다(저장·기록 없음). */
interface SttEngine {
  /** 기록·투표에 쓰는 짧은 id(영문). */
  String id();

  /** 실제 모델 이름(펼쳐 볼 때만 화면에 보인다). */
  String model();

  /** 열쇠·모델이 있어 지금 부를 수 있는가. false면 시험에서 건너뛴다. */
  boolean available();

  /** 받아쓴 글. 실패는 {@link SttFailure}. */
  String transcribe(byte[] audio, String mediaType) throws java.io.IOException, InterruptedException;

  /** 엔진 실패. code는 화면·로그용 짧은 분류(http_400, invalid_argument 등)다. 공급자 응답 본문은 담지 않는다. */
  final class SttFailure extends RuntimeException {
    private final String code;

    SttFailure(String code) {
      super(code);
      this.code = code;
    }

    String code() {
      return code;
    }
  }
}
