package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service.FuturesPaper.Quote;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 원장이 볼밴 차트를 보며 직접 누르는 모의 매매(원장 지시 2027-01-01). 누른 순간의 실제 호가로 한 계약을 적는다.
 * 자동 모의 매매와 같은 표(futures_auto_trades)에 rule_id "hand"로 남아 규칙들과 나란히 견준다. 증권사로 주문을 보내는 코드는 없다.
 */
@Component
class FuturesHand {
    static final String ID="hand";
    /** 화면에서 나란히 견줄 규칙. */
    static final List<String> RIVALS=List.of("band-ride","band-follow-fresh");
    private static final ZoneId KST=ZoneId.of("Asia/Seoul");
    private final KospiFuturesCollector market;
    private final FuturesPaperBook book;
    private final JdbcTemplate db;
    FuturesHand(KospiFuturesCollector market,FuturesPaperBook book,JdbcTemplate db){this.market=market;this.book=book;this.db=db;}

    /** points·won은 나온 뒤에는 확정 손익, 들고 있을 때는 지금 호가로 나왔을 때의 값(호가를 못 받으면 null). won은 수수료를 뺀 금액이다. */
    record Trade(int seq,int side,LocalTime entryAt,double entry,LocalTime exitAt,Double exit,String reason,Double points,Long won) {}
    record Rival(String name,int trades,long won,boolean holding) {}
    record Total(int trades,int wins,long won) {}
    /** ride는 차트에 함께 움직이는 자리를 표시할 때 쓰는 값. 규칙 값은 비공개라 화면 코드에 두지 않고 여기서 준다. */
    record State(LocalDate day,boolean open,List<Trade> trades,List<Rival> rivals,Total total,Double ride) {}

    private boolean open(LocalDateTime now) {
        LocalDate day=now.toLocalDate();
        if(!market.active()||!KospiFuturesData.trading(day)||market.code(day)==null)return false;
        var hours=KospiFuturesData.session(day);
        return !now.toLocalTime().isBefore(hours.start())&&now.toLocalTime().isBefore(hours.last());
    }
    private Quote quote(LocalDateTime now) {
        Quote q=market.quote(market.code(now.toLocalDate()));
        return q==null||Duration.between(q.time(),now.toLocalTime()).abs().toSeconds()>30?null:q;
    }
    private List<Map<String,Object>> rows(LocalDate day,String rule) {
        return db.queryForList("SELECT * FROM futures_auto_trades WHERE trade_date=? AND rule_id=? AND side<>0 ORDER BY seq",day,rule);
    }

    /** act는 BUY·SELL·CLOSE. 적었으면 null, 못 적었으면 화면에 보일 까닭. */
    synchronized String press(String act,LocalDateTime now) {
        int side="BUY".equals(act)?1:"SELL".equals(act)?-1:0;
        if(side==0&&!"CLOSE".equals(act))return "알 수 없는 단추예요.";
        if(!open(now))return "지금은 장이 열려 있지 않아요.";
        LocalDate day=now.toLocalDate();
        var rows=rows(day,ID);
        boolean held=!rows.isEmpty()&&rows.getLast().get("exit_at")==null;
        if(side==0&&!held)return "들고 있는 모의 계약이 없어요.";
        if(side!=0&&held)return "먼저 청산해 주세요.";
        Quote q=quote(now);
        if(q==null)return "지금 호가를 받지 못했어요. 한 번 더 눌러 주세요.";
        if(side==0){close(day,rows.getLast(),q,now,"직접");return null;}
        db.update("""
            INSERT INTO futures_auto_trades(trade_date,rule_id,seq,contract,side,entry_at,entry_price,delay_seconds,reason,updated_at)
            VALUES (?,?,?,?,?,?,?,0,'보유 중',?)""",day,ID,rows.size()+1,market.code(day),side,now.toLocalTime().withNano(0),side>0?q.ask():q.bid(),now);
        return null;
    }
    private void close(LocalDate day,Map<String,Object> row,Quote q,LocalDateTime now,String why) {
        int side=((Number)row.get("side")).intValue();
        double out=side>0?q.bid():q.ask();
        db.update("UPDATE futures_auto_trades SET exit_at=?,exit_price=?,reason=?,points=?,updated_at=? WHERE trade_date=? AND rule_id=? AND seq=? AND exit_at IS NULL",
            now.toLocalTime().withNano(0),out,why,FuturesPaper.round(side*(out-number(row,"entry_price"))),now,day,ID,row.get("seq"));
    }

