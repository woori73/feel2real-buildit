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

/** 값은 시험용으로 지은 것이다. 1분봉으로 40분 동안 잔잔하다가 closes를 따라간다. */
class FuturesAutoBandTest {
    private static final LocalDate DAY=LocalDate.of(2027,1,5);
    private static final LocalTime OPEN=LocalTime.of(8,45);
    private final KospiFuturesCollector market=mock(KospiFuturesCollector.class);
    private final FuturesPaperBook book=mock(FuturesPaperBook.class);
    private final JdbcTemplate db=mock(JdbcTemplate.class);
    private final FuturesAutoBand auto=new FuturesAutoBand(market,book,db);
    private double[] closes={101,102,103,104,102,100,100,100,100,100,99,98,97,96};
    private boolean quoted=true;
    private double now;

    @BeforeEach
    void ready() throws Exception {
        when(book.rules()).thenReturn(FuturesPaper.rules(("{\"format\":\"f2r-paper/1\",\"rules\":[{\"id\":\"band-follow\",\"name\":\"시험\",\"from\":\"2027-01-04\","
            +"\"type\":\"BOLL\",\"step\":1,\"lookback\":5,\"lean\":1.5,\"range\":2,\"side\":1,\"stop\":3,\"hold\":400}]}").getBytes(StandardCharsets.UTF_8)));
        when(market.code(any())).thenReturn("A01703");
        when(market.minutesBefore(DAY)).thenReturn(List.of());
        when(market.quote("A01703")).thenAnswer(x->quoted?new Quote(LocalTime.NOON,now,now):null);
        when(market.finished(any(),anyString(),any())).thenAnswer(x->bars().stream().filter(b->b.time().isBefore(x.getArgument(2))).toList());
    }
    private List<Minute> bars() {
        List<Minute> out=new ArrayList<>();
        double before=100;
        for(int i=0;i<410;i++) {
            double c=i<40?100+(i%2)*.1:closes[Math.min(i-40,closes.length-1)];
            out.add(new Minute(OPEN.plusMinutes(i),before,Math.max(before,c),Math.min(before,c),c));
            before=c;
        }
        return out;
    }
    /** from부터 to 앞까지 30초마다 부른다. 호가는 그 분의 시작값 그대로다. */
    private boolean walk(FuturesAutoBand.Day day,LocalTime from,LocalTime to) {
        var all=bars();
        boolean more=true;
        for(LocalTime t=from;more&&t.isBefore(to);t=t.plusSeconds(30)) {
            int i=(int)java.time.Duration.between(OPEN,t).toMinutes();
            now=all.get(Math.min(i,all.size()-1)).open();
            more=day.step(DAY.atTime(t));
        }
        return more;
    }
    private List<Object[]> writes() {
        return mockingDetails(db).getInvocations().stream().filter(x->x.getMethod().getName().equals("update")).map(x->x.getArguments()).toList();
    }

    @Test
    void 장중에_따라간_결과가_장이_끝난_뒤_가상_기록과_같다() throws Exception {
        // given 같은 봉과 같은 규칙
        var rule=book.rules().getFirst();
        var paper=FuturesPaper.runAll(rule,bars(),List.of(),null,List.of(),null);
        // when 하루를 처음부터 끝까지 지켜본다
        boolean more=walk(auto.open(DAY).getFirst(),OPEN,LocalTime.of(15,30));
        // then 들어간 횟수, 방향, 시각이 같다
        assertThat(more).isFalse();
        var in=writes().stream().filter(x->x[0].toString().contains("INSERT")).toList();
        assertThat(paper).hasSizeGreaterThan(1);
        assertThat(in).hasSize(paper.size());
        for(int i=0;i<in.size();i++) {
            assertThat(in.get(i)[3]).isEqualTo(i+1);
            assertThat(in.get(i)[5]).isEqualTo(paper.get(i).side());
            assertThat(in.get(i)[6]).isEqualTo(paper.get(i).entryAt());
        }
        var out=writes().stream().filter(x->x[0].toString().contains("UPDATE")).toList();
        assertThat(out).hasSize(paper.size());
        assertThat(out).extracting(x->x[3]).containsExactlyElementsOf(paper.stream().map(x->(Object)x.reason()).toList());
    }

    @Test
    void 호가를_못_받으면_다음_초에_다시_하고_삼십_초가_지나면_쫓아가지_않는다() throws Exception {
        // given 09:26에 신호가 나지만 호가가 없다
        var day=auto.open(DAY).getFirst();
        walk(day,OPEN,LocalTime.of(9,26));
        writes().forEach(x->assertThat(x[0].toString()).doesNotContain("신호 없음"));
        int before=writes().size();
        quoted=false;
        day.step(DAY.atTime(9,26,1));
        // when
        quoted=true;now=101;
        day.step(DAY.atTime(9,26,40));
        // then
        assertThat(writes()).hasSize(before);
    }

    @Test
    void 다시_켜지면_들고_있던_계약을_손절선까지_지킨다() throws Exception {
        // given 두 번째 거래를 들고 있었다
        Map<String,Object> done=new java.util.HashMap<>(Map.of("seq",1,"side",-1,"exit_at",java.sql.Time.valueOf("09:10:00")));
        Map<String,Object> open=new java.util.HashMap<>(Map.of("seq",2,"side",1,"entry_price",new java.math.BigDecimal("101.00"),"entry_at",java.sql.Time.valueOf("09:26:01")));
        when(db.queryForList(anyString(),any(Object[].class))).thenReturn(List.of(done,open));
        now=97.9;
        // when
        boolean more=auto.open(DAY).getFirst().step(DAY.atTime(9,28,30));
        // then 그날은 계속 본다
        assertThat(more).isTrue();
        assertThat(writes().getFirst()).contains("손절",-3.1,2);
    }

