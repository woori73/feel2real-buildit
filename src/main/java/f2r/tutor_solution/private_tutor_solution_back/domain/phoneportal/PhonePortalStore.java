package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.time.Instant;
import java.util.Optional;

/** 내 폰 연결 저장소(V1220). 모든 읽기·쓰기는 사용자 id로 묶인다. */
public interface PhonePortalStore {
  /** 사용자 한 명의 휴대폰 한 대. tokenHash가 null이거나 revokedAt이 있으면 연결이 끊긴 상태다. */
  record Device(long userId, String tokenHash, String tokenHint, boolean enabled, Instant revokedAt, Instant lastSeen) {
    public boolean active() {
      return tokenHash != null && revokedAt == null;
    }
  }

  Optional<Device> device(long userId);

  Optional<Device> deviceByTokenHash(String tokenHash);

  /** 새 열쇠를 저장한다(있던 열쇠는 덮어써 무효가 된다). 동의 시각을 찍고 사용자 스위치를 켠다. */
  void saveToken(long userId, String tokenHash, String tokenHint, Instant now);

  void revoke(long userId, Instant now);

  void setEnabled(long userId, boolean enabled);

  void touch(long userId, Instant now);

  boolean globalEnabled();

  void setGlobal(boolean enabled, long adminId, Instant now);

  /**
   * 코디 손 학습 기록 한 걸음(V1252, 원장 승인 2026-12-19). 화면 글은 부르는 쪽이 전화번호·메일을 가려서 준다.
   * 기록하지 못해도 작업은 계속한다.
   */
  default void recordTrainStep(long userId, String runId, int step, String goal, String observation, String tool,
      String argsJson, String eye, Instant now) {}

  /** 동작 기록. 화면 글은 넣지 않는다(동작 종류·결과만). */
  void logEvent(long userId, String runId, int step, String action, String outcome, Instant now);

  /** since부터 남은 이 사용자의 그 동작 기록 수(하루 횟수 세기). */
  int eventsSince(long userId, String action, Instant since);

  /**
   * AI 비서 채널에 승인 없이 보낸 질문 한 건(V1225). 개인정보 검사를 통과한 질문만 오므로 원문(question)도 둔다.
   * 기록에 실패하면 보내지 않는다(기록 먼저).
   */
  void recordAiChannelSend(long userId, String runId, String appPackage, String channelName, String textSha256,
      int textLength, String question, Instant now);

  void saveScreen(String id, long userId, String runId, byte[] jpeg, Instant now, Instant expiresAt);

  /** 본인 것이고 아직 만료되지 않은 화면 사진만 준다. */
  Optional<byte[]> screen(String id, long userId, Instant now);

  int purgeScreens(Instant now);
}
