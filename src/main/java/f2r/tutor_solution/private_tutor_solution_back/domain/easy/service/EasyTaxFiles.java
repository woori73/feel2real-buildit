package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTaxFile;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyTaxFileRepository;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.storage.FileStorage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class EasyTaxFiles {

  public static final String PATH = "/ledger/files/";
  private final EasyTaxFileRepository files;
  private final FileStorage storage;

  public String save(Long businessId, String filename, byte[] bytes) {
    String fileId = UUID.randomUUID().toString();
    String key;
    try {
      key = storage.saveFactoryFile(fileId, fileId, filename, new ByteArrayInputStream(bytes), bytes.length);
    } catch (IOException e) {
      throw new IllegalStateException("세무 자료를 저장할 수 없습니다.", e);
    }
    try {
      files.saveAndFlush(new EasyTaxFile(fileId, businessId, filename, key, bytes.length, Instant.now()));
    } catch (RuntimeException e) {
      storage.deleteReported(key, "UNKNOWN");
      throw e;
    }
    return PATH + fileId;
  }

  public EasyTaxFile find(String fileId) { return files.findById(fileId).orElse(null); }

  public InputStream open(EasyTaxFile file) throws IOException {
    return storage.openRange(file.getStorageKey(), 0, file.getSizeBytes() - 1);
  }
}
