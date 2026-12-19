package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("「바뀌는 입시」 밀린 글 38편(V1251) 형식")
class AdmissionsBacklogArticles20261219ContractTest {

    private static final Path MIGRATION =
            Path.of("src/main/resources/db/migration/V1251__add_admissions_backlog_articles_20261219.sql");

    @Test
    @DisplayName("given V1251 when 글을 나누면 then 11-⑦~16-⑦과 특집-③·④ 38편이 INSERT IGNORE로 들어 있고 한 줄 요약으로 시작한다")
    void backlogArticlesAreWellFormed() throws Exception {
        // given
        String sql = Files.readString(MIGRATION);
        // when
        String[] inserts = sql.split("\nINSERT IGNORE INTO admissions_articles");
        // then
        assertThat(inserts).hasSize(39);
        assertThat(sql).contains("'11-⑦'", "'12-①'", "'16-⑦'", "'특집-③'", "'특집-④'", "'2026-12-25', 1, 3");
        for (int i = 1; i < inserts.length; i++) {
            assertThat(inserts[i]).as("글 " + i).contains("'바뀌는 입시'", "<p><strong>한 줄 요약:</strong>", "<h2>참고한 자료</h2>");
        }
        assertThat(sql).doesNotContain("\\", "<h1>", "**", "&#91;");
    }
}
