package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import static f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service.KospiFuturesData.TIME;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 가상 매매 계산(모의 전용, 주문 없음). 규칙의 값은 비공개라 코드에 두지 않고 밖에서 받는다.
 * 완성된 봉으로만 신호를 판단하고 다음 봉 시가에 들어간다. 한 봉에서 손절선에 닿으면 손절로 친다.
 */
final class FuturesPaper {
    static final double TICK=0.05;

    /**
     * type이 GAP이면 전일 같은 월물 종가와 시가의 차이를 본다. range분 안에 시가에서 갭 방향으로 rise 넘게 더 간 뒤, 봉 종가가 직전 봉을 되돌려 넘으면
     * 전일 종가 쪽으로 들어가고 target에서 나온다(side -1이면 반대). BREAKOUT이면 개장 range분의 고가·저가를 step분 봉 종가가 연속 두 번 벗어날 때, CLOCK이면 at 시각 직전 lookback분의 방향을 본다.
     * BAND이면 개장 range분 뒤부터 시가에서 rise% 떨어진 선에 처음 닿을 때(turn이 있으면 닿은 뒤 가장 멀리 간 값에서 종가가 시가의 turn%만큼 돌아설 때까지 기다린다), LEAN이면 개장 lookback분 동안 움직인 크기가 그동안 폭의 lean배를 넘을 때를 본다.
     * WINDOW이면 at 직전 lookback분의 고가·저가를, at부터 range분 안에 봉 종가가 처음 벗어날 때를 본다.
     * BOLL이면 전날부터 이어 만든 step분 봉의 종가가 볼린저 밴드(lookback봉 평균 ± 표준편차의 lean배) 밖으로 처음 나갈 때를 본다. 개장 range분 뒤부터 하루 여러 번 들어가되 한 번에 하나만 갖고,
     * 봉 종가가 평균선을 되넘으면 다음 봉 시가에 나온다. 장 끝 15분 전에는 모두 나온다. guide가 참이면 장 전에 받아 둔 방향 참고 자료와 맞는 쪽만 들어가며, 갈 쪽 벽까지 rise포인트 넘게 남아야 한다.
     * openSide가 참이면 그날 시가를 이미 넘어선 쪽(위로 뚫을 때는 시가 위, 아래로 뚫을 때는 시가 아래)만 들어간다.
     * lines에 봉 개수를 짧은 것부터 적으면 그 평균 가격선들이 뚫은 방향으로 차례대로 늘어섰을 때만 들어간다. 첫 값이 1이면 봉 종가 자체라, 종가가 그 선을 넘어선 쪽만 본다.
     * fresh가 참이면 신호 봉의 종가가 그 봉 앞까지의 오늘 고가(아래로 뚫을 때는 저가)까지 넘었을 때만 들어간다.
     * wideStep을 적으면 그 분봉의 큰 밴드에서 지금 값이 놓인 자리(뚫은 쪽 끝이 1, 반대쪽 끝이 -1)가 wide 이하일 때, 곧 큰 밴드의 반대쪽에서 돌아서는 돌파만 들어간다.
     * ride를 적으면 돌파 대신, 가격선(lines)이 늘어선 채 모두 그쪽으로 움직이고 그쪽 밴드 선도 함께 움직이며 종가가 밴드 폭의 ride만큼 그쪽 선에 다가선 첫 봉을 신호로 본다.
     * mode가 BOTH이면 밴드에 닿고 안에서 끝난 봉 뒤에 안쪽으로 들어가 반대 끝에서 뒤집고, 밴드 밖에서 끝나면 뚫은 쪽으로 돌려 평균선까지 따라간다.
     * mode가 FADE이면 앞 봉의 밴드 선에 닿는 순간 그 값에 안쪽으로 들어가 반대 선에서 뒤집고, 봉이 밴드 밖에서 끝나면 나온다.
     * GAPWAIT이면 개장 range분이 전일 종가 쪽으로 움직인 날에만 다음 봉 시가에 그쪽으로 들어간다. rise가 있으면 갭이 전일 종가의 rise% 이상이고, lean이 있으면 갭이 전일 고가와 저가 차이의 lean배보다 작은 날만 본다.
     * side는 1이면 그 방향으로, -1이면 반대로 들어간다. 손절은 포인트(stop) 또는 시가 대비 비율(stopRate)이며 0이면 없다.
     */
    record Rule(String id,String name,LocalDate from,String type,int range,int step,boolean accelerating,int delay,
                LocalTime at,int lookback,int side,double rise,double target,double stop,double stopRate,int hold,double lean,double turn,String days,boolean guide,boolean openSide,boolean fresh,List<Integer> lines,String mode,int wideStep,double wide,double ride,String json) {
        boolean swing(){return !mode.isEmpty();}
        /** 규칙이 보는 날인지. EXPIRY는 옵션 만기날, EVE는 만기 전날, 비었으면 매일. */
        boolean on(LocalDate day) {
            return days.isEmpty()||("EVE".equals(days)?KospiFuturesData.eveDay(day):KospiFuturesData.expiryDay(day));
        }
    }
    /** 방송 등에서 장 전에 적어 둔 참고 방향. low·high는 아래·위 벽(지수), side는 1 위, -1 아래, 0 방향 없음. */
    record Guide(LocalDate from,double low,double high,int side) {}
    record Minute(LocalTime time,double open,double high,double low,double close,long volume) {
        Minute(LocalTime time,double open,double high,double low,double close){this(time,open,high,low,close,0);}
    }
    record Quote(LocalTime time,double bid,double ask) {}
    /** side가 0이면 그날 신호가 없었다. bookEntry·bookExit는 그 시각에 실제로 떠 있던 호가이며 못 받았으면 null. */
    record Trade(int side,LocalTime entryAt,double entry,LocalTime exitAt,double exit,String reason,Double bookEntry,Double bookExit) {
        double points(){return round(side*(exit-entry));}
        Double bookPoints(){return bookEntry==null||bookExit==null?null:round(side*(bookExit-bookEntry));}
    }
    static final Trade NONE=new Trade(0,null,0,null,0,"신호 없음",null,null);

