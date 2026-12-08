package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.CodiDemoTuition;
import java.awt.image.BufferedImage;
import java.io.*;
import java.time.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.server.ResponseStatusException;

class CodiWorkScreenTest {
  final CoordJobRepository jobs = mock(CoordJobRepository.class);
  final CodiHometaxJobs hometax = mock(CodiHometaxJobs.class);
  final CodiDemoTuition demo = mock(CodiDemoTuition.class);
  final UUID id = UUID.randomUUID();
  final String ticket = UUID.randomUUID().toString();
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(46L, "demo", "TUTOR");
  final Instant start = Instant.parse("2026-12-07T00:00:00Z");
  final Clock clock = mock(Clock.class);
  final CodiWorkScreen screens = new CodiWorkScreen(jobs, hometax, demo, clock);
  CoordJob job;

  @BeforeEach void running() {
    when(clock.instant()).thenReturn(start);
    when(clock.withZone(KstTime.ZONE)).thenReturn(Clock.fixed(start, KstTime.ZONE));
    var now = LocalDateTime.ofInstant(start, KstTime.ZONE);
    job = new CoordJob(id.toString(),46L,1L,"test",CoordPcTaskService.KIND,CodiHometaxJobs.SOURCE,
        "시연","{\"academyId\":12}","hash",now,now.plusDays(1));
    job.moveTo(CoordJob.RUNNING, now);
    job.bindFactoryUpload(CodiWorkScreen.ticketHash(id.toString(), ticket));
    when(jobs.findById(id.toString())).thenReturn(Optional.of(job));
    when(hometax.academy(owner)).thenReturn(12L);
    when(demo.available(12L)).thenReturn(true);
  }

  byte[] jpeg(int width) throws IOException {
    var out = new ByteArrayOutputStream();
    ImageIO.write(new BufferedImage(width,800,BufferedImage.TYPE_INT_RGB),"jpeg",out);
    return out.toByteArray();
  }

  void publish(int n, byte[] bytes) throws IOException {
    screens.publish(id.toString(),ticket,n,new ByteArrayInputStream(bytes));
  }

  @Test void givenNewerFrame_whenOlderFrameArrives_thenOwnerGetsOnlyLatestAndPollingAvoidsRetransmission() throws Exception {
    var api = new CodiWorkScreenApi(screens);
    assertThat(api.page(owner,id,new MockHttpServletResponse())).isEqualTo("codi_work_screen");
    var initial = new MockHttpServletResponse();
    api.read(owner,id,-1,initial);
    assertThat(initial.getStatus()).isEqualTo(204);
    var image = jpeg(390);
    publish(2,image);
    publish(1,image);
    var response = new MockHttpServletResponse();
    api.read(owner,id,-1,response);
    assertThat(response.getHeader("X-Codi-Frame")).isEqualTo("2");
    assertThat(response.getContentType()).isEqualTo("image/jpeg");
    assertThat(response.getHeader("Cache-Control")).contains("no-store");
    assertThat(ImageIO.read(new ByteArrayInputStream(response.getContentAsByteArray())).getWidth()).isEqualTo(390);
    var repeat = new MockHttpServletResponse();
    api.read(owner,id,2,repeat);
    assertThat(repeat.getStatus()).isEqualTo(204);
    assertThat(repeat.getContentAsByteArray()).isEmpty();
    when(clock.instant()).thenReturn(start.plusSeconds(600));
    assertThat(screens.view(owner,id.toString()).frame()).isNull();
  }

  @Test void givenWrongOwnerOrAcademy_whenReading_thenHideJob() {
    var other = new AuthenticatedPrincipal(47L,"other-demo","ADMIN");
    when(hometax.academy(other)).thenReturn(12L);
    assertThatThrownBy(() -> screens.view(other,id.toString())).isInstanceOf(ResponseStatusException.class);
    when(hometax.academy(owner)).thenReturn(13L);
    assertThatThrownBy(() -> screens.view(owner,id.toString())).isInstanceOf(ResponseStatusException.class);
  }

  @Test void givenWrongTicketOrFinishedJobOrDisabledAcademy_whenPublishing_thenRejectBeforeReading() {
    assertThatThrownBy(() -> screens.publish(id.toString(), UUID.randomUUID().toString(),1,null)).isInstanceOf(ResponseStatusException.class);
    when(demo.available(12L)).thenReturn(false);
    assertThatThrownBy(() -> screens.publish(id.toString(),ticket,1,null)).isInstanceOf(ResponseStatusException.class);
    when(demo.available(12L)).thenReturn(true);
    job.moveTo(CoordJob.COMPLETED,LocalDateTime.now());
    assertThatThrownBy(() -> screens.publish(id.toString(),ticket,1,null)).isInstanceOf(ResponseStatusException.class);
  }

  @Test void givenInvalidImageOrSequence_whenPublishing_thenNoVisibleFrame() throws Exception {
    assertThatThrownBy(() -> publish(0,jpeg(10))).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> publish(0,new byte[CodiWorkScreen.MAX_BYTES+1])).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> publish(1,new byte[]{1,2})).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> publish(6,jpeg(390))).isInstanceOf(ResponseStatusException.class);
    assertThat(screens.view(owner,id.toString()).frame()).isNull();
  }
}
