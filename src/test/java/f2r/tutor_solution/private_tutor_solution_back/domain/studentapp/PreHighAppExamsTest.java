package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.PreHighAppExams;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExam;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpQuestion;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpQuestionRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighEnglishStore;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighGrammarBank;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighPart2Store;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighPart6Store;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighVocabularyBank;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

/** 예비고1 모의고사 1~7부를 재원생 앱 배정 시험으로 옮기는 규칙(실제 classpath 자료, DB는 mock). */
class PreHighAppExamsTest {
  private static final ObjectMapper JSON = new ObjectMapper();
  private static PreHighPart2Store part2;
  private static PreHighPart6Store part6;
  private static PreHighGrammarBank grammar;
  private static PreHighVocabularyBank vocabulary;

  @TempDir Path dir;
  private final TpExamRepository exams = mock(TpExamRepository.class);
  private final TpQuestionRepository questions = mock(TpQuestionRepository.class);
  private PreHighAppExams service;

  @BeforeEach
  void setUp() throws Exception {
    if (part2 == null) {
      part2 = new PreHighPart2Store(JSON);
      part6 = new PreHighPart6Store(JSON);
      grammar = new PreHighGrammarBank(JSON);
      vocabulary = new PreHighVocabularyBank(JSON);
    }
    // 1·5부는 운영 서버 폴더에만 있으므로 빈 폴더로 둔다(목록에서 빠져야 한다).
    service = new PreHighAppExams(new PreHighEnglishStore(JSON, dir.toString()), part2, part6, grammar, vocabulary,
        exams, questions, JSON);
    when(exams.findByExamCode(any())).thenReturn(Optional.empty());
    when(exams.save(any())).thenAnswer(i -> i.getArgument(0));
  }

  @SuppressWarnings("unchecked")
  private List<TpQuestion> savedQuestions() {
    ArgumentCaptor<List<TpQuestion>> rows = ArgumentCaptor.forClass(List.class);
    verify(questions).saveAll(rows.capture());
    return rows.getValue();
  }

  @Test
  @DisplayName("given 자료가 있는 2·3·4·6·7부와 자료가 없는 1·5부 when 배정 목록을 만들면 then 있는 회차만 부 순서대로 나온다")
  void options_listsAvailableRoundsInPartOrder() {
    // given (setUp)
    // when
    List<PreHighAppExams.Option> list = service.options();
    // then
    assertThat(list).extracting(PreHighAppExams.Option::group).doesNotContain("1부 · 고1 기출 독해·어휘", "5부 · 고2 기출 독해·어휘");
    assertThat(list.stream().filter(o -> o.group().startsWith("2부")).count()).isEqualTo(part2.list().size());
    assertThat(list.stream().filter(o -> o.group().startsWith("3부")).count())
        .isEqualTo(grammar.list().size() * 2L + grammar.finalRounds().size());
    assertThat(list.stream().filter(o -> o.group().startsWith("4부")).count()).isEqualTo(PreHighVocabularyBank.ROUND_COUNT);
    assertThat(list.stream().filter(o -> o.group().startsWith("6부")).count()).isEqualTo(part6.list().size());
    assertThat(list.stream().filter(o -> o.group().startsWith("7부")).count()).isEqualTo(PreHighVocabularyBank.GRADE_TWO_ROUND_COUNT);
    assertThat(list.get(0).examCode()).isEqualTo("PREHIGH-P2-R01");
    assertThat(list.get(0).questionCount()).isEqualTo(78);
    assertThat(list).allMatch(o -> o.examCode().length() <= 40 && o.title().length() <= 150);
  }

  @Test
  @DisplayName("given 처음 배정하는 4부 3회 when 시험을 만들면 then PREHIGH 종류로 50문항을 저장하고 정답은 A~E 글자로 바꾼다")
  void ensure_buildsVocabularyRound() {
    // given
    var source = vocabulary.get(4, 3);
    // when
    Optional<TpExam> exam = service.ensure("PREHIGH-P4-R03");
    // then
    assertThat(exam).isPresent();
    assertThat(exam.get().getKind()).isEqualTo("PREHIGH");
    assertThat(exam.get().getStatus()).isEqualTo("PUBLISHED");
    assertThat(exam.get().getTitle()).isEqualTo("예비고1 모의고사 4부 · 수능 어휘 3회");
    List<TpQuestion> rows = savedQuestions();
    assertThat(rows).hasSize(50);
    assertThat(rows.get(0).getAnswerKey()).isEqualTo(String.valueOf((char) ('A' + source.get(0).answer() - 1)));
    assertThat(rows.get(0).getTaskType()).isEqualTo("VOCAB_E2S");
    assertThat(rows.get(49).getTaskType()).isEqualTo("VOCAB_CLOZE");
    assertThat(rows.get(49).getBodyText()).contains("____");
    int seconds = source.stream().mapToInt(PreHighVocabularyBank.Question::seconds).sum();
    assertThat(exam.get().getTimeLimitSec()).isEqualTo((int) Math.ceil(seconds / 60.0) * 60);
  }

