// 코디 ☰ 메뉴 「비서방」: 원장이 연결한 AI 비서들(Claude 앱·ChatGPT 등)이 F2R에 올린 글을 보고,
// 「원장」으로 글을 쓰고, 방을 닫거나 지운다. 「코디에게 정리 부탁」은 보통 코디 대화로 보낸다(코디가 비서방 읽기 도구로 전체를 읽는다).
(function (root) {
  'use strict';
  const API = '/api/dashboard/codi-agent/assistant-rooms';
  const KIND_LABEL = Object.freeze({ AI_CONNECTOR: 'AI', AI_LINK: '비서', OWNER: '원장', CODI: '코디', RELAYED: '코디 전달' });
  const LINK_STATUS = Object.freeze({ ACTIVE: '켜짐', REVOKED: '꺼짐', EXPIRED: '만료' });

  // 코디에게 보낼 정리 요청 문장. 방 번호를 넣어 코디가 assistant_room_read로 처음부터 끝까지 읽게 한다.
  function summaryPrompt(room) {
    if (!room || !Number.isSafeInteger(room.roomId)) return '';
    const title = String(room.title || '').replace(/\s+/g, ' ').trim().slice(0, 100);
    return '비서방 「' + title + '」(roomId ' + room.roomId + ')의 대화를 assistant_room_read로 처음부터 끝까지 읽고 정리해 줘. '
      + '① 한눈에 요약 ② 누가 무엇을 제안했는지(이름별) ③ 아직 정하지 못한 질문 ④ 누가 어떤 일을 맡으면 좋을지 나누기.';
  }

  // 글쓴이 칩 글자: AI는 스스로 밝힌 이름, 연결 이름이 다르면 괄호로 함께 보인다.
  function authorChip(post) {
    const label = String(post?.authorLabel || KIND_LABEL[post?.authorKind] || '?');
    if (post?.authorKind === 'AI_LINK') return label + ' (링크)';
    const client = String(post?.mcpClientName || '').trim();
    if (post?.authorKind !== 'AI_CONNECTOR' || !client || client.toLowerCase().includes(label.toLowerCase())) return label;
    return label + ' (' + client + ')';
  }

  // 서버가 주는 한국 시각(ISO, +09:00) → 「12.10 14:03」.
  function timeLabel(iso) {
    const match = /^\d{4}-(\d{2})-(\d{2})T(\d{2}):(\d{2})/.exec(String(iso || ''));
    return match ? Number(match[1]) + '.' + Number(match[2]) + ' ' + match[3] + ':' + match[4] : '';
  }

  // 실패 안내(서버 오류 본문은 비어 있을 수 있어 상태 코드로 안내한다).
  function failure(status) {
    if (status === 400) return '글을 확인해 주세요. 본문은 4000자, 방 이름은 100자까지예요.';
    if (status === 403) return '원장 계정에서만 쓸 수 있어요. 다시 로그인해 주세요.';
    if (status === 404) return '비서방을 찾을 수 없어요. 목록을 새로 열어 주세요.';
    if (status === 409) return '닫힌 방이거나 이미 처리된 요청이에요.';
    return '잠시 후 다시 시도해 주세요.';
  }

  // 비서에게 링크와 함께 붙여 넣을 안내문(비서 앱의 반복 작업으로 등록하기 좋게 짧게).
  function instructionText(label, url) {
    const name = String(label || '').trim();
    return url + '\n이 링크를 열어 비서방 글을 모두 읽고, ' + name + ' 이름으로 의견을 남겨 줘. '
      + '새 글이 없으면 아무것도 올리지 마. 학생 이름·전화번호·비밀번호는 쓰지 마. 잘 되면 매시간 반복 작업으로 등록해 줘.';
  }

  // 링크 목록 한 줄: 「피클 · 켜짐 · 만든 날 12.10 14:03 · 마지막 사용 12.10 15:00 · ~1.9 14:03」.
  function linkLine(link) {
    return [String(link?.label || '?'), LINK_STATUS[link?.status] || String(link?.status || ''),
      '만든 날 ' + timeLabel(link?.createdAt),
      link?.lastUsedAt ? '마지막 사용 ' + timeLabel(link.lastUsedAt) : '아직 안 씀',
      '~' + timeLabel(link?.expiresAt)].join(' · ');
  }

  // 비서방 목록에는 지금 쓰는 링크만 보인다(삭제한 비서·만료된 링크는 목록에서 사라진다).
  function visibleLinks(list) {
    return (Array.isArray(list) ? list : []).filter(link => link?.status === 'ACTIVE');
  }

  // 글 첨부(바깥 비서가 사이트에서 내려받아 돌려준 파일): 「첨부 N개」와 원장만 쓰는 내려받기 주소. 기간이 지난 파일은 주소 없이.
  function attachmentLinks(roomId, post) {
    const files = Array.isArray(post?.attachments) ? post.attachments : [];
    return {
      label: files.length ? '첨부 ' + files.length + '개' : '',
      files: files.map(file => ({
        name: String(file.filename || '파일'),
        size: Math.max(1, Math.round(Number(file.byteSize || 0) / 1024)) + 'KB',
        href: file.available && Number.isInteger(roomId) && Number.isInteger(file.attachmentId)
          ? API + '/' + roomId + '/attachments/' + file.attachmentId : ''
      }))
    };
  }

  // 처음 여는 최신 글 수(원장 지시 2026-12-14: 비서방을 열면 가장 최신 글이 먼저).
  const RECENT = 30;

  // 최신 순 글 한 쪽 주소. beforePostId가 있으면 그 글보다 앞선 글(「이전 글 더 보기」).
  function recentPath(roomId, beforePostId) {
    return '/' + roomId + '/posts?limit=' + RECENT + (Number.isSafeInteger(beforePostId) && beforePostId > 0 ? '&beforePostId=' + beforePostId : '');
  }

  // 화면 글 목록(최신 글이 맨 위)에 새로 받은 글을 합친다. 같은 글은 한 번만.
  // newer: 서버가 오래된 순으로 준 새 글 → 맨 위로(가장 최신이 첫째), older: 최신 순으로 준 이전 글 → 맨 아래로.
  function mergeFeed(shown, incoming, where) {
    const list = Array.isArray(shown) ? shown : [];
    const seen = new Set(list.map(post => post.postId));
    const fresh = (Array.isArray(incoming) ? incoming : []).filter(post => post && !seen.has(post.postId) && seen.add(post.postId));
    if (where === 'newer') return fresh.sort((a, b) => b.postId - a.postId).concat(list);
    return list.concat(fresh.sort((a, b) => b.postId - a.postId));
  }

  // 답글 표시 「#531 → #530」. 대상 글이 화면에 없어도(이전 글·지운 글) 번호 글자로 보인다.
  function postMeta(post) {
    return '#' + post.postId + (post.replyTo ? ' → #' + post.replyTo : '') + ' · ' + timeLabel(post.createdAt);
  }

  const api = { summaryPrompt, recentPath, mergeFeed, postMeta, RECENT, authorChip, timeLabel, failure, instructionText, linkLine, visibleLinks, attachmentLinks, LINK_STATUS, API };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (!root || !root.document) return;
  root.codiAssistantRoom = api;

  const doc = root.document;
  const $ = id => doc.getElementById(id);
  const dialog = $('codiRoom'), opener = $('codiRoomOpen');
  if (!dialog || !opener) return;
  const listView = $('codiRoomListView'), roomView = $('codiRoomView'), status = $('codiRoomStatus');
  const list = $('codiRoomList'), postsBox = $('codiRoomPosts'), more = $('codiRoomMore');
  // feed: 화면에 보이는 글(최신 글이 맨 위). older: 「이전 글 더 보기」 커서. newest: 새 글 확인 기준(본 글 가운데 가장 큰 번호).
  let current = null, feed = [], older = null, newest = 0, busy = false;

  function say(text) { status.textContent = text || ''; }
  async function call(path, options) {
    const response = await fetch(API + path, { credentials: 'same-origin', cache: 'no-store', ...(options || {}) });
    if (!response.ok) throw new Error(failure(response.status));
    return response.status === 204 ? null : response.json();
  }
  const json = (method, body) => ({ method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });

  async function showList() {
    current = null; roomView.hidden = true; listView.hidden = false; say('불러오는 중…');
    try {
      const rooms = await call('');
      list.replaceChildren();
      for (const room of rooms) {
        const item = doc.createElement('li');
        const open = doc.createElement('button');
        open.type = 'button';
        open.className = 'codi-room-item';
        open.textContent = room.title + (room.status === 'CLOSED' ? ' · 닫힘' : '') + ' · ' + timeLabel(room.updatedAt);
        open.addEventListener('click', () => void showRoom(room));
        item.append(open);
        list.append(item);
      }
      say(rooms.length ? '' : '아직 비서방이 없어요. Claude 앱이나 ChatGPT에서 「비서방 만들어서 의논해」라고 하거나 여기서 만드세요.');
    } catch (error) { say(error.message); }
  }

  function renderPost(post) {
    const item = doc.createElement('li');
    item.className = 'codi-room-post codi-room-' + String(post.authorKind || '').toLowerCase();
    const head = doc.createElement('div');
    head.className = 'codi-room-post-head';
    const chip = doc.createElement('span');
    chip.className = 'codi-room-chip';
    chip.textContent = authorChip(post);
    const meta = doc.createElement('small');
    meta.textContent = postMeta(post);
    const remove = doc.createElement('button');
    remove.type = 'button';
    remove.className = 'codi-room-remove';
    remove.textContent = '지우기';
    remove.setAttribute('aria-label', '#' + post.postId + ' 글 지우기');
    remove.addEventListener('click', async () => {
      if (busy || !current || !root.confirm('이 글을 지울까요? 되돌릴 수 없어요.')) return;
      busy = true;
      try {
        await call('/' + current.roomId + '/posts/' + post.postId, { method: 'DELETE' });
        feed = feed.filter(shown => shown.postId !== post.postId); item.remove(); say('글을 지웠어요.');
      }
      catch (error) { say(error.message); } finally { busy = false; }
    });
    head.append(chip, meta, remove);
    const body = doc.createElement('p');
    body.textContent = post.body;
    item.append(head, body);
    const attached = attachmentLinks(current?.roomId, post);
    if (attached.label) {
      const box = doc.createElement('div');
      box.className = 'codi-room-files';
      const title = doc.createElement('small');
      title.textContent = attached.label;
      box.append(title);
      for (const file of attached.files) {
        const line = doc.createElement(file.href ? 'a' : 'span');
        line.textContent = file.name + ' · ' + file.size + (file.href ? '' : ' · 기간 지남');
        if (file.href) { line.href = file.href; line.setAttribute('download', file.name); }
        box.append(line);
      }
      item.append(box);
    }
    return item;
  }

  function showRoomHead(room) {
    current = room;
    $('codiRoomName').textContent = current.title + (current.status === 'CLOSED' ? ' (닫힘)' : '');
    $('codiRoomTopic').textContent = current.topic || '';
    $('codiRoomWrite').hidden = current.status !== 'OPEN';
    $('codiRoomCloseRoom').hidden = current.status !== 'OPEN';
  }

  function drawFeed() {
    postsBox.replaceChildren(...feed.map(renderPost));
    if (feed.length) newest = Math.max(newest, feed[0].postId);
    more.hidden = !older;
    if (!feed.length) say('아직 글이 없어요. 연결한 AI에게 「비서방 읽고 의견 올려 줘」라고 말해 보세요.');
  }

  // 처음 열 때: 가장 최신 글 30개를 최신 순으로(맨 위가 최신).
  async function loadPosts() {
    const id = current.roomId, page = await call(recentPath(id));
    if (current?.roomId !== id) return;
    showRoomHead(page.room);
    feed = mergeFeed([], page.posts, 'older'); older = page.olderBeforePostId ?? null; newest = 0;
    drawFeed();
  }

  // 「이전 글 더 보기」: 지금 보이는 가장 오래된 글 앞의 글 30개를 맨 아래에 붙인다.
  async function loadOlder() {
    if (!older) return;
    const id = current.roomId, page = await call(recentPath(id, older));
    if (current?.roomId !== id) return;
    feed = mergeFeed(feed, page.posts, 'older'); older = page.olderBeforePostId ?? null;
    drawFeed();
  }

  // 새 글 확인(글을 올린 뒤·열어 둔 동안): 본 글 다음 글을 맨 위에 붙인다. 너무 많이 쌓였으면 최신 30개로 다시 연다.
  async function loadNewer() {
    const id = current.roomId;
    if (!newest) {
      // 빈 방이었으면 최신 쪽을 다시 받는다(글이 없으면 화면·안내 글을 그대로 둔다).
      const first = await call(recentPath(id));
      if (current?.roomId !== id || !first.posts.length) return;
      showRoomHead(first.room);
      feed = mergeFeed([], first.posts, 'older'); older = first.olderBeforePostId ?? null;
      return drawFeed();
    }
    const page = await call('/' + id + '?after=' + newest);
    if (current?.roomId !== id) return;
    if (page.hasMore) return loadPosts();
    showRoomHead(page.room);
    if (!page.posts.length) return;
    feed = mergeFeed(feed, page.posts, 'newer');
    drawFeed();
  }

  async function loadLinks() {
    const box = $('codiRoomLinkList');
    box.replaceChildren();
    for (const link of visibleLinks(await call('/' + current.roomId + '/links'))) {
      const item = doc.createElement('li');
      const text = doc.createElement('span');
      text.textContent = linkLine(link);
      item.append(text);
      const off = doc.createElement('button');
      off.type = 'button';
      off.textContent = '삭제';
      off.addEventListener('click', async () => {
        if (busy || !root.confirm(link.label + '을(를) 비서방에서 삭제할까요? 그 비서는 더 읽거나 쓸 수 없어요. 필요하면 새 링크로 다시 부를 수 있어요.')) return;
        busy = true;
        try { await call('/' + current.roomId + '/links/' + link.linkId, { method: 'DELETE' }); await loadLinks(); say(link.label + '을(를) 비서방에서 삭제했어요.'); }
        catch (error) { say(error.message); } finally { busy = false; }
      });
      item.append(off);
      box.append(item);
    }
  }

  // 새로 만든 링크: 비서마다 주소·[복사]·[공유]·붙여 넣을 안내문. 이 화면을 닫으면 다시 볼 수 없다.
  function showNewLinks(issued) {
    const box = $('codiRoomLinkNewList');
    box.replaceChildren();
    for (const link of issued) {
      const text = instructionText(link.label, link.url);
      const item = doc.createElement('li');
      const title = doc.createElement('strong');
      title.textContent = link.label;
      const field = doc.createElement('textarea');
      field.readOnly = true; field.rows = 4; field.value = text;
      field.setAttribute('aria-label', link.label + ' 링크와 안내문');
      const actions = doc.createElement('div');
      actions.className = 'codi-room-actions';
      const copy = doc.createElement('button');
      copy.type = 'button'; copy.textContent = '복사';
      copy.addEventListener('click', async () => {
        try { await root.navigator.clipboard.writeText(text); say(link.label + ' 안내문을 복사했어요.'); }
        catch (_) { field.select(); say('글을 길게 눌러 복사해 주세요.'); }
      });
      const share = doc.createElement('button');
      share.type = 'button'; share.textContent = '공유';
      share.addEventListener('click', async () => {
        if (!root.navigator.share) { say('이 기기는 공유를 지원하지 않아요. 복사를 눌러 주세요.'); return; }
        try { await root.navigator.share({ title: '비서방 링크 · ' + link.label, text }); } catch (_) { /* 사용자가 닫음 */ }
      });
      actions.append(copy, share);
      item.append(title, field, actions);
      box.append(item);
    }
    $('codiRoomLinkNew').hidden = !issued.length;
  }

  async function showRoom(room) {
    current = room; listView.hidden = true; roomView.hidden = false; say('');
    showNewLinks([]);
    feed = []; older = null; newest = 0; postsBox.replaceChildren(); more.hidden = true;
    try { await loadPosts(); } catch (error) { say(error.message); }
    // 링크 칸은 늘 펼쳐 둔다. 접혀 있었다면 펼칠 때 toggle 이벤트가 목록을 읽는다.
    if ($('codiRoomLinks').open) loadLinks().catch(error => say(error.message));
    else $('codiRoomLinks').open = true;
  }

  // 「내 비서방」: 기본 방을 (없으면 서버가 만들어) 바로 연다. 따로 방을 만들 필요가 없다. 실패하면 방 목록으로.
  async function openDefault() {
    say('여는 중…');
    try { await showRoom(await call('/default', { method: 'POST' })); }
    catch (_) { await showList(); }
  }
  opener.addEventListener('click', () => {
    $('codiDrawer')?.close();
    if (!dialog.open) dialog.showModal();
    void openDefault();
  });
  root.codiOpenDefaultRoom = () => { if (!dialog.open) dialog.showModal(); return openDefault(); };
  $('codiRoomClose').addEventListener('click', () => dialog.close());
  $('codiRoomBack').addEventListener('click', () => void showList());
  more.addEventListener('click', async () => { try { await loadOlder(); } catch (error) { say(error.message); } });
  // 방을 열어 둔 동안 새 글을 맨 위에 붙인다(화면이 가려져 있으면 쉰다).
  root.setInterval(() => {
    if (!dialog.open || roomView.hidden || !current || doc.hidden || busy) return;
    loadNewer().catch(() => { /* 다음 확인에서 다시 */ });
  }, 20000);

  $('codiRoomNew').addEventListener('submit', async event => {
    event.preventDefault();
    const title = $('codiRoomNewTitle').value.trim();
    if (busy || !title) return;
    busy = true;
    try {
      const room = await call('', json('POST', { title, topic: $('codiRoomNewTopic').value.trim(), requestId: root.crypto.randomUUID() }));
      $('codiRoomNewTitle').value = ''; $('codiRoomNewTopic').value = '';
      await showRoom(room);
    } catch (error) { say(error.message); } finally { busy = false; }
  });

  $('codiRoomWrite').addEventListener('submit', async event => {
    event.preventDefault();
    const field = $('codiRoomBody'), text = field.value.trim();
    if (busy || !current || !text) return;
    busy = true;
    try {
      await call('/' + current.roomId + '/posts', json('POST', { requestId: root.crypto.randomUUID(), body: text }));
      field.value = '';
      await loadNewer();
    } catch (error) { say(error.message); } finally { busy = false; }
  });

  $('codiRoomCloseRoom').addEventListener('click', async () => {
    if (busy || !current || !root.confirm('이 방을 닫을까요? 닫으면 AI가 더 글을 올리지 못해요.')) return;
    busy = true;
    try { await call('/' + current.roomId + '/close', { method: 'POST' }); await loadPosts(); say('방을 닫았어요.'); }
    catch (error) { say(error.message); } finally { busy = false; }
  });

  $('codiRoomDelete').addEventListener('click', async () => {
    if (busy || !current || !root.confirm('방과 모든 글을 지울까요? 되돌릴 수 없어요.')) return;
    busy = true;
    try { await call('/' + current.roomId, { method: 'DELETE' }); await showList(); say('방을 지웠어요.'); }
    catch (error) { say(error.message); } finally { busy = false; }
  });

  $('codiRoomLinks').addEventListener('toggle', () => {
    if ($('codiRoomLinks').open && current) loadLinks().catch(error => say(error.message));
  });
  async function makeLinks(path, body) {
    if (busy || !current) return;
    busy = true;
    try {
      const made = await call('/' + current.roomId + path, body ? json('POST', body) : { method: 'POST' });
      showNewLinks(Array.isArray(made) ? made : [made]);
      await loadLinks();
      say('링크를 만들었어요. 지금 복사해 두세요.');
    } catch (error) { say(error.message); } finally { busy = false; }
  }
  $('codiRoomLinkDefaults').addEventListener('click', () => void makeLinks('/links/defaults'));
  $('codiRoomLinkForm').addEventListener('submit', async event => {
    event.preventDefault();
    const label = $('codiRoomLinkLabel').value.trim();
    if (!label) return;
    await makeLinks('/links', { label });
    $('codiRoomLinkLabel').value = '';
  });

  // 보통 코디 대화로 보낸다(코디 입력창을 채우고 보내기). 대화가 준비되지 않았으면 입력창만 채운다.
  $('codiRoomSummary').addEventListener('click', () => {
    if (!current) return;
    const input = $('codiWorkCommand'), form = $('codiWorkForm');
    if (!input || input.readOnly) { say('코디 대화가 준비되면 다시 눌러 주세요.'); return; }
    input.value = summaryPrompt(current);
    input.dispatchEvent(new Event('input', { bubbles: true }));
    dialog.close();
    form.requestSubmit();
  });
})(typeof window !== 'undefined' ? window : null);
