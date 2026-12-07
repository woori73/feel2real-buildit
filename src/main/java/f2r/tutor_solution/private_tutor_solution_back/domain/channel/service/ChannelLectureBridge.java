package f2r.tutor_solution.private_tutor_solution_back.domain.channel.service;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordJob;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordLectureService;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.FactoryFiles;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 채널 관리 ↔ 기존 코디 인강 작업(coord_jobs LECTURE). 새 인강 공정을 만들지 않고 f2r_lecture_* 와 같은 서비스를 그대로 쓴다:
 * 요청 → 콘티 저장 → 승인(예약을 만들 때 원장이 회차당 인강 분량에 동의) → 렌더 작업자(LECTURE_RENDER_WORKER) → 완성 mp4.
 */
@Component
public class ChannelLectureBridge {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  public record LectureState(String status, String fileId, String error) {
    public boolean completed() {
      return CoordJob.COMPLETED.equals(status);
    }

    public boolean dead() {
      return CoordJob.FAILED.equals(status) || CoordJob.CANCELLED.equals(status) || CoordJob.EXPIRED.equals(status);
    }
  }

  public record Video(String filename, long size, InputStream stream) implements AutoCloseable {
    @Override
    public void close() throws IOException {
      stream.close();
    }
  }

  private final CoordLectureService lectures;
  private final FactoryFiles files;
  private final UserRepository users;

  public ChannelLectureBridge(CoordLectureService lectures, FactoryFiles files, UserRepository users) {
    this.lectures = lectures;
    this.files = files;
    this.users = users;
  }

  /** 예약 실행은 로그인 요청이 아니므로 예약 주인의 권한으로 인강 서비스를 부른다(주인 학원 범위 그대로). */
  public AuthenticatedPrincipal owner(Long userId) {
    var u = users.findById(userId).orElseThrow(() -> new IllegalStateException("예약 주인 계정을 찾을 수 없습니다."));
    return new AuthenticatedPrincipal(u.getUserId(), u.getLoginId(), u.getRole().name(), null);
  }

  /**
   * 인강 작업을 만들고(같은 requestId면 같은 작업), 콘티가 있으면 저장·승인까지 한다. 콘티가 없으면 콘티 상태로 남긴다.
   * 반환: jobId와 승인 여부.
   */
  public Map<String, Object> start(Long ownerId, String requestId, String concept, int lengthSec, String style,
      List<ChannelCopyWriter.Scene> scenes) {
    AuthenticatedPrincipal p = owner(ownerId);
    Map<String, Object> req = new LinkedHashMap<>();
    req.put("requestId", requestId);
    req.put("concept", concept);
    req.put("lengthSec", lengthSec);
    req.put("style", style);
    Map<String, Object> job = lectures.request(p, "codi-channel", JSON.valueToTree(req));
    String jobId = String.valueOf(job.get("jobId"));
    boolean approved = !CoordLectureService.CONTI.equals(job.get("status"));
    if (!approved && !scenes.isEmpty()) {
      List<Map<String, Object>> sceneRows = new ArrayList<>();
      int no = 1;
      for (var s : scenes) {
        sceneRows.add(Map.of("no", no++, "sec", s.sec(), "screen", s.screen(), "narration", s.narration()));
      }
      lectures.contiSave(p, jobId, JSON.valueToTree(Map.of("scenes", sceneRows)));
      Map<String, Object> ask = lectures.approve(p, jobId, null);
      lectures.approve(p, jobId, String.valueOf(ask.get("confirm_token")));
      approved = true;
    }
    return Map.of("jobId", jobId, "approved", approved);
  }

  public LectureState state(Long ownerId, String jobId) {
    Map<String, Object> view = lectures.status(owner(ownerId), jobId);
    String status = String.valueOf(view.get("status"));
    String fileId = null;
    Object result = view.get("result");
    if (result != null) {
      JsonNode downloads = JSON.valueToTree(result).path("downloads");
      for (JsonNode d : downloads) {
        String url = d.path("url").asText("");
        int at = url.indexOf(FactoryFiles.DOWNLOAD_PATH);
        if (at >= 0 && fileId == null) {
          String id = url.substring(at + FactoryFiles.DOWNLOAD_PATH.length()).replaceAll("[?#].*$", "");
          if (!id.isBlank()) fileId = id;
        }
      }
    }
    return new LectureState(status, fileId, view.get("error") == null ? null : String.valueOf(view.get("error")));
  }

  /** 완성 mp4를 연다(주인 권한 검사 그대로). 호출한 쪽이 stream을 닫는다. */
  public Video open(Long ownerId, String fileId) throws IOException {
    var d = files.download(owner(ownerId), fileId);
    return new Video(d.filename(), d.size(), d.stream());
  }
}
