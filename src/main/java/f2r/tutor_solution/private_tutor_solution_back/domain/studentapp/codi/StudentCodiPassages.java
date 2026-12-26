package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.StudyPassages;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiStudentModels;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 학생 코디의 영어 지문 답변(원장 지시 2026-12-26 「우리 콘텐츠를 앱의 하이쿠가 답변 잘하게」).
 * 학생이 「고2 3월 33번」이나 지문 속 문장을 말하면 F2R 해설서 내용을 근거로 준다. 공개 전에는 시험 학생만 쓴다.
 */
@Component
public class StudentCodiPassages {
  static final String TOOL = "passage_guide";
  private static final String NOTE = "이 해설을 근거로 물은 것에만 짧게 답해. 문장 번호는 sentences의 n이야. exam은 내신에 나올 만한 곳, quiz의 a는 정답이야 — "
      + "문제를 내 달라고 하면 한 문제씩 내고, 답은 학생이 푼 뒤에 알려 줘. 시험지의 보기(①~⑤)와 정답 번호는 여기 없으니 그걸 물으면 보기를 적거나 사진을 찍어 달라고 해.";

  private final StudyPassages passages;
  private final boolean open;
  private final Set<Long> testers;

  public StudentCodiPassages(StudyPassages passages, @Value("${buildit.student-codi.passage-open:false}") boolean open,
      @Value("${buildit.student-codi.topic-test-students:}") String testers) {
    this.passages = passages;
    this.open = open;
    this.testers = Arrays.stream(testers.split(",")).map(String::strip).filter(s -> !s.isEmpty()).map(Long::valueOf).collect(Collectors.toSet());
  }

  /** 이 학생이 물을 수 있는 책(시험). 비어 있으면 도구를 보이지 않는다. */
  List<String> books(Long studentId) {
    return open || testers.contains(studentId) ? passages.books() : List.of();
  }

  static CodiStudentModels.ToolSpec spec(List<String> books) {
    return new CodiStudentModels.ToolSpec(TOOL,
        "영어 모의고사·부교재 지문의 F2R 해설서를 찾습니다(문장별 해석, 글의 흐름, 어법, 내신에 나올 곳, 어휘, 확인 문제). "
            + "학생이 시험·책과 문항 번호를 말하거나 지문의 영어 문장을 적으면 기억으로 답하지 말고 먼저 부르세요. "
            + "학년을 말하지 않으면 [학생]의 학년으로 봅니다. candidates가 오면 제목을 보여 주고 어느 글인지 물어보세요.",
        Map.of("type", "object", "properties", Map.of(
            "book", Map.of("type", "string", "enum", books, "description", "시험이나 책. 모르면 비움"),
            "no", Map.of("type", "string", "description", "문항 번호. 모의고사는 33, 책은 3강 5번처럼"),
            "sentence", Map.of("type", "string", "description", "학생이 적은 지문 속 영어 문장이나 구절 그대로(네 낱말 이상)")),
            "required", List.of(), "additionalProperties", false));
  }

  Map<String, Object> find(Long studentId, String book, String no, String sentence) {
    if (books(studentId).isEmpty()) throw new IllegalArgumentException("학생 코디에 없는 도구야.");
    var found = passages.find(book, no, sentence);
    if (!found.guide().isEmpty()) return Map.of("guide", found.guide(), "message", NOTE);
    if (!found.candidates().isEmpty()) return Map.of("candidates", found.candidates(), "message", "어느 글인지 학생에게 물어봐.");
    return Map.of("message", "F2R 해설서에 없는 글이야. 있다고 하지 말고, 지문을 적거나 사진을 찍어 달라고 해.");
  }
}
