package f2r.tutor_solution.private_tutor_solution_back.domain.academy.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import f2r.tutor_solution.private_tutor_solution_back.config.security.AuthenticatedUserResolver;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.dto.AcademyPageSettingsUpdateRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.dto.AcademyResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.AcademyPageSettings;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.AcademyPageVersion;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.AcademyWorkingCopy;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyWorkingCopyRepository;
import f2r.tutor_solution.private_tutor_solution_back.config.AuditorContextHolder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * BuildIt 통합 화면의 작업본 서비스.
 *
 * <p>규칙(이 서비스가 지키는 불변식):
 * <ul>
 *   <li>작업본 저장·되돌리기·버리기는 공개 홈페이지(academies)를 건드리지 않는다.</li>
 *   <li>공개본은 {@link #publish}에서만 바뀐다. 그 직전에 기존 버전 기록에 현재 공개 내용을 남긴다.</li>
 *   <li>{@code homepage.renderMode}(시각 편집기 게시 상태)는 작업본이 바꾸지 못한다 — 항상 공개본 값을 따른다.</li>
 *   <li>작업본 저장은 revision(낙관적 잠금)으로, 게시는 공개 내용 지문으로 충돌을 막는다.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class AcademyWorkingCopyService {

  static final String RENDER_MODE_KEY = "homepage.renderMode";

  private final AcademyWorkingCopyRepository repository;
  private final AcademyRepository academyRepository;
  private final AcademyService academyService;
  private final AcademyPageVersionService versionService;
  private final AuthenticatedUserResolver authResolver;
  private final ObjectMapper objectMapper;

  /** 충돌 예외. code: REVISION_CONFLICT(작업본이 그 사이 바뀜) 또는 LIVE_CHANGED(공개 내용이 그 사이 바뀜). */
  public static class WorkingCopyConflictException extends RuntimeException {
    private final String code;
    private final Map<String, Object> details;

    public WorkingCopyConflictException(String code, String message) {
      this(code, message, null);
    }

    /** details: 충돌 화면이 사용자에게 보여 줄 부가 정보(예: 덮어쓰게 될 공개 변경). */
    public WorkingCopyConflictException(String code, String message, Map<String, Object> details) {
      super(message);
      this.code = code;
      this.details = details;
    }

    public Map<String, Object> getDetails() {
      return details;
    }

    public String getCode() {
      return code;
    }
  }

  /**
   * 작업본 상태.
   *
   * @param dirty 작업본이 공개본과 다른가(게시할 변경이 있는가)
   * @param liveChanged 작업본을 만든 뒤 공개 내용이 따로 바뀌었는가(게시 시 충돌 가능)
   */
  public record State(
      long revision, String intro, AcademyPageSettings pageSettings, boolean dirty, boolean liveChanged) {}

  /** 작업본을 연다. 없으면 현재 공개 내용으로 복제해 만든다(공개본은 변경하지 않는다). */
  @Transactional
  public State open(JwtTokenProvider.AuthenticatedPrincipal principal) {
    Academy academy = ownedAcademy(principal);
    return state(academy, loadOrCreate(academy, principal.loginId()));
  }

  /**
   * 작업본을 수정한다. 소개(intro)와 page settings 부분 변경을 함께 받을 수 있고, 검증은 공개 저장과 같다.
   *
   * @param expectedRevision 클라이언트가 마지막으로 본 revision
   */
  @Transactional
  public State save(
      JwtTokenProvider.AuthenticatedPrincipal principal,
      long expectedRevision,
      String intro,
      AcademyPageSettingsUpdateRequest patch) {
    Academy academy = ownedAcademy(principal);
    AcademyWorkingCopy wc = loadOrCreate(academy, principal.loginId());
    requireRevision(wc, expectedRevision);

    AcademyPageSettings current = parseSettings(wc.getPageSettingsJson());
    AcademyPageSettings next = patch == null
        ? current
        : academyService.mergePageSettingsForWrite(current, patch);
    String nextIntro = intro == null ? wc.getIntro() : academyService.normalizeIntroForWrite(intro);
    next = withLiveRenderMode(next, academy.getPageSettings());

    wc.replaceContent(nextIntro, toJson(next), principal.loginId());
    flush(wc);
    return state(academy, wc);
  }

  /** 작업본을 현재 공개 내용으로 되돌린다(공개본은 변경하지 않는다). */
  @Transactional
  public State discard(JwtTokenProvider.AuthenticatedPrincipal principal, long expectedRevision) {
    Academy academy = ownedAcademy(principal);
    AcademyWorkingCopy wc = loadOrCreate(academy, principal.loginId());
    requireRevision(wc, expectedRevision);
    wc.replaceContent(academy.getIntro(), toJson(academy.getPageSettings()), principal.loginId());
    wc.rebase(fingerprint(academy.getIntro(), academy.getPageSettings()), principal.loginId());
    wc.replaceStagedMedia(null, principal.loginId()); // 예약한 이미지 교체·삭제도 함께 버린다(파일은 지연 정리)
    flush(wc);
    return state(academy, wc);
  }

  /**
   * 기존 버전 기록의 내용을 작업본에 **그대로** 불러온다(공개본은 변경하지 않는다).
   *
   * <p>선택한 버전과 복원 결과가 일치하도록, builderDraft는 버전에 있는 키만 남기고(이후 수정으로 새로 생긴 키는 제거),
   * 버전의 페이지 설정(섹션 표시·순서, 외부 링크, 사업자 정보 등)에 해당 항목이 기록돼 있으면 그 값으로 되돌린다.
   * 버전이 기록하지 않은 항목(예: 페이지 설정이 비어 있는 옛 AI 생성 버전)은 현재 작업본 값을 유지한다.
   * 시각 편집기 게시 상태(renderMode)는 항상 공개본을 따르고, 예약한 사진은 버전에 없으므로 건드리지 않는다.
   * 값은 작업본 저장과 같은 정제·검증을 거친다.
   */
  @Transactional
  public State restoreFromVersion(
      JwtTokenProvider.AuthenticatedPrincipal principal, long expectedRevision, Long versionId) {
    Academy academy = ownedAcademy(principal);
    AcademyWorkingCopy wc = loadOrCreate(academy, principal.loginId());
    requireRevision(wc, expectedRevision);
    AcademyPageVersion version = versionService.getForRestore(principal, versionId);

    Map<String, String> exactDraft = parseDraftMap(version.getBuilderDraftJson());
    exactDraft.remove(RENDER_MODE_KEY);
    AcademyPageSettings current = parseSettings(wc.getPageSettingsJson());
    AcademyPageSettings recorded = parseSettings(version.getPageSettingsJson());
    JsonNode recordedKeys = readTreeOrNull(version.getPageSettingsJson());

    // 버전이 기록한 항목은 버전 값(비어 있었으면 비움)으로, 기록하지 않은 항목은 현재 값으로 시작한다.
    AcademyPageSettings base = new AcademyPageSettings(
        pick(recordedKeys, "blogUrl", recorded == null ? null : recorded.blogUrl(), current == null ? null : current.blogUrl()),
        pick(recordedKeys, "storeUrl", recorded == null ? null : recorded.storeUrl(), current == null ? null : current.storeUrl()),
        pick(recordedKeys, "naverMapUrl", recorded == null ? null : recorded.naverMapUrl(), current == null ? null : current.naverMapUrl()),
        pick(recordedKeys, "heroYoutubeUrl", recorded == null ? null : recorded.heroYoutubeUrl(), current == null ? null : current.heroYoutubeUrl()),
        pick(recordedKeys, "sectionVisibility", recorded == null ? null : recorded.sectionVisibility(), current == null ? null : current.sectionVisibility()),
        pick(recordedKeys, "sectionOrder", recorded == null ? null : recorded.sectionOrder(), current == null ? null : current.sectionOrder()),
        null, // builderDraft는 아래에서 버전 값 그대로 채운다(현재 작업본의 키를 이어받지 않는다)
        pick(recordedKeys, "businessInfo", recorded == null ? null : recorded.businessInfo(), current == null ? null : current.businessInfo()));
    AcademyPageSettings next = exactDraft.isEmpty()
        ? academyService.mergePageSettingsForWrite(base, new AcademyPageSettingsUpdateRequest(null, null, null, null, null, null, null, null))
        : academyService.mergePageSettingsForWrite(base, builderDraftPatch(exactDraft));
    String nextIntro = version.getIntro() != null
        ? academyService.normalizeIntroForWrite(version.getIntro())
        : wc.getIntro();
    next = withLiveRenderMode(next, academy.getPageSettings());

    wc.replaceContent(nextIntro, toJson(next), principal.loginId());
    flush(wc);
    return state(academy, wc);
  }

  /** 버전이 해당 키를 기록했으면 버전 값(null 포함), 아니면 현재 값. */
  private static <T> T pick(JsonNode recordedKeys, String key, T recordedValue, T currentValue) {
    return recordedKeys != null && recordedKeys.has(key) ? recordedValue : currentValue;
  }

  private JsonNode readTreeOrNull(String json) {
    if (json == null || json.isBlank() || "null".equals(json)) {
      return null;
    }
    try {
      JsonNode tree = objectMapper.readTree(json);
      return tree != null && tree.isObject() ? tree : null;
    } catch (JsonProcessingException e) {
      return null;
    }
  }

  /**
   * 현재 공개 내용을 버전 기록에 남긴다(공개본·작업본은 바꾸지 않는다). 'AI로 이어서 만들기' 전환 전 보존용이며,
   * 남긴 버전은 {@link #restoreFromVersion}으로 작업본에 불러와 게시하면 공개본을 되돌릴 수 있다.
   *
   * @return 버전 ID
   */
  @Transactional
  public Long snapshotLive(JwtTokenProvider.AuthenticatedPrincipal principal, String note) {
    Academy academy = ownedAcademy(principal);
    AcademyPageSettings live = academy.getPageSettings();
    return versionService.snapshot(
        principal,
        live != null && live.builderDraft() != null ? live.builderDraft() : Map.of(),
        pageSettingsMap(live),
        academy.getIntro(),
        note);
  }

  /**
   * 작업본을 공개본에 반영한다 — 공개 홈페이지가 바뀌는 유일한 경로.
   *
   * <p>학원 행을 잠가 같은 학원의 동시 게시를 직렬화하고, 공개 내용이 작업본 기준 이후 따로 바뀌었으면
   * {@code force}가 아닌 한 거부한다. 반영 전 공개 내용은 기존 버전 기록에 남아 복원할 수 있다.
   */
  @Transactional
  public State publish(
      JwtTokenProvider.AuthenticatedPrincipal principal, long expectedRevision, boolean force) {
    Academy academy = academyService.lockMyAcademyForUpdate(principal);
    AcademyWorkingCopy wc = repository.findByAcademyId(academy.getAcademyId())
        .orElseThrow(() -> new IllegalArgumentException("작업본이 없습니다."));
    requireRevision(wc, expectedRevision);

    if (!force && !wc.getBaseFingerprint().equals(fingerprint(academy.getIntro(), academy.getPageSettings()))) {
      // 강제 게시하면 덮어쓰게 될 공개 내용(공개 → 작업본 차이)을 함께 알려 준다. 관리자 등 다른 곳의 수정이 조용히 사라지지 않게.
      Map<String, Object> overwrites = AcademyAdminAuditService.describeChange(
          academy.getIntro(), wc.getIntro() == null ? academy.getIntro() : wc.getIntro(),
          academy.getPageSettings(), withLiveRenderMode(parseSettings(wc.getPageSettingsJson()), academy.getPageSettings()));
      throw new WorkingCopyConflictException(
          "LIVE_CHANGED",
          "작업본을 만든 뒤 공개 홈페이지가 다른 곳(예: 관리자)에서 수정되었습니다. 그대로 공개하면 아래 공개 내용이 작업본으로 바뀝니다. 바뀌기 전 공개 내용은 버전 기록에 보관돼요.",
          overwrites);
    }

    AcademyPageSettings live = academy.getPageSettings();
    AcademyPageSettings toPublish = withLiveRenderMode(parseSettings(wc.getPageSettingsJson()), live);
    String introToPublish = wc.getIntro() == null ? academy.getIntro() : wc.getIntro();

    // 게시 전 공개 내용을 버전 기록에 남긴다(되돌리기 기준점).
    versionService.snapshot(
        principal,
        live != null && live.builderDraft() != null ? live.builderDraft() : Map.of(),
        pageSettingsMap(live),
        academy.getIntro(),
        "게시 전 자동 저장");

    try {
      AuditorContextHolder.set(principal.loginId());
      academy.updatePageSettings(toPublish);
      academy.updateIntro(introToPublish);
      // 예약해 둔 이미지 교체·삭제는 여기서만 공개 슬롯에 반영된다(같은 트랜잭션). 이전 파일은 캐시된 URL을 위해 지연 정리한다.
      stagedOf(wc).forEach((slot, key) -> academy.updateImageSlot(
          f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.HeroMediaSlot.from(slot),
          key.isEmpty() ? null : key));
    } finally {
      AuditorContextHolder.clear();
    }
    wc.replaceStagedMedia(null, principal.loginId());
    wc.rebase(fingerprint(academy.getIntro(), academy.getPageSettings()), principal.loginId());
    flush(wc);
    return state(academy, wc);
  }

  /** 작업본 기준 비공개 미리보기 응답. 작업본이 없으면 현재 공개 내용 그대로다. DB는 바꾸지 않는다. */
  @Transactional(readOnly = true)
  public AcademyResponse preview(JwtTokenProvider.AuthenticatedPrincipal principal) {
    Academy academy = ownedAcademy(principal);
    return repository.findByAcademyId(academy.getAcademyId())
        .map(wc -> academyService.toPreviewResponse(
            academy, wc.getIntro(),
            withLiveRenderMode(parseSettings(wc.getPageSettingsJson()), academy.getPageSettings()),
            stagedOf(wc)))
        .orElseGet(() -> academyService.toPreviewResponse(academy, null, null));
  }

  /**
   * 미리보기 새로고침 판단용 작업본 revision. 작업본을 만들지 않고(읽기 전용) 없으면 null이다.
   * 코디 화면이 몇 초마다 부르므로 지문 계산 없이 revision만 읽는다.
   */
  @Transactional(readOnly = true)
  public Long peekRevision(JwtTokenProvider.AuthenticatedPrincipal principal) {
    Academy academy = ownedAcademy(principal);
    return repository.findByAcademyId(academy.getAcademyId()).map(AcademyWorkingCopy::getRevision).orElse(null);
  }

  // ───────────────────────── 내부 ─────────────────────────

  private Academy ownedAcademy(JwtTokenProvider.AuthenticatedPrincipal principal) {
    authResolver.requireAcademyBuilderRole(principal);
    Academy academy = academyRepository.findByTutor_UserId(principal.userId())
        .orElseThrow(() -> new IllegalArgumentException("Academy를 찾을 수 없습니다."));
    authResolver.verifyOwnsAcademyForBuilder(academy);
    return academy;
  }

  private AcademyWorkingCopy loadOrCreate(Academy academy, String actor) {
    return repository.findByAcademyId(academy.getAcademyId()).orElseGet(() -> {
      AcademyWorkingCopy created = new AcademyWorkingCopy(
          academy.getAcademyId(),
          academy.getIntro(),
          toJson(academy.getPageSettings()),
          fingerprint(academy.getIntro(), academy.getPageSettings()),
          actor);
      try {
        return repository.saveAndFlush(created);
      } catch (DataIntegrityViolationException race) {
        // 동시에 다른 요청이 먼저 만들었다 → 그 행을 쓴다.
        return repository.findByAcademyId(academy.getAcademyId()).orElseThrow(() -> race);
      }
    });
  }

  private void requireRevision(AcademyWorkingCopy wc, long expected) {
    if (wc.getRevision() == null || wc.getRevision() != expected) {
      throw new WorkingCopyConflictException(
          "REVISION_CONFLICT", "다른 곳에서 먼저 수정되었습니다. 최신 내용을 불러온 뒤 다시 시도하세요.");
    }
  }

  private void flush(AcademyWorkingCopy wc) {
    try {
      repository.saveAndFlush(wc);
    } catch (ObjectOptimisticLockingFailureException e) {
      throw new WorkingCopyConflictException(
          "REVISION_CONFLICT", "다른 곳에서 먼저 수정되었습니다. 최신 내용을 불러온 뒤 다시 시도하세요.");
    }
  }

  private State state(Academy academy, AcademyWorkingCopy wc) {
    AcademyPageSettings settings =
        withLiveRenderMode(parseSettings(wc.getPageSettingsJson()), academy.getPageSettings());
    String liveFp = fingerprint(academy.getIntro(), academy.getPageSettings());
    String wcFp = fingerprint(wc.getIntro(), settings);
    return new State(
        wc.getRevision(), wc.getIntro(), settings,
        !wcFp.equals(liveFp) || !stagedOf(wc).isEmpty(), !wc.getBaseFingerprint().equals(liveFp));
  }

  // ───────────────────────── 이미지 예약(S3) ─────────────────────────

  /** 현재 이미지 예약(slot→storage key, 빈 문자열=비우기). 없으면 빈 맵. storage key는 밖으로 내보내지 않는다. */
  @Transactional(readOnly = true)
  public Map<String, String> stagedMedia(JwtTokenProvider.AuthenticatedPrincipal principal) {
    Academy academy = ownedAcademy(principal);
    return repository.findByAcademyId(academy.getAcademyId()).map(this::stagedOf).orElseGet(HashMap::new);
  }

  /**
   * 한 슬롯의 이미지 예약을 바꾼다. {@code key}가 null이면 예약을 없애(공개본 그대로로), 빈 문자열이면 '비우기',
   * 그 밖이면 '이 이미지로 교체'다. 공개 슬롯은 건드리지 않는다. revision이 오른다.
   */
  @Transactional
  public State stageMedia(
      JwtTokenProvider.AuthenticatedPrincipal principal, long expectedRevision, String slot, String key) {
    Academy academy = ownedAcademy(principal);
    AcademyWorkingCopy wc = loadOrCreate(academy, principal.loginId());
    requireRevision(wc, expectedRevision);
    Map<String, String> staged = stagedOf(wc);
    if (key == null) staged.remove(slot);
    else staged.put(slot, key);
    wc.replaceStagedMedia(staged.isEmpty() ? null : toJson(staged), principal.loginId());
    flush(wc);
    return state(academy, wc);
  }

  private Map<String, String> stagedOf(AcademyWorkingCopy wc) {
    Map<String, String> staged = new java.util.TreeMap<>();
    String json = wc.getStagedMediaJson();
    if (json == null || json.isBlank()) return staged;
    try {
      Map<String, String> parsed = objectMapper.readValue(json, new TypeReference<Map<String, String>>() {});
      if (parsed != null) parsed.forEach((k, v) -> staged.put(k, v == null ? "" : v));
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("이미지 예약을 읽을 수 없습니다.", e);
    }
    return staged;
  }

  /** 작업본은 시각 편집기 게시 상태(renderMode)를 바꿀 수 없다 — 항상 공개본 값을 따른다. */
  static AcademyPageSettings withLiveRenderMode(AcademyPageSettings work, AcademyPageSettings live) {
    if (work == null) {
      return null;
    }
    Map<String, String> draft = new HashMap<>();
    if (work.builderDraft() != null) {
      draft.putAll(work.builderDraft());
    }
    draft.remove(RENDER_MODE_KEY);
    if (live != null && live.builderDraft() != null && live.builderDraft().get(RENDER_MODE_KEY) != null) {
      draft.put(RENDER_MODE_KEY, live.builderDraft().get(RENDER_MODE_KEY));
    }
    return new AcademyPageSettings(
        work.blogUrl(), work.storeUrl(), work.naverMapUrl(), work.heroYoutubeUrl(),
        work.sectionVisibility(), work.sectionOrder(), draft.isEmpty() ? null : draft,
        work.businessInfo());
  }

  static AcademyPageSettingsUpdateRequest builderDraftPatch(Map<String, String> draft) {
    return new AcademyPageSettingsUpdateRequest(null, null, null, null, null, null, null, draft);
  }

  Map<String, Object> pageSettingsMap(AcademyPageSettings settings) {
    if (settings == null) {
      return Map.of();
    }
    return objectMapper.convertValue(settings, new TypeReference<Map<String, Object>>() {});
  }

  Map<String, String> parseDraftMap(String json) {
    if (json == null || json.isBlank()) {
      return new HashMap<>();
    }
    try {
      Map<String, String> parsed = objectMapper.readValue(json, new TypeReference<Map<String, String>>() {});
      return parsed == null ? new HashMap<>() : new HashMap<>(parsed);
    } catch (JsonProcessingException e) {
      throw new IllegalArgumentException("버전 내용을 읽을 수 없습니다.", e);
    }
  }

  AcademyPageSettings parseSettings(String json) {
    if (json == null || json.isBlank() || "null".equals(json)) {
      return null;
    }
    try {
      return objectMapper.readValue(json, AcademyPageSettings.class);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("작업본 설정을 읽을 수 없습니다.", e);
    }
  }

  /** 키 순서를 고정한 JSON — 저장값과 지문이 로드 순서에 흔들리지 않게 한다. */
  String toJson(Object value) {
    try {
      return canonicalMapper().writeValueAsString(value);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("JSON 직렬화 실패", e);
    }
  }

  private ObjectMapper canonicalMapper() {
    return objectMapper.copy().configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);
  }

  /** 소개 + page settings 내용의 SHA-256 지문. */
  String fingerprint(String intro, AcademyPageSettings settings) {
    String material = (intro == null ? "" : intro) + "\n" + toJson(settings);
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(material.getBytes(StandardCharsets.UTF_8));
      StringBuilder hex = new StringBuilder(64);
      for (byte b : digest) {
        hex.append(String.format("%02x", b));
      }
      return hex.toString();
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256을 사용할 수 없습니다.", e);
    }
  }
}
