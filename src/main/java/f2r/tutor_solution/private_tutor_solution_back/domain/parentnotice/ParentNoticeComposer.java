package f2r.tutor_solution.private_tutor_solution_back.domain.parentnotice;

/** Produces an unsaved notice. Saving remains an explicit owner action. */
public interface ParentNoticeComposer {
  record Content(String title, String body) {}
  Content compose(String instruction);
}
