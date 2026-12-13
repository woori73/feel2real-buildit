package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** assistant_room_attach_begin이 준 일회용 열쇠로 비서방 글에 파일 바이트를 올린다(로그인 쿠키 없음, 열쇠가 곧 권한). */
@RestController
@RequiredArgsConstructor
class McpAssistantRoomUploadHttp {
  private final McpAssistantRoomTools rooms;

  @PostMapping(value = McpAssistantRoomTools.UPLOAD_PATH, consumes = "application/octet-stream")
  ResponseEntity<?> upload(@RequestHeader(McpAssistantRoomTools.TICKET_HEADER) String ticket, HttpServletRequest req)
      throws IOException {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(rooms.redeem(ticket, req.getInputStream()));
  }
}
