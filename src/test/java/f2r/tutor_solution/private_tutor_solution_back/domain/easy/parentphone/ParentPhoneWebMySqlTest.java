package f2r.tutor_solution.private_tutor_solution_back.domain.easy.parentphone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.*;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.*;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
    properties = {
      "app.payment.enabled=true",
      "PARENT_PHONE_ENCRYPTION_KEY=",
      "logging.level.org.springframework.web.servlet.mvc.method.annotation.RequestResponseBodyMethodProcessor=DEBUG"
    })
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class ParentPhoneWebMySqlTest {
  @Autowired MockMvc web;
  @MockitoBean TuitionBillLinkService bills;
  @MockitoBean ParentPhoneCipher cipher;
  @MockitoBean ParentPhonePayService pay;

  @Test
  void givenOpenBill_whenParentViewsAndPosts_thenOnlySuffixRenderedAndSessionRequired(
      CapturedOutput logs) throws Exception {
    String token = TuitionBillTokens.newToken(), path = "/pay/" + token;
    when(cipher.available()).thenReturn(true);
    when(bills.publicView(eq(token), any()))
        .thenReturn(
            Optional.of(
                new TuitionBillLinkService.PublicBill(
                    "시험 학원",
                    "가**생",
                    "2026-12",
                    1000,
                    1000,
                    false,
                    "시험은행",
                    "000",
                    "학원",
                    "1234",
                    LocalDate.now().plusDays(1),
                    "5678")));
    var result = web.perform(get(path)).andExpect(status().isOk()).andReturn();
    assertThat(result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
        .contains("****5678", "지우기")
        .doesNotContain(ParentPhoneTest.PHONE);
    var session = (MockHttpSession) result.getRequest().getSession(false);
    String csrf = ParentPhoneCsrf.token(result.getRequest());
    String input = "{\"phone\":\"" + ParentPhoneTest.PHONE + "\",\"consent\":true}";
    web.perform(post(path + "/parent-phone").contentType(MediaType.APPLICATION_JSON).content(input))
        .andExpect(status().isForbidden());
    web.perform(
            post(path + "/parent-phone")
                .session(session)
                .header("X-F2R-CSRF", csrf)
                .contentType(MediaType.APPLICATION_JSON)
                .content(input))
        .andExpect(status().isNoContent())
        .andExpect(content().string(""));
    verify(pay).update(token, ParentPhoneTest.PHONE, true, false);
    web.perform(post(path + "/parent-phone/delete").session(session).header("X-F2R-CSRF", csrf))
        .andExpect(status().isNoContent());
    verify(pay).update(token, "", false, true);
    web.perform(
            post(path + "/parent-phone")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":" + ParentPhoneTest.PHONE + "x}"))
        .andExpect(status().isBadRequest())
        .andExpect(content().string(""));
    assertThat(logs.getAll()).doesNotContain(ParentPhoneTest.PHONE);
  }
}
