package kr.co.feel2real.codi;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 「주제별 앱 서랍」 분류 규칙(안드로이드 의존 없음). 원장 2026-12-18: 홈 화면 앱을 손으로 끌어 정리하면 느리고,
 * 앱 자리가 날마다 조금씩 바뀐다. 코디가 설치된 앱을 주제별로 나눠 늘 같은 순서로 보여 준다(삼성 홈 화면은 건드리지 않는다).
 *
 * 순서: ① 사용자가 옮긴 주제(override) ② 패키지 이름 규칙 ③ 앱 이름 낱말 ④ 앱이 스스로 밝힌 분류(ApplicationInfo.category) ⑤ 기타.
 */
final class AppTopics {
  static final String AI = "AI 비서";
  static final String WORK = "업무·학원";
  static final String CHAT = "연락·메신저";
  static final String MONEY = "금융";
  static final String SHOP = "쇼핑";
  static final String MEDIA = "사진·영상";
  static final String MAP = "지도·교통";
  static final String LIFE = "생활";
  static final String GAME = "게임";
  static final String TOOLS = "설정·도구";
  static final String ETC = "기타";

  /** 화면에 보이는 주제 순서(고정). */
  static final List<String> ORDER = List.of(AI, WORK, CHAT, MONEY, SHOP, MEDIA, MAP, LIFE, GAME, TOOLS, ETC);

  static final String CODI = "kr.co.feel2real.codi";

  /** ApplicationInfo.CATEGORY_* 값(API 26+). 안드로이드 없이 시험하려고 숫자로 둔다. */
  static final int CATEGORY_UNDEFINED = -1, CATEGORY_GAME = 0, CATEGORY_AUDIO = 1, CATEGORY_VIDEO = 2,
      CATEGORY_IMAGE = 3, CATEGORY_SOCIAL = 4, CATEGORY_NEWS = 5, CATEGORY_MAPS = 6, CATEGORY_PRODUCTIVITY = 7;

  /** AI 비서 안의 순서: 코디가 맨 앞, 그다음 이 목록 순서, 나머지는 이름순. */
  static final List<String> AI_ORDER = List.of(
      CODI,
      "com.anthropic.claude",
      "com.openai.chatgpt",
      "com.google.android.apps.bard",
      "com.samsung.android.bixby.agent",
      "com.naver.nozzle",
      "com.skt.nugu.apps.adot",
      "ai.perplexity.app.android",
      "ai.x.grok",
      "com.facebook.stella",
      "com.facebook.aura",
      "com.naver.nep",
      "com.pickle.client",
      "com.microsoft.copilot",
      "com.deepseek.chat");

  /** 한 앱(런처 아이콘 하나). activity 는 같은 앱의 아이콘이 여럿일 때 구분용. */
  static final class App {
    final String pkg;
    final String activity;
    final String label;
    final int category;

    App(String pkg, String activity, String label, int category) {
      this.pkg = pkg == null ? "" : pkg;
      this.activity = activity == null ? "" : activity;
      this.label = label == null ? "" : label;
      this.category = category;
    }
  }

