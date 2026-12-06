package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordFactoryService;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordPcTaskService;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.FactoryFiles;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AccountMailService;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
    "app.jwt.secret=12345678901234567890123456789012",
    "app.jwt.expiration-seconds=86400",
    "app.jwt.cookie-name=ACCESS_TOKEN",
    "app.jwt.secure-cookie=false",
    "app.mcp.enabled=true",
    "app.mcp.allowed-scopes=coord:draft"
})
class FactoryUploadMySqlTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final byte[] PDF = "%PDF-1.7\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);
  @TempDir static Path uploads;

  @DynamicPropertySource
  static void localStorage(DynamicPropertyRegistry props) {
    props.add("app.file.storage-type", () -> "local");
    props.add("app.file.upload-dir", () -> uploads.toString());
  }

  @Autowired MockMvc mvc;
  @Autowired McpOAuth oauth;
  @Autowired McpGateway gateway;
  @Autowired CoordPcTaskService tasks;
  @Autowired CoordFactoryService factory;
  @Autowired UserRepository users;
  @Autowired AcademyRepository academies;
  @Autowired JwtTokenProvider jwt;
  @Autowired JdbcTemplate jdbc;
  @Autowired EntityManager em;
  @MockitoBean AccountMailService mail;

  private AuthenticatedPrincipal worker;
  private McpOAuth.Identity connection;
  private String workerBearer;

  @BeforeEach
  void workerAndGrant() {
    worker = account(Role.ADMIN);
    workerBearer = issueBearer(worker);
    connection = oauth.authenticate(workerBearer);
  }

  @Test
  void givenClaimedJob_whenPdfIsUploadedAndFinished_thenItAppearsOnTheBoardAndInTheCompletionMail() throws Exception {
    // given
    String job = request(worker);
    JsonNode claim = claim(job);
    var args = JSON.createObjectNode().put("summary", "제작을 완료했습니다.");

    // when
    JsonNode file = upload(begin(job, claim.path("upload_session").asText(), "문제지.pdf"), PDF, 200);
    String url = file.path("url").asText();
    String path = FactoryFiles.DOWNLOAD_PATH + file.path("fileId").asText();
    args.putArray("downloads").addObject().put("url", url).put("label", "문제지");
    String other = request(worker);
    claim(other);
    assertThatThrownBy(() -> tasks.finish(worker, other, args)).isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("이 작업에 올린 결과 파일");
    var completed = JSON.valueToTree(tasks.finish(worker, job, args));

    // then
    assertThat(url).isEqualTo("https://feel2real.co.kr" + path);
    assertThat(completed.path("result").path("downloads").path(0).path("url").asText()).isEqualTo(url);
    verify(mail).sendNotice(eq("test@example.com"), contains("문제제작 완료"), contains(url));
    var row = JSON.valueToTree(factory.board(worker)).path("jobs").valueStream()
        .filter(j -> job.equals(j.path("jobId").asText())).findFirst().orElseThrow();
    assertThat(row.path("files").path(0).path("path").asText()).isEqualTo(path);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mcp_audit WHERE tool='factory_ticket_upload' AND endpoint_id=? AND outcome='ALLOW'",
        Integer.class, job)).isEqualTo(1);
    mvc.perform(get(path).cookie(cookie(account(Role.STUDENT)))).andExpect(status().isNotFound());
    mvc.perform(get(path).cookie(cookie(account(Role.TUTOR)))).andExpect(status().isNotFound());
    mvc.perform(get(path).cookie(cookie(worker))).andExpect(status().isOk()).andExpect(content().bytes(PDF))
        .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, org.hamcrest.Matchers.containsString("filename*=UTF-8''")))
        .andExpect(header().string("X-Content-Type-Options", "nosniff"))
        .andExpect(header().string(HttpHeaders.CACHE_CONTROL, org.hamcrest.Matchers.containsString("private")))
        .andExpect(header().string(HttpHeaders.CACHE_CONTROL, org.hamcrest.Matchers.containsString("no-store")));
  }

  @Test
  void givenTenantFile_whenRequestedByDifferentPrincipals_thenOnlyRequesterAcademyOwnerAndAdminCanDownload() throws Exception {
    // given: a historical job whose requester and current academy owner are different accounts.
    String job = request(worker);
    var requester = account(Role.TUTOR);
    var academyOwner = account(Role.TUTOR);
    var stranger = account(Role.TUTOR);
    long academyId = academy(academyOwner);
    academy(stranger);
    em.flush();
    jdbc.update("UPDATE coord_jobs SET user_id=?, plan_json=JSON_SET(plan_json, '$.academyId', ?) WHERE job_id=?",
        requester.userId(), academyId, job);
    em.clear();
    var claim = claim(job);
    var file = upload(begin(job, claim.path("upload_session").asText(), "문제지.html"),
        "<!doctype html><html><body>문제지</body></html>".getBytes(StandardCharsets.UTF_8), 200);
    String path = FactoryFiles.DOWNLOAD_PATH + file.path("fileId").asText();

    // when and then
    mvc.perform(get(path)).andExpect(status().is3xxRedirection())
        .andExpect(header().string("Location", "/?login=required&returnUrl=" + java.net.URLEncoder.encode(path, StandardCharsets.UTF_8)));
    mvc.perform(get(path).cookie(cookie(requester))).andExpect(status().isOk());
    mvc.perform(get(path).cookie(cookie(academyOwner))).andExpect(status().isOk());
    mvc.perform(get(path).cookie(cookie(worker))).andExpect(status().isOk())
        .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, org.hamcrest.Matchers.startsWith("attachment")));
    mvc.perform(get(path).cookie(cookie(stranger))).andExpect(status().isNotFound());
    mvc.perform(get(FactoryFiles.DOWNLOAD_PATH + UUID.randomUUID()).cookie(cookie(stranger))).andExpect(status().isNotFound());
  }

  @Test
  void givenJobAndClaim_whenWrongWorkerOrWrongSessionUsesIt_thenOnlyTheClaimantCanUploadOnce() throws Exception {
    // given
    String job = request(worker);
    assertThatThrownBy(() -> begin(job, UUID.randomUUID().toString(), "문제지.pdf"))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(409));
    var claim = claim(job);
    String token = claim.path("upload_session").asText();

    // when and then
    assertThatThrownBy(() -> begin(job, UUID.randomUUID().toString(), "문제지.pdf")).isInstanceOf(AccessDeniedException.class);
    var sameUserDifferentGrant = connect(worker);
    assertThatThrownBy(() -> gateway.execute(sameUserDifferentGrant, "f2r_pc_task_upload_begin", uploadArgs(job, token, "문제지.pdf")))
        .isInstanceOf(AccessDeniedException.class);
    var otherWorker = connect(account(Role.ADMIN));
    assertThatThrownBy(() -> gateway.execute(otherWorker, "f2r_pc_task_upload_begin", uploadArgs(job, token, "문제지.pdf")))
        .isInstanceOf(AccessDeniedException.class);
    String fakePdf = begin(job, token, "문제지.pdf");
    upload(fakePdf, new byte[]{'M', 'Z', 0, 1}, 415);
    upload(fakePdf, PDF, 401);
    upload(begin(job, token, "문제지.pdf"), new byte[0], 413);
    String good = begin(job, token, "문제지.pdf");
    upload(good, PDF, 200);
    upload(good, PDF, 401);
  }

  @Test
  void givenEightPendingTickets_whenTheToolIsCalledAgain_thenReturnsMcpErrorInsteadOfHttp429() throws Exception {
    // given
    String job = request(worker);
    String session = claim(job).path("upload_session").asText();
    for (int i = 0; i < 8; i++) assertThat(begin(job, session, "문제지.pdf")).isNotBlank();

    // when
    var call = JSON.createObjectNode().put("jsonrpc", "2.0").put("id", 1).put("method", "tools/call");
    call.putObject("params").put("name", "f2r_pc_task_upload_begin")
        .set("arguments", uploadArgs(job, session, "문제지.pdf"));
    var response = mvc.perform(post("/mcp").header(HttpHeaders.AUTHORIZATION, workerBearer)
        .contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(call)))
        .andExpect(status().isOk()).andReturn().getResponse();

    // then
    var result = JSON.readTree(response.getContentAsByteArray()).path("result");
    assertThat(result.path("isError").asBoolean()).isTrue();
    assertThat(result.path("content").path(0).path("text").asText()).isEqualTo("too_many_pending_upload_tickets");
  }

  @Test
  void givenClaimedAcademyTestJob_whenWorkerTypesetsAndOwnerRetries_thenThreeDownloadableFilesAndOneBundle() throws Exception {
    // given: isolated test job, original questions, no student account or real exam.
    String job = request(worker);
    String session = claim(job).path("upload_session").asText();
    var owner = account(Role.TUTOR);
    long academyId = academy(owner);
    em.flush();
    jdbc.update("UPDATE coord_jobs SET user_id=?, plan_json=JSON_SET(plan_json,'$.academyId',?) WHERE job_id=?",
        owner.userId(),academyId,job);
    em.clear();
    var args = JSON.createObjectNode().put("jobId",job).put("upload_session",session);
    var exam = args.putObject("exam").put("title","테스트 작업").put("examCode","TP-NAESIN-TEST46-R01");
    exam.putArray("questions").addObject().put("no",1).put("taskType","WRITTEN").put("prompt","새 문장을 지으세요.")
        .put("commonPassage","[1] 창작 지문").put("answerLines",3).put("answerKey","창작 답").put("points",3)
        .put("explanation","정답 창작 답");
    gateway.execute(connection,"f2r_pc_task_exam_submit",args);
    args.remove("exam");

    // when: the academy requests the same hash through a new persistence context.
    var result = JSON.valueToTree(gateway.execute(connection,"f2r_exam_typeset",args));
    assertThat(result.path("ok").asBoolean()).as(result.toString()).isTrue();
    em.flush();
    em.clear();
    var selector = JSON.createObjectNode().put("jobId",job);
    var retry = JSON.valueToTree(gateway.execute(connect(owner),"f2r_exam_typeset",selector));

    // then: owner, reviewer and finishing worker use the very same authorized downloads.
    assertThat(retry).isEqualTo(result);
    var links = result.path("downloads");
    assertThat(links.size()).isEqualTo(3);
    assertThat(JSON.valueToTree(gateway.execute(connection,"f2r_pc_task_exam_read",selector)).path("downloads")).isEqualTo(links);
    for (var link : links) {
      var path = java.net.URI.create(link.path("url").asText()).getPath();
      mvc.perform(get(path).cookie(cookie(owner))).andExpect(status().isOk());
    }
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM coord_job_files WHERE job_id=?",Integer.class,job)).isEqualTo(3);
    var otherTutor = account(Role.TUTOR);
    academy(otherTutor);
    var other = connect(otherTutor);
    assertThatThrownBy(() -> gateway.execute(other,"f2r_exam_typeset",selector))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
  }

  private HttpHeaders uploadHeaders(String ticket) {
    var headers = new HttpHeaders();
    headers.set(FactoryUploadController.TICKET_HEADER, ticket);
    return headers;
  }

  private JsonNode upload(String ticket, byte[] data, int expectedStatus) throws Exception {
    var result = mvc.perform(post(FactoryUploadController.PATH).headers(uploadHeaders(ticket))
        .contentType(MediaType.APPLICATION_OCTET_STREAM).content(data))
        .andExpect(status().is(expectedStatus)).andReturn();
    return JSON.readTree(result.getResponse().getContentAsByteArray());
  }

  private String request(AuthenticatedPrincipal p) {
    return (String) tasks.request(p, "test", JSON.createObjectNode().put("requestId", UUID.randomUUID().toString())
        .put("type", "OTHER").put("school", "시험중").put("grade", "중2").put("instructions", "제작 테스트").put("deliverTo", "test@example.com")).get("jobId");
  }

  private JsonNode claim(String job) throws Exception {
    return JSON.valueToTree(gateway.execute(connection, "f2r_pc_task_claim",
        JSON.createObjectNode().put("jobId", job).put("worker", "CLOUD").put("session", "MAKER")));
  }

  private String begin(String job, String session, String filename) throws Exception {
    return JSON.valueToTree(gateway.execute(connection, "f2r_pc_task_upload_begin", uploadArgs(job, session, filename)))
        .path("ticket").asText();
  }

  private JsonNode uploadArgs(String job, String session, String filename) {
    return JSON.createObjectNode().put("jobId", job).put("upload_session", session).put("filename", filename).put("label", "문제지");
  }

  private AuthenticatedPrincipal account(Role role) {
    String login = "factory-" + UUID.randomUUID().toString().substring(0, 12);
    User user = users.saveAndFlush(User.builder().loginId(login).password("encoded").name("테스트").role(role).build());
    return new AuthenticatedPrincipal(user.getUserId(), login, role.name());
  }

  private long academy(AuthenticatedPrincipal tutor) {
    return academies.saveAndFlush(Academy.builder().tutor(users.getReferenceById(tutor.userId())).slug(tutor.loginId())
        .name("테스트 학원").intro("test").logoStorageKey("test").build()).getAcademyId();
  }

  private Cookie cookie(AuthenticatedPrincipal p) {
    return new Cookie("ACCESS_TOKEN", jwt.issue(p.userId(), p.loginId(), p.role()));
  }

  private McpOAuth.Identity connect(AuthenticatedPrincipal p) {
    var previous = org.springframework.security.core.context.SecurityContextHolder.getContext();
    var context = org.springframework.security.core.context.SecurityContextHolder.createEmptyContext();
    context.setAuthentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(p,null));
    org.springframework.security.core.context.SecurityContextHolder.setContext(context);
    try {
      return oauth.authenticate(issueBearer(p));
    } finally {
      org.springframework.security.core.context.SecurityContextHolder.setContext(previous);
    }
  }

  private String issueBearer(AuthenticatedPrincipal p) {
    String redirect = "https://claude.ai/api/mcp/auth_callback";
    String client = (String) oauth.register(Map.of("client_name", "Factory CI", "redirect_uris", java.util.List.of(redirect))).get("client_id");
    String verifier = "v".repeat(43);
    String nonce = oauth.pending(p, Map.of("client_id", client, "redirect_uri", redirect, "response_type", "code",
        "code_challenge_method", "S256", "code_challenge", McpOAuth.challenge(verifier), "state", "test-state",
        "resource", oauth.resource(), "scope", "coord:draft"));
    String callback = oauth.authorize(p, nonce, Set.of(McpOAuth.COORD_DRAFT), true);
    String code = callback.substring(callback.indexOf("?code=") + 6, callback.indexOf("&state="));
    var token = oauth.token(Map.of("grant_type", "authorization_code", "code", code, "code_verifier", verifier,
        "client_id", client, "redirect_uri", redirect, "resource", oauth.resource()));
    return "Bearer " + token.get("access_token");
  }
}
