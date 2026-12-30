package f2r.tutor_solution.private_tutor_solution_back.domain.points;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {"app.jwt.secret=12345678901234567890123456789012", "app.home.bank-transfer-public=true"})
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
class PointMySqlTest {
  @Autowired PointService points;
  @Autowired UserRepository users;
  @Autowired f2r.tutor_solution.private_tutor_solution_back.domain.user.kakao.KakaoMembers kakao;
  @Autowired JdbcTemplate jdbc;
  @Autowired MockMvc mvc;
  long student;
  long friend;
  long admin;
  String school;

  @BeforeEach
  void setUp() {
    student = user(Role.STUDENT);
    friend = user(Role.STUDENT);
    admin = user(Role.ADMIN);
    school = "견본" + UUID.randomUUID().toString().substring(0, 8) + "고";
  }

  @org.springframework.beans.factory.annotation.Autowired PointController controller;

  long user(Role role) {
    String id = "pt" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
    return users.save(User.builder().loginId(id).password("x").name("견본").nickname(id).role(role).build()).getUserId();
  }

  static MultipartFile pdf() {
    return new MockMultipartFile("files", "시험지.pdf", "application/pdf", ("%PDF-1.4 " + UUID.randomUUID()).getBytes(StandardCharsets.UTF_8));
  }

  long waitingCharge(long user) {
    return jdbc.queryForObject("SELECT MAX(charge_id) FROM point_charges WHERE user_id=?", Long.class, user);
  }

  long lastExam(long user) {
    return jdbc.queryForObject("SELECT MAX(exam_id) FROM point_exams WHERE user_id=?", Long.class, user);
  }

  void charge(long user, int amount) {
    points.requestCharge(user, amount, "견본", true);
    points.decideCharge(admin, waitingCharge(user), true);
  }

  long product(int questions) throws Exception {
    String title = "견본 변형 문제 " + UUID.randomUUID();
    long id = points.addProduct(admin, new PointService.Item(title, questions, null, null, null, null, null, null, null), pdf().getBytes(), null);
    points.showProduct(id, true);
    return id;
  }

  @Test
  void 입금을_확인해야_한_번만_쌓인다() {
    // given
    points.requestCharge(student, 10_000, "견본", true);
    long id = waitingCharge(student);
    assertThat(points.balance(student)).isZero();
    // when
    points.decideCharge(admin, id, true);
    // then
    assertThat(points.balance(student)).isEqualTo(10_000);
    assertThatThrownBy(() -> points.decideCharge(admin, id, true)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> points.cancelCharge(student, id)).isInstanceOf(ResponseStatusException.class);
    assertThat(points.balance(student)).isEqualTo(10_000);
  }

