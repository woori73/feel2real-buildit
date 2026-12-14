package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.helper;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 공개 내려받기(로그인 없음, SecurityConfig 에서 GET·HEAD 만 연다): 코디가 승인 후 설치·업데이트하는 「코디 도우미」 APK 와 그 판 정보.
 * 파일은 서버 디스크의 확인본을 흘려보낸다(Content-Length·ETag·Range 는 Spring 이 Resource 로 처리, If-None-Match 면 304).
 * 확인본이 아직 없으면 503 + Retry-After(서버가 뒤에서 받는 중).
 */
@RestController
class HelperDownloadController {
  static final String APK_PATH = "/download/codi-helper.apk";
  static final String INFO_PATH = "/download/codi-helper.json";
  static final MediaType APK = MediaType.parseMediaType("application/vnd.android.package-archive");
  static final String RETRY_AFTER_SECONDS = "60";

  private final HelperDownloads downloads;

  HelperDownloadController(HelperDownloads downloads) {
    this.downloads = downloads;
  }

  @GetMapping(APK_PATH)
  ResponseEntity<Resource> apk() {
    return downloads.current()
        .<ResponseEntity<Resource>>map(apk -> ResponseEntity.ok()
            .contentType(APK)
            .eTag(etag(apk))
            .cacheControl(CacheControl.noCache())
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("codi-helper.apk").build().toString())
            .body(new FileSystemResource(apk.file())))
        .orElseGet(HelperDownloadController::notReady);
  }

  /** 코디가 받기 전에 보는 판 정보 {versionCode, versionName, sha256}. */
  @GetMapping(INFO_PATH)
  ResponseEntity<Map<String, Object>> info() {
    return downloads.current()
        .<ResponseEntity<Map<String, Object>>>map(apk -> {
          var body = new LinkedHashMap<String, Object>();
          body.put("versionCode", apk.versionCode());
          body.put("versionName", apk.versionName());
          body.put("sha256", apk.sha256());
          return ResponseEntity.ok().eTag(etag(apk)).cacheControl(CacheControl.noCache()).body(body);
        })
        .orElseGet(HelperDownloadController::notReady);
  }

  static String etag(HelperApk apk) {
    return "\"" + apk.sha256() + "\"";
  }

  private static <T> ResponseEntity<T> notReady() {
    return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
        .header(HttpHeaders.RETRY_AFTER, RETRY_AFTER_SECONDS)
        .cacheControl(CacheControl.noStore())
        .build();
  }
}
