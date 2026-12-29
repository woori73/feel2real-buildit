package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead.EachServer;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** Only the initiating principal and enrolled device can reach this service via the controller. */
@Service
final class CodiPhoneSession {
  static final int LIMIT = 40;
  private final Map<UUID, Run> live = new ConcurrentHashMap<>();
  private final InstantSource clock;
  private final CodiPhonePlanner planner;
  private final CodiChiefCompare chief;

  private static final class Run {
    final long owner;
    final String goal;
    final Instant expires;
    int steps;

    Run(long owner, String goal, Instant expires) {
      this.owner = owner;
      this.goal = goal;
      this.expires = expires;
    }
  }

  CodiPhoneSession(InstantSource clock, CodiPhonePlanner planner, CodiChiefCompare chief) {
    this.clock = clock;
    this.planner = planner;
    this.chief = chief;
  }

  /** 비서실장 시연의 마지막 단계. 시작한 원장의 살아 있는 실행 하나에 한 번만 쓸 수 있다. */
  CodiChiefCompare.Report compare(long owner, UUID id, List<CodiChiefCompare.Answer> answers) {
    Run run = live.get(id);
    if (run == null || run.owner != owner) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    synchronized (run) {
      if (!active(id, run) || !live.remove(id, run))
        throw new ResponseStatusException(HttpStatus.GONE);
    }
    return chief.compare(answers);
  }

  synchronized UUID start(long owner, String goal) {
    if (goal == null || goal.isBlank() || goal.length() > 2000)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    live.values().removeIf(run -> run.owner == owner);
    UUID id = UUID.randomUUID();
    live.put(id, new Run(owner, goal, clock.instant().plus(Duration.ofMinutes(15))));
    return id;
  }

  CodiPhonePlanner.Move step(long owner, UUID id, int sequence, String observation, String jpeg) {
    Run run = live.get(id);
    if (run == null || run.owner != owner) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    synchronized (run) {
      if (!active(id, run)) throw new ResponseStatusException(HttpStatus.GONE);
      if (sequence != run.steps + 1) throw new ResponseStatusException(HttpStatus.CONFLICT);
      if (sequence > LIMIT) {
        live.remove(id, run);
        throw new ResponseStatusException(HttpStatus.GONE);
      }
      run.steps++;
      try {
        var move = planner.next(run.goal, observation, jpeg);
        if (!active(id, run)) throw new ResponseStatusException(HttpStatus.GONE);
        if (sequence == LIMIT || move.tool().equals("phone_done")) live.remove(id, run);
        return move;
      } catch (RuntimeException failure) {
        live.remove(id, run);
        throw failure;
      }
    }
  }

  private boolean active(UUID id, Run run) {
    return live.get(id) == run && run.expires.isAfter(clock.instant());
  }

  void stop(long owner, UUID id) {
    live.computeIfPresent(id, (key, run) -> run.owner == owner ? null : run);
  }

  @EachServer
  @Scheduled(fixedDelay = 60000)
  void expire() {
    live.values().removeIf(run -> !run.expires.isAfter(clock.instant()));
  }
}