  /** 패키지 이름이 이 값으로 시작하면 그 주제. 위에서부터 먼저 맞는 것. */
  private static final String[][] PREFIX = {
      // AI 비서
      {CODI, AI}, {"com.anthropic.", AI}, {"com.openai.", AI}, {"com.google.android.apps.bard", AI},
      {"com.samsung.android.bixby.agent", AI}, {"com.naver.nozzle", AI}, {"com.naver.clova", AI},
      {"com.skt.nugu", AI}, {"ai.perplexity.", AI}, {"ai.x.grok", AI}, {"com.facebook.stella", AI},
      {"com.microsoft.copilot", AI}, {"com.deepseek.", AI}, {"ai.mistral.", AI}, {"com.wrtn.", AI},
      {"com.facebook.aura", AI}, {"com.naver.nep", AI}, {"com.pickle.client", AI},
      // 금융(카카오·네이버·삼성 묶음보다 먼저)
      {"com.kakaobank.", MONEY}, {"com.kakaopay.", MONEY}, {"com.kakao.pay", MONEY}, {"viva.republica.toss", MONEY},
      {"com.naverfin.", MONEY}, {"com.nhn.android.pay", MONEY}, {"com.samsung.android.spay", MONEY},
      {"com.samsung.android.samsungpay", MONEY}, {"com.kbstar.", MONEY}, {"com.kbcard.", MONEY},
      {"com.shinhan.", MONEY}, {"com.shcard.", MONEY}, {"com.wooribank.", MONEY}, {"com.wooricard.", MONEY},
      {"com.hanabank.", MONEY}, {"com.hanaskcard.", MONEY}, {"nh.smart", MONEY}, {"com.nonghyup.", MONEY},
      {"com.ibk.", MONEY}, {"com.epost.psf", MONEY}, {"kr.co.citibank", MONEY}, {"com.scbank.", MONEY},
      {"com.kbankwith.", MONEY}, {"kvp.jjy.MispAndroid320", MONEY}, {"com.hyundaicard.", MONEY},
      {"kr.co.samsungcard.", MONEY}, {"com.samsungcard.", MONEY},
      {"com.miraeasset.", MONEY}, {"com.samsungpop.", MONEY}, {"com.kiwoom.", MONEY}, {"com.truefriend.", MONEY},
      {"com.nhqv.", MONEY}, {"com.bankpay.", MONEY}, {"com.paybooc.", MONEY}, {"kr.co.nicevan", MONEY},
      {"com.banksalad.", MONEY}, {"com.payco.", MONEY}, {"com.nhnent.payapp", MONEY},
      // 지도·교통
      {"com.kakao.taxi", MAP}, {"com.kakaomobility.", MAP}, {"net.daum.android.map", MAP}, {"com.nhn.android.nmap", MAP},
      {"com.skt.tmap", MAP}, {"com.skt.skaf.l001mtm091", MAP}, {"com.google.android.apps.maps", MAP},
      {"com.korail.", MAP}, {"com.lotte.lpay", MONEY}, {"kr.co.srail.", MAP}, {"com.kakao.metro", MAP},
      {"teamDoppelGanger.SmarterSubway", MAP}, {"com.uber.", MAP}, {"com.ubercab", MAP}, {"kr.co.tmoney.", MAP},
      // 연락·메신저
      {"com.kakao.talk", CHAT}, {"jp.naver.line.", CHAT}, {"com.whatsapp", CHAT}, {"org.telegram.", CHAT},
      {"com.facebook.orca", CHAT}, {"com.instagram.", CHAT}, {"com.facebook.katana", CHAT}, {"com.twitter.", CHAT},
      {"com.discord", CHAT}, {"com.samsung.android.messaging", CHAT}, {"com.google.android.apps.messaging", CHAT},
      {"com.samsung.android.dialer", CHAT}, {"com.samsung.android.app.contacts", CHAT},
      {"com.google.android.dialer", CHAT}, {"com.google.android.contacts", CHAT}, {"com.android.contacts", CHAT},
      {"com.nhn.android.band", CHAT}, {"com.google.android.gm", CHAT}, {"com.nhn.android.mail", CHAT},
      {"com.samsung.android.email", CHAT}, {"com.microsoft.office.outlook", CHAT}, {"us.zoom.", CHAT},
      {"com.google.android.apps.meetings", CHAT}, {"com.threads", CHAT},
      // 업무·학원
      {"com.google.android.apps.docs", WORK}, {"com.google.android.calendar", WORK},
      {"com.samsung.android.calendar", WORK}, {"com.samsung.android.app.notes", WORK},
      {"com.google.android.keep", WORK}, {"com.microsoft.office.", WORK}, {"com.microsoft.teams", WORK},
      {"com.microsoft.skydrive", WORK}, {"com.hancom.", WORK}, {"com.slack", WORK}, {"notion.id", WORK},
      {"com.Slack", WORK}, {"com.dropbox.", WORK}, {"com.adobe.reader", WORK}, {"com.naver.works", WORK},
      {"com.nhn.android.ndrive", WORK}, {"com.nhn.android.memo", WORK}, {"com.evernote", WORK},
      {"com.trello", WORK}, {"com.google.android.apps.classroom", WORK}, {"com.kakao.work", WORK},
      {"com.google.android.apps.tasks", WORK}, {"com.samsung.android.app.reminder", WORK},
      {"com.sec.android.app.myfiles", WORK}, {"com.google.android.apps.nbu.files", WORK},
      // 쇼핑
      {"com.coupang.mobile.eats", LIFE}, {"com.coupang.mobile.play", MEDIA}, {"com.coupang.mobile", SHOP}, {"com.coupang.", SHOP}, {"com.elevenst", SHOP}, {"com.ebay.kr.gmarket", SHOP},
      {"com.ebay.kr.auction", SHOP}, {"com.ssg.", SHOP}, {"kr.co.ssg", SHOP}, {"com.lotte.", SHOP},
      {"com.interpark.", SHOP}, {"com.tmon", SHOP}, {"com.wemakeprice", SHOP}, {"com.musinsa.", SHOP},
      {"com.kurly.", SHOP}, {"com.dbs.kurly", SHOP}, {"com.oliveyoung", SHOP}, {"kr.co.daangn", LIFE},
      {"com.alibaba.aliexpresshd", SHOP}, {"com.einnovation.temu", SHOP}, {"com.amazon.mShop", SHOP},
      {"com.nhn.android.shopping", SHOP}, {"com.emart.", SHOP}, {"com.cjolive", SHOP}, {"kr.co.gsretail", SHOP},
      {"com.ably.", SHOP}, {"com.zigzag.", SHOP}, {"kr.co.zigzag", SHOP}, {"com.croquis.zigzag", SHOP},
      // 생활(배달·당근·날씨·건강)
      {"com.sampleapp", LIFE}, {"com.baemin", LIFE}, {"com.woowahan.", LIFE}, {"com.fineapp.yogiyo", LIFE},
      {"com.yanolja.", LIFE}, {"com.cultsotry.yanolja", LIFE},
      {"kr.goodchoice.", LIFE}, {"com.sec.android.daemonapp", LIFE}, {"com.samsung.android.weather", LIFE},
      {"com.sec.android.app.shealth", LIFE}, {"com.google.android.googlequicksearchbox", LIFE},
      {"com.nhn.android.search", LIFE}, {"net.daum.android.daum", LIFE}, {"com.android.chrome", LIFE},
      {"com.sec.android.app.sbrowser", LIFE}, {"com.samsung.android.app.watchmanager", LIFE},
      {"com.samsung.android.oneconnect", LIFE}, {"com.lgeha.nuts", LIFE}, {"com.nhn.android.webtoon", LIFE},
      {"com.kakao.page", LIFE}, {"com.google.android.apps.healthdata", LIFE},
      {"kr.go.", LIFE}, {"kr.or.", LIFE},
      // 사진·영상(음악 포함)
      {"com.google.android.youtube", MEDIA}, {"com.google.android.apps.youtube.music", MEDIA},
      {"com.netflix.", MEDIA}, {"com.sec.android.gallery3d", MEDIA}, {"com.sec.android.app.camera", MEDIA},
      {"com.google.android.apps.photos", MEDIA}, {"com.google.android.GoogleCamera", MEDIA},
      {"com.samsung.android.video", MEDIA}, {"com.samsung.app.newtrim", MEDIA}, {"com.iloen.melon", MEDIA},
      {"com.spotify.", MEDIA}, {"com.disney.", MEDIA}, {"net.cj.cjhv.gs.tving", MEDIA}, {"kr.co.captv.pooqV2", MEDIA},
      {"com.zhiliaoapp.musically", MEDIA}, {"com.ss.android.ugc.trill", MEDIA},
      {"com.nhn.android.naverplayer", MEDIA}, {"com.naver.vapp", MEDIA}, {"com.ktmusic.", MEDIA},
      {"com.sktelecom.flomusic", MEDIA}, {"com.nhn.android.vibe", MEDIA}, {"com.nhn.android.blog", LIFE},
      {"tv.twitch.", MEDIA}, {"com.lemon.lvoverseas", MEDIA}, {"com.snowcorp.", MEDIA}, {"com.linecorp.b612", MEDIA},
      // 게임
      {"com.supercell.", GAME}, {"com.nexon.", GAME}, {"com.netmarble.", GAME}, {"com.ncsoft.", GAME},
      {"com.kakaogames.", GAME}, {"com.devsisters.", GAME}, {"com.king.", GAME}, {"com.mojang.", GAME},
      {"com.roblox.", GAME}, {"com.samsung.android.game.", GAME}, {"com.google.android.play.games", GAME},
      // 설정·도구
      {"com.android.settings", TOOLS}, {"com.android.vending", TOOLS}, {"com.sec.android.app.samsungapps", TOOLS},
      {"com.sec.android.app.clockpackage", TOOLS}, {"com.google.android.deskclock", TOOLS},
      {"com.sec.android.app.popupcalculator", TOOLS}, {"com.google.android.calculator", TOOLS},
      {"com.samsung.android.lool", TOOLS}, {"com.samsung.android.voc", TOOLS}, {"com.sec.android.app.voicenote", TOOLS},
      {"com.samsung.android.app.smartcapture", TOOLS}, {"com.samsung.android.app.tips", TOOLS},
      {"com.samsung.android.scloud", TOOLS}, {"com.sec.android.easyMover", TOOLS}, {"com.samsung.android.fmm", TOOLS},
      {"com.google.android.apps.translate", TOOLS}, {"com.naver.labs.translator", TOOLS},
      {"com.google.android.apps.authenticator2", TOOLS}, {"com.samsung.android.app.galaxyfinder", TOOLS},
      {"com.google.android.gms", TOOLS}, {"com.samsung.android.kidsinstaller", TOOLS},
      {"com.samsung.android.forest", TOOLS}, {"com.samsung.android.app.spage", TOOLS},
      {"com.sec.android.app.kidshome", TOOLS}, {"com.google.android.apps.wellbeing", TOOLS},
      {"com.samsung.android.app.routines", TOOLS}, {"com.samsung.android.bixby.", TOOLS},
      // 네이버·카카오 나머지(구체적 규칙 뒤)
      {"com.nhn.android.", LIFE}, {"com.naver.", LIFE}, {"com.kakao.", LIFE}, {"net.daum.", LIFE},
  };

