package f2r.tutor_solution.private_tutor_solution_back.domain.study;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * 공개 저장소에 넣지 않고 서버 폴더에 두는 영상·PDF. 지문 전체가 나오는 회원 자료와 학교별 자료가 여기에 있다.
 * 같은 이름으로 다시 넣으면 새 파일로 바뀐다.
 */
@Component
public class StudyClips {
  private static final Pattern NAME = Pattern.compile("[a-z0-9][a-z0-9-]{0,59}\\.(mp4|pdf)");
  private final Path directory;

  public StudyClips(@Value("${app.study-clips.dir:${user.home}/study-clips}") String directory) {
    this.directory = Path.of(directory);
  }

  public void save(String name, byte[] bytes) throws IOException {
    if (!NAME.matcher(name).matches() || !matches(name, bytes)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "mp4_or_pdf_only");
    }
    Files.createDirectories(directory);
    Path temporary = Files.createTempFile(directory, "clip", ".tmp");
    try {
      Files.write(temporary, bytes);
      Files.move(temporary, directory.resolve(name), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(temporary);
    }
  }

  public Resource get(String name) {
    if (!has(name)) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "자료를 찾을 수 없습니다.");
    }
    return new FileSystemResource(directory.resolve(name));
  }

  /** 서버에 올라와 있는가. */
  public boolean has(String name) {
    return NAME.matcher(name).matches() && Files.isRegularFile(directory.resolve(name));
  }

  private static boolean matches(String name, byte[] bytes) {
    return name.endsWith(".pdf") ? startsWith(bytes, 0, "%PDF-") : startsWith(bytes, 4, "ftyp");
  }

  private static boolean startsWith(byte[] bytes, int at, String mark) {
    return bytes.length >= at + mark.length()
        && new String(bytes, at, mark.length(), StandardCharsets.ISO_8859_1).equals(mark);
  }
}
