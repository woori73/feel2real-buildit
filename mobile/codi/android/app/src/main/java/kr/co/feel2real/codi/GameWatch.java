package kr.co.feel2real.codi;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 게임 관전(원장 확정 2026-12-16): 게임하는 동안 떠 있는 코디가 화면을 같이 본다.
 * 물으면 지금 화면을 함께 보내 「내 눈에 안 보이는 것」을 알려 주고, 관전을 끝내면 모아 둔 화면으로 고칠 점을 정리한다.
 * 화면은 휴대폰 안에만 모아 두고, 묻거나 끝낼 때만 코디 대화로 보낸다. 코디 손은 누르지 않는다(코치만).
 */
final class GameWatch {
  static final String WATCH = "관전";
  static final String WATCH_END = "관전 끝";
  static final String FACE = "👁 코디";
  static final String WATCHING = "👁 게임을 같이 보고 있어요. 궁금하면 「🎤」를 눌러 물어보세요. 끝나면 「관전 끝」.";
  static final String NO_EYES = "화면을 보려면 코디 손을 켜 주세요(코디 앱 → 내 폰 연결).";
  static final String NOTHING_SEEN = "아직 모은 화면이 없어요. 조금 더 한 뒤 「관전 끝」을 눌러 주세요.";
  /** 몇 초마다 한 장 모을지(처음 간격). 길게 하면 간격을 두 배씩 늘려 판 전체를 고르게 남긴다. */
  static final long EVERY_MS = 15_000;
  /** 코디 대화 한 번에 보낼 수 있는 사진 수(서버 한도와 같음). */
  static final int MAX_FRAMES = 20;
  /** 보낼 사진의 긴 변(픽셀). 미니맵 글자가 읽힐 만큼만. */
  static final int LONG_EDGE = 1280;

  private final List<byte[]> frames = new ArrayList<>();
  private int stride = 1;
  private int seen;

  /** 한 장을 받는다. 다 차면 하나 걸러 버리고 간격을 두 배로 늘린다(처음부터 끝까지 고르게). */
  synchronized void add(byte[] frame) {
    if (frame == null || frame.length == 0) return;
    if (seen++ % stride != 0) return;
    frames.add(frame);
    if (frames.size() < MAX_FRAMES) return;
    List<byte[]> kept = new ArrayList<>();
    for (int i = 0; i < frames.size(); i += 2) kept.add(frames.get(i));
    frames.clear();
    frames.addAll(kept);
    stride *= 2;
    seen = 1;
  }

  synchronized List<byte[]> frames() {
    return new ArrayList<>(frames);
  }

  /** 물을 때: 지금 화면 한 장과 함께 보내는 말. */
  static String ask(String said) {
    return said.trim() + "\n\n(게임 중이에요. 지금 게임 화면을 함께 보냅니다. 제 눈에 잘 안 보이는 것—미니맵의 적·위험, 체력·기술 대기, 놓친 아이템·목표—을 두세 줄로 짧게 알려 주세요. 화면은 누르지 마세요.)";
  }

  /** 관전을 끝낼 때: 모은 화면으로 고칠 점을 묻는 말. */
  static String review(int frames, long minutes) {
    return "방금 한 게임을 처음부터 끝까지 화면 " + frames + "장으로 같이 봤어요(약 " + Math.max(1, minutes)
        + "분). 무슨 게임인지 보고, 잘한 점 하나와 다음 판에 고칠 점 세 가지를 장면을 짚어 짧게 알려 주세요. 화면은 누르지 마세요.";
  }

  /** 긴 변을 longEdge 이하로 줄인 크기. 이미 작으면 그대로. */
  static int[] scaled(int width, int height, int longEdge) {
    int edge = Math.max(width, height);
    if (edge <= longEdge || edge <= 0) return new int[] {width, height};
    double k = (double) longEdge / edge;
    return new int[] {Math.max(1, (int) Math.round(width * k)), Math.max(1, (int) Math.round(height * k))};
  }

  /** 코디 대화(사진 첨부) 요청 본문: request(JSON) 한 칸 + photos 여러 칸. */
  static byte[] multipart(String boundary, String requestJson, List<byte[]> photos) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    write(out, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"request\"; filename=\"request.json\"\r\n"
        + "Content-Type: application/json; charset=utf-8\r\n\r\n");
    write(out, requestJson);
    write(out, "\r\n");
    for (int i = 0; i < photos.size(); i++) {
      write(out, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"photos\"; filename=\"game-" + (i + 1)
          + ".jpg\"\r\nContent-Type: image/jpeg\r\n\r\n");
      out.write(photos.get(i), 0, photos.get(i).length);
      write(out, "\r\n");
    }
    write(out, "--" + boundary + "--\r\n");
    return out.toByteArray();
  }

  private static void write(ByteArrayOutputStream out, String text) {
    byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
    out.write(bytes, 0, bytes.length);
  }
}
