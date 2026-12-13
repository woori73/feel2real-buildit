package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.helper;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PublicKey;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PSSParameterSpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * APK 서명 방식 v3(없으면 v2) 블록을 읽어 서명을 끝까지 확인한다: 서명 대상(signed data)을 인증서 공개 키로 검증하고, 그 안의 내용
 * 요약값(content digest)이 실제 파일(서명 블록 앞부분·중앙 디렉터리·끝 레코드)과 같은지 다시 계산해 본다. 서명자는 정확히 하나여야 한다.
 * 결과는 서명 인증서의 SHA-256(대문자 16진수, 콜론 없음) — 안드로이드 PackageManager 의 서명 바이트와 같은 값이다.
 *
 * <p>v1(JAR) 서명만 있는 APK 는 받지 않는다(도우미는 v2 이상으로 서명). 외부 라이브러리 없이 JDK 만 쓴다.
 */
public final class ApkSigning {
  private ApkSigning() {}

  static final int V2_BLOCK_ID = 0x7109871a;
  static final int V3_BLOCK_ID = 0xf05368c0;
  static final byte[] MAGIC = "APK Sig Block 42".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
  static final int CHUNK = 1024 * 1024;

  /** 지원하는 서명 알고리즘(verity 계열은 내용 요약 방식이 달라 건너뛴다). */
  enum Algorithm {
    RSA_PSS_SHA256(0x0101, "SHA-256"),
    RSA_PSS_SHA512(0x0102, "SHA-512"),
    RSA_PKCS1_SHA256(0x0103, "SHA-256"),
    RSA_PKCS1_SHA512(0x0104, "SHA-512"),
    ECDSA_SHA256(0x0201, "SHA-256"),
    ECDSA_SHA512(0x0202, "SHA-512"),
    DSA_SHA256(0x0301, "SHA-256");

    final int id;
    final String digest;

    Algorithm(int id, String digest) {
      this.id = id;
      this.digest = digest;
    }

    static Algorithm of(int id) {
      for (Algorithm a : values()) if (a.id == id) return a;
      return null;
    }

    Signature signature() throws GeneralSecurityException {
      return switch (this) {
        case RSA_PSS_SHA256 -> pss("SHA-256", MGF1ParameterSpec.SHA256, 32);
        case RSA_PSS_SHA512 -> pss("SHA-512", MGF1ParameterSpec.SHA512, 64);
        case RSA_PKCS1_SHA256 -> Signature.getInstance("SHA256withRSA");
        case RSA_PKCS1_SHA512 -> Signature.getInstance("SHA512withRSA");
        case ECDSA_SHA256 -> Signature.getInstance("SHA256withECDSA");
        case ECDSA_SHA512 -> Signature.getInstance("SHA512withECDSA");
        case DSA_SHA256 -> Signature.getInstance("SHA256withDSA");
      };
    }

    private static Signature pss(String hash, MGF1ParameterSpec mgf, int salt) throws GeneralSecurityException {
      Signature s = Signature.getInstance("RSASSA-PSS");
      s.setParameter(new PSSParameterSpec(hash, "MGF1", mgf, salt, 1));
      return s;
    }
  }

  /** 파일의 서명을 확인하고 서명 인증서 SHA-256 을 돌려준다. 어긋나면 {@link ApkException}. */
  public static String verifiedCertSha256(Path apk) throws IOException {
    try (FileChannel channel = FileChannel.open(apk, StandardOpenOption.READ)) {
      if (channel.size() > Integer.MAX_VALUE) throw new ApkException("파일이 너무 큼");
      ByteBuffer file = channel.map(FileChannel.MapMode.READ_ONLY, 0, channel.size()).order(ByteOrder.LITTLE_ENDIAN);
      return verifiedCertSha256(file);
    }
  }

  static String verifiedCertSha256(ByteBuffer file) throws ApkException {
    try {
      return verify(file.duplicate().order(ByteOrder.LITTLE_ENDIAN));
    } catch (ApkException e) {
      throw e;
    } catch (RuntimeException | GeneralSecurityException | IOException broken) {
      throw new ApkException("서명을 확인하지 못함: " + broken.getClass().getSimpleName());
    }
  }

