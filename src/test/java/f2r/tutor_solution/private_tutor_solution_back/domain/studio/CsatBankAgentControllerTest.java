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
  void givenNonMultipart_whenAudio_thenBadRequest() {
    // given: 열쇠는 맞지만 mp3 묶음이 아닌 요청
    var http = new MockHttpServletRequest("PUT", "/api/studio-agent/csat-bank/audio");
    http.setContentType("application/json");
    when(agent.authenticate(any())).thenReturn(modu);
    // when / then
    var e = assertThrows(ResponseStatusException.class, () -> controller.audio(http, "서바이벌 12쪽 1번"));
    assertEquals(400, e.getStatusCode().value());
  }
}
