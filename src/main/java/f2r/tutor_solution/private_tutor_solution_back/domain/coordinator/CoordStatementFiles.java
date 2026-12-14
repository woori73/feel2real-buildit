package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 코디 대화에 첨부한 거래내역 파일(엑셀·CSV)을 잠깐 맡아 둔다. 파일은 서버 메모리에만 있고 {@value #TTL_MINUTES}분 뒤 사라진다.
 * 올린 사람(owner)만 꺼낼 수 있다. 장부에 들어가는 것은 원장이 확인한 뒤 행 단위 원본으로 보존된다(파일 자체는 남기지 않는다).
 */
@Component
public class CoordStatementFiles {

  static final int TTL_MINUTES = 30;
  /** 한 사람이 동시에 맡겨 둘 수 있는 파일 수. 넘치면 가장 오래된 것부터 버린다. */
  static final int MAX_PER_OWNER = 5;
  public static final int MAX_BYTES = 10 * 1024 * 1024;

  /** 원장이 코디 화면에서 직접 첨부한 파일의 출처 표시. */
  public static final String OWNER_ATTACHMENT = "원장 첨부";

  /**
   * fileId는 모델에 보여 주는 짧은 이름이다. extension은 xlsx·xls·csv. origin은 파일이 어디서 왔는지 사람이 읽는 표시
   * (「원장 첨부」, 「비서방 #12 · 피클」 등)로, 확인 카드에 그대로 보인다.
   */
  public record Staged(String fileId, long owner, String requestId, String extension, byte[] bytes, Instant expiresAt,
      String origin) {
    @Override
    public String toString() {
      return "Staged[" + fileId + "]";
    }
  }

  private final Map<Long, Deque<Staged>> byOwner = new ConcurrentHashMap<>();
  private final Clock clock;

  @Autowired
  public CoordStatementFiles() {
    this(Clock.systemUTC());
  }

  CoordStatementFiles(Clock clock) {
    this.clock = clock;
  }

  /** 파일 이름 끝이 .xlsx·.xls·.csv면 그 확장자, 아니면 null(사진·PDF 등은 다른 길로 간다). */
  public static String extension(String filename) {
    if (filename == null) {
      return null;
    }
    String name = filename.toLowerCase(Locale.ROOT).strip();
    for (String ext : List.of("xlsx", "xls", "csv")) {
      if (name.endsWith("." + ext)) {
        return ext;
      }
    }
    return null;
  }

  /** 원장이 직접 첨부한 파일을 맡긴다. */
  public Staged stage(long owner, String requestId, String extension, byte[] bytes) {
    return stage(owner, requestId, extension, bytes, OWNER_ATTACHMENT);
  }

  /**
   * 이번 턴(requestId)에 붙은 파일을 맡기고 fileId를 돌려준다. 파일이 어디서 왔든(코디 첨부·비서방 첨부 넘기기 등) 같은 길이다.
   * 같은 턴을 다시 보내면(재시도) 같은 파일을 두 번 맡기지 않는다.
   */
  public synchronized Staged stage(long owner, String requestId, String extension, byte[] bytes, String origin) {
    if (extension == null || bytes == null || bytes.length == 0) {
      throw new IllegalArgumentException("거래내역 파일(.xlsx·.xls·.csv)을 확인해 주세요.");
    }
    if (bytes.length > MAX_BYTES) {
      throw new IllegalArgumentException("거래내역 파일은 10MB까지 읽습니다. 기간을 나눠 내려받아 주세요.");
    }
    Deque<Staged> list = byOwner.computeIfAbsent(owner, k -> new ArrayDeque<>());
    purge(list);
    for (Staged s : list) {
      if (s.requestId() != null && s.requestId().equals(requestId) && java.util.Arrays.equals(s.bytes(), bytes)) {
        return s;
      }
    }
    while (list.size() >= MAX_PER_OWNER) {
      list.removeFirst();
    }
    String id = "sf-" + UUID.randomUUID().toString().substring(0, 8);
    String label = origin == null || origin.isBlank() ? OWNER_ATTACHMENT : origin.strip().replaceAll("\\s+", " ");
    Staged staged = new Staged(id, owner, requestId, extension, bytes.clone(),
        clock.instant().plus(Duration.ofMinutes(TTL_MINUTES)), label.length() > 60 ? label.substring(0, 60) : label);
    list.addLast(staged);
    return staged;
  }

  /** 이번 턴에 맡긴 파일들(대화 맥락 안내용). */
  public synchronized List<Staged> forTurn(long owner, String requestId) {
    Deque<Staged> list = byOwner.get(owner);
    if (list == null || requestId == null) {
      return List.of();
    }
    purge(list);
    return list.stream().filter(s -> requestId.equals(s.requestId())).toList();
  }

  /** 맡긴 사람만 꺼낸다. fileId가 없으면 가장 최근 파일. 없거나 시간이 지났으면 다시 올려 달라고 한다. */
  public synchronized Staged find(long owner, String fileId) {
    Deque<Staged> list = byOwner.get(owner);
    if (list != null) {
      purge(list);
      if (fileId == null || fileId.isBlank()) {
        if (!list.isEmpty()) {
          return list.getLast();
        }
      } else {
        for (Staged s : list) {
          if (s.fileId().equals(fileId.strip())) {
            return s;
          }
        }
      }
    }
    throw new IllegalArgumentException("맡겨 둔 거래내역 파일이 없거나 " + TTL_MINUTES + "분이 지났습니다. 파일을 다시 첨부해 주세요.");
  }

  /** 모델에게 이번 턴 첨부를 알리는 한 줄(이번 턴 맥락). 파일 내용·원래 이름은 넣지 않는다. */
  public static String note(List<Staged> files) {
    if (files.isEmpty()) {
      return "";
    }
    List<String> parts = new ArrayList<>();
    for (Staged s : files) {
      parts.add(s.fileId() + "(" + s.extension() + ", " + Math.max(1, s.bytes().length / 1024) + "KB, " + s.origin() + ")");
    }
    return "\n[이번 턴 첨부 거래내역 파일] " + String.join(", ", parts)
        + " — 은행·카드매출 거래내역이면 f2r_ledger_file_prepare(fileId)로 읽어 기관·기간·건수·입금합계·출금합계를 보여 주세요."
        + " 은행 파일은 어느 은행인지(siteCode) 대화에서 알 수 있으면 함께 넣습니다.\n";
  }

  private void purge(Deque<Staged> list) {
    Instant now = clock.instant();
    list.removeIf(s -> !s.expiresAt().isAfter(now));
  }
}
