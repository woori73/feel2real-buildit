package f2r.tutor_solution.private_tutor_solution_back.domain.easy.controller;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyFixedExpenseService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyFixedExpenseService.Request;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyFixedExpenseService.View;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 고정 지출(정기 예정 거래) 등록·수정·삭제. {@code /api/admin/**} → ROLE_ADMIN (SecurityConfig). */
@RestController
@RequestMapping("/api/admin/easy/fixed-expenses")
@RequiredArgsConstructor
public class EasyFixedExpenseController {

  private final EasyFixedExpenseService service;

  @GetMapping
  public ResponseEntity<List<View>> list(@RequestParam("businessId") Long businessId) {
    return ResponseEntity.ok(service.list(businessId));
  }

  @PostMapping
  public ResponseEntity<View> create(@RequestBody Request request) {
    return ResponseEntity.ok(service.create(request));
  }

  @PutMapping("/{fixedExpenseId}")
  public ResponseEntity<View> update(@PathVariable Long fixedExpenseId, @RequestBody Request request) {
    return ResponseEntity.ok(service.update(fixedExpenseId, request));
  }

  /** 물리 삭제. 이미 짝지어진 거래·분개는 남긴다. */
  @DeleteMapping("/{fixedExpenseId}")
  public ResponseEntity<Void> delete(@PathVariable Long fixedExpenseId, @RequestParam("businessId") Long businessId) {
    service.delete(businessId, fixedExpenseId);
    return ResponseEntity.noContent().build();
  }
}
