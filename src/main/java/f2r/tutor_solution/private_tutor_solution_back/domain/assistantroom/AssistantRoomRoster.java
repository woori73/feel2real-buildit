package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import java.util.List;

/** 비서방 주인 학원의 학생 이름 명단(글 저장 전 이름 가리기용). 이름은 가리기에만 쓰고 기록·로그에 남기지 않는다. */
@FunctionalInterface
public interface AssistantRoomRoster {
  /** 이 원장 계정이 가진 학원(들)의 학생 이름. 학원이 없으면 빈 목록, 확인할 수 없으면 예외 또는 null. */
  List<String> names(long ownerUserId);
}