  /** 패키지 이름 안의 낱말(점·밑줄로 나눈 조각에 들어 있으면). 위에서부터 먼저 맞는 것. */
  private static final String[][] PKG_WORD = {
      {"bank", MONEY}, {"card", MONEY}, {"stock", MONEY}, {"securities", MONEY}, {"invest", MONEY},
      {"finance", MONEY}, {"insurance", MONEY}, {"wallet", MONEY}, {"pay", MONEY},
      {"game", GAME}, {"camera", MEDIA}, {"gallery", MEDIA}, {"photo", MEDIA}, {"video", MEDIA}, {"music", MEDIA},
      {"navi", MAP}, {"subway", MAP}, {"transit", MAP}, {"taxi", MAP}, {"map", MAP},
      {"shop", SHOP}, {"mall", SHOP},
      {"messenger", CHAT}, {"chat", CHAT}, {"mail", CHAT},
      {"calendar", WORK}, {"office", WORK}, {"memo", WORK}, {"note", WORK}, {"academy", WORK},
      {"settings", TOOLS}, {"calculator", TOOLS}, {"clock", TOOLS}, {"launcher", TOOLS},
  };

  /** 앱 이름 안의 낱말(한국 은행·카드 앱처럼 패키지 이름이 제각각일 때). */
  private static final String[][] LABEL_WORD = {
      {"클로바", AI}, {"에이닷", AI}, {"Gemini", AI}, {"제미나이", AI}, {"빅스비", AI},
      {"은행", MONEY}, {"뱅크", MONEY}, {"뱅킹", MONEY}, {"카드", MONEY}, {"증권", MONEY}, {"페이", MONEY},
      {"보험", MONEY}, {"Bank", MONEY},
      {"지도", MAP}, {"내비", MAP}, {"버스", MAP}, {"지하철", MAP}, {"택시", MAP}, {"기차", MAP},
      {"카메라", MEDIA}, {"갤러리", MEDIA}, {"사진", MEDIA}, {"동영상", MEDIA}, {"음악", MEDIA},
      {"쇼핑", SHOP}, {"마트", SHOP},
      {"메시지", CHAT}, {"메일", CHAT}, {"전화", CHAT}, {"연락처", CHAT},
      {"학원", WORK}, {"캘린더", WORK}, {"메모", WORK}, {"노트", WORK}, {"문서", WORK}, {"내 파일", WORK},
      {"설정", TOOLS}, {"계산기", TOOLS}, {"시계", TOOLS}, {"게임", GAME},
  };