  @Test
  @DisplayName("given 2부 1회 when 시험을 만들면 then 독해 28문항은 그림 주소 줄과 ①~⑤ 선택지, 이어서 어휘 50문항")
  void ensure_buildsReadingRoundWithImageLines() {
    // given
    var source = part2.get(1);
    // when
    service.ensure("PREHIGH-P2-R01");
    // then
    List<TpQuestion> rows = savedQuestions();
    assertThat(rows).hasSize(78);
    TpQuestion first = rows.get(0);
    assertThat(first.getSection()).isEqualTo("READING");
    assertThat(first.getBodyText()).isEqualTo("[[img:/testprep/img/prehigh/p2/r01/1-question.webp]]");
    assertThat(first.getChoicesJson()).isEqualTo("[\"①\",\"②\",\"③\",\"④\",\"⑤\"]");
    assertThat(first.getAnswerKey()).isEqualTo(String.valueOf((char) ('A' + source.reading().get(0).answer() - 1)));
    assertThat(first.getExplanation()).isEqualTo(source.reading().get(0).explanation());
    int grouped = java.util.stream.IntStream.range(0, 28).filter(i -> source.reading().get(i).passage() != null).findFirst().orElseThrow();
    assertThat(rows.get(grouped).getBodyText())
        .startsWith("[[img:/testprep/img/prehigh/p2/r01/" + (grouped + 1) + "-passage.webp]]\n");
    assertThat(rows.get(28).getSection()).isEqualTo("VOCAB");
  }

  @Test
  @DisplayName("given 3부 1단원 1부·마무리 1회 when 시험을 만들면 then 어법 20문항(문제 지시·문장·선택지·해설)")
  void ensure_buildsGrammarRounds() {
    // given
    var source = grammar.get("1-1");
    // when
    Optional<TpExam> exam = service.ensure("PREHIGH-P3-C01A");
    // then
    assertThat(exam).isPresent();
    List<TpQuestion> rows = savedQuestions();
    assertThat(rows).hasSize(20);
    assertThat(rows.get(0).getPrompt()).isEqualTo(source.questions().get(0).instruction());
    assertThat(rows.get(0).getBodyText()).isEqualTo(source.questions().get(0).text());
    assertThat(rows.get(0).getExplanation()).contains(source.questions().get(0).completed());
    assertThat(exam.get().getTimeLimitSec()).isEqualTo(420); // 20문항 × 20초 = 400초 → 분 단위로 올림
    assertThat(service.ensure("PREHIGH-P3-F01")).isPresent();
  }

  @Test
  @DisplayName("given 이미 만들어 둔 회차 when 다시 배정하면 then 새로 만들지 않고 그 시험을 쓴다")
  void ensure_reusesExistingExam() {
    // given
    TpExam existing = TpExam.create("PREHIGH-P4-R03", "PREHIGH", "t", null, null, 300, "PUBLISHED");
    when(exams.findByExamCode("PREHIGH-P4-R03")).thenReturn(Optional.of(existing));
    // when
    Optional<TpExam> exam = service.ensure("PREHIGH-P4-R03");
    // then
    assertThat(exam).containsSame(existing);
    verify(exams, never()).save(any());
    verify(questions, never()).saveAll(anyList());
  }

  @Test
  @DisplayName("given 없는 회차·잘못된 코드·자료 없는 1부 when 시험을 만들면 then 빈 값이고 아무것도 저장하지 않는다")
  void ensure_rejectsUnknownRounds() {
    // given / when / then
    assertThat(service.ensure("PREHIGH-P4-R99")).isEmpty();
    assertThat(service.ensure("PREHIGH-P9-R01")).isEmpty();
    assertThat(service.ensure("PREHIGH-P1-R01")).isEmpty();
    assertThat(service.ensure("TP-TOEIC-1")).isEmpty();
    verify(exams, never()).save(any());
  }

  @Test
  @DisplayName("given 배정용으로 만든 2부 1회와 만들지 않은 2부 2회 when 그림을 찾으면 then 만든 회차의 그림만 내려 준다")
  void image_onlyForCreatedRounds() {
    // given
    when(exams.findByExamCodeAndStatus("PREHIGH-P2-R01", "PUBLISHED"))
        .thenReturn(Optional.of(TpExam.create("PREHIGH-P2-R01", "PREHIGH", "t", null, null, 60, "PUBLISHED")));
    when(exams.findByExamCodeAndStatus("PREHIGH-P2-R02", "PUBLISHED")).thenReturn(Optional.empty());
    // when
    byte[] created = service.image("p2/r01/1-question.webp");
    byte[] notCreated = service.image("p2/r02/1-question.webp");
    // then
    assertThat(created).isNotEmpty();
    assertThat(new String(created, 0, 4, java.nio.charset.StandardCharsets.US_ASCII)).isEqualTo("RIFF");
    assertThat(notCreated).isNull();
    assertThat(service.image("p2/r01/1-passage.webp")).isNull();
    assertThat(service.image("p2/r01/99-question.webp")).isNull();
    assertThat(service.image("../p2/r01/1-question.webp")).isNull();
  }

