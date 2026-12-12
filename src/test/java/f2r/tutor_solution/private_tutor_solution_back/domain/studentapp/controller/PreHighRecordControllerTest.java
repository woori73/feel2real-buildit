package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamResult;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.PreHighExamRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.PreHighExamRecordService.MyRecord;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamReviewService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamReviewService.StudentNote;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewView;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

/** 예비고1 내 응시 기록 API·화면: 자기 기록만, 해설·점검(읽기 전용) 주소를 내신 해설 화면에 넘긴다. */
class PreHighRecordControllerTest {

  private final PreHighExamRecordService records = mock(PreHighExamRecordService.class);
  private final StudentExamReviewService reviews = mock(StudentExamReviewService.class);
  private final AuthenticatedPrincipal kid = new AuthenticatedPrincipal(11L, "pseudo-kid", "STUDENT");
  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    mvc = MockMvcBuilders.standaloneSetup(new PreHighRecordController(records, reviews))
        .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
    SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(kid, "", List.of()));
    StudentExamResult mine = mock(StudentExamResult.class);
    when(records.myResult(any(), eq(5L))).thenReturn(mine);
    when(records.myResult(any(), eq(6L))).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));
    when(records.review(mine, true)).thenReturn(new ReviewView(null, "예비고1 영어 6부 · 고2 실전 독해 1회", "NAESIN", null, false,
        null, null, List.of(), List.of(), "", 1, 3));
    when(records.myRecords(any())).thenReturn(List.of(new MyRecord(5L, "prehigh:p6:r1", "예비고1 영어 6부 · 고2 실전 독해 1회", 1,
        "2026-12-12T10:50:00", 3000, 1, 3, 3, 1, 2)));
    when(reviews.preHighNotes(any(), eq(5L))).thenReturn(List.of(new StudentNote(2L, 2, "CONCEPT", "개념", "다시 보기", true)));
  }

  @AfterEach
  void clear() {
    SecurityContextHolder.clearContext();
  }

  @Test
  @DisplayName("given 학원 학생 when 내 기록 목록·해설·점검을 열면 then 내 기록만 보이고 저장하지 않는다(no-store)")
  void ownRecords() throws Exception {
    // given / when / then
    mvc.perform(get("/api/naesintest/pre-high/records")).andExpect(status().isOk())
        .andExpect(jsonPath("$[0].resultId").value(5)).andExpect(jsonPath("$[0].wrongCount").value(2))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Cache-Control", "no-store"));
    mvc.perform(get("/api/naesintest/pre-high/records/5/review")).andExpect(status().isOk())
        .andExpect(jsonPath("$.kind").value("NAESIN"));
    mvc.perform(get("/api/naesintest/pre-high/records/5/checks")).andExpect(status().isOk())
        .andExpect(jsonPath("$[0].reasonLabel").value("개념"));
  }

  @Test
  @DisplayName("given 내 기록 when 해설 화면을 열면 then 내신 해설 화면에 해설·점검 API와 돌아갈 곳을 넘긴다, 남의 기록은 404")
  void page_passesApis() throws Exception {
    // given / when / then
    mvc.perform(get("/naesintest/pre-high/records/5")).andExpect(status().isOk())
        .andExpect(view().name("naesintest/review"))
        .andExpect(model().attribute("reviewApi", "/api/naesintest/pre-high/records/5/review"))
        .andExpect(model().attribute("notesApi", "/api/naesintest/pre-high/records/5/checks"))
        .andExpect(model().attribute("backUrl", "/naesintest/pre-high"))
        .andExpect(model().attributeDoesNotExist("staffReview"));
    mvc.perform(get("/naesintest/pre-high/records/6")).andExpect(status().isNotFound());
    mvc.perform(get("/api/naesintest/pre-high/records/6/review")).andExpect(status().isNotFound());
  }
}
