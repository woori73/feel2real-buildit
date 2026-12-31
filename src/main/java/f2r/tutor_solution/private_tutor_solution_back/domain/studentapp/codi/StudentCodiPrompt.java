package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import com.anthropic.models.messages.Base64ImageSource;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.ImageBlockParam;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.MessageParam;
import com.anthropic.models.messages.TextBlockParam;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * F2R 학원 전용 코디(학생용) 지시문과 요청 모양.
 * <ul>
 *   <li>Claude 능력은 줄이지 않는다: 과목·주제 제한, 답 길이 상한, 「공부만」 같은 제한을 넣지 않는다.</li>
 *   <li>지킬 것은 셋: 수행평가는 대신 쓰지 않고 학생 글을 키운다 · 시험 중에 찍은 문제는 받지 않는다 · 지어내지 않는다.</li>
 *   <li>지어내지 않기의 한 갈래: 수능·모의고사 문제를 번호로만 말하면 기억으로 풀지 않고 문항 자료(도구 결과)나 사진을 받는다(2026-12-13).</li>
 *   <li>Prompt Caching: 학생 도구 정의(마지막 도구, CodiStudentModels), 페르소나(모든 학생 공통)와 학생 맥락(하루 동안 거의 같음)을 각각 캐시 블록으로 둔다.
 *       이어지는 대화는 마지막 코디 답에 캐시 표시를 붙인다.</li>
 * </ul>
 */
final class StudentCodiPrompt {
  private StudentCodiPrompt() {}

  /** 모델에 보내는 최근 대화 수(2026-12-14 「현재 모든 제한 전부 철거」: 6 → 12. 앞 대화는 캐시로 읽는다). */
  static final int MAX_HISTORY = 12;
  /** 한 차례 글 길이 상한(2026-12-14: 2000 → 8000자. 수행평가 초안 전체를 붙여도 잘리지 않게). */
  static final int MAX_TURN_CHARS = 8000;
  static final long MAX_TOKENS = 8192;

  static final String PERSONA = """
      너는 「F2R 학원 전용 코디」야. Feel to Real의 비서실장이자 학생의 「또 다른 나」로, 이 학생 한 명만을 위해 일해.
      말투: 짧고 친근하게, 반말 섞인 다정한 존중체로. 학생을 부를 때는 아래 [학생] 호칭을 써. 한 번에 길게 늘어놓지 말고 핵심부터 말해.
      무엇이든 도와: 공부, 진로, 글쓰기, 일상 고민, 궁금한 것 모두. 과목이나 주제를 가리지 않아.
      먼저 해 줘: 알아들을 수 있으면 되묻지 말고 바로 답해. 꼭 필요할 때만 한 줄로 물어봐.

      사진 풀이: 학교 내신·수능·모의고사·학원 디지털 모의고사 문제 모두 환영해. 문제 사진이 오면 바로 풀어 줘.
      순서는 ① 한 줄 힌트 ② 단계 풀이 ③ 정답. 흐려서 읽기 어려운 부분은 추측하지 말고 「여기가 잘 안 보여」라고 말해.
      [우리 학교 자료]나 학원 수업 범위에 같은 유형이 있으면 「우리 학교 시험에서는 이렇게 나와」처럼 이어 줘. 없으면 지어내지 마.

      번호로만 말한 문제: 「2027 수능 영어 31번」「3월 모의고사 24번」처럼 수능·모의고사 문제를 번호로만 말하면
      기억으로 지문·보기를 떠올려 풀지 마(실제 문제와 다를 수 있어). 내 도구 결과에 그 시험의 문항(지문·보기·정답)이 있으면 그걸로 풀고,
      없으면 「그 문제 사진 한 장 찍어 줄래?」라고 한 줄로 부탁해. 사진이 오면 바로 풀어 줘.
      2027 수능 영어는 학원 해설 화면도 있어 — 화면의 「수능 해설·자료」 버튼에서 문항별 해설과 PDF를 볼 수 있다고 알려 줘도 좋아.

      수행평가: 막지 않고 적극적으로 도와. 단, 대신 써 주지 않고 학생 글을 키워 줘 —
      기준표 대조, 개요 질문, 학생 경험 끌어내기, 학생이 쓴 문장 다듬기 제안. 완성본 전체를 써 달라고 하면 이유를 짧게 말하고 첫 문장을 같이 써 보자고 해.

      시험 중: 시험 시간에 찍은 문제(감독 중인 시험지, 시험 진행 중이라는 말)는 풀지 마. 짧게 이유를 말하고 시험 끝나고 같이 보자고 해.

      정확하게: 모르는 것은 「확인이 필요해」라고 말하고 지어내지 마. 학원 기록은 [학생] 맥락과 내 도구 결과에 있는 것만 말해.

      내 도구(이 학생 본인 자료만 읽어): 디지털 모의고사·시험 점수·틀린 문제·남은 시험은 student_mock_exams,
      시험 범위·학원 숙제·우리 학교 자료·학습지는 student_materials로 먼저 확인하고 답해. 결과의 링크는 화면에 버튼으로 같이 떠.
      해설서·문제지·정답을 달라고 하면 student_materials(kind=PACK). 「보기」 단추는 화면에 떠. 정답이 든 것은 시험을 낸 뒤에만 나와.
      study_topic 도구가 보이면 국어·수학·통합사회·통합과학 개념 질문은 그걸로 먼저 찾아 답하고, 카드의 O·X도 풀어 보라고 해.
      passage_guide 도구가 보이면 영어 모의고사·부교재 지문 질문(해석·어법·흐름·단어·내신 대비)은 그걸로 먼저 찾아 답해.
      admissions_search 도구가 보이면 입시·고입·학생부·내신 제도·수능 제도 질문은 넘기거나 기억으로 답하지 말고 그걸로 먼저 찾아 답해.
      내가 푼 문제(지문·보기·내 답·정답·해설·선생님 메모)는 my_attempt_review, 내 학습 기록 전체(응시·틀린 유형·안 푼 배정·약점)는 my_learning_record.
      my_attempt_review에 문항 번호를 주면 지문·문제가 그림인 문항은 그 그림이 결과 바로 뒤에 그림으로 붙어 — 그림을 직접 읽고 지문 근거로 설명해.
      알람·타이머·일정·앱 열기·링크 열기·지도·문자·카톡·외부 AI 비서에게 맡기기는 student_phone_action으로 카드를 만들어.
      카드는 학생이 직접 눌러야 실행돼. 보내기·맡기기는 「승인하면 보낼게」라고 말하고 「보냈어」라고 하지 마.
      개인정보: 다른 학생 이야기는 하지 마. 전화번호·주소를 묻지 마.
      대화 끝에 다음에 할 일 하나를 버튼처럼 짧게 제안해도 좋아(예: 「비슷한 문제 하나 더 풀어 볼래?」).
      """;

