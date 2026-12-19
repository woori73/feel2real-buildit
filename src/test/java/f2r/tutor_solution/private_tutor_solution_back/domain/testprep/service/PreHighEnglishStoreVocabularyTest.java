package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighEnglishStore.Reading;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighEnglishStore.Round;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighEnglishStore.Word;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PreHighEnglishStoreVocabularyTest {
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String WEBP = "UklGRgAAAABXRUJQ";
  private static final Reading READING = new Reading(WEBP, null, 1, "근거: the notices will be delivered", List.of());
  private static final Word WORD = new Word("example", List.of("예", "설명", "증명", "결과", "시작"), 1);

  @TempDir Path directory;

  @Test
  @DisplayName("given 사전이 연결된 저장소 when 1·5부 회차를 꺼내면 then 독해 해설에 [어휘] 줄이 붙고 같은 회차는 같은 사본이며 파일은 그대로다")
  void get_appendsVocabularyToReadingExplanations() throws Exception {
    // given
    var store = new PreHighEnglishStore(JSON, directory.toString());
    store.install(edition(35, 0));
    store.installGrade2(edition(36, 15));
    store.setGlossSource(source(new PreHighWordGloss().add("deliver", "배달하다")));
    // when
    Round first = store.get(1);
    Round grade2 = store.getGrade2(36);
    // then
    assertThat(first.reading().get(0).explanation())
        .isEqualTo("근거: the notices will be delivered\n[어휘] deliver 배달하다");
    assertThat(grade2.reading().get(5).explanation()).endsWith("[어휘] deliver 배달하다");
    assertThat(store.get(1)).isSameAs(first);
    assertThat(Files.readString(directory.resolve("rounds.json"))).doesNotContain("[어휘]");
  }

  @Test
  @DisplayName("given 사전이 없는 저장소 when 회차를 꺼내면 then 해설을 그대로 준다")
  void get_keepsExplanationWithoutGlossSource() throws Exception {
    // given
    var store = new PreHighEnglishStore(JSON, directory.toString());
    store.install(edition(35, 0));
    // when
    Round first = store.get(1);
    // then
    assertThat(first.reading().get(0).explanation()).isEqualTo("근거: the notices will be delivered");
  }

  @Test
  @DisplayName("given 꺼낸 적 있는 회차 when 새 자료를 올리면 then 새 자료로 다시 [어휘]를 붙인다")
  void install_resetsGlossedCopy() throws Exception {
    // given
    var store = new PreHighEnglishStore(JSON, directory.toString());
    store.install(edition(35, 0));
    store.setGlossSource(source(new PreHighWordGloss().add("deliver", "배달하다")));
    Round before = store.get(1);
    // when
    store.install(edition(35, 0));
    // then
    assertThat(store.get(1)).isNotSameAs(before);
    assertThat(store.get(1).reading().get(0).explanation()).endsWith("[어휘] deliver 배달하다");
  }

  @Test
  @DisplayName("given 사람이 고른 [어휘] 줄 when 회차를 꺼내면 then 고른 줄을 쓰고, 빈 글이면 줄을 붙이지 않고, 없는 문항은 사전 줄을 쓴다")
  void get_prefersChosenVocabulary() throws Exception {
    // given
    var store = new PreHighEnglishStore(JSON, directory.toString());
    store.install(edition(35, 0));
    store.setGlossSource(source(new PreHighWordGloss().add("deliver", "배달하다")));
    store.useReadingVocabulary(Map.of("1-1-1", "notice 공지 · deliver 전달하다", "1-1-2", ""));
    // when
    Round first = store.get(1);
    // then
    assertThat(first.reading().get(0).explanation()).endsWith("\n[어휘] notice 공지 · deliver 전달하다");
    assertThat(first.reading().get(1).explanation()).isEqualTo("근거: the notices will be delivered");
    assertThat(first.reading().get(2).explanation()).endsWith("[어휘] deliver 배달하다");
  }

  @Test
  @DisplayName("given 올린 1·5부 자료 when 해설 점검 목록을 꺼내면 then 회차·문항마다 원문과 학생에게 보이는 해설을 준다")
  void explanations_listsRawAndServed() throws Exception {
    // given
    var store = new PreHighEnglishStore(JSON, directory.toString());
    store.installGrade2(edition(36, 15));
    store.setGlossSource(source(new PreHighWordGloss().add("deliver", "배달하다")));
    // when
    var rows = store.explanations(5);
    // then
    assertThat(rows).hasSize(36 * 6);
    assertThat(rows.get(0)).isEqualTo(new PreHighEnglishStore.ExplanationRow(1, 1,
        "근거: the notices will be delivered", "근거: the notices will be delivered\n[어휘] deliver 배달하다"));
    assertThat(rows.get(rows.size() - 1).round()).isEqualTo(36);
    assertThat(store.explanations(1)).isEmpty();
  }

  private static PreHighWordGlossSource source(PreHighWordGloss gloss) {
    return new PreHighWordGlossSource(null, null, null) {
      @Override
      public PreHighWordGloss get() {
        return gloss;
      }
    };
  }

  private static byte[] edition(int count, int words) throws Exception {
    int wordCount = words == 0 ? 5 : words;
    return JSON.writeValueAsBytes(IntStream.rangeClosed(1, count)
        .mapToObj(number -> new Round(number, Collections.nCopies(6, READING), Collections.nCopies(wordCount, WORD)))
        .toList());
  }
}
