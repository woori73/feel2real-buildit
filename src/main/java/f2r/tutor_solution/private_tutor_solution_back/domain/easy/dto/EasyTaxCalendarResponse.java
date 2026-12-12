package f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * 학원(면세 개인사업자) 세무 달력 — 기간 안의 신고·납부 기한.
 *
 * @param items 실제 기한(휴일이면 다음 날) 순서
 */
public record EasyTaxCalendarResponse(
    LocalDate from,
    LocalDate to,
    List<Item> items,
    List<String> notes
) {
  /**
   * @param date 실제 기한(토·일·공휴일이면 다음 날로 미룬 날)
   * @param originalDate 법에 적힌 날
   * @param moved 휴일 때문에 미뤄졌는지
   * @param holidayChecked 그해 공휴일표로 확인했는지(false면 주말만 반영)
   */
  public record Item(
      LocalDate date,
      LocalDate originalDate,
      boolean moved,
      String key,
      String title,
      String basis,
      String note,
      boolean holidayChecked
  ) {
  }
}
