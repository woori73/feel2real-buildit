package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * 원장이 코디 앱 비서방에서 파일(화면 녹화 영상 포함)을 붙여 쓰는 글(원장 결정 2026-12-14), 그리고 코디가 원장 승인 뒤 서버의 파일(대화 사진·나눈
 * 영상)을 붙여 쓰는 글. 파일은 글을 만들기 전에 모두 검사한다(형식·영상 300MB/그 밖 10MB·5개) — 하나라도 어긋나면 글도 만들지 않는다.
 * 보관은 다른 첨부와 같이 30일({@link AssistantRoomAttachments#RETENTION}).
 */
@Service
public class AssistantRoomOwnerFiles {
  /** 파일 이름만 쓴 글 본문의 앞말. */
  static final String FILES_PREFIX = "첨부 파일: ";

  /** 서버가 만든 파일 하나(이름·내용 여는 법). */
  public interface Source {
    String filename();

    InputStream open() throws IOException;
  }

  /** 메모리에 있는 작은 파일(대화 사진 등). */
  public record Bytes(String filename, byte[] bytes) implements Source {
    @Override
    public InputStream open() {
      return new ByteArrayInputStream(bytes);
    }

    @Override
    public String toString() {
      return "Bytes[" + filename + "]";
    }
  }

  private final AssistantRoomService rooms;
  private final AssistantRoomAttachments attachments;

  public AssistantRoomOwnerFiles(AssistantRoomService rooms, AssistantRoomAttachments attachments) {
    this.rooms = rooms;
    this.attachments = attachments;
  }

  /** 원장 글 + 파일. 파일이 없으면 글만 올린다. 본문 없이 파일만 보내면 본문은 「첨부 파일: 이름들」. */
  public AssistantRoomService.PostView post(AuthenticatedPrincipal owner, long roomId, String requestId, String body,
      Long replyTo, List<MultipartFile> files) {
    var chosen = chosen(files);
    if (chosen.isEmpty()) return rooms.postAsOwner(owner, roomId, requestId, body, replyTo);
    var room = rooms.room(owner, roomId);
    var staged = stageAll(chosen);
    try {
      var saved = rooms.postAsOwner(owner, roomId, requestId, bodyOr(body, staged), replyTo);
      return attachOnce(room, saved, staged);
    } finally {
      closeAll(staged);
    }
  }

  /**
   * 원장이 이미 올린 자기 글(OWNER)에 파일을 더 붙인다. 한 요청에 담기 큰 영상 여러 개를 나눠 보낼 때 화면이 쓴다. 글 하나에 모두 5개까지.
   */
  public List<AssistantRoomAttachments.AttachmentView> attach(AuthenticatedPrincipal owner, long roomId, long postId,
      List<MultipartFile> files) {
    var chosen = chosen(files);
    if (chosen.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "붙일 파일을 골라 주세요.");
    var room = rooms.room(owner, roomId);
    if (!room.isOpen()) throw new ResponseStatusException(HttpStatus.CONFLICT, "닫힌 비서방에는 파일을 올릴 수 없습니다.");
    var post = rooms.ownerPost(room, postId);
    var staged = stageAll(chosen);
    try {
      return attachments.attach(room, post.getId(), staged);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    } finally {
      closeAll(staged);
    }
  }

  /**
   * 코디가 원장 승인 뒤 서버의 파일을 붙여 쓰는 글(이름 「코디」). 같은 requestId 재시도는 같은 글이며 이미 붙은 파일을 다시 붙이지 않는다.
   */
  public AssistantRoomService.PostView postAsCodi(AuthenticatedPrincipal owner, long roomId, String requestId, String body,
      List<? extends Source> files) {
    if (files.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "붙일 파일이 없습니다.");
    if (files.size() > AssistantRoomFiles.MAX_PER_POST) throw AssistantRoomFiles.tooMany();
    var room = rooms.room(owner, roomId);
    var staged = new ArrayList<AssistantRoomFiles.Staged>();
    try {
      for (var file : files) {
        try (var in = file.open()) {
          staged.add(AssistantRoomFiles.stage(file.filename(), in));
        }
      }
      var saved = rooms.postAsCodi(owner, roomId, requestId, bodyOr(body, staged), null);
      return attachOnce(room, saved, staged);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    } finally {
      closeAll(staged);
    }
  }

  /**
   * 새 글이면 파일을 붙이고, 이미 파일이 붙은 같은 글(재시도·24시간 안 같은 본문)이면 같은 파일일 때만 그 글을 돌려준다. 다른 파일이면 409 —
   * 새 파일이 조용히 빠지지 않게 한다.
   */
  private AssistantRoomService.PostView attachOnce(AssistantRoom room, AssistantRoomService.PostView saved,
      List<AssistantRoomFiles.Staged> staged) {
    var existing = attachments.views(List.of(saved.postId())).getOrDefault(saved.postId(), List.of());
    if (existing.isEmpty()) {
      try {
        return saved.withAttachments(attachments.attach(room, saved.postId(), staged));
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }
    var had = new HashSet<String>();
    existing.forEach(a -> had.add(a.filename() + ":" + a.byteSize()));
    if (staged.stream().allMatch(s -> had.contains(s.filename() + ":" + s.size()))) return saved.withAttachments(existing);
    throw new ResponseStatusException(HttpStatus.CONFLICT, "같은 글이 이미 있습니다. 글 내용을 조금 바꿔 다시 보내 주세요.");
  }

  /** 본문이 비었으면 파일 이름으로 채운다(글 상한 안). */
  static String bodyOr(String body, List<AssistantRoomFiles.Staged> staged) {
    if (body != null && !body.isBlank()) return body;
    String names = FILES_PREFIX + String.join(", ", staged.stream().map(AssistantRoomFiles.Staged::filename).toList());
    return names.length() <= AssistantRoomService.BODY_LIMIT ? names : names.substring(0, AssistantRoomService.BODY_LIMIT - 1) + "…";
  }

  /** 빈 칸(파일을 고르지 않은 입력)은 뺀다. */
  static List<MultipartFile> chosen(List<MultipartFile> files) {
    return files == null ? List.of()
        : files.stream().filter(f -> f != null && !(f.isEmpty() && (f.getOriginalFilename() == null
            || f.getOriginalFilename().isBlank()))).toList();
  }

  /** 모두 검사해 임시 파일로 둔다(개수 5·형식·크기). 하나라도 어긋나면 이미 받은 임시 파일도 지운다. */
  static List<AssistantRoomFiles.Staged> stageAll(List<MultipartFile> files) {
    if (files.size() > AssistantRoomFiles.MAX_PER_POST) throw AssistantRoomFiles.tooMany();
    var staged = new ArrayList<AssistantRoomFiles.Staged>();
    try {
      for (var file : files) {
        String name = AssistantRoomFiles.filename(file.getOriginalFilename());
        if (file.getSize() > AssistantRoomFiles.maxBytes(name)) throw AssistantRoomFiles.tooLarge();
        try (var in = file.getInputStream()) {
          staged.add(AssistantRoomFiles.stage(file.getOriginalFilename(), in));
        }
      }
      return staged;
    } catch (IOException e) {
      closeAll(staged);
      throw new UncheckedIOException(e);
    } catch (RuntimeException e) {
      closeAll(staged);
      throw e;
    }
  }

  static void closeAll(List<AssistantRoomFiles.Staged> staged) {
    for (var file : staged) {
      try {
        file.close();
      } catch (IOException ignored) {
        // 임시 파일은 OS가 정리한다.
      }
    }
  }
}
