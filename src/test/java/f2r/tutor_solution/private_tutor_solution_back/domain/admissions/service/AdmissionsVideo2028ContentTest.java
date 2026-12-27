package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 2028학년도 대입 영상 정리(V1299): 공식 자료와 섞이지 않고, 항목마다 영상 주소·시각·구분 표시가 있어야 한다. */
class AdmissionsVideo2028ContentTest {

    @Test
    @DisplayName("given 영상 정리 마이그레이션 when 항목을 읽으면 then 64건 모두 유튜브 해석이고 영상 주소·시각·구분 표시가 있으며 중복 키가 없다")
    void everyItemIsMarkedAsVideoOpinion() throws Exception {
        // given
        String sql = Files.readString(Path.of("src/main/resources/db/migration/V1299__add_admissions_videos_2028.sql"));

        // when
        var rows = sql.lines().filter(l -> l.startsWith("(2028, FALSE, ")).toList();
        var keys = Pattern.compile("'youtube:([\\w-]{11})-\\d+'").matcher(sql).results().map(m -> m.group()).toList();

        // then
        assertThat(rows).hasSize(64).allSatisfy(r -> assertThat(r)
                .contains("'유튜브 해석'", "'YOUTUBE'", "'ACTIVE'", "https://www.youtube.com/watch?v=")
                .containsPattern("\\d{2}:\\d{2}[^\\[]*\\[(사실|개인 의견|예측)]"));
        assertThat(keys).hasSize(64).doesNotHaveDuplicates();
        assertThat(keys.stream().map(k -> k.substring(9, 20)).distinct()).hasSize(15);
        assertThat(sql).doesNotContain("'OFFICIAL'");
    }

    @Test
    @DisplayName("given 뒤에 받은 보도 영상 1편 when 항목을 읽으면 then 5건이 유튜브 해석이고 기사 근거와 구분 표시가 있다")
    void laterNewsVideoIsMarkedToo() throws Exception {
        // given
        String sql = Files.readString(Path.of("src/main/resources/db/migration/V1300__add_admissions_video_daegu_mbc.sql"));

        // when
        var rows = sql.lines().filter(l -> l.startsWith("(2028, FALSE, ")).toList();

        // then
        assertThat(rows).hasSize(5).allSatisfy(r -> assertThat(r).contains("'YOUTUBE'", "aAmKNg_s1VQ-", "https://")
                .containsPattern("\\[(사실|개인 의견)]"));
    }
}
