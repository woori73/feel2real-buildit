package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.entity.WemadeGapFactor;
import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.repository.WemadeGapFactorRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.repository.WemadePriceEventRepository;
import java.io.InputStream;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class WemadeGapSeedServiceTest {
  final WemadeGapFactorRepository factors = mock(WemadeGapFactorRepository.class);
  final WemadeGapSeedService service =
      new WemadeGapSeedService(factors, mock(WemadePriceEventRepository.class), new ObjectMapper());

  private Map<String, Object> row(String key, int hyp, String name, String basis, String hash) {
    Map<String, Object> r = new HashMap<>();
    r.put("factor_key", key);
    r.put("hypothesis_no", hyp);
    r.put("name_ko", name);
    r.put("basis", basis);
    r.put("grade", "A");
    r.put("as_of_date", "2026-12-28");
    r.put("content_hash", hash);
    return r;
  }

  @Test
  void givenExistingKeyWithNewContent_whenUpsert_thenUpdatesSameRow() {
    // given
    var old = WemadeGapFactor.builder().id(5L).factorKey("deal_close_risk").hypothesisNo(3)
        .nameKo("옛 제목").basis("옛 근거").contentHash("old").build();
    when(factors.findByFactorKey("deal_close_risk")).thenReturn(Optional.of(old));
    // when
    int n = service.upsertGapFactors(List.of(row("deal_close_risk", 5, "새 제목", "새 근거", "new")));
    // then
    assertThat(n).isEqualTo(1);
    verify(factors).save(old);
    assertThat(old.getId()).isEqualTo(5L);
    assertThat(old.getHypothesisNo()).isEqualTo(5);
    assertThat(old.getNameKo()).isEqualTo("새 제목");
    assertThat(old.getContentHash()).isEqualTo("new");
  }

  @Test
  void givenNewKey_whenUpsert_thenInserts() {
    // given
    when(factors.findByFactorKey("no_tender_offer")).thenReturn(Optional.empty());
    when(factors.existsByContentHash("h1")).thenReturn(false);
    // when
    int n = service.upsertGapFactors(List.of(row("no_tender_offer", 2, "공개매수 의무 없음", "근거", "h1")));
    // then
    assertThat(n).isEqualTo(1);
    verify(factors).save(argThat(f -> "no_tender_offer".equals(f.getFactorKey()) && f.getHypothesisNo() == 2));
  }

  @Test
  void givenSameContent_whenUpsert_thenSkips() {
    // given
    var same = WemadeGapFactor.builder().factorKey("k").hypothesisNo(1).nameKo("제목").basis("근거").contentHash("h").build();
    when(factors.findByFactorKey("k")).thenReturn(Optional.of(same));
    // when
    int n = service.upsertGapFactors(List.of(row("k", 1, "제목", "근거", "h")));
    // then
    assertThat(n).isZero();
    verify(factors, never()).save(any());
  }

  @Test
  void givenSeedFile_whenRead_thenEveryHypothesisHasFactorsAndKeysAreUnique() throws Exception {
    // given
    List<Map<String, Object>> rows;
    try (InputStream in = new ClassPathResource("wemade/seed/gap_factors.json").getInputStream()) {
      rows = new ObjectMapper().readValue(in, new TypeReference<>() {});
    }
    // when
    Set<String> keys = new HashSet<>();
    Set<Integer> hyps = new TreeSet<>();
    for (var r : rows) {
      keys.add((String) r.get("factor_key"));
      hyps.add(((Number) r.get("hypothesis_no")).intValue());
      assertThat(((String) r.get("basis")).length()).isLessThanOrEqualTo(2000);
    }
    // then
    assertThat(keys).hasSize(rows.size());
    assertThat(hyps).contains(1, 2, 3, 4, 5, 6);
  }
}
