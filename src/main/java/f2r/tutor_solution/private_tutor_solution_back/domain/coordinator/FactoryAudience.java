package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import java.net.URI;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

enum FactoryAudience {
  ACADEMY("원장(학원)", List.of("한글 시험지 HWPX", "인쇄용 PDF")),
  STUDENT("학생", learnerFormats()),
  PARENT("학부모", learnerFormats());

  final String label;
  final List<String> formats;

  FactoryAudience(String label, List<String> formats) {
    this.label = label;
    this.formats = formats;
  }

  static FactoryAudience parse(String value) {
    if (value.isBlank()) return ACADEMY;
    try {
      return valueOf(value);
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("requesterType은 ACADEMY·STUDENT·PARENT 중 하나입니다.");
    }
  }

  private static List<String> learnerFormats() {
    return List.of("문제지 PDF", "정답·해설 PDF", "휴대폰용 HTML");
  }

  void verifyDownloads(List<Map<String, String>> downloads, Map<String, String> filenames) {
    var found = new HashSet<String>();
    var seen = new HashSet<String>();
    for (var link : downloads) {
      String path = URI.create(link.get("url")).getPath();
      if (!seen.add(path)) continue;
      String filename = filenames.getOrDefault(path, path).toLowerCase(Locale.ROOT);
      String label = link.get("label");
      if (filename.endsWith(".hwpx")) {
        if (this != ACADEMY) throw new IllegalArgumentException("학생·학부모용 다운로드에는 HWPX를 포함할 수 없습니다.");
        found.add("한글 시험지 HWPX");
      } else if (filename.endsWith(".pdf")) {
        if (this == ACADEMY) found.add("인쇄용 PDF");
        else if (label.contains("정답") || label.contains("해설")) found.add("정답·해설 PDF");
        else if (label.contains("문제지")) found.add("문제지 PDF");
      } else if (filename.endsWith(".html")) {
        found.add("휴대폰용 HTML");
      }
    }
    if (!found.containsAll(formats)) {
      throw new IllegalArgumentException("다운로드에 필요한 파일: " + String.join(", ", formats.stream().filter(f -> !found.contains(f)).toList()));
    }
  }

  String instructions() {
    String list = label + " 요청 결과물: " + String.join(", ", formats) + ". ";
    return list + (this == ACADEMY
        ? "tools/exam-hwp로 조판하고 한글에서 HWPX 형식으로 저장한 뒤 다시 열어 확인한다."
        : "정답과 해설은 문제지에서 분리한다. HTML은 휴대폰에서 세로 1단·큰 글자로 표시하고 수식과 그림을 확인한다. HWPX는 생성하지 않는다.");
  }
}
