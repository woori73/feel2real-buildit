package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

@DisplayName("CodiProductionUsage — 학원별 월 인강 한도(조회·검사·예약·환원)")
class CodiProductionUsageTest {

  static final long F2R = 0L; // 내부 계정
  static final long ACADEMY = 100L;
  // 2026-12-02 KST → 이번 달 period_start = 2026-12-01
  final Clock clock = Clock.fixed(LocalDateTime.of(2026, 12, 2, 10, 0).atZone(KstTime.ZONE).toInstant(), KstTime.ZONE);

  AcademyRepository academies;
  EasyTutorAccessService access;
  JdbcTemplate jdbc;
  CodiProductionUsage usage;

  @BeforeEach
  void setUp() {
    academies = mock(AcademyRepository.class);
    access = mock(EasyTutorAccessService.class);
    jdbc = mock(JdbcTemplate.class);
    usage = new CodiProductionUsage(academies, access, jdbc, clock);
    usage.setDefaultLectureLimitMinutes(60); // 설정 기본 한도
  }

  Academy academyWithLimit(Integer limit) {
    Academy a = mock(Academy.class);
    when(a.getLectureMinuteLimit()).thenReturn(limit);
    return a;
  }

  void usedSeconds(long seconds) {
    when(jdbc.queryForObject(anyString(), eq(Long.class), any(), any(), any())).thenReturn(seconds);
  }

  @Test
  @DisplayName("given 내부 계정(academyId=0) / when 한도 조회 / then 0(무제한)")
  void lectureLimitMinutes_internalUnlimited() {
    // given + when
    int limit = usage.lectureLimitMinutes(F2R);

    // then
    assertThat(limit).isZero();
  }

  @Test
  @DisplayName("given 학원이 한도를 정함(30분) / when 한도 조회 / then 그 값을 쓴다")
  void lectureLimitMinutes_usesAcademyValue() {
    // given
    Academy academy = academyWithLimit(30);
    when(academies.findById(ACADEMY)).thenReturn(Optional.of(academy));

    // when + then
    assertThat(usage.lectureLimitMinutes(ACADEMY)).isEqualTo(30);
  }

  @Test
  @DisplayName("given 학원이 한도 미설정(null) / when 한도 조회 / then 설정 기본값(60분)을 쓴다")
  void lectureLimitMinutes_fallsBackToDefault() {
    // given
    Academy academy = academyWithLimit(null);
    when(academies.findById(ACADEMY)).thenReturn(Optional.of(academy));

    // when + then
    assertThat(usage.lectureLimitMinutes(ACADEMY)).isEqualTo(60);
  }

  @Test
  @DisplayName("given 남은 한도 안 / when 예약 / then 예정 분량을 더한다")
  void reserveLecture_passesWithinLimit() {
    // given 한도 30분(1800초), 이미 1700초 사용
    Academy academy = academyWithLimit(30);
    when(academies.findById(ACADEMY)).thenReturn(Optional.of(academy));
    usedSeconds(1700);

    // when + then (1700 + 50 = 1750 ≤ 1800)
    usage.reserveLecture(ACADEMY, 50);
    verify(jdbc).update(anyString(), eq(50), eq(ACADEMY), any(LocalDate.class), eq("LECTURE_MINUTE"));
  }

  @Test
  @DisplayName("given 한도 초과 / when 한도 검사 / then IllegalStateException")
  void reserveLecture_throwsWhenOver() {
    // given 한도 30분(1800초), 이미 1700초 사용
    Academy academy = academyWithLimit(30);
    when(academies.findById(ACADEMY)).thenReturn(Optional.of(academy));
    usedSeconds(1700);

    // when + then (1700 + 200 = 1900 > 1800)
    assertThatThrownBy(() -> usage.reserveLecture(ACADEMY, 200))
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("30분");
    verify(jdbc, never()).update(anyString(), eq(200), eq(ACADEMY), any(LocalDate.class), eq("LECTURE_MINUTE"));
  }

