package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.helper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** 시험용 APK 를 만든다: 이진 매니페스트 + zip + v2 서명 블록(RSA PKCS#1 SHA-256). 서명 키는 JDK keytool 로 만든다. */
final class TestApks {
  private TestApks() {}

  record Key(PrivateKey privateKey, X509Certificate cert) {
    String certSha256() throws Exception {
      return ApkSigning.sha256Hex(cert.getEncoded());
    }
  }

  static Key newKey(Path dir, String alias) throws Exception {
    Path store = dir.resolve(alias + ".p12");
    String keytool = Path.of(System.getProperty("java.home"), "bin", "keytool").toString();
    Process p = new ProcessBuilder(keytool, "-genkeypair", "-alias", alias, "-keyalg", "RSA", "-keysize", "2048",
        "-dname", "CN=test-" + alias, "-validity", "3650", "-storetype", "PKCS12", "-keystore", store.toString(),
        "-storepass", "changeit", "-keypass", "changeit")
        .redirectErrorStream(true).start();
    try (InputStream out = p.getInputStream()) {
      out.readAllBytes();
    }
    if (p.waitFor() != 0) throw new IllegalStateException("keytool 실패");
    KeyStore ks = KeyStore.getInstance("PKCS12");
    try (InputStream in = Files.newInputStream(store)) {
      ks.load(in, "changeit".toCharArray());
    }
    return new Key((PrivateKey) ks.getKey(alias, "changeit".toCharArray()), (X509Certificate) ks.getCertificate(alias));
  }

  /** 서명된 APK 바이트. */
  static byte[] signedApk(Key key, String packageName, long versionCode, String versionName) throws Exception {
    return sign(zip(manifest(packageName, versionCode, versionName)), key);
  }

  static byte[] zip(byte[] manifest) throws IOException {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
      zip.putNextEntry(new ZipEntry("AndroidManifest.xml"));
      zip.write(manifest);
      zip.closeEntry();
      zip.putNextEntry(new ZipEntry("classes.dex"));
      byte[] dex = new byte[3000];
      new java.util.Random(7).nextBytes(dex); // 압축되지 않는 내용(변조 시험이 이 구역을 건드리게)
      zip.write(dex);
      zip.closeEntry();
    }
    return bytes.toByteArray();
  }

  /** zip 의 중앙 디렉터리 바로 앞에 v2 서명 블록을 넣는다. */
  static byte[] sign(byte[] zip, Key key) throws Exception {
    ByteBuffer file = ByteBuffer.wrap(zip).order(ByteOrder.LITTLE_ENDIAN);
    int eocd = ApkSigning.findEocd(file);
    int cdSize = file.getInt(eocd + 12);
    int cdOffset = file.getInt(eocd + 16);
    byte[] digest = ApkSigning.contentDigest(file, cdOffset, cdOffset, cdSize, eocd, "SHA-256");

    byte[] cert = key.cert().getEncoded();
    byte[] signedData = cat(
        lp(lp(cat(le32(0x0103), lp(digest)))),
        lp(lp(cert)),
        lp(new byte[0]));
    Signature s = Signature.getInstance("SHA256withRSA");
    s.initSign(key.privateKey());
    s.update(signedData);
    byte[] signer = cat(lp(signedData), lp(lp(cat(le32(0x0103), lp(s.sign())))), lp(key.cert().getPublicKey().getEncoded()));
    byte[] value = lp(lp(signer));

    byte[] pair = cat(le64(4 + value.length), le32(ApkSigning.V2_BLOCK_ID), value);
    long blockSize = pair.length + 8 + 16; // 앞 크기(8)를 뺀 길이: 항목 + 뒤 크기 + 마법 글
    byte[] block = cat(le64(blockSize), pair, le64(blockSize), ApkSigning.MAGIC);

    byte[] tail = new byte[zip.length - eocd];
    System.arraycopy(zip, eocd, tail, 0, tail.length);
    ByteBuffer.wrap(tail).order(ByteOrder.LITTLE_ENDIAN).putInt(16, cdOffset + block.length);
    byte[] before = java.util.Arrays.copyOfRange(zip, 0, cdOffset);
    byte[] cd = java.util.Arrays.copyOfRange(zip, cdOffset, eocd);
    return cat(before, block, cd, tail);
  }

  /** &lt;manifest package versionCode versionName&gt; 하나만 있는 이진 XML(UTF-16 문자열 표). */
  static byte[] manifest(String packageName, long versionCode, String versionName) {
    List<String> strings = List.of("versionCode", "versionName", "package", "manifest", "http://schemas.android.com/apk/res/android",
        packageName, versionName);
    ByteArrayOutputStream pool = new ByteArrayOutputStream();
    int[] offsets = new int[strings.size()];
    for (int i = 0; i < strings.size(); i++) {
      offsets[i] = pool.size();
      String v = strings.get(i);
      pool.writeBytes(le16(v.length()));
      pool.writeBytes(v.getBytes(StandardCharsets.UTF_16LE));
      pool.writeBytes(le16(0));
    }
    while (pool.size() % 4 != 0) pool.write(0);
    int poolHeader = 28;
    int stringsStart = poolHeader + strings.size() * 4;
    ByteArrayOutputStream sp = new ByteArrayOutputStream();
    sp.writeBytes(le16(0x0001));
    sp.writeBytes(le16(poolHeader));
    sp.writeBytes(le32(stringsStart + pool.size()));
    sp.writeBytes(le32(strings.size()));
    sp.writeBytes(le32(0));
    sp.writeBytes(le32(0)); // UTF-16
    sp.writeBytes(le32(stringsStart));
    sp.writeBytes(le32(0));
    for (int o : offsets) sp.writeBytes(le32(o));
    sp.writeBytes(pool.toByteArray());

    byte[] resMap = cat(le16(0x0180), le16(8), le32(8 + 8), le32(ApkManifest.VERSION_CODE_ATTR), le32(ApkManifest.VERSION_NAME_ATTR));

    int ns = 4;
    byte[] attrs = cat(
        attr(ns, 0, -1, 0x10, (int) versionCode),
        attr(ns, 1, 6, 0x03, 6),
        attr(-1, 2, 5, 0x03, 5));
    byte[] ext = cat(le32(-1), le32(3), le16(20), le16(20), le16(3), le16(0), le16(0), le16(0));
    byte[] element = cat(le16(0x0102), le16(16), le32(16 + ext.length + attrs.length), le32(1), le32(-1), ext, attrs);

    byte[] body = cat(sp.toByteArray(), resMap, element);
    return cat(le16(0x0003), le16(8), le32(8 + body.length), body);
  }

  private static byte[] attr(int ns, int name, int raw, int type, int data) {
    return cat(le32(ns), le32(name), le32(raw), le16(8), new byte[] {0, (byte) type}, le32(data));
  }

  static byte[] lp(byte[] b) {
    return cat(le32(b.length), b);
  }

  static byte[] cat(byte[]... parts) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    for (byte[] p : parts) out.writeBytes(p);
    return out.toByteArray();
  }

  static byte[] le16(int v) {
    return ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort((short) v).array();
  }

  static byte[] le32(int v) {
    return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array();
  }

  static byte[] le64(long v) {
    return ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(v).array();
  }
}
