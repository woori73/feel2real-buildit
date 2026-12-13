package f2r.tutor_solution.private_tutor_solution_back.domain.retention;

import java.time.Instant;
import java.util.List;

/** 보관 기간이 지난 기록을 찾고 지우는 저장소(원장 승인 2026-12-13). 모든 삭제는 limit 줄까지만 한 번에 지운다. */
interface RetentionStore {
  /** cutoff보다 먼저 쓴 비서방 글 id(오래된 순, 최대 limit개). */
  List<Long> oldAssistantRoomPostIds(Instant cutoff, int limit);

  /** 이 글들에 붙은 첨부 중 저장소 파일이 아직 남은 것의 storage_key. */
  List<String> attachmentStorageKeys(List<Long> postIds);

  /** 글을 지운다. 첨부 행은 FK CASCADE로 함께 지워진다. 방은 남긴다. */
  int deleteAssistantRoomPosts(List<Long> postIds);

  int deletePhonePortalEvents(Instant cutoff, int limit);

  int deletePhoneAiChannelSends(Instant cutoff, int limit);

  /**
   * 비서들에게 묻기(V1231): cutoff보다 먼저 만든 묻기의 글(질문·종합 의견·채택 이유·안내)을 비운다. 통계 칸(시간·길이·채택·평가·분류)은 남긴다.
   * 비운 묻기 수(최대 limit).
   */
  default int clearCodiAskTexts(Instant cutoff, int limit) {
    return 0;
  }
}