    private void rule(String id,String more) {
        when(book.rules()).thenReturn(FuturesPaper.rules(("{\"format\":\"f2r-paper/1\",\"rules\":[{\"id\":\""+id+"\",\"name\":\"시험\",\"from\":\"2027-01-04\","
            +"\"type\":\"BOLL\",\"step\":1,\"lookback\":5,\"lean\":1.5,\"range\":2,\"side\":1,\"stop\":30,\"hold\":400,"+more+"}]}").getBytes(StandardCharsets.UTF_8)));
    }
    @Test
    void 양쪽_매매_규칙도_장중_결과가_가상_기록과_같다() throws Exception {
        // given 오르내리며 안에서도 놀고 밖으로도 뚫는 하루(같은 씨앗이라 늘 같다). 손절은 닿지 않게 멀리 둔다
        rule("band-both","\"mode\":\"BOTH\"");
        var dice=new java.util.Random(7);
        closes=new double[370];
        double at=100;
        for(int i=0;i<closes.length;i++)closes[i]=at=FuturesPaper.round(at+dice.nextGaussian()*.5);
        var paper=FuturesPaper.runAll(book.rules().getFirst(),bars(),List.of(),null,List.of(),null);
        // when
        walk(auto.open(DAY).getFirst(),OPEN,LocalTime.of(15,30));
        // then
        var in=writes().stream().filter(x->x[0].toString().contains("INSERT")).toList();
        var out=writes().stream().filter(x->x[0].toString().contains("UPDATE")).toList();
        assertThat(paper).extracting(FuturesPaper.Trade::reason).contains("돌파","평균선","반대 끝");
        assertThat(in).extracting(x->x[5]).containsExactlyElementsOf(paper.stream().map(x->(Object)x.side()).toList());
        assertThat(in).extracting(x->x[6]).containsExactlyElementsOf(paper.stream().map(x->(Object)x.entryAt()).toList());
        assertThat(in).extracting(x->x[9]).contains("보유 중","보유 중 · 돌파");
        assertThat(out).extracting(x->x[3]).containsExactlyElementsOf(paper.stream().map(x->(Object)x.reason()).toList());
    }

    @Test
    void 선에_걸어_두는_규칙은_호가가_닿는_순간_그_값에_들어가고_반대_선에서_뒤집는다() throws Exception {
        // given 09:25 봉이 막 시작했다. 밴드는 100.05 언저리의 좁은 폭이다
        rule("band-swing","\"mode\":\"FADE\"");
        var day=auto.open(DAY).getFirst();
        now=100.05;
        day.step(DAY.atTime(9,25,1));
        assertThat(writes()).isEmpty();
        // when 위 선을 지나 오르고, 다음 봉에서 아래 선으로 내린다
        now=100.4;day.step(DAY.atTime(9,25,20));
        now=100.05;day.step(DAY.atTime(9,25,40));
        // then 선 값에 팔고, 같은 봉에서는 다시 들어가지 않는다
        assertThat(writes()).hasSize(1);
        assertThat(writes().getFirst()[5]).isEqualTo(-1);
        assertThat((double)writes().getFirst()[7]).isBetween(100.1,100.35);
        now=100;closes=new double[]{100.05};
        day.step(DAY.atTime(9,26,1));
        now=99.5;day.step(DAY.atTime(9,26,20));
        assertThat(writes()).hasSize(3);
        assertThat(writes().get(1)).contains("반대 끝");
        assertThat(writes().get(2)[5]).isEqualTo(1);
    }

    @Test
    void 돌파를_따라가던_계약은_다시_켜져도_평균선까지_따라간다() throws Exception {
        // given 위로 뚫어 들고 있었고, 막 끝난 봉은 아직 평균선 위다
        rule("band-both","\"mode\":\"BOTH\"");
        closes=new double[]{101,102,103,104,105,100};
        when(db.queryForList(anyString(),any(Object[].class))).thenReturn(List.of(new java.util.HashMap<>(Map.of("seq",1,"side",1,
            "entry_price",new java.math.BigDecimal("102.00"),"entry_at",java.sql.Time.valueOf("09:26:01"),"reason","보유 중 · 돌파"))));
        var day=auto.open(DAY).getFirst();
        now=105;
        // when / then
        day.step(DAY.atTime(9,30,1));
        assertThat(writes()).isEmpty();
        now=100;
        day.step(DAY.atTime(9,31,1));
        assertThat(writes().getFirst()).contains("평균선");
    }

    @Test
    void 신호가_없던_날은_한_줄로_남기고_끝난_날은_다시_보지_않는다() throws Exception {
        // given
        closes=new double[]{100};
        // when 장 끝 무렵에만 켜진다
        boolean more=auto.open(DAY).getFirst().step(DAY.atTime(15,21));
        // then
        assertThat(more).isFalse();
        assertThat(writes()).hasSize(1);
        assertThat(writes().getFirst()).contains("신호 없음");
        when(db.queryForList(anyString(),any(Object[].class))).thenReturn(List.of(Map.of("seq",1,"side",0)));
        assertThat(auto.open(DAY)).isEmpty();
        assertThat(auto.open(LocalDate.of(2027,1,3))).isEmpty();
    }
}
