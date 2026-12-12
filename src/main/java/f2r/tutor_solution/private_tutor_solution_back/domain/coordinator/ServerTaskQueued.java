package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

/** 서버 작업(SERVER_TASK)이 대기열에 올랐다. 커밋 뒤 서버 작업자가 받는다. */
public record ServerTaskQueued(String jobId) {}