  @Test
  @DisplayName("given 보기별 이유가 있는 어법 문항 when 3부 시험을 만들면 then 해설의 [오답 분석] 아래 정답을 뺀 보기마다 「② 이유」 줄")
  void ensure_grammarExplanationListsWrongChoiceReasons() {
    // given
    var q = grammar.get("1-1").questions().get(0);
    String[] circled = {"①", "②", "③", "④", "⑤"};
    // when
    service.ensure("PREHIGH-P3-C01A");
    String text = savedQuestions().get(0).getExplanation();
    // then
    assertThat(text).contains("\n[오답 분석]\n");
    for (int i = 0; i < 5; i++) {
      String line = circled[i] + " " + q.reasons().get(i).strip();
      if (i + 1 == q.answer()) assertThat(text).doesNotContain(line);
      else assertThat(text).contains(line);
    }
  }

  @Test
  @DisplayName("given 4부 1회 when 시험을 만들면 then 어휘 문항 해설에 보기별 오답 이유([오답 분석])가 들어간다")
  void ensure_vocabularyExplanationListsWrongChoices() {
    // when
    service.ensure("PREHIGH-P4-R01");
    List<TpQuestion> rows = savedQuestions();
    // then
    assertThat(rows.get(0).getExplanation()).contains("\n[오답 분석]\n").doesNotContain("null");
    assertThat(rows.get(rows.size() - 1).getExplanation()).contains("\n[오답 분석]\n").contains("빈칸에는");
  }

  /** 이미 운영에 만들어진 회차처럼: 지금 자료로 만든 문항을 받아 두고 저장 기록은 지운다. */
  private List<TpQuestion> existingRows(String code) {
    service.ensure(code);
    List<TpQuestion> rows = savedQuestions();
    clearInvocations(questions);
    when(questions.findByExamIdOrderByOrderNoAsc(any())).thenReturn(rows);
    return rows;
  }

  @Test
  @DisplayName("given 예전 해설이 남은 6부 회차 when 해설을 갱신하면 then 다른 해설만 지금 해설로 바뀌고 정답은 그대로다")
  void refreshExplanations_replacesOnlyChangedExplanations() {
    // given
    List<TpQuestion> rows = existingRows("PREHIGH-P6-R02");
    String current = rows.get(0).getExplanation();
    String answer = rows.get(0).getAnswerKey();
    rows.get(0).setExplanation("정답 ④ · 글의 목적\n예전 짧은 해설");
    TpExam exam = TpExam.create("PREHIGH-P6-R02", PreHighAppExams.KIND, "t", "s", "d", 60, "PUBLISHED");
    // when
    int changed = service.refreshExplanations(exam);
    // then
    assertThat(changed).isEqualTo(1);
    assertThat(rows.get(0).getExplanation()).isEqualTo(current).contains("[오답 분석]");
    assertThat(rows.get(0).getAnswerKey()).isEqualTo(answer);
    assertThat(savedQuestions()).containsExactly(rows.get(0));
  }

  @Test
  @DisplayName("given 정답이 다른 문항이 있는 회차 when 해설을 갱신하면 then 다른 자료로 만든 회차로 보고 손대지 않는다")
  void refreshExplanations_skipsRoundWithDifferentAnswers() {
    // given
    List<TpQuestion> rows = existingRows("PREHIGH-P2-R01");
    rows.get(0).setExplanation("예전 해설");
    rows.get(1).setAnswerKey(rows.get(1).getAnswerKey().equals("A") ? "B" : "A");
    TpExam exam = TpExam.create("PREHIGH-P2-R01", PreHighAppExams.KIND, "t", "s", "d", 60, "PUBLISHED");
    // when
    int changed = service.refreshExplanations(exam);
    // then
    assertThat(changed).isZero();
    assertThat(rows.get(0).getExplanation()).isEqualTo("예전 해설");
    verify(questions, never()).saveAll(anyList());
  }

  @Test
  @DisplayName("given 만들어 둔 예비고1 회차들 when 기동 뒤 전체 갱신하면 then 회차마다 갱신하고 한 회차가 실패해도 나머지는 계속한다")
  void refreshAllExplanations_continuesAfterFailure() {
    // given
    List<TpQuestion> rows = existingRows("PREHIGH-P4-R01");
    rows.get(0).setExplanation("예전 해설");
    TpExam broken = TpExam.create("PREHIGH-P2-R01", PreHighAppExams.KIND, "t", "s", "d", 60, "PUBLISHED");
    TpExam vocab = TpExam.create("PREHIGH-P4-R01", PreHighAppExams.KIND, "t", "s", "d", 60, "PUBLISHED");
    broken.setExamId(1L);
    vocab.setExamId(2L);
    when(exams.findByKindAndStatusOrderByExamIdAsc(PreHighAppExams.KIND, "PUBLISHED")).thenReturn(List.of(broken, vocab));
    doThrow(new IllegalStateException("db")).when(questions).findByExamIdOrderByOrderNoAsc(1L);
    when(questions.findByExamIdOrderByOrderNoAsc(2L)).thenReturn(rows);
    // when
    service.refreshAllExplanations();
    // then
    assertThat(rows.get(0).getExplanation()).isNotEqualTo("예전 해설").contains("[오답 분석]");
  }
}
