package kr.co.feel2real.codi;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 시험 감시 모드(원장 2026-12-19 「시험 감시 모드 만들기」)의 순수 계산. 코디 앱이 주변 와이파이·블루투스 신호를 읽어 종류만 가리고,
 * 이름(SSID)·주소(MAC)는 밖으로 내보내지 않는다(docs/exam-security/LIMITS.md L9). 같은 신호인지는 감시를 켤 때마다 새로 정한 소금을
 * 섞은 짧은 해시로만 비교한다.
 */
final class ExamWatch {
  private ExamWatch() {}

  /** 스마트안경 블루투스 회사 ID(banrays 공개 코드: Meta 0x01AB·0x058E, Luxottica 0x0D53). */
  static final Set<Integer> GLASSES_COMPANIES = new HashSet<>(Arrays.asList(0x01AB, 0x058E, 0x0D53));
  /** 스마트안경 서비스 UUID 16비트 값(Meta). */
  static final Set<String> GLASSES_SERVICES = new HashSet<>(Arrays.asList("fd5f", "feb7", "feb8"));

  private static final String[] HOTSPOT_WORDS = {
      "iphone", "galaxy", "androidap", "androidhotspot", "android_", "direct-", "pixel", "redmi", "xiaomi",
      "hotspot", "핫스팟", "mobile ap", "sm-", "lg-", "lgu+ 5g", "egg", "포켓"};

  /** 와이파이 종류: 휴대폰 핫스팟처럼 보이는 이름 / 숨긴 이름 / 그 밖(공유기). */
  static String wifiKind(String ssid) {
    String s = ssid == null ? "" : ssid.strip().toLowerCase(Locale.ROOT);
    if (s.isEmpty() || "<unknown ssid>".equals(s)) return "hidden";
    for (String word : HOTSPOT_WORDS) if (s.contains(word)) return "hotspot";
    return "router";
  }

  /** 블루투스 종류: 알려진 스마트안경 값이면 glasses, 아니면 other. */
  static String bleKind(Collection<Integer> companyIds, Collection<String> serviceUuids) {
    if (companyIds != null) for (Integer id : companyIds) if (id != null && GLASSES_COMPANIES.contains(id)) return "glasses";
    if (serviceUuids != null)
      for (String uuid : serviceUuids) {
        String u = uuid == null ? "" : uuid.toLowerCase(Locale.ROOT);
        // 0000fd5f-0000-1000-8000-00805f9b34fb 꼴에서 16비트 값만 본다.
        String shortId = u.length() >= 8 && u.startsWith("0000") ? u.substring(4, 8) : u;
        if (GLASSES_SERVICES.contains(shortId)) return "glasses";
      }
    return "other";
  }

  /** 원래 이름·주소 대신 쓰는 짧은 표시(같은 감시 안에서만 같은 값). */
  static String anonId(String salt, String raw) {
    try {
      MessageDigest sha = MessageDigest.getInstance("SHA-256");
      byte[] hash = sha.digest(((salt == null ? "" : salt) + "|" + (raw == null ? "" : raw)).getBytes(StandardCharsets.UTF_8));
      StringBuilder out = new StringBuilder();
      for (int i = 0; i < 5; i++) out.append(String.format(Locale.ROOT, "%02x", hash[i]));
      return out.toString();
    } catch (Exception impossible) {
      throw new IllegalStateException(impossible);
    }
  }

  /** 이 안드로이드 판에서 받아야 할 권한 묶음 이름(플러그인 별칭). */
  static List<String> neededAliases(int sdk) {
    List<String> out = new ArrayList<>();
    if (sdk >= 31) out.add("btscan");
    out.add(sdk >= 33 ? "wifiscan" : "location");
    return out;
  }
}
