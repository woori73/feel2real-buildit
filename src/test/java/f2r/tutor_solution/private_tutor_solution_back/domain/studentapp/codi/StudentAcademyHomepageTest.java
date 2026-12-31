package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.PublicSiteProperties;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.AcademyStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.AcademyEasyBusinessLink;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.AcademyEasyBusinessLinkRepository;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class StudentAcademyHomepageTest {
  AcademyEasyBusinessLinkRepository links = mock(AcademyEasyBusinessLinkRepository.class);
  StudentAcademyHomepage homepage = new StudentAcademyHomepage(links, new PublicSiteProperties("feel2real.co.kr"));

  @Test
  @DisplayName("given 서로 다른 학원 when 주소를 찾으면 then 학생이 다니는 학원의 주소만 준다")
  void ownAcademyOnly() {
    // given
    link(1L, "eduholic", AcademyStatus.PUBLISHED, true);
    link(2L, "other", AcademyStatus.PUBLISHED, true);
    // when / then
    assertThat(homepage.url(1L)).isEqualTo("https://eduholic.feel2real.co.kr/");
    assertThat(homepage.url(2L)).isEqualTo("https://other.feel2real.co.kr/");
  }

  @Test
  @DisplayName("given 연결이 없거나 비공개인 학원 when 주소를 찾으면 then 주소를 주지 않는다")
  void hiddenWhenNotPublic() {
    // given
    link(3L, "draft", AcademyStatus.DRAFT, true);
    link(4L, "invisible", AcademyStatus.PUBLISHED, false);
    // when / then
    assertThat(homepage.url(3L)).isNull();
    assertThat(homepage.url(4L)).isNull();
    assertThat(homepage.url(5L)).isNull();
  }

  private void link(Long businessId, String handle, AcademyStatus status, boolean visible) {
    var academy = mock(Academy.class);
    when(academy.getHandle()).thenReturn(handle);
    when(academy.getStatus()).thenReturn(status);
    when(academy.isVisible()).thenReturn(visible);
    when(links.findAllByBusiness_BusinessIdOrderByLinkIdAsc(businessId))
        .thenReturn(List.of(new AcademyEasyBusinessLink(academy, null)));
  }
}
