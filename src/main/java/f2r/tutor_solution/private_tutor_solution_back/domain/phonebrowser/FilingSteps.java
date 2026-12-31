package f2r.tutor_solution.private_tutor_solution_back.domain.phonebrowser;

/** 앱 안 브라우저에서 신청이 어디까지 갔는지 알린다. kind: FSS_ 또는 FUND_ + START(화면 열림)·SUBMIT(승인하고 마지막 단추 누름)·DONE(접수 화면 확인). */
public interface FilingSteps {
  void reached(long userId, String kind);
}
