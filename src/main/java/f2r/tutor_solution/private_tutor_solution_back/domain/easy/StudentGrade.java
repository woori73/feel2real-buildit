package f2r.tutor_solution.private_tutor_solution_back.domain.easy;

/** 학생 학년을 한국식 이름(초6·중2·고1)으로 바꾼다(원장 지시 2026-12-28). 화면 쪽 같은 규칙은 js/student_grade.js. */
public final class StudentGrade {
  private StudentGrade() {}

  /**
   * 학년은 1~12(초1=1, 중1=7, 고1=10)로도, 학교 안 학년(1~3)으로도 저장돼 있다. 7~12는 그대로 바꾸고,
   * 그 아래는 학교 이름(○○중·○○고·○○초)으로 판단한다. 4~6은 초등에만 있다. 학교를 모르는 1~3은 「N학년」.
   * 비었거나 0이면 null.
   */
  public static String label(String school, Number value) {
    int grade = value == null ? 0 : value.intValue();
    if (grade <= 0) return null;
    if (grade >= 10 && grade <= 12) return "고" + (grade - 9);
    if (grade >= 7 && grade <= 9) return "중" + (grade - 6);
    String name = school == null ? "" : school.strip();
    if (name.endsWith("고") || name.contains("고등")) return "고" + grade;
    if (name.endsWith("중") || name.contains("중학")) return "중" + grade;
    if (name.endsWith("초") || name.contains("초등") || (grade >= 4 && grade <= 6)) return "초" + grade;
    return grade + "학년";
  }
}
