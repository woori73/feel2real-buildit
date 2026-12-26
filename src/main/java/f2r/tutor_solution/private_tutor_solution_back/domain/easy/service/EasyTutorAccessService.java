package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import f2r.tutor_solution.private_tutor_solution_back.config.security.AuthenticatedUserResolver;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.AcademyStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.AcademyEasyBusinessLink;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.AcademyEasyBusinessLinkRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyBusinessRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.AcademyAssistantAdapter;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EasyTutorAccessService {

  private final AuthenticatedUserResolver authResolver;
  private final AcademyRepository academyRepository;
  private final EasyBusinessRepository businessRepository;
  private final AcademyEasyBusinessLinkRepository linkRepository;
  private final AcademyAssistantAdapter academyCraft;

  public List<EasyBusinessResponse> allowedBusinesses(
      JwtTokenProvider.AuthenticatedPrincipal principal) {
    if (isAdmin(principal)) {
      return businessRepository.findAllByActiveTrueOrderBySortOrderAsc().stream()
          .map(EasyBusinessResponse::from)
          .toList();
    }
    Academy academy = requireOwnedAcademy(principal);
    return linkRepository
        .findAllByAcademy_AcademyIdOrderByBusiness_SortOrderAsc(academy.getAcademyId())
        .stream()
        .map(AcademyEasyBusinessLink::getBusiness)
        .filter(business -> isAvailable(academy, business))
        .map(EasyBusinessResponse::from)
        .toList();
  }

  /**
   * requestedBusinessId is only a selector. Authority comes from the authenticated tutor's
   * Academy and the server-side link row; no client-provided owner or academy identifier is used.
   */
  public EasyBusiness requireAllowedBusiness(
      JwtTokenProvider.AuthenticatedPrincipal principal, Long requestedBusinessId) {
    if (requestedBusinessId == null) {
      throw new IllegalArgumentException("businessId는 필수입니다.");
    }
    if (isAdmin(principal)) {
      EasyBusiness business = businessRepository.findById(requestedBusinessId)
          .orElseThrow(() -> new AccessDeniedException("사업체를 찾을 수 없습니다."));
      if (!business.isActive()) {
        throw new AccessDeniedException("비활성 사업체에는 접근할 수 없습니다.");
      }
      return business;
    }
    Academy academy = requireOwnedAcademy(principal);
    AcademyEasyBusinessLink link = linkRepository
        .findByAcademy_AcademyIdAndBusiness_BusinessId(
            academy.getAcademyId(), requestedBusinessId)
        .orElseThrow(() -> new AccessDeniedException("연결되지 않은 사업체입니다."));
    EasyBusiness business = link.getBusiness();
    if (!isAvailable(academy, business)) {
      throw new AccessDeniedException("비활성 사업체에는 접근할 수 없습니다.");
    }
    return business;
  }

  public boolean linked(Long academyId, Long businessId) {
    return linkRepository.existsByAcademy_AcademyIdAndBusiness_BusinessId(academyId, businessId);
  }

  private static boolean isAvailable(Academy academy, EasyBusiness business) {
    return business.isActive() && academy.isVisible()
        && (academy.getStatus() == AcademyStatus.PUBLISHED
            || EasyAcademyProvisioning.businessCode(academy.getAcademyId()).equals(business.getCode()));
  }

  @Transactional
  public EasyBusinessResponse link(Long academyId, Long businessId) {
    Academy academy = academyRepository.findById(academyId)
        .orElseThrow(() -> new IllegalArgumentException("Academy를 찾을 수 없습니다."));
    EasyBusiness business = businessRepository.findById(businessId)
        .orElseThrow(() -> new IllegalArgumentException("사업체를 찾을 수 없습니다."));
    if (!linkRepository.existsByAcademy_AcademyIdAndBusiness_BusinessId(
        academyId, businessId)) {
      linkRepository.save(new AcademyEasyBusinessLink(academy, business));
    }
    return EasyBusinessResponse.from(business);
  }

  @Transactional
  public void unlink(Long academyId, Long businessId) {
    linkRepository.deleteByAcademy_AcademyIdAndBusiness_BusinessId(academyId, businessId);
  }

  private boolean isAdmin(JwtTokenProvider.AuthenticatedPrincipal principal) {
    return principal != null && principal.codiAcademyId() == null && "ADMIN".equals(principal.role());
  }

  private Academy requireOwnedAcademy(
      JwtTokenProvider.AuthenticatedPrincipal principal) {
    if (principal != null && principal.codiAcademyId() != null) {
      Long linkedAcademyId = academyCraft.codiOwnerAcademyId(principal);
      if (!linkedAcademyId.equals(principal.codiAcademyId())) {
        throw new AccessDeniedException("코디 업무 학원에 대한 권한이 없습니다.");
      }
      return academyRepository.findById(linkedAcademyId)
          .orElseThrow(() -> new AccessDeniedException("코디 업무 학원에 대한 권한이 없습니다."));
    }
    authResolver.requireTutor(principal);
    Academy academy = academyRepository.findByTutor_UserId(principal.userId())
        .orElseThrow(() -> new AccessDeniedException("연결된 Academy가 없습니다."));
    authResolver.verifyOwnsAcademy(academy);
    return academy;
  }
}
