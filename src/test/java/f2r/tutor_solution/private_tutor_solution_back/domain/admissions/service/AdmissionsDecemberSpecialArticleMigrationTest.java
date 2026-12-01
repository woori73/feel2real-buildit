package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("「바뀌는 입시」 [특집-②] 12월 대입 소식(V1149)")
class AdmissionsDecemberSpecialArticleMigrationTest {

    private static final Path MIGRATION =
            Path.of("src/main/resources/db/migration/V1149__add_admissions_december_special_20261201.sql");

    @Test
    @DisplayName("given V1149 when 글을 나누면 then 특집-② 한 편이 INSERT IGNORE로 2026-12-01 게시일에 들어 있다")
    void specialArticleIsIdempotentInsert() throws Exception {
        // given
        String sql = Files.readString(MIGRATION);
        // when
        String[] inserts = sql.split("INSERT IGNORE INTO admissions_articles");
        // then
        assertThat(inserts).hasSize(2);
        assertThat(sql).doesNotContain("INSERT INTO admissions_articles");
        assertThat(inserts[1]).contains("'바뀌는 입시', '특집-②'",
                "'12월 대입 소식, 수능 정답 확정부터 원서접수 장애 대책까지'", "'2026-12-01', 1, 4");
    }

    @Test
    @DisplayName("given V1149 본문 when 허용 태그로 정리하면 then 내용이 바뀌지 않고, '예비 고1이 지금 알아 둘 것'과 '참고한 자료'가 있다")
    void bodyUsesOnlyAllowedTags() throws Exception {
        // given
        String sql = Files.readString(MIGRATION);
        Matcher m = Pattern.compile("\\n  '(<p>.*?)',\\n  '2026-12-01'", Pattern.DOTALL).matcher(sql);
        assertThat(m.find()).isTrue();
        String body = m.group(1).replace("''", "'");
        // when
        String cleaned = Jsoup.clean(body, AdmissionsArticleService.SAFELIST);
        // then
        assertThat(Jsoup.parseBodyFragment(cleaned).text()).isEqualTo(Jsoup.parseBodyFragment(body).text());
        assertThat(body).contains("<h2>예비 고1이 지금 알아 둘 것</h2>", "<h2>참고한 자료</h2>")
                .doesNotContain("<h1>", "사실일까", "확인 필요", "(공식)", "(분석)", "(논쟁)");
    }
}
