package f2r.tutor_solution.private_tutor_solution_back.domain.channel.youtube;

import java.io.InputStream;
import java.util.List;

/** YouTube Data API v3 호출 경계(테스트에서는 가짜로 바꾼다). 예외 메시지에 토큰을 싣지 않는다. */
public interface YouTubeApi {

  record Tokens(String accessToken, String refreshToken, long expiresInSeconds) {}

  record Channel(String id, String title) {}

  record Stats(long views, long likes, long comments) {}

  record Comment(String id, String text) {}

  class YouTubeApiException extends RuntimeException {
    public YouTubeApiException(String message) {
      super(message);
    }
  }

  String authorizeUrl(String state, String redirectUri);

  Tokens exchangeCode(String code, String redirectUri);

  Tokens refresh(String refreshToken);

  Channel myChannel(String accessToken);

  /** videos.insert(재개 가능 업로드) → 영상 id. 세로 60초 이하면 유튜브가 쇼츠로 분류한다. */
  String uploadVideo(String accessToken, String title, String description, List<String> tags, String privacyStatus,
      InputStream video, long sizeBytes);

  Stats videoStats(String accessToken, String videoId);

  List<Comment> recentComments(String accessToken, String videoId, int max);

  /** 댓글에 답글 → 답글 id. */
  String reply(String accessToken, String parentCommentId, String text);
}
