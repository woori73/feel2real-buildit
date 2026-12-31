package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("「바뀌는 입시」 12월 23일 작성분 4편(V1260) 형식")
class AdmissionsArticles20261223ContractTest {

    private static final Path MIGRATION =
            Path.of("src/main/resources/db/migration/V1260__add_admissions_articles_20261223.sql");

    @Test
    @DisplayName("given V1260 when 글을 나누면 then 17-⑥·17-⑦·18-①·특집-⑤ 4편이 INSERT IGNORE로 들어 있고 한 줄 요약으로 시작한다")
    void articlesAreWellFormed() throws Exception {
        // given
        String sql = Files.readString(MIGRATION);
        // when
        String[] inserts = sql.split("\nINSERT IGNORE INTO admissions_articles");
        // then
        assertThat(inserts).hasSize(5);
        assertThat(inserts[1]).contains("'17-⑥'", "'2026-12-28', 1, 1");
        assertThat(inserts[2]).contains("'17-⑦'", "'2026-12-28', 1, 2");
        assertThat(inserts[3]).contains("'18-①'", "'2026-12-28', 1, 3");
        assertThat(inserts[4]).contains("'특집-⑤'", "'2026-12-23', 1, 4");
        for (int i = 1; i < inserts.length; i++) {
            assertThat(inserts[i]).as("글 " + i).contains("'바뀌는 입시'", "<p><strong>한 줄 요약:</strong>", "<h2>참고한 자료</h2>");
        }
        assertThat(sql).doesNotContain("\\", "<h1>", "**", "&#91;", "[시리즈", "[특집");
    }
}
