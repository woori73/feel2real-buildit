package kr.co.feel2real.codi;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 말로 앱 찾아 켜기: 원장이 말한 앱 이름(「배달앱」「은행 앱」「카카오맵」)을 이 휴대폰의 실행 앱 이름과 맞춘다.
 *
 * <p>설치된 앱 목록은 기기 안에서만 쓴다. 서버·Claude 로는 원장이 말한 이름만 가고, 목록·패키지 이름은 보내지 않는다. Android 의존이 없는
 * 순수 Java 라 JUnit 으로 시험한다(minSdk 24 라 String.strip 등은 쓰지 않는다).
 *
 * <p>순서: (1) 이름·별명이 앱 이름과 같으면 그 앱, (2) 「배달」「은행」 같은 종류 낱말이면 그 종류 앱, (3) 앱 이름에 말한 이름이 들어 있으면 그 앱.
 * 1개면 바로 열고, 여러 개면 후보(최대 {@link #MAX_CANDIDATES}개)를 고르게 하고, 없으면 못 찾았다고 알린다.
 */
final class AppMatcher {
  static final int MAX_CANDIDATES = 6;

  /** 실행 화면이 있는 앱 하나. key 는 기기 안에서만 쓰는 패키지 이름. */
  static final class App {
    final String label;
    final String key;

    App(String label, String key) {
      this.label = label == null ? "" : label;
      this.key = key == null ? "" : key;
    }
  }

  enum Kind { OPEN, CHOOSE, NONE }

  static final class Result {
    final Kind kind;
    final List<App> apps;

    Result(Kind kind, List<App> apps) {
      this.kind = kind;
      this.apps = Collections.unmodifiableList(apps);
    }
  }

  /** 흔한 줄임말·한글/영문 이름. 값 중 하나라도 앱 이름과 같으면 맞는 앱이다(모두 정규화한 꼴). */
  private static final Map<String, List<String>> ALIASES = new HashMap<>();
  /** 이 휴대폰에 없을 때 Play 스토어 상세 화면으로 보낼 수 있는 잘 알려진 앱(정규화한 이름 → 패키지). 없으면 스토어 검색. */
  private static final Map<String, String> STORE = new HashMap<>();
  /** 종류 낱말 → 앱 이름에 들어 있으면 그 종류로 보는 낱말. */
  private static final Map<String, List<String>> CATEGORIES = new LinkedHashMap<>();

  static {
    store("com.sampleapp", "배달의민족", "배민");
    store("com.coupang.mobile.eats", "쿠팡이츠");
    store("com.fineapp.yogiyo", "요기요");
    store("com.kakao.talk", "카카오톡", "카톡");
    store("net.daum.android.map", "카카오맵", "카맵", "카카오지도");
    store("com.nhn.android.nmap", "네이버지도", "네이버맵");
    store("com.kakaobank.channel", "카카오뱅크", "카뱅");
    store("viva.republica.toss", "토스");
    store("com.kbstar.kbbank", "kb스타뱅킹", "국민은행");
    store("com.kakao.taxi", "카카오t", "카카오택시", "카택");
    store("com.skt.tmap.ku", "티맵", "tmap");
    store("com.coupang.mobile", "쿠팡");
    store("com.towneers.www", "당근", "당근마켓");
    store("com.google.android.youtube", "유튜브", "youtube");
    store("com.instagram.android", "인스타그램", "인스타", "instagram");
    store("com.netflix.mediaclient", "넷플릭스", "netflix");
    alias("배민", "배달의민족");
    alias("카톡", "카카오톡", "kakaotalk");
    alias("카카오톡", "kakaotalk");
    alias("카맵", "카카오맵", "kakaomap");
    alias("카카오맵", "kakaomap", "카카오지도");
    alias("카카오지도", "카카오맵");
    alias("네이버지도", "naver지도", "navermap", "네이버맵");
    alias("네이버맵", "네이버지도", "naver지도");
    alias("카뱅", "카카오뱅크", "kakaobank");
    alias("카카오택시", "카카오t", "kakaot");
    alias("카택", "카카오t", "kakaot");
    alias("국민은행", "kb스타뱅킹", "kb국민은행", "kb국민은행스타뱅킹");
    alias("신한은행", "신한sol뱅크", "신한sol", "sol뱅크");
    alias("우리은행", "우리won뱅킹", "우리은행원뱅킹");
    alias("하나은행", "하나원큐", "하나1q");
    alias("농협", "nh스마트뱅킹", "nh올원뱅크");
    alias("농협은행", "nh스마트뱅킹", "nh올원뱅크");
    alias("기업은행", "i-one뱅크", "ione뱅크", "ibk기업은행");
    alias("토스", "toss");
    alias("유튜브", "youtube");
    alias("유튜브뮤직", "youtubemusic");
    alias("인스타", "instagram", "인스타그램");
    alias("인스타그램", "instagram");
    alias("페북", "facebook", "페이스북");
    alias("페이스북", "facebook");
    alias("크롬", "chrome");
    alias("지메일", "gmail");
    alias("구글", "google");
    alias("구글지도", "googlemaps", "지도", "maps");
    alias("구글맵", "googlemaps", "maps");
    alias("넷플릭스", "netflix");
    alias("쿠팡", "coupang");
    alias("당근", "당근마켓");
    alias("당근마켓", "당근");
    alias("티맵", "tmap");
    alias("스포티파이", "spotify");
    alias("줌", "zoom", "zoomworkplace");
    alias("달력", "캘린더", "calendar");
    alias("캘린더", "calendar", "달력");
    alias("문자", "메시지", "messages");
    alias("메세지", "메시지", "messages");
    alias("사진", "갤러리", "gallery", "photos", "구글포토");
    alias("갤러리", "gallery", "photos");
    alias("카메라", "camera");
    alias("설정", "settings");
    alias("계산기", "calculator");
    alias("시계", "clock", "알람");
    alias("알람", "시계", "clock");
    alias("전화", "phone");
    alias("연락처", "contacts");
    alias("플레이스토어", "playstore", "play스토어", "googleplay스토어");
    alias("갤럭시스토어", "galaxystore");

    category("배달", "배달의민족", "쿠팡이츠", "요기요", "땡겨요", "배달특급", "위메프오", "배달");
    category("은행", "은행", "뱅크", "뱅킹", "bank", "토스", "toss", "원큐", "1q", "새마을", "신협", "우체국", "농협");
    category("뱅킹", "은행", "뱅크", "뱅킹", "bank", "토스", "toss", "원큐", "1q", "새마을", "신협", "우체국", "농협");
    category("지도", "지도", "맵", "map", "티맵", "tmap");
    category("길찾기", "지도", "맵", "map", "티맵", "tmap");
    category("내비", "티맵", "tmap", "내비", "navi", "카카오내비", "아틀란");
    category("택시", "택시", "카카오t", "kakaot", "우티", "uber", "타다", "아이엠");
    category("쇼핑", "쿠팡", "coupang", "11번가", "g마켓", "gmarket", "옥션", "auction", "ssg", "무신사", "지그재그", "에이블리", "쇼핑", "마켓컬리", "컬리", "오늘의집", "알리", "테무", "temu");
    category("음악", "멜론", "melon", "지니", "genie", "플로", "flo", "벅스", "bugs", "spotify", "스포티파이", "youtubemusic", "유튜브뮤직", "바이브", "vibe", "음악", "music");
    category("메신저", "카카오톡", "kakaotalk", "라인", "line", "텔레그램", "telegram", "whatsapp", "메신저", "messenger");
    category("결제", "페이", "pay", "토스", "toss");
    category("증권", "증권", "주식", "투자", "키움", "미래에셋", "삼성증권", "nh투자", "토스증권");
    category("주식", "증권", "주식", "투자", "키움", "미래에셋", "토스증권");
    category("영상", "youtube", "유튜브", "넷플릭스", "netflix", "티빙", "tving", "웨이브", "wavve", "쿠팡플레이", "디즈니", "disney", "왓챠", "watcha");
    category("동영상", "youtube", "유튜브", "넷플릭스", "netflix", "티빙", "tving", "웨이브", "wavve", "쿠팡플레이", "디즈니", "disney", "왓챠", "watcha");
  }

  private AppMatcher() {}

  private static void alias(String spoken, String... names) {
    ALIASES.put(normalize(spoken), Arrays.asList(names));
  }

  private static void store(String pkg, String... names) {
    for (String name : names) STORE.put(normalize(name), pkg);
  }

  private static void category(String word, String... keywords) {
    CATEGORIES.put(word, Arrays.asList(keywords));
  }

  /** 소문자·NFC, 띄어쓰기와 문장부호 제거. 한글·영문·숫자만 남긴다. */
  static String normalize(String text) {
    if (text == null) return "";
    String nfc = Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    StringBuilder out = new StringBuilder(nfc.length());
    for (int i = 0; i < nfc.length(); i++) {
      char c = nfc.charAt(i);
      if (Character.isLetterOrDigit(c)) out.append(c);
    }
    return out.toString();
  }

  private static final String[] REQUEST_ENDINGS = {
    "실행해주세요", "실행해줘", "실행해", "실행", "켜주세요", "켜줄래", "켜줘", "켜봐", "켜", "열어주세요", "열어줄래", "열어줘", "열어봐", "열어",
    "열기", "띄워줘", "띄워", "틀어줘", "틀어", "좀", "을", "를", "애플리케이션", "어플리케이션", "어플", "앱"
  };

  /** 「카카오맵 좀 켜 줘」→「카카오맵」, 「배달앱」→「배달」. 요청 낱말과 조사·「앱」을 끝에서 떼어 낸다(두 글자 미만은 남긴다). */
  static String spokenName(String spoken) {
    String name = normalize(spoken);
    boolean changed = true;
    while (changed) {
      changed = false;
      for (String ending : REQUEST_ENDINGS) {
        if (name.endsWith(ending) && name.length() - ending.length() >= 1) {
          String rest = name.substring(0, name.length() - ending.length());
          // 「을」「를」은 남는 이름이 두 글자 이상일 때만 뗀다(「마을」 같은 이름 보호).
          if (ending.length() == 1 && rest.length() < 2) continue;
          name = rest;
          changed = true;
          break;
        }
      }
    }
    return name;
  }

  /** 원장이 말한 이름으로 이 휴대폰의 앱을 찾는다. */
  static Result match(String spoken, List<App> installed) {
    String raw = normalize(spoken);
    String name = spokenName(spoken);
    if (name.isEmpty() || installed == null || installed.isEmpty()) return new Result(Kind.NONE, new ArrayList<>());

    // (1) 이름·별명과 앱 이름이 같다.
    List<String> exactNames = new ArrayList<>();
    exactNames.add(raw);
    exactNames.add(name);
    for (String key : new String[] {raw, name}) {
      List<String> aliases = ALIASES.get(key);
      if (aliases != null) for (String alias : aliases) exactNames.add(normalize(alias));
    }
    List<App> found = filter(installed, app -> exactNames.contains(normalize(app.label)));
    if (!found.isEmpty()) return result(found);

    // (2) 종류 낱말(배달·은행·지도 …).
    List<String> keywords = CATEGORIES.get(name);
    if (keywords != null) {
      found = filter(installed, app -> containsAny(normalize(app.label), keywords));
      return result(found);
    }

    // (3) 앱 이름에 말한 이름(또는 별명)이 들어 있다. 한 글자는 너무 넓어 쓰지 않는다.
    List<String> parts = new ArrayList<>();
    for (String candidate : exactNames) if (candidate.length() >= 2 && !parts.contains(candidate)) parts.add(candidate);
    found = filter(installed, app -> containsAny(normalize(app.label), parts));
    return result(found);
  }

  /** 못 찾았을 때 원장에게 보일 한 줄. */
  static String notFound(String spoken) {
    String shown = spoken == null ? "" : spoken.trim();
    if (shown.length() > 40) shown = shown.substring(0, 40);
    return "「" + shown + "」 앱을 이 휴대폰에서 찾지 못했어요. 앱 이름을 조금 다르게 말해 주세요.";
  }

  /** 이 휴대폰에 없는 앱의 설치 화면 주소. market 이 먼저, 안 열리면 web. 자동 설치는 하지 않는다(원장이 스토어에서 누른다). */
  static final class Store {
    final String market;
    final String web;

    Store(String market, String web) {
      this.market = market;
      this.web = web;
    }
  }

  /** 알려진 앱이면 상세 화면(details?id=), 아니면 말한 이름(종류 낱말이면 「○○ 앱」)으로 스토어 검색. 이름이 비면 null. */
  static Store store(String spoken) {
    String name = spokenName(spoken);
    if (name.isEmpty()) return null;
    String pkg = STORE.get(name);
    if (pkg == null) pkg = STORE.get(normalize(spoken));
    if (pkg != null)
      return new Store("market://details?id=" + pkg, "https://play.google.com/store/apps/details?id=" + pkg);
    String query = CATEGORIES.containsKey(name) ? name + " 앱" : name;
    String q = encode(query);
    return new Store("market://search?q=" + q + "&c=apps", "https://play.google.com/store/search?q=" + q + "&c=apps");
  }

  private static String encode(String text) {
    try {
      return URLEncoder.encode(text, "UTF-8").replace("+", "%20");
    } catch (UnsupportedEncodingException impossible) {
      return "";
    }
  }

  /** 열었을 때 원장에게 보일 한 줄. */
  static String opened(String label) {
    return label + " 열었습니다.";
  }

  private interface Test {
    boolean ok(App app);
  }

  private static List<App> filter(List<App> installed, Test test) {
    List<App> out = new ArrayList<>();
    List<String> seen = new ArrayList<>();
    for (App app : installed) {
      if (app == null || app.key.isEmpty() || seen.contains(app.key)) continue;
      if (test.ok(app)) {
        out.add(app);
        seen.add(app.key);
      }
    }
    return out;
  }

  private static boolean containsAny(String label, List<String> parts) {
    if (label.isEmpty()) return false;
    for (String part : parts) {
      String p = normalize(part);
      if (!p.isEmpty() && label.contains(p)) return true;
    }
    return false;
  }

  private static Result result(List<App> found) {
    if (found.isEmpty()) return new Result(Kind.NONE, found);
    if (found.size() == 1) return new Result(Kind.OPEN, found);
    List<App> sorted = new ArrayList<>(found);
    Collections.sort(sorted, (a, b) -> a.label.compareTo(b.label));
    return new Result(Kind.CHOOSE, sorted.size() > MAX_CANDIDATES ? sorted.subList(0, MAX_CANDIDATES) : sorted);
  }
}
