package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.studio.StudioCatalog;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.*;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.HtmlUtils;

@RestController
public class FuturesPage {
    private final KospiFuturesCollector collector;
    private final StudioCatalog catalog;
    private final FuturesPaperBook paper;
    private final FuturesAuto auto;
    private final OptionBoards boards;
    private final FuturesTicks ticks;
    private final InvestorFlows flows;
    private final FuturesPair pair;
    private final FuturesHand hand;

    public FuturesPage(KospiFuturesCollector collector, StudioCatalog catalog, FuturesPaperBook paper, FuturesAuto auto, OptionBoards boards, FuturesTicks ticks, InvestorFlows flows, FuturesPair pair, FuturesHand hand) {
        this.collector=collector;
        this.catalog=catalog;
        this.paper=paper;
        this.auto=auto;
        this.boards=boards;
        this.ticks=ticks;
        this.flows=flows;
        this.pair=pair;
        this.hand=hand;
    }

    @GetMapping("/futures")
    public void page(@AuthenticationPrincipal AuthenticatedPrincipal user,
                     @RequestParam(value="month",required=false) String month,
                     @RequestParam(value="day",required=false) String day,
                     @RequestParam(value="kind",required=false) String kind,
                     HttpServletResponse response) throws IOException {
        response.setHeader("Cache-Control","private, no-store");
        response.setHeader("X-Content-Type-Options","nosniff");
        response.setHeader("Content-Security-Policy","default-src 'none'; style-src 'unsafe-inline'; frame-ancestors 'none'; base-uri 'none'");
        if(user==null || !"ADMIN".equals(user.role())) {response.sendError(403);return;}
        response.setCharacterEncoding("UTF-8");
        try {
            if(day!=null) {
                if(!"bars".equals(kind)&&!"book".equals(kind)){response.sendError(400);return;}
                LocalDate date=LocalDate.parse(day);
                var rows=collector.rows(date,kind);
                if(rows.isEmpty()){response.sendError(404);return;}
                response.setContentType("text/csv");
                response.setHeader("Content-Disposition","attachment; filename="+date+"-"+kind+".csv");
                response.getWriter().println(String.join("\n",rows));
                return;
            }
            YearMonth m=month==null?collector.month():YearMonth.parse(month);
            if(m.getYear()<2000 || m.getYear()>2099){response.sendError(400);return;}
            if("month-bars".equals(kind)||"year-bars".equals(kind)){
                boolean year="year-bars".equals(kind);
                response.setContentType("text/csv");
                String name=year?Integer.toString(m.getYear()):m.toString();
                response.setHeader("Content-Disposition","attachment; filename=kospi200-"+name+".csv");
                collector.exportBars(m,year,response.getWriter());
                return;
            }
            response.setContentType("text/html");
            var out=response.getWriter();
            out.print("""
                <!doctype html><html lang="ko"><meta charset="utf-8">
                <meta name="viewport" content="width=device-width,initial-scale=1">
                <title>코스피200 선물 · 코디</title>
                <style>
                body{background:#f3f6fa;color:#172a42;font:16px/1.6 system-ui;margin:auto;max-width:980px;padding:5vw}
                section{background:white;border:1px solid #dce4ed;border-radius:18px;margin:18px 0;padding:22px;overflow:auto}
                h1,h2{letter-spacing:-.05em;margin:6px 0} h2{font-size:20px} small,p{color:#51687b}
                a{color:#006860;text-underline-offset:4px} table{width:100%;border-collapse:collapse;white-space:nowrap;font-variant-numeric:tabular-nums}
                td,th{text-align:right;padding:9px;border-bottom:1px solid #e9edf3}td:first-child,th:first-child{text-align:left}
                article{padding:13px 0;border-top:1px solid #e9edf3;overflow-wrap:anywhere} b{color:#006860}
                </style><main><b>F2R 코디　/　관리자 전용</b><h1>코스피200 선물</h1>
                """);
            out.printf("<a href='?month=%s'>← 이전 달</a>　<strong>%s</strong>　<a href='?month=%s'>다음 달 →</a>　·　%s",
                m.minusMonths(1),m,m.plusMonths(1),collector.active()?"KIS 설정됨":"수집 꺼짐");
            out.print("<section><h2>볼밴 차트</h2><p>1분부터 60분까지 여섯 가지 봉의 볼린저밴드를 한 화면에서 봅니다.</p><a href='/admin/futures/chart'>차트 열기</a></section>");
            auto(out);
            paper(out);
            options(out,m);
            investors(out,m);
            ticks(out,m);
            out.print("<section><h2>월별 1분봉</h2>");
            for(int i=1;i<=12;i++)out.printf("<a href='?month=%s'>%d월</a>　",m.withMonth(i),i);
            out.printf("<p><a href='?month=%s&amp;kind=month-bars'>%s CSV</a>　"
                +"<a href='?month=%s&amp;kind=year-bars'>%d년 전체 CSV</a></p>",m,m,m,m.getYear());
            out.print("<small>현재 저장된 봉만 월물 코드와 함께 내려받습니다. 수집 중에는 일부 날짜가 빠질 수 있습니다.</small></section>");
            out.print("<section><h2>비공개 자료</h2>");
            try {
                int count=0;
                for(var r:catalog.list(user,"materials","","REVIEW","","","latest","codi-trading-",100,0)){
                    if(!String.valueOf(r.get("item_key")).startsWith("codi-trading-") || r.get("file_id")==null)continue;
                    UUID id=UUID.fromString(r.get("file_id").toString());
                    out.printf("<article><a href='/api/studio/files/%s/content?projectId=ai-agent-part1'>%s</a><br><small>%s · %s · %s</small></article>",
                        id,escape(r,"title"),escape(r,"filename"),escape(r,"origin"),escape(r,"work_status"));
                    count++;
                }
                out.printf("<small>제작소 원본 %d건 · 파일을 열 때 권한을 다시 확인합니다.</small>",count);
            } catch(RuntimeException e){out.print("제작소 목록을 불러오지 못했습니다.");}
            out.print("</section><section><h2>주간 시세 수집 현황</h2>");
            try {
                var report=collector.report(m);
                out.printf("<b>1분봉 %,d개　·　최우선 호가 %,d건</b>",report.stream().mapToInt(x->x.bars()).sum(),
                    report.stream().mapToInt(x->x.books()).sum());
                out.print("""
                    <p>수량을 누르면 CSV가 열립니다. 호가는 10초마다 기록합니다(2026-12-29까지는 분당 한 번).
                    시각 공백은 첫 봉과 마지막 봉 사이의 빈 분 수로, 단일가 구간을 포함합니다. 휴장일이나 미수신 구간은 별도 확인이 필요합니다.</p>
                    <table><thead><tr><th>날짜</th><th>월물 코드</th><th>1분봉</th><th>호가</th><th>공백(분)</th><th>분봉 상태</th></tr></thead><tbody>
                    """);
                for(var x:report)out.printf("<tr><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td></tr>",
                    x.date(),x.symbol(),link(x.date(),"bars",x.bars()),link(x.date(),"book",x.books()),
                    x.bars()<2?"—":Integer.toString(x.gaps()),switch(x.state()){
                        case "OBSERVED" -> "수신";
                        case "PARTIAL" -> "일부 빠짐";
                        case "NO_DATA" -> "빈 응답";
                        case "LOADING" -> "조회 중";
                        case "WAIT" -> "기록 없음";
                        case "OFF" -> "꺼짐";
                        default -> "확인 필요";
                    });
                out.print("</tbody></table>");
            } catch(IOException e){out.print("시세 저장소를 읽을 수 없습니다.");}
            out.print("</section></main></html>");
        } catch(DateTimeException e){response.sendError(400);}
    }