  private AppTopics() {}

  /** 한 앱의 처음 분류(사용자가 옮기기 전). */
  static String classify(String pkg, String label, int category) {
    String p = pkg == null ? "" : pkg;
    for (String[] rule : PREFIX) if (p.startsWith(rule[0])) return rule[1];
    String[] parts = p.toLowerCase(Locale.ROOT).split("[._]");
    for (String[] rule : PKG_WORD) for (String part : parts) if (part.contains(rule[0])) return rule[1];
    String l = label == null ? "" : label;
    for (String[] rule : LABEL_WORD) if (l.contains(rule[0])) return rule[1];
    return byCategory(category);
  }

  /** 사용자가 옮긴 주제가 있으면 그것(목록에 있는 주제만), 없으면 처음 분류. */
  static String topicOf(App app, Map<String, String> overrides) {
    String moved = overrides == null ? null : overrides.get(app.pkg);
    if (moved != null && ORDER.contains(moved)) return moved;
    return classify(app.pkg, app.label, app.category);
  }

  /** 주제 순서대로, 빈 주제는 빼고 묶는다. 주제 안은 이름순(한국어), AI 비서는 코디가 맨 앞. */
  static Map<String, List<App>> arrange(List<App> apps, Map<String, String> overrides) {
    Map<String, List<App>> grouped = new LinkedHashMap<>();
    for (String topic : ORDER) grouped.put(topic, new ArrayList<>());
    if (apps != null) for (App app : apps) grouped.get(topicOf(app, overrides)).add(app);
    Collator collator = Collator.getInstance(Locale.KOREAN);
    Comparator<App> byLabel = (a, b) -> {
      int c = collator.compare(a.label, b.label);
      return c != 0 ? c : (a.pkg + "/" + a.activity).compareTo(b.pkg + "/" + b.activity);
    };
    Comparator<App> aiFirst = Comparator.comparingInt(AppTopics::aiRank).thenComparing(byLabel);
    Map<String, List<App>> out = new LinkedHashMap<>();
    for (Map.Entry<String, List<App>> e : grouped.entrySet()) {
      if (e.getValue().isEmpty()) continue;
      e.getValue().sort(AI.equals(e.getKey()) ? aiFirst : byLabel);
      out.put(e.getKey(), e.getValue());
    }
    return out;
  }

