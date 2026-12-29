package f2r.tutor_solution.private_tutor_solution_back;

import f2r.tutor_solution.private_tutor_solution_back.domain.user.google.GoogleClientSetup;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead.LeadScheduling;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead.ServerLead;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.config.TaskManagementConfigUtils;

/**
 * UserDetailsServiceAutoConfiguration을 제외한다 — 우리는 AuthController + UserService.login()으로
 * 직접 인증하므로 Spring의 default UserDetailsService("user" 계정 + random password) 자동 등록은 불필요하다.
 * 제외하지 않으면 시작 로그에 random password가 출력되고 사용되지 않는 in-memory user가 빈으로 남는다.
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
public class PrivateTutorSolutionBackApplication {

	@Configuration(proxyBeanMethods = false)
	static class ScheduledJobs {

		/** @EnableScheduling과 같은 이름으로 넣는다. 서버가 둘일 때 예약 작업이 두 번 돌지 않게 한다. */
		@Bean(name = TaskManagementConfigUtils.SCHEDULED_ANNOTATION_PROCESSOR_BEAN_NAME)
		@Role(BeanDefinition.ROLE_INFRASTRUCTURE)
		static LeadScheduling scheduledAnnotationProcessor(ObjectProvider<ServerLead> lead) {
			return new LeadScheduling(lead);
		}

		private final ObjectProvider<LeadScheduling> jobs;

		ScheduledJobs(ObjectProvider<LeadScheduling> jobs) {
			this.jobs = jobs;
		}

		@EventListener(ServerLead.Gained.class)
		void catchUp() {
			jobs.getObject().catchUp();
		}
	}

	public static void main(String[] args) {
		var app = new SpringApplication(PrivateTutorSolutionBackApplication.class);
		GoogleClientSetup.configureProduction(app);
		app.run(args);
	}

}