    /** 그 달의 수집 현황과 가상 기록 합계. 관리자 연결(MCP 읽기)로도 본다. 주소는 /api/admin/** 규칙으로 ADMIN만 쓴다. */
    @GetMapping("/api/admin/futures")
    public Map<String,Object> state(@RequestParam("month") String month) throws IOException {
        return Map.of("days",collector.report(YearMonth.parse(month)),"paper",paper.totals(),"recent",paper.recent(),"auto",auto.recent(),"options",boards.summary(YearMonth.parse(month)),"ticks",ticks.summary(YearMonth.parse(month)),
            "investors",Map.of("days",flows.summary(YearMonth.parse(month)),"latest",flows.latest()));
    }

    /** 볼린저밴드 차트 화면(원장 지시 2026-12-29). 주소가 /admin/** 이라 ADMIN만 연다. 보기만 하고 주문은 없다. */
    @GetMapping("/admin/futures/chart")
    public org.springframework.web.servlet.ModelAndView chartPage(){return new org.springframework.web.servlet.ModelAndView("admin/futures_chart");}

    /** 차트가 그릴 최근 여드레 1분봉. 장중이면 오늘 지금까지도 든다. */
    @GetMapping("/api/admin/futures/chart")
    public KospiFuturesCollector.Chart chart(@RequestParam(defaultValue="30") int days,HttpServletResponse response) throws IOException {
        response.setHeader("Cache-Control","private, no-store");
        return collector.chart(LocalDateTime.now(ZoneId.of("Asia/Seoul")),Math.clamp(days,1,30));
    }

