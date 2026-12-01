package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.config.AdmissionsLlmProperties;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.NewStartLlmCompletion;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.NewStartLlmTransport;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 에네이 CPU 서버의 llama.cpp(OpenAI 호환 /chat/completions) 호출 — 입시상담 실험용 primary.
 *
 * <p>연결 실패·timeout·비정상 응답·빈 답은 모두 fallback 대상으로 돌려, 호출자가 Meta로 한 번 넘긴다.
 * 탐욕 디코딩(temperature 0)으로 평가와 같은 조건을 쓴다.
 */
@Component
public class AdmissionsEneyLlmTransport implements NewStartLlmTransport {

    static final String GENERIC_ERROR = "AI 서비스 연결에 실패했습니다. 잠시 후 다시 시도해 주세요.";

    private final AdmissionsLlmProperties.Eney config;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** 생성자가 둘이라 Spring이 고를 생성자를 명시한다(없으면 기본 생성자를 찾다 NoSuchMethodException). */
    @Autowired
    public AdmissionsEneyLlmTransport(AdmissionsLlmProperties properties) {
        this(properties.getEney(), HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
    }

    AdmissionsEneyLlmTransport(AdmissionsLlmProperties.Eney config, HttpClient httpClient) {
        this.config = config;
        this.httpClient = httpClient;
    }

    public boolean configured() {
        return config.getBaseUrl() != null && !config.getBaseUrl().isBlank();
    }

    @Override
    public String name() {
        return "eney";
    }

    @Override
    public NewStartLlmCompletion complete(String systemPrompt, String prompt, int maxOutputChars) {
        if (!configured()) {
            return NewStartLlmCompletion.failed(GENERIC_ERROR, true);
        }
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(trimSlash(config.getBaseUrl()) + "/chat/completions"))
                    .timeout(Duration.ofSeconds(config.getTimeoutSeconds()))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody(systemPrompt, prompt), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            return parse(response.statusCode(), response.body());
        } catch (IOException | IllegalArgumentException exception) {
            return NewStartLlmCompletion.failed(GENERIC_ERROR, true);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return NewStartLlmCompletion.failed(GENERIC_ERROR, true);
        }
    }

    String requestBody(String systemPrompt, String prompt) throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", config.getModel());
        body.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt == null || systemPrompt.isBlank() ? " " : systemPrompt),
                Map.of("role", "user", "content", prompt)));
        body.put("temperature", 0);
        body.put("max_tokens", config.getMaxTokens());
        return objectMapper.writeValueAsString(body);
    }

    NewStartLlmCompletion parse(int status, byte[] body) throws IOException {
        if (status != 200) {
            return NewStartLlmCompletion.failed(GENERIC_ERROR, true);
        }
        JsonNode choices = objectMapper.readTree(body).path("choices");
        if (!choices.isArray() || choices.isEmpty()) {
            return NewStartLlmCompletion.failed(GENERIC_ERROR, true);
        }
        String content = choices.get(0).path("message").path("content").asText("");
        if (content.isBlank()) {
            return NewStartLlmCompletion.failed(GENERIC_ERROR, true);
        }
        return NewStartLlmCompletion.success(content.strip(), name(), config.getModel());
    }

    private static String trimSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
