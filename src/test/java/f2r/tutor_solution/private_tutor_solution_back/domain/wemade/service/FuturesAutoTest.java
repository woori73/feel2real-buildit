package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service.FuturesPaper.Minute;
import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service.FuturesPaper.Quote;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** 값은 시험용으로 지은 것이다. 전일 95, 시가 100인 갭 상승 날. */
class FuturesAutoTest {
    private static final LocalDate DAY=LocalDate.of(2027,1,5);
    private final KospiFuturesCollector market=mock(KospiFuturesCollector.class);
    private final FuturesPaperBook book=mock(FuturesPaperBook.class);
    private final JdbcTemplate db=mock(JdbcTemplate.class);
    private final FuturesAuto auto=new FuturesAuto(market,book,db);
    private final double[] closes={100,102,103,101.5,101.4,101.3,101.2,101.1,101,101,101,101,101,101,101};
    private Quote quote;

    @BeforeEach
    void ready() throws Exception {
        when(book.rules()).thenReturn(FuturesPaper.rules(("{\"format\":\"f2r-paper/1\",\"rules\":[{\"id\":\"gap-long\",\"name\":\"시험\",\"from\":\"2027-01-04\","
            +"\"type\":\"GAP\",\"range\":10,\"rise\":2,\"target\":2,\"side\":1,\"stop\":3,\"hold\":5}]}").getBytes(StandardCharsets.UTF_8)));
        when(market.code(any())).thenReturn("A01703");
        when(market.closeBefore(DAY)).thenReturn(95.0);
        when(market.quote("A01703")).thenAnswer(x->quote);
        when(market.finished(any(),anyString(),any())).thenAnswer(x->{
            List<Minute> out=new ArrayList<>();
            double before=100;
            for(LocalTime t=LocalTime.of(8,45);t.isBefore(x.getArgument(2));t=t.plusMinutes(1)) {
                double c=closes[Math.min(out.size(),closes.length-1)];
                out.add(new Minute(t,before,Math.max(before,c),Math.min(before,c),c));
                before=c;
            }
            return out;
        });
    }
    private static LocalDateTime at(int h,int m,int s){return DAY.atTime(h,m,s);}
    private List<Object[]> writes() {
        return mockingDetails(db).getInvocations().stream().filter(x->x.getMethod().getName().equals("update")).map(x->x.getArguments()).toList();
    }

    @Test
    void 신호가_나면_몇_초_안에_들어가고_목표에서_스스로_나온다() throws Exception {
        // given 네 번째 봉(08:48)이 끝나면 매도 신호다
        var day=auto.open(DAY).getFirst();
        quote=new Quote(LocalTime.of(8,49),101.4,101.5);
        // when 신호 전, 신호 직후, 보유, 목표 도달
        assertThat(day.step(at(8,48,2))).isTrue();
        assertThat(writes()).isEmpty();
        assertThat(day.step(at(8,49,2))).isTrue();
        assertThat(day.step(at(8,50,0))).isTrue();
        quote=new Quote(LocalTime.of(8,51),99.2,99.3);
        boolean more=day.step(at(8,51,7));
        // then 매수호가 101.4에 팔고 2P 목표가에 되산다
        assertThat(more).isFalse();
        assertThat(writes()).hasSize(2);
        assertThat(writes().get(0)).contains(-1,101.4,2L,"보유 중");
        assertThat(writes().get(1)).contains(99.4,"목표",2.0);
    }

    @Test
    void 손절과_시간_청산은_그때_호가로_나온다() throws Exception {
        // given 같은 자리에 두 번 들어간다
        quote=new Quote(LocalTime.of(8,49),101.4,101.5);
        var stopped=auto.open(DAY).getFirst();
        stopped.step(at(8,49,2));
        var timed=auto.open(DAY).getFirst();
        timed.step(at(8,49,2));
        // when
        quote=new Quote(LocalTime.of(8,50),104.7,104.8);
        boolean first=stopped.step(at(8,50,1));
        quote=new Quote(LocalTime.of(8,54),101.0,101.1);
        assertThat(timed.step(at(8,54,1))).isTrue();
        boolean second=timed.step(at(8,54,2));
        // then
        assertThat(first).isFalse();
        assertThat(second).isFalse();
        assertThat(writes().get(2)).contains("손절",-3.4,104.8);
        assertThat(writes().get(3)).contains("시간",0.3,101.1);
    }

    @Test
    void 늦게_켜져_지나간_신호는_쫓아가지_않는다() throws Exception {
        // given
        var day=auto.open(DAY).getFirst();
        // when 신호가 난 지 3분 뒤 처음 본다
        boolean more=day.step(at(8,52,0));
        // then
        assertThat(more).isFalse();
        assertThat(writes().getFirst()).contains("신호를 놓침");
    }