    /** 차트 아래에 함께 그릴 콜·풋 한 쌍. price는 지금 선물 가격, strike는 지금 보고 있는 행사가. */
    @GetMapping("/api/admin/futures/pair")
    public FuturesPair.View pair(@RequestParam("price") double price,@RequestParam(value="expiry",required=false) String expiry,
            @RequestParam(value="strike",required=false) Double strike,HttpServletResponse response) {
        response.setHeader("Cache-Control","private, no-store");
        return pair.view(LocalDateTime.now(ZoneId.of("Asia/Seoul")),price,expiry,strike);
    }

    /** 원장이 차트를 보며 누르는 모의 매매. 기록만 하고 주문은 없다. */
    @GetMapping("/api/admin/futures/hand")
    public FuturesHand.State hand(HttpServletResponse response) {
        response.setHeader("Cache-Control","private, no-store");
        return hand.state(LocalDateTime.now(ZoneId.of("Asia/Seoul")));
    }
    record Press(String act) {}
    @PostMapping("/api/admin/futures/hand")
    public org.springframework.http.ResponseEntity<?> press(@RequestBody Press press) {
        var now=LocalDateTime.now(ZoneId.of("Asia/Seoul"));
        String trouble=hand.press(press.act(),now);
        return trouble==null?org.springframework.http.ResponseEntity.ok(hand.state(now))
            :org.springframework.http.ResponseEntity.status(409).body(Map.of("message",trouble));
    }

    /** 한 해 1분봉 CSV를 gzip으로. 나눠 받아도 같은 바이트가 되도록 시각을 넣지 않는다. */
    @GetMapping("/api/admin/futures/bars")
    public void bars(@RequestParam("year") int year,HttpServletResponse response) throws IOException {
        if(year<2000||year>2099){response.sendError(400);return;}
        response.setHeader("Cache-Control","private, no-store");
        response.setContentType("application/gzip");
        response.setHeader("Content-Disposition","attachment; filename=kospi200-"+year+".csv.gz");
        try(var out=new java.io.PrintWriter(new java.io.OutputStreamWriter(
                new java.util.zip.GZIPOutputStream(response.getOutputStream()),java.nio.charset.StandardCharsets.UTF_8))) {
            collector.exportBars(YearMonth.of(year,1),true,out);
        }
    }