    static List<Rule> rules(byte[] file) {
        JsonNode root=JsonMapper.builder().build().readTree(file);
        if(!"f2r-paper/1".equals(root.path("format").asString("")))throw new IllegalArgumentException("모르는 규칙 형식");
        List<Rule> out=new ArrayList<>();
        var ids=new HashSet<String>();
        for(JsonNode r:root.path("rules")) {
            String type=r.path("type").asString("");
            boolean clock="CLOCK".equals(type)||"WINDOW".equals(type);
            Rule rule=new Rule(r.path("id").asString(""),r.path("name").asString(""),LocalDate.parse(r.path("from").asString("")),type,
                r.path("range").asInt(0),r.path("step").asInt(0),r.path("accelerating").asBoolean(false),r.path("delay").asInt(0),
                clock?LocalTime.parse(r.path("at").asString("")):null,r.path("lookback").asInt(0),r.path("side").asInt(0),
                r.path("rise").asDouble(0),r.path("target").asDouble(0),r.path("stop").asDouble(0),r.path("stopRate").asDouble(0),r.path("hold").asInt(0),
                r.path("lean").asDouble(0),r.path("turn").asDouble(0),r.path("days").asString(""),r.path("guide").asBoolean(false),r.path("openSide").asBoolean(false),r.path("fresh").asBoolean(false),lines(r.path("lines")),
                r.path("mode").asString(""),r.path("wideStep").asInt(0),r.path("wide").asDouble(0),r.path("ride").asDouble(0),r.toString());
            if(!rule.id().matches("[a-z0-9-]{1,40}")||!ids.add(rule.id())||rule.name().isBlank()||rule.name().length()>80
                ||!java.util.Set.of("","EXPIRY","EVE").contains(rule.days())||Math.abs(rule.side())!=1||rule.hold()<1||rule.delay()<0||rule.stop()<0||rule.stopRate()<0
                ||rule.target()<0||rule.range()<0||!java.util.Set.of("","BOTH","FADE").contains(rule.mode())||rule.wideStep()<0
                ||rule.swing()&&(!"BOLL".equals(type)||rule.side()!=1||rule.delay()!=0)||("GAPWAIT".equals(type)?rule.range()<2||rule.rise()<0||rule.lean()<0:"GAP".equals(type)?rule.range()<2||rule.rise()<=0
                    :clock?rule.lookback()<1||"WINDOW".equals(type)&&rule.range()<1:"BAND".equals(type)?rule.range()<1||rule.rise()<=0||rule.turn()<0
                    :"BOLL".equals(type)?rule.step()<1||rule.lookback()<2||rule.lean()<=0||rule.stop()<=0||rule.rise()<0||!ordered(rule.lines())||rule.ride()<0||rule.ride()>0&&(rule.swing()||rule.lines().size()<2)
                    :"LEAN".equals(type)?rule.lookback()<1||rule.lean()<=0||rule.lean()>1:!"BREAKOUT".equals(type)||rule.range()<1||rule.step()<1))
                throw new IllegalArgumentException("규칙 값이 잘못됨: "+rule.id());
            out.add(rule);
        }
        return List.copyOf(out);
    }

