package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.server.ResponseStatusException;

/** Shared by the HTTP limits filter and JSON-RPC endpoint. Carries no bearer value. */
record McpRequestIdentity(McpOAuth.Identity identity, CodiAgentMcp.Turn turn) {
  private static final Logger LOG = LoggerFactory.getLogger(McpRequestIdentity.class);

  static McpRequestIdentity resolve(McpOAuth oauth, CodiAgentMcp codi, String header, String layer) {
    boolean turnCredential = header != null && header.startsWith("Bearer " + CodiAgentMcp.PREFIX);
    String code = header == null ? "missing_bearer" : "access_or_grant_invalid";
    try {
      if (turnCredential) {
        code = "unknown_or_expired_turn";
        var turn = codi == null ? null : codi.lookup(header);
        if (turn == null) throw McpOAuth.error(401, "invalid_token");
        code = "turn_grant_invalid";
        return new McpRequestIdentity(codi.identity(turn), turn);
      }
      if (McpWorkerCredentials.looksLikeWorker(header)) {
        code = "worker_credential_invalid";
        return new McpRequestIdentity(oauth.authenticateWorker(header), null);
      }
      return new McpRequestIdentity(oauth.authenticate(header), null);
    } catch (ResponseStatusException e) {
      if (e.getStatusCode().value() == 401)
        LOG.warn("MCP_AUTH denied layer={} credential={} code={}", layer,
            header == null ? "missing" : turnCredential ? "turn" : McpWorkerCredentials.looksLikeWorker(header) ? "worker" : "access", code);
      throw e;
    }
  }
}
