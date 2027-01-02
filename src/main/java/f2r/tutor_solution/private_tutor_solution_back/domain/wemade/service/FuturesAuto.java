package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service.FuturesPaper.Quote;
import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service.FuturesPaper.Rule;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead.ServerLead;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 아침 갭 자동 모의 매매(원장 지시 2026-12-29 「주문까지 자동으로」의 첫 단계). 서버가 시세를 지켜보다 신호, 진입, 손절, 목표, 시간 청산까지 스스로 한다.
 * 실제 호가로 계산만 하고 증권사로 주문을 보내는 코드는 없다. 규칙마다 하루 한 번, 한 계약이다.
 */
@Component
class FuturesAuto {
    static final List<String> RULES=List.of("gap-long","gap-wait","gap-small");
    private static final ZoneId KST=ZoneId.of("Asia/Seoul");
    private static final Logger log=LoggerFactory.getLogger(FuturesAuto.class);
    private final KospiFuturesCollector market;
    private final FuturesPaperBook book;
    private final JdbcTemplate db;
    private final AtomicBoolean running=new AtomicBoolean();
    FuturesAuto(KospiFuturesCollector market,FuturesPaperBook book,JdbcTemplate db){this.market=market;this.book=book;this.db=db;}

    @Scheduled(cron="0 44 8,9 * * MON-FRI",zone="Asia/Seoul")
    public void morning(){start();}

    /** 장중에 서버가 다시 켜져도 들고 있던 모의 계약을 이어서 지켜본다. */
    @EventListener(ServerLead.Gained.class)
    public void afterRestart(){start();}

    private void start() {
        LocalDateTime now=LocalDateTime.now(KST);
        if(!market.active()||market.code(now.toLocalDate())==null||now.getHour()<8||now.getHour()>11||!running.compareAndSet(false,true))return;
        Thread.startVirtualThread(()->{
            try {
                var days=open(now.toLocalDate());
                while(!days.isEmpty()) {
                    // 한 규칙에서 난 오류가 다른 규칙을 멈추지 않게 하고, 다음 초에 다시 본다.
                    days.removeIf(day->{
                        try {return !day.step(LocalDateTime.now(KST));}
                        catch(RuntimeException e){log.warn("자동 모의 매매 한 번 건너뜀: {}",e.getClass().getSimpleName());return LocalTime.now(KST).getHour()>11;}
                    });
                    Thread.sleep(1000);
                }
            } catch(InterruptedException e){Thread.currentThread().interrupt();
            } catch(Exception e){log.warn("자동 모의 매매 멈춤: {}",e.getClass().getSimpleName());
            } finally {running.set(false);}
        });
    }

    /** 오늘 할 일. 이미 끝났거나 전일 종가가 없는 규칙은 빠진다. */
    List<Day> open(LocalDate date) throws java.io.IOException {
        List<Day> out=new java.util.ArrayList<>();
        Double before=market.closeBefore(date);
        if(before==null)return out;
        var earlier=market.minutesBefore(date);
        for(Rule rule:book.rules()) {
            if(!RULES.contains(rule.id())||date.isBefore(rule.from())||!rule.type().startsWith("GAP"))continue;
            Day day=open(date,rule,before,earlier);
            if(day!=null)out.add(day);
        }
        return out;
    }
    private Day open(LocalDate date,Rule rule,double before,List<FuturesPaper.Minute> earlier) {
        var saved=db.queryForList("SELECT * FROM futures_auto_trades WHERE trade_date=? AND rule_id=?",date,rule.id());
        if(saved.isEmpty())return new Day(date,rule,before,earlier);
        if(((Number)saved.getFirst().get("side")).intValue()==0||saved.getFirst().get("exit_at")!=null)return null;
        var day=new Day(date,rule,before,earlier);
        day.side=((Number)saved.getFirst().get("side")).intValue();
        day.entry=((Number)saved.getFirst().get("entry_price")).doubleValue();
        day.enteredAt=((java.sql.Time)saved.getFirst().get("entry_at")).toLocalTime();
        return day;
    }

