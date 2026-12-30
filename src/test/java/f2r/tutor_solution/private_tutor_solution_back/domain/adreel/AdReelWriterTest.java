package f2r.tutor_solution.private_tutor_solution_back.domain.adreel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.domain.adreel.AdReelSpec.Kind;
import org.junit.jupiter.api.Test;

class AdReelWriterTest {
  static final String ANSWER = """
      ```json
      {"theme":"CORAL","academy":"다른 학원","scenes":[{"kind":"HOOK","big":"첫 영어,\\n어디서부터?","items":[],"sub":""},
      {"kind":"LIST","big":"달라지는 것","items":["문법","서술형"],"sub":""},{"kind":"BIG","big":"6명","sub":"한 반"},
      {"kind":"CALL","big":"상담받아 보세요","items":null,"sub":"프로필 링크"}],"caption":"글 #중1영어"}
      ```""";

  @Test
  void givenModelAnswer_whenRead_thenAcademyAndLegalComeFromTheOwner() {
    // given / when
    var spec = AdReelWriter.read(ANSWER, "견본학원", "등록 제1호");
    // then
    assertThat(spec.academy()).isEqualTo("견본학원");
    assertThat(spec.legal()).isEqualTo("등록 제1호");
    assertThat(spec.theme()).isEqualTo("CORAL");
    assertThat(spec.scenes()).extracting(AdReelSpec.Scene::kind).containsExactly(Kind.HOOK, Kind.LIST, Kind.BIG, Kind.CALL);
    assertThat(spec.scenes().get(1).items()).containsExactly("문법", "서술형");
  }

  @Test
  void givenBrokenAnswer_whenRead_thenRefused() {
    // given / when / then
    assertThatThrownBy(() -> AdReelWriter.read("못 하겠습니다", "학원", "")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> AdReelWriter.read("{\"scenes\":[]}", "학원", "")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> AdReelWriter.read("{\"scenes\":[{\"kind\":\"VIDEO\"}]}", "학원", "")).isInstanceOf(IllegalArgumentException.class);
  }
}
