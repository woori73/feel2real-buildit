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
    /** 만기 하나. series는 옵션 전광판의 시장 구분(빈 값 월물, WKM 위클리 월, WKI 위클리 목), code는 만기 연월 또는 연월주차. */
    record Expiry(LocalDate day,String name,String series,String code) {}
    // 평일 휴장일. 2027년은 공휴일 규정으로 적었고 한국거래소 공지가 나오면 맞춘다.
    private static final Map<Integer,Set<Integer>> CLOSED=Map.of(
        2026,Set.of(101,216,217,218,302,501,505,525,603,717,817,924,925,1005,1009,1225,1231),
        2027,Set.of(101,208,209,301,505,513,719,816,914,915,916,1004,1011,1227,1231));
    static boolean trading(LocalDate d) {
        if(d.getDayOfWeek().getValue()>5)return false;
        int md=d.getMonthValue()*100+d.getDayOfMonth();
        return !CLOSED.getOrDefault(d.getYear(),Set.of(1225,1231)).contains(md);
    }
    /** day부터 앞으로 열흘 안의 만기를 가까운 순서로. 월·목요일이며 쉬는 날이면 앞 거래일로 당긴다. */
    static List<Expiry> expiries(LocalDate day) {
        List<Expiry> out=new ArrayList<>();
        for(LocalDate d=day;d.isBefore(day.plusDays(15));d=d.plusDays(1)) {
            boolean monday=d.getDayOfWeek()==DayOfWeek.MONDAY;
            if(!monday&&d.getDayOfWeek()!=DayOfWeek.THURSDAY)continue;
            int week=(d.getDayOfMonth()+6)/7;
            LocalDate last=d;
            while(!trading(last))last=last.minusDays(1);
            if(last.isBefore(day)||last.isAfter(day.plusDays(10)))continue;
            if(!monday&&week==2)out.add(new Expiry(last,"월물","",d.format(DateTimeFormatter.ofPattern("yyyyMM"))));
            else out.add(new Expiry(last,monday?"위클리 월":"위클리 목",monday?"WKM":"WKI",d.format(DateTimeFormatter.ofPattern("yyMM"))+String.format("%02d",week)));
        }
        out.sort(Comparator.comparing(Expiry::day));
        return out;
    }
    /** 장중에 모을 콜·풋 표. 가까운 만기 둘과, 그 안에 없으면 다가오는 월물. */
    static List<Expiry> boards(LocalDate day) {
        List<Expiry> out=new ArrayList<>(expiries(day).stream().limit(2).toList());
        for(LocalDate d=day;out.stream().noneMatch(x->x.name().equals("월물"));d=d.plusDays(1))
            expiries(d).stream().filter(x->x.name().equals("월물")).findFirst().ifPresent(out::add);
        return out;
    }
    static boolean expiryDay(LocalDate day) {
        return trading(day)&&expiries(day).stream().anyMatch(x->x.day().equals(day));
    }
    /** 만기날이 아니면서 다음 거래일이 만기날인 날. */
    static boolean eveDay(LocalDate day) {
        if(!trading(day)||expiryDay(day))return false;
        LocalDate next=day.plusDays(1);
        while(!trading(next))next=next.plusDays(1);
        return expiryDay(next);
    }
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
