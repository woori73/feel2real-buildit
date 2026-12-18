package f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivoice.CodiDictation;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class SttHelpersTest {
  @Test
  void given_지금_코디_받아쓰기_when_기준선_엔진으로_부르면_then_같은_모델과_글을_그대로_쓴다() {
    // given
    CodiDictation dictation = mock(CodiDictation.class);
    when(dictation.model()).thenReturn("gpt-4o-transcribe");
    when(dictation.available()).thenReturn(true);
    when(dictation.transcribe(new byte[] {1}, "audio/webm")).thenReturn("안녕");
    var engine = new BaselineDictationEngine(dictation);

    // when / then
    assertThat(engine.id()).isEqualTo("current");
    assertThat(engine.model()).isEqualTo("gpt-4o-transcribe");
    assertThat(engine.available()).isTrue();
    assertThat(engine.transcribe(new byte[] {1}, "audio/webm")).isEqualTo("안녕");
  }

  @Test
  void given_공급자_코드_when_실패분류를_만들면_then_영문낱말만_붙인다() {
    // given / when / then
    assertThat(SttJson.failure(400, "invalid_value")).isEqualTo("http_400:invalid_value");
    assertThat(SttJson.failure(500, "문장 그대로 오류")).isEqualTo("http_500");
    assertThat(SttJson.failure(502, null)).isEqualTo("http_502");
  }

  @Test
  void given_깨진_본문_when_읽으면_then_빈객체() {
    // given
    var json = new ObjectMapper();

    // when / then
    assertThat(SttJson.parse(json, "not json").isEmpty()).isTrue();
    assertThat(SttJson.parse(json, null).isEmpty()).isTrue();
    assertThat(SttJson.mediaType("Audio/WebM; codecs=opus")).isEqualTo("audio/webm");
  }

  @Test
  void given_실패원인_when_분류하면_then_엔진코드_HTTP상태_예외이름_순() {
    // given / when / then
    assertThat(SttCompare.code(new SttEngine.SttFailure("http_429"))).isEqualTo("http_429");
    assertThat(SttCompare.code(new ResponseStatusException(HttpStatus.BAD_GATEWAY))).isEqualTo("http_502");
    assertThat(SttCompare.code(new java.io.IOException("x"))).isEqualTo("IOException");
    assertThat(SttCompare.code(null)).isEqualTo("error");
  }
}
