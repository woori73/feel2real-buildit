package f2r.tutor_solution.private_tutor_solution_back.domain.homepage;

import com.anthropic.client.AnthropicClient;
import com.anthropic.models.messages.Base64ImageSource;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.ImageBlockParam;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlock;
import com.anthropic.models.messages.TextBlockParam;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.ClaudeCodiChatEngine;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.claude.ClaudeClients;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 원장이 한 말과 수업 사진으로 홈페이지 글과 차례를 쓴다. 저장은 하지 않는다. 로그에는 토큰 수만 남긴다. */
@Component
class HomepageWriter {
  private static final Logger LOG = LoggerFactory.getLogger(HomepageWriter.class);
  private static final ObjectMapper JSON = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
  private static final Pattern NUMBER = Pattern.compile("\\d[\\d,]*");

  /** 쓴 내용과 원장에게 할 말 한 줄. */
  record Written(HomepageSpec spec, String note) {}

  static final String SYSTEM = """
      너는 한국의 작은 학원·교습소 홈페이지를 만드는 편집자다. 원장이 한 말, 학원 정보, 수업 사진을 보고 그 학원만의 한 장짜리 홈페이지를 쓴다. 학부모가 휴대폰으로 읽고 상담을 신청하게 하는 것이 목적이다.

      [사실]
      - 받은 글과 사진에 있는 것만 사실로 쓴다. 숫자, 성적, 합격, 경력, 후기, 가격, 시간, 주소, 전화번호는 적혀 있지 않으면 쓰지 않는다. 지어내느니 칸을 비운다.
      - 「최고」「1위」「유일」「무조건」「100%」「성적 보장」은 쓰지 않는다. 다른 학원과 견주지 않는다. 학생 이름과 학생 한 명을 알아볼 수 있는 이야기는 쓰지 않는다.
      - 빠진 것이 있어도 되묻지 않는다. note에 무엇을 알려 주면 좋은지 한 가지만 적는다. 신고번호(학원은 등록번호)나 교습비가 없으면 그것부터 적는다. 학원 광고에 꼭 넣어야 하는 것이다.

      [글]
      - title은 이 학원이 실제로 가르치는 장면이나 약속을 구체적으로 적은 한 문장이다. 14~30자, 줄바꿈(\\n)으로 두세 줄. 「체계적인 커리큘럼」「맞춤 교육」「꿈을 응원」처럼 어느 학원에나 맞는 말은 어디에도 쓰지 않는다.
      - mark는 title 안에 그대로 들어 있는 2~7자 말이다. 화면에서 이 말에 색을 준다.
      - lead는 어디서 누가 누구를 가르치는지 40~90자.
      - 쉬운 존댓말로 짧게 쓴다. 느낌표와 그림 글자(이모지)는 쓰지 않는다.

      [구획] 내용이 없는 구획은 빈 배열이나 빈 글로 둔다.
      - programs: 학년이나 목표로 나눈 수업 1~6개. who는 대상(예: 중등부), name은 8~24자, text는 무엇을 어떻게 배우는지 25~80자.
      - steps: 수업이 실제로 흘러가는 차례나 가르치는 방식 2~4개. name 8~20자, text 20~70자.
      - teacherTitle, teacherText, career: 선생님 소개. career는 받은 약력만 한 줄씩.
      - info: 교습비, 시간, 위치처럼 적힌 사실만. name은 2~8자.
      - faq: 받은 내용으로 답할 수 있는 질문만 0~5개.
      - order: steps, programs, teacher, info, faq의 차례. 이 학원에서 학부모가 먼저 궁금해할 것부터.
      - phone은 받은 전화번호. legal은 교습소 신고번호나 학원 등록번호, 교습과목처럼 받은 것만.
      - address는 인터넷 주소로 쓸 영문 소문자·숫자 4~20자. 학원 이름을 소리 나는 대로 적거나 뜻이 통하는 말로.

      [사진] 사진마다 p1, p2 같은 번호가 있다. heroPhoto에는 가르치는 장면이 가장 잘 보이는 사진, steps의 photo에는 그 글과 맞는 사진, teacherPhoto에는 선생님이 보이는 사진 번호를 적는다. 한 사진은 한 번만 쓰고, 맞는 사진이 없으면 비운다. 사진에 없는 것을 있다고 쓰지 않는다. 흐리거나 글씨만 찍힌 사진은 heroPhoto로 쓰지 않는다.

      [모양] look은 NOTE(공책처럼 밝고 친근함), POSTER(사진이 크고 힘 있음), CALM(책처럼 차분함) 가운데 하나. color는 NAVY, GREEN, CORAL, INK 가운데 하나. 원장이 느낌을 말했으면 그것을 따른다.

      [고치기] 지금 홈페이지가 함께 오면 원장이 말한 것만 고치고 나머지 글, 사진 자리, 차례, look, color는 그대로 둔다. 원장이 고쳐 달라는 말 없이 묻기만 했으면 page는 그대로 두고 note에 답한다.

      note는 원장에게 하는 말 한 문장(80자까지)이다. 만들었으면 무엇을 앞에 세웠는지, 고쳤으면 무엇을 바꿨는지 적는다.

      아래 모양의 JSON만 답한다.
      {"note":"","page":{"look":"NOTE","color":"NAVY","title":"","mark":"","lead":"","heroPhoto":"","order":["steps","programs","teacher","info","faq"],"programsTitle":"","programs":[{"who":"","name":"","text":""}],"stepsTitle":"","steps":[{"name":"","text":"","photo":""}],"teacherTitle":"","teacherText":"","teacherPhoto":"","career":[""],"info":[{"name":"","text":""}],"faq":[{"q":"","a":""}],"phone":"","legal":"","address":""}}""";

