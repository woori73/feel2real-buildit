package f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartKnowledgeItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartKnowledgeItem.KnowledgeStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartKnowledgeItem.SourceType;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.repository.NewstartKnowledgeItemRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;

/**
 * NewstartConsultSummaryIngestService given/when/then 단위 테스트 — 실제 정리본 JSON
 * (docs/newstart/consult/nontaemyeon_consult_summary_2026-12-18.json)을 읽어 REVIEW 적재 계약을 검증한다.
 * repository는 Mockito 메모리 fake.
 */
@DisplayName("비대면 상담 정리본 REVIEW ingest — 원장 기준 8 + 주제 8 + 남은 확인 1 + 상담 28")
class NewstartConsultSummaryIngestServiceTest {

    private static final Path SUMMARY = Paths.get(NewstartConsultSummaryIngestService.DEFAULT_SOURCE);

    private final Map<String, NewstartKnowledgeItem> byKey = new LinkedHashMap<>();
    private final AtomicLong ids = new AtomicLong(1);
    private NewstartKnowledgeItemRepository repository;
    private NewstartConsultSummaryIngestService service;

    @BeforeEach
    void setUp() {
        byKey.clear();
        repository = mock(NewstartKnowledgeItemRepository.class);
        when(repository.findByDedupKey(any())).thenAnswer(
                (Answer<Optional<NewstartKnowledgeItem>>) inv -> Optional.ofNullable(byKey.get(inv.getArgument(0))));
        when(repository.findByTitle(any())).thenAnswer((Answer<Optional<NewstartKnowledgeItem>>) inv ->
                byKey.values().stream().filter(i -> i.getTitle().equals(inv.getArgument(0))).findFirst());
        when(repository.save(any())).thenAnswer((Answer<NewstartKnowledgeItem>) inv -> {
            NewstartKnowledgeItem item = inv.getArgument(0);
            item.setKnowledgeId(ids.getAndIncrement());
            byKey.put(item.getDedupKey(), item);
            return item;
        });
        service = new NewstartConsultSummaryIngestService(repository);
    }

