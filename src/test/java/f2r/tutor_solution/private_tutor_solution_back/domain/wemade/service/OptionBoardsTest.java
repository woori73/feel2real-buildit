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
import java.util.List;
import java.util.Optional;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** 값은 시험용으로 지은 것이다. */
class OptionBoardsTest {
    private static final LocalDate DAY=LocalDate.of(2027,1,11);
    private final WemadeKisClient kis=mock(WemadeKisClient.class);
    private final KospiFuturesCollector market=mock(KospiFuturesCollector.class);
    private final JdbcTemplate db=mock(JdbcTemplate.class);
    private final OptionBoards boards=new OptionBoards(kis,market,db);

    private static JsonNode board() throws Exception {
        return new ObjectMapper().readTree("""
            {"output1":[{"acpr":"500.00","optn_shrn_iscd":"B01701500","optn_prpr":"3.10","optn_bidp":"3.05","optn_askp":"3.15","acml_vol":"120","hts_otst_stpl_qty":"900","otst_stpl_qty_icdc":"-15"},
                        {"acpr":"600.00","optn_prpr":"0.00","acml_vol":"0","hts_otst_stpl_qty":"0"}],
             "output2":[{"acpr":"500.00","optn_shrn_iscd":"=1+1","optn_prpr":"2.00","acml_vol":"7","hts_otst_stpl_qty":"","delta_val":"-.45"}]}""");
    }
    private List<Object[]> writes() {
        return mockingDetails(db).getInvocations().stream().filter(x->x.getMethod().getName().equals("update")).map(x->x.getArguments()).toList();
    }

    @Test
    void 장중에_만기별_콜풋_표를_남긴다() throws Exception {
        // given 위클리 월 만기날이자 월물 만기주. 월물 표만 응답이 없다
        when(market.active()).thenReturn(true);
        when(kis.optionBoard(anyString(),anyString())).thenReturn(Optional.empty());
        when(kis.optionBoard("WKM","270102")).thenReturn(Optional.of(board()));
        // when
        boards.collect(LocalDateTime.of(2027,1,11,10,5,20));
        // then 받은 표만 한 줄 남고, 거래도 남은 계약도 없는 행사가와 이상한 글자는 빠진다
        assertThat(writes()).hasSize(1);
        Object[] row=writes().getFirst();
        assertThat(row).contains("WKM270102","위클리 월",DAY,2);
        String csv=new String(new GZIPInputStream(new ByteArrayInputStream((byte[])row[row.length-1])).readAllBytes(),StandardCharsets.UTF_8);
        assertThat(csv).isEqualTo("""
            2027-01-11,100500,WKM270102,2027-01-11,C,500.00,B01701500,3.10,3.05,3.15,120,900,-15,,,,,
            2027-01-11,100500,WKM270102,2027-01-11,P,500.00,,2.00,,,7,,,,-.45,,,
            """);
    }

    @Test
    void 쉬는_날과_장이_끝난_뒤에는_부르지_않는다() {
        // given
        when(market.active()).thenReturn(true);
        // when 새해 첫날, 토요일, 마감 7분 뒤
        boards.collect(LocalDateTime.of(2027,1,1,10,5));
        boards.collect(LocalDateTime.of(2027,1,9,10,5));
        boards.collect(LocalDateTime.of(2027,1,11,15,52));
        // then
        assertThat(mockingDetails(kis).getInvocations()).isEmpty();
    }

    @Test
    void 하루치를_머리글과_함께_시각_순서로_잇는다() throws Exception {
        // given 표 두 개
        when(db.queryForList(anyString(),eq(byte[].class),any(Object[].class))).thenReturn(List.of(gz("a\n"),gz("b\n")));
        var out=new ByteArrayOutputStream();
        // when
        boards.export(DAY,out);
        // then
        assertThat(out.toString(StandardCharsets.UTF_8)).isEqualTo(OptionBoards.HEADER+"a\nb\n");
    }
    private static byte[] gz(String s) throws Exception {
        var b=new ByteArrayOutputStream();
        try(var g=new java.util.zip.GZIPOutputStream(b)){g.write(s.getBytes(StandardCharsets.UTF_8));}
        return b.toByteArray();
    }
}
