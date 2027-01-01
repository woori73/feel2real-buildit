package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** 값은 시험용으로 지은 것이다. */
class FuturesPairTest {
    private static final LocalDateTime NOW=LocalDateTime.of(2027,1,6,8,50,30);
    private final WemadeKisClient kis=mock(WemadeKisClient.class);
    private final KospiFuturesCollector market=mock(KospiFuturesCollector.class);
    private final JdbcTemplate db=mock(JdbcTemplate.class);
    private final FuturesPair pair=new FuturesPair(kis,market,db);

    private static byte[] board(String time,String call) throws Exception {
        var out=new ByteArrayOutputStream();
        try(var gz=new GZIPOutputStream(out)) {
            for(String k:List.of("100.00","102.50"))for(String s:List.of("C","P"))
                gz.write(("2027-01-06,"+time+",WKI270101,2027-01-07,"+s+","+k+","+s+k+","+("C".equals(s)?call:"2.00")+",1,2,10,5,0,,,,,\n").getBytes(StandardCharsets.UTF_8));
            gz.write(("2027-01-06,"+time+",WKI270101,2027-01-07,C,105.00,C105,0.10,,,1,1,0,,,,,\n").getBytes(StandardCharsets.UTF_8));
        }
        return out.toByteArray();
    }
    private static Optional<com.fasterxml.jackson.databind.JsonNode> bars(String day,String... times) throws Exception {
        var b=new StringBuilder("{\"output2\":[");
        for(String t:times)b.append(b.charAt(b.length()-1)=='['?"":",").append("{\"stck_bsop_date\":\"%s\",\"stck_cntg_hour\":\"%s\",\"futs_oprc\":\"3.10\",\"futs_hgpr\":\"3.30\",\"futs_lwpr\":\"3.00\",\"futs_prpr\":\"3.20\",\"cntg_vol\":\"7\"}".formatted(day,t));
        return Optional.of(new ObjectMapper().readTree(b+"]}"));
    }
    @BeforeEach
    void ready() throws Exception {
        when(market.active()).thenReturn(true);
        when(db.queryForList(contains("expiry_date>=?"),any(LocalDate.class))).thenReturn(List.of(
            Map.of("trade_date",LocalDate.of(2027,1,6),"expiry_code","WKI270101","expiry_name","위클리 목","expiry_date",java.sql.Date.valueOf("2027-01-07"),"csv_gz",board("084500","3.10"))));
        when(kis.optionMinutePage(anyString(),anyString(),anyString())).thenReturn(Optional.empty());
    }

    @Test
    void 지금_가격에_가장_가깝고_콜풋이_다_있는_행사가의_1분봉을_그린다() throws Exception {
        // given 오늘 봉만 받는다. 만들어지는 08:50 봉은 뺀다
        when(kis.optionMinutePage(anyString(),eq("20270106"),anyString())).thenReturn(bars("20270106","085000","084900","084500"));
        // when 105는 풋이 없어 고르지 않는다
        var v=pair.view(NOW,104.9,null,null);
        // then
        assertThat(v.expiry()).isEqualTo("WKI270101");
        assertThat(v.strike()).isEqualTo(102.5);
        assertThat(v.call().code()).isEqualTo("C102.50");
        assertThat(v.put().code()).isEqualTo("P102.50");
        var day=v.call().days().getLast();
        assertThat(day.date()).isEqualTo(LocalDate.of(2027,1,6));
        assertThat(day.bars()).extracting(x->x[0]).containsExactly(0.0,4.0);
        assertThat(day.bars().getFirst()).containsExactly(0,3.1,3.3,3.0,3.2,7);
    }

    @Test
    void 가격이_조금_움직여도_보던_행사가를_지키고_멀어지면_바꾼다() {
        // given / when / then
        assertThat(pair.view(NOW,101.5,"WKI270101",100.0).strike()).isEqualTo(100.0);
        assertThat(pair.view(NOW,102.4,"WKI270101",100.0).strike()).isEqualTo(102.5);
        assertThat(pair.view(NOW,101.5,"없는 만기",100.0).strike()).isEqualTo(102.5);
    }

    @Test
    void 분봉을_못_받으면_5분마다_모은_가격으로_잇는다() throws Exception {
        // given
        when(db.queryForList(contains("ORDER BY taken_at"),eq(byte[].class),eq(LocalDate.of(2027,1,6)),eq("WKI270101")))
            .thenReturn(List.of(board("084500","3.10"),board("085000","3.40")));
        // when
        var v=pair.view(NOW,100,null,null);
        // then
        assertThat(v.call().minute()).isFalse();
        assertThat(v.call().days()).hasSize(1);
        assertThat(v.call().days().getFirst().bars()).extracting(x->x[4]).containsExactly(3.1,3.4);
    }

    @Test
    void 방금_받은_것은_다시_받지_않고_모은_표가_없으면_빈_칸이다() throws Exception {
        // given
        when(kis.optionMinutePage(anyString(),anyString(),anyString())).thenAnswer(x->bars(x.getArgument(1),"084500"));
        pair.view(NOW,100,null,null);
        int calls=mockingDetails(kis).getInvocations().size();
        // when 3초 뒤
        pair.view(NOW.plusSeconds(3),100,null,null);
        // then
        assertThat(mockingDetails(kis).getInvocations()).hasSize(calls);
        when(db.queryForList(contains("expiry_date>=?"),any(LocalDate.class))).thenReturn(List.of());
        assertThat(pair.view(NOW,100,null,null).call()).isNull();
    }
}