    /** 하룻밤 들고 가지 않는다. 연속 거래의 마지막 분에 남은 계약을 그때 호가로 정리한다. */
    @Scheduled(cron="*/10 * 15,16 * * MON-FRI",zone="Asia/Seoul")
    public void beforeClose(){settle(LocalDateTime.now(KST));}
    synchronized void settle(LocalDateTime now) {
        LocalDate day=now.toLocalDate();
        if(!market.active()||!KospiFuturesData.trading(day))return;
        var hours=KospiFuturesData.session(day);
        if(now.toLocalTime().isBefore(hours.last())||now.toLocalTime().isAfter(hours.end()))return;
        var rows=rows(day,ID);
        if(rows.isEmpty()||rows.getLast().get("exit_at")!=null)return;
        Quote q=quote(now);
        if(q!=null)close(day,rows.getLast(),q,now,"장 마감");
    }

    private List<FuturesPaper.Rule> rules(){try {return book.rules();} catch(RuntimeException e){return List.of();}}
    /** 오늘(쉬는 날이면 직전 거래일)의 기록. */
    State state(LocalDateTime now) {
        LocalDate day=now.toLocalDate();
        while(!KospiFuturesData.trading(day))day=day.minusDays(1);
        boolean open=open(now);
        List<Trade> trades=new ArrayList<>();
        for(var r:rows(day,ID)) {
            int side=((Number)r.get("side")).intValue();
            boolean done=r.get("exit_at")!=null;
            Double points=done?Double.valueOf(number(r,"points")):null;
            if(!done&&open) {
                Quote q=quote(now);
                if(q!=null)points=FuturesPaper.round(side*((side>0?q.bid():q.ask())-number(r,"entry_price")));
            }
            trades.add(new Trade(((Number)r.get("seq")).intValue(),side,time(r,"entry_at"),number(r,"entry_price"),done?time(r,"exit_at"):null,
                done?number(r,"exit_price"):null,String.valueOf(r.get("reason")),points,points==null?null:FuturesPaperBook.won(number(r,"entry_price"),side,points)));
        }
        List<Rival> rivals=new ArrayList<>();
        Double ride=null;
        for(var rule:rules()) {
            if(rule.ride()>0)ride=rule.ride();
            if(!RIVALS.contains(rule.id()))continue;
            var done=rows(day,rule.id());
            rivals.add(new Rival(rule.name(),done.size(),done.stream().filter(x->x.get("exit_at")!=null).mapToLong(x->FuturesPaperBook.won(x,"points")).sum(),
                done.stream().anyMatch(x->x.get("exit_at")==null)));
        }
        var all=db.queryForList("SELECT side,entry_price,points FROM futures_auto_trades WHERE rule_id=? AND points IS NOT NULL",ID).stream().mapToLong(x->FuturesPaperBook.won(x,"points")).toArray();
        return new State(day,open,trades,rivals,new Total(all.length,(int)java.util.Arrays.stream(all).filter(x->x>0).count(),java.util.Arrays.stream(all).sum()),ride);
    }
    private static double number(Map<String,Object> r,String key){return ((Number)r.get(key)).doubleValue();}
    private static LocalTime time(Map<String,Object> r,String key){return r.get(key) instanceof LocalTime t?t:((java.sql.Time)r.get(key)).toLocalTime();}
}
