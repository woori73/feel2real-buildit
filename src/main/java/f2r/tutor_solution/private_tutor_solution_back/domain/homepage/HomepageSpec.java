package f2r.tutor_solution.private_tutor_solution_back.domain.homepage;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * 말로 만든 홈페이지 한 장의 내용. {@code builderDraft.pageJson}에 JSON으로 담기고, 그리는 일은 {@code academy_page.js}가 한다.
 * 사진 칸에는 {@code homepage_photos.token}만 둔다. 글은 모두 원문이고 화면이 이스케이프한다.
 */
public record HomepageSpec(String look, String color, String title, String mark, String lead, String heroPhoto, List<String> order,
    String programsTitle, List<Program> programs, String stepsTitle, List<Step> steps, String teacherTitle, String teacherText,
    String teacherPhoto, List<String> career, List<Info> info, List<Faq> faq, List<String> gallery, String phone, String legal, String address) {

  public record Program(String who, String name, String text) {}

  public record Step(String name, String text, String photo) {}

  public record Info(String name, String text) {}

  public record Faq(String q, String a) {}

  static final Set<String> LOOKS = Set.of("NOTE", "POSTER", "CALM"), COLORS = Set.of("NAVY", "GREEN", "CORAL", "INK");
  static final List<String> PARTS = List.of("steps", "programs", "teacher", "info", "faq");
  static final int MAX_PHOTOS = 10, MAX_JSON = 14_000;
  private static final ObjectMapper JSON = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

  /** 저장해도 되는 모양으로 다듬는다. 꼭 있어야 할 글이 없거나 너무 길면 IllegalArgumentException. */
  static HomepageSpec checked(HomepageSpec s) {
    if (s == null) throw new IllegalArgumentException("홈페이지 내용이 비어 있어요.");
    String title = need(s.title, 60, "큰 제목"), mark = text(s.mark, 20, "밑줄 칠 말");
    if (!mark.isEmpty() && (!title.contains(mark) || mark.contains("\n"))) mark = "";
    List<Program> programs = each(s.programs, 6, "수업", p -> new Program(text(p.who, 24, "수업 대상"), need(p.name, 36, "수업 이름"), text(p.text, 140, "수업 설명")));
    List<Step> steps = each(s.steps, 4, "수업 방식", p -> new Step(need(p.name, 36, "수업 방식"), text(p.text, 140, "수업 방식 설명"), photo(p.photo)));
    List<Info> info = each(s.info, 8, "안내", p -> new Info(need(p.name, 12, "안내 이름"), need(p.text, 160, "안내 글")));
    List<Faq> faq = each(s.faq, 6, "자주 묻는 질문", p -> new Faq(need(p.q, 60, "질문"), need(p.a, 240, "답")));
    List<String> career = each(s.career, 8, "약력", c -> need(c, 70, "약력"));
    List<String> order = new ArrayList<>();
    for (String part : s.order == null ? List.<String>of() : s.order) if (PARTS.contains(part) && !order.contains(part)) order.add(part);
    for (String part : PARTS) if (!order.contains(part)) order.add(part);
    List<String> gallery = (s.gallery == null ? List.<String>of() : s.gallery).stream().filter(Objects::nonNull).map(HomepageSpec::photo).filter(p -> !p.isEmpty()).distinct().limit(MAX_PHOTOS).toList();
    String address = text(s.address, 30, "주소");
    return new HomepageSpec(LOOKS.contains(s.look) ? s.look : "NOTE", COLORS.contains(s.color) ? s.color : "NAVY", title, mark, need(s.lead, 160, "첫 소개"),
        photo(s.heroPhoto), List.copyOf(order), text(s.programsTitle, 40, "수업 제목"), programs, text(s.stepsTitle, 40, "수업 방식 제목"), steps,
        text(s.teacherTitle, 50, "선생님 제목"), text(s.teacherText, 300, "선생님 소개"), photo(s.teacherPhoto), career, info, faq, gallery,
        text(s.phone, 20, "전화번호").replaceAll("[^0-9+-]", ""), text(s.legal, 200, "맨 아래 글"), address.matches("[a-z0-9][a-z0-9-]{1,28}[a-z0-9]") ? address : "");
  }

  /** 저장된 글을 읽는다. 모양이 틀리면 IllegalArgumentException. */
  public static HomepageSpec read(String json) {
    if (json == null || json.length() > MAX_JSON) throw new IllegalArgumentException("홈페이지 내용이 너무 길어요.");
    try {
      return checked(JSON.readValue(json, HomepageSpec.class));
    } catch (JsonProcessingException e) {
      throw new IllegalArgumentException("홈페이지 내용을 읽을 수 없어요.");
    }
  }

  String json() {
    try {
      return JSON.writeValueAsString(this);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException(e);
    }
  }

  HomepageSpec dressed(String look, String color) {
    return checked(new HomepageSpec(look == null ? this.look : look, color == null ? this.color : color, title, mark, lead, heroPhoto, order, programsTitle, programs, stepsTitle, steps,
        teacherTitle, teacherText, teacherPhoto, career, info, faq, gallery, phone, legal, address));
  }

  HomepageSpec address(String address) {
    return new HomepageSpec(look, color, title, mark, lead, heroPhoto, order, programsTitle, programs, stepsTitle, steps, teacherTitle, teacherText, teacherPhoto, career, info, faq,
        gallery, phone, legal, address);
  }

  /** 사진 칸만 바꾼다. 사진을 지우거나, AI에게 보일 짧은 번호와 실제 사진을 맞바꿀 때 쓴다. */
  HomepageSpec photos(UnaryOperator<String> to, List<String> gallery) {
    return new HomepageSpec(look, color, title, mark, lead, to.apply(blank(heroPhoto)), order, programsTitle, programs, stepsTitle,
        (steps == null ? List.<Step>of() : steps).stream().map(s -> new Step(s.name, s.text, to.apply(blank(s.photo)))).toList(),
        teacherTitle, teacherText, to.apply(blank(teacherPhoto)), career, info, faq, gallery, phone, legal, address);
  }

  /** 자리가 정해진 사진. 나머지는 {@code gallery}로 보인다. */
  Set<String> placed() {
    Set<String> used = new java.util.HashSet<>(steps.stream().map(Step::photo).toList());
    used.add(heroPhoto);
    used.add(teacherPhoto);
    used.remove("");
    return used;
  }

  /** 화면에 보이는 모든 글. 없는 사실을 지어냈는지 볼 때 쓴다. */
  String words() {
    StringBuilder b = new StringBuilder(String.join("\n", title, lead, programsTitle, stepsTitle, teacherTitle, teacherText, phone, legal));
    programs.forEach(p -> b.append('\n').append(p.who).append('\n').append(p.name).append('\n').append(p.text));
    steps.forEach(p -> b.append('\n').append(p.name).append('\n').append(p.text));
    info.forEach(p -> b.append('\n').append(p.name).append('\n').append(p.text));
    faq.forEach(p -> b.append('\n').append(p.q).append('\n').append(p.a));
    career.forEach(c -> b.append('\n').append(c));
    return b.toString();
  }

  private static <T> List<T> each(List<T> rows, int max, String what, UnaryOperator<T> check) {
    if (rows == null) return List.of();
    if (rows.size() > max) throw new IllegalArgumentException(what + "은(는) " + max + "개까지예요.");
    return rows.stream().filter(Objects::nonNull).map(check).toList();
  }

  private static String need(String value, int max, String what) {
    String s = text(value, max, what);
    if (s.isEmpty()) throw new IllegalArgumentException(what + "이(가) 비어 있어요.");
    return s;
  }

  private static String text(String value, int max, String what) {
    String s = blank(value).replace("\r", "").strip();
    if (s.length() > max) throw new IllegalArgumentException(what + "은(는) " + max + "자까지예요.");
    return s;
  }

  private static String photo(String value) {
    return blank(value).matches("[0-9a-f]{32}") ? value : "";
  }

  private static String blank(String s) {
    return s == null ? "" : s;
  }
}
// 관련 시험 고르기 시간 재기용(합치지 않음)
