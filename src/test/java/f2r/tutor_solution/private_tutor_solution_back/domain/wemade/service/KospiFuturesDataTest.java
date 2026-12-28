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
        var c=new KospiFuturesCollector(null,"","","");
        assert c.code(d.withDayOfMonth(10)).equals("A01612");
        assert c.code(d.withDayOfMonth(11)).equals("A01703");
        assert c.code(d.withDayOfMonth(25))==null;
    }
}