    /** 하루치 콜·풋 표를 시각 순서로 이은 CSV(gzip). */
    @GetMapping("/api/admin/futures/options")
    public void options(@RequestParam("day") String day,HttpServletResponse response) throws IOException {
        LocalDate date;
        try {date=LocalDate.parse(day);} catch(DateTimeException e){response.sendError(400);return;}
        response.setHeader("Cache-Control","private, no-store");
        response.setContentType("application/gzip");
        response.setHeader("Content-Disposition","attachment; filename=kospi200-options-"+date+".csv.gz");
        try(var out=new java.util.zip.GZIPOutputStream(response.getOutputStream())) {boards.export(date,out);}
    }

    /** 하루치 투자자별 선물·콜·풋 매매 누계 CSV(gzip). from·to(HH:mm)를 주면 그 사이만 잇는다. */
    @GetMapping("/api/admin/futures/investors")
    public void investors(@RequestParam("day") String day,@RequestParam(value="from",defaultValue="00:00") String from,
                          @RequestParam(value="to",defaultValue="23:59") String to,HttpServletResponse response) throws IOException {
        LocalDate date;
        LocalTime first,last;
        try {date=LocalDate.parse(day);first=LocalTime.parse(from);last=LocalTime.parse(to);} catch(DateTimeException e){response.sendError(400);return;}
        response.setHeader("Cache-Control","private, no-store");
        response.setContentType("application/gzip");
        response.setHeader("Content-Disposition","attachment; filename=kospi200-investors-"+date+".csv.gz");
        try(var out=new java.util.zip.GZIPOutputStream(response.getOutputStream())) {flows.export(date,first,last,out);}
    }

    /** 하루치 선물 체결 CSV(gzip). from·to(HH:mm)를 주면 그 사이가 든 1분 묶음만 잇는다. */
    @GetMapping("/api/admin/futures/ticks")
    public void ticks(@RequestParam("day") String day,@RequestParam(value="from",defaultValue="00:00") String from,
                      @RequestParam(value="to",defaultValue="23:59") String to,HttpServletResponse response) throws IOException {
        LocalDate date;
        LocalTime first,last;
        try {date=LocalDate.parse(day);first=LocalTime.parse(from);last=LocalTime.parse(to);} catch(DateTimeException e){response.sendError(400);return;}
        response.setHeader("Cache-Control","private, no-store");
        response.setContentType("application/gzip");
        response.setHeader("Content-Disposition","attachment; filename=kospi200-ticks-"+date+".csv.gz");
        try(var out=new java.util.zip.GZIPOutputStream(response.getOutputStream())) {ticks.export(date,first,last,out);}
    }

    /** 선물 체결을 얼마나 받았는지. */
    private void ticks(java.io.PrintWriter out,YearMonth month) {
        out.print("<section><h2>초 단위 체결</h2><p>선물이 거래될 때마다 가격과 수량, 그때 사고파는 값을 남깁니다. 날짜를 누르면 파일을 받습니다.</p>");
        try {
            var rows=ticks.summary(month);
            if(rows.isEmpty()){out.print("<b>아직 받은 체결이 없습니다.</b></section>");return;}
            out.print("<table><thead><tr><th>날짜</th><th>처음</th><th>끝</th><th>체결 건수</th><th>받은 계약</th><th>그날 거래량</th></tr></thead><tbody>");
            for(var r:rows)out.printf("<tr><td><a href='/api/admin/futures/ticks?day=%s'>%s</a></td><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td></tr>",escape(r,"trade_date"),
                escape(r,"trade_date"),escape(r,"first_at"),escape(r,"last_at"),escape(r,"ticks"),escape(r,"contracts"),escape(r,"total_volume"));
            out.print("</tbody></table><small>받은 계약이 그날 거래량보다 적으면 그만큼 빠진 것입니다.</small>");
        } catch(RuntimeException e){out.print("체결 기록을 불러오지 못했습니다.");}
        out.print("</section>");
    }

