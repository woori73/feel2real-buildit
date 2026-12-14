package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CodiCitationsTest {

  @Test
  void given_검색_출처에_utm_꼬리가_붙은_답_when_다듬으면_then_꼬리를_떼고_도메인_이름의_출처가_된다() {
    // given
    String answer = "AI 교육 지원이 늘어납니다. ([모두의 AI - 공지](https://www.ai4all.go.kr/notice/12?id=3&utm_source=openai))";

    // when
    String clean = CodiCitations.clean(answer);

    // then
    assertThat(clean).isEqualTo("AI 교육 지원이 늘어납니다. ([ai4all.go.kr](https://www.ai4all.go.kr/notice/12?id=3))");
  }

  @Test
  void given_제목이_빈_출처_when_다듬으면_then_도메인을_이름으로_붙인다() {
    // given
    String answer = "마감은 12월 20일입니다. ([](https://news.example.co.kr/a/1?utm_source=openai&utm_medium=x))";

    // when
    String clean = CodiCitations.clean(answer);

    // then
    assertThat(clean).isEqualTo("마감은 12월 20일입니다. ([news.example.co.kr](https://news.example.co.kr/a/1))");
  }

  @Test
  void given_한_괄호에_같은_주소가_두_번_든_출처_when_다듬으면_then_하나만_남긴다() {
    // given
    String answer = "발표했습니다. ([연합뉴스](https://www.yna.co.kr/view/AKR1?utm_source=openai), [연합](https://www.yna.co.kr/view/AKR1))";

    // when
    String clean = CodiCitations.clean(answer);

    // then
    assertThat(clean).isEqualTo("발표했습니다. ([yna.co.kr](https://www.yna.co.kr/view/AKR1))");
  }

  @Test
  void given_다른_문장에서_같은_출처를_또_댄_답_when_다듬으면_then_두_문장_모두_출처가_남는다() {
    // given
    String answer = "첫 문장. ([ai4all.go.kr](https://ai4all.go.kr/a))\n둘째 문장. ([ai4all.go.kr](https://ai4all.go.kr/a))";

    // when
    String clean = CodiCitations.clean(answer);

    // then
    assertThat(clean).isEqualTo(answer);
  }

  @Test
  void given_쓸_수_없는_주소만_든_출처_when_다듬으면_then_빈_괄호_없이_문장만_남는다() {
    // given
    String answer = "신청은 내일까지입니다. ([안내](javascript:alert(1)))\n로그인 주소. ([x](https://user:pw@example.com/a))";

    // when
    String clean = CodiCitations.clean(answer);

    // then
    assertThat(clean).isEqualTo("신청은 내일까지입니다.\n로그인 주소.");
    assertThat(clean).doesNotContain("()");
  }

  @Test
  void given_문장_끝에_이미_빈_괄호가_남은_답_when_다듬으면_then_빈_괄호를_지운다() {
    // given
    String answer = "공고가 나왔습니다. ()\n지원 대상은 학원입니다()";

    // when
    String clean = CodiCitations.clean(answer);

    // then
    assertThat(clean).isEqualTo("공고가 나왔습니다.\n지원 대상은 학원입니다");
  }

  @Test
  void given_코드와_일반_링크가_섞인_답_when_다듬으면_then_코드의_괄호와_문장_속_링크는_그대로다() {
    // given
    String answer = "함수 f()를 부릅니다. [안내 보기](https://example.com/notice)\n```\nprint ()\n([a](https://a.com))\n```";

    // when
    String clean = CodiCitations.clean(answer);

    // then
    assertThat(clean).isEqualTo(answer);
  }

  @Test
  void given_바깥_뉴스_사이트와_한글_주소_when_쓸_수_있는지_보면_then_링크로_남긴다() {
    // given
    String news = "https://n.news.naver.com/article/001/0015000000";
    String korean = "https://namu.wiki/w/인공지능";

    // when / then
    assertThat(CodiCitations.usable(news)).isEqualTo(news);
    assertThat(CodiCitations.usable(korean)).isEqualTo(korean);
    assertThat(CodiCitations.usable("ftp://files.example.com/a")).isNull();
    assertThat(CodiCitations.domain("https://www.korea.kr:443/x")).isEqualTo("korea.kr");
  }
}
