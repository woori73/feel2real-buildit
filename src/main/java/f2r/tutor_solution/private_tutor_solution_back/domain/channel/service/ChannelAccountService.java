package f2r.tutor_solution.private_tutor_solution_back.domain.channel.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.config.ChannelProperties;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelAccount;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPlatform;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository.ChannelAccountRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.youtube.YouTubeApi;
import f2r.tutor_solution.private_tutor_solution_back.domain.sns.config.SnsProperties;
import f2r.tutor_solution.private_tutor_solution_back.domain.sns.instagram.InstagramApi;
import f2r.tutor_solution.private_tutor_solution_back.domain.sns.service.SnsTokenCipher;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 유튜브·인스타 계정 연결. 계정 주인이 Google/Meta 공식 화면에서 직접 로그인·동의하고, 서버는 돌아온 code만 토큰으로 바꾼다.
 * 비밀번호는 다루지 않는다. 토큰은 인스타 자동 피드와 같은 SnsTokenCipher(AES-256-GCM)로 암호화해서만 저장한다.
 */
@Service
public class ChannelAccountService {

  static final String IG_SCOPES = "instagram_business_basic,instagram_business_content_publish,"
      + "instagram_business_manage_comments,instagram_business_manage_insights";
  static final long STATE_TTL_SECONDS = 900;
  static final int IG_REFRESH_BEFORE_DAYS = 10;

  private final ChannelAccountRepository accounts;
  private final ChannelProperties properties;
  private final SnsProperties snsProperties;
  private final YouTubeApi youtube;
  private final InstagramApi instagram;
  private final SnsTokenCipher cipher;
  private final Clock clock;
  private final byte[] stateKey;

  @Autowired
  public ChannelAccountService(ChannelAccountRepository accounts, ChannelProperties properties, SnsProperties snsProperties,
      YouTubeApi youtube, InstagramApi instagram, SnsTokenCipher cipher) {
    this(accounts, properties, snsProperties, youtube, instagram, cipher, Clock.system(f2r.tutor_solution.private_tutor_solution_back.config.KstTime.ZONE),
        randomKey());
  }

  ChannelAccountService(ChannelAccountRepository accounts, ChannelProperties properties, SnsProperties snsProperties,
      YouTubeApi youtube, InstagramApi instagram, SnsTokenCipher cipher, Clock clock, byte[] stateKey) {
    this.accounts = accounts;
    this.properties = properties;
    this.snsProperties = snsProperties;
    this.youtube = youtube;
    this.instagram = instagram;
    this.cipher = cipher;
    this.clock = clock;
    this.stateKey = stateKey.clone();
  }

  /** 계정 주인이 열 공식 로그인 주소. 설정이 빠졌으면 무엇이 빠졌는지 알려 준다. */
  public String authorizeUrl(Long ownerId, ChannelPlatform platform) {
    if (!cipher.isConfigured()) throw new IllegalStateException("토큰 암호화 키(SNS_TOKEN_KEY_BASE64)가 설정되지 않았습니다.");
    String state = signState(ownerId, platform);
    return switch (platform) {
      case YOUTUBE -> {
        if (!properties.youtubeConfigured()) {
          throw new IllegalStateException("Google OAuth 클라이언트(CODI_CHANNEL_YOUTUBE_CLIENT_ID·SECRET)가 설정되지 않았습니다.");
        }
        yield youtube.authorizeUrl(state, properties.redirectUri("youtube"));
      }
      case INSTAGRAM -> {
        if (!snsProperties.metaConfigured()) throw new IllegalStateException("Meta 앱(SNS_META_APP_ID·SECRET)이 설정되지 않았습니다.");
        yield instagram.authorizeUrl(state, properties.redirectUri("instagram"), IG_SCOPES);
      }
    };
  }

