package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 휴대폰 동작 직전의 서버 쪽 안전 검사(지시문이 아니라 코드가 지킨다). 모델이 무엇을 고르든 여기서 걸린다.
 *
 * <ul>
 *   <li>마지막 버튼(결제·송금·주문·구매·삭제·전송·보내기·로그인·가격이 적힌 단추·계정 고르기 등)을 누르기 전: 멈추고 사람 확인.</li>
 *   <li>로그인 아이디 칸에 글 넣기 전: 멈추고 사람 확인.</li>
 *   <li>비밀번호·인증번호 칸: 절대 입력하지 않는다(승인으로도 풀리지 않음). 사람이 직접 넣는다.</li>
 * </ul>
 */
public final class PhoneSafety {
  private PhoneSafety() {}

  private static final Pattern FINAL_ACTION = Pattern.compile(
      "결제|송금|이체|입금|출금|주문|구매|구입|삭제|지우기|휴지통|비우기|전송|보내기|발송|탈퇴|해지|해약|신청|제출|가입하기|로그인|확인\\s*및\\s*동의"
          + "|\\b(pay|payment|checkout|purchase|buy|order|transfer|delete|remove|erase|trash|send|submit|sign\\s*in|log\\s*in|login)\\b"
          // 가격이 적힌 단추(유료 앱 「₩3,300」)와 계정 고르기도 사람이 누른다(비서 설치 대행, 2026-12-12).
          + "|[₩$€£]\\s*\\d|\\d[\\d,.]*\\s*원(?![가-힣])|계정\\s*(선택|고르기)|\\bchoose\\s+an?\\s+account\\b");
  private static final Pattern SECRET_FIELD = Pattern.compile(
      "비밀\\s*번호|패스\\s*워드|암호|인증\\s*번호|보안\\s*카드|주민\\s*(등록)?\\s*번호|카드\\s*번호|cvc|cvv"
          + "|\\b(password|passwd|passcode|pin|otp)\\b");
  private static final Pattern LOGIN_FIELD = Pattern.compile("아이디|\\b(user\\s*id|username|login|email|e-mail)\\b|이메일");

  private static String haystack(PhoneScreen.Node node) {
    return (node.label() + " " + node.hint() + " " + node.resourceId().replace('_', ' ').replace('/', ' ').replace(':', ' '))
        .toLowerCase(Locale.ROOT);
  }

  /** 비밀번호·인증번호처럼 사람이 직접 넣어야 하는 칸인가. */
  public static boolean passwordField(PhoneScreen.Node node) {
    return node != null && (node.password() || node.editable() && SECRET_FIELD.matcher(haystack(node)).find());
  }

  /** 누르기 전에 사람 확인이 필요한 버튼인가. */
  public static boolean finalAction(PhoneScreen.Node node) {
    return node != null && FINAL_ACTION.matcher(haystack(node)).find();
  }

  /** 글을 넣기 전에 사람 확인이 필요한 칸인가(로그인 아이디). */
  public static boolean loginField(PhoneScreen.Node node) {
    return node != null && node.editable() && LOGIN_FIELD.matcher(haystack(node)).find();
  }
}
