package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service.FuturesPaper.Minute;
import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service.FuturesPaper.Quote;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 값은 모두 시험용으로 지은 것이다. */
class FuturesPaperTest {
    private static FuturesPaper.Rule rule(String body) {
        return FuturesPaper.rules(("{\"format\":\"f2r-paper/1\",\"rules\":[{\"id\":\"t\",\"name\":\"시험\",\"from\":\"2027-01-04\","+body+"}]}")
            .getBytes(StandardCharsets.UTF_8)).getFirst();
    }
    /** closes를 차례로 잇는 60분. 고가·저가는 시가·종가와 같다. */
    private static List<Minute> bars(double... closes) {
        List<Minute> out=new ArrayList<>();
        double before=100;
        for(int i=0;i<60;i++) {
            double c=closes[Math.min(i,closes.length-1)];
            out.add(new Minute(LocalTime.of(8,45).plusMinutes(i),before,Math.max(before,c),Math.min(before,c),c));
            before=c;
        }
        return out;
    }

    @Test
    void 두_번_이어서_벗어나면_다음_봉_시가에_들어가고_정한_시간에_나온다() {
        // given 첫 2분 범위는 100, 2분 봉 종가가 101, 102로 두 번 위에 있고 그 뒤 105까지 오른다
        var r=rule("\"type\":\"BREAKOUT\",\"range\":2,\"step\":2,\"side\":1,\"stop\":3,\"hold\":4");
        // when
        var t=FuturesPaper.run(r,bars(100,100,101,101,102,102,103,104,105),List.of(),null);
        // then 08:49 봉까지 보고가 아니라, 두 번째 확인 봉(08:50)이 끝난 다음 봉에 들어간다
        assertThat(t.side()).isEqualTo(1);
        assertThat(t.entryAt()).isEqualTo(LocalTime.of(8,51));
        assertThat(t.entry()).isEqualTo(102);
        assertThat(t.exitAt()).isEqualTo(LocalTime.of(8,55));
        assertThat(t.points()).isEqualTo(3);
        assertThat(t.bookPoints()).isNull();
    }

    @Test
    void 손절선을_건너뛰어_시작하면_더_나쁜_시가로_판다() {
        // given 진입 뒤 한 봉 만에 97까지 떨어진다(손절 1)
        var r=rule("\"type\":\"CLOCK\",\"at\":\"08:50\",\"lookback\":5,\"side\":1,\"stop\":1,\"hold\":10");
        var b=bars(100,100,100,100,101,101,97);
        var gapped=new ArrayList<>(b);
        gapped.set(6,new Minute(LocalTime.of(8,51),97.5,97.5,97,97));
        // when
        var t=FuturesPaper.run(r,gapped,List.of(new Quote(LocalTime.of(8,50,3),100.95,101.05),new Quote(LocalTime.of(8,51,2),97.4,97.6)),null);
        // then
        assertThat(t.reason()).isEqualTo("손절");
        assertThat(t.exit()).isEqualTo(97.5);
        assertThat(t.bookPoints()).isEqualTo(-3.65);
    }

    @Test
    void 반대로_들어가는_규칙과_움직임이_없는_날() {
        // given
        var r=rule("\"type\":\"CLOCK\",\"at\":\"08:50\",\"lookback\":5,\"side\":-1,\"hold\":5");
        // when / then 올랐으면 판다. 그대로면 신호가 없다
        assertThat(FuturesPaper.run(r,bars(100,100,100,100,101,101),List.of(),null).side()).isEqualTo(-1);
        assertThat(FuturesPaper.run(r,bars(100),List.of(),null).side()).isZero();
        assertThat(FuturesPaper.run(r,bars(100).subList(0,7),List.of(),null).side()).isZero();
    }