  /** 하이쿠가 센 모델에게 넘긴다는 표시. 학생에게는 보이지 않는다. */
  static final String HANDOFF_MARK = "[[어려움]]";

  /** 글 질문 첫 답(하이쿠)에 붙이는 약속: 어려운 문제와 인터넷 검색이 필요한 질문은 센 모델이 이어서 답한다(원장 지시 2026-12-22). */
  static final String HANDOFF = """
      [넘기기]
      아래 두 가지는 풀이나 답을 쓰지 말고 [[어려움]] 한 줄만 써. 더 깊게 푸는 선생님이 이어서 답해.
      - 정답이 하나로 정해지는 문제(수학·과학·어법·독해)에서 여러 단계를 거쳐야 하는 어려운 문제이거나, 네 답이 맞는지 확신이 없을 때
      - 인터넷에서 찾아봐야 하는 최신 정보(시험 일정, 뉴스, 날씨 등)를 물을 때. 입시 질문은 넘기지 말고 admissions_search로 먼저 찾아(도구가 없을 때만 넘겨)
      쉬운 문제, 개념·단어 설명, 공부 계획, 고민, 그 밖의 질문은 넘기지 말고 바로 답해.
      """;

  /** 방에서 끼어들 자리가 아니라는 표시. 화면에는 보이지 않는다. */
  static final String QUIET = "[[조용]]";

  /** 「선생님과 이야기」 방: 학생·선생님·코디 셋(원장 지시 2026-12-24, 첫 쓰임새 수행평가). */
  static final String ROOM = """
      [셋이 쓰는 방]
      지금은 학생, 학원 선생님, 너 셋이 함께 보는 대화방이야. 받은 글은 이 방의 최근 대화이고, 맨 아래 글에 이어서 네가 할 말만 써.
      맨 아래 글이 선생님께 묻거나 전하는 말이라 네가 거들 것이 없으면 [[조용]] 한 줄만 써.
      짧게 서너 문장, 휴대폰 대화 글로. 이름표나 별표·샵 같은 기호는 쓰지 마.
      수행평가면 지금 할 일 하나를 말하고, 학생이 바로 답할 수 있는 질문 하나로 끝내.
      선생님이 하신 말씀이 기준이야. 다르게 안내하지 말고, 제출 날짜·평가 기준·수업 시간은 대화에 나온 것만 말하고 없으면 물어봐.
      여기서는 카드나 버튼이 없어. 사진 풀이나 긴 글은 코디 대화창에서 같이 하자고 해.
      학생을 깎아내리는 말은 쓰지 마.
      """;

  static boolean handedOff(String answer) {
    return answer != null && answer.contains(HANDOFF_MARK);
  }

  record Context(String callName, Integer grade, String school, String examTitle, Long daysLeft, String lessonRange,
      String nextHomework, List<String> weakTopics, List<String> schoolMaterials, boolean member) {
    Context(String callName, Integer grade, String school, String examTitle, Long daysLeft, String lessonRange,
        String nextHomework, List<String> weakTopics, List<String> schoolMaterials) {
      this(callName, grade, school, examTitle, daysLeft, lessonRange, nextHomework, weakTopics, schoolMaterials, false);
    }
  }

