package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead.EachServer;
import jakarta.annotation.PreDestroy;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 코스피200 선물의 체결 하나하나를 장중 내내 남긴다(futures_ticks). 1분봉으로는 알 수 없는 1분 안의 순서를 보기 위한 것이다.
 * 이미 열려 있는 KIS 실시간 연결에 한 종목을 더 듣는다. 시세만 받고 주문·계좌 기능은 없다.
 */
@Component
class FuturesTicks {
    /** 지수선물 실시간 체결(KIS 공식 open-trading-api). 한 건이 50칸이다. */
    static final String TR="H0IFCNT0";
    static final int FIELDS=50;
    static final String HEADER="date_kst,exchange_hhmmss,received_kst,price,qty,bid,ask,bid_size,ask_size,total_volume\n";
    private static final int MAX_WAITING=200_000;
    private static final ZoneId KST=ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter RECEIVED=DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
    private static final Logger log=LoggerFactory.getLogger(FuturesTicks.class);
    private final KospiFuturesCollector market;
    private final JdbcTemplate db;
    private final List<Tick> waiting=new ArrayList<>();
    FuturesTicks(KospiFuturesCollector market,JdbcTemplate db){this.market=market;this.db=db;}

    record Tick(LocalDate day,String contract,LocalTime at,int qty,int total,String line){}

    /** 오늘 들을 월물 코드. 쉬는 날이거나 수집이 꺼져 있으면 null. */
    String contract(LocalDate day){return market.active()?market.code(day):null;}

    /** 실시간 묶음 하나. 여러 건이 이어 붙어 오면 모두 나눠 적는다. */
    void accept(int count,String payload,LocalDateTime received) {
        String[] f=payload.split("\\^",-1);
        int size=count>0&&f.length%count==0?f.length/count:FIELDS;
        if(size<38)return;
        String today=contract(received.toLocalDate());
        var got=new ArrayList<Tick>();
        for(int i=0;i+size<=f.length;i+=size) {
            Tick t=tick(f,i,received);
            if(t!=null&&t.contract().equals(today))got.add(t);
        }
        synchronized(waiting){if(waiting.size()<MAX_WAITING)waiting.addAll(got);}
    }

    /** 숫자가 아닌 칸이 있는 줄은 버린다. */
    private static Tick tick(String[] f,int i,LocalDateTime received) {
        String code=f[i].trim(), time=f[i+1].trim();
        String[] v={f[i+5].trim(),f[i+9].trim(),f[i+35].trim(),f[i+34].trim(),f[i+37].trim(),f[i+36].trim(),f[i+10].trim()};
        for(String x:v)if(!x.matches("\\d{1,9}(\\.\\d{1,4})?"))return null;
        try {
            LocalTime at=LocalTime.parse(time,KospiFuturesData.TIME);
            return new Tick(received.toLocalDate(),code,at,(int)Double.parseDouble(v[1]),(int)Double.parseDouble(v[6]),
                received.toLocalDate()+","+time+","+received.format(RECEIVED)+","+String.join(",",v)+"\n");
        } catch(java.time.DateTimeException e){return null;}
    }

    @EachServer
    @Scheduled(cron="5 * 8-16 * * MON-FRI",zone="Asia/Seoul")
    public void everyMinute(){save();}

    /** 서버가 꺼질 때 아직 저장하지 않은 것도 남긴다. */
    @PreDestroy
    public void save() {
        List<Tick> part;
        synchronized(waiting) {
            if(waiting.isEmpty())return;
            part=new ArrayList<>(waiting);
            waiting.clear();
        }
        // 날이나 월물이 섞이는 일은 없지만, 섞여도 한 줄에 합치지 않는다.
        part.stream().collect(java.util.stream.Collectors.groupingBy(t->t.day()+t.contract(),java.util.LinkedHashMap::new,java.util.stream.Collectors.toList()))
            .values().forEach(this::store);
    }
    private void store(List<Tick> part) {
        try {
            var csv=new StringBuilder();
            part.forEach(t->csv.append(t.line()));
            db.update("INSERT INTO futures_ticks(trade_date,saved_at,contract,first_at,last_at,line_count,contracts,total_volume,csv_gz) VALUES (?,?,?,?,?,?,?,?,?)",
                part.getFirst().day(),LocalDateTime.now(KST),part.getFirst().contract(),part.getFirst().at(),part.getLast().at(),part.size(),
                part.stream().mapToInt(Tick::qty).sum(),part.stream().mapToInt(Tick::total).max().orElse(0),zip(csv.toString()));
        } catch(Exception e) {
            // 다음 분에 함께 다시 저장한다.
            synchronized(waiting){if(waiting.size()<MAX_WAITING)waiting.addAll(0,part);}
            log.warn("선물 체결 {}건 저장 미룸: {}",part.size(),e.getClass().getSimpleName());
        }
    }

    /** 날짜별 받은 건수. contracts가 total_volume보다 작으면 그만큼 못 받은 것이다. */
    List<Map<String,Object>> summary(YearMonth month) {
        return db.queryForList("""
            SELECT trade_date,MIN(first_at) first_at,MAX(last_at) last_at,SUM(line_count) ticks,SUM(contracts) contracts,MAX(total_volume) total_volume
            FROM futures_ticks WHERE trade_date BETWEEN ? AND ? GROUP BY trade_date ORDER BY trade_date DESC
            """,month.atDay(1),month.atEndOfMonth());
    }

    /** 그날 from~to 사이가 든 1분 묶음들을 시각 순서로 잇는다. */
    void export(LocalDate day,LocalTime from,LocalTime to,OutputStream out) throws IOException {
        out.write(HEADER.getBytes(StandardCharsets.UTF_8));
        for(byte[] part:db.queryForList("SELECT csv_gz FROM futures_ticks WHERE trade_date=? AND last_at>=? AND first_at<=? ORDER BY saved_at",byte[].class,day,from,to))
            new GZIPInputStream(new ByteArrayInputStream(part)).transferTo(out);
    }
    private static byte[] zip(String text) throws IOException {
        var bytes=new ByteArrayOutputStream();
        try(var gz=new GZIPOutputStream(bytes)){gz.write(text.getBytes(StandardCharsets.UTF_8));}
        return bytes.toByteArray();
    }
}
