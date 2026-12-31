package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.MemberStudents;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiInviteService;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 학생 「친구 초대하기」: 원장 코디와 같은 나만의 초대 링크(/i/{code})를 학생 계정에도 준다(원장 결정 2026-12-10 — 학생은 남의 데이터만 빼고
 * 코디 기능을 모두 쓴다).
 *
 * <ul>
 *   <li>초대 코드 주인은 학생 앱 로그인 번호(-학생 번호, StudentAppPrincipals와 같은 규칙)다. 회원 번호와 겹치지 않는다.
 *   <li>링크에는 무작위 10자 코드만 있다. 이름·학교·학원·학생 번호는 들어가지 않는다.
 *   <li>돌려주는 것은 링크 경로와 내 링크로 가입한 수뿐이다. 가입한 사람이 누구인지는 주지 않는다.
 *   <li>보내기는 학생이 카카오톡·공유 버튼으로 직접 한다. 코디는 아무에게도 보내지 않는다.
 * </ul>
 */
@Service
public class StudentCodiInvite {
  private final StudentCodiService codi;
  private final CodiInviteService invites;
  private MemberStudents members;

  @Autowired(required = false)
  void setMembers(MemberStudents members) {
    this.members = members;
  }

  public StudentCodiInvite(StudentCodiService codi, CodiInviteService invites) {
    this.codi = codi;
    this.invites = invites;
  }

  /** 내 초대 링크 경로와 가입 수. 동의 전이면 403. */
  @Transactional
  public Map<String, Object> mine(AuthenticatedPrincipal p) {
    StudentCodiService.Me me = codi.me(p);
    if (!me.profile().consented()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "먼저 동의 화면을 확인해 줘.");
    Long user = members == null ? null : members.userOf(me.student().getStudentId());
    CodiInviteService.MyInvite mine = invites.mine(user != null ? user : -me.student().getStudentId());
    return Map.of("path", mine.path(), "joined", mine.joined());
  }
}
