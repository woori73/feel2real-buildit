package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.HeroMediaSlot;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyAssistantEditService;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyMediaService;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyWorkingCopyService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
class CodiHomepageDrafts {
  private final AcademyRepository academies;
  private final AcademyWorkingCopyService workingCopy;
  private final AcademyMediaService media;
  private final AcademyAssistantEditService editor;

  void requireOwner(AuthenticatedPrincipal owner, long academy) {
    academies.findByTutor_UserId(owner.userId()).filter(a -> a.getAcademyId() == academy)
        .orElseThrow(() -> McpOAuth.error(403, "invalid_owner"));
  }

  Map<String, Object> stagePhoto(AuthenticatedPrincipal owner, String key, MultipartFile photo) {
    return McpAcademyTools.asUser(owner, () -> {
      var slot = HeroMediaSlot.from(key);
      long revision = workingCopy.open(owner).revision();
      String stored = media.storeHeroImage(owner, slot, photo);
      var saved = editor.stageUploadedMedia(owner, slot.key(), stored, revision);
      return Map.of("status", "draft_updated", "message", saved.reply(), "revision", saved.revision(),
          "previewUrl", "/tutor/academy/preview");
    });
  }
}
