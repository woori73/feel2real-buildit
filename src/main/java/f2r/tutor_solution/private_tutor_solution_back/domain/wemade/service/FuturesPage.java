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

    public FuturesPage(KospiFuturesCollector collector, StudioCatalog catalog) {
        this.collector=collector;
        this.catalog=catalog;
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
                    <p>수량을 누르면 CSV가 열립니다. 호가는 수집 시작 이후 분당 최대 한 번 기록합니다.
                    시각 공백은 첫 봉과 마지막 봉 사이의 빈 분 수로, 단일가 구간을 포함합니다. 휴장일이나 미수신 구간은 별도 확인이 필요합니다.</p>
                    <table><thead><tr><th>날짜</th><th>월물 코드</th><th>1분봉</th><th>호가</th><th>공백(분)</th><th>분봉 상태</th></tr></thead><tbody>
                    """);
                for(var x:report)out.printf("<tr><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td></tr>",
                    x.date(),x.symbol(),link(x.date(),"bars",x.bars()),link(x.date(),"book",x.books()),
                    x.bars()<2?"—":Integer.toString(x.gaps()),switch(x.state()){
                        case "OBSERVED" -> "수신";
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

    private static String escape(Map<String,Object> row,String key){
        return HtmlUtils.htmlEscape(String.valueOf(row.get(key)));
    }
    private static String link(LocalDate d,String kind,int n){
        return n==0?"—":"<a href='?day="+d+"&amp;kind="+kind+"'>"+n+"</a>";
    }
}
