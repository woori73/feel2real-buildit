package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 입시상담 가이드 LLM 설정. {@code app.admissions.llm.primary}로 primary를 고른다:
 * {@code wiki-router}(보존), {@code meta}(기본, Meta Muse Spark DIRECT), {@code nvidia}(NVIDIA NIM, 보존),
 * {@code eney}(에네이 CPU의 llama.cpp 서버, 실험 — 실패·지연 시 Meta로 넘어간다).
 *
 * <p>transport 빈은 NewStart 지피지기와 공유한다 (인프라 재사용).
 * primary 선택만 입시상담 전용 설정으로 분리한다.
 * 키는 환경변수 주입만 허용하고 응답·로그에 출력하지 않는다.
 */
@Component
@ConfigurationProperties(prefix = "app.admissions.llm")
public class AdmissionsLlmProperties {

    /**
     * 입시상담 LLM primary. {@code wiki-router}(보존),
     * {@code meta}(기본, Meta Muse Spark DIRECT),
     * {@code nvidia}(NVIDIA NIM Nemotron, 보존).
     */
    private String primary = "meta";

    public String getPrimary() {
        return primary;
    }

    public void setPrimary(String value) {
        primary = value;
    }

    private final Eney eney = new Eney();

    public Eney getEney() {
        return eney;
    }

    /**
     * 에네이 CPU llama.cpp 서버(OpenAI 호환, 오프라인 연구용). base-url이 비어 있으면 쓰지 않는다(기본 꺼짐).
     * model은 서버가 올린 모델 이름표일 뿐이다. 운영에서 중국 모델을 쓰지 않으므로(2026-12-17) 켤 때 비중국 모델을 올린다.
     */
    public static class Eney {
        private String baseUrl = "";
        private String model = "eney-local";
        private int maxTokens = 768;
        private int timeoutSeconds = 60;

        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String value) { baseUrl = value; }
        public String getModel() { return model; }
        public void setModel(String value) { model = value; }
        public int getMaxTokens() { return maxTokens; }
        public void setMaxTokens(int value) { maxTokens = value; }
        public int getTimeoutSeconds() { return timeoutSeconds; }
        public void setTimeoutSeconds(int value) { timeoutSeconds = value; }
    }
}
