package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.entity.WemadeRecentNote;
import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.repository.WemadeRecentNoteRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** 위메이드방 「최근 소식」. 비서의 글은 초안이고, 관리자가 화면에서 눌러야 회원에게 보인다. */
@Service
@RequiredArgsConstructor
public class WemadeRecentNoteService {
  static final int AUTHOR_MAX = 40;
  static final int TITLE_MAX = 120;
  static final int BODY_MAX = 3000;
  static final int URL_MAX = 500;

  private final WemadeRecentNoteRepository notes;

  /** 초안 저장. 같은 제목·내용을 다시 보내면 새로 만들지 않고 전에 만든 글을 준다. */
  @Transactional
  public WemadeRecentNote draft(long userId, String author, String title, String body, String sourceUrl) {
    String by = required(author, AUTHOR_MAX, "invalid_author_label");
    String head = required(title, TITLE_MAX, "invalid_title");
    String text = required(body, BODY_MAX, "invalid_body");
    String url = sourceUrl == null || sourceUrl.isBlank() ? null : sourceUrl.strip();
    if (url != null && (url.length() > URL_MAX || !url.matches("(?i)https?://\\S+"))) throw bad("invalid_source_url");
    String hash = hash(head + "\n" + text);
    return notes.findByContentHash(hash).orElseGet(() -> notes.save(WemadeRecentNote.builder()
        .authorLabel(by).title(head).body(text).sourceUrl(url).status(WemadeRecentNote.DRAFT)
        .contentHash(hash).createdByUserId(userId).build()));
  }

  /** 올라간 글은 회원 모두, 초안은 관리자에게만. */
  @Transactional(readOnly = true)
  public Map<String, Object> view(boolean admin) {
    var out = new LinkedHashMap<String, Object>();
    out.put("admin", admin);
    out.put("items", notes.findTop20ByStatusOrderByPublishedAtDesc(WemadeRecentNote.PUBLISHED).stream().map(this::row).toList());
    out.put("drafts", admin
        ? notes.findTop20ByStatusOrderByIdDesc(WemadeRecentNote.DRAFT).stream().map(this::row).toList() : List.of());
    return out;
  }

  @Transactional
  public void publish(long id) {
    var note = find(id);
    if (WemadeRecentNote.PUBLISHED.equals(note.getStatus())) return;
    note.setStatus(WemadeRecentNote.PUBLISHED);
    note.setPublishedAt(LocalDateTime.now(KstTime.ZONE));
  }

  @Transactional
  public void delete(long id) {
    notes.delete(find(id));
  }

  private WemadeRecentNote find(long id) {
    return notes.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "note_not_found"));
  }

  private Map<String, Object> row(WemadeRecentNote n) {
    var row = new LinkedHashMap<String, Object>();
    row.put("id", n.getId());
    row.put("author", n.getAuthorLabel());
    row.put("title", n.getTitle());
    row.put("body", n.getBody());
    row.put("sourceUrl", n.getSourceUrl());
    row.put("date", n.getPublishedAt() == null ? null : n.getPublishedAt().toLocalDate().toString());
    return row;
  }

  private static String required(String value, int max, String error) {
    String v = value == null ? "" : value.strip();
    if (v.isEmpty() || v.length() > max) throw bad(error);
    return v;
  }

  private static ResponseStatusException bad(String error) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, error);
  }

  private static String hash(String value) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (java.security.NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
