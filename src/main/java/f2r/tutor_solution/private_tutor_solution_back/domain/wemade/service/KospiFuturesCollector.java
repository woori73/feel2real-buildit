package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import static f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service.KospiFuturesData.*;

/** Private data collection. No public route, trading or account requests. */
@Component

public class KospiFuturesCollector {
    private static final Logger log=LoggerFactory.getLogger(KospiFuturesCollector.class);
    private static final ZoneId KST=ZoneId.of("Asia/Seoul");
    private final WemadeKisClient kis;
    private final FuturesArchive archive;
    private final FuturesPaperBook paper;
    private final Object bookLock=new Object();
    private final String directory, schedule, history;

    public KospiFuturesCollector(WemadeKisClient kis, FuturesArchive archive, FuturesPaperBook paper,
            @Value("${codi.kis.futures.directory:${user.home}/.f2r-futures}") String directory,
            @Value("${codi.kis.futures.contracts:}") String schedule,
            @Value("${codi.kis.futures.history:}") String history) {
        this.kis=kis; this.archive=archive; this.paper=paper; this.directory=directory; this.schedule=schedule; this.history=history;
    }

    @Value("${codi.kis.futures.enabled:true}")
    boolean enabled=true;
    private final Map<LocalDate,String> status=new java.util.concurrent.ConcurrentHashMap<>();
    YearMonth month(){
        return history.isBlank()?YearMonth.now(KST):YearMonth.parse(history);
    }
    boolean active(){return enabled && kis.isConfigured();}
    // KRX weekday closures in 2026. Other years still require a dated KIS response.
    private static final Set<Integer> CLOSED_2026=Set.of(
        101,216,217,218,302,501,505,525,603,717,817,924,925,1005,1009,1225,1231);

    String code(LocalDate d) {
        if(d.getDayOfWeek().getValue()>5)return null;
        if(schedule.isBlank()) {
            if(d.getYear()==2026 && CLOSED_2026.contains(d.getMonthValue()*100+d.getDayOfMonth()))return null;
            if(d.getMonthValue()==12 && (d.getDayOfMonth()==25 || d.getDayOfMonth()==31))return null;
            YearMonth q=YearMonth.of(d.getYear(),3*((d.getMonthValue()+2)/3));
            if(d.isAfter(q.atDay(1).with(java.time.temporal.TemporalAdjusters.dayOfWeekInMonth(2,DayOfWeek.THURSDAY))))
                q=q.plusMonths(3);
            // 2025년 월물은 옛 코드 체계(연도 글자 W)를 쓴다.
            if(q.getYear()==2025)return contract(String.format(Locale.ROOT,"101W%02d",q.getMonthValue()));
            if(q.getYear()<2025||q.getYear()>2029)return null;
            return contract(String.format(Locale.ROOT,"A01%d%02d",q.getYear()%10,q.getMonthValue()));
        }
        String selected=null;
        for(String item:schedule.split(",")) {
            String[] p=item.trim().split(":");
            if(p.length!=3)throw new IllegalArgumentException("Invalid contract schedule");
            if(!d.isBefore(LocalDate.parse(p[0]))&&!d.isAfter(LocalDate.parse(p[1]))) {
                if(selected!=null)throw new IllegalArgumentException("Overlapping contracts");
                selected=contract(p[2]);
            }
        }
        return selected;
    }

