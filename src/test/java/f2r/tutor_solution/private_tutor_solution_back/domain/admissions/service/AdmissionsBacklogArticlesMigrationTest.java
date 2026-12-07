package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("「바뀌는 입시」 밀린 글 33편(V1169)")
class AdmissionsBacklogArticlesMigrationTest {

    private static final Path MIGRATION =
            Path.of("src/main/resources/db/migration/V1169__add_admissions_backlog_articles_20261207.sql");

    @Test
    @DisplayName("given V1169 when 글을 나누면 then 7-④~11-⑥ 33편이 INSERT IGNORE로 회차 중복 없이 들어 있다")
    void thirtyThreeArticlesAreIdempotentInserts() throws Exception {
        // given
        String sql = Files.readString(MIGRATION);
        // when
        String[] inserts = sql.split("INSERT IGNORE INTO admissions_articles");
        Matcher m = Pattern.compile("\\n  '바뀌는 입시', '([0-9]+-.)', ").matcher(sql);
        List<String> episodes = new ArrayList<>();
        while (m.find()) {
            episodes.add(m.group(1));
        }
        // then
        assertThat(inserts).hasSize(34);
        assertThat(sql).doesNotContain("INSERT INTO admissions_articles");
        assertThat(episodes).hasSize(33).doesNotHaveDuplicates();
        assertThat(episodes.get(0)).isEqualTo("7-④");
        assertThat(episodes.get(32)).isEqualTo("11-⑥");
    }

    @Test
    @DisplayName("given V1169 when 게시일·순서를 읽으면 then 12월 3일부터 13일까지 하루 3편, 순서는 1~3이다")
    void threeArticlesPerDayFromDecember3To13() throws Exception {
        // given
        String sql = Files.readString(MIGRATION);
        // when
        Matcher m = Pattern.compile("\\n  '(2026-12-[0-9]{2})', 1, ([0-9])\\n\\);").matcher(sql);
        List<String> slots = new ArrayList<>();
        while (m.find()) {
            slots.add(m.group(1) + "#" + m.group(2));
        }
        // then
        assertThat(slots).hasSize(33);
        Set<String> unique = new HashSet<>(slots);
        assertThat(unique).hasSize(33);
        assertThat(slots.get(0)).isEqualTo("2026-12-03#1");
        assertThat(slots.get(32)).isEqualTo("2026-12-13#3");
        assertThat(slots).allMatch(s -> s.endsWith("#1") || s.endsWith("#2") || s.endsWith("#3"));
    }

    @Test
    @DisplayName("given V1169 본문 when 허용 태그로 정리하면 then 내용이 바뀌지 않고, 글마다 한 줄 요약·'예비 고1이 지금 알아 둘 것'·'참고한 자료'가 있다")
    void bodiesUseOnlyAllowedTags() throws Exception {
        // given
        String sql = Files.readString(MIGRATION);
        Matcher m = Pattern.compile("\\n  '(<p>.*?)',\\n  '2026-12-", Pattern.DOTALL).matcher(sql);
        int bodies = 0;
        while (m.find()) {
            String body = m.group(1).replace("''", "'");
            // when
            String cleaned = Jsoup.clean(body, AdmissionsArticleService.SAFELIST);
            // then
            assertThat(Jsoup.parseBodyFragment(cleaned).text()).isEqualTo(Jsoup.parseBodyFragment(body).text());
            assertThat(body).startsWith("<p><strong>한 줄 요약:</strong>")
                    .contains("<h2>예비 고1이 지금 알아 둘 것</h2>", "<h2>참고한 자료</h2>")
                    .doesNotContain("<h1>", "\\~", "&amp;#", "**", "사실일까", "확인 필요", "(공식)", "(분석)", "(논쟁)");
            bodies++;
        }
        assertThat(bodies).isEqualTo(33);
    }
}
