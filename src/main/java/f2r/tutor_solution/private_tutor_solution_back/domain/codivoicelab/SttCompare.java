package f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab;

import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantCatalog;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.ServiceKey;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.ServiceKeys;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivoice.CodiDictation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.LongSupplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * 받아쓰기 비교 시험(원장 2026-12-18 「사용자 소리를 정확하게 실시간으로 코디에게 전달」). 같은 녹음 하나를
 * 열쇠가 있는 엔진 모두에 동시에 보내 엔진마다 글·걸린 초·실패를 돌려준다. 한 엔진이 실패해도 나머지는 그대로 나온다.
 * 녹음과 받아쓴 글은 저장·기록하지 않는다(로그는 엔진·결과 분류·ms·글자 수만).
 */
@Service
public class SttCompare {
  /** 60초 녹음이면 webm·mp4는 1MB 안팎이다. WAV(예전 앱)도 들어가게 넉넉히 두되, Gemini 요청 20MB(base64 포함) 안쪽. */
  static final int MAX_BYTES = 8 * 1024 * 1024;
  static final long WAIT_SECONDS = 100;
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(SttCompare.class);

  /** 화면에 주는 엔진 하나의 결과. label은 「엔진 A」처럼 가린 이름(순서는 매번 섞는다). */
  public record Result(String label, String engine, String model, String status, String text, Double seconds, String error) {}

  private final List<SttEngine> engines;
  private final ExecutorService pool;
  private final LongSupplier nanos;
  private final Random random;

  @Autowired
  SttCompare(CodiDictation dictation, AssistantCatalog catalog,
      @Value("${codi.openai.key-file:}") String codiKeyFile,
      @Value("${codi.voice.stt-lab.openai-model:gpt-transcribe}") String openAiModel,
      @Value("${codi.voice.stt-lab.gemini-model:gemini-transcribe-1}") String geminiModel) {
    this(engines(dictation, CodiDictation.vocabulary(catalog.entries().stream().map(AssistantCatalog.Entry::name).toList()),
        codiKeyFile, openAiModel, geminiModel), Executors.newVirtualThreadPerTaskExecutor(), System::nanoTime, new Random());
  }

  SttCompare(List<SttEngine> engines, ExecutorService pool, LongSupplier nanos, Random random) {
    this.engines = List.copyOf(engines);
    this.pool = pool;
    this.nanos = nanos;
    this.random = random;
  }

  /** 기준선(지금 코디) + OpenAI 최신 + Gemini 받아쓰기(그대로·다듬기). 기준선과 같은 OpenAI 모델이면 한 번만. */
  static List<SttEngine> engines(CodiDictation dictation, List<String> vocabulary, String codiKeyFile,
      String openAiModel, String geminiModel) {
    SttHttp http = SttHttp.java();
    var list = new ArrayList<SttEngine>();
    list.add(new BaselineDictationEngine(dictation));
    if (!dictation.model().equals(openAiModel == null ? "" : openAiModel.strip()))
      list.add(new OpenAiTranscribeEngine(openAiModel, "ko", vocabulary, () -> openAiKey(codiKeyFile), http));
    list.add(new GeminiTranscribeEngine(geminiModel, "verbatim", "ko-KR", vocabulary, SttCompare::geminiKey, http));
    list.add(new GeminiTranscribeEngine(geminiModel, "smart", "ko-KR", vocabulary, SttCompare::geminiKey, http));
    return list;
  }

  /** 코디 ChatGPT 열쇠(금고·CODI_OPENAI_KEY_FILE) 먼저, 없으면 서버 OPENAI_API_KEY. */
  private static String openAiKey(String codiKeyFile) {
    String codi = CodiDictation.openAiKey(codiKeyFile);
    return codi != null ? codi : ServiceKeys.lookup(ServiceKey.OPENAI_API_KEY, System.getenv("OPENAI_API_KEY"));
  }

  private static String geminiKey() {
    return ServiceKeys.lookup(ServiceKey.GEMINI_API_KEY, System.getenv("GEMINI_API_KEY"));
  }

  /** 지금 부를 수 있는 엔진 id(투표 확인용으로도 쓴다). */
  public List<String> engineIds() {
    return engines.stream().map(SttEngine::id).toList();
  }

  /** 열쇠가 있는 엔진 수(화면 안내용). */
  public long availableCount() {
    return engines.stream().filter(SttEngine::available).count();
  }

  /** 같은 녹음을 모든 엔진에 동시에 보낸다. 열쇠 없는 엔진은 skipped로 맨 뒤에. */
  public List<Result> compare(byte[] audio, String contentType) {
    var running = new ArrayList<Running>();
    var skipped = new ArrayList<Result>();
    for (SttEngine engine : engines) {
      if (!engine.available()) {
        skipped.add(new Result("", engine.id(), engine.model(), "skipped", "", null, "no_key"));
        continue;
      }
      long started = nanos.getAsLong();
      running.add(new Running(engine, started, pool.submit(() -> engine.transcribe(audio, contentType))));
    }
    var done = new ArrayList<Result>();
    long deadline = nanos.getAsLong() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
    for (Running r : running) {
      Result result;
      try {
        String text = r.future().get(Math.max(0, deadline - nanos.getAsLong()), TimeUnit.NANOSECONDS);
        result = new Result("", r.engine().id(), r.engine().model(), "ok", text == null ? "" : text, seconds(r.started()), null);
      } catch (TimeoutException e) {
        r.future().cancel(true);
        result = failed(r, "timeout");
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        result = failed(r, "interrupted");
      } catch (ExecutionException e) {
        result = failed(r, code(e.getCause()));
      }
      LOG.info("Codi stt compare engine={} outcome={} ms={} chars={}", result.engine(),
          result.error() == null ? "ok" : result.error(), Math.round(result.seconds() * 1000), result.text().length());
      done.add(result);
    }
    Collections.shuffle(done, random);
    var out = new ArrayList<Result>();
    for (int i = 0; i < done.size(); i++) {
      Result r = done.get(i);
      out.add(new Result("엔진 " + (char) ('A' + i), r.engine(), r.model(), r.status(), r.text(), r.seconds(), r.error()));
    }
    out.addAll(skipped);
    return out;
  }

  private record Running(SttEngine engine, long started, Future<String> future) {}

  private Result failed(Running r, String code) {
    return new Result("", r.engine().id(), r.engine().model(), "error", "", seconds(r.started()), code);
  }

  private double seconds(long started) {
    return Math.round((nanos.getAsLong() - started) / 1e7) / 100.0;
  }

  /** 실패 원인의 짧은 분류. */
  static String code(Throwable cause) {
    if (cause instanceof SttEngine.SttFailure f) return f.code();
    if (cause instanceof ResponseStatusException s) return "http_" + s.getStatusCode().value();
    return cause == null ? "error" : cause.getClass().getSimpleName();
  }
}
