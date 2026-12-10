package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/** Only section roles and layout survive publication. Never persist extracted free text. */
final class CodiTemplateOutline {
  enum Kind {
    PARENT_NOTICE("학부모 안내문"), ATTENDANCE("출결 안내"), TUITION("수납 안내"),
    CHECKLIST("업무 체크리스트"), HOMEPAGE("홈페이지 섹션");
    final String label;
    Kind(String label) { this.label = label; }
  }

  enum Layout { HEADING, PARAGRAPH, ITEM }

  enum Section {
    GREETING("안녕하세요. {학원}입니다.", "안녕|인사"),
    CLASS_CHANGE("{일정}에 {사유}로 수업 시간을 {변경 시간}으로 조정합니다.", "수업.{0,25}(이후|변경|조정)|수업 시간.{0,15}바뀌"),
    SCHEDULE("{일정}에 진행합니다.", "시간|요일|일시|일정|개강|휴강|[0-9]+월|[0-9]+일"),
    ATTENDANCE("출결이 바뀔 때 {절차}를 따라 주세요.", "출결|출석|결석|지각|등원|하원"),
    PAYMENT("수납은 {학원 수납 규칙}에 따라 안내드립니다.", "[0-9]+(?:만|천)?원|납부|수납|계좌|입금|송금|수강료"),
    LOCATION("{장소}에서 진행합니다.", "장소|찾아오|주소|오시는 길"),
    MATERIALS("{준비물}을 챙겨 주세요.", "준비|교재|지참|필기구"),
    ACTION("{확인하거나 해야 할 일}을 부탁드립니다.", "신청|회신|제출|응답|확인|부탁"),
    CONTACT("문의는 {학원 문의 채널}로 부탁드립니다.", "연락|문의|상담|전화|카톡|안내 채널"),
    INTRO("{학원}의 {수업 또는 소개 내용}입니다.", "소개|커리큘럼|특징|과정|수업"),
    ENDING("함께해 주셔서 감사합니다.", "감사|고맙"),
    TOPIC("{안내 또는 업무 내용}을 알려 드립니다.", ".*");

    final String sentence;
    final Pattern cue;
    Section(String sentence, String cue) { this.sentence = sentence; this.cue = Pattern.compile(cue); }
  }

  record Block(Layout layout, Section section) {}
  record Outline(Kind kind, List<Block> blocks) {
    List<String> sentences() {
      return blocks.stream().map(block -> switch (block.layout()) {
        case HEADING -> "제목 · " + block.section().sentence;
        case ITEM -> "• " + block.section().sentence;
        case PARAGRAPH -> block.section().sentence;
      }).toList();
    }
  }

  private static final Pattern HEADING = Pattern.compile("^#{1,6}\\s|^\\[[^]]+]$");
  private static final Pattern ITEM = Pattern.compile("^(?:[-*•☐]\\s|[0-9]+[.)]\\s)");

  static Outline from(Kind kind, String source) {
    return new Outline(kind, Arrays.stream(source.strip().split("\\R+|(?<=[.!?。]) +"))
        .map(String::strip).filter(text -> !text.isBlank()).limit(100).map(CodiTemplateOutline::block).toList());
  }

  private static Block block(String line) {
    Layout layout = HEADING.matcher(line).find() ? Layout.HEADING
        : ITEM.matcher(line).find() ? Layout.ITEM : Layout.PARAGRAPH;
    var section = Arrays.stream(Section.values()).filter(role -> role.cue.matcher(line).find())
        .findFirst().orElse(Section.TOPIC);
    return new Block(layout, section);
  }

  private CodiTemplateOutline() {}
}
