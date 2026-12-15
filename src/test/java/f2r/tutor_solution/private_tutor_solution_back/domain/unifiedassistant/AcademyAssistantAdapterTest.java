package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.academycraft.AcademyCraftGateway;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
class AcademyAssistantAdapterTest {
  final AcademyCraftGateway gateway=mock(AcademyCraftGateway.class);
  final AcademyAssistantAdapter adapter=new AcademyAssistantAdapter(gateway);
  final AuthenticatedPrincipal p=new AuthenticatedPrincipal(1L,"owner","TUTOR");
  void response(String method,String path,String data) throws Exception {when(gateway.exchange(eq(p),eq(method),eq(path),any())).thenReturn(ResponseEntity.ok(data.getBytes(StandardCharsets.UTF_8)));}
  @Test void givenReadOnlyCaller_whenResolvingOwner_thenHttpRunsOutsideTheTransaction() throws Exception {
    var tx = new DataSourceTransactionManager(new DriverManagerDataSource("jdbc:h2:mem:owner_lookup", "sa", ""));
    var interceptor = new TransactionInterceptor();
    interceptor.setTransactionManager(tx);
    interceptor.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
    var factory = new ProxyFactory(adapter);
    factory.addAdvice(interceptor);
    var ownerLookup = (AcademyAssistantAdapter) factory.getProxy();
    var caller = new TransactionTemplate(tx);
    caller.setReadOnly(true);
    when(gateway.exchange(eq(p),eq("GET"),eq("/api/rea/integration/context"),any())).thenAnswer(call -> {
      assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
      return ResponseEntity.ok("{\"role\":\"ACADEMY_OWNER\",\"builditAcademyId\":7}".getBytes(StandardCharsets.UTF_8));
    });

    caller.executeWithoutResult(status -> {
      assertThat(TransactionSynchronizationManager.isCurrentTransactionReadOnly()).isTrue();
      assertThat(ownerLookup.codiOwnerAcademyId(p)).isEqualTo(7L);
      assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
    });
  }

