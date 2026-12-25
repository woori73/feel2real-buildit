package f2r.tutor_solution.private_tutor_solution_back.domain.wikioriginal.entity;

/** 모의고사 자료 과목. 과목 칸이 생기기 전(V1282)에 올린 자료는 영어다. */
public enum WikiExamSubject {
  ENGLISH("영어"),
  KOREAN("국어"),
  MATH("수학"),
  SOCIAL("통합사회"),
  SCIENCE("통합과학");

  private final String label;

  WikiExamSubject(String label) {
    this.label = label;
  }

  public String label() {
    return label;
  }
}
