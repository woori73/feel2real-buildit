package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiInviteService.Result;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** 전화번호는 모두 가짜(010-0000-xxxx)다. */
class CodiInviteServiceTest {
  static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 13, 0);
  static final LocalDateTime CLICKED = NOW.minusHours(1);

  CodiInviteCodeRepository codes = mock(CodiInviteCodeRepository.class);
  CodiInviteJoinRepository joins = mock(CodiInviteJoinRepository.class);
  UserRepository users = mock(UserRepository.class);
  PointService points = mock(PointService.class);
  Map<Long, CodiInviteCode> codeStore = new HashMap<>();
  List<CodiInviteJoin> joinStore = new ArrayList<>();
  Map<Long, User> userStore = new HashMap<>();
  CodiInviteService service;

  @BeforeEach
  void setUp() {
    Clock clock = Clock.fixed(Instant.parse("2026-12-08T04:00:00Z"), ZoneId.of("Asia/Seoul"));
    service = spy(new CodiInviteService(codes, joins, users, points, clock, new SecureRandom()));
    when(codes.findById(anyLong())).thenAnswer(a -> Optional.ofNullable(codeStore.get(a.<Long>getArgument(0))));
    when(codes.save(any())).thenAnswer(a -> {
      CodiInviteCode c = a.getArgument(0);
      codeStore.put(c.getUserId(), c);
      return c;
    });
    when(codes.existsByCode(anyString())).thenAnswer(a -> codeStore.values().stream().anyMatch(c -> c.getCode().equals(a.getArgument(0))));
    when(codes.findByCode(anyString())).thenAnswer(a -> codeStore.values().stream().filter(c -> c.getCode().equals(a.getArgument(0))).findFirst());
    when(joins.save(any())).thenAnswer(a -> {
      joinStore.add(a.getArgument(0));
      return a.getArgument(0);
    });
    when(joins.countByInviterUserId(anyLong())).thenAnswer(a -> joinStore.stream().filter(j -> j.getInviterUserId().equals(a.getArgument(0))).count());
    when(joins.existsByInviteeUserId(anyLong())).thenAnswer(a -> joinStore.stream().anyMatch(j -> j.getInviteeUserId().equals(a.getArgument(0))));
    when(joins.existsOtherAccountWithPhone(anyString(), anyLong())).thenAnswer(a -> joinStore.stream()
        .anyMatch(j -> !j.getInviteeUserId().equals(a.getArgument(1)) && a.getArgument(0).equals(userStore.get(j.getInviteeUserId()).getPhone())));
    when(users.findById(anyLong())).thenAnswer(a -> Optional.ofNullable(userStore.get(a.<Long>getArgument(0))));
  }

  User user(long id, String phone, LocalDateTime createdAt) {
    User u = User.builder().loginId("u" + id).password("x").name("이름").nickname("u" + id).phone(phone).role(Role.TUTOR).build();
    ReflectionTestUtils.setField(u, "userId", id);
    ReflectionTestUtils.setField(u, "createdAt", createdAt);
    userStore.put(id, u);
    return u;
  }

  String inviterCode() {
    user(1L, "010-0000-1111", NOW.minusDays(100));
    return service.mine(1L).code();
  }

  @Test
  @DisplayName("given 코드 없는 원장 when 초대 화면을 열면 then 10자 무작위 코드를 한 번 만들고 다시 열어도 같다")
  void codeCreatedOnce() {
    // given: 코드 없음
    // when
    CodiInviteService.MyInvite first = service.mine(1L);
    CodiInviteService.MyInvite again = service.mine(1L);
    // then
    assertThat(first.code()).hasSize(10).matches("[23456789abcdefghjkmnpqrstuvwxyz]{10}");
    assertThat(first.path()).isEqualTo("/i/" + first.code());
    assertThat(again.code()).isEqualTo(first.code());
    assertThat(first.joined()).isZero();
    assertThat(CodiInviteService.wellFormed(first.code())).isTrue();
  }

  @Test
  @DisplayName("given 원장 100명 when 코드를 만들면 then 모두 다르다")
  void codesDiffer() {
    // given / when
    for (long id = 1; id <= 100; id++) service.mine(id);
    // then
    assertThat(codeStore.values().stream().map(CodiInviteCode::getCode).distinct()).hasSize(100);
  }

  @Test
  @DisplayName("given 링크를 누른 뒤 만든 새 계정 when 귀속하면 then 초대한 원장에 1명이 늘고 보상 자리를 부른다")
  void attributesNewAccount() {
    // given
    String code = inviterCode();
    user(2L, "010-0000-2222", NOW.minusMinutes(10));
    // when
    Result result = service.attribute(2L, code, CLICKED);
    // then
    assertThat(result).isEqualTo(Result.JOINED);
    assertThat(service.mine(1L).joined()).isEqualTo(1);
    assertThat(joinStore).singleElement().satisfies(j -> {
      assertThat(j.getInviterUserId()).isEqualTo(1L);
      assertThat(j.getInviteeUserId()).isEqualTo(2L);
      assertThat(j.getJoinedAt()).isEqualTo(NOW);
    });
    verify(service).grantReward(joinStore.get(0));
    verify(points).rewardInvite(joinStore.get(0).getInviterUserId(), joinStore.get(0).getInviteeUserId());
  }

  @Test
  @DisplayName("given 내 링크 when 내가 눌러 귀속하면 then 자기 초대라 세지 않는다")
  void selfInviteIgnored() {
    // given
    String code = inviterCode();
    ReflectionTestUtils.setField(userStore.get(1L), "createdAt", NOW.minusMinutes(5));
    // when
    Result result = service.attribute(1L, code, CLICKED);
    // then
    assertThat(result).isEqualTo(Result.SELF);
    assertThat(joinStore).isEmpty();
    verify(service, never()).grantReward(any());
  }

  @Test
  @DisplayName("given 초대한 원장과 같은 휴대폰의 새 계정 when 귀속하면 then 같은 사람이라 세지 않는다")
  void samePhoneAsInviterIgnored() {
    // given
    String code = inviterCode();
    user(2L, "01000001111", NOW.minusMinutes(5));
    // when / then
    assertThat(service.attribute(2L, code, CLICKED)).isEqualTo(Result.SELF);
    assertThat(joinStore).isEmpty();
  }

  @Test
  @DisplayName("given 이미 귀속된 계정 when 다시 귀속하면 then 한 번만 센다")
  void sameAccountOnce() {
    // given
    String code = inviterCode();
    user(2L, "010-0000-2222", NOW.minusMinutes(10));
    service.attribute(2L, code, CLICKED);
    // when
    Result again = service.attribute(2L, code, CLICKED);
    // then
    assertThat(again).isEqualTo(Result.ALREADY_JOINED);
    assertThat(service.mine(1L).joined()).isEqualTo(1);
  }

  @Test
  @DisplayName("given 같은 휴대폰으로 계정을 또 만든 사람 when 귀속하면 then 중복 가입이라 세지 않는다")
  void duplicatePersonIgnored() {
    // given
    String code = inviterCode();
    user(2L, "010-0000-2222", NOW.minusMinutes(30));
    service.attribute(2L, code, CLICKED);
    user(3L, "010-0000-2222", NOW.minusMinutes(5));
    // when
    Result result = service.attribute(3L, code, CLICKED);
    // then
    assertThat(result).isEqualTo(Result.DUPLICATE_PERSON);
    assertThat(service.mine(1L).joined()).isEqualTo(1);
  }

  @Test
  @DisplayName("given 링크를 누르기 전부터 있던 계정 when 귀속하면 then 새 가입이 아니라 세지 않는다")
  void existingAccountIgnored() {
    // given
    String code = inviterCode();
    user(2L, "010-0000-2222", NOW.minusDays(3));
    // when / then
    assertThat(service.attribute(2L, code, CLICKED)).isEqualTo(Result.NOT_NEW_ACCOUNT);
    assertThat(service.attribute(2L, code, NOW.minusDays(40))).isEqualTo(Result.NOT_NEW_ACCOUNT);
    assertThat(joinStore).isEmpty();
  }

  @Test
  @DisplayName("given 없는 코드·형식이 틀린 코드 when 귀속하면 then 아무것도 남기지 않는다")
  void unknownCodeIgnored() {
    // given
    inviterCode();
    user(2L, "010-0000-2222", NOW.minusMinutes(5));
    // when / then
    assertThat(service.attribute(2L, "zzzzzzzzzz", CLICKED)).isEqualTo(Result.UNKNOWN_CODE);
    assertThat(service.attribute(2L, "../admin", CLICKED)).isEqualTo(Result.UNKNOWN_CODE);
    assertThat(service.exists("ABC")).isFalse();
    assertThat(joinStore).isEmpty();
  }
}
