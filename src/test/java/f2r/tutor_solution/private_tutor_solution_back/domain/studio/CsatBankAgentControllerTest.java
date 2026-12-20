package f2r.tutor_solution.private_tutor_solution_back.domain.studio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.problemgenerator.service.WikiIdentitySigner;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;

/** 가짜 열쇠·가짜 서명 비밀만 사용한다. */
class CsatBankAgentControllerTest {
  private final StudioAgentController agent = mock(StudioAgentController.class);
  private final WikiIdentitySigner signer = new WikiIdentitySigner("test-identity-secret-0123456789-abcdef");
  private final CsatBankWiki wiki = new CsatBankWiki(signer);
  private final CsatBankAgentController controller = new CsatBankAgentController(agent, wiki);
  private final AuthenticatedPrincipal modu = new AuthenticatedPrincipal(7L, "modu", "TUTOR", null);

  @Test
  void givenPrincipal_whenBuild_thenFixedWikiPathAndSignedIdentity() {
    // given: 운영 계정 신원
    // when: 문항 넣기 요청을 만든다
    var request = wiki.build("POST", "/api/csat/bank/items", "application/json", "{}".getBytes(), modu);
    // then: Wiki 문제은행 경로로 가고 운영 계정 서명이 붙는다
    assertEquals("http://127.0.0.1:8000/api/csat/bank/items", request.uri().toString());
    assertEquals("POST", request.method());
    assertEquals("modu", request.headers().firstValue("X-BuildIt-Login-Id").orElseThrow());
    assertEquals("TUTOR", request.headers().firstValue("X-BuildIt-Role").orElseThrow());
    assertTrue(request.headers().firstValue("X-BuildIt-Signature").isPresent());
  }

  @Test
  void givenWrongToken_whenItems_thenRejectedBeforeWiki() {
    // given: 열쇠 확인이 실패한다
    var http = new MockHttpServletRequest("POST", "/api/studio-agent/csat-bank/items");
    when(agent.authenticate(any())).thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED, "invalid_token"));
    // when / then: 401로 끝나고 Wiki를 부르지 않는다
    var e = assertThrows(ResponseStatusException.class, () -> controller.items(http));
    assertEquals(401, e.getStatusCode().value());
  }

  @Test
  void givenEmptyBody_whenAudio_thenBadRequest() {
    // given: 열쇠는 맞지만 mp3 내용이 없는 요청
    var http = new MockHttpServletRequest("PUT", "/api/studio-agent/csat-bank/audio");
    http.setQueryString("bank_key=" + java.net.URLEncoder.encode("서바이벌 12쪽 1번", java.nio.charset.StandardCharsets.UTF_8));
    http.setContentType("audio/mpeg");
    when(agent.authenticate(any())).thenReturn(modu);
    // when / then
    var e = assertThrows(ResponseStatusException.class, () -> controller.audio(http));
    assertEquals(400, e.getStatusCode().value());
  }

  @Test
  void givenEncodedQuery_whenBankKey_thenDecodedWithoutTouchingBody() {
    // given: 한글·공백이 인코딩된 쿼리
    String q = "x=1&bank_key=" + java.net.URLEncoder.encode("수능특강 영어듣기 (26006-0191)", java.nio.charset.StandardCharsets.UTF_8);
    // when / then
    assertEquals("수능특강 영어듣기 (26006-0191)", CsatBankWiki.bankKey(q));
    assertEquals(null, CsatBankWiki.bankKey("x=1"));
    assertEquals(null, CsatBankWiki.bankKey(null));
  }

  @Test
  void givenRawMp3_whenWrap_thenSingleFileMultipart() {
    // given: 가짜 mp3 bytes
    byte[] mp3 = {1, 2, 3};
    // when
    String out = new String(CsatBankWiki.wrapMp3("bnd", mp3), java.nio.charset.StandardCharsets.ISO_8859_1);
    // then: file 필드 하나에 원본이 그대로 들어간다
    assertTrue(out.startsWith("--bnd\r\nContent-Disposition: form-data; name=\"file\"; filename=\"audio.mp3\""));
    assertTrue(out.contains("\r\n\r\n\u0001\u0002\u0003\r\n--bnd--"));
  }
}
