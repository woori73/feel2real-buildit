package f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity;

/** Easy 학생 재원 상태. */
public enum EasyStudentStatus {
  ENROLLED,
  WITHDRAWN,
  GRADUATED,
  /** 학원에 다니지 않는 회원 학생(회원용 학생 앱). 학원 명단·출결·수납에는 나오지 않는다. */
  MEMBER
}