    /** 방향 참고 자료에서 그날 쓸 줄. 가장 최근 것을 쓰되 이레가 넘으면 묵은 것으로 보고 null. */
    static Guide guide(byte[] file,LocalDate day) {
        JsonNode root=JsonMapper.builder().build().readTree(file);
        if(!"f2r-direction/1".equals(root.path("format").asString("")))throw new IllegalArgumentException("모르는 방향 형식");
        Guide best=null;
        for(JsonNode r:root.path("days")) {
            var g=new Guide(LocalDate.parse(r.path("from").asString("")),r.path("low").asDouble(0),r.path("high").asDouble(0),r.path("side").asInt(0));
            if(g.low()<=0||g.high()<=g.low()||Math.abs(g.side())>1)throw new IllegalArgumentException("방향 값이 잘못됨: "+g.from());
            if(!g.from().isAfter(day)&&g.from().isAfter(day.minusDays(8))&&(best==null||g.from().isAfter(best.from())))best=g;
        }
        return best;
    }

    /** 하루의 모든 거래. 신호가 없으면 side 0 한 줄이다. earlier는 직전 거래일 같은 월물의 1분봉(없으면 빈 목록). */
    static List<Trade> runAll(Rule rule,List<Minute> bars,List<Quote> quotes,Double before,List<Minute> earlier,Guide guide) {
        if(!"BOLL".equals(rule.type()))return List.of(run(rule,bars,quotes,before,earlier));
        if(rule.guide()&&guide==null)return List.of(new Trade(0,null,0,null,0,"방향 자료 없음",null,null));
        var out=rule.swing()?swing(rule,bars,quotes,earlier):boll(rule,bars,quotes,earlier,guide);
        return out.isEmpty()?List.of(NONE):out;
    }

    /** step분 봉으로 묶는다. 여러 날이 이어져 있으면 날마다 개장부터 새로 묶는다. */
    private static List<Minute> group(List<Minute> b,int step) {
        List<Minute> out=new ArrayList<>();
        for(int i=0;i<b.size();) {
            int k=i+1;
            var m=b.get(i);
            double hi=m.high(), lo=m.low();
            for(;k<b.size()&&k<i+step&&b.get(k).time().isAfter(m.time());k++){hi=Math.max(hi,b.get(k).high());lo=Math.min(lo,b.get(k).low());}
            out.add(new Minute(m.time(),m.open(),hi,lo,b.get(k-1).close()));
            i=k;
        }
        return out;
    }
    /** 들고 있는 쪽(0이면 없음)과, 밴드 돌파를 따라가는 중인지. */
    record Stance(int side,boolean follow) {}

