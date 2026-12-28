package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Base64;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ToeflGraderTest {
  /** 1초 소리 - 1.5초 쉼 - 1초 소리로 된 16kHz WAV. */
  static byte[] wav() {
    int n = 56000;
    ByteBuffer b = ByteBuffer.allocate(44 + n * 2).order(ByteOrder.LITTLE_ENDIAN);
    b.put("RIFF".getBytes()).putInt(36 + n * 2).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1)
        .putInt(16000).putInt(32000).putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt(n * 2);
    for (int i = 0; i < n; i++) b.putShort((short) (i < 16000 || i >= 40000 ? 9000 * Math.sin(i / 5.0) : 0));
    return b.array();
  }

  static String url(byte[] audio, String label) {
    return "data:" + label + ";base64," + Base64.getEncoder().encodeToString(audio);
  }

  @Test
  @DisplayName("녹음 형식은 이름표가 아니라 내용으로 알아내고, WAV는 길이와 쉼을 잰다")
  void sniffsAndMeasures() {
    // given: webm이라고 적힌 WAV와 아이폰 mp4
    byte[] mp4 = new byte[32];
    System.arraycopy("ftypM4A ".getBytes(), 0, mp4, 4, 8);
    // when
    var speech = RecordedSpeech.parse(url(wav(), "audio/webm;codecs=opus"));
    var measure = speech.measure();
    // then
    assertThat(speech.mediaType()).isEqualTo("audio/wav");
    assertThat(measure.seconds()).isEqualTo(3.5);
    assertThat(measure.longPauses()).isEqualTo(1);
    assertThat(RecordedSpeech.parse(url(mp4, "audio/webm")).mediaType()).isEqualTo("audio/mp4");
    assertThat(RecordedSpeech.parse("그냥 글")).isNull();
  }

  @Test
  @DisplayName("전체 스위치가 꺼져 있어도 코디 전용 열쇠가 있으면 채점할 수 있다(운영 설정)")
  void worksWithTheCodiKey(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
    // given: 운영처럼 anthropic.enabled=false, 코디 전용 열쇠 파일만 있다
    var key = java.nio.file.Files.writeString(dir.resolve("key"), "test-key");
    // when
    var on = new ToeflGrader(false, true, key.toString(), "m", "");
    var off = new ToeflGrader(false, false, "", "m", "");
    // then
    assertThat(on.available()).isTrue();
    assertThat(off.available()).isFalse();
  }

  @Test
  @DisplayName("따라 말하기는 들은 글을 원래 문장과 견주어 AI 채점 없이 점수를 낸다")
  void repeatIsScoredByWords() throws Exception {
    // given: 관사 하나를 빼고 말한 녹음
    var grader = new ToeflGrader(null, "m", s -> "The library opens at nine on first Monday");
    // when
    var g = grader.grade("SPEAK_REPEAT", "Repeat.", "The library opens at 9:00 on the first Monday.", url(wav(), "audio/wav"));
    // then
    assertThat(g.score()).isEqualTo(4);
    assertThat(g.heard()).contains("library");
    assertThat(g.feedback().fix().getFirst().to()).isEqualTo("the");
  }

  @Test
  @DisplayName("소리가 없는 녹음은 채점 모델을 부르지 않고 0점")
  void silenceIsZero() throws Exception {
    // given
    var grader = new ToeflGrader(null, "m", s -> "");
    // when
    var g = grader.grade("SPEAK_INTERVIEW", "Answer.", "Interviewer: Why?", url(wav(), "audio/wav"));
    // then
    assertThat(g.score()).isZero();
  }

  @Test
  @DisplayName("모델 답에서 점수와 첨삭을 읽고, 0~5 정수가 아니면 실패로 본다")
  void readsScore() throws Exception {
    // given
    String ok = "```json\n{\"score\":4,\"why\":\"좋아요\",\"good\":[\"a\",\"b\",\"c\"],\"fix\":[{\"from\":\"can sent\",\"to\":\"were sent\",\"why\":\"시제\"}],\"next\":\"n\"}\n```";
    // when
    var g = ToeflGrader.read(ok, null);
    // then
    assertThat(g.score()).isEqualTo(4);
    assertThat(g.feedback().good()).hasSize(2);
    assertThat(g.feedback().fix()).hasSize(1);
    assertThatThrownBy(() -> ToeflGrader.read("{\"score\":7}", null)).hasMessage("score_not_valid");
    assertThatThrownBy(() -> ToeflGrader.read("{\"score\":\"4\"}", null)).hasMessage("score_not_valid");
    assertThatThrownBy(() -> ToeflGrader.read("죄송합니다", null)).hasMessage("score_not_json");
  }

  @Test
  @DisplayName("채점 지시문에 단계 0~5가 모두 있고 JSON 모양이 깨지지 않는다")
  void rubricsAreComplete() {
    // given / when / then
    assertThat(ToeflRubric.SYSTEM).hasSize(6);
    ToeflRubric.SYSTEM.forEach((type, s) -> assertThat(s).doesNotContain("%s")
        .contains(type.startsWith("AP_") ? new String[] {"4: ", "0: ", "{\"rows\":"} : new String[] {"\n5:", "\n0:", "{\"score\":"}));
  }

  @Test
  void 따라_말하기를_여러_번_길게_녹음하면_낱말을_늘어놓지_않고_한_줄로_알려_준다() {
    // given: 문장을 세 번 말한 녹음
    String sentence = "The observatory will remain closed until the road is cleared.";
    // when
    var g = ToeflGrader.repeat(sentence, sentence + " " + sentence + " " + sentence);
    // then
    assertThat(g.feedback().fix()).hasSize(1);
    assertThat(g.feedback().fix().getFirst().to()).contains("한 번만");
  }

  @Test
  @DisplayName("AP 에세이는 항목 점수의 합이 점수이고, 항목 만점을 넘으면 실패로 본다")
  void apRowsAreSummed() throws Exception {
    // given
    String ok = "{\"rows\":{\"thesis\":1,\"evidence\":3,\"sophistication\":0},\"why\":\"설명이 좋습니다.\",\"good\":[],\"fix\":[],\"next\":\"\"}";
    // when
    var g = ToeflGrader.read(ok, null, 6);
    // then
    assertThat(g.score()).isEqualTo(4);
    assertThat(g.feedback().why()).startsWith("논지 1/1 · 근거와 설명 3/4 · 깊이 0/1.");
    assertThatThrownBy(() -> ToeflGrader.read(ok.replace(":3", ":5"), null, 6)).hasMessage("score_not_valid");
    assertThat(ToeflRubric.max("AP_LANG_ARGUMENT")).isEqualTo(6);
    assertThat(ToeflRubric.max("WRITE_EMAIL")).isEqualTo(5);
    assertThat(ToeflRubric.SYSTEM.get("AP_LANG_SYNTHESIS")).contains("자료 3개").doesNotContain("%s");
  }
}
