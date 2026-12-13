package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.helper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * APK 안 이진 AndroidManifest.xml(AXML)에서 패키지 이름·versionCode·versionName 만 읽는다(첫 요소 &lt;manifest&gt; 하나).
 * 외부 라이브러리 없이 순수 Java 로 둔다(서버가 도우미 APK 를 캐시하기 전에 확인).
 */
public record ApkManifest(String packageName, long versionCode, String versionName) {
  static final int VERSION_CODE_ATTR = 0x0101021b;
  static final int VERSION_NAME_ATTR = 0x0101021c;
  /** 매니페스트 파일 크기 상한(실제 도우미는 수십 KB). */
  static final int MAX_MANIFEST_BYTES = 4 * 1024 * 1024;

  private static final int RES_XML_TYPE = 0x0003;
  private static final int RES_STRING_POOL_TYPE = 0x0001;
  private static final int RES_XML_RESOURCE_MAP_TYPE = 0x0180;
  private static final int RES_XML_START_ELEMENT_TYPE = 0x0102;
  private static final int UTF8_FLAG = 0x100;
  private static final int TYPE_STRING = 0x03;
  private static final int TYPE_INT_DEC = 0x10;
  private static final int TYPE_INT_HEX = 0x11;
  private static final int NO_INDEX = -1;

  /** APK(zip) 에서 매니페스트를 꺼내 읽는다. 없거나 깨졌으면 {@link ApkException}. */
  public static ApkManifest read(Path apk) throws IOException {
    try (ZipFile zip = new ZipFile(apk.toFile())) {
      ZipEntry entry = zip.getEntry("AndroidManifest.xml");
      if (entry == null) throw new ApkException("AndroidManifest.xml 없음");
      try (InputStream in = zip.getInputStream(entry)) {
        byte[] bytes = in.readNBytes(MAX_MANIFEST_BYTES + 1);
        if (bytes.length > MAX_MANIFEST_BYTES) throw new ApkException("매니페스트가 너무 큼");
        return parse(bytes);
      }
    }
  }

  /** 이진 XML 바이트를 읽는다. */
  public static ApkManifest parse(byte[] xml) throws ApkException {
    try {
      return parse0(ByteBuffer.wrap(xml).order(ByteOrder.LITTLE_ENDIAN));
    } catch (RuntimeException broken) {
      throw new ApkException("매니페스트를 읽지 못함: " + broken.getClass().getSimpleName());
    }
  }

  private static ApkManifest parse0(ByteBuffer buf) throws ApkException {
    if (u16(buf, 0) != RES_XML_TYPE) throw new ApkException("이진 XML 이 아님");
    int pos = u16(buf, 2);
    int end = Math.min(buf.limit(), (int) u32(buf, 4));
    String[] strings = null;
    int[] resourceIds = new int[0];
    while (pos + 8 <= end) {
      int type = u16(buf, pos);
      int headerSize = u16(buf, pos + 2);
      long size = u32(buf, pos + 4);
      if (size < 8 || pos + size > end) throw new ApkException("조각 크기가 잘못됨");
      if (type == RES_STRING_POOL_TYPE) {
        strings = stringPool(buf, pos);
      } else if (type == RES_XML_RESOURCE_MAP_TYPE) {
        resourceIds = new int[(int) ((size - headerSize) / 4)];
        for (int i = 0; i < resourceIds.length; i++) resourceIds[i] = (int) u32(buf, pos + headerSize + i * 4);
      } else if (type == RES_XML_START_ELEMENT_TYPE) {
        if (strings == null) throw new ApkException("문자열 표 없음");
        return manifest(buf, pos, headerSize, strings, resourceIds);
      }
      pos += (int) size;
    }
    throw new ApkException("manifest 요소 없음");
  }

