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
     * side는 1이면 그 방향으로, -1이면 반대로 들어간다. 손절은 포인트(stop) 또는 시가 대비 비율(stopRate)이며 0이면 없다.
     */
    record Rule(String id,String name,LocalDate from,String type,int range,int step,boolean accelerating,int delay,
                LocalTime at,int lookback,int side,double rise,double target,double stop,double stopRate,int hold,double lean,double turn,String days,boolean guide,boolean openSide,boolean fresh,List<Integer> lines,String json) {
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
                r.path("lean").asDouble(0),r.path("turn").asDouble(0),r.path("days").asString(""),r.path("guide").asBoolean(false),r.path("openSide").asBoolean(false),r.path("fresh").asBoolean(false),lines(r.path("lines")),r.toString());
            if(!rule.id().matches("[a-z0-9-]{1,40}")||!ids.add(rule.id())||rule.name().isBlank()||rule.name().length()>80
                ||!java.util.Set.of("","EXPIRY","EVE").contains(rule.days())||Math.abs(rule.side())!=1||rule.hold()<1||rule.delay()<0||rule.stop()<0||rule.stopRate()<0
                ||rule.target()<0||rule.range()<0||("GAP".equals(type)?rule.range()<2||rule.rise()<=0
                    :clock?rule.lookback()<1||"WINDOW".equals(type)&&rule.range()<1:"BAND".equals(type)?rule.range()<1||rule.rise()<=0||rule.turn()<0
                    :"BOLL".equals(type)?rule.step()<1||rule.lookback()<2||rule.lean()<=0||rule.stop()<=0||rule.rise()<0||!ordered(rule.lines())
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
        if(!"BOLL".equals(rule.type()))return List.of(run(rule,bars,quotes,before));
        if(rule.guide()&&guide==null)return List.of(new Trade(0,null,0,null,0,"방향 자료 없음",null,null));
        var out=boll(rule,bars,quotes,earlier,guide);
        return out.isEmpty()?List.of(NONE):out;
    }

    private static List<Double> closes(List<Minute> b,int step) {
        List<Double> out=new ArrayList<>();
        for(int i=0;i<b.size();i+=step)out.add(b.get(Math.min(i+step,b.size())-1).close());
        return out;
    }

    /** 전날부터 이어 만든 step분 봉의 종가와 볼린저 밴드. base는 오늘 첫 봉의 자리, today는 오늘 1분봉. */
    record Bands(Rule rule,List<Double> close,double[] mid,double[] half,int base,List<Minute> today,Guide guide) {
        /** i번째 봉에서 밴드 밖으로 처음 나갔고 들어가도 되는 자리면 뚫은 방향, 아니면 0. */
        int signal(int i) {
            if(i<Math.max(base,rule.lookback()))return 0;
            double now=close.get(i), before=close.get(i-1);
            int s=now>mid[i]+half[i]&&before<=mid[i-1]+half[i-1]?1:now<mid[i]-half[i]&&before>=mid[i-1]-half[i-1]?-1:0;
            return s==0||rule.guide()&&!agrees(rule,guide,s,now)||rule.openSide()&&s*(now-today.getFirst().open())<=1e-9
                ||rule.fresh()&&!fresh(i,s)||!lined(i,s)?0:s;
        }
        private boolean fresh(int i,int s) {
            var before=today.subList(0,(i-base)*rule.step());
            return !before.isEmpty()&&before.stream().allMatch(m->s*(close.get(i)-(s>0?m.high():m.low()))>1e-9);
        }
        private boolean lined(int i,int s) {
            double before=Double.NaN;
            for(int n:rule.lines()) {
                if(i<n-1)return false;
                double line=close.subList(i-n+1,i+1).stream().mapToDouble(Double::doubleValue).average().orElseThrow();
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
        List<Double> c=closes(earlier,step);
        int base=c.size();
        c.addAll(closes(b,step));
        double[] mid=new double[c.size()], half=new double[c.size()];
        for(int i=n-1;i<c.size();i++) {
            var w=c.subList(i-n+1,i+1);
            double m=w.stream().mapToDouble(x->x).average().orElseThrow();
            mid[i]=m;
            half[i]=rule.lean()*Math.sqrt(w.stream().mapToDouble(x->(x-m)*(x-m)).average().orElseThrow());
        }
        return new Bands(rule,c,mid,half,base,b,guide);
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
    static Trade run(Rule rule,List<Minute> bars,List<Quote> quotes,Double before) {
        if("GAP".equals(rule.type()))return gap(rule,bars,quotes,before);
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
    static Signal gapSignal(Rule rule,List<Minute> b,double before) {
        double open=b.getFirst().open(), far=open;
        if(Math.abs(before-open)<1e-9)return null;
        int s=before>open?1:-1;
        for(int i=0;i<Math.min(rule.range(),b.size());i++) {
            var m=b.get(i);
            far=s>0?Math.min(far,m.low()):Math.max(far,m.high());
            if(i==0||s*(open-far)<rule.rise()-1e-6)continue;
            var last=b.get(i-1);
            if(s*(m.close()-(s>0?last.high():last.low()))>1e-9)return new Signal(i,s,far);
        }
        return null;
    }

    private static Trade gap(Rule rule,List<Minute> b,List<Quote> q,Double before) {
        if(before==null)return new Trade(0,null,0,null,0,"전일 종가 없음",null,null);
        var x=gapSignal(rule,b,before);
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
