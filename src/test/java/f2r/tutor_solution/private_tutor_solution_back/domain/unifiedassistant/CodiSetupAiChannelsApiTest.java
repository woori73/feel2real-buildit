package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantCatalog;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneAiChannelStore;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneAiChannels;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.social.oauth.NaverBillingReauth;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** 코디 설정 「허용한 AI 채널」 API: 원장 본인 학원 목록만, 바꾸기는 허용된 Origin에서만. */
class CodiSetupAiChannelsApiTest {
  static final String ORIGIN = "https://feel2real.co.kr";
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR");
  final CodiAppAccess access = mock(CodiAppAccess.class);
  final PhoneAiChannels channels = mock(PhoneAiChannels.class);
  final AssistantCatalog catalog = mock(AssistantCatalog.class);
  final CodiDisconnectAll disconnectAll = mock(CodiDisconnectAll.class);
  MockMvc mvc;

  @BeforeEach
  void setUp() {
    when(access.requireAcademy(owner)).thenReturn(12L);
    when(catalog.entries()).thenReturn(List.of(
        new AssistantCatalog.Entry("test", "테스트비서", "질문", "아쉬운 점", "연결 방식", "com.test.assistant", null, null, AssistantCatalog.Join.LINK,
            AssistantCatalog.Status.AVAILABLE, null, "테스트비서", List.of(), null),
        new AssistantCatalog.Entry("web", "웹비서", "질문", "아쉬운 점", "연결 방식", null, null, "https://apps.apple.com/app/id123456",
            AssistantCatalog.Join.LINK, AssistantCatalog.Status.AVAILABLE, null, "웹비서", List.of(), null)));
    var api = new CodiSetupApi(access, mock(CodiFirstSetup.class), mock(NaverBillingReauth.class), channels, catalog,
        disconnectAll);
    ReflectionTestUtils.setField(api, "origins", List.of(ORIGIN));
    mvc = MockMvcBuilders.standaloneSetup(api).setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
    SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(owner, null, List.of()));
  }

  @AfterEach
  void tearDown() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void givenSavedChannel_whenListing_thenOwnersRowsWithAppNameAndOnlyAndroidAppsToPick() throws Exception {
    // given
    when(channels.list(7L, 12L)).thenReturn(List.of(
        new PhoneAiChannelStore.Row(3L, "com.test.assistant", "테스트비서", Instant.EPOCH),
        new PhoneAiChannelStore.Row(4L, "com.typed.app", "직접 넣은 채널", Instant.EPOCH)));

    // when / then
    mvc.perform(get("/api/dashboard/codi-setup/ai-channels"))
        .andExpect(status().isOk())
        .andExpect(header().string("Cache-Control", "no-store"))
        .andExpect(jsonPath("$.channels[0].id").value(3))
        .andExpect(jsonPath("$.channels[0].appName").value("테스트비서"))
        .andExpect(jsonPath("$.channels[1].appName").doesNotExist())
        .andExpect(jsonPath("$.channels[1].appPackage").value("com.typed.app"))
        .andExpect(jsonPath("$.apps.length()").value(1))
        .andExpect(jsonPath("$.apps[0].androidPackage").value("com.test.assistant"));
  }

  @Test
  void givenSameOrigin_whenAdding_thenSavedForThisOwnerAndAcademy() throws Exception {
    // given
    when(channels.add(7L, 12L, "com.test.assistant", "테스트비서"))
        .thenReturn(new PhoneAiChannelStore.Row(5L, "com.test.assistant", "테스트비서", Instant.EPOCH));

    // when / then
    mvc.perform(post("/api/dashboard/codi-setup/ai-channels").header("Origin", ORIGIN).contentType(MediaType.APPLICATION_JSON)
            .content("{\"appPackage\":\"com.test.assistant\",\"channelName\":\"테스트비서\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(5))
        .andExpect(jsonPath("$.appName").value("테스트비서"));
    verify(channels).add(7L, 12L, "com.test.assistant", "테스트비서");
  }

  @Test
  void givenOtherOrigin_whenAddingOrDeleting_thenRefusedAndNothingChanged() {
    // given / when / then
    assertThatThrownBy(() -> mvc.perform(post("/api/dashboard/codi-setup/ai-channels").header("Origin", "https://evil.example")
            .contentType(MediaType.APPLICATION_JSON).content("{\"appPackage\":\"com.test.assistant\",\"channelName\":\"테스트비서\"}")))
        .hasRootCauseInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> mvc.perform(delete("/api/dashboard/codi-setup/ai-channels/5")))
        .hasRootCauseInstanceOf(AccessDeniedException.class);
    verify(channels, never()).add(anyLong(), anyLong(), any(), any());
    verify(channels, never()).remove(anyLong(), anyLong(), anyLong());
  }

  @Test
  void givenSameOrigin_whenDeleting_thenRemovesThisOwnersRow() throws Exception {
    // given / when / then
    mvc.perform(delete("/api/dashboard/codi-setup/ai-channels/5").header("Origin", ORIGIN)).andExpect(status().isOk());
    verify(channels).remove(7L, 12L, 5L);
  }

  @Test
  void givenDuplicateOrMissingRow_whenChanging_thenConflictOrBadRequest() throws Exception {
    // given
    when(channels.add(anyLong(), anyLong(), any(), any())).thenThrow(new IllegalStateException("이미 허용한 채널이에요."));
    doThrow(new IllegalArgumentException("지울 채널을 찾지 못했어요.")).when(channels).remove(7L, 12L, 9L);

    // when / then
    mvc.perform(post("/api/dashboard/codi-setup/ai-channels").header("Origin", ORIGIN).contentType(MediaType.APPLICATION_JSON)
            .content("{\"appPackage\":\"com.test.assistant\",\"channelName\":\"테스트비서\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message").value("이미 허용한 채널이에요."));
    mvc.perform(delete("/api/dashboard/codi-setup/ai-channels/9").header("Origin", ORIGIN)).andExpect(status().isBadRequest());
    assertThat(owner.codiAcademyId()).isNull(); // 학원은 서버가 정한다(요청 값 아님)
  }

  @Test
  void givenSameOrigin_whenDisconnectingAll_thenRunsForThisOwnerAndReturnsCounts() throws Exception {
    // given
    when(disconnectAll.run(any())).thenReturn(new CodiDisconnectAll.Result(2, 3, 1));

    // when / then
    mvc.perform(post("/api/dashboard/codi-setup/disconnect-all").header("Origin", ORIGIN))
        .andExpect(status().isOk())
        .andExpect(header().string("Cache-Control", "no-store"))
        .andExpect(jsonPath("$.mcpConnections").value(2))
        .andExpect(jsonPath("$.assistantRoomLinks").value(3))
        .andExpect(jsonPath("$.phoneHelper").value(1));
    verify(disconnectAll).run(argThat(p -> p.userId() == 7L && p.codiAcademyId() == 12L));
  }

  @Test
  void givenOtherOrigin_whenDisconnectingAll_thenRefusedAndNothingCut() {
    // given / when / then
    assertThatThrownBy(() -> mvc.perform(post("/api/dashboard/codi-setup/disconnect-all").header("Origin", "https://evil.example")))
        .hasRootCauseInstanceOf(AccessDeniedException.class);
    verify(disconnectAll, never()).run(any());
  }
}
