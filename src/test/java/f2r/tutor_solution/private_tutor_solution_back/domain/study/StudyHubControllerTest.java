package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

class StudyHubControllerTest {
    @Test
    void listsCatalogAndLoadsInitialExercise() throws Exception {
        var hub = new StudyHubController(new StudyCatalog(JsonMapper.builder().build()));
        var model = new ExtendedModelMap();
        assertEquals("public/study/index", hub.index(model));
        assertEquals("public/study/guide", hub.topic("apgujeong-m2", model));
        assertEquals("public/study/archive", hub.archive(model));
        assertEquals(300, model.get("count"));
        assertEquals("public/study/detail", hub.topic("ms-en-relative", model));
        assertEquals("public/study/detail", hub.daily("ms-en-relative", "2026-11-24", model));
        assertEquals("/study/ms-en-relative/2026-11-24", model.get("canonical"));
        assertThrows(ResponseStatusException.class, () -> hub.topic("missing-topic", model));
        assertThrows(ResponseStatusException.class, () -> hub.daily("ms-en-relative", "1900-01-01", model));
    }

    @Test
    void 고3_국어_견본은_주제_목록이_아니라_견본_화면을_연다() throws Exception {
        // given
        var hub = new StudyHubController(new StudyCatalog(JsonMapper.builder().build()));
        // when
        String view = hub.highKoreanSamples();
        // then
        assertEquals("public/study/high_korean", view);
    }
}
