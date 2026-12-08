package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.json.JsonMapper;

class DailyAttendanceTest {
  private final JdbcTemplate db =
      new JdbcTemplate(
          new DriverManagerDataSource(
              "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", ""));
  private final CoordIdentityRepository ids = mock(CoordIdentityRepository.class);
  private final DailyAttendance daily = new DailyAttendance(db, ids);
  private final LocalDate tue = LocalDate.of(2026, 12, 8);

  @BeforeEach
  void setup() {
    db.execute(
        "CREATE TABLE easy_classes(class_id BIGINT PRIMARY KEY,business_id BIGINT,name"
            + " VARCHAR(60),weekdays VARCHAR(40),created_at DATE,ended_at DATE,status VARCHAR(20))");
    db.execute(
        "CREATE TABLE easy_students(student_id BIGINT PRIMARY KEY,name VARCHAR(30),status"
            + " VARCHAR(10),enrolled_on DATE,parent_phone VARCHAR(20))");
    db.execute(
        "CREATE TABLE easy_student_weekday_schedules(student_id BIGINT,business_id BIGINT,weekdays"
            + " VARCHAR(40))");
    db.execute(
        "CREATE TABLE easy_class_members(student_id BIGINT,class_id BIGINT,assigned_on"
            + " DATE,released_on DATE)");
    db.execute(
        "CREATE TABLE easy_attendance_events(event_id BIGINT AUTO_INCREMENT PRIMARY KEY,business_id"
            + " BIGINT,student_id BIGINT,class_id BIGINT,event_type VARCHAR(20),occurred_at"
            + " TIMESTAMP,occurred_on DATE,superseded BOOLEAN)");
    db.update(
        "INSERT INTO easy_students VALUES"
            + " (1,'가별','ENROLLED',NULL,'010-1234-5678'),(2,'나솔','ENROLLED',NULL,NULL),(3,'다빛','ENROLLED',NULL,NULL),(4,'라별','ENROLLED',NULL,NULL)");
    db.update("INSERT INTO easy_classes VALUES (90,2,'타 학원','TUE','2026-01-01',NULL,'ACTIVE')");
    db.update("INSERT INTO easy_student_weekday_schedules VALUES (4,2,'TUE')");
    when(ids.linkedNames(1L)).thenReturn(List.of("가별", "나솔", "다빛"));
  }

  void withClass() {
    db.update("INSERT INTO easy_classes VALUES (10,1,'새싹반','TUE','2026-01-01',NULL,'ACTIVE')");
    db.update(
        "INSERT INTO easy_class_members VALUES (1,10,'2026-01-01',NULL),(2,10,'2026-01-01',NULL)");
  }

  void event(int student, String type, String time, boolean superseded) {
    db.update(
        "INSERT INTO"
            + " easy_attendance_events(business_id,student_id,class_id,event_type,occurred_at,occurred_on,superseded)"
            + " VALUES (1,?,NULL,?,?,?,?)",
        student,
        type,
        tue + " " + time,
        tue,
        superseded);
  }

  @Test
  void givenIndividualSchedule_whenDateOnly_thenFlatMaskedRosterWithTimeOnlyForRecords() {
    db.update("INSERT INTO easy_student_weekday_schedules VALUES (1,1,'TUE'),(2,1,'TUE')");
    event(1, "LATE", "14:10:00", false);
    event(1, "CHECK_OUT", "15:30:00", false);
    var sheet = daily.read(1, tue, null);
    assertThat(sheet.groups()).isNull();
    assertThat(sheet.students())
        .containsExactly(
            new DailyAttendance.Student("가○", "지각", "14:10"),
            new DailyAttendance.Student("나○", "미기록", null));
    String result = JsonMapper.builder().build().writeValueAsString(sheet);
    assertThat(result).doesNotContain("가별", "나솔", "라○", "phone", "groups", "010-", "\"time\":null");
  }

