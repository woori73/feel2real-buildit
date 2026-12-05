package f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.parentphone.ParentPhoneStore;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class ParentPhonePayService {
  private final EasyTuitionBillLinkRepository links;
  private final EasyStudentRepository students;
  private final ParentPhoneStore phones;
  private final Map<Long, ArrayDeque<Long>> attempts = new HashMap<>();

  @Transactional
  public void update(String token, String phone, boolean consent, boolean delete) {
    phones.requireAvailable();
    String hash = TuitionBillTokens.hash(token);
    if (hash == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    var link =
        links
            .findLockedByTokenHash(hash)
            .filter(l -> l.isOpen(LocalDateTime.now()))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    limit(link.getLinkId(), System.currentTimeMillis());
    var student =
        students
            .findLockedByStudentId(link.getPayment().getStudent().getStudentId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    if (delete) phones.erase(student);
    else {
      if (!consent) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "동의가 필요합니다.");
      phones.save(student, phone, true);
    }
  }

  synchronized void limit(long link, long now) {
    long cutoff = now - 600_000;
    attempts.values().removeIf(q -> q.getLast() <= cutoff);
    var q = attempts.computeIfAbsent(link, k -> new ArrayDeque<>());
    while (!q.isEmpty() && q.getFirst() <= cutoff) q.removeFirst();
    if (q.size() >= 5) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
    q.addLast(now);
  }
}
