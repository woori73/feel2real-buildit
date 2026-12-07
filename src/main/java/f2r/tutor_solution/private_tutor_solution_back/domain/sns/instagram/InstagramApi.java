package f2r.tutor_solution.private_tutor_solution_back.domain.sns.instagram;

/**
 * Instagram API with Instagram Login(graph.instagram.com) 호출 경계. 테스트에서는 가짜로 바꾼다.
 * 모든 예외 메시지에 토큰·비밀값을 싣지 않는다.
 */
public interface InstagramApi {

  record TokenResult(String accessToken, String userId, long expiresInSeconds) {}

  record Profile(String userId, String username) {}

  record MediaStats(long views, long likes, long comments, String permalink) {}

  record Comment(String id, String text) {}

  class InstagramApiException extends RuntimeException {
    public InstagramApiException(String message) {
      super(message);
    }
  }

  String authorizeUrl(String state);

  /** OAuth code → 짧은 토큰(1시간). */
  TokenResult exchangeCode(String code);

  /** 짧은 토큰 → 긴 토큰(60일). */
  TokenResult exchangeLongLived(String shortToken);

  /** 긴 토큰 갱신(발급 24시간 뒤부터, 만료 전). */
  TokenResult refresh(String longToken);

  Profile me(String token);

  /** 이미지 컨테이너 만들기 → creation id. */
  String createImageContainer(String igUserId, String token, String imageUrl, String caption);

  /** FINISHED / IN_PROGRESS / ERROR / EXPIRED / PUBLISHED. */
  String containerStatus(String containerId, String token);

  /** 게시 → 게시물(media) id. */
  String publish(String igUserId, String token, String creationId);

  // ---- 코디 채널 관리(릴스·통계·댓글). 계정 연결 주소·권한이 자동 피드와 다르다. ----

  /** 코디 채널 관리용 로그인 주소(돌아올 주소·권한 지정). */
  String authorizeUrl(String state, String redirectUri, String scopes);

  /** 지정한 돌아올 주소로 받은 code → 짧은 토큰. */
  TokenResult exchangeCode(String code, String redirectUri);

  /** 릴스 컨테이너 만들기(video_url은 인스타 서버가 가져갈 수 있는 공개 주소) → creation id. */
  String createReelsContainer(String igUserId, String token, String videoUrl, String caption);

  /** 게시물 조회수·좋아요·댓글 수와 주소. */
  MediaStats mediaStats(String mediaId, String token);

  /** 게시물 최근 댓글(작성자 이름은 받지 않는다). */
  java.util.List<Comment> comments(String mediaId, String token, int max);

  /** 댓글에 답글 → 답글 id. */
  String replyToComment(String commentId, String token, String message);
}