    @Test
    void 갭이_더_벌어졌다가_되돌리면_전일_종가_쪽으로_들어가_목표에서_나온다() {
        // given 전일 95, 시가 100. 103까지 오른 뒤 직전 봉 저가 아래로 마감하고 계속 내린다
        var r=rule("\"type\":\"GAP\",\"range\":10,\"rise\":2,\"target\":2,\"side\":1,\"stop\":3,\"hold\":10");
        var b=bars(100,102,103,101.5,101,100,99,98);
        // when 상대 호가가 목표까지 온 경우와 오지 않은 경우
        var hit=FuturesPaper.run(r,b,List.of(new Quote(LocalTime.of(8,49,1),101.45,101.5),new Quote(LocalTime.of(8,51,9),99.4,99.5)),95.0);
        var miss=FuturesPaper.run(r,b,List.of(new Quote(LocalTime.of(8,49,1),101.45,101.5)),95.0);
        // then
        assertThat(hit.side()).isEqualTo(-1);
        assertThat(hit.entryAt()).isEqualTo(LocalTime.of(8,49));
        assertThat(hit.entry()).isEqualTo(101.5);
        assertThat(hit.reason()).isEqualTo("목표");
        assertThat(hit.points()).isEqualTo(2);
        assertThat(hit.bookPoints()).isEqualTo(1.95);
        assertThat(miss.bookPoints()).isEqualTo(1.9);
        // 월물이 바뀌어 전일 종가가 없으면 들어가지 않는다
        assertThat(FuturesPaper.run(r,b,List.of(),null).reason()).isEqualTo("전일 종가 없음");
    }