  private static String verify(ByteBuffer file) throws IOException, GeneralSecurityException {
    int eocd = findEocd(file);
    long cdSize = u32(file, eocd + 12);
    long cdOffset = u32(file, eocd + 16);
    if (cdOffset + cdSize != eocd) throw new ApkException("중앙 디렉터리 위치가 맞지 않음");
    if (cdOffset < 32) throw new ApkException("서명 블록 없음");
    byte[] magic = new byte[16];
    file.get((int) cdOffset - 16, magic);
    if (!Arrays.equals(magic, MAGIC)) throw new ApkException("서명 블록 없음(v2/v3 서명 필요)");
    long footerSize = file.getLong((int) cdOffset - 24);
    long blockStart = cdOffset - footerSize - 8;
    if (footerSize < 24 || blockStart < 0 || file.getLong((int) blockStart) != footerSize)
      throw new ApkException("서명 블록 크기가 맞지 않음");

    Map<Integer, ByteBuffer> pairs = new LinkedHashMap<>();
    int p = (int) blockStart + 8;
    int pairsEnd = (int) cdOffset - 24;
    while (p < pairsEnd) {
      long len = file.getLong(p);
      if (len < 4 || p + 8 + len > pairsEnd) throw new ApkException("서명 블록 항목이 잘못됨");
      int id = file.getInt(p + 8);
      pairs.put(id, slice(file, p + 12, (int) len - 4));
      p += 8 + (int) len;
    }
    boolean v3 = pairs.containsKey(V3_BLOCK_ID);
    ByteBuffer scheme = v3 ? pairs.get(V3_BLOCK_ID) : pairs.get(V2_BLOCK_ID);
    if (scheme == null) throw new ApkException("v2/v3 서명 없음");

    ByteBuffer signers = lengthPrefixed(scheme);
    List<ByteBuffer> all = new ArrayList<>();
    while (signers.hasRemaining()) all.add(lengthPrefixed(signers));
    if (all.size() != 1) throw new ApkException("서명자가 하나가 아님: " + all.size());
    return verifySigner(all.get(0), v3, file, (int) blockStart, (int) cdOffset, (int) cdSize, eocd);
  }

  private static String verifySigner(ByteBuffer signer, boolean v3, ByteBuffer file, int blockStart, int cdOffset,
      int cdSize, int eocd) throws IOException, GeneralSecurityException {
    ByteBuffer signedData = lengthPrefixed(signer);
    if (v3) {
      signer.getInt(); // minSdk
      signer.getInt(); // maxSdk
    }
    ByteBuffer signatures = lengthPrefixed(signer);
    byte[] publicKey = bytes(lengthPrefixed(signer));

    ByteBuffer data = signedData.duplicate().order(ByteOrder.LITTLE_ENDIAN);
    ByteBuffer digests = lengthPrefixed(data);
    ByteBuffer certs = lengthPrefixed(data);
    if (!certs.hasRemaining()) throw new ApkException("인증서 없음");
    byte[] certBytes = bytes(lengthPrefixed(certs));
    X509Certificate cert = (X509Certificate) CertificateFactory.getInstance("X.509")
        .generateCertificate(new ByteArrayInputStream(certBytes));
    PublicKey key = cert.getPublicKey();
    if (!Arrays.equals(key.getEncoded(), publicKey)) throw new ApkException("공개 키가 인증서와 다름");

    byte[] signed = bytes(signedData);
    Map<Integer, byte[]> verified = new LinkedHashMap<>();
    while (signatures.hasRemaining()) {
      ByteBuffer entry = lengthPrefixed(signatures);
      int id = entry.getInt();
      byte[] sig = bytes(lengthPrefixed(entry));
      Algorithm alg = Algorithm.of(id);
      if (alg == null) continue;
      Signature s = alg.signature();
      s.initVerify(key);
      s.update(signed);
      if (!s.verify(sig)) throw new ApkException("서명 검증 실패");
      verified.put(id, sig);
    }
    if (verified.isEmpty()) throw new ApkException("확인할 수 있는 서명 알고리즘 없음");

    Map<Integer, byte[]> declared = new LinkedHashMap<>();
    while (digests.hasRemaining()) {
      ByteBuffer entry = lengthPrefixed(digests);
      int id = entry.getInt();
      declared.put(id, bytes(lengthPrefixed(entry)));
    }
    Map<String, byte[]> computed = new LinkedHashMap<>();
    for (int id : verified.keySet()) {
      byte[] want = declared.get(id);
      if (want == null) throw new ApkException("서명 알고리즘의 내용 요약 없음");
      String hash = Algorithm.of(id).digest;
      byte[] got = computed.get(hash);
      if (got == null) {
        got = contentDigest(file, blockStart, cdOffset, cdSize, eocd, hash);
        computed.put(hash, got);
      }
      if (!MessageDigest.isEqual(want, got)) throw new ApkException("내용 요약이 다름(파일이 바뀜)");
    }
    return sha256Hex(certBytes);
  }

