package f2r.tutor_solution.private_tutor_solution_back.domain.meeting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.reactivestreams.Subscriber;
import org.reactivestreams.Subscription;
import software.amazon.awssdk.services.transcribestreaming.model.Alternative;
import software.amazon.awssdk.services.transcribestreaming.model.AudioStream;
import software.amazon.awssdk.services.transcribestreaming.model.Result;
import software.amazon.awssdk.services.transcribestreaming.model.Transcript;
import software.amazon.awssdk.services.transcribestreaming.model.TranscriptEvent;

@DisplayName("AwsTranscribeStreaming — 확정 문장만 넘기고 소리를 요청 수만큼 흘린다")
class AwsTranscribeStreamingTest {

  static Result result(String text, boolean partial) {
    return Result.builder().isPartial(partial).alternatives(Alternative.builder().transcript(text).build()).build();
  }

  @Test
  @DisplayName("부분 결과(isPartial)와 빈 문장은 버린다")
  void finalsOnly() {
    // given
    var event = TranscriptEvent.builder().transcript(Transcript.builder().results(
        result("오늘은 관계", true), result(" 오늘은 관계대명사 ", false), result(" ", false)).build()).build();
    List<String> out = new ArrayList<>();
    // when
    AwsTranscribeStreaming.finals(event, out::add);
    // then
    assertThat(out).containsExactly("오늘은 관계대명사");
  }

  @Test
  @DisplayName("스위치가 꺼져 있으면 AWS 클라이언트를 만들지 않는다")
  void disabled() {
    // given
    var transcriber = new AwsTranscribeStreaming(false, "ap-northeast-2");
    // when / then
    assertThat(transcriber.available()).isFalse();
    assertThatThrownBy(() -> transcriber.open(t -> {}, e -> {})).isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("요청(demand)만큼만 보내고, 닫으면 남은 것을 보낸 뒤 끝낸다")
  void publisherDemand() {
    // given
    var publisher = new AwsTranscribeStreaming.AudioPublisher();
    List<AudioStream> got = new ArrayList<>();
    boolean[] completed = {false};
    Subscription[] subscription = new Subscription[1];
    publisher.subscribe(new Subscriber<AudioStream>() {
      public void onSubscribe(Subscription s) { subscription[0] = s; }
      public void onNext(AudioStream a) { got.add(a); }
      public void onError(Throwable t) {}
      public void onComplete() { completed[0] = true; }
    });
    // when
    publisher.send(new byte[] {1, 2});
    publisher.send(new byte[] {3, 4});
    subscription[0].request(1);
    // then
    assertThat(got).hasSize(1);
    // when
    publisher.close();
    subscription[0].request(5);
    // then
    assertThat(got).hasSize(2);
    assertThat(completed[0]).isTrue();
  }
}