    /** 전날부터 이어 만든 step분 봉의 종가와 볼린저 밴드. base는 오늘 첫 봉의 자리, today는 오늘 1분봉. */
    record Bands(Rule rule,List<Double> close,double[] mid,double[] half,int base,List<Minute> today,Guide guide,List<Minute> bars,List<Double> wide) {
        /** i번째 봉에서 밴드 밖으로 처음 나갔고 들어가도 되는 자리면 뚫은 방향, 아니면 0. */
        int signal(int i) {
            if(i<Math.max(base,rule.lookback()))return 0;
            if(rule.ride()>0){int r=riding(i);return r==riding(i-1)?0:r;}
            double now=close.get(i), before=close.get(i-1);
            int s=now>mid[i]+half[i]&&before<=mid[i-1]+half[i-1]?1:now<mid[i]-half[i]&&before>=mid[i-1]-half[i-1]?-1:0;
            return s==0||rule.guide()&&!agrees(rule,guide,s,now)||rule.openSide()&&s*(now-today.getFirst().open())<=1e-9
                ||rule.fresh()&&!fresh(i,s)||!lined(i,s)||rule.wideStep()>0&&!turned(i,s)?0:s;
        }
        /** i번째 봉에서 가격선들과 한쪽 밴드 선이 함께 움직이면 그쪽(1 위, -1 아래), 아니면 0. 두 봉 전과 견준다. */
        private int riding(int i) {
            if(i<Math.max(rule.lookback(),rule.lines().getLast())+1)return 0;
            for(int s:new int[]{1,-1}) {
                boolean edge=s>0?top(i)>top(i-2):bottom(i)<bottom(i-2);
                if(edge&&s*(close.get(i)-mid[i])>=rule.ride()*half[i]&&half[i]>0&&lined(i,s)
                    &&rule.lines().stream().allMatch(n->s*(average(i,n)-average(i-2,n))>1e-9))return s;
            }
            return 0;
        }
        private double average(int i,int n){return close.subList(i-n+1,i+1).stream().mapToDouble(Double::doubleValue).average().orElseThrow();}
        /** 큰 밴드에서 지금 값의 자리. 끝난 큰 봉들 뒤에 지금 값을 진행 중인 봉의 종가로 이어 본다. */
        private boolean turned(int i,int s) {
            int spent=(i-base+1)*rule.step(), n=rule.lookback()-1;
            int done=wide.size()+(spent-1)/rule.wideStep();
            if(done<n)return false;
            double now=close.get(i);
            var w=new ArrayList<Double>();
            for(int k=done-n;k<done;k++)w.add(k<wide.size()?wide.get(k):today.get((k-wide.size()+1)*rule.wideStep()-1).close());
            w.add(now);
            double m=w.stream().mapToDouble(x->x).average().orElseThrow();
            double h=rule.lean()*Math.sqrt(w.stream().mapToDouble(x->(x-m)*(x-m)).average().orElseThrow());
            return h>0&&s*(now-m)/h<=rule.wide()+1e-9;
        }
        double top(int i){return mid[i]+half[i];}
        double bottom(int i){return mid[i]-half[i];}
        boolean ready(int i){return i>=Math.max(base,rule.lookback());}
        boolean inside(int i){return close.get(i)<=top(i)&&close.get(i)>=bottom(i);}
        /** 양쪽 매매 규칙이 i번째 봉이 끝난 뒤 가질 자세. enter가 거짓이면 새로 들어가지 않고 나오기만 한다. */
        Stance next(int i,Stance held,boolean enter) {
            if(!ready(i))return held;
            boolean both="BOTH".equals(rule.mode()), up=close.get(i)>top(i), down=close.get(i)<bottom(i);
            int side=held.side();
            boolean follow=held.follow();
            if(side!=0&&follow&&back(i,side)){side=0;follow=false;}
            if(side!=0&&!follow&&(side<0?up:down)){side=both&&enter?-side:0;follow=side!=0;
            } else if(side==0&&both&&enter&&(up||down)&&inside(i-1)){side=up?1:-1;follow=true;}
            if(both&&enter&&!up&&!down&&!follow) {
                int s=bars.get(i).high()>=top(i)?-1:bars.get(i).low()<=bottom(i)?1:0;
                if(s!=0)side=s;
            }
            return new Stance(side,follow);
        }
        /** 자세가 held에서 next로 바뀐 까닭. */
        static String why(Stance held,Stance next){return held.follow()?"평균선":next.side()==0||next.follow()?"돌파":"반대 끝";}
        private boolean fresh(int i,int s) {
            var before=today.subList(0,(i-base)*rule.step());
            return !before.isEmpty()&&before.stream().allMatch(m->s*(close.get(i)-(s>0?m.high():m.low()))>1e-9);
        }
        private boolean lined(int i,int s) {
            double before=Double.NaN;
            for(int n:rule.lines()) {
                if(i<n-1)return false;
                double line=average(i,n);
                if(s*(before-line)<=1e-9)return false;
                before=line;
            }
            return true;
        }
        /** s 방향으로 뚫었던 것이 i번째 봉에서 평균선을 되넘었는지. */
        boolean back(int i,int s){return s*(close.get(i)-mid[i])<0;}
    }
    private static List<Integer> lines(JsonNode n) {
        var out=new ArrayList<Integer>();
        n.forEach(x->out.add(x.asInt(0)));
        return List.copyOf(out);
    }
    private static boolean ordered(List<Integer> lines) {
        for(int i=0;i<lines.size();i++)if(lines.get(i)<1||i>0&&lines.get(i)<=lines.get(i-1))return false;
        return true;
    }
    static Bands bands(Rule rule,List<Minute> b,List<Minute> earlier,Guide guide) {
        int step=rule.step(), n=rule.lookback();
        List<Minute> all=group(earlier,step);
        int base=all.size();
        all.addAll(group(b,step));
        var c=all.stream().map(Minute::close).toList();
        double[] mid=new double[c.size()], half=new double[c.size()];
        for(int i=n-1;i<c.size();i++) {
            var w=c.subList(i-n+1,i+1);
            double m=w.stream().mapToDouble(x->x).average().orElseThrow();
            mid[i]=m;
            half[i]=rule.lean()*Math.sqrt(w.stream().mapToDouble(x->(x-m)*(x-m)).average().orElseThrow());
        }
        return new Bands(rule,c,mid,half,base,b,guide,all,
            rule.wideStep()>0?group(earlier,rule.wideStep()).stream().map(Minute::close).toList():List.of());
    }

