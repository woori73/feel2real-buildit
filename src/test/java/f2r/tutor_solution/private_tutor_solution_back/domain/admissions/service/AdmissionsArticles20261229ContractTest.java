package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("「바뀌는 입시」 12월 29일 작성분 4편(V1316) 형식")
class AdmissionsArticles20261229ContractTest {

    private static final Path MIGRATION =
            Path.of("src/main/resources/db/migration/V1316__add_admissions_articles_20261229.sql");

    @Test
    @DisplayName("given V1316 when 글을 나누면 then 20-③·④·⑤와 특집-⑥ 4편이 INSERT IGNORE로 들어 있고 한 줄 요약으로 시작한다")
    void articlesAreWellFormed() throws Exception {
        // given
        String sql = Files.readString(MIGRATION);
        // when
        String[] inserts = sql.split("\nINSERT IGNORE INTO admissions_articles");
        // then
        assertThat(inserts).hasSize(5);
        assertThat(inserts[1]).contains("'20-③'", "'2027-01-03', 1, 1");
        assertThat(inserts[2]).contains("'20-④'", "'2027-01-03', 1, 2");
        assertThat(inserts[3]).contains("'20-⑤'", "'2027-01-03', 1, 3");
        assertThat(inserts[4]).contains("'특집-⑥'", "'2026-12-29', 1, 4");
        for (int i = 1; i < inserts.length; i++) {
            assertThat(inserts[i]).as("글 " + i).contains("'바뀌는 입시'", "<p><strong>한 줄 요약:</strong>", "<h2>참고한 자료</h2>");
        }
        assertThat(sql).doesNotContain("\\", "<h1>", "**", "&#91;", "[시리즈", "[특집");
    }
}
