package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead.EachServer;
import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.CodiDemoTuition;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Objects;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
class CodiWorkScreen {
  static final int MAX_BYTES = 96 * 1024;
  private static final Duration RETENTION = Duration.ofMinutes(10);
  private final CoordJobRepository jobs;
  private final CodiHometaxJobs hometax;
  private final CodiDemoTuition demo;
  private final Clock clock;
  private final LinkedHashMap<String, Frame> latest = new LinkedHashMap<>();

  @org.springframework.beans.factory.annotation.Autowired
  CodiWorkScreen(CoordJobRepository jobs, CodiHometaxJobs hometax, CodiDemoTuition demo) {
    this(jobs, hometax, demo, Clock.system(KstTime.ZONE));
  }

  record Frame(int sequence, Instant at, byte[] jpeg) {}
  record View(String status, Frame frame) {}

  static String ticketHash(String id, String ticket) {
    return CoordinatorService.sha256("work-screen/" + id + "/" + ticket);
  }

  private CoordJob demoJob(String id) {
    var job = jobs.findById(id).filter(j -> CodiHometaxJobs.SOURCE.equals(j.getSource())
        && CoordPcTaskService.KIND.equals(j.getKind()) && demo.available(CoordPcTaskService.academyId(j))
        && LocalDateTime.now(clock.withZone(KstTime.ZONE)).isBefore(j.getExpiresAt()));
    return job.orElseThrow(CodiWorkScreen::missing);
  }

  private static ResponseStatusException missing() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND);
  }

  View view(AuthenticatedPrincipal owner, String id) {
    var job = demoJob(id);
    if (owner == null || !Objects.equals(owner.userId(), job.getUserId())
        || !Objects.equals(hometax.academy(owner), CoordPcTaskService.academyId(job))) throw missing();
    synchronized (latest) {
      expire();
      return new View(job.getStatus(), latest.get(id));
    }
  }

  void publish(String id, String ticket, int sequence, InputStream body) throws IOException {
    if (ticket == null || !ticket.matches("[a-f0-9-]{36}")) throw missing();
    var job = demoJob(id);
    String hash = job.getFactoryUploadClaimHash();
    if (!CoordJob.RUNNING.equals(job.getStatus()) || hash == null || !MessageDigest.isEqual(
        hash.getBytes(StandardCharsets.US_ASCII), ticketHash(id, ticket).getBytes(StandardCharsets.US_ASCII))) throw missing();
    if (sequence < 0 || sequence > 5) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    byte[] jpeg = validateFrame(body);
    synchronized (latest) {
      expire();
      var previous = latest.get(id);
      if (previous != null && previous.sequence() >= sequence) return;
      latest.remove(id);
      if (latest.size() >= 32) latest.pollFirstEntry();
      latest.put(id, new Frame(sequence, clock.instant(), jpeg));
    }
  }

  @EachServer
  @Scheduled(fixedDelay = 60000)
  void expire() {
    synchronized (latest) {
      var cutoff = clock.instant().minus(RETENTION);
      latest.values().removeIf(f -> !f.at().isAfter(cutoff));
    }
  }

  private static byte[] validateFrame(InputStream input) throws IOException {
    byte[] bytes = input.readNBytes(MAX_BYTES + 1);
    if (bytes.length > MAX_BYTES) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
    var reader = ImageIO.getImageReadersByFormatName("JPEG").next();
    try (var in = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
      reader.setInput(in);
      if (reader.getWidth(0) != 390 || reader.getHeight(0) != 800) throw new IOException("dimensions");
      // Decode and re-encode pixels, dropping uploaded metadata and trailing bytes.
      var out = new ByteArrayOutputStream();
      try (var encoded = new javax.imageio.stream.MemoryCacheImageOutputStream(out)) {
        ImageIO.write(reader.read(0), "jpeg", encoded);
      }
      return out.toByteArray();
    } catch (IOException | IllegalArgumentException e) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "시연 작업 화면을 확인해 주세요.");
    } finally {
      reader.dispose();
    }
  }
}
