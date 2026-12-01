package f2r.tutor_solution.private_tutor_solution_back.domain.user.dto;

public record CreateTutorRequest(
    String loginId,
    String password,
    String name,
    String nickname,
    String email,
    String phone,
    String academyName
) {
  public CreateTutorRequest(String loginId, String password, String name, String nickname, String email, String phone) {
    this(loginId, password, name, nickname, email, phone, null);
  }
}
