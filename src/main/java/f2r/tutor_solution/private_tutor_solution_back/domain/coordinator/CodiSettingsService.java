package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 코디 원장 설정(원장 지시 2026-12-02). 지금은 「제작 완료 후 내신 Wiki 자동 저장」 하나 — 켜져 있으면 검수 3곳 PASS 뒤
 * 제작 세션이 원장님께 묻지 않고 Wiki에 저장한다. 학생 풀이 페이지 게시는 이 설정과 상관없이 원장 승인이다.
 */
@Service
public class CodiSettingsService {
  private final UserRepository users;

  public CodiSettingsService(UserRepository users) {
    this.users = users;
  }

  /** 계정이 없으면 기본값(켜짐). */
  @Transactional(readOnly = true)
  public boolean wikiAutoSave(Long userId) {
    return userId == null || users.findById(userId).map(u -> u.isCodiWikiAutoSave()).orElse(true);
  }

  @Transactional
  public boolean updateWikiAutoSave(Long userId, boolean enabled) {
    var user = users.findById(userId).orElseThrow(() -> new IllegalArgumentException("계정을 찾을 수 없습니다."));
    user.updateCodiWikiAutoSave(enabled);
    return enabled;
  }
}
