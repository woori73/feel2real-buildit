package kr.co.feel2real.codi;

/**
 * 카톡 마지막 보내기 버튼을 누가 누르는가.
 *
 * <p>원장 결정 전 기본값은 {@link #OWNER_TAPS}: 코디는 시연방에 문장을 넣고 보내기 버튼 앞에서 멈춘다. 원장이 「승인하면 코디가
 * 누른다」로 결정하면 {@code -PcodiPhoneSendTap} 으로 빌드해 {@link #CODI_TAPS_AFTER_APPROVAL} 로 바꾼다. 어느 쪽이든 모델 출력은
 * 이 값을 바꾸지 못한다.
 */
enum SendPolicy {
  OWNER_TAPS,
  CODI_TAPS_AFTER_APPROVAL;

  static final String OWNER_MESSAGE = "시연방에 문장을 넣었어요. 보내기 버튼은 원장님이 직접 눌러 주세요.";

  static SendPolicy of(boolean codiTapsSend) {
    return codiTapsSend ? CODI_TAPS_AFTER_APPROVAL : OWNER_TAPS;
  }
}