    /** 밴드 안에서 양쪽으로 사고파는 규칙의 하루. 봉이 끝나면 자세를 정하고, FADE는 봉 안에서 선에 닿을 때 들어간다. */
    private static List<Trade> swing(Rule rule,List<Minute> b,List<Quote> q,List<Minute> earlier) {
        int step=rule.step(), end=b.size()-15;
        var bands=bands(rule,b,earlier,null);
        List<Trade> out=new ArrayList<>();
        var held=new Stance(0,false);
        double entry=0;
        Double bookIn=null;
        LocalTime in=null;
        boolean armed=false;
        double top=0, bottom=0;
        for(int k=0;k<end;k++) {
            var m=b.get(k);
            if(k%step==0&&k>0) {
                int bar=bands.base()+k/step-1;
                var next=bands.next(bar,held,k>=rule.range()&&k<end-10);
                if(!next.equals(held)) {
                    if(held.side()!=0)out.add(new Trade(held.side(),in,round(entry),m.time(),round(m.open()),Bands.why(held,next),bookIn,quoteAt(q,m.time(),-held.side())));
                    if(next.side()!=0){in=m.time();entry=m.open();bookIn=quoteAt(q,in,next.side());}
                    held=next;
                }
                armed=armed(bands,bar,k,end);
                if(armed){top=up(bands.top(bar));bottom=down(bands.bottom(bar));}
            }
            int s=held.side();
            if(s!=0) {
                double line=entry-s*rule.stop();
                if(s>0?m.low()<=line+1e-9:m.high()>=line-1e-9) {
                    out.add(new Trade(s,in,round(entry),m.time(),round(s>0?Math.min(m.open(),line):Math.max(m.open(),line)),"손절",bookIn,stopQuote(q,m.time(),s,line)));
                    held=new Stance(0,false);
                    continue;
                }
            }
            if(!armed)continue;
            // 선에 걸어 둔 주문은 한 틱 지나갔을 때만 체결로 본다.
            int to=m.high()>=top+TICK-1e-9&&s!=-1?-1:m.low()<=bottom-TICK+1e-9&&s!=1?1:0;
            if(to==0)continue;
            double price=to<0?Math.max(top,m.open()):Math.min(bottom,m.open());
            Double booked=limitQuote(q,m.time(),to,price);
            if(s!=0)out.add(new Trade(s,in,round(entry),m.time(),round(price),"반대 끝",bookIn,booked));
            held=new Stance(to,false);entry=price;in=m.time();bookIn=booked;armed=false;
        }
        int s=held.side();
        if(s!=0) {
            LocalTime at=b.get(end-1).time().plusMinutes(1);
            out.add(new Trade(s,in,round(entry),at,round(b.get(end-1).close()),"시간",bookIn,quoteAt(q,at,-s)));
        }
        return out;
    }
    /** FADE가 다음 봉 안에서 선을 지켜볼지. minute은 개장 뒤 지난 분, end는 모두 나오는 분. */
    static boolean armed(Bands bands,int bar,int minute,int end) {
        var rule=bands.rule();
        return "FADE".equals(rule.mode())&&bands.ready(bar)&&bands.inside(bar)&&minute>=rule.range()&&minute+rule.step()<=end-10;
    }
    static double up(double v){return round(Math.ceil(v/TICK-1e-9)*TICK);}
    static double down(double v){return round(Math.floor(v/TICK+1e-9)*TICK);}
    /** 걸어 둔 값까지 상대 호가가 그 1분 안에 왔으면 그 값, 아니면 한 틱 나쁘게 친다. */
    private static Double limitQuote(List<Quote> q,LocalTime at,int side,double price) {
        LocalTime until=at.plusMinutes(1);
        return round(q.stream().anyMatch(x->!x.time().isBefore(at)&&x.time().isBefore(until)&&(side>0?x.ask()<=price+1e-9:x.bid()>=price-1e-9))?price:price+side*TICK);
    }

