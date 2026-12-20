package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.NewStartLlmTransport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * AdmissionsLlmClient primary 선택 단위 테스트.
 * given/when/then 구조.
 */
class AdmissionsLlmClientTest {

    private NewStartLlmTransport mockTransport(String name) {
        NewStartLlmTransport t = mock(NewStartLlmTransport.class);
        when(t.name()).thenReturn(name);
        return t;
    }

    @Test
    @DisplayName("primary 선택 — 기본값은 wiki-router")
    void selectPrimary_defaultIsWikiRouter() {
        // given
        var wiki = mockTransport("wiki-router");
        var nvidia = mockTransport("nvidia");
        var meta = mockTransport("meta");

        // when
        var selected = AdmissionsLlmClient.selectPrimary(null, wiki, nvidia, meta);

        // then
        assertEquals("wiki-router", selected.name());
    }

    @Test
    @DisplayName("primary 선택 — meta 지정 시 Meta Muse Spark")
    void selectPrimary_metaSelectsMeta() {
        // given
        var wiki = mockTransport("wiki-router");
        var nvidia = mockTransport("nvidia");
        var meta = mockTransport("meta");

        // when
        var selected = AdmissionsLlmClient.selectPrimary("meta", wiki, nvidia, meta);

        // then
        assertEquals("meta", selected.name());
    }

    @Test
    @DisplayName("primary 선택 — nvidia 지정 시 NVIDIA NIM")
    void selectPrimary_nvidiaSelectsNvidia() {
        // given
        var wiki = mockTransport("wiki-router");
        var nvidia = mockTransport("nvidia");
        var meta = mockTransport("meta");

        // when
        var selected = AdmissionsLlmClient.selectPrimary("nvidia", wiki, nvidia, meta);

        // then
        assertEquals("nvidia", selected.name());
    }

    @Test
    @DisplayName("primary 선택 — 알 수 없는 값은 wiki-router로 폴백")
    void selectPrimary_unknownFallsBackToWikiRouter() {
        // given
        var wiki = mockTransport("wiki-router");
        var nvidia = mockTransport("nvidia");
        var meta = mockTransport("meta");

        // when
        var selected = AdmissionsLlmClient.selectPrimary("unknown-value", wiki, nvidia, meta);

        // then
        assertEquals("wiki-router", selected.name());
    }
  @org.junit.jupiter.api.Test
  void givenOpenAiPrimary_whenSelected_thenLunaIsUsed() {
    NewStartLlmTransport luna = org.mockito.Mockito.mock(NewStartLlmTransport.class);
    org.junit.jupiter.api.Assertions.assertSame(luna,
        AdmissionsLlmClient.selectPrimary("openai", null, null, null, luna));
  }

    @Test
    @DisplayName("Spring 조립 — primary(meta)가 기술적으로 실패하면 fallback은 OpenAI Luna다")
    void springConstructor_fallbackIsOpenAiLuna() {
        // given
        var properties = new f2r.tutor_solution.private_tutor_solution_back.domain.admissions.config.AdmissionsLlmProperties();
        properties.setPrimary("meta");
        var meta = mock(f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.MetaMuseSparkLlmTransport.class);
        var luna = mock(f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.OpenAiLunaLlmTransport.class);
        when(meta.name()).thenReturn("meta");
        when(luna.name()).thenReturn("openai-luna");
        when(meta.complete("s", "u", 100)).thenReturn(
                f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.NewStartLlmCompletion.failed("x", true));
        when(luna.complete("s", "u", 100)).thenReturn(
                f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.NewStartLlmCompletion.success("ok", "openai-luna", "gpt-6-luna"));
        var client = new AdmissionsLlmClient(properties,
                mock(f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.WikiRouterLlmTransport.class),
                mock(f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.NvidiaNimLlmTransport.class),
                meta, luna, null, null);

        // when
        var result = client.complete("s", "u", 100);

        // then
        assertEquals("gpt-6-luna", result.model());
    }

    @Test
    @DisplayName("Spring 조립 — 하이쿠를 쓸 수 있으면 하이쿠가 먼저 답하고, 실패하면 GPT가 답한다")
    void springConstructor_haikuFirstThenLuna() {
        // given
        var properties = new f2r.tutor_solution.private_tutor_solution_back.domain.admissions.config.AdmissionsLlmProperties();
        properties.setPrimary("meta");
        var haiku = mock(f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.ClaudeHaikuLlmTransport.class);
        var luna = mock(f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.OpenAiLunaLlmTransport.class);
        when(haiku.available()).thenReturn(true);
        when(haiku.name()).thenReturn("claude-haiku");
        when(luna.name()).thenReturn("openai-luna");
        when(haiku.complete("s", "u", 100)).thenReturn(
                f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.NewStartLlmCompletion.success("ok", "claude-haiku", "claude-haiku-5-5"));
        when(haiku.complete("s", "x", 100)).thenReturn(
                f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.NewStartLlmCompletion.failed("x", true));
        when(luna.complete("s", "x", 100)).thenReturn(
                f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.NewStartLlmCompletion.success("ok", "openai-luna", "gpt-6-luna"));
        var client = new AdmissionsLlmClient(properties,
                mock(f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.WikiRouterLlmTransport.class),
                mock(f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.NvidiaNimLlmTransport.class),
                mock(f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.MetaMuseSparkLlmTransport.class), luna, null, haiku);

        // when
        var first = client.complete("s", "u", 100);
        var backup = client.complete("s", "x", 100);

        // then
        assertEquals("claude-haiku-5-5", first.model());
        assertEquals("gpt-6-luna", backup.model());
    }
}