  @Test
  @DisplayName("given 무제한 학원(한도 0) / when 예약 / then 기본 한도를 넘어도 예약한다")
  void reserveLecture_unlimitedCanExceedDefault() {
    // given
    Academy academy = academyWithLimit(0);
    when(academies.findById(ACADEMY)).thenReturn(Optional.of(academy));

    usedSeconds(3600);

    // when
    usage.reserveLecture(ACADEMY, 120);

    // then
    verify(jdbc).update(anyString(), eq(120), eq(ACADEMY), any(LocalDate.class), eq("LECTURE_MINUTE"));
  }

  @Test
  @DisplayName("given 승인 예약 / when reserveLecture / then 이번 달 period_start를 돌려주고 reserved_qty를 더한다")
  void reserveLecture_upsertsAndReturnsPeriod() {
    // given
    usedSeconds(0);

    // when
    String period = usage.reserveLecture(ACADEMY, 120);

    // then
    assertThat(period).isEqualTo("2026-12-01");
    verify(jdbc).update(anyString(), eq(ACADEMY), eq(LocalDate.of(2026, 12, 1)),
        eq(LocalDate.of(2026, 12, 31)), eq("LECTURE_MINUTE"));
    verify(jdbc).update(anyString(), eq(120), eq(ACADEMY), eq(LocalDate.of(2026, 12, 1)), eq("LECTURE_MINUTE"));
  }

  @Test
  @DisplayName("given 예약 기록 없음(period 빈값) / when 환원 / then 아무것도 하지 않는다")
  void releaseLectureReservation_noopWhenBlank() {
    // given + when
    usage.releaseLectureReservation(ACADEMY, "", 120);

    // then
    verify(jdbc, never()).update(anyString(), any(), any(), any(), any());
  }

  @Test
  @DisplayName("given 예약된 달 / when 환원 / then 그 달 reserved_qty를 깎는다")
  void releaseLectureReservation_decrementsReserved() {
    // given + when
    usage.releaseLectureReservation(ACADEMY, "2026-12-01", 120);

    // then
    verify(jdbc).update(anyString(), eq(120), eq(ACADEMY), eq(LocalDate.of(2026, 12, 1)), eq("LECTURE_MINUTE"));
  }

  @Test
  @DisplayName("given 취소된 인강에 확정 사용량 75초(12월 1일 KST) / when 무효 처리 / then 원장 행은 VOIDED로 남고 그 달 합계에서 뺀다")
  void voidLectureUsage_marksVoidedAndSubtracts() {
    // given — created_at은 UTC 2026-11-30 16:00 = KST 12월 1일 01:00
    when(jdbc.queryForList(anyString(), eq("job-1"), eq("LECTURE_MINUTE"))).thenReturn(List.of(
        Map.of("academy_id", ACADEMY, "qty", 75, "created_at", LocalDateTime.of(2026, 11, 30, 16, 0))));

    // when
    int voided = usage.voidLectureUsage("job-1");

    // then
    assertThat(voided).isEqualTo(75);
    verify(jdbc).update(org.mockito.ArgumentMatchers.contains("status='VOIDED'"), eq("job-1"), eq("LECTURE_MINUTE"));
    verify(jdbc).update(org.mockito.ArgumentMatchers.contains("confirmed_qty - ?"), eq(75), eq(ACADEMY),
        eq(LocalDate.of(2026, 12, 1)), eq("LECTURE_MINUTE"));
  }

  @Test
  @DisplayName("given 기록된 사용량 없음 / when 무효 처리 / then 아무것도 바꾸지 않는다")
  void voidLectureUsage_noopWhenNothingRecorded() {
    // given
    when(jdbc.queryForList(anyString(), eq("job-2"), eq("LECTURE_MINUTE"))).thenReturn(List.of());

    // when
    int voided = usage.voidLectureUsage("job-2");

    // then
    assertThat(voided).isZero();
    verify(jdbc, never()).update(anyString(), any(), any());
  }
}
