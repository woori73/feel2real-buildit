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
    record Session(LocalTime start, LocalTime end, LocalTime last) {}
    // 수능일은 개장·마감이 한 시간씩 늦다. 해마다 날짜를 더한다.
    private static final Set<LocalDate> EXAM_DAYS=Set.of(LocalDate.of(2025,11,13),LocalDate.of(2026,11,19),LocalDate.of(2027,11,18));
    /** 그날의 개장·마감과, 끊김 없이 봉이 있어야 하는 마지막 분. 새해 첫 거래일은 한 시간 늦게 열고, 분기 만기일은 15:20에 끝난다. */
    static Session session(LocalDate day) {
        boolean exam=EXAM_DAYS.contains(day);
        LocalDate first=day.withDayOfYear(2);
        while(first.getDayOfWeek().getValue()>5)first=first.plusDays(1);
        boolean expiry=day.getMonthValue()%3==0
            &&day.equals(day.with(java.time.temporal.TemporalAdjusters.dayOfWeekInMonth(2,DayOfWeek.THURSDAY)));
        LocalTime end=exam?CLOSE.plusHours(1):CLOSE;
        return new Session(exam||day.equals(first)?OPEN.plusHours(1):OPEN,end,expiry?LocalTime.of(15,19):end.minusMinutes(11));
    }
    /** 개장부터 마지막 연속 거래 분까지 하나도 빠지지 않았는지. */
    static boolean complete(LocalDate day,Collection<LocalTime> times) {
        Session s=session(day);
        Set<LocalTime> have=new HashSet<>(times);
        for(LocalTime t=s.start();!t.isAfter(s.last());t=t.plusMinutes(1))if(!have.contains(t))return false;
        return true;
    }
    private static Day day(LocalDate day,TreeMap<LocalTime,Bar> rows,int page) {
        return new Day(List.copyOf(rows.values()),page,
            rows.isEmpty()?"NO_DATA":complete(day,rows.keySet())?"OBSERVED":"PARTIAL");
    }
    static Day read(LocalDate day, Function<String,List<Function<String,String>>> fetch) {
        TreeMap<LocalTime,Bar> rows = new TreeMap<>();
        LocalTime start=session(day).start(), end=session(day).end();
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
                return day(day,rows,page);
            }
            cursor=rows.firstKey().minusSeconds(1);
        }
        return new Day(List.copyOf(rows.values()),8,"PAGE_LIMIT");
    }
    private KospiFuturesData(){}
}
