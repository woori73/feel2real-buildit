-- 비서방 링크 되살리기(2026-12-14 운영, 한 번만): 「비서들에게 묻기」가 링크를 새로 만들 때마다 같은 이름의 켜진 링크를 꺼서
-- 원장이 다른 비서 앱에 붙여 둔 링크가 「꺼졌거나 기간이 지났습니다」가 됐다. 코드는 issueKeepingOthers로 고쳤고, 이 파일은
-- 그때 묻기 때문에만 꺼진 링크를 다시 켠다(원장이 링크를 다시 만들지 않아도 되게).
--
-- 되살리는 링크 L (모두 만족):
--   L.revoked_at이 있고, 아직 만료 전(expires_at > 지금, 시각은 UTC 벽시계로 저장되므로 UTC_TIMESTAMP)이며, 방이 OPEN이다.
--   같은 방·같은 이름의 더 새 링크 N이 있고, N.created_at이 L.revoked_at과 2초 안이다(옛 issue는 같은 시각으로 끄고 만들었다).
--   같은 원장·같은 방의 묻기 한 번(codi_ask_runs)이 N.created_at과 10초 안에 시작했다(묻기는 링크를 만든 직후 run을 저장한다).
-- 원장이 메뉴에서 끈 링크(새 링크 없음)·직접 「새 링크」로 바꾼 링크(맞는 묻기 없음)·만료된 링크·닫힌 방은 건드리지 않는다.
-- 새 링크 N도 그대로 켜 둔다(옛 주소와 새 주소 모두 열린다).
--
-- MySQL은 UPDATE 대상 표를 하위 질의에서 바로 읽지 못하므로, DISTINCT 파생 표로 먼저 id를 고른다(파생 표가 합쳐지지 않게).
UPDATE assistant_room_links
SET revoked_at = NULL
WHERE id IN (
  SELECT id FROM (
    SELECT DISTINCT l.id AS id
    FROM assistant_room_links l
    JOIN assistant_rooms r ON r.id = l.room_id AND r.status = 'OPEN'
    JOIN assistant_room_links n ON n.room_id = l.room_id AND n.label = l.label AND n.id > l.id
      AND ABS(TIMESTAMPDIFF(MICROSECOND, n.created_at, l.revoked_at)) <= 2000000
    JOIN codi_ask_runs a ON a.owner_user_id = r.owner_user_id AND a.room_id = l.room_id
      AND ABS(TIMESTAMPDIFF(MICROSECOND, a.created_at, n.created_at)) <= 10000000
    WHERE l.revoked_at IS NOT NULL
      AND l.expires_at > UTC_TIMESTAMP(6)
  ) AS restorable
);