    @Test
    void 기다리는_갭_규칙은_정한_크기의_갭에서만_들어간다() {
        // given 전일 95, 시가 100(갭 5)이고 세 봉 뒤 시가 아래로 내려왔다. 전일 폭은 20, 그 전날 폭은 200이다
        String base="\"type\":\"GAPWAIT\",\"range\":3,\"target\":2,\"side\":1,\"stop\":2,\"hold\":3";
        var b=bars(100,99.8,99.5,99,98,97,96,95);
        LocalTime t=LocalTime.of(8,45);
        var earlier=List.of(new FuturesPaper.Minute(t,100,200,0,100),new FuturesPaper.Minute(t.plusMinutes(1),100,100,100,100),
            new FuturesPaper.Minute(t,90,104,90,95),new FuturesPaper.Minute(t.plusMinutes(1),95,96,84,95));
        java.util.function.BiFunction<String,List<FuturesPaper.Minute>,Integer> side=(more,before)->
            FuturesPaper.runAll(rule(base+more),b,List.of(),95.0,before,null).getFirst().side();
        // when / then 조건이 없으면 예전처럼, 있으면 그 안의 갭만
        assertThat(side.apply("",List.of())).isEqualTo(-1);
        assertThat(side.apply(",\"rise\":5",List.of())).isEqualTo(-1);
        assertThat(side.apply(",\"rise\":6",List.of())).isZero();
        assertThat(side.apply(",\"lean\":0.3",earlier)).isEqualTo(-1);
        assertThat(side.apply(",\"lean\":0.2",earlier)).isZero();
        assertThat(side.apply(",\"lean\":0.3",List.of())).isZero();
        assertThatThrownBy(()->rule(base+",\"lean\":-1")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 잘못된_규칙은_받지_않는다() {
        // given / when / then
        assertThatThrownBy(()->rule("\"type\":\"CLOCK\",\"at\":\"08:50\",\"lookback\":5,\"side\":0,\"hold\":5")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->rule("\"type\":\"ORDER\",\"side\":1,\"hold\":5")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->FuturesPaper.rules("{}".getBytes())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 실제_호가_거래는_수수료만_빼고_분봉_기록은_한_틱씩_더_뺀다() {
        // given 779.05에 사서 779.00에 판 계약과 1000에 판 뒤 2포인트 번 계약
        Map<String,Object> lost=Map.of("side",1,"entry_price",new java.math.BigDecimal("779.05"),"points",new java.math.BigDecimal("-0.05"));
        // when / then
        assertThat(FuturesPaperBook.won(lost,"points")).isEqualTo(-12_500L-7_206L);
        assertThat(FuturesPaperBook.barWon(lost)).isEqualTo(-12_500L-7_206L-25_000L);
        assertThat(FuturesPaperBook.won(1000,1,0)).isEqualTo(-9_250L);
        assertThat(FuturesPaperBook.won(1000,-1,2)).isEqualTo(500_000L-9_241L);
    }

    @Test
    void 합계는_비용을_빼고_신호_없는_날은_거래로_세지_않는다() {
        // given 이익 1P, 손실 2P(호가 없음), 신호 없음
        List<Map<String,Object>> rows=List.of(row(1,"1.00","0.90"),row(-1,"-2.00",null),row(0,"0.00","0.00"));
        // when
        var t=FuturesPaperBook.total(rows);
        // then
        assertThat(t.days()).isEqualTo(1);   // 같은 날짜 세 줄은 하루
        assertThat(t.trades()).isEqualTo(2);
        assertThat(t.wins()).isEqualTo(1);
        assertThat(t.won()).isEqualTo(215_745L-534_259L);
        assertThat(t.worstDrop()).isEqualTo(534_259L);
        assertThat(t.bookTrades()).isEqualTo(1);
        assertThat(t.bookWon()).isEqualTo(215_746L);
    }
    @Test
    void 호가를_못_받은_날도_분봉_손익은_적는다() throws Exception {
        // given 규칙 하나, 호가 기록은 없음
        var db=org.mockito.Mockito.mock(org.springframework.jdbc.core.JdbcTemplate.class);
        var storage=org.mockito.Mockito.mock(f2r.tutor_solution.private_tutor_solution_back.infrastructure.storage.FileStorage.class);
        org.mockito.Mockito.when(db.queryForList(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.eq(String.class),
            org.mockito.ArgumentMatchers.any(Object[].class))).thenReturn(List.of("k"));
        org.mockito.Mockito.when(storage.readSingleLimited("k","UNKNOWN",100_000L)).thenReturn(("{\"format\":\"f2r-paper/1\",\"rules\":[{\"id\":\"t\",\"name\":\"시험\",\"from\":\"2027-01-04\","
            +"\"type\":\"CLOCK\",\"at\":\"08:50\",\"lookback\":5,\"side\":1,\"hold\":5}]}").getBytes(StandardCharsets.UTF_8));
        List<String> csv=new ArrayList<>(List.of("date_kst,exchange_hhmmss,open,high,low,close,volume"));
        for(int i=0;i<20;i++)csv.add("2027-01-05,08"+(45+i<60?(45+i)+"00":"5900")+","+(100+i)+","+(101+i)+","+(100+i)+","+(101+i)+",1");
        // when 시작일 전날과 시작일 뒤를 적는다
        var book=new FuturesPaperBook(db,storage);
        book.record(LocalDate.of(2027,1,3),csv,List.of(),null,List.of());
        book.record(LocalDate.of(2027,1,5),csv,List.of(),null,List.of());
        // then 시작일 뒤 하루만 저장한다
        assertThat(org.mockito.Mockito.mockingDetails(db).getInvocations().stream().filter(x->x.getMethod().getName().equals("update"))).hasSize(1);
    }
    private static Map<String,Object> row(int side,String points,String book) {
        Map<String,Object> r=new HashMap<>();
        r.put("rule_name","시험");r.put("trade_date",java.sql.Date.valueOf(LocalDate.of(2027,1,4)));r.put("side",side);
        r.put("entry_price",new java.math.BigDecimal("1000"));r.put("points",new java.math.BigDecimal(points));r.put("book_points",book==null?null:new java.math.BigDecimal(book));
        return r;
    }

    /** 1분봉 80개. 앞의 40분은 100과 100.1을 오가고 그 뒤는 closes를 따라간다. */
    private static List<Minute> flatThen(double... closes) {
        List<Minute> out=new ArrayList<>();
        double before=100;
        for(int i=0;i<80;i++) {
            double c=i<40?100+(i%2)*.1:closes[Math.min(i-40,closes.length-1)];
            out.add(new Minute(LocalTime.of(8,45).plusMinutes(i),before,Math.max(before,c),Math.min(before,c),c));
            before=c;
        }
        return out;
    }
    @Test
    void 시가를_넘어선_쪽만_따라가는_규칙은_아직_시가_안쪽인_돌파를_넘긴다() {
        // given 시가 100.5에서 시작해 100 언저리에 머물다 100.3으로 뚫었지만 아직 시가 아래다
        var bars=new ArrayList<>(flatThen(100.3,100.35,100.4,100.35,100.3));
        bars.set(0,new Minute(LocalTime.of(8,45),100.5,100.5,100,100));
        // when
        var all=FuturesPaper.runAll(rule(BOLL),bars,List.of(),null,List.of(),null);
        var open=FuturesPaper.runAll(rule(BOLL+",\"openSide\":true"),bars,List.of(),null,List.of(),null);
        // then
        assertThat(all).anyMatch(t->t.side()==1);
        assertThat(open).noneMatch(t->t.side()==1);
    }
    @Test
    void 가격선이_뚫은_방향으로_늘어서지_않았으면_따라가지_않는다() {
        // given 100에 오래 머물다 위로 뚫고, 앞서 크게 내려와 긴 평균은 아직 위에 있다
        double[] high=new double[60];
        java.util.Arrays.fill(high,120);
        var earlier=java.util.stream.IntStream.range(0,60).mapToObj(i->new FuturesPaper.Minute(LocalTime.of(14,0).plusMinutes(i),high[i],high[i],high[i],high[i])).toList();
        var bars=flatThen(101,102,103,104,102,100,100);
        // when 짧은 두 선만 볼 때와, 전날까지 걸친 긴 선까지 볼 때
        var near=FuturesPaper.runAll(rule(BOLL+",\"lines\":[2,4]"),bars,List.of(),null,earlier,null);
        var far=FuturesPaper.runAll(rule(BOLL+",\"lines\":[2,4,90]"),bars,List.of(),null,earlier,null);
        // then
        assertThat(near).anyMatch(t->t.side()==1);
        assertThat(far).noneMatch(t->t.side()==1);
        assertThatThrownBy(()->rule(BOLL+",\"lines\":[4,2]")).isInstanceOf(IllegalArgumentException.class);
    }
    @Test
    void 첫_가격선이_1이면_종가가_긴_선을_넘어선_쪽_돌파만_따라간다() {
        // given 전날은 90에 있었고 오늘은 100에 있다가, 아래로 99까지 뚫지만 긴 평균선보다는 위다
        var earlier=java.util.stream.IntStream.range(0,60).mapToObj(i->new FuturesPaper.Minute(LocalTime.of(14,0).plusMinutes(i),90,90,90,90)).toList();
        var bars=flatThen(99,98.9,99,100,101,102);
        // when
        var all=FuturesPaper.runAll(rule(BOLL),bars,List.of(),null,earlier,null);
        var far=FuturesPaper.runAll(rule(BOLL+",\"lines\":[1,60]"),bars,List.of(),null,earlier,null);
        // then 아래쪽은 넘기고 위쪽만 남는다
        assertThat(all).anyMatch(t->t.side()==-1).anyMatch(t->t.side()==1);
        assertThat(far).anyMatch(t->t.side()==1).noneMatch(t->t.side()==-1);
    }
    @Test
    void 오늘_새_고점까지_넘은_돌파만_따라가는_규칙은_앞선_고점_아래의_돌파를_넘긴다() {
        // given 아침에 한 번 102까지 갔다. 101로 뚫은 것은 그 아래고, 나중에 103으로 뚫은 것은 그 위다
        double[] path=new double[30];
        java.util.Arrays.fill(path,100);
        path[0]=101;path[8]=103;path[9]=103.5;path[10]=104;
        var bars=new ArrayList<>(flatThen(path));
        bars.set(5,new Minute(LocalTime.of(8,50),100,102,100,100.1));
        // when
        var all=FuturesPaper.runAll(rule(BOLL),bars,List.of(),null,List.of(),null);
        var fresh=FuturesPaper.runAll(rule(BOLL+",\"fresh\":true"),bars,List.of(),null,List.of(),null);
        // then
        assertThat(all).anyMatch(t->t.side()==1&&t.entryAt().equals(LocalTime.of(9,26)));
        assertThat(fresh).filteredOn(t->t.side()==1).extracting(FuturesPaper.Trade::entryAt).containsExactly(LocalTime.of(9,34));
    }
    private static final String BOLL="\"type\":\"BOLL\",\"step\":1,\"lookback\":5,\"lean\":1.5,\"range\":2,\"side\":1,\"stop\":3,\"hold\":60";

    @Test
    void 밴드를_뚫으면_따라가고_평균선을_되넘으면_나오며_하루에_여러_번_한다() {
        // given 09:25에 101로 뚫고 올라 104까지 갔다가 100으로 내려온 뒤 96까지 뚫고 내려간다
        var r=rule(BOLL);
        // when
        var all=FuturesPaper.runAll(r,flatThen(101,102,103,104,102,100,100,100,100,100,99,98,97,96),List.of(),null,List.of(),null);
        // then 첫 거래는 뚫은 다음 봉에 사서 평균선 아래로 마감한 다음 봉에 판다
        var first=all.stream().filter(t->t.entryAt().equals(LocalTime.of(9,26))).findFirst().orElseThrow();
        assertThat(first.side()).isEqualTo(1);
        assertThat(first.reason()).isEqualTo("평균선");
        assertThat(all).anyMatch(t->t.side()==-1&&t.points()>0);
        for(int i=1;i<all.size();i++)assertThat(all.get(i).entryAt()).isAfterOrEqualTo(all.get(i-1).exitAt());
    }

    @Test
    void 전날_봉이_있으면_개장_직후부터_밴드를_쓴다() {
        // given 전날은 잔잔했고 오늘은 첫 봉들부터 오른다
        var r=rule(BOLL);
        var today=bars(100,100,101,102,103,104);
        // when
        var with=FuturesPaper.runAll(r,today,List.of(),null,flatThen(100),null);
        var without=FuturesPaper.runAll(r,today.subList(0,30),List.of(),null,List.of(),null);
        // then
        assertThat(with.getFirst().entryAt()).isEqualTo(LocalTime.of(8,48));
        assertThat(without.getFirst().side()).isZero();
    }

    @Test
    void 방향_참고_규칙은_방향이_맞고_벽까지_남았을_때만_들어간다() {
        // given 위로 뚫는 날, 벽까지 5P 넘게 남아야 하는 규칙
        var r=rule(BOLL+",\"guide\":true,\"rise\":5");
        var b=flatThen(101,102,103,104);
        var day=LocalDate.of(2027,1,5);
        // when / then 방향이 위이고 벽이 멀거나 이미 넘었으면 들어간다
        for(var ok:List.of(new FuturesPaper.Guide(day,90,110,1),new FuturesPaper.Guide(day,90,110,0),new FuturesPaper.Guide(day,90,99,0)))
            assertThat(FuturesPaper.runAll(r,b,List.of(),null,List.of(),ok)).anyMatch(t->t.side()==1&&t.entryAt().equals(LocalTime.of(9,26)));
        // 방향이 아래이거나 벽이 가깝거나 자료가 없으면 들어가지 않는다
        for(var no:List.of(new FuturesPaper.Guide(day,90,110,-1),new FuturesPaper.Guide(day,90,104,0)))
            assertThat(FuturesPaper.runAll(r,b,List.of(),null,List.of(),no)).noneMatch(t->t.side()==1&&t.entryAt().equals(LocalTime.of(9,26)));
        assertThat(FuturesPaper.runAll(r,b,List.of(),null,List.of(),null).getFirst().reason()).isEqualTo("방향 자료 없음");
    }

    @Test
    void 방향은_그날까지의_가장_최근_것을_쓰고_이레가_넘으면_버린다() {
        // given
        byte[] file="{\"format\":\"f2r-direction/1\",\"days\":[{\"from\":\"2027-01-04\",\"low\":90,\"high\":110},{\"from\":\"2027-01-06\",\"low\":95,\"high\":115,\"side\":1}]}".getBytes(StandardCharsets.UTF_8);
        // when / then
        assertThat(FuturesPaper.guide(file,LocalDate.of(2027,1,5)).high()).isEqualTo(110);
        assertThat(FuturesPaper.guide(file,LocalDate.of(2027,1,13)).side()).isEqualTo(1);
        assertThat(FuturesPaper.guide(file,LocalDate.of(2027,1,14))).isNull();
        assertThat(FuturesPaper.guide(file,LocalDate.of(2027,1,3))).isNull();
        assertThatThrownBy(()->FuturesPaper.guide("{\"format\":\"f2r-direction/1\",\"days\":[{\"from\":\"2027-01-04\",\"low\":9,\"high\":1}]}".getBytes(),LocalDate.of(2027,1,5))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 시가에서_정한_폭만큼_떨어진_선에_닿으면_되돌아오는_쪽으로_들어간다() {
        // given 시가 100, 폭 2%. 다섯 번째 봉까지는 보지 않고 08:51 봉에서 102에 닿은 뒤 100으로 돌아온다
        var r=rule("\"type\":\"BAND\",\"range\":5,\"rise\":2,\"side\":-1,\"stop\":3,\"hold\":4");
        // when
        var t=FuturesPaper.run(r,bars(100,103,100,100,100,100,102,102,101,100,100),List.of(),null);
        // then
        assertThat(t.side()).isEqualTo(-1);
        assertThat(t.entryAt()).isEqualTo(LocalTime.of(8,52));
        assertThat(t.points()).isEqualTo(2);
    }

    @Test
    void 돌아서는_것을_확인하는_규칙은_선에_닿아도_기다렸다가_들어간다() {
        // given 102에 닿은 뒤 104까지 더 가고, 1% 넘게 돌아선 봉(102.5)이 나온 다음 100까지 내려온다
        var r=rule("\"type\":\"BAND\",\"range\":3,\"rise\":2,\"turn\":1,\"side\":-1,\"stop\":3,\"hold\":4");
        // when
        var t=FuturesPaper.run(r,bars(100,100,100,102,103,104,103.5,102.5,101.5,101,100),List.of(),null);
        // then 103.5는 덜 돌아서서 지나치고, 102.5 봉이 끝난 다음 봉에 들어간다
        assertThat(t.side()).isEqualTo(-1);
        assertThat(t.entryAt()).isEqualTo(LocalTime.of(8,53));
        assertThat(t.points()).isEqualTo(2.5);
    }

    @Test
    void 조용하던_폭을_벗어나면_다음_봉에_따라간다() {
        // given 08:46~08:50 폭은 100~101이고 08:52 봉이 102로 벗어난다
        var r=rule("\"type\":\"WINDOW\",\"at\":\"08:50\",\"lookback\":4,\"range\":5,\"side\":1,\"stop\":3,\"hold\":3");
        // when
        var t=FuturesPaper.run(r,bars(100,101,100,101,100,101,101,102,103,104),List.of(),null);
        var calm=FuturesPaper.run(r,bars(100,101,100,101,100,101,101),List.of(),null);
        // then
        assertThat(t.entryAt()).isEqualTo(LocalTime.of(8,53));
        assertThat(t.points()).isEqualTo(2);
        assertThat(calm).isEqualTo(FuturesPaper.NONE);
    }

    @Test
    void 만기날과_전날_규칙은_그날에만_본다() {
        // given 2027-01-11(월)은 만기날, 01-08(금)은 그 전 거래일, 01-12(화)는 둘 다 아니다
        String body="\"type\":\"BAND\",\"range\":5,\"rise\":1,\"side\":-1,\"hold\":4,\"days\":";
        var expiry=rule(body+"\"EXPIRY\"");
        var eve=rule(body+"\"EVE\"");
        LocalDate mon=LocalDate.of(2027,1,11), fri=LocalDate.of(2027,1,8), tue=LocalDate.of(2027,1,12);
        // when / then
        assertThat(List.of(expiry.on(mon),expiry.on(fri),expiry.on(tue))).containsExactly(true,false,false);
        assertThat(List.of(eve.on(mon),eve.on(fri),eve.on(tue))).containsExactly(false,true,false);
    }

    @Test
    void 초반이_한쪽으로_치우친_날만_그쪽으로_들어간다() {
        // given 앞 5분 동안 움직인 크기가 폭의 0.6배를 넘어야 한다
        var r=rule("\"type\":\"LEAN\",\"lookback\":5,\"lean\":0.6,\"side\":1,\"stop\":0,\"hold\":10");
        // when 한쪽으로 오른 날과 올랐다 돌아온 날
        var one=FuturesPaper.run(r,bars(101,102,103,104,105,106,107),List.of(),null);
        var back=FuturesPaper.run(r,bars(101,104,105,102,101,106,107),List.of(),null);
        // then
        assertThat(one.side()).isEqualTo(1);
        assertThat(one.entryAt()).isEqualTo(LocalTime.of(8,50));
        assertThat(back).isEqualTo(FuturesPaper.NONE);
    }

    @Test
    void 폭이나_치우침_값이_없는_규칙은_받지_않는다() {
        // given / when / then
        assertThatThrownBy(()->rule("\"type\":\"BAND\",\"range\":5,\"side\":-1,\"hold\":4")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->rule("\"type\":\"LEAN\",\"lookback\":5,\"side\":1,\"hold\":4")).isInstanceOf(IllegalArgumentException.class);
        assertThat(rule("\"type\":\"BAND\",\"range\":5,\"rise\":1,\"side\":-1,\"hold\":4,\"days\":\"EXPIRY\"").days()).isEqualTo("EXPIRY");
        assertThatThrownBy(()->rule("\"type\":\"BAND\",\"range\":5,\"rise\":1,\"side\":-1,\"hold\":4,\"days\":\"HOLIDAY\"")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 큰_밴드의_반대쪽에서_돌아서는_돌파만_따라간다() {
        // given 전날은 130에서 100까지 내려왔고, 오늘 100 언저리에서 위로 뚫는다. 반대로 전날 70에서 올라왔으면 큰 밴드 위쪽이다
        var today=flatThen(100.5,101,101.5,102,102);
        java.util.function.IntFunction<List<Minute>> before=from->{
            List<Minute> out=new ArrayList<>();
            for(int i=0;i<100;i++){double c=from+(100-from)*i/99.0;out.add(new Minute(LocalTime.of(8,45).plusMinutes(i),c,c,c,c));}
            return out;
        };
        var turn=rule(BOLL+",\"wideStep\":20,\"wide\":-0.1");
        // when
        var falling=FuturesPaper.runAll(turn,today,List.of(),null,before.apply(130),null);
        var rising=FuturesPaper.runAll(turn,today,List.of(),null,before.apply(70),null);
        var none=FuturesPaper.runAll(turn,today,List.of(),null,List.of(),null);
        // then 큰 봉이 모자라면 들어가지 않는다
        assertThat(falling).anyMatch(t->t.side()==1);
        assertThat(rising).noneMatch(t->t.side()==1);
        assertThat(none).containsExactly(FuturesPaper.NONE);
    }

    @Test
    void 선에_걸어_두는_규칙은_닿은_값에_들어가_밴드_밖에서_끝나면_나온다() {
        // given 위로 뚫고 계속 간다
        var bars=flatThen(101,102,102,102);
        // when
        var first=FuturesPaper.runAll(rule(BOLL+",\"mode\":\"FADE\""),bars,List.of(),null,List.of(),null).stream()
            .filter(t->t.entryAt().equals(LocalTime.of(9,25))).findFirst().orElseThrow();
        // then 선 값에 판 뒤 봉이 밖에서 끝나 다음 시가에 손실로 나온다
        assertThat(first.side()).isEqualTo(-1);
        assertThat(first.entry()).isBetween(100.1,100.35);
        assertThat(first.reason()).isEqualTo("돌파");
        assertThat(first.exitAt()).isEqualTo(LocalTime.of(9,26));
        assertThat(first.points()).isNegative();
    }

    @Test
    void 양쪽_매매는_볼린저_밴드_규칙에만_쓴다() {
        // given / when / then
        assertThatThrownBy(()->rule("\"type\":\"CLOCK\",\"at\":\"08:50\",\"lookback\":5,\"side\":1,\"hold\":5,\"mode\":\"BOTH\"")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->rule(BOLL+",\"mode\":\"OTHER\"")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 가격선과_밴드_선이_함께_움직이기_시작한_봉_뒤에_그쪽으로_들어간다() {
        // given 잔잔하다가 조금씩 이어서 오르고, 위아래를 뒤집은 것은 이어서 내린다
        double[] up=new double[30], down=new double[30];
        for(int i=0;i<30;i++){up[i]=100+Math.min(i,20)*.3;down[i]=200.1-up[i];}
        String ride=BOLL+",\"lines\":[2,3,4],\"ride\":0.6";
        // when
        var rising=FuturesPaper.runAll(rule(ride),flatThen(up),List.of(),null,List.of(),null);
        var falling=FuturesPaper.runAll(rule(ride),flatThen(down),List.of(),null,List.of(),null);
        var still=FuturesPaper.runAll(rule(ride),flatThen(100,100.1,100,100.1),List.of(),null,List.of(),null);
        // then 함께 가는 동안에는 한 번만 들어간다
        assertThat(rising).filteredOn(t->t.entryAt().isBefore(LocalTime.of(9,45))&&t.entryAt().isAfter(LocalTime.of(9,26))).extracting(FuturesPaper.Trade::side).containsExactly(1);
        assertThat(falling).filteredOn(t->t.entryAt().isBefore(LocalTime.of(9,45))&&t.entryAt().isAfter(LocalTime.of(9,26))).extracting(FuturesPaper.Trade::side).containsExactly(-1);
        assertThat(still).noneMatch(t->t.entryAt()!=null&&t.entryAt().isAfter(LocalTime.of(9,30)));
    }

    @Test
    void 함께_움직이는_자리_규칙은_가격선이_둘_이상이고_양쪽_매매가_아닐_때만_받는다() {
        // given / when / then
        assertThatThrownBy(()->rule(BOLL+",\"ride\":0.6")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->rule(BOLL+",\"lines\":[2,4],\"ride\":-1")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->rule(BOLL+",\"lines\":[2,4],\"ride\":0.6,\"mode\":\"BOTH\"")).isInstanceOf(IllegalArgumentException.class);
    }
}
