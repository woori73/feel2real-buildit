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
    private final String directory, schedule, history;

    public KospiFuturesCollector(WemadeKisClient kis,
            @Value("${codi.kis.futures.directory:${user.home}/.f2r-futures}") String directory,
            @Value("${codi.kis.futures.contracts:}") String schedule,
            @Value("${codi.kis.futures.history:}") String history) {
        this.kis=kis; this.directory=directory; this.schedule=schedule; this.history=history;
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
            if(q.getYear()<2026||q.getYear()>2029)return null;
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

    @Scheduled(cron="0 * 8-15 * * MON-FRI",zone="Asia/Seoul")
    public synchronized void snapshot() {
        try {
            LocalDateTime now=LocalDateTime.now(KST);
            if(now.toLocalTime().isBefore(OPEN)||now.toLocalTime().isAfter(CLOSE.plusSeconds(2)))return;
            String symbol=code(now.toLocalDate());
            if(symbol==null||!active())return;
            JsonNode root=kis.futuresBook(symbol).orElseThrow();
            checkCode(root,symbol);
            JsonNode q=first(root.path("output2"));
            Book b=book(k->q.path(k).asText("").trim());
            LocalDateTime received=LocalDateTime.now(KST);
            long age=Duration.between(received.toLocalDate().atTime(b.time()),received).toMillis();
            if(age<0||age>5000||b.time().isBefore(OPEN)||b.time().isAfter(CLOSE))return;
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
            if(Files.exists(target))return;
            status.put(d,"LOADING");
            Day result=read(d,t->page(d,symbol,t));
            status.put(d,result.status());
            if(!"OBSERVED".equals(result.status())) {
                log.warn("KIS futures {} {}", d,result.status());return;
            }
            StringBuilder csv=new StringBuilder("date_kst,exchange_hhmmss,open,high,low,close,volume\n");
            for(Bar b:result.bars())csv.append(d).append(',').append(b.time().format(TIME)).append(',')
                    .append(b.open().toPlainString()).append(',').append(b.high().toPlainString()).append(',')
                    .append(b.low().toPlainString()).append(',').append(b.close().toPlainString()).append(',')
                    .append(b.volume()).append('\n');
            Path tmp=Files.createTempFile(target.getParent(),"kis-",".tmp");
            try {
                Files.writeString(tmp,csv);
                Files.move(tmp,target);
            } finally {Files.deleteIfExists(tmp);}
            log.info("KIS futures {} observed rows={} pages={} coverage unchecked",d,result.bars().size(),result.pages());
        } catch(Exception e) {status.put(d,"ERROR");log.warn("KIS futures {} skipped: {}",d,e.getClass().getSimpleName());}
    }

    @Scheduled(cron="0 5 16 * * MON-FRI",zone="Asia/Seoul")
    public void afterClose(){collect(LocalDate.now(KST));}

    @EventListener(ApplicationReadyEvent.class)
    public void startHistory() {
        if(!active())return;
        try {
            YearMonth month=month();
            LocalDate today=LocalDate.now(KST);
            Thread.startVirtualThread(()->{
                // Most recent dates first. An explicit history month retains single-month semantics.
                LocalDate first=history.isBlank()?month.atDay(1).withDayOfYear(1):month.atDay(1);
                LocalDate last=month.atEndOfMonth().isBefore(today)?month.atEndOfMonth():today;
                for(LocalDate d=last; !d.isBefore(first);d=d.minusDays(1)) {
                    if(code(d)==null)continue;
                    if(d.equals(today)&&LocalTime.now(KST).isBefore(LocalTime.of(16,5)))continue;
                    try {
                        if(Files.exists(file(d,code(d),"bars")))continue;
                    } catch(IOException e) {
                        log.warn("KIS history storage unavailable");
                        return;
                    }
                    collect(d);
                    if("UPSTREAM_ERROR".equals(status.get(d))){
                        try {Thread.sleep(2500);}catch(InterruptedException e){Thread.currentThread().interrupt();return;}
                        collect(d);
                    }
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
                bars.size()>1?"OBSERVED":status.getOrDefault(d,active()?"WAIT":"OFF")));
        }
        return out;
    }
}
