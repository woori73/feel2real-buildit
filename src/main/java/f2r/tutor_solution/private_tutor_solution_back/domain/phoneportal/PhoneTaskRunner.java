package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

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

  Result run(long userId, String goal);

  /** 승인 카드에서 누른 동작 하나만 실행한다. 다른 사용자의 pendingId는 없는 것과 같다. */
  Result approve(long userId, String pendingId);

  /**
   * 사이드 메뉴 「설치」(모델 없이 정해진 순서): 코디 앱이 연 Play 상세 화면을 기다려 그 앱 이름 아래 무료 「설치」 하나만 누르고
   * (광고 줄의 설치는 누르지 않음), 설치가 끝나면 코디로 돌아온다. 가격·계정 고르기 화면이면 멈추고 사람에게 넘긴다.
   */
  Result installApp(long userId, String pkg, String appName);

  /**
   * 사용자가 누른 비서 초대: 그 비서 앱의 처음 안내·구독 권유는 닫기·나중에만 눌러 넘기고(구독·결제·기본 비서 바꾸기는 누르지 않음),
   * 입력칸에 초대 지시문을 그대로 넣고 그 앱의 보내기를 한 번 누른 뒤 코디로 돌아온다. 로그인 화면이면 멈추고 사람에게 넘긴다.
   */
  Result deliverInvite(long userId, String pkg, String appName, String text);
}
