package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** 값은 시험용으로 지은 것이다. */
class InvestorFlowsTest {
    private final WemadeKisClient kis=mock(WemadeKisClient.class);
    private final KospiFuturesCollector market=mock(KospiFuturesCollector.class);
    private final JdbcTemplate db=mock(JdbcTemplate.class);
    private final InvestorFlows flows=new InvestorFlows(kis,market,db);

    private static JsonNode calls() throws Exception {
        return new ObjectMapper().readTree("""
            {"output":[{"frgn_seln_vol":"100","frgn_shnu_vol":"140","frgn_seln_tr_pbmn":"300","frgn_shnu_tr_pbmn":"450",
                        "prsn_seln_vol":"90","prsn_shnu_vol":"50","prsn_seln_tr_pbmn":"260","prsn_shnu_tr_pbmn":"110",
                        "bank_seln_vol":"0","bank_shnu_vol":"0","bank_seln_tr_pbmn":"0","bank_shnu_tr_pbmn":"0",
                        "scrt_seln_vol":"=1+1","scrt_shnu_vol":"5","scrt_seln_tr_pbmn":"1","scrt_shnu_tr_pbmn":"1"}]}""");
    }
    private List<Object[]> writes() {
        return mockingDetails(db).getInvocations().stream().filter(x->x.getMethod().getName().equals("update")).map(x->x.getArguments()).toList();
    }
    private static byte[] saved(Object[] row){return (byte[])row[row.length-1];}

    @Test
    void 장중에_투자자별_매매_누계를_한_시각에_한_줄로_남긴다() throws Exception {
        // given 콜만 응답이 있고 나머지 여섯 상품은 없다
        when(market.active()).thenReturn(true);
        when(kis.investorFlow(anyString(),anyString())).thenReturn(Optional.empty());
        when(kis.investorFlow("K2I","OC01")).thenReturn(Optional.of(calls()));
        // when
        flows.collect(LocalDateTime.of(2027,1,11,10,5,35));
        // then 매매가 없는 은행과 숫자가 아닌 금융투자 줄은 빠진다
        assertThat(writes()).hasSize(1);
        assertThat(writes().getFirst()).contains(LocalDate.of(2027,1,11),LocalTime.of(10,5),2);
        assertThat(new String(new GZIPInputStream(new ByteArrayInputStream(saved(writes().getFirst()))).readAllBytes(),StandardCharsets.UTF_8)).isEqualTo("""
            2027-01-11,100500,OC01,frgn,100,140,300,450
            2027-01-11,100500,OC01,prsn,90,50,260,110
            """);
    }

    @Test
    void 쉬는_날과_장_밖과_빈_응답에는_남기지_않는다() {
        // given
        when(market.active()).thenReturn(true);
        when(kis.investorFlow(anyString(),anyString())).thenReturn(Optional.empty());
        // when 새해 첫날, 토요일, 마감 7분 뒤, 장중이지만 모두 빈 응답
        flows.collect(LocalDateTime.of(2027,1,1,10,5));
        flows.collect(LocalDateTime.of(2027,1,9,10,5));
        flows.collect(LocalDateTime.of(2027,1,11,15,52));
        flows.collect(LocalDateTime.of(2027,1,11,10,5));
        // then
        assertThat(writes()).isEmpty();
    }

    @Test
    void 최근_순매수와_내려받기는_저장한_값을_그대로_쓴다() throws Exception {
        // given 저장된 한 시각
        when(market.active()).thenReturn(true);
        when(kis.investorFlow(anyString(),anyString())).thenReturn(Optional.empty());
        when(kis.investorFlow("K2I","OC01")).thenReturn(Optional.of(calls()));
        flows.collect(LocalDateTime.of(2027,1,11,10,5,35));
        byte[] part=saved(writes().getFirst());
        when(db.queryForList(anyString(),eq(byte[].class))).thenReturn(List.of(part));
        when(db.queryForList(anyString(),eq(byte[].class),any(),any(),any())).thenReturn(List.of(part));
        // when
        var latest=flows.latest();
        var out=new ByteArrayOutputStream();
        flows.export(LocalDate.of(2027,1,11),LocalTime.of(10,0),LocalTime.of(11,0),out);
        // then 외국인은 40계약 1억 5천만원 순매수, 개인은 40계약 순매도
        assertThat(latest).containsExactly(new InvestorFlows.Net("2027-01-11","100500","콜","외국인",40,150),new InvestorFlows.Net("2027-01-11","100500","콜","개인",-40,-150));
        assertThat(out.toString(StandardCharsets.UTF_8)).startsWith(InvestorFlows.HEADER+"2027-01-11,100500,OC01,frgn,").hasLineCount(3);
    }
}
