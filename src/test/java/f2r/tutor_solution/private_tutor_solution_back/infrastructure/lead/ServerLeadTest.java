package f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

class ServerLeadTest {
  private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);

  @Test
  void 스위치가_꺼져_있으면_늘_맡고_DB를_보지_않는다() {
    // given
    var db = mock(DataSource.class);
    var lead = new ServerLead(false, db, "t", events);
    // when
    lead.start();
    boolean before = lead.isLeading();
    lead.ready();
    lead.closing();
    // then
    assertThat(before).isTrue();
    assertThat(lead.isLeading()).isTrue();
    verifyNoInteractions(db);
    verify(events, timeout(2000).times(1)).publishEvent(any(ServerLead.Gained.class));
    lead.stop();
  }

  @Test
  void DB에_닿지_않으면_맡지_않는다() throws Exception {
    // given
    var db = mock(DataSource.class);
    when(db.getConnection()).thenThrow(new SQLException("down"));
    var lead = new ServerLead(true, db, "t", events);
    // when
    lead.start();
    lead.ready();
    // then
    assertThat(lead.isLeading()).isFalse();
    verify(events, after(200).never()).publishEvent(any(ServerLead.Gained.class));
    lead.stop();
  }
}
