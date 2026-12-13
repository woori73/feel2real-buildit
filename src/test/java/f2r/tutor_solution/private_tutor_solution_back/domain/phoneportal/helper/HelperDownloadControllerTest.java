package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.helper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.InstantSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class HelperDownloadControllerTest {
  @TempDir Path dir;

  /** 확인본 하나를 들고 있는 HelperDownloads(받기 없음). */
  static final class Fixed extends HelperDownloads {
    private final HelperApk apk;

    Fixed(HelperApk apk) {
      super(false, (t, m) -> {}, Path.of("."), "", 0, Duration.ofHours(6), Duration.ofMinutes(10), 1, InstantSource.system());
      this.apk = apk;
    }

    @Override
    public java.util.Optional<HelperApk> current() {
      return java.util.Optional.ofNullable(apk);
    }
  }

  MockMvc mvc(HelperApk apk) {
    return MockMvcBuilders.standaloneSetup(new HelperDownloadController(new Fixed(apk))).build();
  }

  HelperApk served() throws Exception {
    Path file = dir.resolve("codi-helper-114-abc.apk");
    Files.write(file, new byte[1234]);
    return new HelperApk(file, 1234, HelperApk.fileSha256(file), 114, "0.8.12");
  }

  @Test
  void givenVerifiedApk_whenDownloading_thenApkTypeLengthEtagAndAttachment() throws Exception {
    // given
    HelperApk apk = served();

    // when / then
    var result = mvc(apk).perform(get("/download/codi-helper.apk"))
        .andExpect(status().isOk())
        .andExpect(header().string("Content-Type", "application/vnd.android.package-archive"))
        .andExpect(header().longValue("Content-Length", 1234))
        .andExpect(header().string("ETag", "\"" + apk.sha256() + "\""))
        .andExpect(header().string("Cache-Control", "no-cache"))
        .andExpect(header().string("Content-Disposition", "attachment; filename=\"codi-helper.apk\""))
        .andReturn();
    assertThat(result.getResponse().getContentAsByteArray()).hasSize(1234);
  }

  @Test
  void givenSameEtag_whenDownloadingAgain_thenNotModified() throws Exception {
    // given
    HelperApk apk = served();

    // when / then
    mvc(apk).perform(get("/download/codi-helper.apk").header("If-None-Match", "\"" + apk.sha256() + "\""))
        .andExpect(status().isNotModified());
  }

  @Test
  void givenHeadRequest_whenAsking_thenHeadersWithLength() throws Exception {
    // given
    HelperApk apk = served();

    // when / then
    mvc(apk).perform(head("/download/codi-helper.apk"))
        .andExpect(status().isOk())
        .andExpect(header().longValue("Content-Length", 1234))
        .andExpect(header().string("ETag", "\"" + apk.sha256() + "\""));
  }

  @Test
  void givenRangeRequest_whenDownloading_thenPartialContent() throws Exception {
    // given
    HelperApk apk = served();

    // when / then
    mvc(apk).perform(get("/download/codi-helper.apk").header("Range", "bytes=0-99"))
        .andExpect(status().isPartialContent())
        .andExpect(header().longValue("Content-Length", 100));
  }

  @Test
  void givenVerifiedApk_whenReadingInfo_thenVersionAndSha256() throws Exception {
    // given
    HelperApk apk = served();

    // when / then
    mvc(apk).perform(get("/download/codi-helper.json"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.versionCode").value(114))
        .andExpect(jsonPath("$.versionName").value("0.8.12"))
        .andExpect(jsonPath("$.sha256").value(apk.sha256()));
  }

  @Test
  void givenNothingVerifiedYet_whenDownloading_thenServiceUnavailableWithRetryAfter() throws Exception {
    // given / when / then
    mvc(null).perform(get("/download/codi-helper.apk"))
        .andExpect(status().isServiceUnavailable())
        .andExpect(header().string("Retry-After", "60"))
        .andExpect(header().string("Cache-Control", "no-store"));
    mvc(null).perform(get("/download/codi-helper.json")).andExpect(status().isServiceUnavailable());
  }
}
