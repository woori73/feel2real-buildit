package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import java.util.function.Consumer;

/**
 * 「비서들에게 묻기」 종합 의견을 쓰는 모델 자리. 코디 보통 모델 길(운영 ChatGPT, Claude도 같은 계약)을 쓰고, 고정 지시(system)는
 * prompt caching 대상으로 맨 앞에 둔다. 글 조각이 나오는 대로 delta로 넘긴다(화면이 바로 보인다). 반환: 전체 글.
 */
public interface AskSynthesizer {
  String write(String system, String input, Consumer<String> delta);
}
