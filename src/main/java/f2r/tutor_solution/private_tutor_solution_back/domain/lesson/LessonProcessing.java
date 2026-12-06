package f2r.tutor_solution.private_tutor_solution_back.domain.lesson;

import static f2r.tutor_solution.private_tutor_solution_back.domain.lesson.LessonPolicy.*;

import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
class LessonProcessing {
  final LessonService service;
  final Sessions sessions;
  final Chunks chunks;
  final org.springframework.beans.factory.ObjectProvider<LessonCloud> provider;

  @Transactional
  public void chunk(String id) {
    var sessionId = chunks.sessionFor(id).orElse(null);
    if (sessionId == null) return;
    var s = sessions.locked(sessionId).orElseThrow();
    // Refresh chunk after the session lock to serialize workers, finish, and revocation.
    var c = chunks.locked(id).orElseThrow();
    if (Set.of("CLEAN", "PURGED").contains(c.stage)) return;
    var cloud = provider.getIfAvailable();
    if (cloud == null) return;
    if (c.stage.equals("COPIED") || c.stage.equals("DISCARD")) {
      cloud.erase(c.id);
      c.stage = c.stage.equals("COPIED") ? "CLEAN" : "PURGED";
      return;
    }
    if (c.receivedAt.isBefore(Instant.now().minus(Duration.ofHours(24)))) {
      c.stage = "DISCARD";
      fail(s);
      return;
    }
    if (!service.isEnabled()) return;
    if (!service.hasConsent(s)) {
      c.stage = "DISCARD";
      fail(s);
      return;
    }
    if (c.stage.equals("UPLOADED")) {
      cloud.start(c.id);
      c.stage = "TRANSCRIBING";
    }
    try {
      var transcript = cloud.transcript(c.id);
      if (transcript.isPresent()) {
        c.transcript = transcript.get();
        c.stage = "COPIED";
      }
    } catch (AwsLessonCloud.TranscriptionFailed e) {
      c.stage = "DISCARD";
      fail(s);
    }
  }

  void fail(LessonSession s) {
    s.state = "FAILED";
    if (s.finishedAt == null) s.finishedAt = Instant.now();
  }

  @Transactional
  public void session(String id) {
    var s = sessions.locked(id).orElseThrow();
    var parts = chunks.findBySessionIdOrderBySeqNo(id);
    Instant now = Instant.now();
    if (s.state.equals("RECORDING")
        && (s.startedAt.plusSeconds(7260).isBefore(now)
            || (parts.isEmpty() ? s.startedAt : parts.getLast().receivedAt)
                .plusSeconds(420)
                .isBefore(now))) LessonService.seal(s);
    if (Set.of("CONFIRMED", "UNDONE", "FAILED", "DRAFT").contains(s.state)) {
      Instant anchor = s.confirmedAt != null ? s.confirmedAt : s.finishedAt;
      if (anchor != null && anchor.plus(Duration.ofDays(7)).compareTo(now) <= 0) {
        for (var c : parts) c.transcript = null;
        s.draft = null;
        if (s.confirmedAt == null) s.state = "EXPIRED";
      }
      return;
    }
    if (!s.state.equals("PROCESSING")) return;
    if (s.finishedAt.plus(Duration.ofHours(24)).isBefore(now)) {
      fail(s);
      return;
    }
    if (!service.isEnabled()) return;
    if (!service.hasConsent(s)) {
      s.state = "REVOKED";
      for (var c : parts) {
        c.transcript = null;
        c.stage = "DISCARD";
      }
      return;
    }
    if (parts.isEmpty() || parts.stream().anyMatch(c -> !"CLEAN".equals(c.stage))) return;
    String text = String.join("\n", parts.stream().map(c -> c.transcript).toList());
    if (text.isBlank()) {
      fail(s);
      return;
    }
    String masked = mask(text, service.names(s.businessId));
    var result = provider.getObject().summarize(masked);
    s.draft = JSON.writeValueAsString(result);
    s.state = "DRAFT";
  }
}

@Component
@RequiredArgsConstructor
class LessonSweep {
  final LessonProcessing worker;
  final Sessions sessions;
  final Chunks chunks;

  @Scheduled(fixedDelayString = "${buildit.lesson-summary.poll-delay:PT15S}")
  public void run() {
    // A failed job must not prevent cleanup of other lessons.
    for (String id : chunks.work()) {
      try {
        worker.chunk(id);
        worker.chunk(id);
      } catch (RuntimeException ignored) {
        /* Retry without logging student content or AWS bodies. */
      }
    }
    var now = Instant.now();
    for (String id : sessions.work(now.minusSeconds(420), now.minus(Duration.ofDays(7)))) {
      try {
        worker.session(id);
      } catch (RuntimeException ignored) {
        /* Durable state remains retryable. */
      }
    }
  }
}