    private static List<Trade> boll(Rule rule,List<Minute> b,List<Quote> q,List<Minute> earlier,Guide guide) {
        int step=rule.step(), end=b.size()-15, free=rule.range();
        var bands=bands(rule,b,earlier,guide);
        int base=bands.base();
        List<Trade> out=new ArrayList<>();
        for(int i=base;i<bands.close().size();i++) {
            int s=bands.signal(i), start=(i-base+1)*step+rule.delay();
            if(s==0||start<free||start>=end-10)continue;
            int side=s*rule.side(), k=start;
            double entry=b.get(start).open(), line=entry-side*rule.stop(), exit=b.get(end-1).close();
            LocalTime at=b.get(end-1).time().plusMinutes(1);
            String why="시간";
            for(;k<end;k++) {
                var m=b.get(k);
                if(side>0?m.low()<=line+1e-9:m.high()>=line-1e-9) {
                    exit=side>0?Math.min(m.open(),line):Math.max(m.open(),line);at=m.time();why="손절";break;
                }
                int bar=base+(k+1)/step-1;
                if((k+1)%step==0&&k>start&&k+1<end&&bands.back(bar,s)) {
                    exit=b.get(k+1).open();at=b.get(k+1).time();why="평균선";break;
                }
            }
            LocalTime in=b.get(start).time();
            out.add(new Trade(side,in,round(entry),at,round(exit),why,quoteAt(q,in,side),"손절".equals(why)?stopQuote(q,at,side,line):quoteAt(q,at,-side)));
            free=k+1;
        }
        return out;
    }
    private static boolean agrees(Rule rule,Guide g,int s,double price) {
        if(g.side()!=0&&g.side()!=s)return false;
        double room=s>0?g.high()-price:price-g.low();
        return room<0||room>=rule.rise();
    }

    /** bars는 개장부터 빠짐없이 이어진 1분봉, before는 전일 같은 월물의 주간 종가(없으면 null). */
    static Trade run(Rule rule,List<Minute> bars,List<Quote> quotes,Double before){return run(rule,bars,quotes,before,List.of());}
    private static Trade run(Rule rule,List<Minute> bars,List<Quote> quotes,Double before,List<Minute> earlier) {
        if("GAP".equals(rule.type())||"GAPWAIT".equals(rule.type()))return gap(rule,bars,quotes,before,earlier);
        if("BAND".equals(rule.type()))return band(rule,bars,quotes);
        if("LEAN".equals(rule.type()))return lean(rule,bars,quotes);
        if("WINDOW".equals(rule.type()))return window(rule,bars,quotes);
        return "CLOCK".equals(rule.type())?clock(rule,bars,quotes):breakout(rule,bars,quotes);
    }

    private static Trade band(Rule rule,List<Minute> b,List<Quote> q) {
        if(b.isEmpty())return NONE;
        double open=b.getFirst().open(), width=open*rule.rise()/100;
        int s=0;
        double far=0;
        for(int i=rule.range();i+1+rule.delay()+rule.hold()<=b.size();i++) {
            var m=b.get(i);
            if(s==0) {
                s=m.high()>=open+width?1:m.low()<=open-width?-1:0;
                if(s==0)continue;
                if(rule.turn()==0)return hold(rule,b,q,i+1+rule.delay(),s*rule.side());
                var seen=b.subList(0,i+1);
                far=s>0?seen.stream().mapToDouble(Minute::high).max().orElseThrow():seen.stream().mapToDouble(Minute::low).min().orElseThrow();
                continue;
            }
            double edge=s>0?m.high():m.low();
            if(s*(edge-far)>=0){far=edge;continue;}
            if(s*(far-m.close())>=open*rule.turn()/100)return hold(rule,b,q,i+1+rule.delay(),s*rule.side());
        }
        return NONE;
    }

    private static Trade window(Rule rule,List<Minute> b,List<Quote> q) {
        if(b.isEmpty())return NONE;
        int at=(int)java.time.Duration.between(b.getFirst().time(),rule.at()).toMinutes();
        if(at<rule.lookback()||at>b.size())return NONE;
        var calm=b.subList(at-rule.lookback(),at);
        double hi=calm.stream().mapToDouble(Minute::high).max().orElseThrow(), lo=calm.stream().mapToDouble(Minute::low).min().orElseThrow();
        for(int i=at;i<at+rule.range()&&i+1+rule.delay()+rule.hold()<=b.size();i++) {
            double c=b.get(i).close();
            if(c>hi||c<lo)return hold(rule,b,q,i+1+rule.delay(),c>hi?rule.side():-rule.side());
        }
        return NONE;
    }