    List<Map<String,Object>> recent(){return db.queryForList("SELECT * FROM futures_auto_trades ORDER BY trade_date DESC,rule_id,seq LIMIT 60");}

    /** 하루의 진행. step은 1초마다 부르고, 할 일이 남았으면 true. */
    final class Day {
        private final LocalDate date;
        private final Rule rule;
        private final double before;
        private final List<FuturesPaper.Minute> earlier;
        private final String symbol;
        private final LocalTime open;
        private int checked;
        private int side;
        private double entry;
        private LocalTime enteredAt;
        private Day(LocalDate date,Rule rule,double before,List<FuturesPaper.Minute> earlier) {
            this.date=date;this.rule=rule;this.before=before;this.earlier=earlier;
            symbol=market.code(date);open=KospiFuturesData.session(date).start();
        }

        boolean step(LocalDateTime now) {
            return side==0?watch(now.toLocalTime()):guard(now.toLocalTime());
        }

        private boolean watch(LocalTime now) {
            int minutes=(int)Math.max(0,Duration.between(open,now).toMinutes());
            if(minutes<=checked)return true;
            LocalTime minute=open.plusMinutes(minutes);
            var bars=market.finished(date,symbol,minute);
            if(bars.isEmpty()) {
                if(minutes<=rule.range()+2)return true;
                return finish("시세를 받지 못함");
            }
            checked=minutes;
            var signal=FuturesPaper.gapSignal(rule,bars,before,earlier);
            if(signal==null)return minutes<rule.range()||finish("신호 없음");
            // 막 끝난 봉의 신호만 따라간다. 늦게 켜져 지나간 신호는 쫓아가지 않는다.
            long late=Duration.between(open.plusMinutes(signal.bar()+1),now).toSeconds();
            if(late>30)return finish("신호를 놓침");
            Quote q=market.quote(symbol);
            if(q==null){checked=minutes-1;return true;}
            int s=signal.side()*rule.side();
            double price=s>0?q.ask():q.bid();
            if(signal.side()*(price-signal.far())<=1e-9)return finish("들어갈 자리를 지나침");
            side=s;entry=price;enteredAt=now.withNano(0);
            db.update("""
                INSERT IGNORE INTO futures_auto_trades(trade_date,rule_id,contract,side,entry_at,entry_price,delay_seconds,reason,updated_at)
                VALUES (?,?,?,?,?,?,?,?,?)""",date,rule.id(),symbol,side,enteredAt,entry,late,"보유 중",date.atTime(now));
            return true;
        }

        private boolean guard(LocalTime now) {
            Quote q=market.quote(symbol);
            boolean over=!now.isBefore(enteredAt.plusMinutes(rule.hold()));
            if(q==null)return true;
            double price=side>0?q.bid():q.ask(), gain=FuturesPaper.round(side*(price-entry));
            double risk=rule.stopRate()>0?entry*rule.stopRate():rule.stop();
            String why=risk>0&&gain<=-risk?"손절":rule.target()>0&&gain>=rule.target()?"목표":over?"시간":null;
            if(why==null)return true;
            // 목표가에 걸어 둔 주문으로 본다. 손절과 시간 청산은 그때 호가 그대로다.
            if("목표".equals(why)){gain=rule.target();price=FuturesPaper.round(entry+side*gain);}
            db.update("UPDATE futures_auto_trades SET exit_at=?,exit_price=?,reason=?,points=?,updated_at=? WHERE trade_date=? AND rule_id=? AND exit_at IS NULL",
                now.withNano(0),price,why,gain,date.atTime(now),date,rule.id());
            return false;
        }

        private boolean finish(String reason) {
            db.update("INSERT IGNORE INTO futures_auto_trades(trade_date,rule_id,contract,side,reason,updated_at) VALUES (?,?,?,0,?,?)",
                date,rule.id(),symbol,reason,LocalDateTime.now(KST));
            return false;
        }
    }
}
