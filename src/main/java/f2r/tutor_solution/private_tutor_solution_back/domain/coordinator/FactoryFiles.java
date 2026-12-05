package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studio.StudioService;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.storage.FileStorage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import lombok.RequiredArgsConstructor;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class FactoryFiles {
  public static final long MAX_BYTES = 50L * 1024 * 1024;
  public static final String DOWNLOAD_PATH = "/factory/files/";
  private static final Map<String, String> TYPES = Map.of(
      "pdf", "application/pdf", "html", "text/html", "hwpx", "application/hwp+zip", "zip", "application/zip",
      "mp4", "video/mp4");
  /** 작업 종류별로 올릴 수 있는 확장자. 인강(LECTURE)은 완성 mp4만, 문제제작(PC_TASK)은 문서·압축만. */
  private static final Map<String, java.util.Set<String>> KIND_TYPES = Map.of(
      CoordPcTaskService.KIND, java.util.Set.of("pdf", "html", "hwpx", "zip"),
      CoordLectureService.KIND, java.util.Set.of("mp4"));

  private final JdbcTemplate jdbc;
  private final CoordJobRepository jobs;
  private final AcademyRepository academies;
  private final FileStorage storage;
  private final PlatformTransactionManager transactions;

  public record Upload(String kind, String jobId, String claimHash, String filename, String label) {}
  public record Link(String fileId, String filename, String label) {
    public String path() { return DOWNLOAD_PATH + fileId; }
    public String url() { return "https://feel2real.co.kr" + path(); }
  }
  record Download(String filename, String contentType, long size, InputStream stream) {}

  public static Upload prepare(String jobId, String claimHash, String original, String label) {
    return prepare(CoordPcTaskService.KIND, jobId, claimHash, original, label);
  }

  public static Upload prepare(String kind, String jobId, String claimHash, String original, String label) {
    String filename = original == null ? "" : original.strip();
    if (filename.length() > 180 || filename.indexOf('/') >= 0 || filename.indexOf('\\') >= 0
        || filename.codePoints().anyMatch(Character::isISOControl) || filename.lastIndexOf('.') <= 0) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid_filename");
    }
    if (!KIND_TYPES.getOrDefault(kind, java.util.Set.of()).contains(extension(filename))) throw unsupported();
    String display = label == null || label.isBlank() ? filename : label.strip();
    if (display.codePoints().anyMatch(Character::isISOControl)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid_label");
    }
    return new Upload(kind, jobId, claimHash, filename, display.substring(0, display.offsetByCodePoints(0,
        Math.min(60, display.codePointCount(0, display.length())))));
  }

  public Link store(Upload upload, Path file, long size, byte[] digest) throws IOException {
    try (var in = Files.newInputStream(file)) {
      return storeStream(upload, in, size, digest, () -> {
        CoordJob job = jobs.findLockedByJobIdAndKind(upload.jobId(), upload.kind()).orElseThrow(FactoryFiles::claimClosed);
        if (!CoordJob.RUNNING.equals(job.getStatus()) || !upload.claimHash().equals(job.getFactoryUploadClaimHash()))
          throw claimClosed();
      });
    }
  }

  /** Called only by the typesetter after locking and authorizing the job, inside its bundle transaction. */
  @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
  public Link storeGenerated(String jobId, String filename, String label, byte[] bytes) {
    if (bytes.length > MAX_BYTES) throw new IllegalArgumentException("완성 파일이 50 MiB를 넘습니다.");
    var upload = prepare(jobId, null, filename, label);
    try {
      byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes);
      return storeStream(upload, new java.io.ByteArrayInputStream(bytes), bytes.length, digest, () -> {});
    } catch (IOException e) {
      throw new java.io.UncheckedIOException(e);
    } catch (java.security.NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private Link storeStream(Upload upload, InputStream in, long size, byte[] digest, Runnable authorize) throws IOException {
    String fileId = UUID.randomUUID().toString();
    String safe = upload.filename().replaceAll("[^a-zA-Z0-9._-]", "_");
    String key = storage.saveFactoryFile(upload.jobId(), fileId, safe, in, size);
    var cleanupRegistered = new java.util.concurrent.atomic.AtomicBoolean();
    try {
      new TransactionTemplate(transactions).executeWithoutResult(status -> {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
          @Override public void afterCompletion(int outcome) {
            if (outcome != STATUS_COMMITTED) discardUpload(fileId, key);
          }
        });
        cleanupRegistered.set(true);
        authorize.run();
        jdbc.update("""
            INSERT INTO coord_job_files (file_id, job_id, label, filename, content_type, size_bytes, sha256, storage_key)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """, fileId, upload.jobId(), upload.label(), upload.filename(), TYPES.get(extension(upload.filename())),
            size, HexFormat.of().formatHex(digest), key);
      });
    } catch (RuntimeException | Error failure) {
      if (!cleanupRegistered.get()) discardUpload(fileId, key);
      throw failure;
    }
    return new Link(fileId, upload.filename(), upload.label());
  }

  private void discardUpload(String fileId, String key) {
    if (!storage.deleteReported(key, "UNKNOWN")) {
      LoggerFactory.getLogger(FactoryFiles.class).warn("Factory upload rollback cleanup failed; fileId={}", fileId);
    }
  }

  @Transactional(readOnly = true)
  public Download download(AuthenticatedPrincipal p, String id) throws IOException {
    if (!validId(id)) throw missing();
    var rows = jdbc.queryForList("""
        SELECT job_id, filename, content_type, size_bytes, storage_key
        FROM coord_job_files WHERE file_id=? AND deleted_at IS NULL
        """, id);
    if (rows.isEmpty()) throw missing();
    var file = rows.getFirst();
    CoordJob job = jobs.findById((String) file.get("job_id")).orElseThrow(FactoryFiles::missing);
    boolean allowed = "ADMIN".equals(p.role()) || job.getUserId().equals(p.userId());
    if (!allowed && "TUTOR".equals(p.role())) {
      long academy = CoordPcTaskService.academyId(job);
      allowed = academy > 0 && academies.findByTutor_UserId(p.userId())
          .filter(a -> a.getAcademyId().equals(academy)).isPresent();
    }
    if (!allowed) throw missing();
    long size = ((Number) file.get("size_bytes")).longValue();
    return new Download((String) file.get("filename"), (String) file.get("content_type"), size,
        storage.openRange((String) file.get("storage_key"), 0, size - 1));
  }

  static java.util.Optional<String> downloadFileId(String url) {
    String path = java.net.URI.create(url).getPath();
    if (path == null) return java.util.Optional.empty();
    String cleaned = path.replaceAll(";[^/]*", "").replaceAll("/{2,}", "/");
    try {
      String normalized = new java.net.URI(null, null, cleaned, null).normalize().getPath();
      return normalized.startsWith(DOWNLOAD_PATH)
          ? java.util.Optional.of(normalized.substring(DOWNLOAD_PATH.length())) : java.util.Optional.empty();
    } catch (java.net.URISyntaxException e) {
      throw new IllegalArgumentException("완성 파일 링크의 경로가 올바르지 않습니다.", e);
    }
  }

  void requireJobFile(String jobId, String fileId) {
    if (!validId(fileId) || !Boolean.TRUE.equals(jdbc.queryForObject("""
        SELECT EXISTS(SELECT 1 FROM coord_job_files WHERE job_id=? AND file_id=? AND deleted_at IS NULL)
        """, Boolean.class, jobId, fileId))) {
      throw new IllegalArgumentException("이 작업에 올린 결과 파일만 첨부할 수 있습니다.");
    }
  }

  Map<String, List<Map<String, String>>> boardFiles(List<String> jobIds) {
    if (jobIds.isEmpty()) return Map.of();
    Map<String, List<Map<String, String>>> byJob = new HashMap<>();
    String parameters = String.join(",", java.util.Collections.nCopies(jobIds.size(), "?"));
    jdbc.query("""
        SELECT file_id, job_id, label, filename FROM coord_job_files
        WHERE deleted_at IS NULL AND job_id IN (%s) ORDER BY created_at, file_id
        """.formatted(parameters), rs -> {
          var link = new Link(rs.getString("file_id"), rs.getString("filename"), rs.getString("label"));
          byJob.computeIfAbsent(rs.getString("job_id"), key -> new java.util.ArrayList<>())
              .add(Map.of("label", link.label(), "filename", link.filename(), "path", link.path()));
        }, jobIds.toArray());
    return byJob;
  }

  public static void validateSignature(Path file, String filename) throws IOException {
    String extension = extension(filename);
    if ("mp4".equals(extension)) {
      // ISO BMFF: 4바이트 크기 뒤에 "ftyp" 상자가 와야 한다.
      try (var in = Files.newInputStream(file)) {
        byte[] head = in.readNBytes(8);
        if (head.length < 8 || !"ftyp".equals(new String(head, 4, 4, StandardCharsets.US_ASCII))) throw unsupported();
      }
      return;
    }
    try {
      // Studio handles PDF/ZIP signatures and validates the entire HTML file as UTF-8.
      StudioService.validateType(file, "hwpx".equals(extension) ? "zip" : extension);
    } catch (ResponseStatusException e) {
      throw unsupported();
    }
    if ("hwpx".equals(extension) || "zip".equals(extension)) {
      try (var zip = new ZipFile(file.toFile())) {
        if ("hwpx".equals(extension)) requireHwpxMime(zip);
      } catch (ZipException e) {
        throw unsupported();
      }
    }
    if ("html".equals(extension)) {
      try (var in = Files.newInputStream(file)) {
        String first = new String(in.readNBytes(4096), StandardCharsets.UTF_8).replaceFirst("^\\uFEFF", "").stripLeading();
        if (!first.replaceFirst("(?s)^(?:<!--.*?-->\\s*)+", "")
            .matches("(?is)^(?:<!doctype\\s+html\\b|<(?:html|head|body|meta|title|div|main|section|p|h[1-6]|table)\\b).*")) {
          throw unsupported();
        }
      }
    }
  }

  private static void requireHwpxMime(ZipFile zip) throws IOException {
    var mime = zip.getEntry("mimetype");
    if (mime == null) throw unsupported();
    try (var in = zip.getInputStream(mime)) {
      if (!"application/hwp+zip".equals(new String(in.readNBytes(64), StandardCharsets.US_ASCII))) {
        throw unsupported();
      }
    }
  }

  private static boolean validId(String id) {
    return id != null && id.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
  }

  private static String extension(String filename) {
    return filename.substring(filename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
  }

  private static ResponseStatusException unsupported() {
    return new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "invalid_factory_file_type");
  }

  private static ResponseStatusException missing() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND);
  }

  private static ResponseStatusException claimClosed() {
    return new ResponseStatusException(HttpStatus.CONFLICT, "factory_claim_closed");
  }
}