  private static int aiRank(App app) {
    int i = AI_ORDER.indexOf(app.pkg);
    return i < 0 ? AI_ORDER.size() : i;
  }


  private static String byCategory(int category) {
    switch (category) {
      case CATEGORY_GAME: return GAME;
      case CATEGORY_AUDIO:
      case CATEGORY_VIDEO:
      case CATEGORY_IMAGE: return MEDIA;
      case CATEGORY_SOCIAL: return CHAT;
      case CATEGORY_NEWS: return LIFE;
      case CATEGORY_MAPS: return MAP;
      case CATEGORY_PRODUCTIVITY: return WORK;
      default: return ETC;
    }
  }

  /** 사용자 옮김 저장 형식: 한 줄에 「패키지\t주제」. 알 수 없는 주제·깨진 줄은 버린다. */
  static Map<String, String> parseOverrides(String raw) {
    Map<String, String> out = new LinkedHashMap<>();
    if (raw == null || raw.isEmpty()) return out;
    for (String line : raw.split("\n")) {
      String[] kv = line.split("\t", -1);
      if (kv.length == 2 && !kv[0].isEmpty() && ORDER.contains(kv[1])) out.put(kv[0], kv[1]);
    }
    return out;
  }

  static String formatOverrides(Map<String, String> overrides) {
    StringBuilder sb = new StringBuilder();
    for (Map.Entry<String, String> e : overrides.entrySet()) {
      if (!ORDER.contains(e.getValue()) || e.getKey().isEmpty()) continue;
      if (sb.length() > 0) sb.append('\n');
      sb.append(e.getKey()).append('\t').append(e.getValue());
    }
    return sb.toString();
  }

  /** 원장님이 직접 옮긴 앱 표시(코디 손이 그 앱을 다른 주제로 옮기지 않게, 원장 2026-12-19). */
  static final String USER_MOVED = "직접 옮김";

  /** 사람이 직접 옮긴 앱인가: 옮긴 기록이 있고, 코디 손이 옮긴 것이 아니다. */
  static boolean userMoved(String pkg, Map<String, String> overrides, Set<String> byCodi) {
    if (pkg == null || overrides == null || !overrides.containsKey(pkg)) return false;
    return byCodi == null || !byCodi.contains(pkg);
  }

  /** 앱 칸의 읽기 글(코디 손이 읽음): 직접 옮긴 앱이면 표시를 붙인다. */
  static String cellDescription(String label, boolean userMoved) {
    String name = label == null ? "" : label;
    return userMoved ? name + ", " + USER_MOVED : name;
  }

  /** 코디 손이 옮긴 앱 목록 저장 형식: 한 줄에 패키지 하나. */
  static Set<String> parsePackages(String raw) {
    Set<String> out = new java.util.LinkedHashSet<>();
    if (raw == null || raw.isEmpty()) return out;
    for (String line : raw.split("\n")) if (!line.isBlank()) out.add(line.strip());
    return out;
  }

  static String formatPackages(Set<String> packages) {
    return packages == null ? "" : String.join("\n", packages);
  }
}
