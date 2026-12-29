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
    static final String PROJECT="ai-agent-part1", WORK="codi-trading-paper-rules";
    static final int WON=250_000, COST=30_000;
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

    /** 하루치 봉이 다 찬 날만 적는다. */
    void record(LocalDate day,List<String> bars,List<String> book,Double before) {
        for(var rule:rules()) {
            if(day.isBefore(rule.from())||rule.expiryOnly()&&!KospiFuturesData.expiryDay(day))continue;
            try {
                var t=FuturesPaper.run(rule,FuturesPaper.minutes(bars),FuturesPaper.quotes(book),before);
                boolean none=t.side()==0;
                db.update("""
                    INSERT IGNORE INTO futures_paper_records(trade_date,rule_id,rule_hash,rule_name,rule_json,side,entry_at,entry_price,
                      exit_at,exit_price,reason,points,book_points,recorded_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                    """,day,rule.id(),hash(rule.json()),rule.name(),rule.json(),t.side(),t.entryAt(),none?null:t.entry(),
                    t.exitAt(),none?null:t.exit(),t.reason(),t.points(),none?Double.valueOf(0):t.bookPoints(),
                    LocalDateTime.now(java.time.ZoneId.of("Asia/Seoul")));
            } catch(RuntimeException e){log.warn("가상 기록 {} {} 실패: {}",day,rule.id(),e.getClass().getSimpleName());}
        }
    }

    record Total(String name,LocalDate from,int days,int trades,int wins,long won,long worstDrop,int bookTrades,long bookWon){}
    /** 규칙별 합계. 거래마다 왕복 비용 3만원을 뺀다. */
    List<Total> totals() {
        return db.query("SELECT DISTINCT rule_id,rule_hash FROM futures_paper_records ORDER BY rule_id,rule_hash",
            (r,n)->List.of(r.getString(1),r.getString(2))).stream().map(k->total(
                db.queryForList("SELECT * FROM futures_paper_records WHERE rule_id=? AND rule_hash=? ORDER BY trade_date",k.get(0),k.get(1)))).toList();
    }
    static Total total(List<Map<String,Object>> rows) {
        int trades=0,wins=0,bookTrades=0;long won=0,top=0,drop=0,bookWon=0;
        for(var r:rows) {
            if(((Number)r.get("side")).intValue()==0)continue;
            long w=won(r.get("points"));
            trades++;if(w>0)wins++;
            won+=w;top=Math.max(top,won);drop=Math.max(drop,top-won);
            if(r.get("book_points")!=null){bookTrades++;bookWon+=won(r.get("book_points"));}
        }
        return new Total(String.valueOf(rows.getFirst().get("rule_name")),((java.sql.Date)rows.getFirst().get("trade_date")).toLocalDate(),
            rows.size(),trades,wins,won,drop,bookTrades,bookWon);
    }
    List<Map<String,Object>> recent() {
        return db.queryForList("SELECT * FROM futures_paper_records ORDER BY trade_date DESC,rule_id LIMIT 60");
    }
    static long won(Object points){return Math.round(((Number)points).doubleValue()*WON)-COST;}
    private static String hash(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))).substring(0,16);
        } catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
}
