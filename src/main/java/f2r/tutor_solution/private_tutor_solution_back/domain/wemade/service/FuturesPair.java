package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import com.fasterxml.jackson.databind.JsonNode;
import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service.FuturesPaper.Minute;
import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service.KospiFuturesCollector.ChartDay;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 볼밴 차트 아래에 함께 그릴 콜·풋 한 쌍(원장 지시 2027-01-01). 지금 선물 가격에 가장 가까운 행사가의 1분봉을 증권사에서 받고,
 * 못 받으면 5분마다 모아 둔 콜·풋 표의 가격으로 잇는다. 조회만 한다.
 */
@Component
class FuturesPair {
    private static final double KEEP=2.0;
    private final WemadeKisClient kis;
    private final KospiFuturesCollector market;
    private final JdbcTemplate db;
    FuturesPair(WemadeKisClient kis,KospiFuturesCollector market,JdbcTemplate db){this.kis=kis;this.market=market;this.db=db;}

    record Choice(String code,String name,LocalDate day) {}
    /** minute이 거짓이면 5분마다 모은 가격으로 이은 것이다. */
    record Side(String code,boolean minute,List<ChartDay> days) {}
    record View(List<Choice> choices,String expiry,Double strike,Side call,Side put) {}
    private static final View EMPTY=new View(List.of(),null,null,null,null);

    /** 하루 한 종목의 봉. full이면 개장까지 다 받은 것이고, at은 마지막으로 받은 때. */
    private static final class Bars {
        final TreeMap<LocalTime,Minute> rows=new TreeMap<>();
        boolean full, minute=true;
        LocalDateTime at;
    }
    private final Map<String,Bars> cache=new HashMap<>();

    synchronized View view(LocalDateTime now,double price,String expiry,Double strike) {
        LocalDate today=now.toLocalDate();
        var latest=db.queryForList("""
            SELECT b.trade_date,b.expiry_code,b.expiry_name,b.expiry_date,b.csv_gz FROM futures_option_boards b
            JOIN (SELECT trade_date,expiry_code,MAX(taken_at) taken_at FROM futures_option_boards
                  WHERE trade_date=(SELECT MAX(trade_date) FROM futures_option_boards) GROUP BY trade_date,expiry_code) x
              ON x.trade_date=b.trade_date AND x.expiry_code=b.expiry_code AND x.taken_at=b.taken_at
            WHERE b.expiry_date>=? ORDER BY b.expiry_date""",today);
        if(latest.isEmpty())return EMPTY;
        var choices=latest.stream().map(r->new Choice(r.get("expiry_code").toString(),r.get("expiry_name").toString(),date(r.get("expiry_date")))).toList();
        var row=latest.stream().filter(r->r.get("expiry_code").equals(expiry)).findFirst().orElse(latest.getFirst());
        String chosen=row.get("expiry_code").toString();
        Map<Double,String[]> codes=codes(text((byte[])row.get("csv_gz")));
        if(codes.isEmpty())return new View(choices,chosen,null,null,null);
        double at=strike!=null&&chosen.equals(expiry)&&codes.containsKey(strike)&&Math.abs(strike-price)<=KEEP?strike
            :codes.keySet().stream().min(java.util.Comparator.comparingDouble(k->Math.abs(k-price))).orElseThrow();
        LocalDate day=today;
        while(!KospiFuturesData.trading(day)||day.equals(today)&&now.toLocalTime().isBefore(KospiFuturesData.session(day).start()))day=day.minusDays(1);
        LocalDate before=day.minusDays(1);
        while(!KospiFuturesData.trading(before))before=before.minusDays(1);
        cache.keySet().removeIf(k->!k.startsWith(now.toLocalDate()+"|"));
        String[] pair=codes.get(at);
        return new View(choices,chosen,at,side(now,before,day,chosen,at,"C",pair[0]),side(now,before,day,chosen,at,"P",pair[1]));
    }

    private Side side(LocalDateTime now,LocalDate before,LocalDate day,String expiry,double strike,String kind,String code) {
        List<ChartDay> out=new ArrayList<>();
        boolean minute=true;
        for(LocalDate d:List.of(before,day)) {
            Bars b=bars(now,d,expiry,strike,kind,code);
            if(b.rows.isEmpty())continue;
            minute&=b.minute;
            LocalTime start=KospiFuturesData.session(d).start();
            out.add(new ChartDay(d,start,b.rows.values().stream().map(m->new double[]{Duration.between(start,m.time()).toMinutes(),m.open(),m.high(),m.low(),m.close(),m.volume()}).toList()));
        }
        return new Side(code,minute,out);
    }