    @Test
    void 다시_켜지면_들고_있던_것을_이어서_지키고_끝난_날은_하지_않는다() throws Exception {
        // given 들고 있는 기록
        Map<String,Object> open=new java.util.HashMap<>(Map.of("side",-1,"entry_price",new java.math.BigDecimal("101.40"),"entry_at",java.sql.Time.valueOf("08:49:02")));
        when(db.queryForList(anyString(),any(Object[].class))).thenReturn(List.of(open));
        quote=new Quote(LocalTime.of(8,56),101.0,101.1);
        // when 시간이 지난 뒤 켜진다
        boolean more=auto.open(DAY).getFirst().step(at(8,56,0));
        // then
        assertThat(more).isFalse();
        assertThat(writes().getFirst()).contains("시간",0.3);
        open.put("exit_at",java.sql.Time.valueOf("08:56:00"));
        assertThat(auto.open(DAY)).isEmpty();
    }

    @Test
    void 정한_분을_기다린_뒤_전일_종가_쪽으로_움직인_날만_들어간다() throws Exception {
        // given 세 봉이 지나도 갭 쪽이던 날과, 여덟 봉 뒤 시가 아래로 내려온 날. 갭 규칙도 함께 지켜본다
        String wait="{\"id\":\"gap-wait\",\"name\":\"시험\",\"from\":\"2027-01-04\",\"type\":\"GAPWAIT\",\"range\":%d,\"target\":2,\"side\":1,\"stop\":2,\"hold\":5}";
        String gap="{\"id\":\"gap-long\",\"name\":\"시험\",\"from\":\"2027-01-04\",\"type\":\"GAP\",\"range\":10,\"rise\":2,\"target\":2,\"side\":1,\"stop\":3,\"hold\":5}";
        java.util.function.Function<Integer,byte[]> file=n->("{\"format\":\"f2r-paper/1\",\"rules\":["+gap+","+wait.formatted(n)+"]}").getBytes(StandardCharsets.UTF_8);
        quote=new Quote(LocalTime.of(8,53),99.5,99.6);
        when(book.rules()).thenReturn(FuturesPaper.rules(file.apply(3)));
        var up=auto.open(DAY);
        for(int i=3;i<closes.length;i++)closes[i]=99.5;
        when(book.rules()).thenReturn(FuturesPaper.rules(file.apply(8)));
        var down=auto.open(DAY);
        // when
        boolean first=up.get(1).step(at(8,48,1));
        boolean early=down.get(1).step(at(8,52,1));
        assertThat(writes()).hasSize(1);
        boolean second=down.get(1).step(at(8,53,1));
        // then
        assertThat(up).hasSize(2);
        assertThat(first).isFalse();
        assertThat(writes().get(0)).contains("신호 없음","gap-wait");
        assertThat(early).isTrue();
        assertThat(second).isTrue();
        assertThat(writes().get(1)).contains(-1,99.5,"gap-wait");
    }

    @Test
    void 작은_갭_규칙은_전일_폭과_견주어_들어간다() throws Exception {
        // given 갭 5. 전일 폭 20인 날과 10인 날
        for(int i=3;i<closes.length;i++)closes[i]=99.5;
        when(book.rules()).thenReturn(FuturesPaper.rules(("{\"format\":\"f2r-paper/1\",\"rules\":[{\"id\":\"gap-small\",\"name\":\"시험\",\"from\":\"2027-01-04\","
            +"\"type\":\"GAPWAIT\",\"range\":8,\"rise\":1,\"lean\":0.4,\"target\":2,\"side\":1,\"stop\":2,\"hold\":5}]}").getBytes(StandardCharsets.UTF_8)));
        quote=new Quote(LocalTime.of(8,53),99.5,99.6);
        when(market.minutesBefore(DAY)).thenReturn(List.of(new Minute(LocalTime.of(8,45),95,105,85,95)),List.of(new Minute(LocalTime.of(8,45),95,100,90,95)));
        // when
        boolean small=auto.open(DAY).getFirst().step(at(8,53,1));
        boolean big=auto.open(DAY).getFirst().step(at(8,53,1));
        // then
        assertThat(small).isTrue();
        assertThat(writes().get(0)).contains(-1,99.5,"gap-small");
        assertThat(big).isFalse();
        assertThat(writes().get(1)).contains("신호 없음");
    }

    @Test
    void 규칙_시작일_전이나_전일_종가가_없으면_하지_않는다() throws Exception {
        // given / when / then
        assertThat(auto.open(LocalDate.of(2027,1,3))).isEmpty();
        when(market.closeBefore(DAY)).thenReturn(null);
        assertThat(auto.open(DAY)).isEmpty();
    }
}
