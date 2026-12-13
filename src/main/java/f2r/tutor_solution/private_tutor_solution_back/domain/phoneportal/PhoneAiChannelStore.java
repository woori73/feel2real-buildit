package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.time.Instant;
import java.util.List;

/** 원장이 허용한 AI 비서 채널 목록(V1225 phone_ai_channels). 모든 읽기·쓰기는 원장(user_id)과 학원(academy_id)으로 묶인다. */
public interface PhoneAiChannelStore {
  record Row(long id, String appPackage, String channelName, Instant createdAt) {}

  List<Row> list(long userId, long academyId);

  /** 새 줄의 id. 같은 앱·같은 이름이 이미 있으면 IllegalStateException. */
  long add(long userId, long academyId, String appPackage, String channelName, Instant now);

  /** 그 원장·학원의 줄만 지운다(물리 삭제). 지웠으면 true. */
  boolean delete(long userId, long academyId, long id);
}