    /** 외국인·금융투자·개인이 무엇을 사고 있는지와 며칠치를 모았는지. */
    private void investors(java.io.PrintWriter out,YearMonth month) {
        out.print("<section><h2>누가 사고파나</h2><p>외국인·금융투자·개인이 선물과 콜·풋을 그날 사고판 양을 장중 1분마다 받습니다. +는 순매수, −는 순매도입니다.</p>");
        try {
            var rows=flows.latest();
            if(rows.isEmpty()){out.print("<b>아직 받은 기록이 없습니다.</b></section>");return;}
            out.printf("<p>%s %s:%s 기준</p>",rows.getFirst().day(),rows.getFirst().time().substring(0,2),rows.getFirst().time().substring(2,4));
            out.print("<table><thead><tr><th>상품</th><th>투자자</th><th>계약</th><th>금액(백만원)</th></tr></thead><tbody>");
            for(var r:rows)out.printf("<tr><td>%s</td><td>%s</td><td>%+,d</td><td>%+,d</td></tr>",r.product(),r.investor(),r.quantity(),r.amount());
            out.print("</tbody></table><table><thead><tr><th>날짜</th><th>처음</th><th>끝</th><th>받은 횟수</th></tr></thead><tbody>");
            for(var r:flows.summary(month))out.printf("<tr><td><a href='/api/admin/futures/investors?day=%s'>%s</a></td><td>%s</td><td>%s</td><td>%s</td></tr>",
                escape(r,"trade_date"),escape(r,"trade_date"),escape(r,"first_at"),escape(r,"last_at"),escape(r,"minutes"));
            out.print("</tbody></table>");
        } catch(IOException|RuntimeException e){out.print("투자자별 기록을 불러오지 못했습니다.");}
        out.print("</section>");
    }

    /** 만기가 가까운 콜·풋 표를 몇 번 받았는지. */
    private void options(java.io.PrintWriter out,YearMonth month) {
        out.print("<section><h2>콜·풋 수집</h2><p>가까운 만기 두 개와 월물의 행사가별 가격과 남은 계약 수를 장중 5분마다 받습니다.</p>");
        try {
            var rows=boards.summary(month);
            if(rows.isEmpty()){out.print("<b>아직 받은 표가 없습니다.</b></section>");return;}
            out.print("<table><thead><tr><th>날짜</th><th>만기</th><th>만기날</th><th>받은 횟수</th><th>행사가 줄</th></tr></thead><tbody>");
            for(var r:rows)out.printf("<tr><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td></tr>",escape(r,"trade_date"),escape(r,"expiry_name"),
                escape(r,"expiry_date"),escape(r,"boards"),escape(r,"line_count"));
            out.print("</tbody></table>");
        } catch(RuntimeException e){out.print("콜·풋 기록을 불러오지 못했습니다.");}
        out.print("</section>");
    }

    /** 서버가 아침에 직접 지켜보며 한 모의 매매. */
    private void auto(java.io.PrintWriter out) {
        out.print("<section><h2>자동 모의 매매</h2><p>장중에 서버가 시세를 지켜보다 신호가 나면 스스로 들어가고 나옵니다. 실제 호가로 계산하고 수수료(한쪽 0.00185%)만 뺍니다. 증권사로 주문은 나가지 않습니다.</p>");
        try {
            var rows=auto.recent();
            var names=new HashMap<String,String>();
            names.put(FuturesHand.ID,"원장 직접");
            paper.rules().forEach(x->names.put(x.id(),x.name()));
            if(rows.isEmpty()){out.print("<b>아직 기록이 없습니다.</b></section>");return;}
            out.print("<table><thead><tr><th>날짜</th><th>규칙</th><th>만기날</th><th>방향</th><th>들어간 때</th><th>신호 뒤 걸린 시간</th><th>나온 때</th><th>이유</th><th>모의 손익</th></tr></thead><tbody>");
            for(var r:rows) {
                int side=((Number)r.get("side")).intValue();
                boolean done=r.get("exit_at")!=null;
                out.printf("<tr><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td></tr>",r.get("trade_date"),
                    HtmlUtils.htmlEscape(names.getOrDefault(String.valueOf(r.get("rule_id")),String.valueOf(r.get("rule_id")))),
                    KospiFuturesData.expiryDay(LocalDate.parse(r.get("trade_date").toString()))?"만기":"—",side==0?"—":side>0?"매수":"매도",
                    side==0?"—":r.get("entry_at")+" "+r.get("entry_price"),side==0?"—":r.get("delay_seconds")+"초",!done?"—":r.get("exit_at")+" "+r.get("exit_price"),
                    escape(r,"reason"),!done?"—":signed(FuturesPaperBook.won(r,"points"))+"원");
            }
            out.print("</tbody></table>");
        } catch(RuntimeException e){out.print("모의 매매 기록을 불러오지 못했습니다.");}
        out.print("</section>");
    }

