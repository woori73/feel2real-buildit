package kr.co.feel2real.codi;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 「휴대폰 점검」의 순수 로직(Android 의존 없음): 삭제 후보 고르기, 오래 안 쓴 앱 고르기, 코디에게 보낼 요약 만들기.
 *
 * <p>개인정보: 이 클래스가 받는 미디어 값에는 파일 이름·경로·사진 내용이 없다(id·종류·크기·날짜·스크린샷/다운로드 여부만). 요약에는 기기
 * 모델·OS 버전·저장공간 숫자·미디어 개수와 합계·앱 이름만 들어간다. 앱별 사용 시각 원값은 요약에 넣지 않고 「30일 이상 안 씀」 여부만 쓴다.
 */
final class PhoneCheckup {
  private PhoneCheckup() {}

  /** 서버 CodiPhoneCheckup.HEADER 와 같아야 한다. */
  static final String HEADER = "[휴대폰 점검 요약]";

  static final long MB = 1024L * 1024L;
  static final long BIG_VIDEO_BYTES = 100 * MB;
  static final long BIG_IMAGE_BYTES = 10 * MB;
  static final long DAY_MILLIS = 24L * 60 * 60 * 1000;
  static final int OLD_SCREENSHOT_DAYS = 90;
  static final int STALE_APP_DAYS = 30;
  static final int MAX_CANDIDATES = 200;
  static final int MAX_APP_NAMES = 150;
  static final int MAX_LABEL = 30;

  enum Kind { IMAGE, VIDEO }

  /** 기기 정보. oneUi 는 삼성이 아니거나 모르면 빈 문자열. */
  record Device(String manufacturer, String model, String release, int sdk, String oneUi) {}

  record Storage(long totalBytes, long freeBytes) {}

  /** percent: 0~100, 모르면 -1. */
  record Battery(int percent, boolean charging, String health) {}

  /** 미디어 한 건. 파일 이름·경로는 담지 않는다. takenAtMillis 는 찍은(없으면 추가한) 시각. */
  record Media(long id, Kind kind, long bytes, long takenAtMillis, boolean screenshot, boolean download) {}

  /**
   * 런처 아이콘이 있는 앱. lastUsedMillis: 사용 기록 권한이 없으면 -1, 있는데 기록 기간 안에 쓴 적 없으면 0. installedAtMillis: 모르면 0.
   */
  record App(String label, String pkg, long installedAtMillis, long lastUsedMillis) {}

  enum Reason { BIG_VIDEO, BIG_IMAGE, OLD_SCREENSHOT }

  record Candidate(Media media, Reason reason) {}

  /** 묶음 통계(개수·합계). */
  record Total(int count, long bytes) {
    static Total of(List<Media> items) {
      long sum = 0;
      for (Media m : items) sum += Math.max(0, m.bytes());
      return new Total(items.size(), sum);
    }
  }

  static boolean bigVideo(Media m) { return m.kind() == Kind.VIDEO && m.bytes() >= BIG_VIDEO_BYTES; }

  static boolean bigImage(Media m) { return m.kind() == Kind.IMAGE && !m.screenshot() && m.bytes() >= BIG_IMAGE_BYTES; }

  static boolean oldScreenshot(Media m, long nowMillis) {
    return m.screenshot() && m.takenAtMillis() > 0 && nowMillis - m.takenAtMillis() >= OLD_SCREENSHOT_DAYS * DAY_MILLIS;
  }

  /**
   * 삭제 후보: 큰 동영상·큰 사진·오래된 스크린샷. 큰 것부터, 최대 {@link #MAX_CANDIDATES}개. 같은 id 는 한 번만. 사용자가 이 중에서 고르고
   * 시스템 확인 창에서 직접 승인해야 지워진다(자동 삭제 없음).
   */
  static List<Candidate> deleteCandidates(List<Media> media, long nowMillis) {
    Map<Long, Candidate> byId = new LinkedHashMap<>();
    for (Media m : media) {
      Reason reason = bigVideo(m) ? Reason.BIG_VIDEO
          : oldScreenshot(m, nowMillis) ? Reason.OLD_SCREENSHOT
          : bigImage(m) ? Reason.BIG_IMAGE : null;
      if (reason != null) byId.putIfAbsent(m.id(), new Candidate(m, reason));
    }
    List<Candidate> all = new ArrayList<>(byId.values());
    all.sort(Comparator.comparingLong((Candidate c) -> c.media().bytes()).reversed());
    return all.size() > MAX_CANDIDATES ? List.copyOf(all.subList(0, MAX_CANDIDATES)) : List.copyOf(all);
  }

  /**
   * 오래 안 쓴 앱: 사용 기록이 있고(lastUsed ≥ 0) 마지막 사용이 30일 이전이거나 기록 기간 안에 쓴 적 없는 앱. 설치한 지 30일이 안 된 앱과
   * 코디 자신은 뺀다. 사용 기록 권한이 없으면(lastUsed = -1) 빈 목록.
   */
  static List<App> staleApps(List<App> apps, long nowMillis, String selfPackage) {
    long limit = nowMillis - STALE_APP_DAYS * DAY_MILLIS;
    List<App> stale = new ArrayList<>();
    for (App app : apps) {
      if (app.lastUsedMillis() < 0 || app.pkg().equals(selfPackage)) continue;
      if (app.installedAtMillis() > limit) continue;
      if (app.lastUsedMillis() < limit) stale.add(app);
    }
    stale.sort(Comparator.comparing(App::label));
    return List.copyOf(stale);
  }

