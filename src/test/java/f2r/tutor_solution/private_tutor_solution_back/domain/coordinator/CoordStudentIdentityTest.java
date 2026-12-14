package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class CoordStudentIdentityTest {
  static CoordStudentIdentity fixture() {
    var repo = mock(CoordIdentityRepository.class);
    var students = List.of(student(11L, "김민수", 2), student(12L, "김민수", 3), student(13L, "이수", 1));
    var rows = List.of(row(11L, "화목 중2"), row(12L, "월수 중3"), row(13L, null));
    when(repo.findByNameOrderByStudentIdAsc(anyString())).thenAnswer(i -> students.stream()
        .filter(s -> s.getName().equals(i.getArgument(0))).toList());
    when(repo.rows(eq(3L), anyCollection())).thenAnswer(i -> rows.stream()
        .filter(r -> i.<Collection<Long>>getArgument(1).contains(r.getStudentId())).toList());
    return new CoordStudentIdentity(repo, "unit-only");
  }

  private static EasyStudent student(long id, String name, int grade) {
    var s = EasyStudent.builder().name(name).grade((byte)grade).build();
    ReflectionTestUtils.setField(s, "studentId", id);
    return s;
  }

  private static CoordIdentityRepository.Row row(long id, String className) {
    return new CoordIdentityRepository.Row() {
      public Long getStudentId() { return id; }
      public String getClassName() { return className; }
    };
  }

  @Test void givenStudentRecordedOnlyInOwnAcademy_whenRequireOwnedOnly_thenAllowed() {
    // given
    var repo = mock(CoordIdentityRepository.class);
    when(repo.linkedBusinessIds(11L)).thenReturn(List.of(3L, 4L));
    var guard = new CoordStudentIdentity(repo, "unit-only");

    // when / then — 학원 A의 사업체 3·4에만 기록이 있으면 학원 A 원장이 원부를 바꿀 수 있다
    assertThatCode(() -> guard.requireOwnedOnly(11L, List.of(3L, 4L))).doesNotThrowAnyException();
  }

  @Test void givenStudentAlsoRecordedInOtherAcademy_whenRequireOwnedOnly_thenDenied() {
    // given
    var repo = mock(CoordIdentityRepository.class);
    when(repo.linkedBusinessIds(12L)).thenReturn(List.of(3L, 9L));
    when(repo.linkedBusinessIds(13L)).thenReturn(List.of());
    var guard = new CoordStudentIdentity(repo, "unit-only");

    // when / then — 학원 B(사업체 9)에도 기록이 있거나 어디에도 기록이 없으면 거절
    assertThatThrownBy(() -> guard.requireOwnedOnly(12L, List.of(3L)))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class).hasMessageContaining("다른 학원");
    assertThatThrownBy(() -> guard.requireOwnedOnly(13L, List.of(3L)))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
  }

  @Test void givenTutorAndSharedOrphan_whenPreparingChange_thenOnlyOwnLinkedCandidatesAreUsed() {
    var repo = mock(CoordIdentityRepository.class);
    var own = student(11L, "김민수", 2);
    var orphan = student(12L, "김민수", 3);
    when(repo.findByNameOrderByStudentIdAsc("김민수")).thenReturn(List.of(own, orphan));
    when(repo.rows(eq(3L), anyCollection(), eq(false))).thenReturn(List.of(row(11L, null)));
    var guard = new CoordStudentIdentity(repo, "unit-only");
    var previous = org.springframework.security.core.context.SecurityContextHolder.getContext();
    var context = org.springframework.security.core.context.SecurityContextHolder.createEmptyContext();
    context.setAuthentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
        new f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal(5L, "pilot", "TUTOR"), null));
    org.springframework.security.core.context.SecurityContextHolder.setContext(context);
    try {
      assertThat(guard.require(3L, 11L, "김민수", null, null, null).studentId()).isEqualTo(11L);
      assertThatThrownBy(() -> guard.require(3L, 12L, "김민수", null, null, null))
          .isInstanceOf(IllegalArgumentException.class);
      verify(repo, atLeastOnce()).rows(eq(3L), anyCollection(), eq(false));
      verify(repo, never()).rows(eq(3L), anyCollection());
    } finally {
      org.springframework.security.core.context.SecurityContextHolder.setContext(previous);
    }
  }

  @Test void givenScopedHomonyms_whenMissingWrongOrStaleEvidence_thenConflictWithoutRawIdentity() {
    var guard = fixture();
    var other = guard.require(3L, 12L, "김민수", null, 3, "월수 중3");
    for (Runnable request : List.<Runnable>of(
        () -> guard.require(3L, 11L, "김민수", null, null, null),
        () -> guard.require(3L, 11L, "김민수", null, 3, "월수 중3"),
        () -> guard.require(3L, 11L, "김민수", other.studentRef(), null, null),
        () -> guard.require(3L, 11L, "김민수", guard.candidate(4L,11L,"김민수",2,List.of("화목 중2")).studentRef(), null, null),
        () -> guard.require(3L, 11L, "김민수", guard.candidate(3L,11L,"김민수",1,List.of("옛반")).studentRef(), null, null))) {
      assertThatThrownBy(request::run).isInstanceOfSatisfying(CoordStudentIdentity.AmbiguousStudent.class, e -> {
        assertThat(e.getStatusCode().value()).isEqualTo(409);
        assertThat((List<?>) e.details().get("candidates")).hasSize(2);
        assertThat(e.details().toString()).contains("김○수").doesNotContain("김민수");
      });
    }
  }

  @Test void givenWithdrawnHomonym_whenSelectingAttendanceCandidate_thenOnlyTheEnrolledStudentIsEligible() {
    var repo = mock(CoordIdentityRepository.class);
    var enrolled = student(11L, "김민수", 2);
    var withdrawn = student(12L, "김민수", 2);
    withdrawn.update(withdrawn.getName(), null, (byte) 2, null, null, EasyStudentStatus.WITHDRAWN, null, null);
    when(repo.findByNameOrderByStudentIdAsc("김민수")).thenReturn(List.of(enrolled, withdrawn));
    when(repo.rows(3L, List.of(11L))).thenReturn(List.of(row(11L, "가반")));
    var guard = new CoordStudentIdentity(repo, "unit-only");

    assertThat(guard.requireAttendance(3L, 11L, "김민수", null, null, null, false).studentId()).isEqualTo(11L);
    assertThatThrownBy(() -> guard.requireAttendance(3L, 12L, "김민수", null, null, null, false))
        .isInstanceOf(IllegalArgumentException.class);
    verify(repo, never()).rows(3L, List.of(11L, 12L));
  }

  @Test void givenIdenticalGradeAndClass_whenUsingOnlyLabels_thenAskForExplicitNumberAndReference() {
    var repo = mock(CoordIdentityRepository.class);
    when(repo.findByNameOrderByStudentIdAsc("김민수")).thenReturn(
        List.of(student(11L, "김민수", 2), student(12L, "김민수", 2)));
    when(repo.rows(eq(3L), anyCollection())).thenReturn(List.of(row(11L, "가반"), row(12L, "가반")));
    var guard = new CoordStudentIdentity(repo, "unit-only");
    assertThatThrownBy(() -> guard.require(3L, 11L, "김민수", null, 2, "가반"))
        .isInstanceOf(CoordStudentIdentity.AmbiguousStudent.class);
    var selected = guard.candidate(3L, 11L, "김민수", 2, List.of("가반"));
    assertThat(guard.require(3L, 11L, "김민수", selected.studentRef(), null, null)).isEqualTo(selected);
  }

  @Test void givenSelectionOrSingleStudent_whenPreparing_thenBindExactTarget() {
    var guard = fixture();
    var chosen = guard.require(3L, 12L, "김민수", null, 3, "월수 중3");
    assertThat(guard.require(3L, 12L, "김민수", chosen.studentRef(), null, null)).isEqualTo(chosen);
    assertThat(guard.require(3L, 13L, "이수", null, null, null).studentId()).isEqualTo(13L);
  }
}
