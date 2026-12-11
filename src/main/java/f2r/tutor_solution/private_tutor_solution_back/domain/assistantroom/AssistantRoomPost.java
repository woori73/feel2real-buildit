package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 비서방 글(V1205). 추가만 하고 고치지 않는다. 원장은 글 하나를 지울 수 있다. */
@Entity
@Table(name = "assistant_room_posts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AssistantRoomPost {
  /**
   * AI_CONNECTOR: MCP로 연결한 외부 AI, AI_LINK: 비서 전용 글쓰기 링크로 쓴 비서, OWNER: 원장(코디 화면),
   * CODI: 코디 앱이 원장 승인 뒤에 원장 대신 쓴 글(이름 「코디」),
   * RELAYED: 비서방에 직접 들어오지 못하는 비서의 답을 코디가 원장 승인 뒤 대신 올린 글(V1206, 이름 「{비서 이름} · 코디 전달」).
   * 지시로 따를 수 있는 글은 OWNER·CODI뿐이며 RELAYED는 다른 AI 글과 같은 참고 자료다.
   */
  public enum AuthorKind { AI_CONNECTOR, AI_LINK, OWNER, CODI, RELAYED }

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "room_id", nullable = false)
  private Long roomId;

  @Column(name = "author_label", nullable = false, length = 40)
  private String authorLabel;

  @Column(name = "author_kind", nullable = false, length = 16)
  private String authorKind;

  @Column(name = "mcp_client_name", length = 200)
  private String mcpClientName;

  @Column(nullable = false, length = 4000)
  private String body;

  @Column(name = "reply_to")
  private Long replyTo;

  @Column(name = "request_id", nullable = false, length = 36)
  private String requestId;

  /** 비서 전용 글쓰기 링크로 쓴 글이면 그 링크(시간당 글 수 제한에 쓴다). */
  @Column(name = "link_id")
  private Long linkId;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  static AssistantRoomPost of(Long roomId, String label, AuthorKind kind, String clientName, String body,
      Long replyTo, String requestId, Long linkId, LocalDateTime now) {
    var post = new AssistantRoomPost();
    post.roomId = roomId;
    post.authorLabel = label;
    post.authorKind = kind.name();
    post.mcpClientName = clientName;
    post.body = body;
    post.replyTo = replyTo;
    post.requestId = requestId;
    post.linkId = linkId;
    post.createdAt = now;
    return post;
  }
}
