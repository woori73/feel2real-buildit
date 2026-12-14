package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import tools.jackson.databind.node.ObjectNode;

final class FactoryTestDownloads {
  private FactoryTestDownloads() {}

  static ObjectNode academyFiles(ObjectNode result) {
    var files = result.putArray("downloads");
    files.addObject().put("label", "한글 시험지 HWPX").put("url", "https://feel2real.co.kr/test/sheet.hwpx");
    files.addObject().put("label", "문제지 PDF").put("url", "https://feel2real.co.kr/test/sheet.pdf");
    return result;
  }
}
