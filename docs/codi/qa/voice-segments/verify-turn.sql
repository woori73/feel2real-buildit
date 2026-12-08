-- Authorized operator sets @codi_room_id to the affected conversation ID in the same session.
-- Only if the quoted response matches exactly one turn in the incident window, examine its predecessors.
SET SESSION time_zone = '+00:00';
START TRANSACTION READ ONLY;
WITH incident AS (
  SELECT MIN(id) AS id FROM codi_agent_turns
  WHERE room_id = @codi_room_id
    AND created_at BETWEEN '2026-12-08 07:12:00' AND '2026-12-08 07:42:00'
    AND reply LIKE '%조회 결과%' AND reply LIKE '%이 대화에서 도구%'
  HAVING COUNT(*) = 1
), earlier AS (
  SELECT t.id, t.reply, t.tool_steps FROM codi_agent_turns t JOIN incident i ON t.id < i.id
  WHERE t.room_id = @codi_room_id AND t.question <> ''
  ORDER BY t.id DESC LIMIT 4
)
SELECT ROW_NUMBER() OVER (ORDER BY id DESC) AS preceding_turn,
       REGEXP_LIKE(reply, '[0-9][0-9,.]*[[:space:]]*(명|건|원|회|%)') AS contains_numeric_claim,
       COALESCE(JSON_LENGTH(tool_steps), 0) AS logged_steps,
       EXISTS (SELECT 1 FROM JSON_TABLE(tool_steps, '$[*]'
         COLUMNS(status VARCHAR(16) PATH '$.status')) s WHERE s.status='done') AS has_completed_tool
FROM earlier ORDER BY preceding_turn;
ROLLBACK;