    private static Trade lean(Rule rule,List<Minute> b,List<Quote> q) {
        int start=rule.lookback()+rule.delay();
        if(start+rule.hold()>b.size())return NONE;
        var early=b.subList(0,rule.lookback());
        double move=early.getLast().close()-early.getFirst().open();
        double width=early.stream().mapToDouble(Minute::high).max().orElseThrow()-early.stream().mapToDouble(Minute::low).min().orElseThrow();
        return width<=0||Math.abs(move)/width<rule.lean()?NONE:hold(rule,b,q,start,rule.side()*(move>0?1:-1));
    }

    /** 갭 규칙의 첫 신호 봉. far는 그때까지 시가에서 가장 멀리 간 값. 없으면 null. */
    record Signal(int bar,int side,double far) {}
    static Signal gapSignal(Rule rule,List<Minute> b,double before,List<Minute> earlier) {
        double open=b.getFirst().open(), far=open;
        if(Math.abs(before-open)<1e-9)return null;
        int s=before>open?1:-1;
        if("GAPWAIT".equals(rule.type())) {
            if(b.size()<rule.range()||!fits(rule,Math.abs(open-before),before,earlier))return null;
            var early=b.subList(0,rule.range());
            far=s>0?early.stream().mapToDouble(Minute::low).min().orElseThrow():early.stream().mapToDouble(Minute::high).max().orElseThrow();
            return s*(early.getLast().close()-open)>1e-9?new Signal(rule.range()-1,s,far):null;
        }
        for(int i=0;i<Math.min(rule.range(),b.size());i++) {
            var m=b.get(i);
            far=s>0?Math.min(far,m.low()):Math.max(far,m.high());
            if(i==0||s*(open-far)<rule.rise()-1e-6)continue;
            var last=b.get(i-1);
            if(s*(m.close()-(s>0?last.high():last.low()))>1e-9)return new Signal(i,s,far);
        }
        return null;
    }

    /** 갭 크기가 규칙이 정한 폭 안인지. 전일 봉이 없으면 전일 폭과 견줄 수 없어 들어가지 않는다. */
    private static boolean fits(Rule rule,double gap,double before,List<Minute> earlier) {
        if(gap<before*rule.rise()/100)return false;
        if(rule.lean()==0)return true;
        double hi=Double.NEGATIVE_INFINITY, lo=Double.POSITIVE_INFINITY;
        for(int i=earlier.size()-1;i>=0;i--) {
            var m=earlier.get(i);
            if(i+1<earlier.size()&&!m.time().isBefore(earlier.get(i+1).time()))break;
            hi=Math.max(hi,m.high());lo=Math.min(lo,m.low());
        }
        return gap<(hi-lo)*rule.lean();
    }

    private static Trade gap(Rule rule,List<Minute> b,List<Quote> q,Double before,List<Minute> earlier) {
        if(before==null)return new Trade(0,null,0,null,0,"전일 종가 없음",null,null);
        var x=gapSignal(rule,b,before,earlier);
        if(x==null)return NONE;
        int start=x.bar()+1+rule.delay();
        if(start+rule.hold()>b.size()||x.side()*(b.get(start).open()-x.far())<=1e-9)return NONE;
        return hold(rule,b,q,start,x.side()*rule.side());
    }

    private static Trade clock(Rule rule,List<Minute> b,List<Quote> q) {
        int at=(int)java.time.Duration.between(b.getFirst().time(),rule.at()).toMinutes();
        if(at<rule.lookback()||at+rule.hold()>b.size())return NONE;
        double move=b.get(at-1).close()-b.get(at-rule.lookback()).open();
        return Math.abs(move)<1e-9?NONE:hold(rule,b,q,at,rule.side()*(move>0?1:-1));
    }

    private static Trade breakout(Rule rule,List<Minute> b,List<Quote> q) {
        int step=rule.step(), first=rule.range()+step-1, last=b.size()-Math.max(16,rule.hold()+1)-rule.delay();
        if(b.size()<=first)return NONE;
        double hi=b.stream().limit(rule.range()).mapToDouble(Minute::high).max().orElseThrow();
        double lo=b.stream().limit(rule.range()).mapToDouble(Minute::low).min().orElseThrow();
        for(int i=first;i<last;i+=step) {
            double now=b.get(i).close(), before=b.get(i-step).close();
            int s=Math.min(now,before)>hi?1:Math.max(now,before)<lo?-1:0;
            if(s==0)continue;
            if(rule.accelerating()) {
                double v=s*(now-before), p=s*(before-(i>=2*step?b.get(i-2*step).close():b.getFirst().open()));
                if(v<=1e-9||v-p<=1e-6)return NONE;
            }
            return hold(rule,b,q,i+1+rule.delay(),s*rule.side());
        }
        return NONE;
    }

