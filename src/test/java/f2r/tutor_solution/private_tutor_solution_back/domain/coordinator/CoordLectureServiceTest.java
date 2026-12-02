package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

@SuppressWarnings("unchecked")
@DisplayName("CoordLectureService — 코디 인강 콘티 수명주기(요청·콘티 저장·버전·현황)")
class CoordLectureServiceTest {

  static final JsonMapper JSON = JsonMapper.builder().build();
  static final AuthenticatedPrincipal ADMIN = new AuthenticatedPrincipal(1L, "admin", "ADMIN");
  static final AuthenticatedPrincipal TUTOR = new AuthenticatedPrincipal(9L, "tutor", "TUTOR");

  final Map<String, CoordJob> store = new LinkedHashMap<>();
  final List<CoordJobEvent> history = new ArrayList<>();
  final Clock clock = Clock.fixed(LocalDateTime.of(2026, 12, 2, 10, 0).atZone(KstTime.ZONE).toInstant(), KstTime.ZONE);
  CoordLectureService service;

  @BeforeEach
  void setUp() {
    CoordJobRepository jobs = mock(CoordJobRepository.class);
    CoordJobEventRepository events = mock(CoordJobEventRepository.class);
    when(jobs.save(any())).thenAnswer(i -> {
      CoordJob j = i.getArgument(0);
      store.put(j.getJobId(), j);
      return j;
    });
    when(jobs.findById(anyString())).thenAnswer(i -> Optional.ofNullable(store.get(i.<String>getArgument(0))));
    when(jobs.findByUserIdAndRequestId(anyLong(), anyString())).thenAnswer(i -> store.values().stream()
        .filter(j -> j.getUserId().equals(i.<Long>getArgument(0)) && j.getRequestId().equals(i.getArgument(1)))
        .findFirst());
    when(events.save(any())).thenAnswer(i -> {
      history.add(i.getArgument(0));
      return i.getArgument(0);
    });
    when(events.findAllByJobIdOrderByAtAscEventIdAsc(anyString())).thenAnswer(i -> history.stream()
        .filter(e -> e.getJobId().equals(i.getArgument(0))).toList());
    service = new CoordLectureService(jobs, events, mock(CodiProductionUsage.class), clock);
  }

  ObjectNode req(String requestId, int lengthSec) {
    return JSON.createObjectNode().put("requestId", requestId).put("concept", "덕명중 L5 관계대명사")
        .put("lengthSec", lengthSec).put("style", "CHALK");
  }

  ArrayNode scenes(int... secs) {
    ArrayNode arr = JSON.createArrayNode();
    int no = 1;
    for (int s : secs) {
      arr.add(JSON.createObjectNode().put("no", no++).put("sec", s).put("screen", "칠판: who/which/that")
          .put("narration", "관계대명사는 앞 명사를 꾸며 줍니다."));
    }
    return arr;
  }

  String requested(int lengthSec) {
    return (String) service.request(ADMIN, "Claude", req("lec-0001", lengthSec)).get("jobId");
  }

  @Test
  @DisplayName("given 관리자·올바른 입력 / when 인강 요청 / then CONTI 상태·버전 0·빈 장면으로 생성된다")
  void request_createsContiJob() {
    // given + when
    Map<String, Object> out = service.request(ADMIN, "Claude", req("lec-0001", 20));

    // then
    assertThat(out.get("status")).isEqualTo(CoordLectureService.CONTI);
    assertThat(out.get("lengthSec")).isEqualTo(20);
    assertThat(out.get("style")).isEqualTo("CHALK");
    assertThat(out.get("contiVersion")).isEqualTo(0);
    assertThat((List<?>) out.get("scenes")).isEmpty();
    assertThat(store).hasSize(1);
    assertThat(store.values().iterator().next().getKind()).isEqualTo(CoordLectureService.KIND);
  }

  @Test
  @DisplayName("given 같은 requestId / when 두 번 요청 / then 같은 작업을 돌려주고 중복 생성하지 않는다")
  void request_sameRequestIdIsIdempotent() {
    // given
    String first = requested(20);

    // when
    Map<String, Object> again = service.request(ADMIN, "Claude", req("lec-0001", 20));

    // then
    assertThat(again.get("jobId")).isEqualTo(first);
    assertThat(store).hasSize(1);
  }

  @Test
  @DisplayName("given lengthSec가 범위 밖 / when 요청 / then 거부한다")
  void request_rejectsBadLength() {
    // given + when + then
    assertThatThrownBy(() -> service.request(ADMIN, "Claude", req("lec-0001", 5)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("given 관리자가 아님(TUTOR) / when 요청 / then 접근이 거부된다(1단계 관리자 전용)")
  void request_tutorDenied() {
    // given + when + then
    assertThatThrownBy(() -> service.request(TUTOR, "Claude", req("lec-0001", 20)))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @DisplayName("given CONTI 작업 / when 목표 길이에 맞는 장면 저장 / then 버전이 1 오르고 장면이 담긴다")
  void contiSave_storesScenesAndBumpsVersion() {
    // given
    String jobId = requested(20);

    // when
    Map<String, Object> out = service.contiSave(ADMIN, jobId,
        JSON.createObjectNode().set("scenes", scenes(8, 8, 4)));

    // then
    assertThat(out.get("contiVersion")).isEqualTo(1);
    assertThat((List<?>) out.get("scenes")).hasSize(3);
    assertThat(history).anyMatch(e -> CoordLectureService.ACTOR.equals(e.getActor())
        && e.getMessage().contains("콘티 v1"));
  }

  @Test
  @DisplayName("given CONTI 작업 / when 장면 시간 합이 목표와 크게 다름 / then 거부한다")
  void contiSave_rejectsWhenDurationOff() {
    // given
    String jobId = requested(20);

    // when + then (합계 60초 = 20초의 3배)
    assertThatThrownBy(() -> service.contiSave(ADMIN, jobId,
        JSON.createObjectNode().set("scenes", scenes(30, 30))))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("given 콘티를 두 번 저장 / when 콘티 읽기 / then 최신 장면과 버전별 기록(history)을 돌려준다")
  void contiRead_returnsLatestAndHistory() {
    // given
    String jobId = requested(20);
    service.contiSave(ADMIN, jobId, JSON.createObjectNode().set("scenes", scenes(10, 10)));
    service.contiSave(ADMIN, jobId, JSON.createObjectNode().set("scenes", scenes(8, 8, 4)));

    // when
    Map<String, Object> out = service.contiRead(ADMIN, jobId);

    // then
    assertThat(out.get("contiVersion")).isEqualTo(2);
    assertThat((List<?>) out.get("scenes")).hasSize(3);
    assertThat((List<?>) out.get("history")).hasSize(3); // 요청 + 저장 2회
  }

  @Test
  @DisplayName("given 없는 jobId / when 현황 조회 / then 접근이 거부된다")
  void status_unknownJobDenied() {
    // given + when + then
    assertThatThrownBy(() -> service.status(ADMIN, "no-such-job"))
        .isInstanceOf(AccessDeniedException.class);
  }
}
