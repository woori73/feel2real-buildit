package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.regex.*;
import org.springframework.stereotype.Component;

/** Small, explicit Korean command vocabulary. Unknown/missing fields require user correction. */
@Component
public class AssistantCommandParser {
  record AttendanceCommand(String query, String eventType) {}
  private static final Pattern SPOKEN_ATTENDANCE = Pattern.compile(
      "^([가-힣](?:\\s*[가-힣]){1,4}?)\\s*(?:학생\\s*)?(출석|등원|결석|지각|조퇴|하원|왔어|갔어)"
          + "(?:했어(?:요)?|했습니다|해\\s*(?:줘|주세요)|처리해\\s*(?:줘|주세요)|요)?[.!]?$");

  static AttendanceCommand spokenAttendance(String text) {
    var match = SPOKEN_ATTENDANCE.matcher(text.strip());
    if (SpokenAttendanceBatch.parse(text) != null || !match.matches() || match.group(1).strip().matches("(?:.*\\s)?누가")) return null;
    return new AttendanceCommand(match.group(1).replaceAll("\\s+", ""), attendanceEvent(match.group(2)));
  }

  static String attendanceEvent(String verb) {
    return switch (verb) {
      case "출석", "등원", "왔어" -> "CHECK_IN";
      case "결석" -> "ABSENT";
      case "지각" -> "LATE";
      case "조퇴" -> "EARLY_LEAVE";
      case "하원", "갔어" -> "CHECK_OUT";
      default -> null;
    };
  }

  /** A single shared clock for a spoken attendance clause. Resolve the date before a candidate is chosen. */
  record AttendanceClock(String command, LocalDateTime time) {}
  private static final Pattern CLOCK = Pattern.compile(
      "(?<![가-힣0-9:])(?:(아침|오전|오후)\\s*)?([0-9]{1,2})\\s*시(?!간)"
          + "(?:\\s*(?:([0-9]{1,2})\\s*분|(반)))?\\s*에?");
  private static final Pattern DAY = Pattern.compile("(?<![가-힣])(?:오늘|어제|그저께|그제|엊그제)(?![가-힣])");
  static AttendanceClock attendanceClock(String input, Clock serverClock) {
    LocalDateTime at = LocalDateTime.now(serverClock.withZone(KstTime.ZONE)).withSecond(0).withNano(0);
    String text = input.strip();
    var day = DAY.matcher(text);
    if (day.find()) {
      String relative = day.group();
      text = (text.substring(0, day.start()) + " " + text.substring(day.end())).strip();
      if (day.find()) return null;
      at = at.minusDays(switch (relative) { case "오늘" -> 0; case "어제" -> 1; default -> 2; });
    }
    text = text.replaceFirst("안\\s*왔어(요)?([.!]?)$", "결석$2")
        .replaceFirst("빠졌어(요)?([.!]?)$", "결석$2");
    var clock = CLOCK.matcher(text);
    if (!clock.find()) return new AttendanceClock(text, at);
    String period = clock.group(1);
    int hour = Integer.parseInt(clock.group(2));
    int minute = clock.group(3) != null ? Integer.parseInt(clock.group(3)) : clock.group(4) != null ? 30 : 0;
    if (hour > 23 || minute > 59 || period != null && (hour < 1 || hour > 12)) return null;
    String before = text.substring(0, clock.start()).strip();
    String after = text.substring(clock.end()).strip();
    if (clock.find() || before.matches(".*(?:출석|등원|결석|지각|조퇴|왔어).*")) return null;
    if ("오전".equals(period) || "아침".equals(period)) hour %= 12;
    else if (hour >= 1 && hour <= 11) hour += 12;
    return new AttendanceClock((before + " " + after).strip(), at.toLocalDate().atTime(LocalTime.of(hour, minute)));
  }

