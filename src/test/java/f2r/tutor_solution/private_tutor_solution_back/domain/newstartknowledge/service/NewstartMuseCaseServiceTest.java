package f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartKnowledgeItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartKnowledgeItem.KnowledgeStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartKnowledgeItem.SourceType;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartKnowledgeStatusLog;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.repository.NewstartKnowledgeItemRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.repository.NewstartKnowledgeStatusLogRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.service.NewstartMuseCaseService.Command;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

@DisplayName("뮤즈 사례 등록 — 가림·표시·중복 방지(가상 사례)")
class NewstartMuseCaseServiceTest {
  final NewstartKnowledgeItemRepository items = mock(NewstartKnowledgeItemRepository.class);
  final NewstartKnowledgeStatusLogRepository logs = mock(NewstartKnowledgeStatusLogRepository.class);
  final NewstartMuseCaseService service = new NewstartMuseCaseService(items, logs);

  static Command command(boolean confirmed, String result, String kind) {
    return new Command("가상 후순위 담보 상담", "별빛여우님 글. 성명: 홍길동, 010-1234-5678, 서울시 강남구 역삼동 12-3 거주",
        "계좌 123-456-789012로 납입 중이며 상담원 안내가 엇갈림", confirmed, result, null, List.of(7L, 8L), kind, null);
  }

  NewstartKnowledgeItem save() {
    var captor = ArgumentCaptor.forClass(NewstartKnowledgeItem.class);
    verify(items).saveAndFlush(captor.capture());
    return captor.getValue();
  }

  void storable() {
    when(items.findByDedupKey(any())).thenReturn(Optional.empty());
    when(items.saveAndFlush(any())).thenAnswer(i -> {
      NewstartKnowledgeItem item = i.getArgument(0);
      item.setKnowledgeId(99L);
      return item;
    });
    when(items.findAllById(anyIterable())).thenReturn(
        List.of(NewstartKnowledgeItem.builder().knowledgeId(7L).status(KnowledgeStatus.ACTIVE).build()));
  }

  @Test
  @DisplayName("given 개인정보가 든 미확인 카페 사례 when 등록 then 가려서 바로 ACTIVE, 뮤즈 등록·확인되지 않은 사례 표시와 기록")
  void masksAndMarks() {
    // given
    storable();

    // when
    var out = service.register(command(false, null, "카페 사례"), NewstartMuseCaseService.MUSE);

    // then
    var saved = save();
    assertThat(saved.getTitle()).isEqualTo("[확인되지 않은 사례] 가상 후순위 담보 상담");
    assertThat(saved.getContent() + saved.getSummary())
        .doesNotContain("별빛여우", "홍길동", "역삼동", "5678", "789012", "123-")
        .contains("한 회원", "[결과] 미확인", "공식 규정이 아닙니다");
    assertThat(saved.getStatus()).isEqualTo(KnowledgeStatus.ACTIVE);
    assertThat(saved.getSourceType()).isEqualTo(SourceType.CAFE_ARTICLE);
    assertThat(saved.getCreatedBy()).isEqualTo("뮤즈 등록");
    assertThat(saved.getTags()).contains("뮤즈 등록", "결과 미확인");
    assertThat(saved.getConfidence()).isEqualTo("UNCONFIRMED_CASE");
    assertThat(saved.getRelatedCaseIds()).isEqualTo("7");
    assertThat(out.id()).isEqualTo(99L);
    assertThat(out.missingRelatedIds()).containsExactly(8L);
    verify(logs).save(any(NewstartKnowledgeStatusLog.class));
  }

  @Test
  @DisplayName("given 결과를 확인한 상담 사례 when 등록 then 미확인 표시가 없고 회원에게 안 보이는 상담 분류")
  void confirmedConsult() {
    // given
    storable();

    // when
    service.register(command(true, "약정 완료", "상담 사례"), NewstartMuseCaseService.ASSISTANT);

    // then
    var saved = save();
    assertThat(saved.getTitle()).doesNotContain("확인되지 않은");
    assertThat(saved.getContent()).contains("[결과] 약정 완료");
    assertThat(saved.getCategory()).isEqualTo("새출발 비대면 상담 사례");
    assertThat(saved.getCreatedBy()).isEqualTo("비서 등록");
  }

  @Test
  @DisplayName("given 이미 등록한 같은 글 when 다시 등록 then 새로 만들지 않는다")
  void duplicate() {
    // given
    when(items.findByDedupKey(any())).thenReturn(Optional.of(
        NewstartKnowledgeItem.builder().knowledgeId(5L).title("t").content("c").status(KnowledgeStatus.ARCHIVED).build()));

    // when
    var out = service.register(command(false, null, "카페 사례"), NewstartMuseCaseService.MUSE);

    // then
    assertThat(out.unchanged()).isTrue();
    assertThat(out.id()).isEqualTo(5L);
    assertThat(out.status()).isEqualTo("ARCHIVED");
    verify(items, never()).saveAndFlush(any());
  }

  @Test
  @DisplayName("given 모르는 근거 종류·확인했다는데 빈 결과 when 등록 then 저장하지 않고 거절")
  void rejectsBadInput() {
    // given
    storable();

    // when / then
    assertThatThrownBy(() -> service.register(command(false, null, "공식 규정"), NewstartMuseCaseService.MUSE)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.register(command(true, " ", "카페 사례"), NewstartMuseCaseService.MUSE)).isInstanceOf(IllegalArgumentException.class);
    verify(items, never()).saveAndFlush(any());
  }
}
