package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;
import java.util.*;
import java.time.*;
import java.util.function.Function;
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
}
