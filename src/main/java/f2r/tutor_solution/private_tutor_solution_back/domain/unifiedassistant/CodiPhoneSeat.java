package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 「휴대폰당 1계정」(원장 확정 2026-12-16). 초대·관리자 켬·시연 학원이 아닌 계정도 코디를 열되, 한 휴대폰(브라우저)에서는
 * 처음 코디를 연 계정 하나만 쓴다. 쿠키 값은 {@code 회원id.서명}(서버 비밀키 HMAC)이라 바꿔 쓸 수 없다.
 * 요청 밖(서버 작업)에서는 막지 않는다.
 */
@Component
class CodiPhoneSeat {
  static final String COOKIE = "codi_seat";
  static final String TAKEN = "이 휴대폰은 다른 계정이 코디를 쓰고 있어요. 그 계정으로 로그인해 주세요.";
  private static final String PURPOSE = "codi-seat-v1:";
  private static final long YEAR_SECONDS = 365L * 24 * 60 * 60;
  private final SecretKeySpec key;

  CodiPhoneSeat(@Value("${app.jwt.secret}") String secret) {
    this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
  }

  /** 지금 요청의 휴대폰이 이 계정에 쓸 수 있으면 true. 자리가 비어 있으면 이 계정 자리로 정한다. */
  boolean allows(long userId) {
    if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) return true;
    return allows(userId, attrs.getRequest(), attrs.getResponse());
  }

  boolean allows(long userId, HttpServletRequest request, HttpServletResponse response) {
    Long owner = owner(request);
    if (owner != null) return owner == userId;
    if (response != null) {
      response.addHeader("Set-Cookie", ResponseCookie.from(COOKIE, value(userId)).path("/").httpOnly(true)
          .secure(request.isSecure()).sameSite("Lax").maxAge(YEAR_SECONDS).build().toString());
    }
    return true;
  }

  /** 이 휴대폰 자리를 가진 계정. 없거나 서명이 틀리면 null. */
  Long owner(HttpServletRequest request) {
    if (request == null || request.getCookies() == null) return null;
    for (Cookie c : request.getCookies()) {
      if (COOKIE.equals(c.getName())) return read(c.getValue());
    }
    return null;
  }

  String value(long userId) {
    return userId + "." + sign(Long.toString(userId));
  }

  Long read(String value) {
    if (value == null) return null;
    int dot = value.indexOf('.');
    if (dot <= 0) return null;
    String body = value.substring(0, dot);
    byte[] given = value.substring(dot + 1).getBytes(StandardCharsets.US_ASCII);
    if (!MessageDigest.isEqual(given, sign(body).getBytes(StandardCharsets.US_ASCII))) return null;
    try {
      return Long.parseLong(body);
    } catch (NumberFormatException e) {
      return null;
    }
  }

  private String sign(String body) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(key);
      return Base64.getUrlEncoder().withoutPadding()
          .encodeToString(mac.doFinal((PURPOSE + body).getBytes(StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }
}
