package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 원장별 코디 설정. 기존 계정과 미설정 계정은 기본 켜짐이다. */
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
  @Transactional(readOnly = true)
  public boolean studentInvite(Long userId) {
    return userId == null || users.findById(userId).map(u -> u.isCodiStudentInviteEnabled()).orElse(true);
  }

  /** 연락처로 나를 찾을 수 있게 하기. 계정이 없거나 설정하지 않았으면 꺼짐. */
  @Transactional(readOnly = true)
  public boolean contactDiscoverable(Long userId) {
    return userId != null && users.findById(userId).map(u -> u.isCodiContactDiscoverable()).orElse(false);
  }

  @Transactional
  public boolean updateContactDiscoverable(Long userId, boolean enabled) {
    var user = users.findById(userId).orElseThrow(() -> new IllegalArgumentException("계정을 찾을 수 없습니다."));
    user.updateCodiContactDiscoverable(enabled);
    return enabled;
  }

  @Transactional
  public boolean updateStudentInvite(Long userId, boolean enabled) {
    var user = users.findById(userId).orElseThrow(() -> new IllegalArgumentException("계정을 찾을 수 없습니다."));
    user.updateCodiStudentInvite(enabled);
    return enabled;
  }
}
