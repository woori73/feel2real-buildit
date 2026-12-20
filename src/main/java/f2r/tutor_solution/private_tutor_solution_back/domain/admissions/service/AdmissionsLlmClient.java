package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.config.AdmissionsLlmProperties;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.MetaMuseSparkLlmTransport;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.NewStartLlmCompletion;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.NewStartLlmTransport;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.NvidiaNimLlmTransport;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.WikiRouterLlmTransport;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.ClaudeHaikuLlmTransport;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.OpenAiLunaLlmTransport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 입시상담 가이드 전용 LLM 클라이언트.
 *
 * <p>지피지기의 {@code NewStartLlmClient}와 동일한 호출 계약을 따른다:
 * 정상 경로 primary 1회, 기술적 실패 시에만 fallback 1회. 그 이상 재시도 없음.
 *
 * <p>transport 빈(WikiRouter/Meta/NVIDIA/OpenAI Luna)은 NewStart와 공유한다 (인프라 재사용).
 * fallback은 OpenAI Luna다(2026-12-17부터 중국 모델을 쓰지 않는다).
 * primary 선택만 {@code app.admissions.llm.primary} 설정으로 분리한다.
 * NewStart 운영 코드는 변경하지 않는다.
 *
 * <p>retrieval은 여기서 하지 않는다 — 근거 조립은 호출 전 {@code AdmissionsResearchService}가 1회만 수행한다.
 */
@Component
public class AdmissionsLlmClient {

    private static final Logger log = LoggerFactory.getLogger(AdmissionsLlmClient.class);

    private final NewStartLlmTransport primary;
    private final NewStartLlmTransport fallback;

    /** 테스트·수동 조립용. */
    public AdmissionsLlmClient(NewStartLlmTransport primary, NewStartLlmTransport fallback) {
        this.primary = primary;
        this.fallback = fallback;
    }

    /** Spring 조립: primary는 입시상담 설정으로 선택하고 선택되지 않은 transport는 보존된다. */
    @Autowired
    public AdmissionsLlmClient(
            AdmissionsLlmProperties properties,
            WikiRouterLlmTransport wikiRouter,
            NvidiaNimLlmTransport nvidia,
            MetaMuseSparkLlmTransport metaMuseSpark,
            OpenAiLunaLlmTransport luna,
            AdmissionsEneyLlmTransport eney,
            ClaudeHaikuLlmTransport haiku) {
        // 원장 지시(2026-12-20): 입시상담 답은 Claude 하이쿠가 먼저, 실패·거절이면 GPT. 하이쿠를 못 쓰면(Claude 꺼짐) 기존 선택 그대로.
        this(haiku != null && haiku.available() ? haiku : eneyOrSelected(properties, wikiRouter, nvidia, metaMuseSpark, luna, eney),
                haiku != null && haiku.available() ? luna : usesEney(properties, eney) ? metaMuseSpark : luna);
        log.info("admissions llm primary={} fallback={}", this.primary.name(), this.fallback.name());
    }

    /** primary=eney이고 서버 주소가 있으면 에네이 → 실패·지연 시 Meta. 아니면 기존 선택 그대로. */
    static boolean usesEney(AdmissionsLlmProperties properties, AdmissionsEneyLlmTransport eney) {
        return properties != null && eney != null && eney.configured()
                && "eney".equalsIgnoreCase(properties.getPrimary() == null ? "" : properties.getPrimary().trim());
    }

    private static NewStartLlmTransport eneyOrSelected(AdmissionsLlmProperties properties, NewStartLlmTransport wikiRouter,
            NewStartLlmTransport nvidia, NewStartLlmTransport metaMuseSpark, NewStartLlmTransport luna,
            AdmissionsEneyLlmTransport eney) {
        if (usesEney(properties, eney)) {
            return eney;
        }
        String configured = properties == null ? null : properties.getPrimary();
        if ("eney".equalsIgnoreCase(configured == null ? "" : configured.trim())) {
            configured = "meta";  // 주소가 없으면 기존 기본값(Meta)으로
        }
        return selectPrimary(configured, wikiRouter, nvidia, metaMuseSpark, luna);
    }

    static NewStartLlmTransport selectPrimary(String configured, NewStartLlmTransport wikiRouter,
                                             NewStartLlmTransport nvidia, NewStartLlmTransport metaMuseSpark) {
        String value = configured == null ? "" : configured.trim();
        if ("meta".equalsIgnoreCase(value) && metaMuseSpark != null) {
            return metaMuseSpark;
        }
        return "nvidia".equalsIgnoreCase(value) ? nvidia : wikiRouter;
    }

    static NewStartLlmTransport selectPrimary(String configured, NewStartLlmTransport wikiRouter,
      NewStartLlmTransport nvidia, NewStartLlmTransport metaMuseSpark, NewStartLlmTransport luna) {
    if ("openai".equalsIgnoreCase(configured == null ? "" : configured.trim())) return luna;
    return selectPrimary(configured, wikiRouter, nvidia, metaMuseSpark);
  }

  public NewStartLlmCompletion complete(String systemPrompt, String prompt, int maxOutputChars) {
        long tPrimary = System.nanoTime();
        NewStartLlmCompletion first = primary.complete(systemPrompt, prompt, maxOutputChars);
        if (first.ok()) {
            log.info("admissions llm attempts=1 fallbackUsed=false primaryMs={} model={}",
                    ms(System.nanoTime() - tPrimary), first.model());
            return cap(first, maxOutputChars);
        }
        if (!first.fallbackEligible()) {
            log.info("admissions llm attempts=1 fallbackUsed=false nonRetryablePrimaryFailure primaryMs={}",
                    ms(System.nanoTime() - tPrimary));
            return first;
        }
        long tFallback = System.nanoTime();
        NewStartLlmCompletion second = fallback.complete(systemPrompt, prompt, maxOutputChars);
        log.info("admissions llm attempts=2 fallbackUsed=true primaryMs={} fallbackMs={} fallbackOk={} model={}",
                ms(tFallback - tPrimary), ms(System.nanoTime() - tFallback), second.ok(), second.model());
        if (second.ok()) {
            return cap(second, maxOutputChars);
        }
        return second;
    }

    /** 답변 출력 상한. */
    private static NewStartLlmCompletion cap(NewStartLlmCompletion completion, int maxOutputChars) {
        if (maxOutputChars <= 0 || completion.text().length() <= maxOutputChars) {
            return completion;
        }
        return NewStartLlmCompletion.success(
                completion.text().substring(0, maxOutputChars), completion.provider(), completion.model());
    }

    private static long ms(long nanos) {
        return Math.round(nanos / 1_000_000.0);
    }
}
