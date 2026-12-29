package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import com.fasterxml.jackson.databind.JsonNode;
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
 * 외국인·기관·개인이 코스피200 선물, 콜, 풋을 그날 얼마나 사고팔았는지(그 시각까지의 누계) 장중 1분마다 모은다(futures_investor_flows).
 * 증권사가 당일 값만 주므로 모은 날부터만 쌓인다. 조회만 하며 주문·계좌 기능은 없다.
 */
@Component
class InvestorFlows {
    static final String HEADER="date_kst,time_kst,product,investor,sell_qty,buy_qty,sell_amount_mn,buy_amount_mn\n";
    /** market·code는 KIS FHPTJ04030000의 시장구분·업종구분. */
    record Product(String market,String code,String name){}
    static final List<Product> PRODUCTS=List.of(new Product("K2I","F001","선물"),new Product("K2I","OC01","콜"),new Product("K2I","OP01","풋"),
        new Product("WKM","OC05","위클리 월 콜"),new Product("WKM","OP05","위클리 월 풋"),new Product("WKI","OC04","위클리 목 콜"),new Product("WKI","OP04","위클리 목 풋"));
    /** 외국인, 개인, 기관계, 그 아래 금융투자·투신·사모·은행·보험·종금·연기금, 기타단체, 기타법인. */
    static final List<String> INVESTORS=List.of("frgn","prsn","orgn","scrt","ivtr","pe_fund","bank","insu","mrbn","fund","etc_orgt","etc_corp");
    private static final Map<String,String> SHOWN=Map.of("frgn","외국인","prsn","개인","scrt","금융투자");
    private static final ZoneId KST=ZoneId.of("Asia/Seoul");
    private static final Logger log=LoggerFactory.getLogger(InvestorFlows.class);
    private final WemadeKisClient kis;
    private final KospiFuturesCollector market;
    private final JdbcTemplate db;
    InvestorFlows(WemadeKisClient kis,KospiFuturesCollector market,JdbcTemplate db){this.kis=kis;this.market=market;this.db=db;}

    @Scheduled(cron="35 * 8-16 * * MON-FRI",zone="Asia/Seoul")
    public void tick(){collect(LocalDateTime.now(KST));}

    void collect(LocalDateTime now) {
        LocalDate day=now.toLocalDate();
        if(!market.active()||!KospiFuturesData.trading(day))return;
        var hours=KospiFuturesData.session(day);
        if(now.toLocalTime().isBefore(hours.start())||now.toLocalTime().isAfter(hours.end().plusMinutes(6)))return;
        LocalTime at=now.toLocalTime().withSecond(0).withNano(0);
        var csv=new StringBuilder();
        try {
            for(Product p:PRODUCTS) {
                Thread.sleep(300);
                kis.investorFlow(p.market(),p.code()).ifPresent(root->csv.append(lines(day,at,p,root)));
            }
            if(csv.isEmpty()){log.warn("투자자별 매매 {} 빈 응답",at);return;}
            db.update("INSERT IGNORE INTO futures_investor_flows(trade_date,taken_at,line_count,csv_gz) VALUES (?,?,?,?)",day,at,(int)csv.chars().filter(c->c=='\n').count(),zip(csv.toString()));
        } catch(InterruptedException e){Thread.currentThread().interrupt();
        } catch(Exception e){log.warn("투자자별 매매 건너뜀: {}",e.getClass().getSimpleName());}
    }

    /** 사고판 것이 하나도 없는 줄은 버린다. 정수가 아닌 값이 섞인 줄도 버린다. */
    static String lines(LocalDate day,LocalTime at,Product p,JsonNode root) {
        JsonNode output=root.path("output"), row=output.isArray()?output.path(0):output;
        var out=new StringBuilder();
        for(String who:INVESTORS) {
            var values=new ArrayList<String>();
            for(String field:List.of("_seln_vol","_shnu_vol","_seln_tr_pbmn","_shnu_tr_pbmn"))values.add(row.path(who+field).asText("").trim());
            if(!values.stream().allMatch(v->v.matches("\\d{1,15}"))||values.stream().allMatch(v->Long.parseLong(v)==0))continue;
            out.append(day).append(',').append(at.format(KospiFuturesData.TIME)).append(',').append(p.code()).append(',').append(who).append(',').append(String.join(",",values)).append('\n');
        }
        return out.toString();
    }

    List<Map<String,Object>> summary(YearMonth month) {
        return db.queryForList("""
            SELECT trade_date,MIN(taken_at) first_at,MAX(taken_at) last_at,COUNT(*) minutes,SUM(line_count) line_count FROM futures_investor_flows
            WHERE trade_date BETWEEN ? AND ? GROUP BY trade_date ORDER BY trade_date DESC
            """,month.atDay(1),month.atEndOfMonth());
    }

    /** 순매수 한 줄. quantity는 계약, amount는 백만원이며 모두 산 것에서 판 것을 뺀 값. */
    record Net(String day,String time,String product,String investor,long quantity,long amount){}

    /** 가장 최근에 받은 외국인·금융투자·개인의 순매수. */
    List<Net> latest() throws IOException {
        var out=new ArrayList<Net>();
        for(byte[] part:db.queryForList("SELECT csv_gz FROM futures_investor_flows ORDER BY trade_date DESC,taken_at DESC LIMIT 1",byte[].class))
            for(String line:new String(new GZIPInputStream(new ByteArrayInputStream(part)).readAllBytes(),StandardCharsets.UTF_8).split("\n")) {
                String[] f=line.split(",");
                if(!SHOWN.containsKey(f[3]))continue;
                String name=PRODUCTS.stream().filter(p->p.code().equals(f[2])).map(Product::name).findFirst().orElse(f[2]);
                out.add(new Net(f[0],f[1],name,SHOWN.get(f[3]),Long.parseLong(f[5])-Long.parseLong(f[4]),Long.parseLong(f[7])-Long.parseLong(f[6])));
            }
        return out;
    }

    void export(LocalDate day,LocalTime from,LocalTime to,OutputStream out) throws IOException {
        out.write(HEADER.getBytes(StandardCharsets.UTF_8));
        for(byte[] part:db.queryForList("SELECT csv_gz FROM futures_investor_flows WHERE trade_date=? AND taken_at BETWEEN ? AND ? ORDER BY taken_at",byte[].class,day,from,to))
            new GZIPInputStream(new ByteArrayInputStream(part)).transferTo(out);
    }
    private static byte[] zip(String text) throws IOException {
        var bytes=new ByteArrayOutputStream();
        try(var gz=new GZIPOutputStream(bytes)){gz.write(text.getBytes(StandardCharsets.UTF_8));}
        return bytes.toByteArray();
    }
}
