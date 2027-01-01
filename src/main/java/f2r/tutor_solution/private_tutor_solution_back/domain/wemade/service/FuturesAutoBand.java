package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service.FuturesPaper.Guide;
import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service.FuturesPaper.Minute;
import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service.FuturesPaper.Quote;
import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service.FuturesPaper.Rule;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead.ServerLead;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 볼밴 돌파 자동 모의 매매(원장 지시 2026-12-29). 장이 열려 있는 동안 봉이 끝날 때마다 돌파를 보고 그때 호가로 들어가며, 손절은 1초마다 본다.
 * 규칙은 가상 기록({@link FuturesPaper})과 같은 계산을 쓴다. 계산만 하고 증권사로 주문을 보내는 코드는 없다. 한 규칙에 한 계약이다.
 */
@Component
class FuturesAutoBand {
    /** 장중에 직접 지켜볼 규칙. 값은 비공개 규칙 자료에서 읽는다. */
    static final List<String> RULES=List.of("band-follow","band-follow-open","band-follow-line","band-follow-long","band-follow-fresh",
        "band-turn","band-both","band-swing","band-ride");
    private static final String FOLLOWING="보유 중 · 돌파";
    private static final ZoneId KST=ZoneId.of("Asia/Seoul");
    private static final Logger log=LoggerFactory.getLogger(FuturesAutoBand.class);
    private final KospiFuturesCollector market;
    private final FuturesPaperBook book;
    private final JdbcTemplate db;
    private final AtomicBoolean running=new AtomicBoolean();
    FuturesAutoBand(KospiFuturesCollector market,FuturesPaperBook book,JdbcTemplate db){this.market=market;this.book=book;this.db=db;}

    @Scheduled(cron="30 44 8,9 * * MON-FRI",zone="Asia/Seoul")
    public void morning(){start();}

    @EventListener(ServerLead.Gained.class)
    public void afterRestart(){start();}

    private void start() {
        LocalDateTime now=LocalDateTime.now(KST);
        LocalDate today=now.toLocalDate();
        if(!market.active()||market.code(today)==null||now.getHour()<8||!now.toLocalTime().isBefore(until(today))||!running.compareAndSet(false,true))return;
        Thread.startVirtualThread(()->{
            try {
                var days=open(today);
                while(!days.isEmpty()) {
                    // 한 규칙에서 난 오류가 다른 규칙을 멈추지 않게 하고, 다음 초에 다시 본다.
                    days.removeIf(day->{
                        try {return !day.step(LocalDateTime.now(KST));}
                        catch(RuntimeException e){log.warn("볼밴 모의 매매 한 번 건너뜀: {}",e.getClass().getSimpleName());return !LocalTime.now(KST).isBefore(until(today).plusMinutes(5));}
                    });
                    Thread.sleep(1000);
                }
            } catch(InterruptedException e){Thread.currentThread().interrupt();
            } catch(Exception e){log.warn("볼밴 모의 매매 멈춤: {}",e.getClass().getSimpleName());
            } finally {running.set(false);}
        });
    }

    /** 가상 기록과 같은 청산 시각. 끊김 없는 마지막 분에서 15분 앞이다. */
    static LocalTime until(LocalDate day){return KospiFuturesData.session(day).last().plusMinutes(1).minusMinutes(15);}

    /** 오늘 지켜볼 규칙들. 다시 켜졌으면 들고 있던 계약을 이어서 지킨다. */
    List<Day> open(LocalDate date) throws java.io.IOException {
        List<Day> out=new ArrayList<>();
        List<Minute> earlier=null;
        for(Rule rule:book.rules()) {
            if(!RULES.contains(rule.id())||!"BOLL".equals(rule.type())||date.isBefore(rule.from())||!rule.on(date))continue;
            Guide guide=rule.guide()?book.guide(date):null;
            if(rule.guide()&&guide==null)continue;
            if(earlier==null)earlier=market.minutesBefore(date);
            var day=new Day(date,rule,earlier,guide);
            for(var row:db.queryForList("SELECT * FROM futures_auto_trades WHERE trade_date=? AND rule_id=? ORDER BY seq",date,rule.id())) {
                day.seq=((Number)row.get("seq")).intValue();
                if(((Number)row.get("side")).intValue()==0){day=null;break;}
                if(row.get("exit_at")!=null)continue;
                day.side=((Number)row.get("side")).intValue();
                day.entry=((Number)row.get("entry_price")).doubleValue();
                day.enteredAt=((java.sql.Time)row.get("entry_at")).toLocalTime();
                day.follow=FOLLOWING.equals(row.get("reason"));
            }
            if(day!=null)out.add(day);
        }
        return out;
    }

    /** 규칙 하나의 하루. step은 1초마다 부르고, 할 일이 남았으면 true. */
    final class Day {
        private final LocalDate date;
        private final Rule rule;
        private final List<Minute> earlier;
        private final Guide guide;
        private final String symbol;
        private final LocalTime open, end;
        private int seq, side, looked;
        private double entry;
        private LocalTime enteredAt;
        /** 양쪽 매매 규칙이 돌파를 따라가는 중인지, 이번 봉에서 지켜볼 선, 이번 봉에서 아직 한 번도 안 봤는지. */
        private boolean follow, armed, first;
        private double top, bottom;
        private Day(LocalDate date,Rule rule,List<Minute> earlier,Guide guide) {
            this.date=date;this.rule=rule;this.earlier=earlier;this.guide=guide;
            symbol=market.code(date);open=KospiFuturesData.session(date).start();end=until(date);
        }

