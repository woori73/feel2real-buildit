package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.apache.pdfbox.Loader;

/** Inspect the in-memory artifacts before the caller opens any storage operation. */
public final class ExamSheetCheck {
  private ExamSheetCheck() {}

  public record Result(List<String> problems, List<String> warnings) {
    public boolean ok() {
      return problems.isEmpty();
    }
  }

  public static Result inspect(ExamVersions.Snapshot exam, ExamSheetPdf.Sheets sheets) {
    var problems = new ArrayList<String>();
    var warnings = new ArrayList<String>();
    var numbers = exam.questions().stream().map(ExamVersions.Question::order).toList();
    if (numbers.isEmpty()) problems.add("시험 묶음에 문항이 없습니다.");
    for (int i = 0; i < numbers.size(); i++) {
      if (!Objects.equals(i + 1, numbers.get(i))) problems.add((i + 1) + "번째 문항 번호가 연속되지 않습니다.");
    }
    inspectFile("문제지", sheets.paper(), numbers, problems, warnings);
    inspectFile("정답·해설", sheets.key(), numbers, problems, warnings);
    var table = sheets.key().table();
    if (!table.stream().map(ExamSheetPdf.Answer::number).toList().equals(numbers))
      problems.add("정답표 문항 수 또는 번호 불일치");
    if (table.stream().mapToLong(ExamSheetPdf.Answer::points).sum() != exam.maxScore())
      problems.add("정답표 배점 합계 불일치");
    return new Result(List.copyOf(problems), List.copyOf(warnings));
  }

  private static void inspectFile(
      String label,
      ExamSheetPdf.Output output,
      List<Integer> expected,
      List<String> problems,
      List<String> warnings) {
    if (!output.blocks().stream().map(ExamSheetPdf.Block::number).toList().equals(expected))
      problems.add(label + " 문항 수 또는 순서 불일치");
    for (var block : output.blocks()) {
      if (block.oversized()) warnings.add(label + " " + block.number() + "번 문항이 한 단보다 큽니다.");
      else if (block.firstPage() != block.lastPage() || block.firstColumn() != block.lastColumn())
        problems.add(label + " " + block.number() + "번 문항이 갈라졌습니다.");
    }
    try (var doc = Loader.loadPDF(output.pdf())) {
      int pages = doc.getNumberOfPages();
      if (output.footerTotals().size() != pages
          || output.footerTotals().stream().anyMatch(n -> n != pages))
        problems.add(label + " 꼬리말과 실제 쪽수 불일치");
    } catch (IOException e) {
      problems.add(label + " PDF를 열 수 없습니다.");
    }
    output
        .replacements()
        .forEach((cp, count) -> warnings.add(label + " 대체 글자 " + cp + " (" + count + "개)"));
  }
}
