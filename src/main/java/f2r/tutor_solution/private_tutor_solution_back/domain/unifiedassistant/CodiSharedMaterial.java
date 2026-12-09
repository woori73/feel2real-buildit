package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Imported content is a transcript entry. Only an explicitly attributed delegate reply goes to the tool-free reviewer. */
public record CodiSharedMaterial(String source, UUID peerRequestId) {
  static final String LABEL = "공유 자료";
  static final String TEXT = "공유받은 글\n";
  static final String IMAGE = "공유받은 사진";

  public CodiSharedMaterial {
    if (!LABEL.equals(source) && !CodiChiefCompare.SOURCES.contains(source)) throw invalid();
    if (LABEL.equals(source) && peerRequestId != null) throw invalid();
  }

  void validate(CodiWorkAgent.Request request, boolean hasUploadedFiles) {
    if (request.action() != null || request.replyToCardId() != null || request.voiceInput()
        || request.message() == null || hasUploadedFiles || !request.attachmentSources().isEmpty()) throw invalid();
    if (IMAGE.equals(request.message()) && LABEL.equals(source)) return;
    if (!request.message().startsWith(TEXT)
        || request.message().substring(TEXT.length()).isBlank()
        || request.message().length() > (LABEL.equals(source) ? 10000 : TEXT.length() + CodiChiefCompare.LIMIT)) throw invalid();
  }

  String modelLabel() {
    return LABEL.equals(source) ? LABEL : LABEL + " · " + source;
  }

  String peerLabel() {
    return LABEL + " · " + ("비서 A".equals(source) ? "비서 B" : "비서 A");
  }

  String review(String question, String peerQuestion, CodiChiefCompare chief) {
    if (LABEL.equals(source)) return "대화에 공유 자료를 추가했어요.";
    String peer = "비서 A".equals(source) ? "비서 B" : "비서 A";
    var answer = new CodiChiefCompare.Answer(source, CodiChiefCompare.redact(question.substring(TEXT.length())), true);
    boolean hasPeer = peerQuestion != null && peerQuestion.startsWith(TEXT);
    var other = new CodiChiefCompare.Answer(peer,
        hasPeer ? CodiChiefCompare.redact(peerQuestion.substring(TEXT.length())) : "", hasPeer);
    return chief.compare("비서 A".equals(source) ? List.of(answer, other) : List.of(other, answer)).text();
  }

  static boolean imported(String model) {
    return LABEL.equals(model) || (model != null && model.startsWith(LABEL + " · "));
  }

  private static ResponseStatusException invalid() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, "공유 자료와 출처를 확인해 주세요.");
  }
}