    /** 규칙별 가상 손익과 최근 기록. */
    private void paper(java.io.PrintWriter out) {
        out.print("<section><h2>가상 기록</h2><p>실제 주문은 하지 않습니다. 장이 끝나면 고정한 규칙대로 샀다면 얼마였는지 자동으로 적고, 적은 날은 고치지 않습니다. 1계약, 수수료(한쪽 0.00185%)와 들어갈 때·나올 때 한 틱씩을 뺀 금액입니다.</p>");
        try {
            var totals=paper.totals();
            if(totals.isEmpty()){out.print("<b>아직 기록이 없습니다. 다음 거래일 오후 4시 5분 뒤부터 쌓입니다.</b></section>");return;}
            out.print("<table><thead><tr><th>규칙</th><th>시작</th><th>본 날</th><th>거래</th><th>이익</th><th>가상 손익</th><th>최대 하락</th><th>실제 호가 기준</th></tr></thead><tbody>");
            for(var x:totals)out.printf("<tr><td>%s</td><td>%s</td><td>%d</td><td>%d</td><td>%d</td><td>%s원</td><td>%,d원</td><td>%s</td></tr>",
                HtmlUtils.htmlEscape(x.name()),x.from(),x.days(),x.trades(),x.wins(),signed(x.won()),x.worstDrop(),
                x.bookTrades()==0?"—":signed(x.bookWon())+"원 ("+x.bookTrades()+"건)");
            out.print("</tbody></table><small>실제 호가 기준은 그 시각에 떠 있던 사고파는 값으로 다시 계산하고 수수료만 뺀 금액입니다. 석 달 넘게 쌓이기 전에는 우연과 구별되지 않습니다.</small><h2>최근 기록</h2>");
            out.print("<table><thead><tr><th>날짜</th><th>규칙</th><th>방향</th><th>들어간 때</th><th>나온 때</th><th>이유</th><th>가상 손익</th></tr></thead><tbody>");
            for(var r:paper.recent()) {
                int side=((Number)r.get("side")).intValue();
                out.printf("<tr><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td></tr>",r.get("trade_date"),
                    escape(r,"rule_name"),side==0?"—":side>0?"매수":"매도",side==0?"—":r.get("entry_at")+" "+r.get("entry_price"),
                    side==0?"—":r.get("exit_at")+" "+r.get("exit_price"),escape(r,"reason"),side==0?"—":signed(FuturesPaperBook.barWon(r))+"원");
            }
            out.print("</tbody></table>");
        } catch(RuntimeException e){out.print("가상 기록을 불러오지 못했습니다.");}
        out.print("</section>");
    }
    private static String signed(long won){return String.format("%+,d",won);}
    private static String escape(Map<String,Object> row,String key){
        return HtmlUtils.htmlEscape(String.valueOf(row.get(key)));
    }
    private static String link(LocalDate d,String kind,int n){
        return n==0?"—":"<a href='?day="+d+"&amp;kind="+kind+"'>"+n+"</a>";
    }
}
