package f2r.tutor_solution.private_tutor_solution_back.domain.easy.parentphone;

import static org.assertj.core.api.Assertions.*;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyStudentResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(
    properties = {
      "PARENT_PHONE_ENCRYPTION_KEY=",
      "app.file.storage-type=local",
      "app.file.upload-dir=build/parent-phone-test"
    })
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class ParentPhoneMySqlTest {
  @Autowired JdbcTemplate db;
  @Autowired TransactionTemplate transactions;
  @Autowired EasyStudentRepository students;
  @Autowired EntityManager em;
  ParentPhoneCipher cipher = ParentPhoneTest.testCipher();
  ParentPhoneStore phones = new ParentPhoneStore(cipher);

  @BeforeEach
  void isolatedStudent46() {
    // A connection-local copy of the migrated table isolates even the startup migration's scan.
    String ddl = db.queryForMap("SHOW CREATE TABLE easy_students").get("Create Table").toString();
    db.execute(ddl.replaceFirst("CREATE TABLE", "CREATE TEMPORARY TABLE"));
    db.update(
        "INSERT INTO easy_students(student_id,name,status,parent_phone) VALUES"
            + " (46,'가상학생','ENROLLED',?)",
        ParentPhoneTest.PHONE);
  }

  @AfterEach
  void cleanConnection() {
    db.execute("DROP TEMPORARY TABLE IF EXISTS easy_students");
  }

  @Test
  void givenLegacy_whenMigratedTwiceAndConfirmed_thenEncryptOnceAndRestrictBillingUntilConfirmation(
      CapturedOutput output) {
    var reader = new ParentPhoneReader(cipher, db);
    new ParentPhoneMigration(db, new ParentPhoneCipher(""), transactions).run(null);
    assertThat(
            db.queryForObject("SELECT parent_phone IS NOT NULL FROM easy_students", Boolean.class))
        .isTrue();
    var migration = new ParentPhoneMigration(db, cipher, transactions);
    migration.run(null);
    byte[] ciphertext =
        db.queryForObject("SELECT parent_phone_enc FROM easy_students", byte[].class);
    migration.run(null);
    assertThat(db.queryForObject("SELECT parent_phone_enc FROM easy_students", byte[].class))
        .isEqualTo(ciphertext);
    assertThat(
            db.queryForObject(
                "SELECT parent_phone IS NULL AND parent_phone_consent_at IS NULL AND"
                    + " parent_phone_source='LEGACY' FROM easy_students",
                Boolean.class))
        .isTrue();
    var s = students.findLockedByStudentId(46L).orElseThrow();
    assertThat(EasyStudentResponse.of(s, 0, 0).parentPhone()).isEqualTo("010-****-5678");
    assertThat(reader.forBilling(46)).isEmpty();
    phones.confirmLegacy(s);
    em.flush();
    assertThat(reader.forBilling(46)).contains(ParentPhoneTest.PHONE);
    phones.save(s, ParentPhoneTest.PHONE, true);
    em.flush();
    assertThat(reader.forBilling(46)).contains(ParentPhoneTest.PHONE);
    db.update("UPDATE easy_students SET parent_phone_consent_at=NULL WHERE student_id=46");
    assertThat(reader.forBilling(46)).isEmpty();
    s.update(
        s.getName(), s.getSchool(), s.getGrade(), null, EasyStudentStatus.WITHDRAWN, null, null);
    em.flush();
    assertThat(
            db.queryForObject(
                "SELECT parent_phone IS NULL AND parent_phone_enc IS NULL AND parent_phone_last4 IS"
                    + " NULL AND parent_phone_source IS NULL AND parent_phone_consent_at IS NULL"
                    + " AND parent_phone_updated_at IS NULL FROM easy_students",
                Boolean.class))
        .isTrue();
    assertThat(reader.forBilling(46)).isEmpty();
    assertThat(output.getAll()).doesNotContain(ParentPhoneTest.PHONE);
  }

  @Test
  void givenInvalidLegacy_whenMigrated_thenEraseRawValueAndLogOnlyCount(CapturedOutput output) {
    String invalid = "02-123-4567";
    db.update("UPDATE easy_students SET parent_phone=?", invalid);
    new ParentPhoneMigration(db, cipher, transactions).run(null);
    assertThat(
            db.queryForObject(
                "SELECT parent_phone IS NULL AND parent_phone_enc IS NULL AND parent_phone_last4 IS"
                    + " NULL FROM easy_students",
                Boolean.class))
        .isTrue();
    assertThat(output.getAll()).contains("삭제 건수=1").doesNotContain(invalid);
  }
}
