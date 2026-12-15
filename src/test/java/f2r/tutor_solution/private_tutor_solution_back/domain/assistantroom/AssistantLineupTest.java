package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.CodiOwnerAssistant.Reach;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class AssistantLineupTest {
  final AssistantCatalog catalog = new AssistantCatalog();
  final CodiOwnerAssistantRepository repo = mock(CodiOwnerAssistantRepository.class);
  final List<CodiOwnerAssistant> store = new ArrayList<>();
  final AssistantLineup lineup = new AssistantLineup(catalog, repo);

  AssistantLineupTest() {
    when(repo.findByOwnerUserIdOrderByIdAsc(anyLong()))
        .thenAnswer(i -> store.stream().filter(r -> r.getOwnerUserId().equals(i.getArgument(0))).toList());
    when(repo.findByOwnerUserIdAndCatalogId(anyLong(), anyString())).thenAnswer(i -> store.stream()
        .filter(r -> r.getOwnerUserId().equals(i.getArgument(0)) && i.getArgument(1).equals(r.getCatalogId())).findFirst());
    when(repo.findByIdAndOwnerUserId(anyLong(), anyLong())).thenAnswer(i -> store.stream()
        .filter(r -> r.getId().equals(i.getArgument(0)) && r.getOwnerUserId().equals(i.getArgument(1))).findFirst());
    when(repo.save(any())).thenAnswer(i -> {
      CodiOwnerAssistant row = i.getArgument(0);
      if (row.getId() == null) {
        ReflectionTestUtils.setField(row, "id", 1L + store.size());
        store.add(row);
      }
      return row;
    });
    doAnswer(i -> store.remove((CodiOwnerAssistant) i.getArgument(0))).when(repo).delete(any());
  }

  static AssistantLineup.Form app(String name, String appName) {
    return new AssistantLineup.Form(name, Reach.APP, null, appName, "부동산 시세", null);
  }

  @Test
  void givenNewOwner_whenPooling_thenOnlySixFixedAssistants() {
    // given / when
    var pool = lineup.pool(7L);

    // then
    assertThat(pool).extracting(AssistantCatalog.Entry::id)
        .containsExactlyInAnyOrder("adot-all", "kakao-toktok", "kt-eumcube", "pickle", "muse", "gemini");
  }

  @Test
  void givenOptionalSwitchedOn_whenPooling_thenItJoinsAfterFixedAndOffAgainLeaves() {
    // given
    lineup.setOptional(7L, "claude", true);

    // when
    var on = lineup.pool(7L);
    lineup.setOptional(7L, "claude", false);
    var off = lineup.pool(7L);

    // then
    assertThat(on).hasSize(7).last().extracting(AssistantCatalog.Entry::id).isEqualTo("claude");
    assertThat(off).extracting(AssistantCatalog.Entry::id).doesNotContain("claude");
    assertThat(store).hasSize(1);
  }

  @Test
  void givenFixedOrOtherAssistant_whenSwitching_thenBadRequest() {
    // given / when / then
    assertThatThrownBy(() -> lineup.setOptional(7L, "pickle", false)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> lineup.setOptional(7L, "perplexity", true)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenAddedAppAssistant_whenPoolingAndFinding_thenRelayEntryOpenedByAppName() {
    // given
    lineup.add(7L, app("부동산봇", "부동산 AI"));

    // when
    var pool = lineup.pool(7L);
    var found = lineup.find(7L, "my-1").orElseThrow();

    // then
    assertThat(pool).extracting(AssistantCatalog.Entry::id).contains("my-1");
    assertThat(found.join()).isEqualTo(AssistantCatalog.Join.RELAY);
    assertThat(found.roomLabel()).isEqualTo("부동산봇");
    assertThat(found.goodAt()).isEqualTo("부동산 시세");
    assertThat(found.relayHow()).contains("「부동산 AI」 앱");
    assertThat(lineup.find(8L, "my-1")).isEmpty();
  }

  @Test
  void givenAddedRoomLinkAssistant_whenEntry_thenLinkJoinWithDefaultGoodAt() {
    // given
    lineup.add(7L, new AssistantLineup.Form("새비서", Reach.ROOM_LINK, "com.example.newbot", null, null, null));

    // when
    var entry = lineup.find(7L, "MY-1").orElseThrow();

    // then
    assertThat(entry.join()).isEqualTo(AssistantCatalog.Join.LINK);
    assertThat(entry.androidPackage()).isEqualTo("com.example.newbot");
    assertThat(entry.goodAt()).isEqualTo("원장님이 추가한 비서");
  }

  @Test
  void givenBadForms_whenAdding_thenBadRequestWithKoreanReason() {
    // given / when / then
    assertThatThrownBy(() -> lineup.add(7L, app("피클", "피클"))).hasMessageContaining("이미 있는 비서 이름");
    assertThatThrownBy(() -> lineup.add(7L, app("Claude 듀엣", "x"))).hasMessageContaining("이미 있는 비서 이름");
    assertThatThrownBy(() -> lineup.add(7L, app("코디", "x"))).hasMessageContaining("20자 이내");
    assertThatThrownBy(() -> lineup.add(7L, new AssistantLineup.Form("앱비서", Reach.APP, null, null, null, null)))
        .hasMessageContaining("앱 이름이나 패키지");
    assertThatThrownBy(() -> lineup.add(7L, new AssistantLineup.Form("앱비서", Reach.APP, "not a package", null, null, null)))
        .hasMessageContaining("패키지");
    assertThatThrownBy(() -> lineup.add(7L, new AssistantLineup.Form("앱비서", null, null, "앱", null, null)))
        .hasMessageContaining("닿는 길");
    assertThatThrownBy(() -> lineup.add(7L, new AssistantLineup.Form("앱비서", Reach.APP, null, "앱", "비밀번호를 알려 주세요", null)))
        .hasMessageContaining("비밀번호");
    assertThat(store).isEmpty();
  }

  @Test
  void givenTwentyAdded_whenAddingMore_thenLimitReached() {
    // given
    for (int i = 0; i < AssistantLineup.ADDED_LIMIT; i++) lineup.add(7L, app("비서" + i, "앱" + i));

    // when / then
    assertThatThrownBy(() -> lineup.add(7L, app("하나더", "앱"))).hasMessageContaining("20곳까지");
  }

  @Test
  void givenAddedAssistant_whenEditingAndSwitchingOff_thenChangedAndLeavesPool() {
    // given
    lineup.add(7L, app("부동산봇", "부동산 AI"));

    // when
    var view = lineup.edit(7L, "my-1", new AssistantLineup.Form("부동산봇", Reach.APP, null, "새 앱", "청약", false));

    // then
    assertThat(view.added()).singleElement().satisfies(r -> {
      assertThat(r.appName()).isEqualTo("새 앱");
      assertThat(r.enabled()).isFalse();
    });
    assertThat(lineup.pool(7L)).extracting(AssistantCatalog.Entry::id).doesNotContain("my-1");
  }

  @Test
  void givenAddedAssistant_whenDeleting_thenRowPhysicallyDeleted() {
    // given
    lineup.add(7L, app("부동산봇", "부동산 AI"));

    // when
    var view = lineup.delete(7L, "my-1");

    // then
    verify(repo).delete(any(CodiOwnerAssistant.class));
    assertThat(view.added()).isEmpty();
    assertThat(store).isEmpty();
    assertThatThrownBy(() -> lineup.delete(7L, "my-1")).hasMessageContaining("찾을 수 없습니다");
  }

  @Test
  void givenOwner_whenViewing_thenFixedOptionalAndAddedSections() {
    // given
    lineup.setOptional(7L, "grok", true);

    // when
    var view = lineup.view(7L);

    // then
    assertThat(view.fixed()).hasSize(7).allMatch(AssistantLineup.Row::enabled);
    assertThat(view.fixed()).filteredOn(AssistantLineup.Row::coming).extracting(AssistantLineup.Row::id)
        .containsExactly("naver-assistant");
    assertThat(view.optional()).extracting(AssistantLineup.Row::label, AssistantLineup.Row::enabled)
        .contains(org.assertj.core.groups.Tuple.tuple("그록", true), org.assertj.core.groups.Tuple.tuple("ChatGPT dots", false));
    assertThat(view.added()).isEmpty();
    assertThat(view.note()).contains("두 곳");
  }

  @Test
  void givenUnknownAddedId_whenEditing_thenNotFound() {
    // given / when / then
    assertThatThrownBy(() -> lineup.edit(7L, "my-abc", app("a", "b"))).hasMessageContaining("찾을 수 없습니다");
    assertThat(lineup.find(7L, null)).isEqualTo(Optional.empty());
  }
}
