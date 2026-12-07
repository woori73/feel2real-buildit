package f2r.tutor_solution.private_tutor_solution_back.domain.channel.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 코디 채널 관리 설정(app.codi-channel.*). 기본은 전부 꺼짐(base application.yaml). 비밀값(Google OAuth 클라이언트 비밀)은
 * 환경변수로만 받는다. 토큰 암호화 키는 인스타 자동 피드와 같은 SNS_TOKEN_KEY_BASE64를 쓴다.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.codi-channel")
public class ChannelProperties {

  /** 기능 스위치. false면 API는 503, 스케줄러는 아무것도 하지 않는다. */
  private boolean enabled = false;

  /** 매분 예약 실행·인강 완성 확인·승인된 영상 발행, 매주 보고를 돌릴지. enabled와 함께 켜야 돈다. */
  private boolean schedulerEnabled = false;

  /** OAuth 돌아올 주소와 인스타가 영상을 가져갈 공개 주소의 기준. */
  private String publicBaseUrl = "https://feel2real.co.kr";

  /** 쇼츠 길이(초). 인강 요청 최소 20초. */
  private int shortsSeconds = 50;

  /** 일반 인강 길이(초). */
  private int lectureSeconds = 180;

  private YouTube youtube = new YouTube();

  @Getter
  @Setter
  public static class YouTube {
    /** Google Cloud OAuth 클라이언트(웹 애플리케이션). */
    private String clientId;
    private String clientSecret;
    /** public: 공개, unlisted: 일부 공개, private: 비공개. 감사(audit) 전 Google 프로젝트는 업로드가 비공개로 잠긴다. */
    private String privacyStatus = "public";
    private String authorizeUrl = "https://accounts.google.com/o/oauth2/v2/auth";
    private String tokenUrl = "https://oauth2.googleapis.com/token";
    private String apiBaseUrl = "https://www.googleapis.com/youtube/v3";
    private String uploadUrl = "https://www.googleapis.com/upload/youtube/v3/videos";
    private int timeoutSeconds = 60;
  }

  public boolean youtubeConfigured() {
    return notBlank(youtube.clientId) && notBlank(youtube.clientSecret);
  }

  public String redirectUri(String platformPath) {
    return base() + "/api/codi/channel/oauth/" + platformPath + "/callback";
  }

  /** 인스타 서버가 video_url로 가져가는 영상 주소(추측할 수 없는 토큰). */
  public String mediaUrl(String token) {
    return base() + "/api/codi/channel/media/" + token + ".mp4";
  }

  private String base() {
    String b = publicBaseUrl == null ? "" : publicBaseUrl.trim();
    return b.endsWith("/") ? b.substring(0, b.length() - 1) : b;
  }

  private static boolean notBlank(String s) {
    return s != null && !s.isBlank();
  }
}
