package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;

/** Domain logic is independent of credentials, transport and order APIs. */
final class KospiFuturesData {
    static final LocalTime OPEN = LocalTime.of(8,45);
    static final LocalTime CLOSE = LocalTime.of(15,45);
    static final DateTimeFormatter DAY = DateTimeFormatter.BASIC_ISO_DATE;
    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HHmmss").withResolverStyle(java.time.format.ResolverStyle.STRICT);
    record Bar(LocalTime time, BigDecimal open, BigDecimal high, BigDecimal low, BigDecimal close, long volume) {}
    record Book(LocalTime time, BigDecimal bid, BigDecimal ask, long bidSize, long askSize) {}
    record Day(List<Bar> bars, int pages, String status) {}

    static String contract(String code) {
        if (code == null || !code.matches("(?:A01|101)[A-Z0-9](?:03|06|09|12)"))
            throw new IllegalArgumentException("Invalid KOSPI200 quarterly contract");
        return code;
    }
    static BigDecimal price(String raw) {
        BigDecimal p = new BigDecimal(raw);
        if (p.signum() <= 0 || p.remainder(new BigDecimal("0.05")).signum()!=0)
            throw new IllegalArgumentException("Invalid price");
        return p.stripTrailingZeros();
    }
    static Book book(Function<String,String> f) {
        Book q = new Book(LocalTime.parse(f.apply("aspr_acpt_hour"), TIME),
            price(f.apply("futs_bidp1")), price(f.apply("futs_askp1")),
            Long.parseLong(f.apply("bidp_rsqn1")),Long.parseLong(f.apply("askp_rsqn1")));
        if(q.bid().compareTo(q.ask())>=0 || q.bidSize()<=0 || q.askSize()<=0)
            throw new IllegalArgumentException("Unavailable book");
        return q;
    }
    static Day read(LocalDate day, Function<String,List<Function<String,String>>> fetch) {
        TreeMap<LocalTime,Bar> rows = new TreeMap<>();
        boolean exam=day.equals(LocalDate.of(2026,11,19));
        LocalTime start=exam || day.equals(LocalDate.of(2026,1,2)) ? OPEN.plusHours(1) : OPEN;
        LocalTime end=exam ? CLOSE.plusHours(1) : CLOSE;
        LocalTime cursor=end;
        for(int page=1;page<=8;page++) {
            List<Function<String,String>> batch=fetch.apply(cursor.format(TIME));
            if(batch==null)return new Day(List.copyOf(rows.values()),page,"UPSTREAM_ERROR");
            int size=rows.size();
            for(var f:batch) {
                if(!day.format(DAY).equals(f.apply("stck_bsop_date")))continue;
                LocalTime t=LocalTime.parse(f.apply("stck_cntg_hour"),TIME);
                if(t.isBefore(start)||t.isAfter(end)||t.getSecond()!=0)continue;
                Bar b=new Bar(t,price(f.apply("futs_oprc")),price(f.apply("futs_hgpr")),
                    price(f.apply("futs_lwpr")),price(f.apply("futs_prpr")),Long.parseLong(f.apply("cntg_vol")));
                if(b.volume()<0||b.high().compareTo(b.open().max(b.close()))<0
                        ||b.low().compareTo(b.open().min(b.close()))>0)
                    throw new IllegalArgumentException("Invalid OHLCV");
                Bar old=rows.putIfAbsent(t,b);
                if(old!=null&&!old.equals(b))throw new IllegalArgumentException("Conflicting bar");
            }
            if(rows.size()==size || !rows.firstKey().isAfter(start)) {
                return new Day(List.copyOf(rows.values()),page,rows.isEmpty()?"NO_DATA":"OBSERVED");
            }
            cursor=rows.firstKey().minusSeconds(1);
        }
        return new Day(List.copyOf(rows.values()),8,"PAGE_LIMIT");
    }
    private KospiFuturesData(){}
}
