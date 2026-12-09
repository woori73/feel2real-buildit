package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.time.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class MeetingWorker {
  private final MeetingRecords records;
  private final MeetingCloud cloud;
  private final MeetingNotes notes;

  MeetingWorker(MeetingRecords records, MeetingCloud cloud, MeetingNotes notes) {
    this.records = records;
    this.cloud = cloud;
    this.notes = notes;
  }

  @Scheduled(fixedDelayString = "${codi.meeting-record.poll-ms:15000}")
  void tick() {
    for (var id : records.due()) {
      var job = records.claim(id);
      if (job != null) process(job);
    }
  }

  void process(RecordJob job) {
    try {
      if (job.phase.equals("DELETING")
          || job.phase.equals("DISCARDING")
          || job.phase.equals("FINALIZING")) {
        cloud.cleanup(job);
        String next =
            switch (job.phase) {
              case "DELETING" -> "DELETED";
              case "FINALIZING" -> "DONE";
              default -> "FAILED";
            };
        records.advance(job, next, 0, null);
        return;
      }
      if (job.consentAt.plus(Duration.ofHours(23)).isBefore(Instant.now())
          || job.phase.equals("UPLOADING")) {
        records.advance(job, "DISCARDING", 0, null);
        return;
      }
      switch (job.phase) {
        case "SUBMITTED" -> {
          cloud.completeUpload(job);
          if (!cloud.validMedia(job)) {
            records.advance(job, "DISCARDING", 0, null);
            return;
          }
          cloud.start(job);
          records.advance(job, "TRANSCRIBING", 15, null);
        }
        case "TRANSCRIBING" -> {
          switch (cloud.status(job).transcriptionJobStatus()) {
            case COMPLETED -> {
              cloud.removeOriginal(job);
              records.advance(job, "SUMMARIZING", 0, null);
            }
            case FAILED -> {
              cloud.removeOriginal(job);
              records.advance(job, "DISCARDING", 0, null);
            }
            default -> records.advance(job, job.phase, 30, null);
          }
        }
        case "SUMMARIZING" -> {
          var report = notes.summarize(cloud.transcript(job), records.cells(job));
          records.advance(job, "FINALIZING", 0, report);
        }
        default -> records.advance(job, "DISCARDING", 0, null);
      }
    } catch (Exception transientFailure) {
      // Provider errors may include quoted transcript data. Retry without logging the payload.
      records.advance(job, job.phase, 60, null);
    }
  }
}