    @Test
    @DisplayName("dryRun이면 저장하지 않고 45건 생성 예정만 센다")
    void dryRunWritesNothing() {
        // given: 빈 DB

        // when
        var report = service.ingest(SUMMARY, true);

        // then
        assertThat(report.errors()).isEmpty();
        assertThat(report.dryRun()).isTrue();
        assertThat(report.planned()).isEqualTo(45);
        assertThat(report.created()).isEqualTo(45);
        assertThat(report.ownerRules()).isEqualTo(8);
        assertThat(report.topics()).isEqualTo(8);
        assertThat(report.openChecks()).isEqualTo(1);
        assertThat(report.consults()).isEqualTo(28);
        assertThat(report.activeCreated()).isZero();
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("실제 적재는 모두 REVIEW이고 출처 종류·태그가 구분된다")
    void ingestCreatesReviewOnlyWithProvenance() {
        // given: 빈 DB

        // when
        var report = service.ingest(SUMMARY, false);

        // then
        assertThat(report.created()).isEqualTo(45);
        assertThat(byKey).hasSize(45);
        assertThat(byKey.values()).allSatisfy(item -> {
            assertThat(item.getStatus()).isEqualTo(KnowledgeStatus.REVIEW);
            assertThat(item.getTitle().length()).isLessThanOrEqualTo(200);
            assertThat(item.getCategory().length()).isLessThanOrEqualTo(50);
            assertThat(item.getAuthority().length()).isLessThanOrEqualTo(50);
            assertThat(item.getDedupKey().length()).isLessThanOrEqualTo(191);
            assertThat(item.getCreatedBy()).isEqualTo("INGESTION_BOT");
        });
        NewstartKnowledgeItem vehicle = byKey.get("CONSULT_SUMMARY:OWNER:1");
        assertThat(vehicle.getSourceType()).isEqualTo(SourceType.OPERATOR_KNOWLEDGE);
        assertThat(vehicle.getSummary()).contains("4천만원 이하는 재산0원");
        assertThat(byKey.get("CONSULT_SUMMARY:OWNER:5").getSummary()).contains("예금에는 공제가 되지 않고");
        assertThat(byKey.get("CONSULT_SUMMARY:TOPIC:1").getTags()).contains("INFERENCE");
        NewstartKnowledgeItem consult7 = byKey.get("CONSULT_SUMMARY:CONSULT:7");
        assertThat(consult7.getSourceType()).isEqualTo(SourceType.CASE);
        assertThat(consult7.getTags()).contains("SINGLE_CASE", "NEEDS_CHECK");
        assertThat(byKey.get("CONSULT_SUMMARY:CONSULT:4").getTags()).doesNotContain("NEEDS_CHECK");
    }

    @Test
    @DisplayName("두 번째 실행은 같은 dedupKey를 모두 건너뛴다(멱등)")
    void secondRunIsIdempotent() {
        // given
        service.ingest(SUMMARY, false);

        // when
        var again = service.ingest(SUMMARY, false);

        // then
        assertThat(again.created()).isZero();
        assertThat(again.skipped()).isEqualTo(45);
        assertThat(byKey).hasSize(45);
    }

    @Test
    @DisplayName("파일이 없으면 저장 없이 오류만 돌려준다")
    void missingFileReportsError() {
        // given
        Path missing = Paths.get("docs", "newstart", "consult", "does-not-exist.json");

        // when
        var report = service.ingest(missing, false);

        // then
        assertThat(report.errors()).hasSize(1);
        assertThat(report.planned()).isZero();
        verify(repository, never()).save(any());
    }
    @Test
    @DisplayName("본문 JSON dryRun도 파일 경로와 같이 45건만 세고 저장하지 않는다")
    void jsonBodyDryRunMatchesFile() throws Exception {
        // given: 저장소 정리본 JSON을 본문 문자열로 받음
        String body = Files.readString(SUMMARY);

        // when
        var report = service.ingestJson(body, NewstartConsultSummaryIngestService.DEFAULT_SOURCE, true);

        // then
        assertThat(report.errors()).isEmpty();
        assertThat(report.dryRun()).isTrue();
        assertThat(report.planned()).isEqualTo(45);
        assertThat(report.created()).isEqualTo(45);
        assertThat(report.activeCreated()).isZero();
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("본문 JSON 실제 적재도 45건 모두 REVIEW, 출처 표시는 저장소 경로")
    void jsonBodyIngestCreatesReview() throws Exception {
        // given
        String body = Files.readString(SUMMARY);

        // when
        var report = service.ingestJson(body, NewstartConsultSummaryIngestService.DEFAULT_SOURCE, false);

        // then
        assertThat(report.created()).isEqualTo(45);
        assertThat(byKey.values()).allSatisfy(item -> {
            assertThat(item.getStatus()).isEqualTo(KnowledgeStatus.REVIEW);
            assertThat(item.getSourceUrl()).isEqualTo(NewstartConsultSummaryIngestService.DEFAULT_SOURCE);
        });
    }

    @Test
    @DisplayName("본문이 깨졌거나 정리본 모양이 아니면 저장 없이 오류만 돌려준다")
    void badJsonBodyReportsError() {
        // given
        String broken = "{\"ownerRules\": [";
        String wrongShape = "{\"hello\": 1}";

        // when
        var brokenReport = service.ingestJson(broken, "x", false);
        var shapeReport = service.ingestJson(wrongShape, "x", false);

        // then
        assertThat(brokenReport.errors()).hasSize(1);
        assertThat(brokenReport.planned()).isZero();
        assertThat(shapeReport.errors()).hasSize(1);
        assertThat(shapeReport.planned()).isZero();
        verify(repository, never()).save(any());
    }
}
