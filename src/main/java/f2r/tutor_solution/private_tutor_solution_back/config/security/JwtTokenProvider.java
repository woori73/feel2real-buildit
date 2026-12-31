package f2r.tutor_solution.private_tutor_solution_back.config.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * JWT 발급/검증 컴포넌트. HS256 단일 access token만 다룬다 (refresh token 미사용).
 *
 * <p>토큰 구조:
 * <ul>
 *   <li>subject — userId (문자열)
 *   <li>claim {@code loginId} — 사용자 로그인 ID (감사 로그용)
 *   <li>claim {@code role} — STUDENT/ADMIN/TUTOR
 *   <li>iat/exp — 발급/만료 시각
 * </ul>
 */
@Component
public class JwtTokenProvider {

  private static final String CLAIM_LOGIN_ID = "loginId";
  private static final String CLAIM_ROLE = "role";
  private static final String CLAIM_CREDENTIAL_STAMP = "cv";
  /** 임시 비밀번호로 로그인한 토큰 표시. 이 토큰은 새 비밀번호 설정 화면만 쓸 수 있다(JwtAuthenticationFilter). */
  private static final String CLAIM_PASSWORD_CHANGE_REQUIRED = "pwc";

  /** PC 코디 전용 열쇠 표시. 이 표시가 있는 토큰은 로그인 쿠키로 쓸 수 없고 PC 코디 두뇌 통로에서만 쓴다. */
  private static final String CLAIM_PC_HAND = "pc_hand";

  private final SecretKey signingKey;
  private final long expirationSeconds;

  public JwtTokenProvider(JwtProperties props) {
    if (props.secret() == null || props.secret().getBytes(StandardCharsets.UTF_8).length < 32) {
      throw new IllegalStateException(
          "app.jwt.secret은 최소 32 byte 이상이어야 합니다 (HS256 요구). 현재 길이="
              + (props.secret() == null ? 0 : props.secret().getBytes(StandardCharsets.UTF_8).length));
    }
    this.signingKey = Keys.hmacShaKeyFor(props.secret().getBytes(StandardCharsets.UTF_8));
    this.expirationSeconds = props.expirationSeconds();
  }

  /** 사용자 정보를 담아 새 토큰을 발급한다. */
  public String issue(Long userId, String loginId, String role) {
    return issue(userId, loginId, role, null);
  }

  /**
   * credentialStamp가 있으면 claim으로 담는다. ADMIN 토큰은 이 값으로 "발급 이후 ID·비밀번호가 바뀌지 않았는지"를
   * 매 요청 확인한다({@code AdminSessionValidator}). 일반 회원·TUTOR 토큰은 stamp 없이 기존과 동일하다.
   */
  public String issue(Long userId, String loginId, String role, String credentialStamp) {
    return issue(userId, loginId, role, credentialStamp, false);
  }

  /** passwordChangeRequired=true면 "새 비밀번호 설정 전용" 토큰이 된다. */
  public String issue(Long userId, String loginId, String role, String credentialStamp, boolean passwordChangeRequired) {
    return issue(userId, loginId, role, credentialStamp, passwordChangeRequired, expirationSeconds);
  }

  /** ttlSeconds 동안 유효한 토큰을 발급한다. "로그인 상태 유지" 로그인이 기본 만료보다 긴 값을 넘긴다. */
  public String issue(Long userId, String loginId, String role, String credentialStamp, boolean passwordChangeRequired,
      long ttlSeconds) {
    Instant now = Instant.now();
    var builder = Jwts.builder();
    if (credentialStamp != null) builder.claim(CLAIM_CREDENTIAL_STAMP, credentialStamp);
    if (passwordChangeRequired) builder.claim(CLAIM_PASSWORD_CHANGE_REQUIRED, true);
    return builder
        .id(UUID.randomUUID().toString())
        .subject(String.valueOf(userId))
        .claim(CLAIM_LOGIN_ID, loginId)
        .claim(CLAIM_ROLE, role)
        .issuedAt(Date.from(now))
        .expiration(Date.from(now.plusSeconds(ttlSeconds)))
        .signWith(signingKey, Jwts.SIG.HS256)
        .compact();
  }

  /**
   * 토큰을 검증하고 claim을 파싱한다. 서명 위변조/만료/형식 오류는 모두 {@link JwtException}으로 전파된다.
   * 호출 측(필터)이 catch해서 401로 떨어뜨린다.
   */
  public AuthenticatedPrincipal parse(String token) {
    Claims claims = claims(token);
    if (claims.get(CLAIM_PC_HAND) != null) throw new JwtException("PC 코디 열쇠는 로그인에 쓸 수 없습니다.");
    return principal(claims);
  }

