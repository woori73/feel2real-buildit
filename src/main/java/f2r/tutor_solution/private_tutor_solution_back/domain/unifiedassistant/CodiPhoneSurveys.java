package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneProfile;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInviteCipher;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 「휴대폰 알아보기」(원장 2026-12-18 「설치하면 사용자 동의 하에 휴대폰 내장 기능과 삼성 AI 기능을 익혀 기억하고 세븐에게 보내기」).
 * 휴대폰이 보낸 기종·OS·설치 앱 이름을 사용자별 한 벌로 암호화해 두고(바꾸기·읽기·지우기), 짧은 요약을 대화와 휴대폰 작업 두뇌에 준다.
 * 삼성 휴대폰이고 「코디 손」이 연결돼 있으면 설정 → Galaxy AI 목록만 읽는 작업을 한 번 시켜 기능 이름·켜짐/꺼짐을 더한다(설정은 바꾸지 않는다).
 */
@Service
public class CodiPhoneSurveys implements PhoneProfile {
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(CodiPhoneSurveys.class);
  static final String SURVEY_CONTEXT = "codi-phone-survey/v1";
  static final String GALAXY_CONTEXT = "codi-phone-survey-galaxy/v1";
  static final String GALAXY_ORIGIN = "phone-survey";
  /** 코디 손에게 시키는 읽기 전용 작업. 하위 메뉴·스위치·설정 변경 금지. */
  static final String GALAXY_GOAL = "설정 앱을 열고 「Galaxy AI」 화면으로 가세요(One UI 6.1이면 「유용한 기능」 또는 「고급 기능」 → 「고급 인텔리전스」)."
      + " 그 목록 화면만 위아래로 넘기며 보이는 기능 이름과 켜짐·꺼짐을 읽으세요. 하위 메뉴에 들어가지 말고, 스위치를 누르지 말고, 설정을 바꾸지 마세요."
      + " 다 읽으면 phone_done 결과에 한 줄에 하나씩 「기능 이름: 켜짐」 또는 「기능 이름: 꺼짐」(모르면 「기능 이름: -」)으로 적으세요."
      + " 그 화면이 없으면 「Galaxy AI 화면 없음」이라고 적고 끝내세요.";

  /** Galaxy AI 읽기를 시켰는가: STARTED(시작함) · NOT_SAMSUNG · NOT_ASKED(앱이 요청 안 함) · NOT_CONNECTED(코디 손 없음) · BUSY · FAILED. */
  enum GalaxyScan { STARTED, NOT_SAMSUNG, NOT_ASKED, NOT_CONNECTED, BUSY, FAILED }

  /** 화면에 보이는 내 휴대폰 정보. summary는 두뇌에 가는 글 그대로(사용자가 무엇이 전달되는지 본다). */
  record View(boolean exists, Instant collectedAt, String appVersion, String device, int appCount, List<String> assistants,
      List<CodiPhoneSurveySummary.Feature> galaxyAi, Instant galaxyAiAt, String summary, GalaxyScan galaxyScan) {
    static View empty() {
      return new View(false, null, null, null, 0, List.of(), List.of(), null, "", null);
    }

    View withScan(GalaxyScan scan) {
      return new View(exists, collectedAt, appVersion, device, appCount, assistants, galaxyAi, galaxyAiAt, summary, scan);
    }
  }

  private final CodiPhoneSurveyRepository surveys;
  private final StudentInviteCipher cipher;
  private final ObjectMapper json;
  private final InstantSource clock;
  /** 코디 손. 휴대폰 작업 고리도 이 요약(PhoneProfile)을 쓰므로 서로 물지 않게 필요할 때 꺼낸다. */
  private java.util.function.Supplier<PhoneTaskRunner> hands = () -> null;

  CodiPhoneSurveys(CodiPhoneSurveyRepository surveys, StudentInviteCipher cipher, ObjectMapper json, InstantSource clock) {
    this.surveys = surveys;
    this.cipher = cipher;
    this.json = json;
    this.clock = clock;
  }

  @Autowired
  void handsFrom(org.springframework.beans.factory.ObjectProvider<PhoneTaskRunner> provider) {
    this.hands = provider::getIfAvailable;
  }

  void setHands(PhoneTaskRunner runner) {
    this.hands = () -> runner;
  }