  @Test
  void 카드_승인이_끝나면_한_번만_저절로_충전되고_쓰지_않았을_때만_취소된다() {
    // given
    long id = points.startCard(student, 10_000, true);
    assertThat(points.startCard(student, 10_000, true)).isEqualTo(id);
    assertThat(points.waitingCharges()).noneMatch(c -> c.id() == id);
    assertThatThrownBy(() -> points.cardPaid(id, 9_000)).isInstanceOf(ResponseStatusException.class);
    // when
    points.cardPaid(id, 10_000);
    // then
    assertThat(points.balance(student)).isEqualTo(10_000);
    assertThat(points.openCard(id)).isEmpty();
    assertThatThrownBy(() -> points.cardPaid(id, 10_000)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> points.decideCharge(admin, id, true)).isInstanceOf(ResponseStatusException.class);
    points.holdCard(student, id, true);
    assertThat(points.balance(student)).isZero();
    points.cardRefunded(id);
    points.cardRefunded(id);
    assertThat(points.balance(student)).isZero();
    // 이미 쓴 포인트가 있으면 취소하지 않는다
    long used = points.startCard(student, 3_000, true);
    points.cardPaid(used, 3_000);
    points.refund(admin, student, 1_000, UUID.randomUUID().toString());
    assertThatThrownBy(() -> points.holdCard(student, used, true)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void 카드_결제가_꺼져_있으면_단추가_없고_켜지면_결제_화면으로_간다() throws Exception {
    // given
    String body = "{\"amount\":3000,\"guardianOk\":true}";
    mvc.perform(get("/points").with(as(student, "STUDENT"))).andExpect(content().string(Matchers.not(Matchers.containsString("cardForm"))));
    mvc.perform(post("/api/points/card").with(as(student, "STUDENT")).contentType("application/json").content(body)).andExpect(status().isServiceUnavailable());
    var card = org.mockito.Mockito.mock(PointCardPay.class);
    org.mockito.Mockito.when(card.ready()).thenReturn(true);
    org.mockito.Mockito.when(card.startPath(org.mockito.ArgumentMatchers.anyLong())).thenReturn("/pay/points/1");
    // when
    org.springframework.test.util.ReflectionTestUtils.setField(controller, "card", card);
    // then
    try {
      mvc.perform(get("/points").with(as(student, "STUDENT"))).andExpect(content().string(Matchers.containsString("cardForm")));
      mvc.perform(post("/api/points/card").with(as(student, "STUDENT")).contentType("application/json").content(body))
          .andExpect(status().isOk()).andExpect(jsonPath("$.url").value("/pay/points/1"));
    } finally {
      org.springframework.test.util.ReflectionTestUtils.setField(controller, "card", null);
    }
  }

  @Test
  void 회원은_쓰지_않은_본인_카드_충전만_스스로_취소하고_답을_못_받으면_다시_누를_수_있다() throws Exception {
    // given
    long id = points.startCard(student, 3_000, true);
    points.cardPaid(id, 3_000);
    var card = org.mockito.Mockito.mock(PointCardPay.class);
    org.mockito.Mockito.when(card.ready()).thenReturn(true);
    org.mockito.Mockito.when(card.cancel(id)).thenReturn(false).thenAnswer(x -> { points.cardRefunded(id); return true; });
    org.springframework.test.util.ReflectionTestUtils.setField(controller, "card", card);
    try {
      mvc.perform(get("/api/points").with(as(student, "STUDENT"))).andExpect(jsonPath("$.cards[0].left").value(3_000));
      // when / then: 남의 것은 안 된다
      mvc.perform(post("/api/points/cards/" + id + "/cancel").with(as(friend, "STUDENT"))).andExpect(status().isConflict());
      org.mockito.Mockito.verify(card, org.mockito.Mockito.never()).cancel(id);
      // when / then: 카드 회사 답이 없으면 포인트를 빼 둔 채 남는다
      mvc.perform(post("/api/points/cards/" + id + "/cancel").with(as(student, "STUDENT"))).andExpect(status().isBadGateway());
      assertThat(points.balance(student)).isZero();
      assertThat(points.paidCards()).anyMatch(c -> c.id() == id && c.canceling());
      mvc.perform(get("/api/points").with(as(student, "STUDENT"))).andExpect(jsonPath("$.cards[0].canceling").value(true));
      // when / then: 다시 누르면 끝나고 포인트는 한 번만 빠진다
      mvc.perform(post("/api/points/cards/" + id + "/cancel").with(as(student, "STUDENT"))).andExpect(status().isOk());
      assertThat(points.balance(student)).isZero();
      mvc.perform(post("/api/points/cards/" + id + "/cancel").with(as(student, "STUDENT"))).andExpect(status().isConflict());
      mvc.perform(get("/api/points").with(as(student, "STUDENT"))).andExpect(jsonPath("$.cards").isEmpty());
    } finally {
      org.springframework.test.util.ReflectionTestUtils.setField(controller, "card", null);
    }
  }

  @Test
  void 일부를_쓴_카드_충전은_환불을_부탁하고_원장이_보낸_뒤_남은_만큼만_빠진다() throws Exception {
    // given
    long id = points.startCard(student, 10_000, true);
    points.cardPaid(id, 10_000);
    points.buy(student, product(40));
    int left = points.balance(student);
    // when
    assertThatThrownBy(() -> points.askCardRefund(student, id, "계좌 알려 드려요")).isInstanceOf(ResponseStatusException.class);
    mvc.perform(post("/api/points/cards/" + id + "/refund-request").with(as(student, "STUDENT")).contentType("application/json").content("{\"contact\":\"010-0000-0000\"}")).andExpect(status().isOk());
    // then
    assertThat(points.paidCards()).anyMatch(c -> c.id() == id && c.left() == left && "010-0000-0000".equals(c.contact()));
    assertThatThrownBy(() -> points.cardRefundSent(admin, student, id, left + 1)).isInstanceOf(ResponseStatusException.class);
    mvc.perform(post("/api/admin/points/cards/" + id + "/sent").with(as(student, "STUDENT")).contentType("application/json").content("{\"amount\":" + left + "}")).andExpect(status().isForbidden());
    mvc.perform(post("/api/admin/points/cards/" + id + "/sent").with(as(admin, "ADMIN")).contentType("application/json").content("{\"amount\":" + left + "}")).andExpect(status().isOk());
    assertThat(points.balance(student)).isZero();
    assertThat(jdbc.queryForObject("SELECT refund_contact FROM point_charges WHERE charge_id=?", String.class, id)).isNull();
  }

  @Test
  void 취소와_사용이_겹쳐도_포인트는_한쪽에만_쓰인다() throws Exception {
    // given
    long id = points.startCard(student, 6_000, true);
    points.cardPaid(id, 6_000);
    long product = product(40);
    var pool = Executors.newFixedThreadPool(2);
    // when
    int done = 0;
    for (var f : pool.invokeAll(List.<Callable<Boolean>>of(
        () -> { try { points.holdCard(student, id, true); return true; } catch (ResponseStatusException e) { return false; } },
        () -> { try { points.buy(student, product); return true; } catch (ResponseStatusException e) { return false; } }))) if (f.get()) done++;
    pool.shutdown();
    // then
    assertThat(done).isEqualTo(1);
    assertThat(points.balance(student)).isZero();
  }

  @Test
  void 보호자_동의를_확인하지_않으면_충전을_신청하지_못한다() {
    // given / when / then
    assertThatThrownBy(() -> points.requestCharge(student, 3_000, "견본", false)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void 다른_회원의_신청은_취소하지_못하고_금액은_천원_단위다() {
    // given
    points.requestCharge(student, 3_000, "견본", true);
    // when / then
    assertThatThrownBy(() -> points.cancelCharge(friend, waitingCharge(student))).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> points.requestCharge(student, 1_500, "견본", true)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> points.requestCharge(student, -1_000, "견본", true)).isInstanceOf(ResponseStatusException.class);
    points.cancelCharge(student, waitingCharge(student));
    assertThat(points.balance(student)).isZero();
  }

  @Test
  void 변형_문제는_문항당_150포인트이고_다시_받아도_더_빠지지_않는다() throws Exception {
    // given
    charge(student, 10_000);
    long id = product(40);
    // when
    points.buy(student, id);
    points.buy(student, id);
    // then
    assertThat(points.balance(student)).isEqualTo(4_000);
    assertThat(points.product(student, id, false).mediaType()).isEqualTo("application/pdf");
    assertThatThrownBy(() -> points.product(friend, id, false)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> points.buy(friend, id)).hasMessageContaining("모자랍니다");
  }

  @Test
  void 동시에_눌러도_잔액보다_많이_쓰지_못한다() throws Exception {
    // given: 한 개만 살 수 있는 포인트와 서로 다른 두 개
    charge(student, 6_000);
    long first = product(40);
    long second = product(40);
    Callable<Boolean> a = () -> bought(first);
    Callable<Boolean> b = () -> bought(second);
    // when
    long done;
    try (var pool = Executors.newFixedThreadPool(2)) {
      done = pool.invokeAll(List.of(a, b)).stream().filter(f -> f.resultNow()).count();
    }
    // then
    assertThat(done).isEqualTo(1);
    assertThat(points.balance(student)).isZero();
  }

  boolean bought(long product) {
    try {
      points.buy(student, product);
      return true;
    } catch (ResponseStatusException e) {
      return false;
    }
  }

  @Test
  void 기출은_과목마다_1500포인트이고_같은_시험은_먼저_확인한_한_명만_받는다() {
    // given: 같은 시험을 학교 이름만 다르게 적어 두 사람이 올렸다
    points.submitExam(student, school + "등학교", 1, "수학", "1학기 중간", List.of(pdf()));
    points.submitExam(friend, school, 1, "수학", "1학기 중간", List.of(pdf()));
    points.submitExam(student, school, 1, "국어", "1학기 중간", List.of(pdf()));
    // when
    points.acceptExam(admin, lastExam(student));
    points.acceptExam(admin, jdbc.queryForObject("SELECT MIN(exam_id) FROM point_exams WHERE user_id=?", Long.class, student));
    // then
    assertThat(points.balance(student)).isEqualTo(3_000);
    assertThatThrownBy(() -> points.acceptExam(admin, lastExam(friend))).hasMessageContaining("이미 드렸습니다");
    points.rejectExam(admin, lastExam(friend), "먼저 올린 분이 있습니다.");
    assertThat(points.balance(friend)).isZero();
    assertThatThrownBy(() -> points.submitExam(friend, school, 1, "수학", "1학기 중간", List.of(pdf()))).hasMessageContaining("이미 받은 시험");
  }

  @Test
  void 같은_파일과_받지_않는_과목_학년_형식은_거른다() {
    // given
    MultipartFile file = pdf();
    points.submitExam(student, school, 2, "영어", "2학기 기말", List.of(file));
    // when / then
    assertThatThrownBy(() -> points.submitExam(friend, school, 1, "영어", "2학기 중간", List.of(file))).hasMessageContaining("이미 받은 시험지");
    assertThatThrownBy(() -> points.submitExam(friend, school, 3, "영어", "2학기 중간", List.of(pdf()))).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> points.submitExam(friend, school, 1, "물리학", "2학기 중간", List.of(pdf()))).isInstanceOf(ResponseStatusException.class);
    var text = new MockMultipartFile("files", "시험지.pdf", "application/pdf", "안녕".getBytes(StandardCharsets.UTF_8));
    assertThatThrownBy(() -> points.submitExam(friend, school, 1, "영어", "2학기 중간", List.of(text))).hasMessageContaining("PDF만");
  }

  @Test
  void 새로_가입하면_한_번_받고_추천한_사람도_함께_받는다() {
    // given: 가입하는 자리에서 만든 회원과, 관리자가 만든 회원
    String id = "pt" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
    // when: 가입하고, 추천한 회원에게도 준 뒤, 가입한 회원을 다시 저장한다
    User joined = users.save(User.builder().loginId(id).password("x").name("견본").nickname(id).role(Role.STUDENT).build().joined());
    points.rewardInvite(student, joined.getUserId());
    joined.updatePassword("y");
    users.save(joined);
    // then
    assertThat(points.balance(joined.getUserId())).isEqualTo(1_500);
    assertThat(points.refundable(joined.getUserId())).isZero();
    assertThat(points.balance(student)).isEqualTo(1_500);
    assertThat(points.balance(friend)).isZero();
  }

  @Test
  void 카카오로_가입하면_받고_다시_로그인해도_한_번이다() {
    // given
    String subject = "견본-" + UUID.randomUUID();
    // when
    long id = kakao.resolve(subject, Role.STUDENT).getUserId();
    kakao.resolve(subject, Role.STUDENT);
    // then
    assertThat(points.balance(id)).isEqualTo(1_500);
  }

  @Test
  void 친구_추천은_한_명당_한_번이고_학생_앱_번호는_지나간다() {
    // given / when
    points.rewardInvite(student, friend);
    points.rewardInvite(-5, admin);
    // then
    assertThat(points.balance(student)).isEqualTo(1_500);
    assertThatThrownBy(() -> points.rewardInvite(student, friend)).isInstanceOf(RuntimeException.class);
    assertThat(points.balance(student)).isEqualTo(1_500);
  }

  @Test
  void 원장의_추천은_우리_학원에_연결되면_안_쓴_만큼만_한_번_거둔다() throws Exception {
    // given: 원장과 학생이 각각 추천으로 받았고, 원장은 2,000을 충전해 500을 썼다
    long owner = user(Role.TUTOR);
    points.rewardInvite(owner, friend);
    points.rewardInvite(student, owner);
    charge(owner, 2_000);
    points.spend(owner, 500, "TEST-USE:" + UUID.randomUUID(), "시험");
    // when / then: 남은 추천 포인트 1,000만 거두고 충전한 2,000은 남는다. 두 번 불러도 한 번이다
    assertThat(points.cancelInviteReward(owner, friend)).isEqualTo(1_000);
    assertThat(points.cancelInviteReward(owner, friend)).isZero();
    assertThat(points.balance(owner)).isEqualTo(2_000);
    // 추천한 적이 없는 사람과 학생의 추천은 거두지 않는다
    assertThat(points.cancelInviteReward(owner, admin)).isZero();
    assertThat(points.cancelInviteReward(student, owner)).isZero();
    assertThat(points.balance(student)).isEqualTo(1_500);
    // 화면 이름은 원장 「추천하기」, 학생 「친구 추천」
    mvc.perform(get("/points").with(as(owner, "TUTOR"))).andExpect(content().string(Matchers.containsString("추천하기")));
    mvc.perform(get("/points").with(as(student, "STUDENT"))).andExpect(content().string(Matchers.containsString("친구 추천")));
  }

  @Test
  void 추천을_취소해도_두_사람의_가입_선물과_기한은_그대로다() {
    // given: 가입한 지 닷새 된 원장이 어제 두 사람을 추천했다. 두 사람도 가입 선물을 받았다
    long owner = user(Role.TUTOR);
    for (long id : new long[] {owner, friend, student}) points.rewardSignup(new User.Joined(id));
    points.rewardInvite(owner, friend);
    points.rewardInvite(owner, student);
    jdbc.update("UPDATE point_entries SET created_at=created_at - INTERVAL 5 DAY WHERE ref_key=?", "SIGNUP:" + owner);
    jdbc.update("UPDATE point_entries SET created_at=created_at - INTERVAL 1 DAY WHERE user_id=? AND ref_key LIKE 'INVITE:%'", owner);
    Object before = points.overview(friend).get("periods");
    // when: 2,000을 써서 가입 선물 1,500과 친구 추천 500이 나간 뒤, 친구가 같은 학원에 연결된다
    points.spend(owner, 2_000, "TEST-USE:" + UUID.randomUUID(), "시험");
    int taken = points.cancelInviteReward(owner, friend);
    // then: 그 추천에서 남은 1,000만 거두고 다른 추천 1,500은 남는다. 가입한 두 사람의 선물과 기한은 그대로다
    assertThat(taken).isEqualTo(1_000);
    assertThat(points.balance(owner)).isEqualTo(1_500);
    assertThat(points.balance(friend)).isEqualTo(1_500);
    assertThat(points.balance(student)).isEqualTo(1_500);
    assertThat(points.overview(friend).get("periods")).isEqualTo(before);
  }

  @Test
  void 이미_다_쓴_추천은_취소해도_가입_선물에서_거두지_않는다() {
    // given: 추천 포인트가 먼저 끝나게 받아 다 쓰고, 가입 선물 1,500만 남았다
    long owner = user(Role.TUTOR);
    points.rewardSignup(new User.Joined(owner));
    points.rewardInvite(owner, friend);
    jdbc.update("UPDATE point_entries SET created_at=created_at - INTERVAL 1 DAY WHERE user_id=? AND ref_key LIKE 'INVITE:%'", owner);
    points.spend(owner, 1_500, "TEST-USE:" + UUID.randomUUID(), "시험");
    // when / then
    assertThat(points.cancelInviteReward(owner, friend)).isZero();
    assertThat(points.balance(owner)).isEqualTo(1_500);
  }

  @Test
  void 규칙이_생기기_전에_준_추천_포인트는_거두지_않는다() {
    // given: 예전 메모로 남은 추천 포인트
    long owner = user(Role.TUTOR);
    points.rewardInvite(owner, friend);
    jdbc.update("UPDATE point_entries SET memo='친구 초대' WHERE user_id=?", owner);
    // when / then
    assertThat(points.cancelInviteReward(owner, friend)).isZero();
    assertThat(points.balance(owner)).isEqualTo(1_500);
  }

  @Test
  void 돌려줄_수_있는_것은_충전한_돈에서_남은_만큼이다() throws Exception {
    // given: 충전 10,000 + 추천 1,500 에서 6,000을 썼다
    charge(student, 10_000);
    points.rewardInvite(student, friend);
    points.buy(student, product(40));
    assertThat(points.refundable(student)).isEqualTo(5_500);
    assertThatThrownBy(() -> points.refund(admin, student, 5_501, UUID.randomUUID().toString())).isInstanceOf(ResponseStatusException.class);
    // when: 같은 요청이 두 번 와도
    String request = UUID.randomUUID().toString();
    points.refund(admin, student, 5_000, request);
    points.refund(admin, student, 5_000, request);
    // then
    assertThat(points.balance(student)).isEqualTo(500);
    // 추천으로만 받은 포인트는 돈으로 돌려주지 않는다
    points.rewardInvite(friend, admin);
    assertThat(points.refundable(friend)).isZero();
  }

  @Test
  void 기한이_지난_포인트는_쓰지_못하고_충전한_돈은_정해진_만큼_한_번만_돌려준다() throws Exception {
    // given: 1년 하루 전에 충전하고 추천 포인트를 받았다
    charge(student, 10_000);
    points.rewardInvite(student, friend);
    jdbc.update("UPDATE point_entries SET created_at='2027-01-10 03:00:00' WHERE user_id=?", student);
    var now = java.time.LocalDateTime.of(2028, 1, 11, 3, 0);
    try (var clock = org.mockito.Mockito.mockStatic(PointService.class, org.mockito.Mockito.CALLS_REAL_METHODS)) {
      clock.when(PointService::now).thenReturn(now);
      // when / then
      assertThat(points.balance(student)).isZero();
      assertThat(points.refundWon(student)).isEqualTo(9_000);
      assertThatThrownBy(() -> points.spend(student, 10, "T:" + UUID.randomUUID(), "시험")).hasMessageContaining("모자랍니다");
      assertThatThrownBy(() -> points.refund(admin, student, 1, UUID.randomUUID().toString())).isInstanceOf(ResponseStatusException.class);
      mvc.perform(get("/api/points").with(as(student, "STUDENT"))).andExpect(jsonPath("$.late.won").value(9_000))
          .andExpect(jsonPath("$.ended.length()").value(2)).andExpect(jsonPath("$.periods.length()").value(0));
      assertThatThrownBy(() -> points.refundLate(admin, student, 10_000, UUID.randomUUID().toString())).hasMessageContaining("달라졌습니다");
      String request = UUID.randomUUID().toString();
      String body = "{\"userId\":" + student + ",\"won\":9000,\"requestId\":\"" + request + "\"}";
      mvc.perform(post("/api/admin/points/late-refunds").with(as(student, "STUDENT")).contentType("application/json").content(body)).andExpect(status().isForbidden());
      mvc.perform(post("/api/admin/points/late-refunds").with(as(admin, "ADMIN")).contentType("application/json").content(body)).andExpect(status().isOk());
      points.refundLate(admin, student, 9_000, request);
      assertThat(points.refundWon(student)).isZero();
    }
  }

  @Test
  void 화면은_로그인한_회원에게_관리자_화면은_관리자에게만_열린다() throws Exception {
    // given / when / then
    mvc.perform(get("/api/points")).andExpect(status().isUnauthorized());
    for (String page : List.of("/points", "/admin/points")) {
      mvc.perform(get(page).accept("text/html")).andExpect(status().is3xxRedirection())
          .andExpect(redirectedUrlPattern("/?login=required&returnUrl=*"));
    }
    mvc.perform(get("/points").with(as(student, "STUDENT"))).andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("한 명당 1,500포인트")));
    mvc.perform(get("/api/points").with(as(student, "STUDENT"))).andExpect(status().isOk()).andExpect(jsonPath("$.balance").value(0));
    mvc.perform(get("/api/admin/points").with(as(student, "STUDENT"))).andExpect(status().isForbidden());
    mvc.perform(get("/api/admin/points").with(as(student, "TUTOR"))).andExpect(status().isForbidden());
    mvc.perform(get("/admin/points").with(as(admin, "ADMIN"))).andExpect(status().isOk());
    mvc.perform(get("/api/admin/points").with(as(admin, "ADMIN"))).andExpect(status().isOk());
    for (String path : List.of("/admin/charges", "/api/admin/points/charges")) {
      mvc.perform(get(path).with(as(student, "TUTOR"))).andExpect(status().is4xxClientError());
      mvc.perform(get(path).with(as(admin, "ADMIN"))).andExpect(status().isOk());
    }
    mvc.perform(post("/api/points/charges").with(as(student, "STUDENT")).contentType("application/json")
        .content("{\"amount\":500,\"depositor\":\"견본\",\"guardianOk\":true}")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isNotEmpty());
  }

  RequestPostProcessor as(long userId, String role) {
    var me = new AuthenticatedPrincipal(userId, "u" + userId, role, null);
    return authentication(new UsernamePasswordAuthenticationToken(me, null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
  }
}
