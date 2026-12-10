package f2r.tutor_solution.private_tutor_solution_back.domain.user.dto;

/** 「코디 시작하기」 하나로 합친 가입(2026-12-10). 학교·학년·학원 정보 없이 계정만 만든다. over14는 만 14세 이상 확인. */
public record CreateMemberRequest(
        String loginId,
        String password,
        String name,
        String email,
        boolean over14
) {
}
