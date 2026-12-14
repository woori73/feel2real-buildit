package f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyCollectionRun;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/** CSV 인제스트 결과 — run 요약 + 정규화 실패 행 메시지(원문 그대로 보관되었음을 보증). */
public record EasyCollectionIngestResponse(
    EasyCollectionRunResponse run,
    List<String> rowErrors,
    int scheduledCount,
    /** 이미 받은 원본이거나 장부에 이미 있어 이번에 넣지 않은 행 수(알 수 없으면 null). */
    @JsonInclude(JsonInclude.Include.NON_NULL) Integer existingCount,
    /** 위 제외 행의 금액 합(입출금을 빼지 않은 합). */
    @JsonInclude(JsonInclude.Include.NON_NULL) Long existingTotal
) {
  public EasyCollectionIngestResponse(EasyCollectionRunResponse run, List<String> rowErrors) {
    this(run, rowErrors, 0);
  }

  public EasyCollectionIngestResponse(EasyCollectionRunResponse run, List<String> rowErrors,
      int scheduledCount) {
    this(run, rowErrors, scheduledCount, null, null);
  }

  /** 예정 건수만 바꾼 사본. */
  public EasyCollectionIngestResponse withScheduledCount(int count) {
    return new EasyCollectionIngestResponse(run, rowErrors, count, existingCount, existingTotal);
  }

  public static EasyCollectionIngestResponse of(EasyCollectionRun run, List<String> rowErrors) {
    return new EasyCollectionIngestResponse(EasyCollectionRunResponse.from(run),
        List.copyOf(rowErrors));
  }
}