    private Bars bars(LocalDateTime now,LocalDate day,String expiry,double strike,String kind,String code) {
        Bars b=cache.computeIfAbsent(now.toLocalDate()+"|"+day+code,k->new Bars());
        var hours=KospiFuturesData.session(day);
        boolean live=day.equals(now.toLocalDate())&&!now.toLocalTime().isAfter(hours.end().plusMinutes(1));
        long age=b.at==null?Long.MAX_VALUE:Duration.between(b.at,now).toSeconds();
        if(b.full&&b.minute&&!live&&b.at.isAfter(day.atTime(hours.end()))||age<(b.minute?8:60))return b;
        LocalTime until=live?now.toLocalTime().withSecond(0).withNano(0):hours.end().plusMinutes(1), cursor=until;
        // 처음에는 개장까지 거슬러 받고, 그 뒤로는 지난번에 받은 데까지만 받는다.
        LocalTime back=b.full&&b.minute&&!b.rows.isEmpty()?b.rows.lastKey():hours.start();
        boolean got=false;
        for(int page=0;page<7;page++) {
            LocalTime first=page(day,code,hours.start(),until,cursor,b.rows);
            if(first==null)break;
            got=true;
            if(!first.isAfter(back)||!first.isBefore(cursor)){b.full=true;break;}
            cursor=first;
        }
        if(!got&&b.rows.isEmpty()||!b.minute&&!got) {
            b.minute=false;b.full=true;
            collected(day,expiry,strike,kind,b.rows);
        } else if(got)b.minute=true;
        b.at=now;
        return b;
    }

    /** cursor까지의 1분봉 한 묶음을 into에 넣고 가장 이른 시각을 돌려준다. 못 받으면 null. */
    private LocalTime page(LocalDate day,String code,LocalTime start,LocalTime until,LocalTime cursor,Map<LocalTime,Minute> into) {
        if(!market.active())return null;
        try {
            Thread.sleep(200);
            String date=day.format(KospiFuturesData.DAY);
            LocalTime first=null;
            for(JsonNode n:kis.optionMinutePage(code,date,cursor.format(KospiFuturesData.TIME)).orElseThrow().path("output2")) {
                if(!date.equals(n.path("stck_bsop_date").asText("").trim()))continue;
                LocalTime t=LocalTime.parse(n.path("stck_cntg_hour").asText("").trim(),KospiFuturesData.TIME);
                if(t.isBefore(start)||!t.isBefore(until))continue;
                double open=value(n,"futs_oprc"), high=value(n,"futs_hgpr"), low=value(n,"futs_lwpr"), close=value(n,"futs_prpr");
                if(first==null||t.isBefore(first))first=t;
                if(low>0)into.put(t,new Minute(t,open,high,low,close,n.path("cntg_vol").asLong(0)));
            }
            return first;
        } catch(InterruptedException e){Thread.currentThread().interrupt();return null;
        } catch(RuntimeException e){return null;}
    }
    private static double value(JsonNode n,String key){return Double.parseDouble(n.path(key).asText("").trim());}

    /** 5분마다 모아 둔 표에서 그 행사가의 가격만 뽑는다. */
    private void collected(LocalDate day,String expiry,double strike,String kind,TreeMap<LocalTime,Minute> into) {
        LocalTime start=KospiFuturesData.session(day).start();
        for(byte[] gz:db.queryForList("SELECT csv_gz FROM futures_option_boards WHERE trade_date=? AND expiry_code=? ORDER BY taken_at",byte[].class,day,expiry))
            for(String line:text(gz).split("\n")) {
                String[] x=line.split(",",-1);
                if(x.length<8||!kind.equals(x[4])||x[7].isEmpty()||Double.parseDouble(x[5])!=strike)continue;
                LocalTime t=LocalTime.parse(x[1],KospiFuturesData.TIME);
                double p=Double.parseDouble(x[7]);
                if(p>0&&!t.isBefore(start))into.put(t,new Minute(t,p,p,p,p));
            }
    }
    /** 행사가마다 [콜 코드, 풋 코드]. 둘 다 있는 행사가만. */
    private static Map<Double,String[]> codes(String csv) {
        Map<Double,String[]> out=new HashMap<>();
        for(String line:csv.split("\n")) {
            String[] x=line.split(",",-1);
            if(x.length>6&&!x[6].isEmpty())out.computeIfAbsent(Double.valueOf(x[5]),k->new String[2])["C".equals(x[4])?0:1]=x[6];
        }
        Collection<String[]> all=out.values();
        all.removeIf(p->p[0]==null||p[1]==null);
        return out;
    }
    private static String text(byte[] gz) {
        try(var in=new GZIPInputStream(new ByteArrayInputStream(gz))){return new String(in.readAllBytes(),StandardCharsets.UTF_8);}
        catch(IOException e){throw new java.io.UncheckedIOException(e);}
    }
    private static LocalDate date(Object v){return v instanceof LocalDate d?d:LocalDate.parse(v.toString().substring(0,10));}
}