    private static Trade hold(Rule rule,List<Minute> b,List<Quote> q,int start,int side) {
        double entry=b.get(start).open(), risk=rule.stopRate()>0?b.getFirst().open()*rule.stopRate():rule.stop();
        double line=entry-side*risk, goal=entry+side*rule.target();
        int k=start, end=start+rule.hold()-1;
        double exit=b.get(end).close();
        String why="시간";
        for(;k<=end;k++) {
            var m=b.get(k);
            if(rule.target()>0&&side*(m.open()-goal)>=-1e-9) {exit=goal;why="목표";break;}
            if(risk>0&&(side>0?m.low()<=line+1e-9:m.high()>=line-1e-9)) {
                exit=side>0?Math.min(m.open(),line):Math.max(m.open(),line);
                why="손절";
                break;
            }
            if(rule.target()>0&&(side>0?m.high()>=goal-1e-9:m.low()<=goal+1e-9)) {exit=goal;why="목표";break;}
        }
        if(k>end)k=end;
        boolean stopped="손절".equals(why), early=!"시간".equals(why);
        LocalTime in=b.get(start).time(), out=early?b.get(k).time():b.get(k).time().plusMinutes(1);
        Double bookIn=quoteAt(q,in,side), bookOut=quoteAt(q,out,-side);
        if(stopped) {
            bookOut=stopQuote(q,out,side,line);
        }
        // 목표가에 걸어 둔 주문은 상대 호가가 거기까지 왔을 때만 체결로 보고, 아니면 한 틱 덜 받은 것으로 친다.
        if("목표".equals(why)) {
            LocalTime until=out.plusMinutes(1);
            bookOut=q.stream().anyMatch(x->!x.time().isBefore(out)&&x.time().isBefore(until)&&(side>0?x.bid()>=goal-1e-9:x.ask()<=goal+1e-9))
                ?round(goal):round(goal-side*TICK);
        }
        return new Trade(side,in,round(entry),out,round(exit),why,bookIn,bookOut);
    }

    /** 손절 봉 1분 안에서 손절선을 처음 넘은 호가. 없으면 한 틱 나쁘게 친다. */
    private static Double stopQuote(List<Quote> q,LocalTime at,int side,double line) {
        LocalTime until=at.plusMinutes(1);
        return q.stream().filter(x->!x.time().isBefore(at)&&x.time().isBefore(until))
            .map(x->side>0?x.bid():x.ask()).filter(p->side>0?p<=line:p>=line).findFirst().orElse(round(line-side*TICK));
    }

    /** 그 시각부터 20초 안에 처음 받은 호가. 살 때는 매도호가, 팔 때는 매수호가로 체결됐다고 본다. */
    private static Double quoteAt(List<Quote> quotes,LocalTime at,int side) {
        LocalTime until=at.plusSeconds(20);
        return quotes.stream().filter(x->!x.time().isBefore(at)&&x.time().isBefore(until))
            .map(x->side>0?x.ask():x.bid()).findFirst().orElse(null);
    }

    static List<Minute> minutes(List<String> csv) {
        List<Minute> out=new ArrayList<>();
        for(String line:csv.subList(Math.min(1,csv.size()),csv.size())) {
            String[] c=line.split(",");
            LocalTime t=LocalTime.parse(c[1],TIME);
            if(!out.isEmpty()&&!out.getLast().time().plusMinutes(1).equals(t))break;
            out.add(new Minute(t,Double.parseDouble(c[2]),Double.parseDouble(c[3]),Double.parseDouble(c[4]),Double.parseDouble(c[5]),c.length>6?Long.parseLong(c[6].trim()):0));
        }
        return out;
    }
    /** 받은 시각(received_kst) 기준으로 읽는다. */
    static List<Quote> quotes(List<String> csv) {
        return csv.stream().skip(1).map(x->x.split(","))
            .map(c->new Quote(java.time.LocalDateTime.parse(c[0]).toLocalTime(),Double.parseDouble(c[2]),Double.parseDouble(c[3]))).toList();
    }
    static double round(double v){return Math.round(v*100)/100.0;}
    private FuturesPaper(){}
}
