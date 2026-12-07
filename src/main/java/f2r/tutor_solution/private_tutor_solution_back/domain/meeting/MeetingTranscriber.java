package f2r.tutor_solution.private_tutor_solution_back.domain.meeting;

import java.util.function.Consumer;

/** 한 참여자의 마이크 소리(PCM 16kHz mono s16le)를 받아 확정된 문장을 돌려주는 실시간 받아쓰기. */
public interface MeetingTranscriber {
  int SAMPLE_RATE = 16_000;

  interface Session extends AutoCloseable {
    void send(byte[] pcm);

    @Override
    void close();
  }

  boolean available();

  /** onFinal은 AWS 쪽 스레드에서 불린다. onError는 스트림이 실패로 끝났을 때. */
  Session open(Consumer<String> onFinal, Consumer<Throwable> onError);
}
