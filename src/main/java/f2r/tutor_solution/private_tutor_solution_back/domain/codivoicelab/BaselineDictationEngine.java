package f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab;

import f2r.tutor_solution.private_tutor_solution_back.domain.codivoice.CodiDictation;

/** 지금 코디 대화창 마이크가 쓰는 받아쓰기(POST /api/codi/dictation) 그대로. 비교의 기준선이다. */
final class BaselineDictationEngine implements SttEngine {
  private final CodiDictation dictation;

  BaselineDictationEngine(CodiDictation dictation) {
    this.dictation = dictation;
  }

  @Override public String id() { return "current"; }

  @Override public String model() { return dictation.model(); }

  @Override public boolean available() { return dictation.available(); }

  @Override
  public String transcribe(byte[] audio, String mediaType) {
    return dictation.transcribe(audio, mediaType);
  }
}
