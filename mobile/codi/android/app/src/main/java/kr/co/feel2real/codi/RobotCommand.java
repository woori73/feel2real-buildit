package kr.co.feel2real.codi;

import java.util.Set;
import java.util.regex.Pattern;

/** The user's complete utterance authorizes exactly one matching ThinQ operation. */
enum RobotCommand {
  START(
      "청소 시작",
      "(?:청소(?:를)?(?:시작|시켜)|청소기(?:를)?(?:켜|돌려))",
      Set.of("청소 시작", "청소하기", "시작"),
      Set.of("청소 중", "청소중", "청소 중입니다"),
      "청소 시작했어요"),
  STOP(
      "청소 정지",
      "(?:(?:청소|청소기)(?:를)?(?:정지|중지|멈춰|멈추게))",
      Set.of("청소 정지", "청소 중지", "일시정지", "일시 정지", "정지"),
      Set.of("정지", "일시 정지 중", "청소 정지됨", "청소 일시정지", "청소 중지됨"),
      "청소를 멈췄어요"),
  DOCK(
      "충전대 복귀",
      "(?:(?:로봇청소기|청소기)?(?:를)?충전대(?:로)?(?:복귀|보내|돌려보내))",
      Set.of("충전대 복귀", "충전대로 복귀", "충전대로 이동", "충전대 복귀하기"),
      Set.of("충전대 복귀 중", "충전대로 이동 중", "충전 중", "충전중"),
      "충전대로 복귀하고 있어요");
  final String action, success;
  final Set<String> controls, statuses;
  private final Pattern request;

  RobotCommand(
      String action, String words, Set<String> controls, Set<String> statuses, String success) {
    this.action = action;
    this.success = success;
    this.controls = controls;
    this.statuses = statuses;
    request =
        Pattern.compile(
            "(?:코디야[,，]?)?(?:교실(?:의)?)?(?:로봇)?" + words + "(?:해|시켜)?(?:줘|주세요|해줘|해주세요|줘요)$");
  }

  static RobotCommand parse(String utterance) {
    if (utterance == null) return null;
    String text = utterance.trim().replaceAll("[.!。]+$", "").replaceAll("\\s+", "");
    for (RobotCommand command : values())
      if (command.request.matcher(text).matches()) return command;
    return null;
  }

  static boolean deviceLabel(String label) {
    return Set.of("교실 로봇청소기", "교실 로봇 청소기", "로봇청소기", "로봇 청소기").contains(label);
  }
}
