package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.PublicSiteProperties;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.dto.AcademyResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.AcademyStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.AcademyEasyBusinessLink;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.AcademyEasyBusinessLinkRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 학생이 다니는 학원(접속 코드의 사업체에 연결된 학원)의 공개 홈페이지 주소. */
@Component
@RequiredArgsConstructor
public class StudentAcademyHomepage {
  private final AcademyEasyBusinessLinkRepository links;
  private final PublicSiteProperties site;

  /** 공개 중인 홈페이지가 없으면 null(화면에서 버튼을 숨긴다). */
  @Transactional(readOnly = true)
  public String url(Long businessId) {
    return links.findAllByBusiness_BusinessIdOrderByLinkIdAsc(businessId).stream()
        .map(AcademyEasyBusinessLink::getAcademy)
        .filter(a -> a.getStatus() == AcademyStatus.PUBLISHED && a.isVisible())
        .findFirst().map(a -> AcademyResponse.publicUrl(a, site.baseDomain())).orElse(null);
  }
}
