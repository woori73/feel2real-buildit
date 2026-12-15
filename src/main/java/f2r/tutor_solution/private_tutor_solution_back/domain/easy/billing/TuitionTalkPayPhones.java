package f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing;

/** 학부모 번호 다루기. 화면·기록·로그에는 끝 4자리만 남긴다. */
public final class TuitionTalkPayPhones {

  /** 시연 학원 시연 학생에게만 쓰는 가짜 받는 번호(실제 번호 아님, easy_students에 저장하지 않음). */
  public static final String DEMO_PHONE = "010-0000-0001";

  private TuitionTalkPayPhones() {}

  static String digits(String phone) {
    return phone == null ? "" : phone.replaceAll("[^0-9]", "");
  }

  /** 휴대폰 번호로 쓸 수 있으면 true(숫자 10~11자리, 01로 시작). */
  public static boolean usable(String phone) {
    String d = digits(phone);
    return d.length() >= 10 && d.length() <= 11 && d.startsWith("01");
  }

  /** 끝 4자리. 쓸 수 없는 번호면 null. */
  public static String last4(String phone) {
    if (!usable(phone)) return null;
    String d = digits(phone);
    return d.substring(d.length() - 4);
  }

  /** 「****-1234」. 쓸 수 없는 번호면 null. */
  public static String mask(String phone) {
    String last = last4(phone);
    return last == null ? null : "****-" + last;
  }
}