  /** OAuth 돌아온 code로 연결(이미 있으면 토큰 교체). state가 이 주인·채널로 서명된 것인지 먼저 본다. */
  public ChannelAccount connect(ChannelPlatform platform, String state, String code, Long ownerId) {
    verifyState(state, ownerId, platform);
    String clean = code == null ? "" : code.replace("#_", "").trim();
    if (clean.isEmpty()) throw new IllegalArgumentException("인증 코드가 없습니다. 다시 연결해 주세요.");
    ChannelAccount account = accounts.findByOwnerUserIdAndPlatform(ownerId, platform)
        .orElseGet(() -> ChannelAccount.of(ownerId, platform));
    LocalDateTime now = LocalDateTime.now(clock);
    if (platform == ChannelPlatform.YOUTUBE) {
      YouTubeApi.Tokens t = youtube.exchangeCode(clean, properties.redirectUri("youtube"));
      YouTubeApi.Channel ch = youtube.myChannel(t.accessToken());
      account.setExternalId(ch.id());
      account.setDisplayName(ch.title());
      account.setAccessTokenEnc(cipher.encrypt(t.accessToken()));
      if (t.refreshToken() != null) account.setRefreshTokenEnc(cipher.encrypt(t.refreshToken()));
      if (account.getRefreshTokenEnc() == null) {
        throw new IllegalStateException("Google이 갱신 토큰을 주지 않았습니다. Google 계정의 F2R 앱 권한을 지운 뒤 다시 연결해 주세요.");
      }
      account.setTokenExpiresAt(now.plusSeconds(t.expiresInSeconds()));
    } else {
      InstagramApi.TokenResult shortToken = instagram.exchangeCode(clean, properties.redirectUri("instagram"));
      InstagramApi.TokenResult longToken = instagram.exchangeLongLived(shortToken.accessToken());
      InstagramApi.Profile me = instagram.me(longToken.accessToken());
      String igUserId = me.userId() != null ? me.userId() : shortToken.userId();
      if (igUserId == null) throw new IllegalStateException("인스타그램 계정 ID를 받지 못했습니다.");
      account.setExternalId(igUserId);
      account.setDisplayName(me.username());
      account.setAccessTokenEnc(cipher.encrypt(longToken.accessToken()));
      account.setTokenExpiresAt(longToken.expiresInSeconds() > 0 ? now.plusSeconds(longToken.expiresInSeconds()) : now.plusDays(60));
    }
    account.setStatus(ChannelAccount.Status.CONNECTED);
    account.setLastError(null);
    return accounts.save(account);
  }

  public void disconnect(Long ownerId, ChannelPlatform platform) {
    accounts.findByOwnerUserIdAndPlatform(ownerId, platform).ifPresent(a -> {
      a.setAccessTokenEnc(null);
      a.setRefreshTokenEnc(null);
      a.setTokenExpiresAt(null);
      a.setStatus(ChannelAccount.Status.DISCONNECTED);
      accounts.save(a);
    });
  }

  public ChannelAccount requireConnected(Long ownerId, ChannelPlatform platform) {
    ChannelAccount a = accounts.findByOwnerUserIdAndPlatform(ownerId, platform).orElse(null);
    if (a == null || !a.connected()) {
      throw new IllegalStateException(platform.label() + " 계정이 연결되지 않았습니다. 코디 채널 설정에서 계정 주인이 직접 연결해 주세요.");
    }
    return a;
  }

