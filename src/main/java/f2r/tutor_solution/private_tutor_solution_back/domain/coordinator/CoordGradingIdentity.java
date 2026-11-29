package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import java.util.List;

final class CoordGradingIdentity {
  private CoordGradingIdentity() {}

  static String describe(EasyStudent student, List<String> classes, String subject, String date) {
    return describe(CoordinatorService.maskName(student.getName()), student.getGrade(), classes, subject, date);
  }

  static String describe(String maskedName, Number year, List<String> classes, String subject, String date) {
    String grade = year == null ? "학년 미확인" : year + "학년";
    String roster = classes.isEmpty() ? "반 미확인" : "반 " + String.join(", ", classes);
    return String.join(" · ", maskedName, grade, roster,
        subject == null || subject.isBlank() ? "과목 미확인" : "과목 " + subject, date);
  }
}
