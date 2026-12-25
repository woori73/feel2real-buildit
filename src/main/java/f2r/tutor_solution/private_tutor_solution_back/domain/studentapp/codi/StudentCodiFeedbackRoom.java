package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomService;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpRedaction;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 학생이 앱에 적은 개선 의견을 비서방에 올린다(원장 지시 2026-12-24 「이름 가운데 생략하고 비서방에」).
 * 보낸 학생은 「김○수(중2)」로만 적고, 글 속 학생 이름·연락처는 가린다.
 */
@Component
public class StudentCodiFeedbackRoom {
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(StudentCodiFeedbackRoom.class);
  static final String FROM = "학생 앱 의견";
  private static final Map<String, String> KINDS = Map.of("FEEDBACK", "바라는 점", "SUGGESTION", "기능 제안", "ISSUE", "불편 신고");

  private final AssistantRoomService rooms;
  private final EasyStudentRepository students;
  private final long roomId;

  public StudentCodiFeedbackRoom(AssistantRoomService rooms, EasyStudentRepository students,
      @Value("${buildit.codi-app.feedback-room-id:1}") long roomId) {
    this.rooms = rooms;
    this.students = students;
    this.roomId = roomId;
  }

  /** 글이 없는 👍/👎는 올리지 않는다. 비서방에 못 올려도 학생 의견은 이미 학원 기록에 남아 있으므로 오류를 내지 않는다. */
  void post(StudentCodiService.Me me, StudentCodiService.Idea idea) {
    String text = StudentCodiService.trimTo(StudentCodiService.redact(idea.text()), 200);
    if (text == null) return;
    try {
      String grade = StudentCodiAdmissions.gradeLabel(me.student().getSchool(), me.grade());
      rooms.postFeedback(roomId, UUID.randomUUID().toString(), FROM, "[학생 앱 · " + KINDS.get(idea.kind()) + "]\n보낸 학생: "
          + CoordinatorService.maskName(me.student().getName()) + (grade == null || grade.isBlank() ? "" : "(" + grade + ")")
          + "\n" + hideStudents(text, me));
    } catch (RuntimeException e) {
      LOG.warn("학생 의견을 비서방에 올리지 못했습니다: {}", e.getClass().getSimpleName());
    }
  }

  /** 「김하늘」은 「하늘」이라고만 써도 가린다. */
  private String hideStudents(String text, StudentCodiService.Me me) {
    List<String> names = Stream.concat(Stream.of(me.student()), students.findAllByOrderByNameAsc().stream()).map(EasyStudent::getName).filter(Objects::nonNull)
        .map(n -> n.replaceAll("\\s+", "")).flatMap(n -> n.length() == 3 ? Stream.of(n, n.substring(1)) : Stream.of(n)).toList();
    return McpRedaction.maskNames(text, names);
  }
}
