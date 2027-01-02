package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service.FuturesPaper.Quote;
import java.math.BigDecimal;
import java.sql.Time;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** 값은 시험용으로 지은 것이다. */
class FuturesHandTest {
    private static final LocalDateTime NOW=LocalDateTime.of(2027,1,5,10,0,5);
    private final KospiFuturesCollector market=mock(KospiFuturesCollector.class);
    private final FuturesPaperBook book=mock(FuturesPaperBook.class);
    private final JdbcTemplate db=mock(JdbcTemplate.class);
    private final FuturesHand hand=new FuturesHand(market,book,db);
    private final List<Map<String,Object>> mine=new ArrayList<>();

    @BeforeEach
    void ready() {
        when(market.active()).thenReturn(true);
        when(market.code(any())).thenReturn("A01703");
        when(market.quote("A01703")).thenReturn(new Quote(NOW.toLocalTime(),100.00,100.05));
        when(db.queryForList(contains("trade_date=?"),any(LocalDate.class),eq("hand"))).thenReturn(mine);
    }
    private static Map<String,Object> row(int side,String entry,String exit,String points) {
        Map<String,Object> r=new HashMap<>();
        r.put("seq",1);r.put("side",side);r.put("entry_at",Time.valueOf("09:30:00"));r.put("entry_price",new BigDecimal(entry));
        r.put("exit_at",exit==null?null:Time.valueOf("09:50:00"));r.put("exit_price",exit==null?null:new BigDecimal(exit));
        r.put("points",points==null?null:new BigDecimal(points));r.put("reason",exit==null?"보유 중":"직접");
        return r;
    }
    private List<Object[]> writes() {
        return mockingDetails(db).getInvocations().stream().filter(x->x.getMethod().getName().equals("update")).map(x->x.getArguments()).toList();
    }

    @Test
    void 매수는_파는_쪽_호가에_매도는_사는_쪽_호가에_적는다() {
        // given 들고 있는 것이 없다
        // when
        assertThat(hand.press("BUY",NOW)).isNull();
        assertThat(hand.press("SELL",NOW)).isNull();
        // then
        assertThat(writes()).hasSize(2);
        assertThat(writes().get(0)).contains("hand",1,100.05);
        assertThat(writes().get(1)).contains("hand",-1,100.00);
    }

    @Test
    void 들고_있을_때는_청산만_되고_그때_호가로_손익을_적는다() {
        // given 99.50에 산 계약
        mine.add(row(1,"99.50",null,null));
        // when / then
        assertThat(hand.press("BUY",NOW)).contains("먼저 청산");
        assertThat(hand.press("CLOSE",NOW)).isNull();
        assertThat(writes()).hasSize(1);
        assertThat(writes().getFirst()).contains(100.00,0.5,"직접");
    }

    @Test
    void 장이_닫혔거나_호가가_없거나_묵었으면_적지_않고_까닭을_말한다() {
        // given / when / then
        assertThat(hand.press("BUY",LocalDateTime.of(2027,1,1,10,0))).contains("열려 있지");
        assertThat(hand.press("BUY",LocalDateTime.of(2027,1,5,15,40))).contains("열려 있지");
        assertThat(hand.press("CLOSE",NOW)).contains("없어요");
        assertThat(hand.press("OTHER",NOW)).contains("알 수 없는");
        when(market.quote("A01703")).thenReturn(new Quote(NOW.toLocalTime().minusMinutes(2),100,100.05),(Quote)null);
        assertThat(hand.press("BUY",NOW)).contains("호가를 받지");
        assertThat(hand.press("BUY",NOW)).contains("호가를 받지");
        assertThat(writes()).isEmpty();
    }

    @Test
    void 장이_끝날_때_남은_계약을_정리하고_장중에는_건드리지_않는다() {
        // given 100.50에 판 계약
        mine.add(row(-1,"100.50",null,null));
        var end=LocalDateTime.of(2027,1,5,15,34,10);
        when(market.quote("A01703")).thenReturn(new Quote(end.toLocalTime(),100.00,100.05));
        // when
        hand.settle(NOW);
        assertThat(writes()).isEmpty();
        hand.settle(end);
        // then
        assertThat(writes()).hasSize(1);
        assertThat(writes().getFirst()).contains(100.05,0.45,"장 마감");
    }

    @Test
    void 지금_손익은_비용을_빼고_보여_주며_규칙_성적과_나란히_둔다() {
        // given 들고 있는 계약 하나, 지금까지 두 번 중 한 번 이익, 견줄 규칙 하나
        mine.add(row(1,"99.00",null,null));
        when(db.queryForList(contains("points IS NOT NULL"),anyString())).thenReturn(List.of(Map.of("points",new BigDecimal("2.00")),Map.of("points",new BigDecimal("-1.00"))));
        when(book.rules()).thenReturn(FuturesPaper.rules("""
            {"format":"f2r-paper/1","rules":[{"id":"band-ride","name":"함께 움직임","from":"2027-01-04","type":"BOLL","step":1,"lookback":5,"lean":1.5,"stop":3,"lines":[2,4],"ride":0.6,"side":1,"hold":5},
             {"id":"other","name":"다른 것","from":"2027-01-04","type":"CLOCK","at":"10:00","lookback":5,"side":1,"hold":5}]}""".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        when(db.queryForList(contains("trade_date=?"),any(LocalDate.class),eq("band-ride"))).thenReturn(List.of(row(1,"99","100","1.00")));
        // when
        var s=hand.state(NOW);
        // then
        assertThat(s.open()).isTrue();
        assertThat(s.trades().getFirst().points()).isEqualTo(1.0);
        assertThat(s.trades().getFirst().won()).isEqualTo(215_750);
        assertThat(s.rivals()).containsExactly(new FuturesHand.Rival("함께 움직임",1,215_750,false));
        assertThat(s.ride()).isEqualTo(0.6);
        assertThat(s.total()).isEqualTo(new FuturesHand.Total(2,1,181_500));
    }

    @Test
    void 쉬는_날에는_직전_거래일을_보이고_규칙을_못_읽어도_내_기록은_보인다() {
        // given
        mine.add(row(1,"99.00","100.00","1.00"));
        when(book.rules()).thenThrow(new IllegalStateException());
        // when
        var s=hand.state(LocalDateTime.of(2027,1,1,12,0));
        // then
        assertThat(s.day()).isEqualTo(LocalDate.of(2026,12,30));
        assertThat(s.open()).isFalse();
        assertThat(s.trades()).hasSize(1);
        assertThat(s.rivals()).isEmpty();
        assertThat(s.ride()).isNull();
    }
}
