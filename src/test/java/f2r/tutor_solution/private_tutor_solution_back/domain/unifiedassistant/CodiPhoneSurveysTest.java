package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInviteCipher;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.InstantSource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CodiPhoneSurveysTest {
  final Instant now = Instant.parse("2026-12-18T01:00:00Z");
  final Map<Long, CodiPhoneSurvey> db = new HashMap<>();
  CodiPhoneSurveyRepository repo;
  StudentInviteCipher cipher;
  PhoneTaskRunner hands;
  CodiPhoneSurveys surveys;

  @BeforeEach
  void setUp() {
    repo = mock(CodiPhoneSurveyRepository.class);
    when(repo.findById(anyLong())).thenAnswer(i -> Optional.ofNullable(db.get(i.<Long>getArgument(0))));
    when(repo.existsById(anyLong())).thenAnswer(i -> db.containsKey(i.<Long>getArgument(0)));
    when(repo.save(any())).thenAnswer(i -> {
      CodiPhoneSurvey row = i.getArgument(0);
      db.put(row.userId, row);
      return row;
    });
    doAnswer(i -> db.remove(i.<Long>getArgument(0))).when(repo).deleteById(anyLong());
    // 가짜 암호: 사용자 id와 용도를 앞에 붙여, 다른 사용자·용도로는 열리지 않게 한다.
    cipher = mock(StudentInviteCipher.class);
    when(cipher.encrypt(anyString(), anyString(), anyLong())).thenAnswer(i ->
        (i.getArgument(1) + "|" + i.getArgument(2) + "|" + i.getArgument(0)).getBytes(StandardCharsets.UTF_8));
    when(cipher.decrypt(any(), anyString(), anyLong())).thenAnswer(i -> {
      String raw = new String(i.<byte[]>getArgument(0), StandardCharsets.UTF_8);
      String prefix = i.getArgument(1) + "|" + i.getArgument(2) + "|";
      if (!raw.startsWith(prefix)) throw new IllegalStateException("wrong key");
      return raw.substring(prefix.length());
    });
    hands = mock(PhoneTaskRunner.class);
    surveys = new CodiPhoneSurveys(repo, cipher, new ObjectMapper(), InstantSource.fixed(now));
    surveys.setHands(hands);
  }

  static CodiPhoneSurveySummary.Upload upload(String model, boolean scan) {
    return new CodiPhoneSurveySummary.Upload("samsung", "samsung", model, "15", 35, "7.0", "0.4.47",
        List.of(new CodiPhoneSurveySummary.App("카카오톡", "com.kakao.talk"),
            new CodiPhoneSurveySummary.App("Claude", "com.anthropic.claude")),
        Map.of("samsungNotes", true, "galaxyAi", true), scan);
  }

  @Test
  void givenNoSurvey_whenSave_thenStoredEncryptedAndViewReturned() {
    // given / when
    var view = surveys.save(7, upload("SM-F956N", false));
    // then
    assertThat(view.exists()).isTrue();
    assertThat(view.device()).isEqualTo("samsung SM-F956N");
    assertThat(view.appCount()).isEqualTo(2);
    assertThat(view.assistants()).containsExactly("카카오톡", "Claude");
    assertThat(view.collectedAt()).isEqualTo(now);
    assertThat(view.galaxyScan()).isEqualTo(CodiPhoneSurveys.GalaxyScan.NOT_ASKED);
    verify(cipher).encrypt(anyString(), eq(CodiPhoneSurveys.SURVEY_CONTEXT), eq(7L));
    assertThat(new String(db.get(7L).surveyEnc, StandardCharsets.UTF_8)).doesNotContain("scanGalaxyAi\":true");
    verifyNoInteractions(hands);
  }

  @Test
  void givenExistingSurvey_whenSaveAgain_thenReplacedInSameRowKeepingGalaxyList() {
    // given
    surveys.save(7, upload("SM-F956N", false));
    db.get(7L).galaxyAiEnc = cipher.encrypt("[{\"name\":\"실시간 통역\",\"on\":true}]", CodiPhoneSurveys.GALAXY_CONTEXT, 7L);
    // when
    var view = surveys.save(7, upload("SM-S928N", false));
    // then
    assertThat(db).hasSize(1);
    assertThat(view.device()).isEqualTo("samsung SM-S928N");
    assertThat(view.galaxyAi()).containsExactly(new CodiPhoneSurveySummary.Feature("실시간 통역", true));
  }

  @Test
  void givenSurvey_whenRead_thenOwnerSeesItAndOtherUserSeesNothing() {
    // given
    surveys.save(7, upload("SM-F956N", false));
    // when
    var mine = surveys.read(7);
    var other = surveys.read(8);
    // then
    assertThat(mine.exists()).isTrue();
    assertThat(other.exists()).isFalse();
    assertThat(other.summary()).isEmpty();
  }

  @Test
  void givenSurvey_whenDelete_thenGoneAndNoteEmpty() {
    // given
    surveys.save(7, upload("SM-F956N", false));
    // when
    boolean deleted = surveys.delete(7);
    boolean again = surveys.delete(7);
    // then
    assertThat(deleted).isTrue();
    assertThat(again).isFalse();
    assertThat(surveys.note(7)).isEmpty();
  }

  @Test
  void givenSurvey_whenNote_thenShortSummaryForBrain() {
    // given
    surveys.save(7, upload("SM-F956N", false));
    // when
    String note = surveys.note(7);
    // then
    assertThat(note).startsWith("\n[이 휴대폰]").contains("SM-F956N").contains("카카오톡, Claude");
    assertThat(note.length()).isLessThanOrEqualTo(600);
  }

  @Test
  void givenUnreadableRow_whenNote_thenEmptyInsteadOfFailingTheTurn() {
    // given
    var row = new CodiPhoneSurvey();
    row.userId = 7L;
    row.surveyEnc = "garbage".getBytes(StandardCharsets.UTF_8);
    db.put(7L, row);
    // when / then
    assertThat(surveys.note(7)).isEmpty();
  }

  @Test
  void givenSamsungAndHandsReady_whenSaveWithScan_thenReadOnlyGalaxyTaskStartedAndResultKept() {
    // given
    when(hands.ready(7)).thenReturn(true);
    when(hands.start(eq(7L), anyString(), anyString(), any(), any()))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.RUNNING, "진행 중"));
    // when
    var view = surveys.save(7, upload("SM-F956N", true));
    // then
    assertThat(view.galaxyScan()).isEqualTo(CodiPhoneSurveys.GalaxyScan.STARTED);
    var goal = ArgumentCaptor.forClass(String.class);
    @SuppressWarnings("unchecked") ArgumentCaptor<Consumer<PhoneTaskRunner.Result>> late = ArgumentCaptor.forClass(Consumer.class);
    verify(hands).start(eq(7L), goal.capture(), eq(CodiPhoneSurveys.GALAXY_ORIGIN), any(), late.capture());
    assertThat(goal.getValue()).contains("Galaxy AI").contains("하위 메뉴에 들어가지 말고").contains("설정을 바꾸지 마세요");
    // when (나중에 끝남)
    late.getValue().accept(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.DONE, "실시간 통역: 켜짐\n노트 어시스트: 꺼짐"));
    // then
    var after = surveys.read(7);
    assertThat(after.galaxyAi()).hasSize(2);
    assertThat(after.galaxyAiAt()).isEqualTo(now);
    assertThat(after.summary()).contains("Galaxy AI: 실시간 통역 켜짐, 노트 어시스트 꺼짐");
  }

  @Test
  void givenHandsNotConnected_whenSaveWithScan_thenSkippedWithoutStartingTask() {
    // given
    when(hands.ready(7)).thenReturn(false);
    // when
    var view = surveys.save(7, upload("SM-F956N", true));
    // then
    assertThat(view.galaxyScan()).isEqualTo(CodiPhoneSurveys.GalaxyScan.NOT_CONNECTED);
    verify(hands, never()).start(anyLong(), anyString(), anyString(), any(), any());
  }

  @Test
  void givenNotSamsung_whenSaveWithScan_thenNoGalaxyTask() {
    // given
    var pixel = new CodiPhoneSurveySummary.Upload("Google", "google", "Pixel 9", "15", 35, null, "0.4.47", List.of(),
        Map.of(), true);
    // when
    var view = surveys.save(7, pixel);
    // then
    assertThat(view.galaxyScan()).isEqualTo(CodiPhoneSurveys.GalaxyScan.NOT_SAMSUNG);
    verifyNoInteractions(hands);
  }

  @Test
  void givenFailedOrEmptyResult_whenKeepGalaxy_thenNothingStored() {
    // given
    surveys.save(7, upload("SM-F956N", false));
    // when
    surveys.keepGalaxy(7, PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.FAILED, "실시간 통역: 켜짐"));
    surveys.keepGalaxy(7, PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.DONE, "Galaxy AI 화면 없음"));
    // then
    assertThat(db.get(7L).galaxyAiEnc).isNull();
  }

  @Test
  void givenDeletedMeanwhile_whenKeepGalaxy_thenNotRecreated() {
    // given / when
    surveys.keepGalaxy(7, PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.DONE, "실시간 통역: 켜짐"));
    // then
    assertThat(db).isEmpty();
  }
}
