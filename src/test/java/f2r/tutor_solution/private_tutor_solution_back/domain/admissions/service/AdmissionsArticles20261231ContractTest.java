package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("「바뀌는 입시」 12월 31일 작성분 4편(V1354) 형식")
class AdmissionsArticles20261231ContractTest {

    private static final Path MIGRATION =
            Path.of("src/main/resources/db/migration/V1354__add_admissions_articles_20261231.sql");

    @Test
    @DisplayName("given V1354 when 글을 나누면 then 21-②~④와 특집-⑦ 4편이 INSERT IGNORE로 들어 있고 한 줄 요약으로 시작한다")
    void articlesAreWellFormed() throws Exception {
        // given
        String sql = Files.readString(MIGRATION);
        // when
        String[] inserts = sql.split("\nINSERT IGNORE INTO admissions_articles");
        // then
        assertThat(inserts).hasSize(5);
        assertThat(inserts[1]).contains("'21-②'", "'2027-01-05', 1, 1");
        assertThat(inserts[2]).contains("'21-③'", "'2027-01-05', 1, 2");
        assertThat(inserts[3]).contains("'21-④'", "'2027-01-05', 1, 3");
        assertThat(inserts[4]).contains("'특집-⑦'", "'2026-12-31', 1, 4");
        for (int i = 1; i < inserts.length; i++) {
            assertThat(inserts[i]).as("글 " + i).contains("'바뀌는 입시'", "<p><strong>한 줄 요약:</strong>", "<h2>참고한 자료</h2>");
        }
        assertThat(sql).doesNotContain("\\", "<h1>", "**", "&#91;", "[시리즈", "[특집");
    }
}
