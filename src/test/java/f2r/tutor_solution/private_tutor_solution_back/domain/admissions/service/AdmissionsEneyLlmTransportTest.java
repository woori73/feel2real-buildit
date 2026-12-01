package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.config.AdmissionsLlmProperties;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.NewStartLlmCompletion;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("입시상담 — 에네이 CPU llama.cpp 서버 호출과 Meta 대체")
class AdmissionsEneyLlmTransportTest {

    private static AdmissionsLlmProperties props(String primary, String baseUrl) {
        AdmissionsLlmProperties p = new AdmissionsLlmProperties();
        p.setPrimary(primary);
        p.getEney().setBaseUrl(baseUrl);
        return p;
    }

    private static AdmissionsEneyLlmTransport transport(AdmissionsLlmProperties p) {
        return new AdmissionsEneyLlmTransport(p.getEney(), HttpClient.newHttpClient());
    }

    @Test
    @DisplayName("given 정상 응답 when 해석하면 then 답과 에네이 이름을 돌려준다")
    void parses_answer() throws Exception {
        // given
        AdmissionsEneyLlmTransport t = transport(props("eney", "http://x/v1"));
        byte[] body = "{\"choices\":[{\"message\":{\"content\":\"  2028학년도 수능은 11월 18일입니다. \"}}]}"
                .getBytes(StandardCharsets.UTF_8);

        // when
        NewStartLlmCompletion c = t.parse(200, body);

        // then
        assertThat(c.ok()).isTrue();
        assertThat(c.text()).isEqualTo("2028학년도 수능은 11월 18일입니다.");
        assertThat(c.provider()).isEqualTo("eney");
    }

    @Test
    @DisplayName("given 500·빈 답 when 해석하면 then 실패이고 Meta로 넘길 수 있다")
    void failures_are_fallback_eligible() throws Exception {
        // given
        AdmissionsEneyLlmTransport t = transport(props("eney", "http://x/v1"));

        // when
        NewStartLlmCompletion error = t.parse(500, "{}".getBytes(StandardCharsets.UTF_8));
        NewStartLlmCompletion empty = t.parse(200, "{\"choices\":[{\"message\":{\"content\":\"\"}}]}".getBytes(StandardCharsets.UTF_8));

        // then
        assertThat(error.ok()).isFalse();
        assertThat(error.fallbackEligible()).isTrue();
        assertThat(empty.ok()).isFalse();
        assertThat(empty.fallbackEligible()).isTrue();
    }

    @Test
    @DisplayName("given 서버 주소 없음 when 호출하면 then 네트워크 없이 실패(대체 가능)로 끝난다")
    void unconfigured_fails_fast() {
        // given
        AdmissionsEneyLlmTransport t = transport(props("eney", ""));

        // when
        NewStartLlmCompletion c = t.complete("sys", "q", 1000);

        // then
        assertThat(t.configured()).isFalse();
        assertThat(c.ok()).isFalse();
        assertThat(c.fallbackEligible()).isTrue();
    }

    @Test
    @DisplayName("given 요청 본문 when 만들면 then temperature 0과 최대 토큰을 넣는다")
    void request_body_uses_greedy_decoding() throws Exception {
        // given
        AdmissionsEneyLlmTransport t = transport(props("eney", "http://x/v1"));

        // when
        String body = t.requestBody("시스템", "질문");

        // then
        assertThat(body).contains("\"temperature\":0").contains("\"max_tokens\":768").contains("질문");
    }

    @Test
    @DisplayName("given primary=eney와 주소 when 고르면 then 에네이를 쓰고, 주소가 없거나 meta면 쓰지 않는다")
    void uses_eney_only_when_selected_and_configured() {
        // given
        AdmissionsLlmProperties on = props("eney", "http://110.44.53.105:8080/v1");
        AdmissionsLlmProperties noUrl = props("eney", "");
        AdmissionsLlmProperties meta = props("meta", "http://110.44.53.105:8080/v1");

        // when / then
        assertThat(AdmissionsLlmClient.usesEney(on, transport(on))).isTrue();
        assertThat(AdmissionsLlmClient.usesEney(noUrl, transport(noUrl))).isFalse();
        assertThat(AdmissionsLlmClient.usesEney(meta, transport(meta))).isFalse();
    }
}