  /** PC 코디 전용 열쇠를 발급한다. 비밀번호가 바뀌면 stamp가 달라져 함께 무효가 된다(AdminSessionValidator). */
  public String issuePcHand(AuthenticatedPrincipal p, long ttlSeconds) {
    Instant now = Instant.now();
    var b = Jwts.builder().id(UUID.randomUUID().toString()).subject(String.valueOf(p.userId()))
        .claim(CLAIM_LOGIN_ID, p.loginId()).claim(CLAIM_ROLE, p.role()).claim(CLAIM_PC_HAND, true);
    if (p.credentialStamp() != null) b.claim(CLAIM_CREDENTIAL_STAMP, p.credentialStamp());
    return b.issuedAt(Date.from(now)).expiration(Date.from(now.plusSeconds(ttlSeconds)))
        .signWith(signingKey, Jwts.SIG.HS256).compact();
  }

  /** PC 코디 전용 열쇠만 받는다. 로그인 토큰을 넣으면 거절한다. */
  public AuthenticatedPrincipal parsePcHand(String token) {
    Claims claims = claims(token);
    if (!Boolean.TRUE.equals(claims.get(CLAIM_PC_HAND, Boolean.class))) throw new JwtException("PC 코디 열쇠가 아닙니다.");
    return principal(claims);
  }

  private Claims claims(String token) {
    return Jwts.parser().verifyWith(signingKey).build().parseSignedClaims(token).getPayload();
  }

  private static AuthenticatedPrincipal principal(Claims claims) {
    Long userId = Long.parseLong(claims.getSubject());
    String loginId = claims.get(CLAIM_LOGIN_ID, String.class);
    String role = claims.get(CLAIM_ROLE, String.class);
    return new AuthenticatedPrincipal(userId, loginId, role, claims.get(CLAIM_CREDENTIAL_STAMP, String.class));
  }

  /** Internal MCP delegation: bound to one exact GET target, valid for 15 seconds. Never returned to clients. */
  public String issueReadOnly(AuthenticatedPrincipal p, String target) {
    Instant now = Instant.now();
    var b = Jwts.builder().subject(String.valueOf(p.userId())).claim(CLAIM_LOGIN_ID, p.loginId())
        .claim(CLAIM_ROLE, p.role()).claim("mcp_get", target);
    if (p.credentialStamp() != null) b.claim(CLAIM_CREDENTIAL_STAMP, p.credentialStamp());
    return b.issuedAt(Date.from(now)).expiration(Date.from(now.plusSeconds(15)))
        .signWith(signingKey, Jwts.SIG.HS256).compact();
  }

  public String readOnlyTarget(String token) {
    return Jwts.parser().verifyWith(signingKey).build().parseSignedClaims(token).getPayload().get("mcp_get", String.class);
  }

  /** 임시 비밀번호 로그인 토큰이면 true. */
  public boolean passwordChangeRequired(String token) {
    Boolean v = Jwts.parser().verifyWith(signingKey).build().parseSignedClaims(token).getPayload()
        .get(CLAIM_PASSWORD_CHANGE_REQUIRED, Boolean.class);
    return Boolean.TRUE.equals(v);
  }

  /** 만료 시각 — 쿠키 Max-Age 동기화용. */
  public long expirationSeconds() {
    return expirationSeconds;
  }

  /** 필터/컨트롤러가 공유하는 인증 주체. SecurityContext의 principal로 들어간다. */
  public record AuthenticatedPrincipal(Long userId, String loginId, String role, String credentialStamp,
      @com.fasterxml.jackson.annotation.JsonIgnore Long codiAcademyId) {
    public AuthenticatedPrincipal(Long userId, String loginId, String role, String credentialStamp) {
      this(userId, loginId, role, credentialStamp, null);
    }

    /** Server-selected restriction for the app request only. Never sourced from a JWT or request body. */
    public AuthenticatedPrincipal forCodiAcademy(long academyId) {
      return new AuthenticatedPrincipal(userId, loginId, role, credentialStamp, academyId);
    }

    public boolean requiresLinkedStudent() {
      return codiAcademyId != null || "TUTOR".equals(role);
    }

    public AuthenticatedPrincipal(Long userId, String loginId, String role) {
      this(userId, loginId, role, null);
    }
  }
}
