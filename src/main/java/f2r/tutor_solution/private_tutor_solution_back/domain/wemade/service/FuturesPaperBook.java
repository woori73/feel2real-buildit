package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import f2r.tutor_solution.private_tutor_solution_back.infrastructure.storage.FileStorage;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 고정한 규칙의 가상 매매 기록장(futures_paper_records). 규칙은 비공개 제작소의 작업 하나에서 읽고, 규칙을 바꾸면 다른 기록으로 센다.
 * 한 번 적은 날은 고치지 않는다. 주문·계좌 기능은 없다.
 */
@Component
class FuturesPaperBook {
    static final String PROJECT="ai-agent-part1", WORK="codi-trading-paper-rules", DIRECTION="codi-trading-direction";
    static final int WON=250_000;
    /** 편도 수수료율(한국투자증권 온라인 주간 0.00185%). 계좌 수수료율이 다르면 여기만 고친다. */
    static final double FEE_RATE=0.0000185;
    /** 분봉 값으로 적은 기록은 호가 차이가 없으므로 들어갈 때와 나올 때 이만큼씩 나쁘게 친다. */
    static final int SLIP_TICKS=1;
    private static final Logger log=LoggerFactory.getLogger(FuturesPaperBook.class);
    private final JdbcTemplate db;
    private final FileStorage storage;
    FuturesPaperBook(JdbcTemplate db,FileStorage storage){this.db=db;this.storage=storage;}

    List<FuturesPaper.Rule> rules() {
        try {
            var key=db.queryForList("""
                SELECT f.storage_key FROM studio_items i
                JOIN studio_revisions r ON r.id=i.head_id AND r.project_id=i.project_id
                JOIN studio_files f ON f.id=r.file_id AND f.project_id=r.project_id
                WHERE i.project_id=? AND i.item_key=?
                """,String.class,PROJECT,WORK);
            return key.isEmpty()?List.of():FuturesPaper.rules(storage.readSingleLimited(key.getFirst(),"UNKNOWN",100_000L));
        } catch(Exception e){log.warn("가상 기록 규칙을 읽지 못했습니다: {}",e.getClass().getSimpleName());return List.of();}
    }

    /** 그날 장이 열리기 전에 제작소에 올라온 마지막 방향 참고 자료. 장이 열린 뒤에 올린 것은 쓰지 않는다. */
    FuturesPaper.Guide guide(LocalDate day) {
        try {
            var opened=day.atTime(KospiFuturesData.session(day).start()).minusHours(9);   // created_at은 UTC
            var key=db.queryForList("""
                SELECT f.storage_key FROM studio_revisions r
                JOIN studio_files f ON f.id=r.file_id AND f.project_id=r.project_id
                WHERE r.project_id=? AND r.item_key=? AND r.created_at<? ORDER BY r.created_at DESC LIMIT 1
                """,String.class,PROJECT,DIRECTION,opened);
            return key.isEmpty()?null:FuturesPaper.guide(storage.readSingleLimited(key.getFirst(),"UNKNOWN",100_000L),day);
        } catch(Exception e){log.warn("방향 참고 자료를 읽지 못했습니다: {}",e.getClass().getSimpleName());return null;}
    }

    /** 하루치 봉이 다 찬 날만 적는다. earlier는 앞선 거래일들 같은 월물의 1분봉. */
    void record(LocalDate day,List<String> bars,List<String> book,Double before,List<FuturesPaper.Minute> earlier) {
        var rules=rules();
        var guide=rules.stream().anyMatch(FuturesPaper.Rule::guide)?guide(day):null;
        for(var rule:rules) {
            if(day.isBefore(rule.from())||!rule.on(day))continue;
            try {
                int seq=0;
                for(var t:FuturesPaper.runAll(rule,FuturesPaper.minutes(bars),FuturesPaper.quotes(book),before,earlier,guide)) {
                boolean none=t.side()==0;
                db.update("""
                    INSERT IGNORE INTO futures_paper_records(trade_date,rule_id,rule_hash,rule_name,rule_json,side,entry_at,entry_price,
                      exit_at,exit_price,reason,points,book_points,recorded_at,seq) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                    """,day,rule.id(),hash(rule.json()),rule.name(),rule.json(),t.side(),t.entryAt(),none?null:t.entry(),
                    t.exitAt(),none?null:t.exit(),t.reason(),t.points(),none?Double.valueOf(0):t.bookPoints(),
                    LocalDateTime.now(java.time.ZoneId.of("Asia/Seoul")),++seq);
                }
            } catch(RuntimeException e){log.warn("가상 기록 {} {} 실패: {}",day,rule.id(),e.getClass().getSimpleName());}
        }
    }

    record Total(String name,LocalDate from,int days,int trades,int wins,long won,long worstDrop,int bookTrades,long bookWon){}
    /** 규칙별 합계. 분봉 손익은 수수료와 한 틱씩, 실제 호가 손익은 수수료만 뺀다. */
    List<Total> totals() {
        return db.query("SELECT DISTINCT rule_id,rule_hash FROM futures_paper_records ORDER BY rule_id,rule_hash",
            (r,n)->List.of(r.getString(1),r.getString(2))).stream().map(k->total(
                db.queryForList("SELECT * FROM futures_paper_records WHERE rule_id=? AND rule_hash=? ORDER BY trade_date,seq",k.get(0),k.get(1)))).toList();
    }
    static Total total(List<Map<String,Object>> rows) {
        int trades=0,wins=0,bookTrades=0;long won=0,top=0,drop=0,bookWon=0;
        for(var r:rows) {
            if(((Number)r.get("side")).intValue()==0)continue;
            long w=barWon(r);
            trades++;if(w>0)wins++;
            won+=w;top=Math.max(top,won);drop=Math.max(drop,top-won);
            if(r.get("book_points")!=null){bookTrades++;bookWon+=won(r,"book_points");}
        }
        return new Total(String.valueOf(rows.getFirst().get("rule_name")),((java.sql.Date)rows.getFirst().get("trade_date")).toLocalDate(),
            (int)rows.stream().map(r->r.get("trade_date")).distinct().count(),trades,wins,won,drop,bookTrades,bookWon);
    }
    List<Map<String,Object>> recent() {
        return db.queryForList("SELECT * FROM futures_paper_records ORDER BY trade_date DESC,rule_id,seq LIMIT 60");
    }
    /** 실제 호가나 걸어 둔 값으로 사고판 손익. 들어간 값과 나온 값에 수수료만 뺀다. */
    static long won(double entry,int side,double points) {
        return Math.round(points*WON-(entry+entry+side*points)*WON*FEE_RATE);
    }
    static long won(Map<String,Object> r,String points) {
        return won(((Number)r.get("entry_price")).doubleValue(),((Number)r.get("side")).intValue(),((Number)r.get(points)).doubleValue());
    }
    /** 1분봉 값으로 적은 손익. */
    static long barWon(Map<String,Object> r){return won(r,"points")-Math.round(2*SLIP_TICKS*FuturesPaper.TICK*WON);}
    private static String hash(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))).substring(0,16);
        } catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
}
