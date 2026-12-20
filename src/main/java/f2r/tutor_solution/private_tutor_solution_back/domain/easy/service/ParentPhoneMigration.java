package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 앱이 뜰 때 한 번: 옛 평문 학부모 번호를 암호화로 옮긴다. 여러 번 돌아도 결과는 같다. 번호는 로그에 남기지 않는다. */
@Component
public class ParentPhoneMigration {
  private static final Logger log = LoggerFactory.getLogger(ParentPhoneMigration.class);
  private final EasyStudentRepository students;
  private final ParentPhones phones;

  public ParentPhoneMigration(EasyStudentRepository students, ParentPhones phones) {
    this.students = students;
    this.phones = phones;
  }

  @EventListener(ApplicationReadyEvent.class)
  @Transactional
  public void run() {
    if (!phones.encrypted()) return;
    int moved = 0;
    int skipped = 0;
    for (EasyStudent s : students.findAllByParentPhoneIsNotNullAndParentPhoneEncIsNull()) {
      if (phones.migrate(s)) moved++; else skipped++;
    }
    if (moved + skipped > 0) log.info("parent phone migration: encrypted={} notMobileLeftAsIs={}", moved, skipped);
  }
}
