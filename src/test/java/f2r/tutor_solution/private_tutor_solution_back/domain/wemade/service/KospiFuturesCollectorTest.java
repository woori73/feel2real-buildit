package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class KospiFuturesCollectorTest {
    private static final LocalDate DAY=LocalDate.of(2026,12,4);
    private final WemadeKisClient kis=mock(WemadeKisClient.class);
    private final FuturesArchive archive=mock(FuturesArchive.class);
    @TempDir Path dir;

    private static JsonNode page(LocalTime from,LocalTime to) {
        var mapper=new ObjectMapper();
        var root=mapper.createObjectNode();
        var rows=root.putArray("output2");
        for(LocalTime t=to;!t.isBefore(from);t=t.minusMinutes(1))
            rows.addObject().put("stck_bsop_date","20261204").put("stck_cntg_hour",t.format(KospiFuturesData.TIME))
                .put("futs_oprc","800").put("futs_hgpr","801").put("futs_lwpr","799").put("futs_prpr","800").put("cntg_vol","3");
        return root;
    }

    @Test
    void 일부만_받은_날은_다시_받아_완성본으로_바꾸고_완성되면_더_부르지_않는다() throws Exception {
        // given 첫 수집은 10시부터만, 다음 수집은 개장부터 온다
        when(kis.isConfigured()).thenReturn(true);
        when(kis.futuresMinutePage(anyString(),anyString(),anyString()))
            .thenReturn(Optional.of(page(LocalTime.of(10,0),LocalTime.of(15,34))))
            .thenReturn(Optional.of(new ObjectMapper().readTree("{\"output2\":[]}")))
            .thenReturn(Optional.of(page(LocalTime.of(8,45),LocalTime.of(15,34))));
        var collector=new KospiFuturesCollector(kis,archive,mock(FuturesPaperBook.class),dir.resolve("f").toString(),"","");
        // when
        collector.collect(DAY);
        int partial=collector.rows(DAY,"bars").size();
        collector.collect(DAY);
        int full=collector.rows(DAY,"bars").size();
        collector.collect(DAY);
        // then
        assertThat(partial).isEqualTo(336);
        assertThat(full).isEqualTo(411);
        verify(kis,times(3)).futuresMinutePage(anyString(),anyString(),anyString());
        verify(archive,times(2)).save(eq(DAY),eq("bars"),eq("A01612"),any());
        assertThat(Files.list(dir.resolve("f"))).hasSize(1);
    }

    @Test
    void 장중에는_끝난_봉만_쓰고_하나라도_비면_쓰지_않는다() throws Exception {
        // given 08:50까지 왔고 08:50 봉은 아직 만들어지는 중이다
        var collector=new KospiFuturesCollector(kis,archive,mock(FuturesPaperBook.class),dir.resolve("f").toString(),"","");
        when(kis.futuresMinutePage(anyString(),anyString(),anyString())).thenReturn(Optional.of(page(LocalTime.of(8,45),LocalTime.of(8,50))));
        // when
        var bars=collector.finished(DAY,"A01612",LocalTime.of(8,50));
        var missing=collector.finished(DAY,"A01612",LocalTime.of(8,53));
        // then
        assertThat(bars).hasSize(5);
        assertThat(bars.getLast().time()).isEqualTo(LocalTime.of(8,49));
        assertThat(missing).isEmpty();
    }
}
