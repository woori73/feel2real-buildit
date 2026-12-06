package f2r.tutor_solution.private_tutor_solution_back.domain.wikihome.controller;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import f2r.tutor_solution.private_tutor_solution_back.config.SecurityConfig;
import f2r.tutor_solution.private_tutor_solution_back.config.security.CookieUtil;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.wikihome.dto.WikiHomeFeedResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.wikihome.dto.WikiHomeFeedResponse.PopularDownloads;
import f2r.tutor_solution.private_tutor_solution_back.domain.wikihome.dto.WikiHomeFeedResponse.RecentMemberItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.wikihome.service.PopularDownloadService;
import f2r.tutor_solution.private_tutor_solution_back.domain.wikihome.service.WikiHomeFeedService;
import f2r.tutor_solution.private_tutor_solution_back.domain.wikilive.dto.WikiLiveMessageResponse;
import java.time.LocalDateTime;
import java.util.List;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@DisplayName("Wiki 메인 데이터 — 관리자 전용")
@WebMvcTest(controllers = WikiHomeFeedController.class)
@AutoConfigureMockMvc
@Import({SecurityConfig.class, JwtTokenProvider.class, CookieUtil.class})
@TestPropertySource(properties = {
    "app.jwt.secret=12345678901234567890123456789012",
    "app.jwt.expiration-seconds=86400",
    "app.jwt.cookie-name=ACCESS_TOKEN",
    "app.jwt.secure-cookie=false"
})
class WikiHomeFeedControllerWebMvcTest {

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider tokenProvider;

  @MockitoBean WikiHomeFeedService homeFeedService;
  @MockitoBean PopularDownloadService popularDownloadService;
  @MockitoBean AcademyRepository academyRepository;

  @Test
  @DisplayName("given 익명·학생 when Wiki 홈 데이터를 요청 then 로그인·관리자 권한이 필요하다")
  void givenGuestAndStudent_whenOpeningHomeFeed_thenRequiresAdmin() throws Exception {
    Cookie student = new Cookie("ACCESS_TOKEN", tokenProvider.issue(1L, "member", "STUDENT"));
    mockMvc.perform(get("/api/wiki/home-feed")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/wiki/home-feed").cookie(student)).andExpect(status().isForbidden());
    verifyNoInteractions(homeFeedService);
  }

  @Test
  @DisplayName("given 관리자 when Wiki 홈 데이터를 요청 then 기존 활동 피드를 받는다")
  void givenAdmin_whenOpeningHomeFeed_thenReturnsActivity() throws Exception {
    when(homeFeedService.homeFeed()).thenReturn(new WikiHomeFeedResponse(
        List.of(), List.of(), List.of(new RecentMemberItem("김OO", LocalDateTime.now())),
        List.of(new WikiLiveMessageResponse(1L, "박OO", "안녕하세요", LocalDateTime.now())),
        new PopularDownloads("최근 24시간", 24, List.of())));

    Cookie token = new Cookie("ACCESS_TOKEN", tokenProvider.issue(1L, "admin", "ADMIN"));
    mockMvc.perform(get("/api/wiki/home-feed").cookie(token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.recentMembers[0].displayName").value("김OO"))
        .andExpect(jsonPath("$.liveMessages[0].message").value("안녕하세요"));
  }

  @Test
  @DisplayName("given 관리자·익명 when 인기 자료를 요청 then 권한을 확인한다")
  void givenAdminAndGuest_whenOpeningPopularDownloads_thenRequiresAdmin() throws Exception {
    when(popularDownloadService.getPopularDownloads())
        .thenReturn(new PopularDownloads("최근 7일", 168, List.of()));

    Cookie admin = new Cookie("ACCESS_TOKEN", tokenProvider.issue(1L, "admin", "ADMIN"));
    mockMvc.perform(get("/api/wiki/popular-downloads")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/wiki/popular-downloads").cookie(admin))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.periodLabel").value("최근 7일"));
  }
}
