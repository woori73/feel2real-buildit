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

    @Test
    void 한_번에_다_오지_않는_긴_시간은_앞쪽을_더_받아_잇고_받아_둔_것은_다시_받지_않는다() {
        // given 한 묶음에 100분까지만 온다
        var kis=mock(WemadeKisClient.class);
        var collector=new KospiFuturesCollector(kis,mock(FuturesArchive.class),mock(FuturesPaperBook.class),dir.resolve("g").toString(),"","");
        when(kis.futuresMinutePage(anyString(),anyString(),anyString())).thenAnswer(x->{
            LocalTime to=LocalTime.parse(x.getArgument(2),java.time.format.DateTimeFormatter.ofPattern("HHmmss"));
            LocalTime from=to.minusMinutes(99);
            return Optional.of(page(from.isBefore(LocalTime.of(8,45))?LocalTime.of(8,45):from,to));
        });
        // when 네 시간치를 받고, 5분 뒤 다시 받는다
        var bars=collector.finished(DAY,"A01612",LocalTime.of(12,45));
        int calls=org.mockito.Mockito.mockingDetails(kis).getInvocations().size();
        var next=collector.finished(DAY,"A01612",LocalTime.of(12,50));
        // then
        assertThat(bars).hasSize(240);
        assertThat(bars.getFirst().time()).isEqualTo(LocalTime.of(8,45));
        assertThat(next).hasSize(245);
        assertThat(org.mockito.Mockito.mockingDetails(kis).getInvocations().size()).isEqualTo(calls+1);
        // 방금 봉이 아직 안 왔으면 한 번만 물어보고 만다
        org.mockito.Mockito.doReturn(Optional.of(page(LocalTime.of(11,20),LocalTime.of(12,53)))).when(kis).futuresMinutePage(anyString(),anyString(),anyString());
        assertThat(collector.finished(DAY,"A01612",LocalTime.of(12,55))).isEmpty();
        assertThat(org.mockito.Mockito.mockingDetails(kis).getInvocations().size()).isEqualTo(calls+2);
    }

    @Test
    void 차트는_지난_거래일과_오늘_지금까지를_잇고_방금_봉이_안_왔으면_받은_데까지_준다() throws Exception {
        // given 전날 봉 두 개가 저장돼 있고, 오늘은 08:55까지만 온다
        var kis=mock(WemadeKisClient.class);
        when(kis.isConfigured()).thenReturn(true);
        when(kis.futuresMinutePage(anyString(),anyString(),anyString())).thenReturn(Optional.of(page(LocalTime.of(8,45),LocalTime.of(8,55))));
        var collector=new KospiFuturesCollector(kis,mock(FuturesArchive.class),mock(FuturesPaperBook.class),dir.resolve("h").toString(),"","");
        LocalDate before=DAY.minusDays(1);
        while(collector.code(before)==null)before=before.minusDays(1);
        collector.rows(before,"bars");
        java.nio.file.Files.writeString(dir.resolve("h").resolve(before+"-"+collector.code(before)+"-bars.csv"),
            "date_kst,exchange_hhmmss,open,high,low,close,volume\n"+before+",084500,350,351,349,350,7\n"+before+",084600,350,352,350,351,7\n");
        // when 08:57에 본다
        var chart=collector.chart(DAY.atTime(8,57,20),8);
        // then
        assertThat(chart.live()).isTrue();
        assertThat(chart.days()).hasSize(2);
        assertThat(chart.days().getFirst().bars().get(1)).containsExactly(1,350,352,350,351,7);
        assertThat(chart.days().getLast().date()).isEqualTo(DAY);
        assertThat(chart.days().getLast().bars()).hasSize(11);
    }

    @Test
    void 차트는_월물이_바뀐_앞날도_이어_붙인다() throws Exception {
        // given 월물이 바뀌기 전날과 바뀐 날의 봉이 저장돼 있다
        var kis=mock(WemadeKisClient.class);
        var collector=new KospiFuturesCollector(kis,mock(FuturesArchive.class),mock(FuturesPaperBook.class),dir.resolve("r").toString(),"","");
        LocalDate old=LocalDate.of(2026,12,10),fresh=LocalDate.of(2026,12,11);
        assertThat(collector.code(old)).isNotEqualTo(collector.code(fresh));
        collector.rows(old,"bars");
        for(LocalDate d:java.util.List.of(old,fresh))java.nio.file.Files.writeString(dir.resolve("r").resolve(d+"-"+collector.code(d)+"-bars.csv"),
            "date_kst,exchange_hhmmss,open,high,low,close,volume\n"+d+",084500,350,351,349,350,7\n"+d+",084600,350,352,350,351,7\n");
        // when
        var both=collector.chart(LocalDate.of(2026,12,12).atTime(10,0),30);
        var one=collector.chart(LocalDate.of(2026,12,12).atTime(10,0),1);
        // then
        assertThat(both.days()).extracting(KospiFuturesCollector.ChartDay::date).containsExactly(old,fresh);
        assertThat(one.days()).extracting(KospiFuturesCollector.ChartDay::date).containsExactly(fresh);
    }

    @Test
    void 마감_동시호가는_하루의_마지막_봉에_들어가도록_앞_분에_붙인다() {
        // given 15:34까지 이어지고 15:45에 마감가가 하나 있는 날과, 빈틈 없이 끝난 날
        String head="date_kst,exchange_hhmmss,open,high,low,close,volume",a="2026-12-29,153300,801,802,800,801.2,5",b="2026-12-29,153400,801,802,801,801.55,6";
        // when
        var day=KospiFuturesCollector.withClose(java.util.List.of(head,a,b,"2026-12-29,154500,802.45,802.45,802.45,802.45,3210"));
        var expiry=KospiFuturesCollector.withClose(java.util.List.of(head,a,b));
        // then
        assertThat(day).hasSize(3);
        assertThat(day.getLast()).isEqualTo(new FuturesPaper.Minute(LocalTime.of(15,44),802.45,802.45,802.45,802.45,3210));
        assertThat(expiry).hasSize(2);
    }
}
