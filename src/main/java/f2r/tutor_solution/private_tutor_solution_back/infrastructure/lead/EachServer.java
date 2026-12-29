package f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 서버마다 돌아야 하는 예약 작업(그 서버 메모리의 만료 정리, 붙어 있는 연결의 핑 등)에 붙인다.
 * 붙이지 않은 {@code @Scheduled}는 서버가 둘일 때 맡은 한 대({@link ServerLead})에서만 돈다.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface EachServer {}
