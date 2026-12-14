package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.transcribe.TranscribeClient;
import software.amazon.awssdk.services.transcribe.model.*;

@Component
class MeetingCloud {
  private final String bucket;
  private final S3Client s3;
  private final S3Presigner signer;
  private final TranscribeClient speech;

  MeetingCloud(
      @Value("${codi.meeting-record.bucket:}") String bucket,
      @Value("${codi.meeting-record.region:ap-northeast-2}") String region) {
    this.bucket = bucket;
    var area = Region.of(region);
    s3 = bucket.isBlank() ? null : S3Client.builder().region(area).build();
    signer = bucket.isBlank() ? null : S3Presigner.builder().region(area).build();
    speech = bucket.isBlank() ? null : TranscribeClient.builder().region(area).build();
  }

  @PreDestroy
  void close() {
    if (s3 != null) {
      s3.close();
      signer.close();
      speech.close();
    }
  }

  boolean configured() {
    return s3 != null;
  }

  record Ticket(String uploadId, String url) {}

  Ticket ticket(RecordJob job) {
    if (s3 == null)
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "회의 기록 저장소 연결을 확인해 주세요.");
    String id =
        s3.createMultipartUpload(
                b ->
                    b.bucket(bucket)
                        .key(job.inputKey())
                        .serverSideEncryption(ServerSideEncryption.AES256))
            .uploadId();
    var part =
        UploadPartRequest.builder()
            .bucket(bucket)
            .key(job.inputKey())
            .uploadId(id)
            .partNumber(1)
            .contentLength(job.mediaBytes)
            .build();
    String url =
        signer
            .presignUploadPart(
                b -> b.uploadPartRequest(part).signatureDuration(Duration.ofMinutes(30)))
            .url()
            .toExternalForm();
    return new Ticket(id, url);
  }

  void completeUpload(RecordJob job) {
    try {
      var parts =
          s3.listParts(b -> b.bucket(bucket).key(job.inputKey()).uploadId(job.uploadId)).parts();
      if (parts.size() != 1
          || parts.getFirst().size() != job.mediaBytes
          || parts.getFirst().partNumber() != 1)
        throw new ResponseStatusException(HttpStatus.CONFLICT, "파일 올리기가 끝난 뒤 다시 시도해 주세요.");
      var part = CompletedPart.builder().partNumber(1).eTag(parts.getFirst().eTag()).build();
      s3.completeMultipartUpload(
          b ->
              b.bucket(bucket)
                  .key(job.inputKey())
                  .uploadId(job.uploadId)
                  .multipartUpload(m -> m.parts(part)));
    } catch (NoSuchUploadException priorCompletion) {
      if (s3.headObject(b -> b.bucket(bucket).key(job.inputKey())).contentLength()
          != job.mediaBytes) throw priorCompletion;
    }
  }

  static StartTranscriptionJobRequest startRequest(String bucket, RecordJob job) {
    return StartTranscriptionJobRequest.builder()
        .transcriptionJobName(job.jobName())
        .languageCode(LanguageCode.KO_KR)
        .settings(s -> s.showSpeakerLabels(true).maxSpeakerLabels(10))
        .mediaFormat(MediaFormat.fromValue(job.format))
        .media(m -> m.mediaFileUri("s3://" + bucket + "/" + job.inputKey()))
        .outputBucketName(bucket)
        .outputKey(job.outputKey())
        .build();
  }

  boolean validMedia(RecordJob job) throws IOException {
    try (var stream = s3.getObject(b -> b.bucket(bucket).key(job.inputKey()).range("bytes=0-15"))) {
      byte[] h = stream.readNBytes(16);
      if (h.length < 8) return false;
      return switch (job.format) {
        case "webm" -> h[0] == 0x1a && h[1] == 0x45 && h[2] == (byte) 0xdf && h[3] == (byte) 0xa3;
        case "m4a", "mp4" -> h[4] == 'f' && h[5] == 't' && h[6] == 'y' && h[7] == 'p';
        case "mp3" ->
            (h[0] == 'I' && h[1] == 'D' && h[2] == '3')
                || (h[0] == (byte) 0xff && (h[1] & 0xe0) == 0xe0);
        default -> false;
      };
    }
  }

  void start(RecordJob job) {
    try {
      speech.startTranscriptionJob(startRequest(bucket, job));
    } catch (ConflictException alreadyStarted) {
      var prior = status(job);
      if (!prior.media().mediaFileUri().equals("s3://" + bucket + "/" + job.inputKey()))
        throw alreadyStarted;
    }
  }

  TranscriptionJob status(RecordJob job) {
    return speech
        .getTranscriptionJob(b -> b.transcriptionJobName(job.jobName()))
        .transcriptionJob();
  }

  void removeOriginal(RecordJob job) {
    s3.deleteObject(b -> b.bucket(bucket).key(job.inputKey()));
  }

  byte[] transcript(RecordJob job) throws IOException {
    try (var input = s3.getObject(b -> b.bucket(bucket).key(job.outputKey()))) {
      if (input.response().contentLength() > 32L * 1024 * 1024)
        throw new IOException("TRANSCRIPT_SIZE");
      return input.readAllBytes();
    }
  }

  void cleanup(RecordJob job) {
    if (job.uploadId != null) {
      try {
        s3.abortMultipartUpload(b -> b.bucket(bucket).key(job.inputKey()).uploadId(job.uploadId));
      } catch (NoSuchUploadException alreadyClosed) {
        /* Upload consumed or expired. */
      }
    }
    removeOriginal(job);
    // If a batch is still running, leave the tombstone for the next cleanup pass.
    try {
      speech.deleteTranscriptionJob(b -> b.transcriptionJobName(job.jobName()));
    } catch (BadRequestException absent) {
      if (!absent
          .awsErrorDetails()
          .errorMessage()
          .toLowerCase(java.util.Locale.ROOT)
          .matches(".*(not found|couldn't be found|does not exist|cannot be found).*"))
        throw absent;
    }
    s3.deleteObject(b -> b.bucket(bucket).key(job.outputKey()));
  }
}