  /** v2/v3 내용 요약: 세 구역을 1MB 조각으로 나눠 조각 요약(0xa5)을 만들고, 그 목록을 다시 요약(0x5a)한다. 끝 레코드의 중앙 디렉터리 위치는 서명 블록 시작으로 바꿔 넣는다. */
  static byte[] contentDigest(ByteBuffer file, int blockStart, int cdOffset, int cdSize, int eocd, String hash)
      throws NoSuchAlgorithmException {
    ByteBuffer eocdCopy = ByteBuffer.allocate(file.limit() - eocd).order(ByteOrder.LITTLE_ENDIAN);
    eocdCopy.put(slice(file, eocd, file.limit() - eocd)).flip();
    eocdCopy.putInt(16, blockStart);
    List<ByteBuffer> sections = List.of(slice(file, 0, blockStart), slice(file, cdOffset, cdSize), eocdCopy);
    MessageDigest chunk = MessageDigest.getInstance(hash);
    List<byte[]> chunkDigests = new ArrayList<>();
    for (ByteBuffer section : sections) {
      ByteBuffer s = section.duplicate();
      while (s.hasRemaining()) {
        int n = Math.min(CHUNK, s.remaining());
        ByteBuffer piece = s.slice(s.position(), n);
        chunk.update((byte) 0xa5);
        chunk.update(le32(n));
        chunk.update(piece);
        chunkDigests.add(chunk.digest());
        s.position(s.position() + n);
      }
    }
    MessageDigest top = MessageDigest.getInstance(hash);
    top.update((byte) 0x5a);
    top.update(le32(chunkDigests.size()));
    for (byte[] d : chunkDigests) top.update(d);
    return top.digest();
  }

  static int findEocd(ByteBuffer file) throws ApkException {
    int size = file.limit();
    if (size < 22) throw new ApkException("zip 이 아님");
    for (int comment = 0; comment <= 0xffff && size - 22 - comment >= 0; comment++) {
      int at = size - 22 - comment;
      if (file.getInt(at) == 0x06054b50 && (file.getShort(at + 20) & 0xffff) == comment) return at;
    }
    throw new ApkException("zip 끝 레코드 없음");
  }

  static String sha256Hex(byte[] bytes) {
    try {
      return HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private static ByteBuffer lengthPrefixed(ByteBuffer buf) throws ApkException {
    if (buf.remaining() < 4) throw new ApkException("길이 머리가 모자람");
    int len = buf.getInt();
    if (len < 0 || len > buf.remaining()) throw new ApkException("길이가 잘못됨");
    ByteBuffer out = slice(buf, buf.position(), len);
    buf.position(buf.position() + len);
    return out;
  }

  private static ByteBuffer slice(ByteBuffer buf, int at, int len) {
    return buf.slice(at, len).order(ByteOrder.LITTLE_ENDIAN);
  }

  private static byte[] bytes(ByteBuffer buf) {
    byte[] out = new byte[buf.remaining()];
    buf.duplicate().get(out);
    return out;
  }

  private static byte[] le32(int v) {
    return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array();
  }

  private static long u32(ByteBuffer buf, int at) {
    return buf.getInt(at) & 0xffffffffL;
  }
}
