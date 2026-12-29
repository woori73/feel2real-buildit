package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.time.*;
import java.util.function.Function;
import static org.assertj.core.api.Assertions.assertThat;
import static f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service.KospiFuturesData.*;
class KospiFuturesDataTest {
    static Function<String,String> row(String day,String time,String price){
        return Map.of("stck_bsop_date",day,"stck_cntg_hour",time,"futs_oprc","800","futs_prpr",price,
            "futs_hgpr","802","futs_lwpr","799","cntg_vol","4")::get;
    }
    static void reject(Runnable action){
        try{action.run();throw new AssertionError("should reject");}catch(IllegalArgumentException expected){}
    }
    @org.junit.jupiter.api.Test void validatesQuotesAndPagination() {
        LocalDate d=LocalDate.of(2026,12,4);
        var seen=new ArrayList<String>();
        Day result=read(d,t->{
            seen.add(t);
            return seen.size()==1?List.of(row("20261204","154500","801"),row("20261204","150000","800"),
                 row("20261203","154500","801")):List.of(row("20261204","150000","800"),row("20261204","084500","800"));
        });
        assert seen.equals(List.of("154500","145959"));
        assert result.bars().size()==3 && result.bars().getFirst().time().equals(OPEN);
        assert read(d,t->null).status().equals("UPSTREAM_ERROR");
        assert read(d,t->List.of()).status().equals("NO_DATA");
        assert read(d,t->List.of(row("20261204","153000","800"))).pages()==2;
        reject(()->read(d,t->List.of(row("20261204","153000","800"),row("20261204","153000","801"))));
        reject(()->read(d,t->List.of(row("20261204","132000","805"))));
        reject(()->contract("112040"));reject(()->contract("201W09"));reject(()->contract("A01611"));
        assert contract("A01612").equals("A01612");
        Map<String,String> f=new HashMap<>(Map.of("aspr_acpt_hour","090001","futs_bidp1","801.05","futs_askp1","801.10","askp_rsqn1","5","bidp_rsqn1","3"));
        assert book(f::get).bidSize()==3;
        f.put("futs_bidp1","801.15");reject(()->book(f::get));
        f.put("futs_bidp1","0");reject(()->book(f::get));
        var c=new KospiFuturesCollector(null,null,null,"","","");
        assert c.code(d.withDayOfMonth(10)).equals("A01612");
        assert c.code(d.withDayOfMonth(11)).equals("A01703");
        assert c.code(d.withDayOfMonth(25))==null;
        assert c.code(LocalDate.of(2025,12,11)).equals("101W12") && c.code(LocalDate.of(2025,12,12)).equals("A01603");
        assert c.code(LocalDate.of(2026,7,17))==null;
        assert c.code(LocalDate.of(2026,3,12)).equals("A01603");
        assert c.code(LocalDate.of(2026,3,13)).equals("A01606");
        assert c.code(LocalDate.of(2026,6,12)).equals("A01609");
        assert c.code(LocalDate.of(2026,9,11)).equals("A01612");
        Day exam=read(LocalDate.of(2026,11,19),t->{
            assert t.equals("164500");
            return List.of(row("20261119","084500","801"), row("20261119","094500","801"),
                row("20261119","164500","801"));
        });
        assert exam.bars().size()==2 && exam.bars().getLast().time().equals(LocalTime.of(16,45));
    }

    static List<LocalTime> minutes(String from,String to) {
        List<LocalTime> out=new ArrayList<>();
        for(LocalTime t=LocalTime.parse(from);!t.isAfter(LocalTime.parse(to));t=t.plusMinutes(1))out.add(t);
        return out;
    }
    @org.junit.jupiter.api.Test void 하루치가_다_찼는지_날마다_다른_장_시간으로_판단한다() {
        // given 보통날, 만기일, 새해 첫 거래일, 수능일
        LocalDate normal=LocalDate.of(2026,12,4), expiry=LocalDate.of(2026,12,10);
        LocalDate newYear=LocalDate.of(2027,1,4), exam=LocalDate.of(2027,11,18);
        // when 각 날의 연속 거래 분을 모두 넣거나 하나를 뺀다
        var missing=minutes("08:45","15:34"); missing.remove(LocalTime.of(10,0));
        // then
        assert complete(normal,minutes("08:45","15:34"));
        assert !complete(normal,missing) && !complete(normal,minutes("09:10","15:34")) && !complete(normal,List.of());
        assert complete(expiry,minutes("08:45","15:19")) && !complete(normal,minutes("08:45","15:19"));
        assert complete(newYear,minutes("09:45","15:34")) && !complete(LocalDate.of(2027,1,5),minutes("09:45","15:34"));
        assert complete(exam,minutes("09:45","16:34")) && !complete(exam,minutes("09:45","15:34"));
        assert session(exam).end().equals(LocalTime.of(16,45));
    }
    @org.junit.jupiter.api.Test void 일부만_받은_날은_완성으로_보지_않는다() {
        // given 09:10부터만 돌아온 응답
        LocalDate d=LocalDate.of(2026,12,4);
        // when
        Day got=read(d,t->List.of(row("20261204","091000","800"),row("20261204","154500","800")));
        // then
        assert got.status().equals("PARTIAL") && got.bars().size()==2;
    }

    @Test
    void 만기날은_월요일과_목요일이고_둘째_목요일은_월물이며_쉬는_날이면_앞으로_당긴다() {
        // given / when 2027년 1월 첫 두 주
        var x=KospiFuturesData.expiries(java.time.LocalDate.of(2027,1,5));
        // then
        assertThat(x).extracting(KospiFuturesData.Expiry::toString).containsExactly(
            "Expiry[day=2027-01-07, name=위클리 목, series=WKI, code=270101]",
            "Expiry[day=2027-01-11, name=위클리 월, series=WKM, code=270102]",
            "Expiry[day=2027-01-14, name=월물, series=, code=202701]");
        // 2026-12-31은 쉬는 날이라 30일로, 월물이 부처님오신날인 2027년 5월은 12일로 당긴다
        assertThat(KospiFuturesData.expiryDay(java.time.LocalDate.of(2026,12,30))).isTrue();
        assertThat(KospiFuturesData.expiryDay(java.time.LocalDate.of(2026,12,31))).isFalse();
        assertThat(KospiFuturesData.expiryDay(java.time.LocalDate.of(2027,5,12))).isTrue();
        assertThat(KospiFuturesData.expiryDay(java.time.LocalDate.of(2027,1,5))).isFalse();
    }

    @Test
    void 콜풋_표는_가까운_만기_둘과_월물을_모은다() {
        // given 월물 만기가 두 주 넘게 남은 날과 만기주
        var far=KospiFuturesData.boards(java.time.LocalDate.of(2027,1,18));
        var near=KospiFuturesData.boards(java.time.LocalDate.of(2027,1,11));
        // when / then
        assertThat(far).extracting(KospiFuturesData.Expiry::code).containsExactly("270103","270103","202702");
        assertThat(far).extracting(KospiFuturesData.Expiry::series).containsExactly("WKM","WKI","");
        assertThat(near).extracting(KospiFuturesData.Expiry::code).containsExactly("270102","202701");
    }
}
