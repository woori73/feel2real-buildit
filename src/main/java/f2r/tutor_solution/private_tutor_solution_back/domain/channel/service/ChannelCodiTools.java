package f2r.tutor_solution.private_tutor_solution_back.domain.channel.service;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.config.ChannelProperties;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.controller.ChannelRequests;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPlatform;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPost;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 코디(Claude) 도구 7개: 정의(JSON 스키마)와 실행. 코디 엔진(#1496)의 MCP 게이트웨이가 머지된 뒤 그쪽 목록에
 * {@link #definitions()}를 더하고 {@link #NAMES}에 든 이름을 {@link #call}로 넘기면 연결된다(이 PR은 엔진 파일을 건드리지 않음).
 * 쓰기는 모두 두 번 부르기: confirmToken 없이 → 요약·카드, 원장이 동의하면 같은 토큰으로 → 실행.
 */
@Component
public class ChannelCodiTools {

  public static final String SCHEDULE = "f2r_channel_schedule";
  public static final String POSTS = "f2r_channel_posts";
  public static final String PUBLISH = "f2r_channel_publish";
  public static final String POST_EDIT = "f2r_channel_post_edit";
  public static final String REPORT = "f2r_channel_report";
  public static final String REPLY = "f2r_channel_reply";
  public static final String ACCOUNTS = "f2r_channel_accounts";
  public static final Set<String> NAMES = Set.of(SCHEDULE, POSTS, PUBLISH, POST_EDIT, REPORT, REPLY, ACCOUNTS);

  private final ChannelProperties properties;
  private final ChannelAccountService accounts;
  private final ChannelScheduleService schedules;
  private final ChannelPipeline pipeline;
  private final ChannelInsightsService insights;

  public ChannelCodiTools(ChannelProperties properties, ChannelAccountService accounts, ChannelScheduleService schedules,
      ChannelPipeline pipeline, ChannelInsightsService insights) {
    this.properties = properties;
    this.accounts = accounts;
    this.schedules = schedules;
    this.pipeline = pipeline;
    this.insights = insights;
  }

  public List<Map<String, Object>> definitions() {
    Map<String, Object> str = Map.of("type", "string");
    Map<String, Object> id = Map.of("type", "integer", "minimum", 1);
    Map<String, Object> bool = Map.of("type", "boolean");
    Map<String, Object> days = Map.of("type", "array", "items", Map.of("type", "string",
        "enum", List.of("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")));
    Map<String, Object> platforms = Map.of("type", "array", "items", Map.of("type", "string", "enum", List.of("YOUTUBE", "INSTAGRAM")));
    Map<String, Object> scheduleProps = new LinkedHashMap<>();
    scheduleProps.put("action", Map.of("type", "string", "enum", List.of("draft", "create", "list", "update", "delete", "run_now")));
    scheduleProps.put("text", str);
    scheduleProps.put("topic", str);
    scheduleProps.put("days", days);
    scheduleProps.put("time", Map.of("type", "string", "pattern", "^\\d{1,2}:\\d{2}$"));
    scheduleProps.put("platforms", platforms);
    scheduleProps.put("format", Map.of("type", "string", "enum", List.of("SHORTS", "LECTURE")));
    scheduleProps.put("lengthSec", Map.of("type", "integer", "minimum", 20, "maximum", 600));
    scheduleProps.put("confirmToken", str);
    scheduleProps.put("scheduleId", id);
    scheduleProps.put("enabled", bool);
    scheduleProps.put("autoPublish", bool);
    return List.of(
        tool(SCHEDULE, "유튜브·인스타에 인강 쇼츠를 꾸준히 올리는 예약. 「매주 월·목에 인강 쇼츠 올려 줘」면 action=draft로 요일·시각·채널·주제를"
            + " 정리해 원장에게 요약을 보여 주고, 동의하면 같은 값 + confirmToken으로 action=create. 회차마다 Claude가 제목·설명·해시태그·콘티 초안을"
            + " 만들고 인강을 제작해 미리보기 카드로 보여 준다(기본 검토 후 발행). autoPublish는 원장이 켜라고 할 때만 update로 켠다."
            + " list·update(enabled·autoPublish·요일·시각·주제)·delete(예약만, 지난 기록 유지)·run_now(오늘 회차 바로).", scheduleProps, List.of("action")),
        tool(POSTS, "채널 게시물 미리보기 카드 목록(PREPARING 제작 중·REVIEW 검토 대기·PUBLISHED 등). 원장에게 REVIEW 카드를 보여 주고 「올려」를 받는다.",
            Map.of("status", Map.of("type", "string", "enum", List.of("PREPARING", "REVIEW", "APPROVED", "PUBLISHING", "PUBLISHED", "FAILED", "DISCARDED")),
                "postId", id), List.of()),
        tool(PUBLISH, "원장 「올려」. confirmToken 없이 부르면 카드만(올리지 않음). 원장이 분명히 동의하면 카드의 confirmToken으로 다시 불러 발행을 시작한다."
            + " 동의 전에는 올렸다고 말하지 않는다.", Map.of("postId", id, "confirmToken", str), List.of("postId")),
        tool(POST_EDIT, "올리기 전 게시물의 제목·설명·해시태그를 고치거나(discard=true면 버림), 이미 완성된 인강(lectureJobId)을 영상으로 붙인다."
            + " 과장·광고 표현과 학생 실명은 쓰지 않는다.", Map.of("postId", id, "title", str, "description", str, "hashtags", str,
                "discard", bool, "lectureJobId", str), List.of("postId")),
        tool(REPORT, "채널별 조회수·좋아요·댓글 주간 보고와 승인 대기 답글 초안. refresh=true면 지금 통계를 다시 모은다.",
            Map.of("refresh", bool), List.of()),
        tool(REPLY, "댓글 답글 초안 게시·수정·버리기. confirmToken 없이 → 카드, 원장 동의 후 같은 토큰으로 → 원장 계정으로 게시."
            + " reply로 문구를 고치면 토큰이 바뀐다.", Map.of("replyId", id, "confirmToken", str, "reply", str, "discard", bool), List.of("replyId")),
        tool(ACCOUNTS, "유튜브·인스타 연결 상태. connect=YOUTUBE|INSTAGRAM이면 계정 주인이 직접 열 공식 로그인 주소를 준다."
            + " 코디는 비밀번호를 묻거나 입력하지 않는다.", Map.of("connect", Map.of("type", "string", "enum", List.of("YOUTUBE", "INSTAGRAM"))), List.of()));
  }

  @SuppressWarnings("unchecked")
  public Object call(AuthenticatedPrincipal p, String name, Map<String, Object> args) {
    if (!properties.isEnabled()) return Map.of("error", "코디 채널 관리 기능이 꺼져 있습니다.");
    if (p == null || !("TUTOR".equals(p.role()) || "ADMIN".equals(p.role()))) {
      return Map.of("error", "학원 원장·관리자만 쓸 수 있습니다.");
    }
    Long owner = p.userId();
    Map<String, Object> a = args == null ? Map.of() : args;
    try {
      return switch (name) {
        case SCHEDULE -> schedule(owner, a);
        case POSTS -> a.get("postId") != null ? pipeline.card(pipeline.requireOwn(owner, id(a, "postId")))
            : pipeline.list(owner, a.get("status") == null ? null : ChannelPost.Status.valueOf(String.valueOf(a.get("status"))))
                .stream().map(pipeline::card).toList();
        case PUBLISH -> pipeline.approve(owner, id(a, "postId"), ChannelRequests.str(a, "confirmToken"));
        case POST_EDIT -> postEdit(owner, a);
        case REPORT -> report(owner, Boolean.TRUE.equals(ChannelRequests.bool(a, "refresh")));
        case REPLY -> reply(owner, a);
        case ACCOUNTS -> a.get("connect") != null
            ? Map.of("authorizeUrl", accounts.authorizeUrl(owner, ChannelPlatform.parse(String.valueOf(a.get("connect")))),
                "message", "계정 주인이 이 주소를 열어 직접 로그인·동의해 주세요.")
            : Map.of("accounts", accounts.views(owner));
        default -> Map.of("error", "unknown_tool");
      };
    } catch (IllegalArgumentException | IllegalStateException e) {
      return Map.of("error", String.valueOf(e.getMessage()));
    }
  }

  private Object schedule(Long owner, Map<String, Object> a) {
    String action = String.valueOf(a.getOrDefault("action", "draft"));
    return switch (action) {
      case "draft" -> a.get("text") != null && a.get("days") == null
          ? schedules.draftFromText(owner, String.valueOf(a.get("text")))
          : schedules.draft(owner, ChannelRequests.spec(a));
      case "create" -> {
        Map<String, Object> v = ChannelScheduleService.view(schedules.create(owner, ChannelRequests.spec(a), ChannelRequests.str(a, "confirmToken")));
        v.put("message", "예약했습니다. 회차마다 미리보기 카드를 보여 드립니다.");
        yield v;
      }
      case "list" -> schedules.list(owner).stream().map(ChannelScheduleService::view).toList();
      case "update" -> ChannelScheduleService.view(schedules.update(owner, id(a, "scheduleId"),
          ChannelRequests.bool(a, "enabled"), ChannelRequests.bool(a, "autoPublish"), ChannelRequests.patch(a)));
      case "delete" -> {
        schedules.delete(owner, id(a, "scheduleId"));
        yield Map.of("deleted", id(a, "scheduleId"));
      }
      case "run_now" -> pipeline.runNow(owner, schedules.requireOwn(owner, id(a, "scheduleId"))).stream().map(pipeline::card).toList();
      default -> throw new IllegalArgumentException("action은 draft·create·list·update·delete·run_now 중 하나입니다.");
    };
  }

  private Object postEdit(Long owner, Map<String, Object> a) {
    Long postId = id(a, "postId");
    if (Boolean.TRUE.equals(ChannelRequests.bool(a, "discard"))) return pipeline.card(pipeline.discard(owner, postId));
    if (a.get("lectureJobId") != null) return pipeline.card(pipeline.attachLecture(owner, postId, ChannelRequests.str(a, "lectureJobId")));
    return pipeline.card(pipeline.edit(owner, postId, ChannelRequests.str(a, "title"), ChannelRequests.str(a, "description"),
        ChannelRequests.str(a, "hashtags")));
  }

  private Object report(Long owner, boolean refresh) {
    Map<String, Object> out = new LinkedHashMap<>();
    if (refresh) {
      out.put("report", ChannelInsightsService.view(insights.refresh(owner)));
    } else {
      insights.latest(owner).ifPresentOrElse(r -> out.put("report", ChannelInsightsService.view(r)),
          () -> out.put("report", Map.of("text", "아직 보고가 없습니다.")));
    }
    out.put("replyDrafts", insights.drafts(owner).stream().map(insights::replyView).toList());
    return out;
  }

  private Object reply(Long owner, Map<String, Object> a) {
    Long replyId = id(a, "replyId");
    if (Boolean.TRUE.equals(ChannelRequests.bool(a, "discard"))) return insights.replyView(insights.discardReply(owner, replyId));
    if (a.get("reply") != null) return insights.replyView(insights.editReply(owner, replyId, ChannelRequests.str(a, "reply")));
    return insights.approveReply(owner, replyId, ChannelRequests.str(a, "confirmToken"));
  }

  private static Long id(Map<String, Object> a, String key) {
    Object v = a.get(key);
    if (v == null) throw new IllegalArgumentException(key + "가 필요합니다.");
    try {
      return v instanceof Number n ? n.longValue() : Long.parseLong(String.valueOf(v).trim());
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException(key + "는 숫자여야 합니다.");
    }
  }

  private static Map<String, Object> tool(String name, String description, Map<String, Object> props, List<String> required) {
    Map<String, Object> schema = new LinkedHashMap<>();
    schema.put("type", "object");
    schema.put("properties", props);
    schema.put("required", required);
    schema.put("additionalProperties", false);
    Map<String, Object> t = new LinkedHashMap<>();
    t.put("name", name);
    t.put("description", description);
    t.put("inputSchema", schema);
    return t;
  }
}