  private final AnthropicClient client;
  private final String model;

  /** 운영은 전체 스위치(anthropic.enabled)가 꺼져 있고 코디 전용 열쇠만 켜져 있다. */
  @Autowired
  HomepageWriter(@Value("${anthropic.enabled:false}") boolean enabled, @Value("${buildit.codi-chat.dedicated:false}") boolean dedicated,
      @Value("${buildit.codi-chat.key-file:}") String keyFile, @Value("${app.homepage.model:claude-sonnet-5-6}") String model) {
    this(dedicated ? ClaudeCodiChatEngine.dedicatedClient(keyFile) : enabled ? ClaudeClients.fromEnv() : null, model);
  }

  HomepageWriter(AnthropicClient client, String model) {
    this.client = client;
    this.model = model;
  }

  boolean available() {
    return client != null;
  }

  /** @param now 지금 홈페이지. 처음 만들면 null. @param tokens 사진 token, @param photos 같은 차례의 JPEG. */
  Written write(String facts, String ask, HomepageSpec now, List<String> tokens, List<byte[]> photos) {
    String user = "[학원 정보]\n" + facts + (now == null ? "" : "\n\n[지금 홈페이지]\n" + now.photos(t -> number(tokens, t), List.of()).json()) + "\n\n[원장의 말]\n" + ask;
    String known = facts + "\n" + ask + (now == null ? "" : "\n" + now.words()), again = "";
    for (int i = 0; ; i++) {
      try {
        return read(send(user + again, photos), known, now, tokens);
      } catch (IllegalArgumentException e) {
        if (i == 1) throw e;
        again = "\n\n[다시] 방금 답은 쓸 수 없었다: " + e.getMessage() + " 이것을 고쳐 JSON 전체를 다시 답한다."; // 한 번만 다시 받는다.
      }
    }
  }

  static Written read(String text, String known, HomepageSpec now, List<String> tokens) {
    int from = text.indexOf('{'), to = text.lastIndexOf('}');
    if (from < 0 || to < from) throw new IllegalArgumentException("JSON이 아니다.");
    try {
      JsonNode root = JSON.readTree(text.substring(from, to + 1));
      HomepageSpec raw = JSON.treeToValue(root.path("page"), HomepageSpec.class);
      if (raw == null) throw new IllegalArgumentException("page가 없다.");
      List<String> used = new ArrayList<>();
      HomepageSpec spec = HomepageSpec.checked(raw.photos(p -> {
        String token = p.matches("p\\d{1,2}") && Integer.parseInt(p.substring(1)) >= 1 && Integer.parseInt(p.substring(1)) <= tokens.size() ? tokens.get(Integer.parseInt(p.substring(1)) - 1) : "";
        if (token.isEmpty() || used.contains(token)) return "";
        used.add(token);
        return token;
      }, List.of()));
      List<String> rest = tokens.stream().filter(t -> !used.contains(t)).toList();
      spec = HomepageSpec.checked(spec.photos(p -> p, rest));
      String made = invented(spec.words(), known);
      if (made != null) throw new IllegalArgumentException("받은 글에 없는 숫자 「" + made + "」를 썼다.");
      if (now != null && spec.address().isEmpty()) spec = spec.address(now.address());
      String note = root.path("note").asText("").strip();
      return new Written(spec, note.length() > 200 ? note.substring(0, 200) : note);
    } catch (JsonProcessingException e) {
      throw new IllegalArgumentException("JSON을 읽을 수 없다.");
    }
  }

  /** 받은 글에 없는 두 자리 이상 숫자를 찾는다. 없으면 null. */
  static String invented(String words, String known) {
    String have = known.replace(",", "");
    Matcher m = NUMBER.matcher(words);
    while (m.find()) {
      String n = m.group().replace(",", "");
      if (n.length() >= 2 && !Pattern.compile("(?<!\\d)" + n + "(?!\\d)").matcher(have).find()) return m.group();
    }
    return null;
  }

  private static String number(List<String> tokens, String token) {
    int i = tokens.indexOf(token);
    return i < 0 ? "" : "p" + (i + 1);
  }

  private String send(String user, List<byte[]> photos) {
    List<ContentBlockParam> blocks = new ArrayList<>();
    for (int i = 0; i < photos.size(); i++) {
      blocks.add(ContentBlockParam.ofText(TextBlockParam.builder().text("p" + (i + 1)).build()));
      blocks.add(ContentBlockParam.ofImage(ImageBlockParam.builder().source(Base64ImageSource.builder()
          .mediaType(Base64ImageSource.MediaType.IMAGE_JPEG).data(Base64.getEncoder().encodeToString(photos.get(i))).build()).build()));
    }
    blocks.add(ContentBlockParam.ofText(TextBlockParam.builder().text(user).build()));
    Message message = client.messages().create(MessageCreateParams.builder().model(model).maxTokens(10_000)
        .systemOfTextBlockParams(List.of(TextBlockParam.builder().text(SYSTEM).cacheControl(CacheControlEphemeral.builder().build()).build()))
        .addUserMessageOfBlockParams(blocks).build());
    LOG.info("Homepage written model={} photos={} inputTokens={} cacheReadTokens={} outputTokens={}", model, photos.size(),
        message.usage().inputTokens(), message.usage().cacheReadInputTokens().orElse(0L), message.usage().outputTokens());
    if (message.stopReason().map(r -> r.equals(StopReason.REFUSAL) || r.equals(StopReason.MAX_TOKENS)).orElse(false)) throw new IllegalArgumentException("답이 끝나지 않았다.");
    return message.content().stream().flatMap(b -> b.text().stream()).map(TextBlock::text).collect(Collectors.joining());
  }
}
