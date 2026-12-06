package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.controller;

import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service.AdmissionsChatService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 관리자 전용 "근거 검색 시험". 코디(admissions_search)와 같은 검색을 질문 여러 개에 한 번에 돌려
 * 근거만 돌려준다. LLM 호출·상담 기록·DB 변경 없음. 평가 문항으로 검색 품질을 잴 때 쓴다.
 */
@RestController
@RequestMapping("/api/admin/admissions")
public class AdmissionsRetrievalCheckController {

    static final int MAX_QUESTIONS = 100;

    private final AdmissionsChatService chatService;

    public AdmissionsRetrievalCheckController(AdmissionsChatService chatService) {
        this.chatService = chatService;
    }

    public record CheckRequest(List<String> questions, Integer academicYear) {}

    public record CheckResult(int index, String question, boolean ok, String message, boolean noEvidence, Integer academicYear,
                              String evidence, String notes, List<AdmissionsChatService.AnswerSource> sources) {}

    @PostMapping("/retrieval-check")
    public ResponseEntity<?> check(@RequestBody CheckRequest request) {
        List<String> questions = request == null ? null : request.questions();
        if (questions == null || questions.isEmpty() || questions.size() > MAX_QUESTIONS) {
            return ResponseEntity.badRequest().body(Map.of("error", "questions는 1~" + MAX_QUESTIONS + "개여야 합니다."));
        }
        List<CheckResult> results = new ArrayList<>();
        for (int i = 0; i < questions.size(); i++) {
            String q = questions.get(i);
            AdmissionsChatService.Retrieval r = chatService.retrieve(q, request.academicYear());
            results.add(new CheckResult(i, q, r.ok(), r.message(), r.noEvidence(), r.academicYear(), r.evidence(), r.notes(), r.sources()));
        }
        return ResponseEntity.ok(Map.of("count", results.size(), "results", results));
    }
}
