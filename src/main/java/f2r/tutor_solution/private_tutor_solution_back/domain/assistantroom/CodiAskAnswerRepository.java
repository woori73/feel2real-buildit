package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface CodiAskAnswerRepository extends JpaRepository<CodiAskAnswer, Long> {
  List<CodiAskAnswer> findByRunIdOrderByIdAsc(Long runId);

  /** 비서별 통계 재료(글 없음). 이 원장의 끝난 묻기만(진행 중인 묻기는 답률을 낮추지 않게 뺀다). */
  interface StatRow {
    String getAssistantId();

    String getAssistantName();

    String getCategory();

    String getState();

    Integer getAnswerSeconds();

    String getAdoption();

    String getRating();

    /** 보냈거나(도우미) 답이 왔으면 1 — 답률의 분모. */
    Integer getAsked();

    /** 코디 확인 표지(V1239). off_topic이 든 답은 끝낸 일(완료)로 세지 않는다. */
    String getChecks();

    /** 그 답에 코디가 쓴 토큰(V1240, 세는 곳이 없으면 null). */
    Integer getCodiTokens();
  }

  @Query(value = """
      SELECT a.assistant_id AS assistantId, a.assistant_name AS assistantName, r.category AS category, a.state AS state,
             a.answer_seconds AS answerSeconds, a.adoption AS adoption, a.rating AS rating,
             CASE WHEN a.sent_at IS NOT NULL OR a.answer_post_id IS NOT NULL THEN 1 ELSE 0 END AS asked,
             a.checks AS checks, a.codi_tokens AS codiTokens
        FROM codi_ask_answers a JOIN codi_ask_runs r ON r.id = a.run_id
       WHERE r.owner_user_id = :owner AND r.status = 'DONE'
      """, nativeQuery = true)
  List<StatRow> statRows(@Param("owner") Long ownerUserId);
}
