package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.AcademyEasyBusinessLink;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.AcademyEasyBusinessLinkRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyBusinessRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EasyAcademyProvisioning {
  private final AcademyRepository academies;
  private final EasyBusinessRepository businesses;
  private final AcademyEasyBusinessLinkRepository links;

  private static final String CODE_PREFIX = "ACADEMY-";

  static String businessCode(long academyId) {
    return CODE_PREFIX + academyId;
  }

  static boolean isProvisionedAcademy(EasyBusiness business) {
    return business.getCode().matches(CODE_PREFIX + "[1-9][0-9]*");
  }

  /** Serialize initial setup and preserve any business already assigned by an operator. */
  @Transactional
  public void ensureForOwner(long userId) {
    academies.findForUpdateByTutorUserId(userId).ifPresent(this::ensureLinked);
  }

  /** 학원 이름을 고치면, 그 이름으로 자동 생성한 사업체 이름도 맞춘다. 운영자가 따로 정한 사업체 이름은 그대로 둔다. */
  @Transactional
  public void renameOwned(Academy academy, String name) {
    links.findAllByAcademy_AcademyIdOrderByBusiness_SortOrderAsc(academy.getAcademyId()).stream().map(AcademyEasyBusinessLink::getBusiness)
        .filter(EasyAcademyProvisioning::isProvisionedAcademy).forEach(b -> b.rename(name));
  }

  /** The caller holds the academy write lock. */
  public void ensureLinked(Academy academy) {
    long academyId = academy.getAcademyId();
    if (!links.findAllByAcademy_AcademyIdOrderByBusiness_SortOrderAsc(academyId).isEmpty()) return;
    String code = businessCode(academyId);
    EasyBusiness business = businesses.findByCode(code).orElseGet(() -> businesses.save(
        EasyBusiness.builder().code(code).name(academy.getName()).active(true).sortOrder(1000).build()));
    links.save(new AcademyEasyBusinessLink(academy, business));
  }
}
