package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.multipdf.PDFMergerUtility;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
class PlanExport {
  record File(String extension, String mime, byte[] bytes, int pages, List<String> warnings) {}

  private final String python;
  private final Path script;

  PlanExport(
      @Value("${codi.meeting-record.render-python:python3}") String python,
      @Value("${codi.meeting-record.render-script:}") String script) {
    this.python = python;
    this.script = script.isBlank() ? null : Path.of(script).toAbsolutePath();
  }

  File render(MeetingRecords.Export input) {
    String kind = input.rules().output();
    Path dir = null;
    Process process = null;
    try {
      dir = Files.createTempDirectory("codi-form-");
      Files.write(dir.resolve("form.hwpx"), input.template());
      Path renderer = script;
      if (renderer == null) {
        renderer = dir.resolve("meeting-render.py");
        try (var in = getClass().getResourceAsStream("/codi/meeting-render.py")) {
          if (in == null) throw new IOException();
          Files.copy(in, renderer);
        }
      }
      var pb =
          new ProcessBuilder(python, renderer.toString(), kind)
              .directory(dir.toFile())
              .redirectError(ProcessBuilder.Redirect.DISCARD)
              .redirectOutput(ProcessBuilder.Redirect.DISCARD);
      // Keep application/Claude/AWS credentials out of the document renderer.
      var env = pb.environment();
      env.keySet()
          .removeIf(
              k ->
                  !Set.of("PATH", "LANG", "LC_ALL", "LD_LIBRARY_PATH", "FONTCONFIG_PATH")
                      .contains(k));
      env.put("HOME", dir.toString());
      env.put("TMPDIR", dir.toString());
      process = pb.start();
      if (!process.waitFor(75, TimeUnit.SECONDS) || process.exitValue() != 0)
        throw new IOException();
      int pages = Integer.parseInt(Files.readString(dir.resolve("pages")).strip());
      if (pages < 1 || pages > 512) throw new IOException();
      byte[] bytes = input.template();
      if (kind.equals("pdf")) {
        var merger = new PDFMergerUtility();
        long size = 0;
        for (int page = 0; page < pages; page++) {
          Path path = dir.resolve("page-" + page + ".pdf");
          if ((size += Files.size(path)) > (96L << 20)) throw new IOException();
          merger.addSource(path.toFile());
        }
        var out = new ByteArrayOutputStream();
        merger.setDestinationStream(out);
        merger.mergeDocuments(IOUtils.createMemoryOnlyStreamCache());
        bytes = out.toByteArray();
        try (var pdf = Loader.loadPDF(bytes)) {
          pages = pdf.getNumberOfPages();
        }
      } else if (kind.equals("docx")) {
        var doc = dir.resolve("form.docx");
        if (Files.size(doc) > (96L << 20)) throw new IOException();
        bytes = Files.readAllBytes(doc);
      }
      String mime =
          switch (kind) {
            case "pdf" -> "application/pdf";
            case "hwpx" -> "application/hwp+zip";
            default -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
          };
      return new File(
          kind,
          mime,
          bytes,
          pages,
          input.rules().warnings(pages, !kind.equals("pdf"), input.changes()));
    } catch (IOException | NumberFormatException | InterruptedException ex) {
      if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "양식 출력기를 확인해 주세요.");
    } finally {
      if (process != null && process.isAlive()) {
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
      }
      if (dir != null)
        try (var paths = Files.walk(dir)) {
          for (var file : paths.sorted(Comparator.reverseOrder()).toList())
            Files.deleteIfExists(file);
        } catch (IOException ignored) {
          /* The worker's temporary volume also expires. */
        }
    }
  }
}