    private Path file(LocalDate day,String symbol,String suffix) throws IOException {
        Path root=Path.of(directory);
        if(!root.isAbsolute())throw new IOException("Absolute path required");
        if(Files.notExists(root))Files.createDirectory(root,java.nio.file.attribute.PosixFilePermissions.asFileAttribute(
                java.nio.file.attribute.PosixFilePermissions.fromString("rwx------")));
        if( !Files.isDirectory(root,LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Private directory required");
        Path target=root.resolve(day+"-"+contract(symbol)+"-"+suffix+".csv");
        if(Files.isSymbolicLink(target))throw new IOException("Symlink");
        return target;
    }
    private static JsonNode first(JsonNode node) { return node.isArray()?node.path(0):node; }
    private static void checkCode(JsonNode root,String requested) {
        String code=first(root.path("output1")).path("futs_shrn_iscd").asText("").trim();
        if(!code.isEmpty()&&!code.equals(requested))throw new IllegalStateException("Wrong contract");
    }

    @Scheduled(cron="*/10 * 8-16 * * MON-FRI",zone="Asia/Seoul")
    public void snapshot() {
        synchronized(bookLock) {saveBook();}
    }
    private void saveBook() {
        try {
            LocalDateTime now=LocalDateTime.now(KST);
            Session hours=session(now.toLocalDate());
            if(now.toLocalTime().isBefore(hours.start())||now.toLocalTime().isAfter(hours.end().plusSeconds(2)))return;
            String symbol=code(now.toLocalDate());
            if(symbol==null||!active())return;
            JsonNode root=kis.futuresBook(symbol).orElseThrow();
            checkCode(root,symbol);
            JsonNode q=first(root.path("output2"));
            Book b=book(k->q.path(k).asText("").trim());
            LocalDateTime received=LocalDateTime.now(KST);
            long age=Duration.between(received.toLocalDate().atTime(b.time()),received).toMillis();
            if(age<0||age>5000||b.time().isBefore(hours.start())||b.time().isAfter(hours.end()))return;
            Path target=file(received.toLocalDate(),symbol,"book");
            String line=received+","+b.time().format(TIME)+","+b.bid().toPlainString()+","+
                b.ask().toPlainString()+","+b.bidSize()+","+b.askSize()+"\n";
            if(Files.notExists(target))line="received_kst,exchange_hhmmss,bid,ask,bid_size,ask_size\n"+line;
            Files.writeString(target,line,StandardCharsets.UTF_8,StandardOpenOption.CREATE,StandardOpenOption.APPEND);
        } catch(Exception e) {log.warn("KIS futures snapshot skipped: {}",e.getClass().getSimpleName());}
    }

    private List<Function<String,String>> page(LocalDate d,String symbol,String time) {
        try {Thread.sleep(300);} catch(InterruptedException e){Thread.currentThread().interrupt();return null;}
        JsonNode root=kis.futuresMinutePage(symbol,d.format(DAY),time).orElse(null);
        if(root==null)return null;
        checkCode(root,symbol);
        JsonNode arr=root.path("output2");
        if(!arr.isArray())return null;
        List<Function<String,String>> out=new ArrayList<>();
        for(JsonNode n:arr)out.add(key->n.path(key).asText("").trim());
        return out;
    }

    synchronized void collect(LocalDate d) {
        try {
            String symbol=code(d);
            if(symbol==null||!active())return;
            Path target=file(d,symbol,"bars");
            List<String> saved=Files.exists(target)?Files.readAllLines(target):List.of();
            if(complete(d,times(saved)))return;
            status.put(d,"LOADING");
            Day result=read(d,t->page(d,symbol,t));
            status.put(d,result.status());
            if(!"OBSERVED".equals(result.status()))log.warn("KIS futures {} {} rows={}",d,result.status(),result.bars().size());
            // 일부만 받은 날도 남기되, 다음 수집 때 다시 받아 더 많이 받은 쪽으로 바꾼다.
            if(result.bars().size()<=Math.max(0,saved.size()-1))return;
            StringBuilder csv=new StringBuilder("date_kst,exchange_hhmmss,open,high,low,close,volume\n");
            for(Bar b:result.bars())csv.append(d).append(',').append(b.time().format(TIME)).append(',')
                    .append(b.open().toPlainString()).append(',').append(b.high().toPlainString()).append(',')
                    .append(b.low().toPlainString()).append(',').append(b.close().toPlainString()).append(',')
                    .append(b.volume()).append('\n');
            Path tmp=Files.createTempFile(target.getParent(),"kis-",".tmp");
            try {
                Files.writeString(tmp,csv);
                Files.move(tmp,target,StandardCopyOption.REPLACE_EXISTING);
            } finally {Files.deleteIfExists(tmp);}
            backup(d,"bars");
            log.info("KIS futures {} {} rows={} pages={}",d,result.status(),result.bars().size(),result.pages());
        } catch(Exception e) {status.put(d,"ERROR");log.warn("KIS futures {} skipped: {}",d,e.getClass().getSimpleName());}
    }

    /** 지금 최우선 호가. 못 받으면 null. */
    FuturesPaper.Quote quote(String symbol) {
        try {
            JsonNode root=kis.futuresBook(symbol).orElseThrow();
            checkCode(root,symbol);
            JsonNode q=first(root.path("output2"));
            Book b=book(k->q.path(k).asText("").trim());
            return new FuturesPaper.Quote(b.time(),b.bid().doubleValue(),b.ask().doubleValue());
        } catch(RuntimeException e){return null;}
    }

    /** 오늘 개장부터 until 직전 분까지 끝난 봉. 하나라도 비면 빈 목록. */
    List<FuturesPaper.Minute> finished(LocalDate day,String symbol,LocalTime until) {
        try {
            JsonNode root=kis.futuresMinutePage(symbol,day.format(DAY),until.format(TIME)).orElseThrow();
            checkCode(root,symbol);
            LocalTime start=session(day).start();
            var found=new TreeMap<LocalTime,FuturesPaper.Minute>();
            for(JsonNode n:root.path("output2")) {
                if(!day.format(DAY).equals(n.path("stck_bsop_date").asText("").trim()))continue;
                LocalTime t=LocalTime.parse(n.path("stck_cntg_hour").asText("").trim(),TIME);
                if(t.isBefore(start)||!t.isBefore(until))continue;
                found.put(t,new FuturesPaper.Minute(t,price(n.path("futs_oprc").asText().trim()).doubleValue(),price(n.path("futs_hgpr").asText().trim()).doubleValue(),
                    price(n.path("futs_lwpr").asText().trim()).doubleValue(),price(n.path("futs_prpr").asText().trim()).doubleValue()));
            }
            return found.size()==Duration.between(start,until).toMinutes()?List.copyOf(found.values()):List.of();
        } catch(RuntimeException e){return List.of();}
    }

    static List<LocalTime> times(List<String> csv) {
        return csv.stream().skip(1).map(x->LocalTime.parse(x.split(",")[1],TIME)).toList();
    }
    private static boolean closed(LocalDate d,LocalDateTime now) {
        return now.isAfter(d.atTime(session(d).end()).plusMinutes(19));
    }

    /** 장이 끝난 뒤 세 번. 지난 일주일 가운데 덜 받은 날도 함께 다시 받는다. */
    @Scheduled(cron="0 5 16,17,20 * * MON-FRI",zone="Asia/Seoul")
    public void afterClose(){
        LocalDateTime now=LocalDateTime.now(KST);
        for(LocalDate d=now.toLocalDate();d.isAfter(now.toLocalDate().minusDays(7));d=d.minusDays(1)) {
            if(!closed(d,now))continue;
            collect(d);
            backup(d,"book");
            try {
                var bars=rows(d,"bars");
                if(complete(d,times(bars)))paper.record(d,bars,rows(d,"book"),closeBefore(d));
            } catch(Exception e){log.warn("KIS futures {} paper skipped: {}",d,e.getClass().getSimpleName());}
        }
    }

    /** 직전 거래일의 같은 월물 주간 종가. 월물이 바뀌었거나 마감 봉이 없으면 null. */
    Double closeBefore(LocalDate day) throws IOException {
        for(LocalDate d=day.minusDays(1);d.isAfter(day.minusDays(12));d=d.minusDays(1)) {
            var bars=rows(d,"bars");
            if(bars.size()<2)continue;
            String[] last=bars.getLast().split(",");
            return code(day).equals(code(d))&&LocalTime.parse(last[1],TIME).equals(session(d).end())?Double.valueOf(last[5]):null;
        }
        return null;
    }

    /** 서버가 바뀌어도 남도록 DB에 같은 내용을 둔다. 실패해도 수집은 계속한다. */
    private void backup(LocalDate d,String kind) {
        try {
            var lines=rows(d,kind);
            if(lines.size()>1)archive.save(d,kind,code(d),lines);
        } catch(Exception e){log.warn("KIS futures {} {} backup skipped: {}",d,kind,e.getClass().getSimpleName());}
    }
    private void restore(LocalDate d,String kind) {
        try {
            Path target=file(d,code(d),kind);
            int have=Files.exists(target)?Files.readAllLines(target).size()-1:0;
            int kept=archive.rows(d,kind);
            if(have>kept)backup(d,kind);
            else if(have==0&&kept>0)Files.writeString(target,archive.read(d,kind));
        } catch(Exception e){log.warn("KIS futures {} {} restore skipped: {}",d,kind,e.getClass().getSimpleName());}
    }

    @EventListener(ApplicationReadyEvent.class)
    public void startHistory() {
        if(!active())return;
        try {
            YearMonth month=month();
            LocalDate today=LocalDate.now(KST);
            Thread.startVirtualThread(()->{
                // Most recent dates first. An explicit history month retains single-month semantics.
                // 한 해 전 자료까지 받아 두고, 연달아 열흘 빈 응답이면 더 오래된 것은 없다고 보고 멈춘다.
                LocalDate first=history.isBlank()?month.atDay(1).withDayOfYear(1).minusYears(1):month.atDay(1);
                int empty=0;
                LocalDate last=month.atEndOfMonth().isBefore(today)?month.atEndOfMonth():today;
                for(LocalDate d=last; !d.isBefore(first);d=d.minusDays(1)) {
                    if(code(d)==null)continue;
                    if(!closed(d,LocalDateTime.now(KST)))continue;
                    restore(d,"bars");restore(d,"book");
                    try {
                        if(complete(d,times(rows(d,"bars"))))continue;
                    } catch(IOException e) {
                        log.warn("KIS history storage unavailable");
                        return;
                    }
                    collect(d);
                    if("UPSTREAM_ERROR".equals(status.get(d))){
                        try {Thread.sleep(2500);}catch(InterruptedException e){Thread.currentThread().interrupt();return;}
                        collect(d);
                    }
                    empty="OBSERVED".equals(status.get(d))||"PARTIAL".equals(status.get(d))?0:empty+1;
                    if(empty>=10&&d.getYear()<today.getYear())break;
                    try {Thread.sleep(500);} catch(InterruptedException e){Thread.currentThread().interrupt();break;}
                }
            });
        } catch(Exception e){log.warn("KIS futures history disabled: {}",e.getClass().getSimpleName());}
    }

    void exportBars(YearMonth m,boolean year,java.io.PrintWriter out) throws IOException {
        LocalDate first=year ? m.atDay(1).withDayOfYear(1) : m.atDay(1);
        LocalDate last=year ? m.withMonth(12).atEndOfMonth() : m.atEndOfMonth();
        out.println("contract,date,time,open,high,low,close,volume");
        for(LocalDate d=first;!d.isAfter(last);d=d.plusDays(1)){
            var lines=rows(d,"bars");
            if(lines.size()<2)continue;
            String symbol=code(d);
            for(int i=1;i<lines.size();i++)out.println(symbol+","+lines.get(i));
        }
    }

    List<String> rows(LocalDate date,String kind) throws IOException {
        if(!Set.of("bars","book").contains(kind))throw new IllegalArgumentException();
        String symbol=code(date);
        if(symbol==null)return List.of();
        Path path=file(date,symbol,kind);
        return Files.exists(path)?Files.readAllLines(path):List.of();
    }
    record Summary(LocalDate date,String symbol,int bars,int books,int gaps,String state){}
    List<Summary> report(YearMonth month) throws IOException {
        List<Summary> out=new ArrayList<>();
        for(LocalDate d=month.atDay(1);!d.isAfter(month.atEndOfMonth())&&!d.isAfter(LocalDate.now(KST));d=d.plusDays(1)){
            String symbol=code(d);
            if(symbol==null)continue;
            var bars=rows(d,"bars");
            var books=rows(d,"book");
            int gaps=0;
            for(int i=2;i<bars.size();i++){
                LocalTime a=LocalTime.parse(bars.get(i-1).split(",")[1],TIME);
                LocalTime b=LocalTime.parse(bars.get(i).split(",")[1],TIME);
                gaps+=Math.max(0,(int)Duration.between(a,b).toMinutes()-1);
            }
            out.add(new Summary(d,symbol,Math.max(0,bars.size()-1),Math.max(0,books.size()-1),gaps,
                bars.size()>1?complete(d,times(bars))?"OBSERVED":"PARTIAL":status.getOrDefault(d,active()?"WAIT":"OFF")));
        }
        return out;
    }
}