  private static ApkManifest manifest(ByteBuffer buf, int pos, int headerSize, String[] strings, int[] resourceIds)
      throws ApkException {
    int ext = pos + headerSize;
    if (!"manifest".equals(string(strings, (int) u32(buf, ext + 4)))) throw new ApkException("첫 요소가 manifest 가 아님");
    int attrStart = u16(buf, ext + 8);
    int attrSize = u16(buf, ext + 10);
    int attrCount = u16(buf, ext + 12);
    String packageName = null;
    String versionName = null;
    long versionCode = -1;
    for (int i = 0; i < attrCount; i++) {
      int a = ext + attrStart + i * attrSize;
      int nameIndex = (int) u32(buf, a + 4);
      int raw = (int) u32(buf, a + 8);
      int dataType = buf.get(a + 15) & 0xff;
      int data = (int) u32(buf, a + 16);
      int resId = nameIndex >= 0 && nameIndex < resourceIds.length ? resourceIds[nameIndex] : 0;
      String name = string(strings, nameIndex);
      String text = raw != NO_INDEX ? string(strings, raw) : dataType == TYPE_STRING ? string(strings, data) : null;
      if (resId == VERSION_CODE_ATTR || (resId == 0 && "versionCode".equals(name))) {
        if (dataType != TYPE_INT_DEC && dataType != TYPE_INT_HEX) throw new ApkException("versionCode 가 숫자가 아님");
        versionCode = Integer.toUnsignedLong(data);
      } else if (resId == VERSION_NAME_ATTR || (resId == 0 && "versionName".equals(name))) {
        versionName = text;
      } else if (resId == 0 && "package".equals(name)) {
        packageName = text;
      }
    }
    if (packageName == null || packageName.isBlank()) throw new ApkException("package 없음");
    if (versionCode < 0) throw new ApkException("versionCode 없음");
    return new ApkManifest(packageName, versionCode, versionName == null ? "" : versionName);
  }

  private static String[] stringPool(ByteBuffer buf, int pos) throws ApkException {
    int count = (int) u32(buf, pos + 8);
    int flags = (int) u32(buf, pos + 16);
    int stringsStart = (int) u32(buf, pos + 20);
    int headerSize = u16(buf, pos + 2);
    if (count < 0 || count > 200_000) throw new ApkException("문자열 수가 잘못됨");
    boolean utf8 = (flags & UTF8_FLAG) != 0;
    String[] out = new String[count];
    for (int i = 0; i < count; i++) {
      int at = pos + stringsStart + (int) u32(buf, pos + headerSize + i * 4);
      out[i] = utf8 ? utf8String(buf, at) : utf16String(buf, at);
    }
    return out;
  }

  private static String utf8String(ByteBuffer buf, int at) {
    int p = at;
    p += (buf.get(p) & 0x80) != 0 ? 2 : 1; // UTF-16 길이(쓰지 않음)
    int len = buf.get(p) & 0xff;
    if ((len & 0x80) != 0) {
      len = ((len & 0x7f) << 8) | (buf.get(p + 1) & 0xff);
      p += 2;
    } else {
      p += 1;
    }
    byte[] bytes = new byte[len];
    buf.get(p, bytes);
    return new String(bytes, StandardCharsets.UTF_8);
  }

  private static String utf16String(ByteBuffer buf, int at) {
    int p = at;
    int len = u16(buf, p);
    if ((len & 0x8000) != 0) {
      len = ((len & 0x7fff) << 16) | u16(buf, p + 2);
      p += 4;
    } else {
      p += 2;
    }
    char[] chars = new char[len];
    for (int i = 0; i < len; i++) chars[i] = (char) u16(buf, p + i * 2);
    return new String(chars);
  }

  private static String string(String[] strings, int index) {
    return index >= 0 && index < strings.length ? strings[index] : null;
  }

  private static int u16(ByteBuffer buf, int at) {
    return buf.getShort(at) & 0xffff;
  }

  private static long u32(ByteBuffer buf, int at) {
    return buf.getInt(at) & 0xffffffffL;
  }
}
