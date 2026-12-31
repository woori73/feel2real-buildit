package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 코디 초대 2단계: 나만의 초대 링크와 「누가 데려왔는지」.
 *
 * <ul>
 *   <li>원장 계정마다 추측하기 어려운 10자 코드 하나(/i/{code}). 처음 초대 화면을 열 때 만든다.
 *   <li>링크로 들어온 사람이 <b>그 뒤에</b> 새 계정을 만들면 초대한 계정에 한 번 귀속한다.
 *   <li>자기 자신 초대, 이미 귀속된 계정, 같은 휴대폰 번호의 다른 계정(같은 사람 중복 가입)은 세지 않는다.
 *   <li>초대 메시지는 원장님이 공유 버튼으로 직접 보낸다. 코디는 아무에게도 보내지 않는다. 남은 초대 수 제한 없음.
 * </ul>
 */
@Service
public class CodiInviteService {
  static final String ALPHABET = "23456789abcdefghjkmnpqrstuvwxyz"; // 헷갈리는 0·1·i·l·o 제외, 31자
  static final int CODE_LENGTH = 10; // 31^10 ≈ 8×10^14
  /** 링크를 누른 뒤 이 기간 안에 만든 계정만 귀속한다(쿠키 보관 기간과 같다). */
  static final Duration WINDOW = Duration.ofDays(30);
  private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

  public enum Result { JOINED, UNKNOWN_CODE, SELF, ALREADY_JOINED, DUPLICATE_PERSON, NOT_NEW_ACCOUNT }

  private final CodiInviteCodeRepository codes;
  private final CodiInviteJoinRepository joins;
  private final UserRepository users;
  private final PointService points;
  private final Clock clock;
  private final SecureRandom random;

  @Autowired
  public CodiInviteService(CodiInviteCodeRepository codes, CodiInviteJoinRepository joins, UserRepository users, PointService points) {
    this(codes, joins, users, points, Clock.system(KOREA), new SecureRandom());
  }

  CodiInviteService(CodiInviteCodeRepository codes, CodiInviteJoinRepository joins, UserRepository users, PointService points, Clock clock,
      SecureRandom random) {
    this.codes = codes;
    this.joins = joins;
    this.users = users;
    this.points = points;
    this.clock = clock;
    this.random = random;
  }

  public record MyInvite(String code, String path, long joined) {}

  /** 내 초대 코드(없으면 만든다)와 실제 가입 수. 가입한 사람이 누구인지는 돌려주지 않는다. */
  @Transactional
  public MyInvite mine(long userId) {
    String code = codes.findById(userId).map(CodiInviteCode::getCode).orElseGet(() -> create(userId));
    return new MyInvite(code, "/i/" + code, joins.countByInviterUserId(userId));
  }

  static boolean wellFormed(String code) {
    if (code == null || code.length() != CODE_LENGTH) return false;
    for (char c : code.toCharArray()) if (ALPHABET.indexOf(c) < 0) return false;
    return true;
  }

  @Transactional(readOnly = true)
  public boolean exists(String code) {
    return wellFormed(code) && codes.existsByCode(code);
  }

  /**
   * 가입 귀속. {@code clickedAt}은 초대 링크를 누른 시각(서버가 서명한 쿠키에서만 읽는다, CodiInviteCookie). 그 뒤에 만든 계정만 「새로 가입」으로 본다.
   */
  @Transactional
  public Result attribute(long inviteeUserId, String code, LocalDateTime clickedAt) {
    Optional<CodiInviteCode> invite = wellFormed(code) ? codes.findByCode(code) : Optional.empty();
    if (invite.isEmpty()) return Result.UNKNOWN_CODE;
    long inviterUserId = invite.get().getUserId();
    if (inviterUserId == inviteeUserId) return Result.SELF;
    if (joins.existsByInviteeUserId(inviteeUserId)) return Result.ALREADY_JOINED;
    User invitee = users.findById(inviteeUserId).orElse(null);
    if (invitee == null || !newAccount(invitee, clickedAt)) return Result.NOT_NEW_ACCOUNT;
    String phone = phone(invitee);
    if (phone != null) {
      String inviterPhone = users.findById(inviterUserId).map(CodiInviteService::phone).orElse(null);
      if (phone.equals(inviterPhone)) return Result.SELF;
      if (joins.existsOtherAccountWithPhone(invitee.getPhone(), inviteeUserId)) return Result.DUPLICATE_PERSON;
    }
    CodiInviteJoin join = joins.save(new CodiInviteJoin(inviterUserId, inviteeUserId, LocalDateTime.now(clock)));
    grantReward(join);
    return Result.JOINED;
  }

  /** 보상(원장 확정 2026-12-25): 추천한 회원에게 1,500포인트. 보상은 여기서만 준다. */
  void grantReward(CodiInviteJoin join) {
    points.rewardInvite(join.getInviterUserId(), join.getInviteeUserId());
  }

  private boolean newAccount(User invitee, LocalDateTime clickedAt) {
    LocalDateTime created = invitee.getCreatedAt();
    if (created == null || clickedAt == null) return false;
    LocalDateTime now = LocalDateTime.now(clock);
    // 앞으로의 시각은 있을 수 없다(서명 밖 값이 들어와도 받지 않는다).
    return !clickedAt.isAfter(now.plusMinutes(1)) && !created.isBefore(clickedAt.minusMinutes(1))
        && !clickedAt.isBefore(now.minus(WINDOW));
  }

  private static String phone(User u) {
    String digits = u.getPhone() == null ? "" : u.getPhone().replaceAll("[^0-9]", "");
    return digits.length() >= 9 ? digits : null;
  }

  private String create(long userId) {
    for (int attempt = 0; attempt < 5; attempt++) {
      StringBuilder b = new StringBuilder(CODE_LENGTH);
      for (int i = 0; i < CODE_LENGTH; i++) b.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
      String code = b.toString();
      if (!codes.existsByCode(code)) {
        codes.save(new CodiInviteCode(userId, code, LocalDateTime.now(clock)));
        return code;
      }
    }
    throw new IllegalStateException("초대 코드를 만들지 못했습니다. 다시 시도해 주세요.");
  }
}
