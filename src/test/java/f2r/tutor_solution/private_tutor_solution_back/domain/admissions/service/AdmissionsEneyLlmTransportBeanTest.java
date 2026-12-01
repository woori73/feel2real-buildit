package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.config.AdmissionsLlmProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

@DisplayName("입시상담 — 에네이 transport 빈 생성(생성자 2개)")
class AdmissionsEneyLlmTransportBeanTest {

    @Test
    @DisplayName("given 설정 빈만 있을 때 when 스프링이 에네이 transport를 만들면 then 설정을 받는 생성자로 만들어지고 주소가 없으면 꺼진 상태다")
    void springCreatesBeanWithPropertiesConstructor() {
        // given
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.register(AdmissionsLlmProperties.class, AdmissionsEneyLlmTransport.class);
            // when
            context.refresh();
            AdmissionsEneyLlmTransport transport = context.getBean(AdmissionsEneyLlmTransport.class);
            // then
            assertThat(transport.name()).isEqualTo("eney");
            assertThat(transport.configured()).isFalse();
        }
    }
}
