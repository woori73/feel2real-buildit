package f2r.tutor_solution.private_tutor_solution_back.domain.adreel;

import com.anthropic.client.AnthropicClient;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlock;
import com.anthropic.models.messages.TextBlockParam;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.ClaudeCodiChatEngine;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.claude.ClaudeClients;
import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 원장이 쓴 한 줄로 30초 광고의 대본과 장면을 쓴다. 저장은 하지 않는다. 로그에는 토큰 수만 남긴다. */
@Component
class AdReelWriter {
  private static final Logger LOG = LoggerFactory.getLogger(AdReelWriter.class);
  private static final ObjectMapper JSON = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

  static final String SYSTEM = """
      너는 한국의 작은 학원·교습소를 위한 인스타그램 릴스 광고 작가다. 원장이 적은 요청으로 30초 세로 영상(소리 없이도 읽히는 움직이는 글자)의 대본을 쓴다.

      [사실]
      - 원장이 적은 것만 사실로 쓴다. 적지 않은 숫자, 성적, 합격, 경력, 후기, 가격, 할인, 전화번호, 주소, 시간은 지어내지 않는다.
      - 「최고」「1위」「유일」「무조건」「100%」「성적 보장」 같은 말은 쓰지 않는다. 다른 학원과 견주거나 깎아내리지 않는다.
      - 학생 이름은 쓰지 않는다.
      - 빠진 정보가 있어도 되묻지 않는다. 있는 내용으로 쓰고, 빠진 것은 상담에서 알려 준다고 적는다.

      [말]
      - 학부모가 자기 일로 느낄 구체적인 말로 시작한다. 겁주지 않는다.
      - 짧고 쉬운 존댓말이나 명사로 끝낸다. 한 장면에 한 가지만 말한다. 그림 글자(이모지)는 장면에 쓰지 않는다.

      [장면] 5개를 쓴다. 꼭 필요하면 4개나 6개도 된다.
      - 첫 장면은 HOOK: big은 8~26자이고 줄바꿈(\\n)으로 두 줄까지. sub는 비워도 된다.
      - 가운데는 LIST(항목 2~3개), STEPS(차례가 있는 항목 2~3개), BIG(「6명」처럼 가장 중요한 숫자나 낱말 하나)을 섞는다. 같은 종류를 잇달아 쓰지 않는다.
      - LIST와 STEPS의 big은 4~16자, items는 하나에 8~22자. BIG의 big은 2~8자, sub는 그 뜻을 8~24자로.
      - 마지막 장면은 CALL: big은 6~18자, sub는 할 일 하나(예: 프로필 링크에서 상담 신청) 6~18자.

      [say] 장면마다 목소리로 읽을 말. 화면 글을 그대로 읽지 말고, 학부모에게 말하듯 이어지는 존댓말 한 문장으로 쓴다.
      - 한 장면에 15~36자, 모두 합쳐 150자 안팎. 화면에 없는 사실을 보태지 않는다. 학원 이름은 첫 장면이나 마지막 장면에서 한 번 말한다.
      - 숫자와 기호는 소리 나는 대로 한글로 쓴다(「6명」→「여섯 명」, 「월·수·금 5시」→「월수금 다섯 시」, 「중1」→「중학교 일 학년」).

      [caption] 인스타그램에 붙여 넣을 글. 3~6줄이고 끝에 해시태그 4~6개를 단다.
      [theme] BLUE(믿음직함), GREEN(차분함), CORAL(밝고 따뜻함), NIGHT(고등·입시) 가운데 하나.

      [music] 배경음악 분위기. BRIGHT(밝은), CALM(차분한), STRONG(힘찬), WARM(따뜻한) 가운데 하나.

      아래 모양의 JSON만 답한다.
      {"theme":"BLUE","music":"WARM","scenes":[{"kind":"HOOK","big":"","items":[],"sub":"","say":""}],"caption":""}""";

  private final AnthropicClient client;
  private final String model;

  /** 운영은 전체 스위치(anthropic.enabled)가 꺼져 있고 코디 전용 열쇠만 켜져 있다. 학생 코디와 같은 열쇠를 쓴다. */
  @Autowired
  AdReelWriter(@Value("${anthropic.enabled:false}") boolean enabled, @Value("${buildit.codi-chat.dedicated:false}") boolean dedicated,
      @Value("${buildit.codi-chat.key-file:}") String keyFile, @Value("${app.ad-reel.model:claude-sonnet-5-6}") String model) {
    this(dedicated ? ClaudeCodiChatEngine.dedicatedClient(keyFile) : enabled ? ClaudeClients.fromEnv() : null, model);
  }

  AdReelWriter(AnthropicClient client, String model) {
    this.client = client;
    this.model = model;
  }

  boolean available() {
    return client != null;
  }

  AdReelSpec write(String academy, String legal, String ask) {
    RuntimeException last = null;
    for (int i = 0; i < 2; i++) {
      try {
        return read(send("[학원 이름]\n" + academy + "\n\n[원장의 요청]\n" + ask), academy, legal);
      } catch (IllegalArgumentException e) {
        last = e; // 글자 수나 장면 차례가 어긋난 답은 한 번만 다시 받는다.
      }
    }
    throw last;
  }

  static AdReelSpec read(String text, String academy, String legal) {
    int from = text.indexOf('{'), to = text.lastIndexOf('}');
    if (from < 0 || to < from) throw new IllegalArgumentException("ad_reel_not_json");
    try {
      AdReelSpec s = JSON.readValue(text.substring(from, to + 1), AdReelSpec.class);
      return AdReelSpec.checked(new AdReelSpec(academy, s.theme(), s.scenes(), legal, s.caption(), null, s.music()));
    } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
      throw new IllegalArgumentException("ad_reel_not_json");
    }
  }

  private String send(String user) {
    Message message = client.messages().create(MessageCreateParams.builder().model(model).maxTokens(6000)
        .systemOfTextBlockParams(List.of(TextBlockParam.builder().text(SYSTEM).cacheControl(CacheControlEphemeral.builder().build()).build()))
        .addUserMessage(user).build());
    LOG.info("Ad reel script model={} inputTokens={} cacheReadTokens={} outputTokens={}", model,
        message.usage().inputTokens(), message.usage().cacheReadInputTokens().orElse(0L), message.usage().outputTokens());
    if (message.stopReason().map(r -> r.equals(StopReason.REFUSAL) || r.equals(StopReason.MAX_TOKENS)).orElse(false)) throw new IllegalArgumentException("ad_reel_not_finished");
    return message.content().stream().flatMap(b -> b.text().stream()).map(TextBlock::text).collect(Collectors.joining());
  }
}
