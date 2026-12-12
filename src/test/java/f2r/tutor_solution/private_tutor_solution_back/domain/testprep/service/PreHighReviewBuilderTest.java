package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewView;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighSheet.Answer;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 예비고1 응시 기록의 해설 다시 만들기: 부·회차·문항 번호 + 답안지 → 내신 해설 모양(ReviewView). */
class PreHighReviewBuilderTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  @TempDir Path temporary;
  private PreHighReviewBuilder builder;
  private PreHighPart6Store part6;
  private PreHighGrammarBank grammar;
  private PreHighVocabularyBank vocabulary;

  @BeforeEach
  void setUp() throws Exception {
    part6 = new PreHighPart6Store(JSON);
    grammar = new PreHighGrammarBank(JSON);
    vocabulary = new PreHighVocabularyBank(JSON);
    builder = new PreHighReviewBuilder(new PreHighEnglishStore(JSON, temporary.toString()), new PreHighPart2Store(JSON),
        part6, grammar, vocabulary);
  }

  @Test
  @DisplayName("given 부·회차 when 시험 코드를 만들고 읽으면 then prehigh:p{부}:r{회차}(3부는 시험 이름)이고 그대로 되읽힌다")
  void examCode_roundTrips() {
    // given / when
    String p6 = PreHighReviewBuilder.examCode(6, "1");
    String p3 = PreHighReviewBuilder.examCode(3, "final-2");
    // then
    assertThat(p6).isEqualTo("prehigh:p6:r1");
    assertThat(p3).isEqualTo("prehigh:p3:final-2");
    assertThat(PreHighReviewBuilder.partOf(p6)).isEqualTo(6);
    assertThat(PreHighReviewBuilder.roundOf(p6)).isEqualTo("1");
    assertThat(PreHighReviewBuilder.partOf(p3)).isEqualTo(3);
    assertThat(PreHighReviewBuilder.roundOf(p3)).isEqualTo("final-2");
    assertThat(PreHighReviewBuilder.partOf("TP-TOEIC-1")).isZero();
    assertThat(PreHighReviewBuilder.partOf(null)).isZero();
  }

  @Test
  @DisplayName("given 각 부 when 제목을 만들면 then 「예비고1 영어 N부 · 이름 회차」, 3부는 단원 제목")
  void title_namesPartAndRound() {
    // given / when / then
    assertThat(builder.title(6, "1")).isEqualTo("예비고1 영어 6부 · 고2 실전 독해 1회");
    assertThat(builder.title(4, "3")).isEqualTo("예비고1 영어 4부 · 고1 어휘 3회");
    assertThat(builder.title(3, "1-1")).isEqualTo("예비고1 영어 3부 · 어법 · " + grammar.get("1-1").title());
  }

  @Test
  @DisplayName("given 6부 1회 답안지 when 그림과 함께 해설을 만들면 then 독해 18번부터 화면 번호, 문항 그림·공통 지문은 고정 그림으로, 내 답·정답은 A~E")
  void review_part6_withImages() {
    // given: 독해 28문항 중 1번 오답, 2번 무응답, 나머지 정답 + 어휘 1번 오답
    var round = part6.get(1);
    List<Answer> answers = new ArrayList<>();
    for (int i = 0; i < 28; i++) {
      int key = round.reading().get(i).answer();
      answers.add(new Answer(PreHighSheet.READING, i + 1, i == 0 ? key % 5 + 1 : i == 1 ? 0 : key, key));
    }
    int wordKey = round.words().get(0).answer();
    answers.add(new Answer(PreHighSheet.WORD, 1, wordKey % 5 + 1, wordKey));
    // when
    ReviewView rv = builder.review(6, "1", "제목", "2026-12-12T10:00:00", answers, 26, 29, true);
    // then
    assertThat(rv.kind()).isEqualTo("NAESIN");
    assertThat(rv.items()).hasSize(29);
    ReviewItem first = rv.items().get(0);
    assertThat(first.orderNo()).isEqualTo(1);
    assertThat(first.questionId()).isEqualTo(1L);
    assertThat(first.prompt()).startsWith("독해 18번\n[[img:/naesin/prehigh/q1.webp]]");
    assertThat(first.isCorrect()).isFalse();
    assertThat(first.correctAnswer()).isEqualTo(PreHighReviewBuilder.letter(round.reading().get(0).answer()));
    assertThat(first.explanation()).startsWith("정답");
    assertThat(rv.items().get(1).yourAnswer()).isNull();
    assertThat(rv.images()).containsEntry("/naesin/prehigh/q1.webp", round.reading().get(0).image());
    // 41·42번은 같은 지문 그림 → 한 번만 보낸다
    assertThat(rv.items().get(23).bodyText()).isEqualTo(rv.items().get(24).bodyText());
    ReviewItem word = rv.items().get(28);
    assertThat(word.prompt()).startsWith("어휘 1번 · ").contains(round.words().get(0).text());
    assertThat(word.choices()).isEqualTo(round.words().get(0).choices());
    assertThat(word.explanation()).contains("단어 뜻");
    assertThat(rv.totalScaled()).isEqualTo(26);
    assertThat(rv.totalMax()).isEqualTo(29);
  }

  @Test
  @DisplayName("given 그림 없이 when 해설을 만들면 then 그림 표기·images 없이 문항만(점검 저장용)")
  void review_withoutImages_isLight() {
    // given
    List<Answer> answers = List.of(new Answer(PreHighSheet.READING, 1, 1, 2));
    // when
    ReviewView rv = builder.review(6, "1", "제목", null, answers, 0, 1, false);
    // then
    assertThat(rv.images()).isNull();
    assertThat(rv.items().get(0).prompt()).isEqualTo("독해 18번");
  }

  @Test
  @DisplayName("given 3부 어법·4부 어휘 답안지 when 해설을 만들면 then 문제·보기·어법 원리/단어 뜻이 해설에 들어간다")
  void review_grammarAndVocabulary() {
    // given
    var q = grammar.get("1-1").questions().get(0);
    var v = vocabulary.get(4, 1).get(30);
    // when
    ReviewView g = builder.review(3, "1-1", "어법", null, List.of(new Answer(PreHighSheet.GRAMMAR, 1, 0, q.answer())), 0, 1, true);
    ReviewView w = builder.review(4, "1", "어휘", null, List.of(new Answer(PreHighSheet.VOCAB, 31, v.answer(), v.answer())), 2, 2, true);
    // then
    assertThat(g.items().get(0).prompt()).startsWith("어법 1번 · ");
    assertThat(g.items().get(0).choices()).isEqualTo(q.choices());
    assertThat(g.items().get(0).explanation()).contains("어법 원리");
    assertThat(g.items().get(0).yourAnswer()).isNull();
    assertThat(w.items().get(0).prompt()).contains("빈칸에 들어갈 표현을 고르세요.").contains(v.sentence());
    assertThat(w.items().get(0).explanation()).contains(v.term() + " = " + v.meaning()).contains("완성 문장");
    assertThat(w.items().get(0).isCorrect()).isTrue();
  }

  @Test
  @DisplayName("given 자료가 없는 회차(1부 미등록) when 해설을 만들면 then 답·정답만 남고 「문항 자료를 찾을 수 없습니다」")
  void review_missingContent_keepsAnswers() {
    // given
    List<Answer> answers = List.of(new Answer(PreHighSheet.READING, 1, 2, 3));
    // when
    ReviewView rv = builder.review(1, "1", "제목", null, answers, 0, 1, true);
    // then
    assertThat(rv.items().get(0).prompt()).contains(PreHighReviewBuilder.MISSING);
    assertThat(rv.items().get(0).yourAnswer()).isEqualTo("B");
    assertThat(rv.items().get(0).correctAnswer()).isEqualTo("C");
  }

  @Test
  @DisplayName("given 해설 첫 줄·어휘·어법 when 오답 유형을 만들면 then 「독해 18번 · 글의 목적」「어휘 1번 · 단어」")
  void topic_usesHeadTypeOrWord() {
    // given
    var round = part6.get(1);
    // when
    String reading = builder.topic(6, "1", new Answer(PreHighSheet.READING, 1, 1, 3));
    String word = builder.topic(6, "1", new Answer(PreHighSheet.WORD, 1, 1, 3));
    // then
    assertThat(reading).isEqualTo("독해 18번 · " + PreHighReviewBuilder.headType(round.reading().get(0).explanation()));
    assertThat(PreHighReviewBuilder.headType("정답 ③ · 글의 목적 (2점)\n[유형 전략] …")).isEqualTo("글의 목적");
    assertThat(PreHighReviewBuilder.headType("해설 없음")).isEmpty();
    assertThat(word).isEqualTo("어휘 1번 · " + round.words().get(0).text());
    assertThat(builder.topic(1, "1", new Answer(PreHighSheet.READING, 2, 0, 1))).isEqualTo("독해 2번");
  }

  @Test
  @DisplayName("given 보기 번호 when 채점 글자로 바꾸면 then 1~5 → A~E, 0(무응답) → null")
  void letter_mapsChoices() {
    // given / when / then
    assertThat(PreHighReviewBuilder.letter(1)).isEqualTo("A");
    assertThat(PreHighReviewBuilder.letter(5)).isEqualTo("E");
    assertThat(PreHighReviewBuilder.letter(0)).isNull();
  }
}