  @Test
  void
      givenScheduledClass_whenDateOnly_thenCountArrivalsAbsencesAndUnrecordedFromEffectiveRecords() {
    withClass();
    event(1, "ABSENT", "12:30:00", true);
    event(1, "CHECK_IN", "13:00:00", false);
    var sheet = daily.read(1, tue, null);
    assertThat(sheet.students()).isNull();
    assertThat(sheet.groups())
        .singleElement()
        .satisfies(
            g -> {
              assertThat(g.className()).isEqualTo("새싹반");
              assertThat(List.of(g.present(), g.absent(), g.unrecorded()))
                  .containsExactly(1L, 0L, 1L);
            });
  }

  @Test
  void givenTwoClassesToday_whenCheckInHasNoClass_thenEachScheduledSeatShowsTheSameArrival() {
    db.update("INSERT INTO easy_classes VALUES (10,1,'가반','TUE','2026-01-01',NULL,'ACTIVE'),"
        + "(11,1,'나반','TUE','2026-01-01',NULL,'ACTIVE'),(12,1,'다반','WED','2026-01-01',NULL,'ACTIVE')");
    db.update("INSERT INTO easy_class_members VALUES (1,10,'2026-01-01',NULL),"
        + "(1,11,'2026-01-01',NULL),(1,12,'2026-01-01',NULL)");
    event(1, "CHECK_IN", "14:00:00", false);
    event(1, "CHECK_OUT", "17:30:00", false);

    var groups = daily.read(1, tue, null).groups();

    assertThat(groups).extracting(DailyAttendance.Group::className).containsExactly("가반", "나반");
    assertThat(groups).allSatisfy(group -> {
      assertThat(group.present()).isOne();
      assertThat(group.unrecorded()).isZero();
      assertThat(group.students()).containsExactly(new DailyAttendance.Student("가○", "등원", "14:00"));
    });
    assertThat(daily.read(1, tue, 11L).groups()).containsExactly(groups.getLast());
  }

  @Test
  void givenEndedClassWithUnreleasedMember_whenQuerying_thenOnlyShownWhileClassWasActive() {
    withClass();
    db.update("UPDATE easy_classes SET status='ENDED',ended_at=? WHERE class_id=10", tue);
    assertThat(daily.read(1, tue, null).groups()).extracting(DailyAttendance.Group::className)
        .containsExactly("새싹반");
    var later = daily.read(1, tue.plusWeeks(1), null);
    assertThat(later.groups()).isNull();
    assertThat(later.students()).isEmpty();
  }

  @Test
  void givenMixedAcademy_whenQuerying_thenUnassignedHaveTheirOwnGroupAndClassFilterStaysScoped() {
    withClass();
    db.update("INSERT INTO easy_student_weekday_schedules VALUES (3,1,'TUE')");
    event(3, "ABSENT", "15:00:00", false);
    var sheet = daily.read(1, tue, null);
    assertThat(sheet.groups())
        .extracting(DailyAttendance.Group::className)
        .containsExactly("새싹반", "반 없음");
    assertThat(sheet.groups().getLast().absent()).isOne();
    assertThat(daily.read(1, tue, 10L).groups()).containsExactly(sheet.groups().getFirst());
    assertThatThrownBy(() -> daily.read(1, tue, 90L)).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void givenNoScheduledLessons_whenQuerying_thenOnlyRecordedStudentsAndExplicitNotice() {
    event(3, "CHECK_IN", "13:10:00", false);
    assertThat(daily.read(1, tue, null).students())
        .containsExactly(new DailyAttendance.Student("다○", "등원", "13:10"));
    assertThat(daily.read(1, tue, null).notice()).isEqualTo("오늘 예정된 학생 정보 없음");
    assertThat(daily.read(1, tue.plusDays(1), null).students()).isEmpty();
    assertThat(daily.read(1, tue, 99L).notice()).isEqualTo("반이 없는 학원입니다");
  }
}