        boolean step(LocalDateTime at) {
            LocalTime now=at.toLocalTime();
            if(now.isBefore(open))return true;
            if(!now.isBefore(end))return side!=0?!leave(now,"시간"):finish(now);
            if(side!=0&&stopped(now))return true;
            if(rule.swing())return swing(now);
            int minutes=(int)Duration.between(open,now).toMinutes(), bar=minutes/rule.step()*rule.step();
            if(bar==0||bar<=looked)return true;
            // 막 끝난 봉만 본다. 늦게 켜졌거나 시세가 늦으면 그 봉은 넘긴다. 들고 있을 때의 평균선은 늦어도 본다.
            long late=Duration.between(open.plusMinutes(bar),now).toSeconds();
            if(side==0&&late>30){looked=bar;return true;}
            var bars=market.finished(date,symbol,open.plusMinutes(bar));
            if(bars.isEmpty())return true;
            var bands=FuturesPaper.bands(rule,bars,earlier,guide);
            int last=bands.close().size()-1;
            boolean older=side!=0&&enteredAt.isBefore(open.plusMinutes(bar-1));
            if(older&&bands.back(last,side*rule.side())&&!leave(now,"평균선"))return true;
            if(side!=0||late>30||bar<rule.range()||!open.plusMinutes(bar).isBefore(end.minusMinutes(10))){looked=bar;return true;}
            int s=bands.signal(last);
            if(s!=0&&!enter(now,s*rule.side(),late))return true;
            looked=bar;
            return true;
        }

        /** 양쪽 매매. 봉이 끝나면 가상 기록과 같은 계산으로 자세를 정하고, 봉 안에서는 앞 봉의 선에 닿는지 본다. */
        private boolean swing(LocalTime now) {
            int bar=(int)Duration.between(open,now).toMinutes()/rule.step()*rule.step(), last=(int)Duration.between(open,end).toMinutes();
            if(bar>looked) {
                var bars=market.finished(date,symbol,open.plusMinutes(bar));
                if(bars.isEmpty())return true;
                long late=Duration.between(open.plusMinutes(bar),now).toSeconds();
                var bands=FuturesPaper.bands(rule,bars,earlier,guide);
                int i=bands.close().size()-1;
                boolean already=side!=0&&!enteredAt.isBefore(open.plusMinutes(bar));   // 이번 봉에 들어간 뒤 다시 켜졌다
                if(!already) {
                    var held=new FuturesPaper.Stance(side,follow);
                    var next=bands.next(i,held,late<=30&&bar>=rule.range()&&bar<last-10);
                    if(!next.equals(held)) {
                        if(side!=0&&!leave(now,FuturesPaper.Bands.why(held,next)))return true;
                        follow=next.follow();
                        if(next.side()!=0&&!enter(now,next.side(),late))return true;
                    }
                }
                armed=!already&&FuturesPaper.armed(bands,i,bar,last);
                if(armed){top=FuturesPaper.up(bands.top(i));bottom=FuturesPaper.down(bands.bottom(i));}
                first=true;looked=bar;
                // 늦게 켜졌는데 이미 선을 지나 있으면 쫓아가지 않는다.
                Quote q=market.quote(symbol);
                if(late>30&&(q==null||q.bid()>=top||q.ask()<=bottom))armed=false;
            }
            Quote q=armed?market.quote(symbol):null;
            if(q==null)return true;
            int to=q.bid()>=top?-1:q.ask()<=bottom?1:0;
            if(to!=0&&to!=side) {
                // 선에 걸어 둔 주문으로 본다. 봉이 시작할 때 이미 지나 있으면 그때 호가다.
                double price=first?to<0?q.bid():q.ask():to<0?top:bottom;
                if(side!=0)close(now,"반대 끝",price);
                follow=false;armed=false;
                enter(now,to,0,price);
            }
            first=false;
            return true;
        }

        private boolean enter(LocalTime now,int to,long late) {
            Quote q=market.quote(symbol);
            if(q==null)return false;
            enter(now,to,late,to>0?q.ask():q.bid());
            return true;
        }
        private void enter(LocalTime now,int to,long late,double price) {
            entry=price;side=to;enteredAt=now.withNano(0);seq++;
            db.update("""
                INSERT IGNORE INTO futures_auto_trades(trade_date,rule_id,seq,contract,side,entry_at,entry_price,delay_seconds,reason,updated_at)
                VALUES (?,?,?,?,?,?,?,?,?,?)""",date,rule.id(),seq,symbol,side,enteredAt,entry,late,follow?FOLLOWING:"보유 중",date.atTime(now));
        }

        private boolean stopped(LocalTime now) {
            Quote q=market.quote(symbol);
            if(q==null||side*((side>0?q.bid():q.ask())-entry)>-rule.stop()+1e-9)return false;
            close(now,"손절",side>0?q.bid():q.ask());
            return true;
        }

        /** 지금 호가로 나온다. 호가를 못 받으면 false이고 다음 초에 다시 한다. */
        private boolean leave(LocalTime now,String why) {
            Quote q=market.quote(symbol);
            if(q==null)return false;
            close(now,why,side>0?q.bid():q.ask());
            return true;
        }
        private void close(LocalTime now,String why,double price) {
            db.update("UPDATE futures_auto_trades SET exit_at=?,exit_price=?,reason=?,points=?,updated_at=? WHERE trade_date=? AND rule_id=? AND seq=? AND exit_at IS NULL",
                now.withNano(0),price,why,FuturesPaper.round(side*(price-entry)),date.atTime(now),date,rule.id(),seq);
            side=0;follow=false;
        }

        private boolean finish(LocalTime now) {
            if(seq==0)db.update("INSERT IGNORE INTO futures_auto_trades(trade_date,rule_id,seq,contract,side,reason,updated_at) VALUES (?,?,1,?,0,?,?)",
                date,rule.id(),symbol,"신호 없음",date.atTime(now));
            return false;
        }
    }
}
