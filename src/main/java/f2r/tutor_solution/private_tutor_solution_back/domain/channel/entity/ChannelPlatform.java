package f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity;

/** 코디가 영상을 올리는 채널. */
public enum ChannelPlatform {
  YOUTUBE("유튜브"),
  INSTAGRAM("인스타그램");

  private final String label;

  ChannelPlatform(String label) {
    this.label = label;
  }

  public String label() {
    return label;
  }

  public static ChannelPlatform parse(String raw) {
    if (raw == null) throw new IllegalArgumentException("채널(YOUTUBE·INSTAGRAM)을 정해 주세요.");
    String v = raw.trim().toUpperCase();
    if (v.equals("유튜브") || v.equals("YT")) return YOUTUBE;
    if (v.equals("인스타") || v.equals("인스타그램") || v.equals("IG")) return INSTAGRAM;
    try {
      return valueOf(v);
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("채널은 YOUTUBE 또는 INSTAGRAM입니다.");
    }
  }
}
