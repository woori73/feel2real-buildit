package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import com.fasterxml.jackson.databind.JsonNode;
import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service.KospiFuturesData.Expiry;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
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
 * 코스피200 옵션 콜·풋 표(행사가별 가격, 남은 계약 수, 거래량)를 장중 5분마다 모은다(futures_option_boards).
 * 만기 결제 흐름 연구용이며 조회만 한다. 주문·계좌 기능은 없다.
 */
@Component
class OptionBoards {
    static final String HEADER="date_kst,time_kst,expiry,expiry_date,side,strike,code,price,bid,ask,volume,open_interest,open_interest_change,iv,delta,day_open,day_high,day_low\n";
    private static final ZoneId KST=ZoneId.of("Asia/Seoul");
    private static final Logger log=LoggerFactory.getLogger(OptionBoards.class);
    private final WemadeKisClient kis;
    private final KospiFuturesCollector market;
    private final JdbcTemplate db;
    OptionBoards(WemadeKisClient kis,KospiFuturesCollector market,JdbcTemplate db){this.kis=kis;this.market=market;this.db=db;}

    @Scheduled(cron="20 */5 8-16 * * MON-FRI",zone="Asia/Seoul")
    public void tick(){collect(LocalDateTime.now(KST));}

    void collect(LocalDateTime now) {
        LocalDate day=now.toLocalDate();
        if(!market.active()||!KospiFuturesData.trading(day))return;
        var hours=KospiFuturesData.session(day);
        if(now.toLocalTime().isBefore(hours.start())||now.toLocalTime().isAfter(hours.end().plusMinutes(6)))return;
        LocalTime at=now.toLocalTime().withSecond(0).withNano(0);
        for(Expiry x:KospiFuturesData.boards(day)) {
            try {
                Thread.sleep(1100);
                String csv=lines(day,at,x,kis.optionBoard(x.series(),x.code()).orElseThrow());
                if(csv.isEmpty()){log.warn("콜·풋 표 {} {} 빈 응답",x.name(),x.code());continue;}
                db.update("INSERT IGNORE INTO futures_option_boards(trade_date,taken_at,expiry_code,expiry_name,expiry_date,line_count,csv_gz) VALUES (?,?,?,?,?,?,?)",
                    day,at,x.series()+x.code(),x.name(),x.day(),(int)csv.lines().count(),zip(csv));
            } catch(InterruptedException e){Thread.currentThread().interrupt();return;
            } catch(Exception e){log.warn("콜·풋 표 {} {} 건너뜀: {}",x.name(),x.code(),e.getClass().getSimpleName());}
        }
    }

    /** 거래도 남은 계약도 없는 행사가는 버린다. 값은 숫자인 것만 적는다. */
    static String lines(LocalDate day,LocalTime at,Expiry x,JsonNode root) {
        var out=new StringBuilder();
        for(String side:List.of("C","P"))for(JsonNode n:root.path("C".equals(side)?"output1":"output2")) {
            String volume=number(n,"acml_vol"), open=number(n,"hts_otst_stpl_qty"), strike=number(n,"acpr");
            if(strike.isEmpty()||zero(volume)&&zero(open))continue;
            String code=n.path("optn_shrn_iscd").asText("").trim();
            out.append(day).append(',').append(at.format(KospiFuturesData.TIME)).append(',').append(x.series()).append(x.code()).append(',').append(x.day()).append(',')
                .append(side).append(',').append(strike).append(',').append(code.matches("[A-Z0-9]{1,12}")?code:"").append(',').append(number(n,"optn_prpr")).append(',')
                .append(number(n,"optn_bidp")).append(',').append(number(n,"optn_askp")).append(',').append(volume).append(',').append(open).append(',')
                .append(number(n,"otst_stpl_qty_icdc")).append(',').append(number(n,"hts_ints_vltl")).append(',').append(number(n,"delta_val")).append(',')
                .append(number(n,"optn_oprc")).append(',').append(number(n,"optn_hgpr")).append(',').append(number(n,"optn_lwpr")).append('\n');
        }
        return out.toString();
    }
    private static String number(JsonNode n,String key) {
        String v=n.path(key).asText("").trim();
        return v.matches("-?\\d*\\.?\\d+")?v:"";
    }
    private static boolean zero(String v){return v.isEmpty()||new BigDecimal(v).signum()==0;}

    List<Map<String,Object>> summary(YearMonth month) {
        return db.queryForList("""
            SELECT trade_date,expiry_date,expiry_name,COUNT(*) boards,SUM(line_count) line_count FROM futures_option_boards
            WHERE trade_date BETWEEN ? AND ? GROUP BY trade_date,expiry_date,expiry_name ORDER BY trade_date DESC,expiry_date
            """,month.atDay(1),month.atEndOfMonth());
    }

    void export(LocalDate day,OutputStream out) throws IOException {
        out.write(HEADER.getBytes(StandardCharsets.UTF_8));
        for(byte[] part:db.queryForList("SELECT csv_gz FROM futures_option_boards WHERE trade_date=? ORDER BY taken_at,expiry_date,expiry_code",byte[].class,day))
            new GZIPInputStream(new ByteArrayInputStream(part)).transferTo(out);
    }
    private static byte[] zip(String text) throws IOException {
        var bytes=new ByteArrayOutputStream();
        try(var gz=new GZIPOutputStream(bytes)){gz.write(text.getBytes(StandardCharsets.UTF_8));}
        return bytes.toByteArray();
    }
}
