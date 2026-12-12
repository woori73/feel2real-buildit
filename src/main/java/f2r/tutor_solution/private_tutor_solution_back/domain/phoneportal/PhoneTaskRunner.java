package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.time.Instant;
import java.util.List;

/** 코디 도구 phone_task: 사용자 휴대폰에서 화면을 보고 눌러 목표를 끝까지 한다(서버 두뇌 + Portal 손). */
public interface PhoneTaskRunner {
  enum Status {
    /** 목표를 끝냈다. */
    DONE,
    /** 마지막 버튼 앞에서 멈췄다. 승인 카드의 pendingId로 그 동작 하나만 이어 간다. */
    NEEDS_APPROVAL,
    /** 비밀번호·인증번호처럼 사람이 직접 넣어야 한다. */
    HUMAN_INPUT,
    STEP_LIMIT,
    TIMEOUT,
    /** 내 폰 연결이 아직 없다(연결 화면 안내). */
    NOT_CONNECTED,
    /** 열쇠는 있지만 휴대폰이 지금 접속해 있지 않다. */
    OFFLINE,
    /** 관리자 또는 본인 스위치가 꺼져 있다. */
    OFF,
    /** 같은 휴대폰에서 다른 작업이 진행 중이다. */
    BUSY,
    /** 사용자가 멈췄거나, 멈춘 듯한 작업을 새 작업이 넘겨받아 이 작업을 멈췄다. */
    CANCELLED,
    FAILED
  }

  record Result(Status status, String summary, String pendingId, List<byte[]> screenshots, List<String> screenshotIds,
      int steps) {
    public Result {
      screenshots = List.copyOf(screenshots);
      screenshotIds = List.copyOf(screenshotIds);
    }

    public static Result of(Status status, String summary) {
      return new Result(status, summary, null, List.of(), List.of(), 0);
    }

    @Override
    public String toString() {
      return "Result[" + status + ", steps=" + steps + "]";
    }
  }

  /** 이 사용자에게 phone_task를 보여 줄까(관리자 스위치가 켜져 있으면 연결 전에도 보여 연결 안내를 받게 한다). */
  boolean offered(long userId);

  /**
   * 이번 턴 맥락에 넣을 이 사용자의 휴대폰 손 상태(사실만). ready: 스위치 켜짐 + 「코디 도우미」 지금 접속.
   * accessibilityOff: 마지막 시도에서 휴대폰이 접근성 꺼짐으로 거절했다(다음에 성공하면 지워진다).
   * runningGoal·runningSince: 지금 돌고 있는 휴대폰 작업(없으면 null).
   */
  record Snapshot(boolean ready, boolean accessibilityOff, String runningGoal, Instant runningSince) {
    public static Snapshot of(boolean ready) {
      return new Snapshot(ready, false, null, null);
    }
  }

  default Snapshot snapshot(long userId) {
    return Snapshot.of(ready(userId));
  }

  /** 이 사용자의 진행 중인 휴대폰 작업을 멈춘다. 멈춘 작업이 있었으면 true. */
  default boolean cancel(long userId) {
    return false;
  }

  /**
   * 지금 바로 이 사용자의 휴대폰을 조작할 수 있는가(관리자·본인 스위치 켜짐 + 「코디 도우미」가 지금 접속해 있음).
   * 이번 턴 맥락의 기기 상태 한 줄에 사실로 들어간다. 모르면 false.
   */
  default boolean ready(long userId) {
    return false;
  }

  Result run(long userId, String goal);

  /** 승인 카드에서 누른 동작 하나만 실행한다. 다른 사용자의 pendingId는 없는 것과 같다. */
  Result approve(long userId, String pendingId);
}
