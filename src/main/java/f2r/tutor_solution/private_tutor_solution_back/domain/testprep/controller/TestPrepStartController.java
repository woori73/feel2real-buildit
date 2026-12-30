package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpStartRecord;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpStartRecordRepository;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** SAT·AP 「처음부터」 푼 기록을 학생 계정에 두고, 다른 기기에서도 이어 보게 한다. */
@RestController
@RequestMapping("/api/testprep/start-record")
@RequiredArgsConstructor
public class TestPrepStartController {

  static final int MAX_CHARS = 10_000;
  private static final ObjectMapper JSON = new ObjectMapper();

  private final TpStartRecordRepository records;

  @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
  public String read(@AuthenticationPrincipal AuthenticatedPrincipal me) {
    return records.findById(me.userId()).map(TpStartRecord::getStateJson).orElse("{}");
  }

  @PutMapping
  public ResponseEntity<Void> save(@AuthenticationPrincipal AuthenticatedPrincipal me, @RequestBody String body) {
    if (!acceptable(body)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "기록을 저장하지 못했습니다.");
    records.save(new TpStartRecord(me.userId(), body, LocalDateTime.now()));
    return ResponseEntity.noContent().build();
  }

  static boolean acceptable(String body) {
    if (body == null || body.length() > MAX_CHARS) return false;
    try {
      JsonNode node = JSON.readTree(body);
      return node != null && node.isObject();
    } catch (JsonProcessingException e) {
      return false;
    }
  }
}
