package f2r.tutor_solution.private_tutor_solution_back.domain.codivoice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.config.DemoFeatureDisabledException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class SupertonicTtsTest {

  @Test
  void given_꺼짐_또는_명령_없음_when_읽기_then_데모_비활성_예외() {
    // given
    SupertonicTts off = new SupertonicTts(false, "python3 tts_free.py", (c, t) -> 0);
    SupertonicTts noCommand = new SupertonicTts(true, " ", (c, t) -> 0);
    // when / then
    assertThatThrownBy(() -> off.speak("안녕", "M1")).isInstanceOf(DemoFeatureDisabledException.class);
    assertThatThrownBy(() -> noCommand.speak("안녕", "M1")).isInstanceOf(DemoFeatureDisabledException.class);
  }

  @Test
  void given_스크립트_성공_when_읽기_then_M1_인자로_실행하고_mp3_반환_임시파일_삭제() throws Exception {
    // given
    List<String> seen = new ArrayList<>();
    String[] conti = new String[1];
    SupertonicTts tts = new SupertonicTts(true, "python3 /opt/f2r/tts_free.py", (command, timeout) -> {
      seen.addAll(command);
      conti[0] = Files.readString(Path.of(command.get(command.indexOf("--conti") + 1)));
      Files.write(Path.of(command.get(command.indexOf("--out") + 1)), new byte[] {7, 7});
      return 0;
    });
    // when
    byte[] mp3 = tts.speak("민수 | 3시에 *왔어요", "M1");
    // then
    assertThat(mp3).containsExactly(7, 7);
    assertThat(seen.subList(0, 2)).containsExactly("python3", "/opt/f2r/tts_free.py");
    assertThat(seen).containsSequence("--voice", "M1");
    assertThat(seen.get(seen.indexOf("--out") + 1)).endsWith(".wav");
    assertThat(conti[0]).contains("민수 3시에 왔어요").doesNotContain("|");
    assertThat(Path.of(seen.get(seen.indexOf("--out") + 1)).getParent()).doesNotExist();
  }

  @Test
  void given_여러_줄_when_한번에_읽기_then_줄마다_시각을_돌려준다() {
    // given
    SupertonicTts tts = new SupertonicTts(true, "tts", (command, timeout) -> {
      Files.write(Path.of(command.get(command.indexOf("--out") + 1)), new byte[] {1});
      Files.writeString(Path.of(command.get(command.indexOf("--timeline") + 1)), "{\"segs\":[{\"start\":0.5,\"dur\":1.2},{\"start\":2.0,\"dur\":3.1}]}");
      return 0;
    });
    // when
    var track = tts.tell(List.of("하나", "둘"), "F1");
    // then
    assertThat(track.starts()).containsExactly(0.5, 2.0);
    assertThat(track.lengths()).containsExactly(1.2, 3.1);
    assertThatThrownBy(() -> tts.tell(List.of("하나"), "F1")).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void given_스크립트_실패_when_읽기_then_502() {
    // given
    SupertonicTts tts = new SupertonicTts(true, "python3 tts_free.py", (c, t) -> 1);
    // when / then
    assertThatThrownBy(() -> tts.speak("안녕", "F1")).isInstanceOf(ResponseStatusException.class).hasMessageContaining("502");
  }

  @Test
  void given_표시법_기호_when_내레이션_정리_then_일반_글로() {
    // given / when / then
    assertThat(SupertonicTts.narration("@make | *주의  하세요")).isEqualTo("make 주의 하세요");
  }
}