  private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}\\p{Cf}\\[\\]<>]");
  private static final Pattern SPACES = Pattern.compile("\\s+");
  private static final Pattern PHONE = Pattern.compile("01[016789][- .]?\\d{3,4}[- .]?\\d{4}");
  private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@]+");

  /**
   * 개인정보 필터: 앱 이름에서 줄바꿈·제어문자·괄호를 빼고 30자로 자른다. 휴대폰 번호·메일 주소처럼 보이면 보내지 않는다(빈 문자열).
   */
  static String safeLabel(String label) {
    if (label == null) return "";
    String clean = SPACES.matcher(CONTROL.matcher(label).replaceAll(" ")).replaceAll(" ").strip();
    if (PHONE.matcher(clean).find() || EMAIL.matcher(clean).find()) return "";
    return clean.length() > MAX_LABEL ? clean.substring(0, MAX_LABEL) : clean;
  }

  /** 삼성 SEM_PLATFORM_INT → One UI 버전(예: 150100 → "6.1"). 삼성이 아니거나 값이 이상하면 빈 문자열. */
  static String oneUi(int semPlatformInt) {
    if (semPlatformInt < 100000) return "";
    int value = semPlatformInt - 90000;
    int major = value / 10000, minor = (value % 10000) / 100;
    return major + "." + minor;
  }

  /** 사람이 읽는 용량(1024 단위, 소수 한 자리). */
  static String size(long bytes) {
    if (bytes < 0) return "확인 필요";
    double gb = bytes / (double) (1024L * MB);
    if (gb >= 1) return String.format(Locale.ROOT, "%.1fGB", gb);
    return String.format(Locale.ROOT, "%dMB", Math.round(bytes / (double) MB));
  }

  /**
   * 코디에게 보낼 요약. 사용자가 화면에서 이 글을 그대로 보고 승인한 뒤에만 보낸다.
   *
   * @param media 미디어 권한이 없으면 null(그 항목만 건너뜀)
   * @param apps 런처 앱 목록
   * @param stale 사용 기록 권한이 없으면 null
   */
  static String summary(Device device, Storage storage, Battery battery, List<Media> media, List<App> apps,
      List<App> stale, long nowMillis) {
    StringBuilder out = new StringBuilder(HEADER).append('\n');
    String oneUi = device.oneUi().isEmpty() ? "" : " · One UI " + device.oneUi();
    out.append("기기: ").append(safeLabel(device.manufacturer())).append(' ').append(safeLabel(device.model()))
        .append(" · Android ").append(safeLabel(device.release())).append(" (API ").append(device.sdk()).append(')')
        .append(oneUi).append('\n');
    if (storage.totalBytes() > 0) {
      long percent = Math.round(storage.freeBytes() * 100.0 / storage.totalBytes());
      out.append("저장공간: 전체 ").append(size(storage.totalBytes())).append(" · 남은 공간 ")
          .append(size(storage.freeBytes())).append(" (").append(percent).append("%)\n");
    }
    if (battery != null && battery.percent() >= 0) {
      out.append("배터리: ").append(battery.percent()).append("% · ").append(battery.charging() ? "충전 중" : "충전 중 아님");
      if (battery.health() != null && !battery.health().isEmpty()) out.append(" · 상태 ").append(safeLabel(battery.health()));
      out.append('\n');
    }
    if (media == null) {
      out.append("사진·동영상: 권한을 허용하지 않아 건너뜀\n");
    } else {
      List<Media> images = new ArrayList<>(), videos = new ArrayList<>(), bigVideos = new ArrayList<>(),
          bigImages = new ArrayList<>(), screenshots = new ArrayList<>(), oldShots = new ArrayList<>(), downloads = new ArrayList<>();
      for (Media m : media) {
        (m.kind() == Kind.VIDEO ? videos : images).add(m);
        if (bigVideo(m)) bigVideos.add(m);
        if (bigImage(m)) bigImages.add(m);
        if (m.screenshot()) screenshots.add(m);
        if (oldScreenshot(m, nowMillis)) oldShots.add(m);
        if (m.download()) downloads.add(m);
      }
      line(out, "전체 사진", Total.of(images));
      line(out, "전체 동영상", Total.of(videos));
      line(out, "큰 동영상(100MB 이상)", Total.of(bigVideos));
      line(out, "큰 사진(10MB 이상)", Total.of(bigImages));
      line(out, "스크린샷", Total.of(screenshots));
      line(out, "오래된 스크린샷(" + OLD_SCREENSHOT_DAYS + "일 이상)", Total.of(oldShots));
      line(out, "다운로드 폴더의 사진·동영상", Total.of(downloads));
    }
    out.append("설치 앱(홈 화면 아이콘 있는 앱 ").append(apps.size()).append("개): ").append(names(apps)).append('\n');
    if (stale == null) out.append("30일 이상 안 쓴 앱: 사용 기록 권한을 허용하지 않아 건너뜀\n");
    else out.append("30일 이상 안 쓴 앱(").append(stale.size()).append("개): ").append(stale.isEmpty() ? "없음" : names(stale)).append('\n');
    return out.toString().strip();
  }

  private static void line(StringBuilder out, String label, Total total) {
    out.append(label).append(": ").append(total.count()).append("개 · 합계 ").append(size(total.bytes())).append('\n');
  }

  private static String names(List<App> apps) {
    List<String> names = new ArrayList<>();
    for (App app : apps) {
      String name = safeLabel(app.label());
      if (!name.isEmpty() && !names.contains(name)) names.add(name);
    }
    names.sort(String::compareTo);
    if (names.size() <= MAX_APP_NAMES) return String.join(", ", names);
    return String.join(", ", names.subList(0, MAX_APP_NAMES)) + " 외 " + (names.size() - MAX_APP_NAMES) + "개";
  }
}