  /** 새로 알아본 것으로 바꾼다(없으면 만든다). 지난 Galaxy AI 목록은 새로 읽을 때까지 남긴다. 삼성이고 요청했으면 Galaxy AI 읽기를 시킨다. */
  public View save(long userId, CodiPhoneSurveySummary.Upload upload) {
    boolean askGalaxy = upload != null && Boolean.TRUE.equals(upload.scanGalaxyAi());
    var clean = CodiPhoneSurveySummary.clean(upload);
    var row = surveys.findById(userId).orElseGet(() -> {
      var created = new CodiPhoneSurvey();
      created.userId = userId;
      return created;
    });
    row.surveyEnc = cipher.encrypt(write(clean), SURVEY_CONTEXT, userId);
    row.collectedAt = clock.instant();
    surveys.save(row);
    GalaxyScan scan = !CodiPhoneSurveySummary.samsung(clean) ? GalaxyScan.NOT_SAMSUNG
        : !askGalaxy ? GalaxyScan.NOT_ASKED : scanGalaxy(userId);
    return view(row).withScan(scan);
  }

  public View read(long userId) {
    return surveys.findById(userId).map(this::view).orElseGet(View::empty);
  }

  /** 알아본 내용을 모두 지운다(물리 삭제). 지운 것이 있었으면 true. */
  public boolean delete(long userId) {
    if (!surveys.existsById(userId)) return false;
    surveys.deleteById(userId);
    return true;
  }

  /** 대화·휴대폰 작업 두뇌에 붙는 요약(600자 이하). 알아본 것이 없거나 열 수 없으면 빈 글. */
  @Override
  public String note(long userId) {
    try {
      return surveys.findById(userId).map(row -> view(row).summary()).orElse("");
    } catch (RuntimeException unreadable) {
      LOG.warn("phone survey note unavailable type={}", unreadable.getClass().getSimpleName());
      return "";
    }
  }

  /** 코디 손에게 Galaxy AI 목록 읽기를 시킨다. 끝나면(지금이든 나중이든) 결과를 저장한다. */
  GalaxyScan scanGalaxy(long userId) {
    var hands = this.hands.get();
    if (hands == null || !hands.ready(userId)) return GalaxyScan.NOT_CONNECTED;
    try {
      var result = hands.start(userId, GALAXY_GOAL, GALAXY_ORIGIN, Duration.ofMillis(1), late -> keepGalaxy(userId, late));
      if (result == null) return GalaxyScan.FAILED;
      return switch (result.status()) {
        case RUNNING -> GalaxyScan.STARTED;
        case DONE -> {
          keepGalaxy(userId, result);
          yield GalaxyScan.STARTED;
        }
        case BUSY -> GalaxyScan.BUSY;
        case NOT_CONNECTED, OFFLINE, OFF -> GalaxyScan.NOT_CONNECTED;
        default -> GalaxyScan.FAILED;
      };
    } catch (RuntimeException failed) {
      LOG.warn("phone survey galaxy scan failed type={}", failed.getClass().getSimpleName());
      return GalaxyScan.FAILED;
    }
  }

  /** 끝난 읽기 작업의 결과에서 기능 목록을 저장한다. 끝나지 않았거나 읽은 줄이 없거나 그 사이 지웠으면 남기지 않는다. */
  void keepGalaxy(long userId, PhoneTaskRunner.Result result) {
    if (result == null || result.status() != PhoneTaskRunner.Status.DONE) return;
    var features = CodiPhoneSurveySummary.features(result.summary());
    if (features.isEmpty()) return;
    surveys.findById(userId).ifPresent(row -> {
      row.galaxyAiEnc = cipher.encrypt(write(features), GALAXY_CONTEXT, userId);
      row.galaxyAiAt = clock.instant();
      surveys.save(row);
    });
  }

  private View view(CodiPhoneSurvey row) {
    var upload = read(cipher.decrypt(row.surveyEnc, SURVEY_CONTEXT, row.userId), new TypeReference<CodiPhoneSurveySummary.Upload>() {});
    List<CodiPhoneSurveySummary.Feature> galaxy = row.galaxyAiEnc == null ? List.of()
        : read(cipher.decrypt(row.galaxyAiEnc, GALAXY_CONTEXT, row.userId), new TypeReference<List<CodiPhoneSurveySummary.Feature>>() {});
    String device = String.join(" ", Optional.ofNullable(upload.manufacturer()).orElse(""),
        Optional.ofNullable(upload.model()).orElse("")).strip();
    return new View(true, row.collectedAt, upload.appVersion(), device, upload.apps() == null ? 0 : upload.apps().size(),
        CodiPhoneSurveySummary.assistants(upload.apps()), galaxy, row.galaxyAiAt,
        CodiPhoneSurveySummary.summary(upload, galaxy, row.collectedAt), null);
  }

  private String write(Object value) {
    try {
      return json.writeValueAsString(value);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("휴대폰 정보를 저장하지 못했어요.", e);
    }
  }

  private <T> T read(String text, TypeReference<T> type) {
    try {
      return json.readValue(text, type);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("휴대폰 정보를 읽지 못했어요.", e);
    }
  }
}
