package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyGradingRecord;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyGradingRecordRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class CodiGreeting {
  record Greeting(List<String> lines, List<String> suggestions) {}
  /** 학원 업무 공간이 없는 개인 비서의 첫 인사. 학원 항목(수업·출결·채점)은 넣지 않는다. */
  static final Greeting PERSONAL = new Greeting(List.of("안녕하세요.", "오늘 무엇을 도와 드릴까요?"),
      List.of("뭘 할 수 있어?", "오늘 할 일 정리해 줘"));
  private final CodiAppAccess access;
  private final EasyTutorAccessService businesses;
  private final CodiWidgetToday schedule;
  private final EasyGradingRecordRepository gradings;

  @Transactional(readOnly = true)
  public Greeting read(AuthenticatedPrincipal principal) {
    long workspace = access.requireWorkspace(principal);
    if (workspace == CodiAppAccess.PERSONAL) return PERSONAL;
    var owner = principal.forCodiAcademy(workspace);
    var business = businesses.allowedBusinesses(owner).stream().findFirst();
    if (business.isEmpty()) return new Greeting(
        List.of("안녕하세요.", "학원 세팅부터 함께 살펴볼까요?"), List.of("학원 세팅 확인해 줘"));
    long id = business.get().businessId();
    var today = LocalDate.now(KstTime.ZONE);
    var tasks = schedule.forBusiness(id, today).lines();
    var recent = gradings.findTop10ByBusiness_BusinessIdAndStatusAndGradedOnBetweenOrderByGradedOnDescGradingIdDesc(
        id, "GRADED", today.minusDays(29), today);
    return compose(tasks, recent);
  }

  static Greeting compose(List<String> tasks, List<EasyGradingRecord> recent) {
    var topics = new LinkedHashMap<String, Integer>();
    for (var record : recent) {
      for (var item : EasyLessonRecordService.currentResult(record).wrongItems()) {
        if (item.topic() != null && !item.topic().isBlank()) topics.merge(item.topic().strip(), 1, Integer::sum);
      }
    }
    var lines = new ArrayList<String>();
    lines.add(tasks.stream().filter(s -> s.startsWith("오늘 수업")).findFirst().orElse("오늘 예정된 수업이 없어요."));
    topics.entrySet().stream().max(Map.Entry.comparingByValue()).ifPresent(t ->
        lines.add("최근 채점에서 자주 틀린 내용은 " + t.getKey() + "예요 (" + t.getValue() + "문항)."));
    var pending = tasks.stream().filter(s -> s.startsWith("채점 기다리는")).findFirst();
    lines.add(pending.orElseGet(() -> tasks.stream().filter(s -> s.startsWith("출결")).findFirst().orElse("채점을 기다리는 답지는 없어요.")));
    return new Greeting(List.copyOf(lines), pending.isPresent()
        ? List.of("채점 대기 목록 보여 줘", "오늘 출결 보여 줘") : List.of("오늘 출결 보여 줘"));
  }
}