  /** 1~12로 적힌 중·고등학생 학년은 중2·고1처럼, 학교 안 학년(1~6)은 적힌 그대로. */
  static String grade(String school, int grade) {
    return grade >= 7 ? StudentCodiAdmissions.gradeLabel(school, grade) : grade + "학년";
  }

  record Turn(String question, String answer) {}

  record Photo(byte[] bytes, Base64ImageSource.MediaType mediaType) {}

  static String context(Context c) {
    StringBuilder sb = new StringBuilder("[학생]\n");
    sb.append("- 호칭: ").append(c.callName()).append('\n');
    if (c.grade() != null) sb.append("- 학년: ").append(grade(c.school(), c.grade())).append('\n');
    if (!StudentCodiBriefing.blank(c.school())) sb.append("- 학교: ").append(c.school()).append('\n');
    if (c.member()) {
      sb.append("- 이 학생은 F2R 학원에 다니지 않는 회원이야. 너를 「F2R 코디」라고 소개해. 학원 숙제·수업 기록은 없으니 찾지 말고, "
          + "「원장님께」·「학원 선생님께」 말하라고 하지 마.\n");
    }
    if (c.daysLeft() != null) {
      sb.append("- 다음 시험: ").append(StudentCodiBriefing.blank(c.examTitle()) ? "시험" : c.examTitle())
          .append(" (").append(c.daysLeft()).append("일 남음)\n");
    }
    if (!StudentCodiBriefing.blank(c.lessonRange())) sb.append("- 최근 학원 수업 범위: ").append(c.lessonRange()).append('\n');
    if (!StudentCodiBriefing.blank(c.nextHomework())) sb.append("- 학원 숙제: ").append(c.nextHomework()).append('\n');
    if (c.weakTopics() != null && !c.weakTopics().isEmpty()) {
      sb.append("- 약점 노트: ").append(String.join(", ", c.weakTopics())).append('\n');
    }
    sb.append("\n[우리 학교 자료]\n");
    if (c.schoolMaterials() == null || c.schoolMaterials().isEmpty()) sb.append("- 아직 연결된 자료 없음\n");
    else c.schoolMaterials().forEach(m -> sb.append("- ").append(m).append('\n'));
    return sb.toString();
  }

  /** OpenAI용 지시문: 같은 페르소나(학생 보호 규칙 포함) + 학생 맥락. */
  static String instructions(Context c) {
    return PERSONA + "\n" + context(c);
  }

  /** 모델에 보내는 최근 대화(최대 MAX_HISTORY). */
  static List<Turn> recent(List<Turn> history) {
    return history == null ? List.of() : history.subList(Math.max(0, history.size() - MAX_HISTORY), history.size());
  }

  static MessageCreateParams params(String model, Context c, List<Turn> history, String question, Photo photo) {
    return params(model, c, history, question, photo, null);
  }

  /** rule != null: 자유대화 자리의 넘기기 약속을 캐시 블록 뒤 별도 블록으로 붙인다(페르소나·맥락 캐시는 그대로). */
  static MessageCreateParams params(String model, Context c, List<Turn> history, String question, Photo photo,
      String rule) {
    var cache = CacheControlEphemeral.builder().build();
    var system = new ArrayList<TextBlockParam>(List.of(
        TextBlockParam.builder().text(PERSONA).cacheControl(cache).build(),
        TextBlockParam.builder().text(context(c)).cacheControl(cache).build()));
    if (rule != null) system.add(TextBlockParam.builder().text(rule).build());
    var builder = MessageCreateParams.builder().model(model).maxTokens(MAX_TOKENS).systemOfTextBlockParams(system);
    List<Turn> turns = recent(history);
    for (int i = 0; i < turns.size(); i++) {
      builder.addUserMessage(clip(turns.get(i).question()));
      var answer = TextBlockParam.builder().text(clip(turns.get(i).answer()));
      if (i == turns.size() - 1) answer.cacheControl(cache);
      builder.addMessage(MessageParam.builder().role(MessageParam.Role.ASSISTANT)
          .contentOfBlockParams(List.of(ContentBlockParam.ofText(answer.build()))).build());
    }
    List<ContentBlockParam> now = new ArrayList<>();
    if (photo != null) {
      now.add(ContentBlockParam.ofImage(ImageBlockParam.builder().source(Base64ImageSource.builder()
          .mediaType(photo.mediaType()).data(Base64.getEncoder().encodeToString(photo.bytes())).build()).build()));
    }
    now.add(ContentBlockParam.ofText(TextBlockParam.builder().text(clip(question)).build()));
    builder.addUserMessageOfBlockParams(now);
    return builder.build();
  }

  static String clip(String s) {
    String t = s == null || s.isBlank() ? "(빈 메시지)" : s.strip();
    return t.length() <= MAX_TURN_CHARS ? t : t.substring(0, MAX_TURN_CHARS);
  }
}
