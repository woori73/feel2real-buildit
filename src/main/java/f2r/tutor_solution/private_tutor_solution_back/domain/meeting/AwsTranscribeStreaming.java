package f2r.tutor_solution.private_tutor_solution_back.domain.meeting;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import org.reactivestreams.Publisher;
import org.reactivestreams.Subscriber;
import org.reactivestreams.Subscription;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.transcribestreaming.TranscribeStreamingAsyncClient;
import software.amazon.awssdk.services.transcribestreaming.model.*;

/**
 * AWS Transcribe Streaming(ko-KR). 서버가 IAM Instance Profile로 인증하므로 브라우저에 AWS 키가 가지 않는다.
 * 기능 스위치(codi.meeting.enabled)가 꺼져 있으면 클라이언트를 만들지 않는다.
 */
@Component
public class AwsTranscribeStreaming implements MeetingTranscriber, AutoCloseable {
  private final TranscribeStreamingAsyncClient client;

  public AwsTranscribeStreaming(@Value("${codi.meeting.enabled:false}") boolean enabled,
      @Value("${codi.meeting.transcribe-region:ap-northeast-2}") String region) {
    this.client = enabled ? TranscribeStreamingAsyncClient.builder().region(Region.of(region)).build() : null;
  }

  @Override
  public boolean available() {
    return client != null;
  }

  @Override
  public Session open(Consumer<String> onFinal, Consumer<Throwable> onError) {
    if (client == null) throw new IllegalStateException("받아쓰기가 꺼져 있습니다.");
    var audio = new AudioPublisher();
    var request = StartStreamTranscriptionRequest.builder().languageCode(LanguageCode.KO_KR)
        .mediaEncoding(MediaEncoding.PCM).mediaSampleRateHertz(SAMPLE_RATE).build();
    var handler = StartStreamTranscriptionResponseHandler.builder()
        .subscriber(event -> {
          if (event instanceof TranscriptEvent t) finals(t, onFinal);
        })
        .onError(onError::accept).build();
    client.startStreamTranscription(request, audio, handler);
    return audio;
  }

  /** 부분 결과(isPartial)는 버리고 확정 결과만 넘긴다. */
  static void finals(TranscriptEvent event, Consumer<String> onFinal) {
    for (Result r : event.transcript().results()) {
      if (Boolean.TRUE.equals(r.isPartial()) || r.alternatives().isEmpty()) continue;
      String text = r.alternatives().get(0).transcript();
      if (text != null && !text.isBlank()) onFinal.accept(text.strip());
    }
  }

  @Override
  public void close() {
    if (client != null) client.close();
  }

  /** 받은 소리 조각을 요청 수(demand)만큼 AWS로 흘려보내는 단순 Publisher. */
  static final class AudioPublisher implements Publisher<AudioStream>, Session {
    private final ConcurrentLinkedQueue<byte[]> queue = new ConcurrentLinkedQueue<>();
    private final AtomicLong demand = new AtomicLong();
    private final AtomicBoolean closed = new AtomicBoolean();
    private volatile Subscriber<? super AudioStream> subscriber;

    @Override
    public void subscribe(Subscriber<? super AudioStream> s) {
      subscriber = s;
      s.onSubscribe(new Subscription() {
        @Override
        public void request(long n) {
          demand.addAndGet(n);
          drain();
        }

        @Override
        public void cancel() {
          closed.set(true);
        }
      });
    }

    @Override
    public void send(byte[] pcm) {
      if (closed.get() || pcm.length == 0) return;
      queue.add(pcm);
      drain();
    }

    @Override
    public void close() {
      if (closed.compareAndSet(false, true)) drain();
    }

    private synchronized void drain() {
      var s = subscriber;
      if (s == null) return;
      while (demand.get() > 0 && !queue.isEmpty()) {
        demand.decrementAndGet();
        s.onNext(AudioEvent.builder().audioChunk(SdkBytes.fromByteArray(queue.poll())).build());
      }
      if (closed.get() && queue.isEmpty()) {
        subscriber = null;
        s.onComplete();
      }
    }
  }
}