  /** 쓸 수 있는 액세스 토큰(만료가 가까우면 갱신). 메모리에서만 쓰고 로그·응답에 싣지 않는다. */
  public String accessToken(ChannelAccount a) {
    LocalDateTime now = LocalDateTime.now(clock);
    try {
      if (a.getPlatform() == ChannelPlatform.YOUTUBE) {
        if (a.getTokenExpiresAt() == null || a.getTokenExpiresAt().isBefore(now.plusMinutes(2))) {
          YouTubeApi.Tokens t = youtube.refresh(cipher.decrypt(a.getRefreshTokenEnc()));
          a.setAccessTokenEnc(cipher.encrypt(t.accessToken()));
          if (t.refreshToken() != null) a.setRefreshTokenEnc(cipher.encrypt(t.refreshToken()));
          a.setTokenExpiresAt(now.plusSeconds(t.expiresInSeconds()));
          accounts.save(a);
          return t.accessToken();
        }
        return cipher.decrypt(a.getAccessTokenEnc());
      }
      if (a.getTokenExpiresAt() != null && a.getTokenExpiresAt().isBefore(now)) {
        throw new IllegalStateException("인스타그램 토큰이 만료되었습니다. 다시 연결해 주세요.");
      }
      String token = cipher.decrypt(a.getAccessTokenEnc());
      if (a.getTokenExpiresAt() != null && a.getTokenExpiresAt().isBefore(now.plusDays(IG_REFRESH_BEFORE_DAYS))) {
        InstagramApi.TokenResult r = instagram.refresh(token);
        a.setAccessTokenEnc(cipher.encrypt(r.accessToken()));
        a.setTokenExpiresAt(r.expiresInSeconds() > 0 ? now.plusSeconds(r.expiresInSeconds()) : now.plusDays(60));
        accounts.save(a);
        return r.accessToken();
      }
      return token;
    } catch (RuntimeException e) {
      a.setStatus(ChannelAccount.Status.EXPIRED);
      a.setLastError(clip("토큰 사용 불가: " + e.getMessage(), 500));
      accounts.save(a);
      throw new IllegalStateException(a.getPlatform().label() + " 연결이 끊겼습니다. 다시 연결해 주세요.");
    }
  }

  /** 채널별 연결 상태(토큰 값은 싣지 않는다). */
  public List<Map<String, Object>> views(Long ownerId) {
    List<Map<String, Object>> out = new ArrayList<>();
    for (ChannelPlatform p : ChannelPlatform.values()) {
      ChannelAccount a = accounts.findByOwnerUserIdAndPlatform(ownerId, p).orElse(null);
      Map<String, Object> v = new LinkedHashMap<>();
      v.put("platform", p.name());
      v.put("label", p.label());
      v.put("status", a == null ? ChannelAccount.Status.DISCONNECTED.name() : a.getStatus().name());
      v.put("displayName", a == null ? null : a.getDisplayName());
      v.put("tokenExpiresAt", a == null || a.getTokenExpiresAt() == null ? null : a.getTokenExpiresAt().toString());
      v.put("lastError", a == null ? null : a.getLastError());
      v.put("configured", p == ChannelPlatform.YOUTUBE ? properties.youtubeConfigured() : snsProperties.metaConfigured());
      out.add(v);
    }
    return out;
  }

  // ---- OAuth state: owner.platform.expiry.nonce.HMAC (서버 메모리 키, 15분) ----

  String signState(Long ownerId, ChannelPlatform platform) {
    long exp = clock.instant().getEpochSecond() + STATE_TTL_SECONDS;
    byte[] nonce = new byte[9];
    new SecureRandom().nextBytes(nonce);
    String body = ownerId + "." + platform.name() + "." + exp + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(nonce);
    return body + "." + mac(body);
  }

  void verifyState(String state, Long ownerId, ChannelPlatform platform) {
    String[] parts = state == null ? new String[0] : state.split("\\.");
    if (parts.length != 5) throw new IllegalArgumentException("연결 요청이 올바르지 않습니다. 다시 연결해 주세요.");
    String body = String.join(".", parts[0], parts[1], parts[2], parts[3]);
    if (!MessageDigest.isEqual(mac(body).getBytes(StandardCharsets.US_ASCII), parts[4].getBytes(StandardCharsets.US_ASCII))
        || !parts[0].equals(String.valueOf(ownerId)) || !parts[1].equals(platform.name())) {
      throw new IllegalArgumentException("연결 요청이 이 계정의 것이 아닙니다. 다시 연결해 주세요.");
    }
    if (Long.parseLong(parts[2]) < clock.instant().getEpochSecond()) {
      throw new IllegalArgumentException("연결 요청 시간이 지났습니다(15분). 다시 연결해 주세요.");
    }
  }

  private String mac(String body) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(stateKey, "HmacSHA256"));
      return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("서명 실패");
    }
  }

  private static byte[] randomKey() {
    byte[] k = new byte[32];
    new SecureRandom().nextBytes(k);
    return k;
  }

  private static String clip(String s, int max) {
    return s == null ? null : s.length() > max ? s.substring(0, max) : s;
  }
}
