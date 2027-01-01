package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletResponse;

class FuturesPageTest {
    @TempDir Path dir;

    @Test
    void 한_해_분봉을_압축해_주고_나눠_받아도_같은_바이트다() throws Exception {
        // given 2025년 하루치가 저장돼 있다
        Path data=dir.resolve("f");
        var collector=new KospiFuturesCollector(mock(WemadeKisClient.class),mock(FuturesArchive.class),mock(FuturesPaperBook.class),data.toString(),"","");
        collector.rows(java.time.LocalDate.of(2025,6,2),"bars");
        Files.writeString(data.resolve("2025-06-02-101W06-bars.csv"),"date_kst,exchange_hhmmss,open,high,low,close,volume\n2025-06-02,084500,350,351,349,350,7\n");
        var page=new FuturesPage(collector,null,mock(FuturesPaperBook.class),null,null,null,null,null,null);
        // when 두 번 받는다
        var first=new MockHttpServletResponse();
        var again=new MockHttpServletResponse();
        page.bars(2025,first);
        page.bars(2025,again);
        // then
        String csv=new String(new GZIPInputStream(new ByteArrayInputStream(first.getContentAsByteArray())).readAllBytes(),StandardCharsets.UTF_8);
        assertThat(csv).contains("101W06,2025-06-02,084500,350,351,349,350,7");
        assertThat(first.getContentType()).isEqualTo("application/gzip");
        assertThat(again.getContentAsByteArray()).isEqualTo(first.getContentAsByteArray());
    }

    @Test
    void 수집_현황과_가상_기록을_함께_준다() throws Exception {
        // given
        var paper=mock(FuturesPaperBook.class);
        when(paper.totals()).thenReturn(List.of());
        var collector=new KospiFuturesCollector(mock(WemadeKisClient.class),mock(FuturesArchive.class),paper,dir.resolve("g").toString(),"","");
        // when
        var got=new FuturesPage(collector,null,paper,mock(FuturesAuto.class),mock(OptionBoards.class),mock(FuturesTicks.class),mock(InvestorFlows.class),null,null).state("2025-06");
        // then
        assertThat(got).containsKeys("days","paper","recent","auto","options","ticks");
        assertThat((List<?>)got.get("days")).hasSize(21);
    }
}