  @Test void givenFractionalOrTextIdentifier_whenValidated_thenRejectedWithoutCoercion() {
    for(String value:new String[]{"1.5","-1","\"1\""}) assertThatThrownBy(()->AcademyAssistantAdapter.id(AssistantJson.read("{\"studentId\":"+value+"}"),"studentId")).isInstanceOf(IllegalArgumentException.class);
  }
  @Test void givenTeacherOrOtherAcademy_whenMakingWriteSnapshot_thenDenied() throws Exception {
    response("GET","/api/rea/integration/context?academyId=7","{\"academyId\":7,\"role\":\"TEACHER\"}");
    assertThatThrownBy(()->adapter.snapshot(p,7L,"STUDENT_CREATE",AssistantJson.read("{}"))).hasMessageContaining("원장");
    response("GET","/api/rea/integration/context?academyId=7","{\"academyId\":8,\"role\":\"ACADEMY_OWNER\"}");
    assertThatThrownBy(()->adapter.snapshot(p,7L,"STUDENT_CREATE",AssistantJson.read("{}"))).hasMessageContaining("원장");
  }
  @Test void givenStudentCreate_whenReadBackMatches_thenVerifiedWithoutAuthKey() throws Exception {
    response("POST","/api/rea/7/students","{\"id\":3,\"authKey\":\"secret\"}");response("GET","/api/rea/7/students/3","{\"id\":3,\"name\":\"하늘\",\"authKey\":\"secret\"}");
    var d=new AssistantDraft(1L,"TUTOR",7L,null,"STUDENT_CREATE","{\"name\":\"하늘\"}","{}","x");
    var result=adapter.execute(p,d);assertThat(result.path("verified").asBoolean()).isTrue();assertThat(result.toString()).doesNotContain("secret","authKey");
  }
  @Test void givenMismatchedReadBack_whenExecuted_thenReviewRequired() throws Exception {
    response("POST","/api/rea/7/students","{\"id\":3}");response("GET","/api/rea/7/students/3","{\"id\":3,\"name\":\"다른학생\"}");
    var d=new AssistantDraft(1L,"TUTOR",7L,null,"STUDENT_CREATE","{\"name\":\"하늘\"}","{}","x");
    assertThat(adapter.execute(p,d).path("verified").asBoolean()).isFalse();
  }
  @Test void givenRejectedWriteVersusFailedReadback_whenExecuted_thenOnlyWriteIsDefiniteFailure() throws Exception {
    var d=new AssistantDraft(1L,"TUTOR",7L,null,"STUDENT_CREATE","{\"name\":\"하늘\"}","{}","x");
    when(gateway.exchange(eq(p),eq("POST"),eq("/api/rea/7/students"),any())).thenReturn(ResponseEntity.badRequest().body(new byte[0]));
    assertThatThrownBy(()->adapter.execute(p,d)).isInstanceOf(AcademyAssistantAdapter.WriteRejected.class);
    response("POST","/api/rea/7/students","{\"id\":3}");
    when(gateway.exchange(eq(p),eq("GET"),eq("/api/rea/7/students/3"),any())).thenReturn(ResponseEntity.notFound().build());
    assertThatThrownBy(()->adapter.execute(p,d)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class).isNotInstanceOf(AcademyAssistantAdapter.WriteRejected.class);
  }
  @Test void givenConsultationEnvelope_whenExecuted_thenReadsActualConsultationId() throws Exception {
    response("POST","/api/rea/7/consultations","{\"consultation\":{\"id\":8},\"firstMessageId\":9}");
    response("GET","/api/rea/7/consultations/8","{\"id\":8,\"title\":\"상담\",\"messages\":[{\"id\":9,\"content\":\"기록\"}]}");
    var d=new AssistantDraft(1L,"TUTOR",7L,null,"CONSULT_CREATE","{\"studentId\":1,\"title\":\"상담\",\"content\":\"기록\"}","{}","x");
    assertThat(adapter.execute(p,d).path("recordId").asLong()).isEqualTo(8);
  }

  @Test void givenDemoAcademyTutor_whenResolvingOwner_thenUsesOwnedDemoAcademyWithoutAcademyCraft() throws Exception {
    // given
    var demo=mock(CodiDemoAcademy.class);
    when(demo.ownedBy(1L)).thenReturn(31L);
    var withDemo=new AcademyAssistantAdapter(gateway,demo);
    // when
    long academy=withDemo.codiOwnerAcademyId(p);
    // then
    assertThat(academy).isEqualTo(31L);
    verifyNoInteractions(gateway);
  }

  @Test void givenTutorOutsideDemoAcademy_whenResolvingOwner_thenAcademyCraftDecides() throws Exception {
    // given
    var demo=mock(CodiDemoAcademy.class);
    when(demo.ownedBy(1L)).thenReturn(null);
    var withDemo=new AcademyAssistantAdapter(gateway,demo);
    response("GET","/api/rea/integration/context","{\"role\":\"ACADEMY_OWNER\",\"builditAcademyId\":7}");
    // when / then
    assertThat(withDemo.codiOwnerAcademyId(p)).isEqualTo(7L);
    // given: 관리자는 시연 학원으로 우회하지 않는다
    var admin=new AuthenticatedPrincipal(1L,"admin","ADMIN");
    when(gateway.exchange(eq(admin),eq("GET"),eq("/api/rea/integration/context"),any()))
        .thenReturn(ResponseEntity.ok("{\"role\":\"ACADEMY_OWNER\",\"builditAcademyId\":8}".getBytes(StandardCharsets.UTF_8)));
    assertThat(withDemo.codiOwnerAcademyId(admin)).isEqualTo(8L);
    verify(demo,times(1)).ownedBy(1L);
  }
}
