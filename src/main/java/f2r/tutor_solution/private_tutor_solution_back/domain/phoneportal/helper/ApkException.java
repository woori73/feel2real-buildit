package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.helper;

import java.io.IOException;

/** 받은 APK 가 도우미로 받아들일 수 없는 꼴(깨짐·서명 불일치·판 낮음 등). 메시지는 운영 기록(WARN)용이다. */
public class ApkException extends IOException {
  public ApkException(String message) {
    super(message);
  }
}
