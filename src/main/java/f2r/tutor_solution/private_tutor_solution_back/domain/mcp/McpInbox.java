package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.inbox.InboxService;
import java.io.*;
import java.time.Clock;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
class McpInbox {
  record Pending(
      String grant,
      InboxService.Owner owner,
      String kind,
      String title,
      String note,
      String filename) {}

  private final InboxService inbox;
  private final McpOAuth oauth;
  private final McpFileFetcher files;
  private final McpRateLimit rate;
  private final UploadTicketPool<Pending> tickets = new UploadTicketPool<>(Clock.systemUTC());
  static final String BEGIN = "f2r_inbox_upload_begin", LIST = "f2r_inbox_list";

  static boolean tool(Object name) {
    return BEGIN.equals(name) || LIST.equals(name);
  }

  static void consent(McpOAuth.Identity who) {
    if (!who.scopes().contains(McpOAuth.INBOX_WRITE))
      throw McpOAuth.error(403, "inbox_scope_required");
  }

  @Transactional(rollbackFor = Exception.class)
  public Object call(String name, McpOAuth.Identity who, JsonNode a) throws Exception {
    consent(who);
    var owner = inbox.owner(who.principal());
    if (LIST.equals(name)) return Map.of("items", inbox.statuses(owner, a.path("page").asInt(0)));
    rate.check("inbox:" + who.grantId(), McpRateLimit.PER_GRANT);
    var pending = new ArrayList<Pending>();
    var saved = new ArrayList<InboxService.Status>();
    var inputs = new ArrayList<JsonNode>();
    if (a.has("files")) a.get("files").forEach(inputs::add);
    if (a.has("file")) inputs.add(a.get("file"));
    if (inputs.isEmpty() || inputs.size() > FactoryUploadTickets.MAX_PENDING_PER_JOB)
      throw McpOAuth.error(400, "files_1_to_8");
    for (var f : inputs) {
      String filename = f.path("filename").asText(f.path("name").asText(""));
      if (filename.isBlank() && f.hasNonNull("download_url")) {
        String suffix =
            switch (f.path("mime_type").asText("")) {
              case "image/jpeg" -> "jpg";
              case "image/png" -> "png";
              case "image/webp" -> "webp";
              case "application/pdf" -> "pdf";
              case "application/hwp+zip", "application/vnd.hancom.hwpx" -> "hwpx";
              case "application/vnd.openxmlformats-officedocument.wordprocessingml.document" ->
                  "docx";
              case "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> "xlsx";
              default -> throw McpOAuth.error(400, "filename_required");
            };
        filename = "첨부." + suffix;
      }
      var p =
          new Pending(
              who.grantId(),
              owner,
              a.path("kind").asText(),
              a.path("title").asText(),
              a.path("note").asText(""),
              filename);
      InboxService.validate(owner, p.kind, p.title, p.note, filename);
      if (f.hasNonNull("download_url")) {
        try (var in = files.fetch(f.get("download_url").asText()).body()) {
          saved.add(save(p, in));
        }
      } else pending.add(p);
    }
    var issued = tickets.issue(who.grantId(), pending);
    var sessions = new ArrayList<Map<String, String>>();
    for (int i = 0; i < issued.size(); i++)
      sessions.add(
          Map.of(
              "filename",
              pending.get(i).filename,
              "ticket",
              issued.get(i),
              "ticket_header",
              "X-Inbox-Ticket",
              "upload_url",
              oauth.base() + "/mcp/inbox/uploads"));
    return Map.of("uploads", sessions, "received", saved);
  }

  InboxService.Status redeem(String token, InputStream body) throws IOException {
    var p = tickets.redeem(token);
    if (p == null) throw McpOAuth.error(401, "invalid_or_expired_upload_ticket");
    var who = oauth.refreshTicketIdentity(p.grant);
    consent(who);
    if (!inbox.owner(who.principal()).equals(p.owner)) throw McpOAuth.error(403, "owner_changed");
    return save(p, body);
  }

  private InboxService.Status save(Pending p, InputStream in) throws IOException {
    return inbox.receive(
        p.owner, p.kind, p.title, p.note, oauth.clientName(p.grant), p.filename, in);
  }
}