  public record Suggestion(String operation,Map<String,Object> input,String message) {}
  /** 정정 API의 요청 규격이 이 저장소에 없어 추측 호출하지 않는다. 새 출결 이벤트를 만드는 오분류도 막는다. */
  static final String CORRECTION_BLOCKED="출결 정정은 사유 입력이 필요한 기존 출결 화면(출결 메뉴)에서 처리하세요. 비서는 새 출결 기록을 만들어 정정을 대신하지 않습니다.";
  static final Set<String> READ_ONLY=Set.of("OVERVIEW","ATTENDANCE_QUERY","NOTICE_DRAFT");
  private static final List<String> QUERY_WORDS=List.of("조회","확인","보여","알려","현황","요약","내역");
  private static final List<String> WRITE_WORDS=List.of("등록","기록해","기록하","기록으로","추가","만들","생성","수정","배정","처리","남겨");
  public Suggestion parse(String text) {
    if(text==null || text.isBlank() || text.length()>2000) throw new IllegalArgumentException("업무 지시는 1~2000자로 입력하세요.");
    var data=new LinkedHashMap<String,Object>(); String op;
    if(text.contains("삭제")||text.contains("승인")||text.contains("실행해")) return new Suggestion("",data,"실행은 저장된 초안의 승인 버튼에서 진행하세요. 삭제는 기존 업무 화면에서 처리합니다.");
    boolean attendance=text.contains("출결")||text.contains("출석")||text.contains("등원")||text.contains("하원")||text.contains("결석")||text.contains("지각");
    if(attendance&&text.contains("정정")) return new Suggestion("",data,CORRECTION_BLOCKED);
    if(text.contains("공지")) {
      for(var entry:Map.of("제목","title","내용","content").entrySet()) {
        Matcher m=Pattern.compile("(?:^|[,;\\s])"+entry.getKey()+"[:=]\\s*(\"[^\"]*\"|[^,;\\n]+)").matcher(text);
        if(m.find())data.put(entry.getValue(),m.group(1).replaceAll("^\"|\"$","").strip());
      }
      return new Suggestion("NOTICE_DRAFT",data,"공지 문안 초안만 제안합니다. 저장하거나 발송하지 않습니다.");
    }
    if(attendance&&QUERY_WORDS.stream().anyMatch(text::contains)&&WRITE_WORDS.stream().noneMatch(text::contains)) {
      putId(data,text,"studentId","학생");
      return new Suggestion("ATTENDANCE_QUERY",data,"출결 내역을 조회만 합니다. 기록을 만들지 않습니다.");
    }
    if((text.contains("현황")||text.contains("요약")||text.contains("보여")) && !text.contains("등록") && !text.contains("기록")) return new Suggestion("OVERVIEW",data,"허용된 학원과 선택한 사업체의 현황을 새로 조회합니다.");
    if(text.contains("상담")) {op=text.contains("메시지")?"CONSULT_MESSAGE":"CONSULT_CREATE"; putId(data,text,"studentId","학생");putId(data,text,"consultId","상담");}
    else if(text.contains("배정")) {op="CLASS_ASSIGN"; putId(data,text,"studentId","학생");putId(data,text,"classId","반");}
    else if(text.contains("등원")||text.contains("하원")||text.contains("결석")||text.contains("지각")||text.contains("출결")) {
      op="ATTENDANCE_RECORD"; putId(data,text,"studentId","학생");
      data.put("eventType",text.contains("결석")?"ABSENT":text.contains("지각")?"LATE":text.contains("하원")?"CHECK_OUT":"CHECK_IN");
    } else if(text.contains("반")&&(text.contains("만들")||text.contains("생성")||text.contains("수정"))) {
      op=text.contains("수정")?"CLASS_UPDATE":"CLASS_CREATE"; putId(data,text,"classId","반");putId(data,text,"teacherId","강사");
    } else if(text.contains("학생")&&(text.contains("등록")||text.contains("추가")||text.contains("수정"))) {
      op=text.contains("수정")?"STUDENT_UPDATE":"STUDENT_CREATE"; putId(data,text,"studentId","학생");
      Matcher name=Pattern.compile("학생\\s+([가-힣A-Za-z]{2,20})(?:을|를)?\\s*(?:등록|추가)").matcher(text);
      if(name.find()) data.put("name",name.group(1));
    } else if(text.contains("거래")||text.contains("지출")||text.contains("수입")||text.contains("증빙")) {
      op="LEDGER_ENTRY";
      if(text.contains("CSV")||text.contains("파일")) return new Suggestion("LEDGER_IMPORT",data,"거래·증빙 CSV를 올리면 원본 행을 보관하고 장부 반영 초안을 만듭니다.");
      Matcher date=Pattern.compile("\\d{4}-\\d{2}-\\d{2}").matcher(text); if(date.find())data.put("occurredOn",date.group());
      Matcher amount=Pattern.compile("([0-9][0-9,]*)\\s*원").matcher(text);if(amount.find())data.put("amount",Long.parseLong(amount.group(1).replace(",","")));
      if(text.contains("지출"))data.put("direction","EXPENSE");else if(text.contains("수입"))data.put("direction","INCOME");
    } else return new Suggestion("",data,"학생 등록, 반 생성·배정, 출결 기록, 상담 작성, 거래·증빙 CSV를 도와드립니다. 조회는 현황 새로고침 또는 업무 목록 버튼을 이용하세요.");
    for(var entry:Map.ofEntries(Map.entry("이름","name"),Map.entry("반이름","name"),Map.entry("학교","schoolName"),Map.entry("학년","grade"),Map.entry("제목","title"),Map.entry("내용","content"),Map.entry("메모","note"),Map.entry("거래처","counterparty"),Map.entry("적요","description"),Map.entry("증빙","evidenceType"),Map.entry("학부모이름","parentName"),Map.entry("학부모연락처","parentPhone")).entrySet()) {
      Matcher m=Pattern.compile("(?:^|[,;\\s])"+entry.getKey()+"[:=]\\s*(\"[^\"]*\"|[^,;\\n]+)").matcher(text);
      if(m.find())data.put(entry.getValue(),m.group(1).replaceAll("^\"|\"$","").strip());
    }
    data.entrySet().removeIf(e->!allowed(op,e.getKey()));
    return new Suggestion(op,data,"업무 항목을 채웠습니다. 대상과 내용을 확인·보완한 뒤 초안을 만드세요. 아직 실행하지 않았습니다.");
  }
  private boolean allowed(String op,String key) {
    return switch(op) {
      case "NOTICE_DRAFT" -> Set.of("title","content").contains(key);
      case "CONSULT_MESSAGE" -> Set.of("consultId","content").contains(key);
      case "CONSULT_CREATE" -> Set.of("studentId","title","content").contains(key);
      case "CLASS_CREATE" -> Set.of("name","teacherId").contains(key);
      case "CLASS_UPDATE" -> Set.of("classId","name","teacherId").contains(key);
      case "LEDGER_ENTRY" -> Set.of("occurredOn","direction","amount","counterparty","description","evidenceType").contains(key);
      default -> true;
    };
  }
  private void putId(Map<String,Object> data,String text,String key,String label) {
    Matcher m=Pattern.compile(label+"\\s*(?:ID|아이디|#)\\s*[:=]?\\s*(\\d+)",Pattern.CASE_INSENSITIVE).matcher(text);
    if(m.find())data.put(key,Long.parseLong(m.group(1)));
  }
}
