package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.servlet.http.HttpServletRequest;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 연결과 떨어져 도는 코디 턴(CodiTurnJobs)이 쓰는 서버 안 빈 요청. 도구 중 일부(제작 협업 등)는 요청 속성에 고른
 * 프로젝트를 적어 두고 읽는다. 원래 요청은 응답이 끝나면 서버가 재사용하므로 그 자리를 이 객체가 대신한다.
 * 속성만 기억하고 헤더·파라미터·세션은 없다.
 */
final class CodiDetachedRequest {
  private CodiDetachedRequest() {}

  static HttpServletRequest create() {
    Map<String, Object> attributes = new ConcurrentHashMap<>();
    return (HttpServletRequest) Proxy.newProxyInstance(CodiDetachedRequest.class.getClassLoader(),
        new Class<?>[] {HttpServletRequest.class}, (proxy, method, args) -> switch (method.getName()) {
          case "getAttribute" -> attributes.get((String) args[0]);
          case "setAttribute" -> {
            if (args[1] == null) attributes.remove((String) args[0]);
            else attributes.put((String) args[0], args[1]);
            yield null;
          }
          case "removeAttribute" -> {
            attributes.remove((String) args[0]);
            yield null;
          }
          case "getAttributeNames" -> Collections.enumeration(attributes.keySet());
          case "getHeaderNames", "getHeaders", "getParameterNames", "getLocales" -> Collections.emptyEnumeration();
          case "getParameterMap" -> Map.of();
          case "getMethod" -> "POST";
          case "hashCode" -> System.identityHashCode(proxy);
          case "equals" -> proxy == args[0];
          case "toString" -> "CodiDetachedRequest";
          default -> defaultValue(method.getReturnType());
        });
  }

  private static Object defaultValue(Class<?> type) {
    if (type == boolean.class) return false;
    if (type == int.class) return 0;
    if (type == long.class) return 0L;
    return null;
  }
}
