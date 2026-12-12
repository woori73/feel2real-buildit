package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.util.List;

/** 학원 학생 이름 명단(AI 비서 채널 자동 보내기 전 개인정보 확인용). 이름은 확인에만 쓰고 기록·로그에 남기지 않는다. */
@FunctionalInterface
public interface PhoneStudentNames {
  /** 이 학원(연결된 모든 사업체)의 학생 이름. 확인할 수 없으면 예외 또는 null. */
  List<String> names(long academyId);
}
