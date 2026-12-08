package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyAssistantEditService;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyAssistantEditService.DirectEdit;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyAssistantEditService.EditOutcome;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyService;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyAssistantService;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyWorkingCopyService;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService;
import f2r.tutor_solution.private_tutor_solution_back.domain.lmscontent.service.LmsContentAdminService;
import f2r.tutor_solution.private_tutor_solution_back.domain.lmsenrollment.dto.LmsEnrollmentDtos.GrantRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.lmsenrollment.service.LmsEnrollmentService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Supplier;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * MCP {@code academy:manage} — 학원 원장 계정이 말로 자기 학원을 관리한다(2026-11-19 사용자 허용).
 *
 * <ul>
 *   <li>LMS: 강좌·콘텐츠 목록, 수강 현황(가린 이름) 조회. 콘텐츠 공개/비공개와 수강 허용/회수는 <b>대화 확인 뒤</b>에만 실행한다 —
 *       1차 호출은 요약과 확인 토큰만 주고, 같은 값 + 토큰으로 다시 불러야 실행된다(토큰 30분, 서버에 저장하지 않음).
 *   <li>홈페이지: 코디가 처음부터 만들고(generate) 문구·색·글꼴·섹션·상담 버튼을 고치고(draft·design) 되돌린다(undo).
 *       모두 작업본(공개본 아님)에만 저장하고 편집기와 같은 되돌리기 스택에 남긴다. 공개 게시는 원장 확인 뒤(publish confirm_token)만.
 *   <li>모든 호출은 그 계정이 소유한 학원에만 미친다(기존 서비스의 소유자 검사를 그대로 쓴다).
 * </ul>
 *
 * <p>기존 학원·LMS 서비스는 SecurityContext에서 로그인 사용자를 읽으므로, MCP 호출 동안에만 MCP 연결의 사용자로 SecurityContext를
 * 채우고 끝나면 원래대로 되돌린다({@link #asUser}).
 */
@Component
public class McpAcademyTools {

  static final long CONFIRM_TTL_SECONDS = 1800;
  /** 말로 바꿀 수 있는 홈페이지 문구(작업본 builderDraft 키). 색·레이아웃·영상·JSON 설정은 제외. */
  static final Map<String, String> TEXT_FIELDS = textFields();
  /** design.colors 이름 → builderDraft 색 키(#RGB·#RRGGBB). */
  static final Map<String, String> COLOR_FIELDS = orderedMap(
      "primary", "colorPrimary", "secondary", "colorSecondary", "accent", "colorAccent",
      "background", "colorBg", "backgroundAlt", "colorBgAlt", "text", "colorText", "textLight", "colorTextLight",
      "border", "colorBorder", "heroBackground", "colorHeroBg", "heroText", "colorHeroText");
  /** cta 이름 → 상담 버튼 키. 전화를 비우면 사업자 정보 전화, 카카오톡 링크를 비우면 그 버튼을 숨긴다. */
  static final Map<String, String> CTA_FIELDS = orderedMap(
      "title", "ctaTitle", "subtitle", "ctaSubtitle", "phone", "ctaPhone", "kakaoUrl", "ctaKakaoUrl",
      "phoneLabel", "ctaPhoneLabel", "kakaoLabel", "ctaKakaoLabel");
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Autowired private AcademyAssistantService publisher;
  private final AcademyRepository academies;
  private final AcademyService academyService;
  private final AcademyWorkingCopyService workingCopy;
  private final AcademyAssistantEditService edits;
  private final LmsContentAdminService lmsContents;
  private final LmsEnrollmentService enrollments;
  private final Clock clock;
  private final byte[] secret;

  @Autowired
  public McpAcademyTools(AcademyRepository academies, AcademyService academyService,
      AcademyWorkingCopyService workingCopy, AcademyAssistantEditService edits, LmsContentAdminService lmsContents,
      LmsEnrollmentService enrollments) {
    this(academies, academyService, workingCopy, edits, lmsContents, enrollments, Clock.systemUTC(), randomSecret());
  }

  McpAcademyTools(AcademyRepository academies, AcademyService academyService, AcademyWorkingCopyService workingCopy,
      AcademyAssistantEditService edits, LmsContentAdminService lmsContents, LmsEnrollmentService enrollments,
      Clock clock, byte[] secret) {
    this.academies = academies;
    this.academyService = academyService;
    this.workingCopy = workingCopy;
    this.edits = edits;
    this.lmsContents = lmsContents;
    this.enrollments = enrollments;
    this.clock = clock;
    this.secret = secret.clone();
  }

  /* ---------------- LMS ---------------- */

  /** 강좌와 콘텐츠(공개 상태) 목록. */
  public Map<String, Object> lmsOverview(AuthenticatedPrincipal p, String base) {
    return asUser(p, () -> {
      String handle = handle(p);
      Map<String, Object> out = new LinkedHashMap<>();
      out.put("academyHandle", handle);
      out.put("lessons", academyService.listOwnedLmsLessonsByHandle(handle).stream().map(l -> {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("lessonId", l.lessonId());
        m.put("name", l.name());
        m.put("schoolName", l.schoolName());
        m.put("gradeLabel", l.gradeLabel());
        return m;
      }).toList());
      out.put("contents", lmsContents.list(handle).contents().stream().map(c -> {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("contentId", c.lmsContentId());
        m.put("lessonId", c.lessonId());
        m.put("lessonName", c.lessonName());
        m.put("title", c.title());
        m.put("status", c.status());
        m.put("publishedAt", c.publishedAt() == null ? null : c.publishedAt().toString());
        return m;
      }).toList());
      out.put("manageUrl", base + "/lms/" + handle + "/manage");
      return out;
    });
  }

  /** 강좌 하나의 수강 현황: 수강 중인 학생·수강 가능한 학생(가린 이름). */
  public Map<String, Object> lmsEnrollments(AuthenticatedPrincipal p, Long lessonId) {
    return asUser(p, () -> {
      var view = enrollments.getView(handle(p), require(lessonId, "lessonId"));
      Map<String, Object> out = new LinkedHashMap<>();
      out.put("lessonId", view.lessonId());
      out.put("enrollments", view.enrollments().stream().map(e -> {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("enrollmentId", e.lmsEnrollmentId());
        m.put("studentId", e.studentId());
        m.put("displayName", CoordinatorService.maskName(e.studentName()));
        m.put("status", e.status());
        return m;
      }).toList());
      out.put("candidates", view.candidates().stream().filter(c -> !c.enrolled()).map(c -> {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("studentId", c.studentId());
        m.put("displayName", CoordinatorService.maskName(c.studentName()));
        m.put("gradeLabel", c.gradeLabel());
        return m;
      }).toList());
      out.put("note", "이름은 가려서 보여 줍니다. 같은 이름이 여럿이면 학년을 보여 주고 사용자가 고르게 하세요.");
      return out;
    });
  }

  /**
   * LMS 변경: PUBLISH·UNPUBLISH {contentId} / GRANT {lessonId, studentId} / REVOKE {lessonId, enrollmentId}.
   * confirm_token이 없으면 실행하지 않고 요약 + 토큰을 준다.
   */
  public Map<String, Object> lmsChange(AuthenticatedPrincipal p, String grantId, JsonNode a) {
    return asUser(p, () -> {
      String handle = handle(p);
      String action = text(a, "action").toUpperCase();
      Map<String, Object> payload = new TreeMap<>();
      payload.put("action", action);
      String summary;
      switch (action) {
        case "PUBLISH", "UNPUBLISH" -> {
          long contentId = require(num(a, "contentId"), "contentId");
          var c = lmsContents.list(handle).contents().stream().filter(x -> x.lmsContentId() == contentId).findFirst()
              .orElseThrow(() -> new IllegalArgumentException("내 학원의 콘텐츠를 찾을 수 없습니다: " + contentId));
          payload.put("contentId", contentId);
          summary = "LMS 콘텐츠 「" + c.title() + "」(" + c.lessonName() + ") " + ("PUBLISH".equals(action) ? "공개" : "비공개로 전환")
              + " — 지금 상태 " + c.status();
        }
        case "GRANT" -> {
          long lessonId = require(num(a, "lessonId"), "lessonId");
          long studentId = require(num(a, "studentId"), "studentId");
          var cand = enrollments.getView(handle, lessonId).candidates().stream().filter(x -> x.studentId() == studentId)
              .findFirst().orElseThrow(() -> new IllegalArgumentException("이 강좌에 수강을 줄 수 있는 학생이 아닙니다: " + studentId));
          if (cand.enrolled()) throw new IllegalStateException("이미 수강 중인 학생입니다.");
          payload.put("lessonId", lessonId);
          payload.put("studentId", studentId);
          summary = CoordinatorService.maskName(cand.studentName()) + " 학생에게 강좌 #" + lessonId + " 수강 허용";
        }
        case "REVOKE" -> {
          long lessonId = require(num(a, "lessonId"), "lessonId");
          long enrollmentId = require(num(a, "enrollmentId"), "enrollmentId");
          var e = enrollments.getView(handle, lessonId).enrollments().stream()
              .filter(x -> x.lmsEnrollmentId() == enrollmentId).findFirst()
              .orElseThrow(() -> new IllegalArgumentException("이 강좌의 수강 기록을 찾을 수 없습니다: " + enrollmentId));
          payload.put("lessonId", lessonId);
          payload.put("enrollmentId", enrollmentId);
          summary = CoordinatorService.maskName(e.studentName()) + " 학생의 강좌 #" + lessonId + " 수강 회수";
        }
        default -> throw new IllegalArgumentException("action은 PUBLISH·UNPUBLISH·GRANT·REVOKE 중 하나입니다. 콘텐츠 올리기·삭제는 LMS 화면에서 합니다.");
      }
      String token = text(a, "confirm_token");
      String subject = grantId + "|" + p.userId() + "|" + JSON.writeValueAsString(payload);
      if (token.isEmpty()) {
        long expires = clock.instant().getEpochSecond() + CONFIRM_TTL_SECONDS;
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("status", "needs_confirmation");
        out.put("summary", summary);
        out.put("confirm_token", expires + "." + digest(subject, expires));
        out.put("message", "아직 바꾸지 않았습니다. summary를 사용자에게 보여 주고 분명히 동의하면 같은 값에 confirm_token만 더해"
            + " 다시 부르세요. 사용자 답 없이 다시 부르지 마세요.");
        return out;
      }
      verify(token, subject);
      Map<String, Object> out = new LinkedHashMap<>();
      switch (action) {
        case "PUBLISH", "UNPUBLISH" -> {
          var c = lmsContents.setPublished(handle, (Long) payload.get("contentId"), "PUBLISH".equals(action));
          out.put("contentId", c.lmsContentId());
          out.put("contentStatus", c.status());
          out.put("undo", "되돌리려면 같은 콘텐츠로 " + ("PUBLISH".equals(action) ? "UNPUBLISH" : "PUBLISH") + "를 요청하세요.");
        }
        case "GRANT" -> {
          var e = enrollments.grant(handle, (Long) payload.get("lessonId"), new GrantRequest((Long) payload.get("studentId"), null));
          out.put("enrollmentId", e.lmsEnrollmentId());
          out.put("undo", "되돌리려면 REVOKE {lessonId, enrollmentId:" + e.lmsEnrollmentId() + "}를 요청하세요.");
        }
        default -> {
          enrollments.revoke(handle, (Long) payload.get("lessonId"), (Long) payload.get("enrollmentId"));
          out.put("undo", "다시 허용하려면 GRANT를 요청하세요.");
        }
      }
      out.put("status", "done");
      out.put("summary", summary);
      return out;
    });
  }

  /* ---------------- 홈페이지 작업본 ---------------- */

  /** 작업본의 소개·문구·디자인·섹션과 revision, 되돌릴 수 있는 단계, 미리보기·편집기 링크. */
  public Map<String, Object> homepageRead(AuthenticatedPrincipal p, String base) {
    return asUser(p, () -> {
      Map<String, Object> out = state(workingCopy.open(p), base);
      out.put("undoDepth", edits.stackInfo(p).undoDepth());
      return out;
    });
  }

  /**
   * 작업본에 소개(intro)·문구(texts)를 저장한다. 공개 홈페이지는 바뀌지 않는다. revision은 homepageRead가 준 값(다른 창 수정 충돌 방지).
   * 편집기와 같은 되돌리기 스택에 남아 academy_homepage_undo로 취소할 수 있다.
   */
  public Map<String, Object> homepageDraft(AuthenticatedPrincipal p, JsonNode a, String base) {
    return asUser(p, () -> {
      long revision = requireRevision(a);
      String intro = a.hasNonNull("intro") ? a.get("intro").asText() : null;
      Map<String, String> patch = texts(a);
      if (intro == null && patch.isEmpty()) throw new IllegalArgumentException("바꿀 intro 또는 texts를 주세요.");
      if (intro != null && intro.isBlank()) throw new IllegalArgumentException("소개는 비워둘 수 없습니다.");
      return applied(p, base, edits.applyDirect(p, revision, request(a, "홈페이지 문구 고치기"),
          new DirectEdit(intro, patch, null, null, false), "홈페이지 문구를 작업본에 고쳤어요.", "CODI"));
    });
  }

  /**
   * 처음부터 만들기(원장 확정 12-07): 학원 정보로 첫 작업본을 만든다. 문구·디자인은 호출한 Claude(코디)가 정해 넘기고, 넘기지 않은
   * 기본 문구는 학원 이름·과목으로만 채운다(경력·실적·숫자는 만들지 않는다). 기존 디자인 키는 비우고 새로 정하며, 원장이 이미 쓴 문구는
   * Claude가 새로 준 항목만 바꾼다. 작업본에만 저장 — 공개본 불변, 되돌리기 한 번으로 직전 작업본으로 돌아간다.
   */
  public Map<String, Object> homepageGenerate(AuthenticatedPrincipal p, JsonNode a, String base) {
    return asUser(p, () -> {
      long revision = requireRevision(a);
      var academy = academyService.getMine(p)
          .orElseThrow(() -> new IllegalArgumentException("이 계정이 운영하는 학원을 찾을 수 없습니다."));
      var current = workingCopy.open(p);
      Map<String, String> currentDraft = current.pageSettings() == null || current.pageSettings().builderDraft() == null
          ? Map.of() : current.pageSettings().builderDraft();
      List<String> subjects = academy.subjects() == null ? List.of()
          : academy.subjects().stream().map(x -> x.nameKo()).filter(Objects::nonNull).toList();

      Map<String, String> draft = new LinkedHashMap<>();
      starterTexts(academy.name(), subjects).forEach((k, v) -> {
        if (currentDraft.getOrDefault(k, "").isBlank()) draft.put(k, v);
      });
      draft.putAll(texts(a));
      draft.putAll(design(a));
      draft.putIfAbsent("designPreset", subjects.contains("영어") ? "ENGLISH" : "EXAM");
      draft.putAll(cta(a));

      Map<String, Boolean> visibility = new LinkedHashMap<>();
      visibility.put("sec-cta", true);
      Sections sections = sections(a);
      visibility.putAll(sections.visibility());

      String intro = text(a, "intro");
      if (intro.isEmpty() && (current.intro() == null || current.intro().isBlank())) {
        intro = subjects.isEmpty() ? academy.name() + " 홈페이지입니다."
            : academy.name() + " — " + String.join("·", subjects) + " 수업을 하는 학원입니다.";
      }
      EditOutcome out = edits.applyDirect(p, revision, request(a, "우리 학원 홈페이지 처음부터 만들기"),
          new DirectEdit(intro.isEmpty() ? null : intro, draft, visibility, sections.order(), true),
          "학원 정보로 홈페이지 첫 작업본을 만들었어요. 공개 홈페이지는 그대로예요.", "CODI_GENERATE");
      return applied(p, base, out);
    });
  }

  /**
   * 문구 밖 수정: 디자인 프리셋·색·글꼴·등장 효과, 섹션 표시·순서, 상담 버튼(제목·문구·전화·카카오톡)과 문구를 한 번에 작업본에 바꾼다.
   * 값 검증은 작업본 저장 규칙(색 #RRGGBB, 등록된 글꼴·프리셋·섹션 ID)을 그대로 쓴다.
   */
  public Map<String, Object> homepageDesign(AuthenticatedPrincipal p, JsonNode a, String base) {
    return asUser(p, () -> {
      long revision = requireRevision(a);
      Map<String, String> draft = new LinkedHashMap<>(texts(a));
      draft.putAll(design(a));
      draft.putAll(cta(a));
      Sections sections = sections(a);
      Map<String, Boolean> visibility = new LinkedHashMap<>(sections.visibility());
      if (a.has("cta") && a.get("cta").hasNonNull("show")) visibility.put("sec-cta", a.get("cta").get("show").asBoolean());
      String intro = a.hasNonNull("intro") ? a.get("intro").asText() : null;
      if (draft.isEmpty() && visibility.isEmpty() && sections.order() == null && intro == null) {
        throw new IllegalArgumentException("바꿀 것을 주세요: preset·colors·headingFont·bodyFont·typography·motion·sections·cta·texts·intro.");
      }
      return applied(p, base, edits.applyDirect(p, revision, request(a, "홈페이지 디자인 고치기"),
          new DirectEdit(intro, draft, visibility, sections.order(), false), "홈페이지 작업본을 고쳤어요.", "CODI"));
    });
  }

  /** 되돌리기: 직전 수정(코디·편집기 공통 스택) 하나를 취소해 그 전 작업본으로 돌린다. 공개본은 그대로다. */
  public Map<String, Object> homepageUndo(AuthenticatedPrincipal p, JsonNode a, String base) {
    return asUser(p, () -> {
      EditOutcome out = edits.undo(p, requireRevision(a));
      if (out.failed()) throw new IllegalStateException(out.reply());
      return applied(p, base, out);
    });
  }

  /**
   * 사진 교체: 원장이 휴대폰·PC에서 사진을 고르는 링크를 준다(코디는 사진을 만들거나 찾아오지 않는다). 올린 사진은 작업본에만 들어간다.
   */
  public Map<String, Object> homepagePhoto(AuthenticatedPrincipal p, JsonNode a, String base) {
    return asUser(p, () -> {
      handle(p);
      Map<String, String> slots = AcademyAssistantEditService.photoSlots();
      String slot = text(a, "slot");
      if (!slots.containsKey(slot)) {
        throw new IllegalArgumentException("slot은 " + String.join("·", slots.keySet()) + " 중 하나입니다(" + slots + ").");
      }
      Map<String, Object> out = new LinkedHashMap<>();
      out.put("slot", slot);
      out.put("label", slots.get(slot));
      out.put("uploadUrl", base + "/tutor/academy/photo?slot=" + slot);
      out.put("previewUrl", base + "/tutor/academy/preview");
      out.put("message", "이 링크를 원장님께 드리세요. 열어서 사진을 고르면 홈페이지 작업본의 「" + slots.get(slot)
          + "」에 들어갑니다(공개 홈페이지는 게시 전까지 그대로). 코디 화면 미리보기는 자동으로 새로고침됩니다. 취소는 academy_homepage_undo.");
      return out;
    });
  }

  /**
   * 작업본을 공개 홈페이지에 게시한다(원장 지시 2026-12-01: 앱으로 지시해 홈페이지 업데이트). confirm_token 없이 부르면 게시하지 않고
   * 요약·미리보기·토큰만 준다. 다른 곳(관리자 등)에서 공개본이 바뀌었으면 덮어쓰지 않고 편집기로 안내한다(강제 게시 없음).
   */
  public Map<String, Object> homepagePublish(AuthenticatedPrincipal p, String grantId, JsonNode a, String base) {
    return asUser(p, () -> {
      long revision = require(num(a, "revision"), "revision");
      var current = workingCopy.open(p);
      if (current.revision() != revision) {
        throw new IllegalStateException("작업본이 그사이 바뀌었습니다(지금 revision " + current.revision()
            + "). academy_homepage_read로 다시 연 뒤 확인을 받으세요.");
      }
      if (!current.dirty()) throw new IllegalStateException("공개 홈페이지와 다른 작업본 변경이 없습니다. 게시할 것이 없어요.");
      String token = text(a, "confirm_token");
      String subject = grantId + "|" + p.userId() + "|HOMEPAGE_PUBLISH|" + revision;
      if (token.isEmpty()) {
        long expires = clock.instant().getEpochSecond() + CONFIRM_TTL_SECONDS;
        Map<String, Object> out = state(current, base);
        out.put("status", "needs_confirmation");
        out.put("changeCategories", homepagePresentationChanges(p, current));
        out.put("summary", "내 학원 홈페이지 작업본(revision " + revision + ")을 공개 홈페이지에 게시합니다. 게시 전 공개 내용은 버전 기록에 보관돼 편집기에서 복원할 수 있습니다.");
        out.put("confirm_token", expires + "." + digest(subject, expires));
        out.put("message", "아직 게시하지 않았습니다. previewUrl로 미리보기를 보여 주고 summary에 원장이 분명히 동의하면 같은 revision에"
            + " confirm_token만 더해 다시 부르세요. 원장 답 없이 다시 부르지 마세요.");
        return out;
      }
      verify(token, subject);
      try {
        var published = publisher.publish(p, revision, false);
        Map<String, Object> out = state(published.state(), base);
        out.put("firstPublish", published.firstPublish());
        out.put("status", "published");
        out.put("message", "공개 홈페이지에 게시했습니다. 되돌리려면 편집기(editorUrl)의 버전 기록에서 이전 공개본을 복원하세요.");
        return out;
      } catch (AcademyWorkingCopyService.WorkingCopyConflictException e) {
        throw new IllegalStateException(e.getMessage() + " 덮어쓸지 편집기(editorUrl)에서 직접 확인해 주세요.");
      }
    });
  }

  /* ---------------- 내부 ---------------- */

  private List<String> homepagePresentationChanges(AuthenticatedPrincipal p, AcademyWorkingCopyService.State current) {
    var labels = new java.util.LinkedHashSet<String>();
    var draft = current.pageSettings();
    var live = academies.findByTutor_UserId(p.userId()).map(Academy::getPageSettings).orElse(null);
    Map<String,String> before = live == null || live.builderDraft() == null ? Map.of() : live.builderDraft();
    Map<String,String> after = draft == null || draft.builderDraft() == null ? Map.of() : draft.builderDraft();
    var keys = new java.util.TreeSet<>(before.keySet());
    keys.addAll(after.keySet());
    for (String key : keys) {
      if (sameCopy(before.get(key), after.get(key)) || TEXT_FIELDS.containsKey(key)) continue;
      if (key.startsWith("color")) labels.add("색상");
      else if (key.startsWith("cta")) labels.add("상담 버튼");
      else if (key.endsWith("Font") || key.equals("typographyPreset")) labels.add("글꼴");
      else labels.add("디자인");
    }
    if (!Objects.equals(live == null ? null : live.sectionOrder(), draft == null ? null : draft.sectionOrder())
        || !Objects.equals(live == null ? null : live.sectionVisibility(), draft == null ? null : draft.sectionVisibility()))
      labels.add("섹션 구성");
    if (!workingCopy.stagedMedia(p).isEmpty()) labels.add("사진");
    return List.copyOf(labels);
  }

  private Map<String, Object> state(AcademyWorkingCopyService.State s, String base) {
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("revision", s.revision());
    out.put("intro", s.intro());
    Map<String, String> draft = s.pageSettings() == null || s.pageSettings().builderDraft() == null ? Map.of()
        : s.pageSettings().builderDraft();
    List<Map<String, Object>> texts = new ArrayList<>();
    TEXT_FIELDS.forEach((k, label) -> {
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("key", k);
      m.put("label", label);
      m.put("value", draft.getOrDefault(k, ""));
      texts.add(m);
    });
    out.put("texts", texts);
    Map<String, Object> design = new LinkedHashMap<>();
    design.put("preset", draft.getOrDefault("designPreset", ""));
    Map<String, String> colors = new LinkedHashMap<>();
    COLOR_FIELDS.forEach((name, key) -> colors.put(name, draft.getOrDefault(key, "")));
    design.put("colors", colors);
    design.put("headingFont", draft.getOrDefault("headingFont", ""));
    design.put("bodyFont", draft.getOrDefault("bodyFont", ""));
    design.put("typography", draft.getOrDefault("typographyPreset", ""));
    design.put("motion", draft.getOrDefault("motionStyle", ""));
    out.put("design", design);
    Map<String, Boolean> visibility = s.pageSettings() == null || s.pageSettings().sectionVisibility() == null
        ? Map.of() : s.pageSettings().sectionVisibility();
    List<String> order = s.pageSettings() == null || s.pageSettings().sectionOrder() == null
        || s.pageSettings().sectionOrder().isEmpty() ? null : s.pageSettings().sectionOrder();
    List<Map<String, Object>> sections = new ArrayList<>();
    var editable = AcademyAssistantEditService.editableSections();
    List<String> ids = new ArrayList<>(order == null ? editable.keySet() : order);
    editable.keySet().forEach(id -> { if (!ids.contains(id)) ids.add(id); });
    for (String id : ids) {
      if (!editable.containsKey(id)) continue;
      boolean optIn = AcademyAssistantEditService.optInSections().contains(id);
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("id", id);
      m.put("label", editable.get(id));
      m.put("shown", optIn ? Boolean.TRUE.equals(visibility.get(id)) : !Boolean.FALSE.equals(visibility.get(id)));
      sections.add(m);
    }
    out.put("sections", sections);
    Map<String, String> cta = new LinkedHashMap<>();
    CTA_FIELDS.forEach((name, key) -> cta.put(name, draft.getOrDefault(key, "")));
    out.put("cta", cta);
    out.put("dirty", s.dirty());
    out.put("previewUrl", base + "/tutor/academy/preview");
    out.put("editorUrl", base + "/tutor/academy");
    return out;
  }

  Object withHomepageCard(AuthenticatedPrincipal p, Map<String, Object> result) {
    if (!Boolean.TRUE.equals(result.get("dirty"))) return result;
    return academies.findByTutor_UserId(p.userId()).<Object>map(live -> {
      var settings = live.getPageSettings();
      Map<String, String> published = settings == null || settings.builderDraft() == null
          ? Map.of() : settings.builderDraft();
      List<Map<String, Object>> changes = new ArrayList<>();
      if (!sameCopy(live.getIntro(), result.get("intro"))) {
        changes.add(Map.of("label", "학원 소개", "value", Objects.toString(result.get("intro"), "")));
      }
      for (Object entry : (List<?>) result.get("texts")) {
        var field = (Map<?, ?>) entry;
        if (!sameCopy(published.get(field.get("key")), field.get("value"))) {
          changes.add(Map.of("label", field.get("label"), "value", field.get("value")));
        }
      }
      return new McpCodiApps.Result(result, Map.of("changes", changes));
    }).orElse(result);
  }

  private static boolean sameCopy(Object first, Object second) {
    return Objects.toString(first, "").equals(Objects.toString(second, ""));
  }

  /** 수정 결과 + 최신 작업본(미리보기 링크 포함). */
  private Map<String, Object> applied(AuthenticatedPrincipal p, String base, EditOutcome outcome) {
    Map<String, Object> out = state(workingCopy.open(p), base);
    out.put("changes", outcome.changeSummaries());
    out.put("undoDepth", outcome.undoDepth());
    out.put("message", outcome.reply() + " 작업본에만 저장했고 공개 홈페이지는 그대로입니다. 코디 화면 미리보기는 자동으로 새로고침되고,"
        + " Claude 앱에서는 previewUrl로 확인합니다. 취소는 academy_homepage_undo, 공개는 원장이 지시하면 academy_homepage_publish(확인 후).");
    return out;
  }

  private static long requireRevision(JsonNode a) {
    Long revision = num(a, "revision");
    if (revision == null) throw new IllegalArgumentException("revision이 필요합니다. 먼저 academy_homepage_read로 작업본을 여세요.");
    return revision;
  }

  private static String request(JsonNode a, String fallback) {
    String r = text(a, "request");
    return r.isEmpty() ? fallback : (r.length() > 500 ? r.substring(0, 500) : r);
  }

  /** texts={key: 문구} — 말로 바꿀 수 있는 문구 키만. */
  private static Map<String, String> texts(JsonNode a) {
    Map<String, String> patch = new LinkedHashMap<>();
    if (a != null && a.has("texts") && a.get("texts").isObject()) {
      for (var e : a.get("texts").properties()) {
        if (!TEXT_FIELDS.containsKey(e.getKey())) {
          throw new IllegalArgumentException("texts에 넣을 수 없는 항목입니다: " + e.getKey()
              + " (색·글꼴·섹션·상담 버튼은 academy_homepage_design의 colors·headingFont·sections·cta로)");
        }
        patch.put(e.getKey(), e.getValue().isNull() ? "" : e.getValue().asText());
      }
    }
    return patch;
  }

  /** preset·colors·headingFont·bodyFont·typography·motion → builderDraft 키. 빈 문자열이면 기본값으로(지움). */
  private static Map<String, String> design(JsonNode a) {
    Map<String, String> d = new LinkedHashMap<>();
    if (a == null) return d;
    if (a.hasNonNull("preset")) d.put("designPreset", a.get("preset").asText().strip().toUpperCase(java.util.Locale.ROOT));
    if (a.has("colors") && a.get("colors").isObject()) {
      for (var e : a.get("colors").properties()) {
        String key = COLOR_FIELDS.get(e.getKey());
        if (key == null) throw new IllegalArgumentException("colors에 없는 항목입니다: " + e.getKey() + " (" + COLOR_FIELDS.keySet() + ")");
        d.put(key, e.getValue().isNull() ? "" : e.getValue().asText().strip());
      }
    }
    if (a.hasNonNull("headingFont")) d.put("headingFont", a.get("headingFont").asText().strip().toUpperCase(java.util.Locale.ROOT));
    if (a.hasNonNull("bodyFont")) d.put("bodyFont", a.get("bodyFont").asText().strip().toUpperCase(java.util.Locale.ROOT));
    if (a.hasNonNull("typography")) d.put("typographyPreset", a.get("typography").asText().strip().toUpperCase(java.util.Locale.ROOT));
    if (a.hasNonNull("motion")) d.put("motionStyle", a.get("motion").asText().strip().toLowerCase(java.util.Locale.ROOT));
    return d;
  }

  /** cta={title, subtitle, phone, kakaoUrl, phoneLabel, kakaoLabel} → 상담 버튼 키. show는 섹션 표시로 따로 처리. */
  private static Map<String, String> cta(JsonNode a) {
    Map<String, String> d = new LinkedHashMap<>();
    if (a == null || !a.has("cta") || !a.get("cta").isObject()) return d;
    for (var e : a.get("cta").properties()) {
      if ("show".equals(e.getKey())) continue;
      String key = CTA_FIELDS.get(e.getKey());
      if (key == null) throw new IllegalArgumentException("cta에 없는 항목입니다: " + e.getKey() + " (" + CTA_FIELDS.keySet() + ", show)");
      d.put(key, e.getValue().isNull() ? "" : e.getValue().asText().strip());
    }
    return d;
  }

  record Sections(Map<String, Boolean> visibility, List<String> order) {}

  /** sections={show:[id], hide:[id], order:[id]} — id 또는 이름(예: 「상담 신청」). order는 히어로 다음부터 원하는 순서. */
  static Sections sections(JsonNode a) {
    Map<String, Boolean> vis = new LinkedHashMap<>();
    List<String> order = null;
    if (a == null || !a.has("sections") || !a.get("sections").isObject()) return new Sections(vis, null);
    JsonNode s = a.get("sections");
    if (s.has("show")) s.get("show").forEach(n -> vis.put(sectionId(n.asText()), true));
    if (s.has("hide")) s.get("hide").forEach(n -> vis.put(sectionId(n.asText()), false));
    if (s.has("order") && s.get("order").isArray()) {
      order = new ArrayList<>();
      order.add("sec-hero");
      for (JsonNode n : s.get("order")) {
        if ("sec-hero".equals(n.asText().strip())) continue;
        String id = sectionId(n.asText());
        if (!order.contains(id)) order.add(id);
      }
    }
    return new Sections(vis, order);
  }

  private static String sectionId(String raw) {
    String v = raw == null ? "" : raw.strip();
    var editable = AcademyAssistantEditService.editableSections();
    if (editable.containsKey(v)) return v;
    for (var e : editable.entrySet()) {
      if (e.getValue().equals(v) || e.getValue().startsWith(v + "(") || ("sec-" + v).equals(e.getKey())) return e.getKey();
    }
    throw new IllegalArgumentException("바꿀 수 없는 섹션입니다: " + raw + " (" + editable + ", 첫 화면은 항상 맨 위)");
  }

  /** 처음 만들 때 비어 있는 문구만 채우는 기본값. 학원 이름·과목만 쓰고 경력·실적·숫자는 만들지 않는다. */
  static Map<String, String> starterTexts(String name, List<String> subjects) {
    String subject = subjects.isEmpty() ? "" : String.join("·", subjects) + " ";
    Map<String, String> m = new LinkedHashMap<>();
    m.put("headerTitle", name);
    m.put("heroAccent", subject + "한 명 한 명 맞춤 수업");
    m.put("introHeading", name + " 소개");
    m.put("philosophyTitle", "학생 한 명 한 명을 끝까지 챙깁니다");
    m.put("curriculumTitle", subject + "커리큘럼");
    m.put("ctaTitle", "상담 신청");
    m.put("ctaSubtitle", "궁금한 점을 남겨 주시면 원장이 직접 연락드립니다.");
    return m;
  }

  private String handle(AuthenticatedPrincipal p) {
    Academy academy = academies.findByTutor_UserId(p.userId())
        .orElseThrow(() -> new IllegalArgumentException("이 계정이 운영하는 학원을 찾을 수 없습니다."));
    return academy.getHandle();
  }

  /** 기존 학원·LMS 서비스의 소유자 검사(SecurityContext)가 MCP 연결 사용자를 보게 한다. 호출이 끝나면 원래대로. */
  static <T> T asUser(AuthenticatedPrincipal p, Supplier<T> body) {
    SecurityContext previous = SecurityContextHolder.getContext();
    SecurityContext ctx = SecurityContextHolder.createEmptyContext();
    ctx.setAuthentication(new UsernamePasswordAuthenticationToken(p, null,
        List.of(new SimpleGrantedAuthority("ROLE_" + p.role()))));
    SecurityContextHolder.setContext(ctx);
    try {
      return body.get();
    } finally {
      SecurityContextHolder.setContext(previous);
    }
  }

  String digest(String subject, long expires) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret, "HmacSHA256"));
      return HexFormat.of().formatHex(mac.doFinal((subject + "|" + expires).getBytes(StandardCharsets.UTF_8)));
    } catch (java.security.GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  private void verify(String token, String subject) {
    String[] parts = token.split("\\.", 2);
    long expires;
    try {
      expires = Long.parseLong(parts[0]);
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("confirm_token 형식이 맞지 않습니다. 토큰 없이 다시 불러 사용자 확인을 받으세요.");
    }
    if (parts.length != 2) throw new IllegalArgumentException("confirm_token 형식이 맞지 않습니다.");
    if (expires < clock.instant().getEpochSecond()) {
      throw new IllegalArgumentException("확인 시간(30분)이 지났습니다. 토큰 없이 다시 불러 사용자 확인을 받으세요.");
    }
    if (!MessageDigest.isEqual(parts[1].getBytes(StandardCharsets.UTF_8),
        digest(subject, expires).getBytes(StandardCharsets.UTF_8))) {
      throw new IllegalArgumentException("확인한 내용과 실행하려는 내용이 다릅니다. 토큰 없이 다시 불러 사용자 확인을 받으세요.");
    }
  }

  private static byte[] randomSecret() {
    byte[] b = new byte[32];
    new SecureRandom().nextBytes(b);
    return b;
  }

  private static Long num(JsonNode a, String f) {
    return a != null && a.hasNonNull(f) && a.get(f).canConvertToLong() ? a.get(f).asLong() : null;
  }

  private static long require(Long v, String f) {
    if (v == null) throw new IllegalArgumentException(f + "가 필요합니다.");
    return v;
  }

  private static String text(JsonNode a, String f) {
    return a != null && a.hasNonNull(f) ? a.get(f).asText().strip() : "";
  }

  private static Map<String, String> orderedMap(String... kv) {
    Map<String, String> m = new LinkedHashMap<>();
    for (int i = 0; i < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
    return java.util.Collections.unmodifiableMap(m);
  }

  private static Map<String, String> textFields() {
    Map<String, String> m = new LinkedHashMap<>();
    m.put("headerTitle", "상단 학원 이름");
    m.put("heroAccent", "첫 화면 강조 문구");
    m.put("introHeading", "소개 제목");
    m.put("introMotto", "소개 표어");
    m.put("introBodySecondary", "소개 본문(추가)");
    m.put("introFeatures", "소개 특징");
    m.put("philosophyTitle", "교육 철학 제목");
    m.put("philosophyItem1", "교육 철학 1");
    m.put("philosophyItem2", "교육 철학 2");
    m.put("philosophyItem3", "교육 철학 3");
    m.put("philosophyItem4", "교육 철학 4");
    m.put("curriculumTitle", "커리큘럼 제목");
    m.put("curriculumSubtitle", "커리큘럼 부제");
    m.put("principalDesc", "원장 소개");
    m.put("principalQuote", "원장 한마디");
    m.put("principalCareer", "원장 경력");
    m.put("featuredTitle", "추천 수업 제목");
    m.put("featuredDescription", "추천 수업 설명");
    m.put("featuredItem1", "추천 항목 1");
    m.put("featuredItem2", "추천 항목 2");
    m.put("featuredItem3", "추천 항목 3");
    m.put("featuredItem4", "추천 항목 4");
    m.put("ctaTitle", "상담 안내 제목");
    m.put("ctaSubtitle", "상담 안내 문구");
    return java.util.Collections.unmodifiableMap(m);
  }
}
