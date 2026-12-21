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
    if (status === 413) return '파일이 너무 커요. 영상은 300MB, 그 밖은 10MB까지예요.';
    if (status === 422) return '영상을 나누지 못했어요. 다른 크기로 다시 해 보세요.';
    if (status === 503) return '지금은 처리할 수 없어요. 잠시 후 다시 시도해 주세요.';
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

  // 원장 첨부(📎): 서버와 같은 규칙. 영상은 파일 하나 300MB, 그 밖은 10MB, 글 하나에 5개.
  const MB = 1024 * 1024;
  const MAX_FILES = 5;
  const OTHER_MAX = 10 * MB;
  const VIDEO_MAX = 300 * MB;
  // 한 요청에 담는 파일 합계 상한(서버 multipart 요청 305MB 안). 넘으면 글을 먼저 올리고 나머지를 그 글에 이어 붙인다.
  const REQUEST_MAX = 300 * MB;
  // 「30MB로 나누기」 기준(다른 AI가 받는 파일 크기).
  const SPLIT_MB = 30;
  const FOLD_CHARS = 120;
  const VIDEO_EXT = Object.freeze(['mp4', 'mov', 'webm']);
  const FILE_EXT = Object.freeze(['xlsx', 'xls', 'csv', 'pdf', 'jpg', 'jpeg', 'png', ...VIDEO_EXT]);
  // 파일 형식(MIME) → 확장자. 안드로이드 갤러리가 확장자 없는 이름을 줄 때 올릴 이름을 만든다.
  const TYPE_EXT = Object.freeze({
    'video/mp4': 'mp4', 'video/quicktime': 'mov', 'video/webm': 'webm',
    'image/jpeg': 'jpg', 'image/png': 'png', 'application/pdf': 'pdf', 'text/csv': 'csv',
    'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet': 'xlsx', 'application/vnd.ms-excel': 'xls'
  });
  // 고르기 창 accept: 확장자만 쓰면 안드로이드가 사진·문서 고르기만 열고 영상을 숨긴다(원장 실사용 2026-12-14, 폴드6).
  // 형식(MIME)을 함께 적는다. 서버는 그대로 파일 내용으로 다시 검사한다.
  const ACCEPT = ['image/jpeg', 'image/png', 'video/*', 'video/mp4', 'video/quicktime', 'video/webm', 'application/pdf',
    'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet', 'application/vnd.ms-excel', 'text/csv',
    ...FILE_EXT.map(ext => '.' + ext)].join(',');
  // 「동영상」 단추 전용: 영상만 고르게 하면 안드로이드 갤러리가 영상 목록으로 열린다.
  const VIDEO_ACCEPT = 'video/*';

  function fileExt(name) {
    const match = /\.([A-Za-z0-9]+)$/.exec(String(name || ''));
    return match ? match[1].toLowerCase() : '';
  }
  function isVideoName(name) { return VIDEO_EXT.includes(fileExt(name)); }
  // 영상 파일인가: 형식이 video/* 이거나 이름이 mp4·mov·webm.
  function isVideoFile(file) {
    return String(file?.type || '').toLowerCase().startsWith('video/') || isVideoName(file?.name);
  }
  // 서버에 보낼 이름: 이름에 받을 수 있는 확장자가 없으면 형식으로 붙인다(「1000012345」+video/mp4 → 「1000012345.mp4」).
  function uploadName(file) {
    const name = String(file?.name || '').trim();
    if (FILE_EXT.includes(fileExt(name))) return name;
    const ext = TYPE_EXT[String(file?.type || '').toLowerCase()];
    if (!ext) return name;
    return (name || (ext === 'mp4' || ext === 'mov' || ext === 'webm' ? 'video' : 'file')) + '.' + ext;
  }

  // 「340KB」「12.5MB」.
  function sizeLabel(bytes) {
    const n = Math.max(0, Number(bytes) || 0);
    if (n < MB) return Math.max(1, Math.round(n / 1024)) + 'KB';
    const mb = n / MB;
    return (mb >= 100 ? Math.round(mb) : Math.round(mb * 10) / 10) + 'MB';
  }

  // 고른 파일 검사: 개수·형식·크기. 맞으면 '', 아니면 안내 한 줄.
  function checkFiles(files) {
    const list = Array.from(files || []);
    if (list.length > MAX_FILES) return '파일은 한 번에 ' + MAX_FILES + '개까지 올릴 수 있어요.';
    for (const file of list) {
      const name = uploadName(file);
      if (!FILE_EXT.includes(fileExt(name))) return (file?.name || '파일') + ': 엑셀·CSV·PDF·사진·영상(mp4·mov·webm)만 올릴 수 있어요.';
      if (!(Number(file.size) > 0)) return name + ': 빈 파일이에요.';
      const max = isVideoName(name) ? VIDEO_MAX : OTHER_MAX;
      if (file.size > max) return name + ': ' + (isVideoName(name) ? '영상은 300MB' : '파일은 10MB') + '까지 올릴 수 있어요.';
    }
    return '';
  }

  // 요청 하나에 담을 파일 묶음(합계 REQUEST_MAX 이하, 고른 순서 유지). 첫 묶음은 글과 함께, 나머지는 그 글에 이어 붙인다.
  function uploadBatches(files, limit = REQUEST_MAX) {
    const batches = [];
    let batch = [], total = 0;
    for (const file of Array.from(files || [])) {
      if (batch.length && total + file.size > limit) { batches.push(batch); batch = []; total = 0; }
      batch.push(file); total += file.size;
    }
    if (batch.length) batches.push(batch);
    return batches;
  }

  // 올리기 진행: 「올리는 중 45% (2/3)」.
  function progressLabel(loaded, total, step, steps) {
    const percent = total > 0 ? Math.min(100, Math.floor(loaded / total * 100)) : 0;
    return '올리는 중 ' + percent + '%' + (steps > 1 ? ' (' + step + '/' + steps + ')' : '');
  }

  // 글 첨부: 「첨부 N개」와 원장만 쓰는 주소. 영상은 재생 주소(href)와 내려받기 주소, 30MB가 넘으면 나누기 단추. 기간이 지난 파일은 주소 없이.
  function attachmentLinks(roomId, post) {
    const files = Array.isArray(post?.attachments) ? post.attachments : [];
    return {
      label: files.length ? '첨부 ' + files.length + '개' : '',
      files: files.map(file => {
        const href = file.available && Number.isInteger(roomId) && Number.isInteger(file.attachmentId)
          ? API + '/' + roomId + '/attachments/' + file.attachmentId : '';
        const video = String(file.contentType || '').startsWith('video/') || isVideoName(file.filename);
        return {
          attachmentId: file.attachmentId,
          name: String(file.filename || '파일'),
          size: sizeLabel(file.byteSize),
          href,
          video,
          downloadHref: href && video ? href + '?download=true' : href,
          splittable: !!href && video && Number(file.byteSize) > SPLIT_MB * MB
        };
      })
    };
  }

  // 영상 나누기 주소.
  function splitPath(roomId, attachmentId) {
    return '/' + roomId + '/attachments/' + attachmentId + '/split';
  }

  // 원장 화면은 최신 글부터 읽는다. oldestPostId가 있으면 그보다 오래된 글(「이전 글 더 보기」).
  function postsPath(roomId, oldestPostId) {
    return '/' + roomId + '?newest=true' + (oldestPostId > 0 ? '&before=' + oldestPostId : '');
  }

  // 아래로 내려갈 거리가 남았을 때만 ↓ 단추를 보인다(맨 아래 근처면 숨김).
  function outsideSheet(rect, x, y) {
    return !!rect && (x < rect.left || x > rect.right || y < rect.top || y > rect.bottom);
  }
  function farFromBottom(box, margin = 160) {
    return !!box && box.scrollHeight - box.scrollTop - box.clientHeight > margin;
  }

  // 실패: 안내 문장 + 상태 코드(연결 끊김은 0). 코디 대화의 영상 카드가 상태별로 다르게 안내한다.
  function failed(status, message) {
    const error = new Error(message || failure(status));
    error.status = status;
    return error;
  }
  async function call(path, options) {
    const response = await fetch(API + path, { credentials: 'same-origin', cache: 'no-store', ...(options || {}) });
    if (!response.ok) throw failed(response.status);
    return response.status === 204 ? null : response.json();
  }
  const json = (method, body) => ({ method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });

  // multipart 한 번(XHR: 올리기 진행률을 받는다). onProgress(loaded, total).
  function send(path, form, onProgress) {
    return new Promise((resolve, reject) => {
      const xhr = new root.XMLHttpRequest();
      xhr.open('POST', API + path);
      xhr.withCredentials = true;
      xhr.responseType = 'json';
      xhr.upload.onprogress = event => { if (event.lengthComputable && onProgress) onProgress(event.loaded, event.total); };
      xhr.onload = () => (xhr.status >= 200 && xhr.status < 300 ? resolve(xhr.response) : reject(failed(xhr.status)));
      xhr.onerror = () => reject(failed(0, '연결이 끊겼어요. 다시 올려 주세요.'));
      xhr.send(form);
    });
  }

  // 원장 글 + 파일 올리기. 합계가 크면 글을 먼저 올리고 나머지를 그 글에 이어 붙인다.
  // onProgress(loaded, total, step, steps). 돌려주는 값: 올린 글(attachments에 이어 붙인 파일까지).
  async function uploadPost(roomId, files, text, onProgress) {
    const batches = uploadBatches(files);
    const first = new root.FormData();
    first.append('requestId', root.crypto.randomUUID());
    if (text) first.append('body', text);
    for (const file of batches[0]) first.append('files', file, uploadName(file));
    const step = i => (loaded, total) => onProgress?.(loaded, total, i + 1, batches.length);
    const saved = await send('/' + roomId + '/posts', first, step(0));
    const attachments = Array.isArray(saved?.attachments) ? saved.attachments.slice() : [];
    for (let i = 1; i < batches.length; i++) {
      const more = new root.FormData();
      for (const file of batches[i]) more.append('files', file, uploadName(file));
      attachments.push(...(await send('/' + roomId + '/posts/' + saved.postId + '/attachments', more, step(i)) || []));
    }
    return { ...saved, attachments };
  }

  // 영상 첨부 나누기(targetMb 이하 조각, 같은 방 새 글). 돌려주는 값: { parts, ... }.
  function splitVideo(roomId, attachmentId, targetMb = SPLIT_MB) {
    return call(splitPath(roomId, attachmentId), json('POST', { targetMb }));
  }
  // 비서방에서 올린 뒤 나눌 영상(원장 실사용 2026-12-15): SPLIT_MB보다 큰 영상마다 올린 글의 첨부 번호.
  function splitTargets(files, post, splitMb = SPLIT_MB) {
    const attachments = Array.isArray(post?.attachments) ? post.attachments : [];
    const ids = [];
    for (const file of Array.isArray(files) ? files : []) {
      if (!isVideoFile(file) || !(Number(file.size) > splitMb * MB)) continue;
      const free = a => a?.attachmentId != null && !ids.includes(a.attachmentId);
      const found = attachments.find(a => free(a) && a.filename === uploadName(file))
        || attachments.find(a => free(a) && (String(a.contentType || '').startsWith('video/') || isVideoName(a.filename)));
      if (found?.attachmentId != null) ids.push(found.attachmentId);
    }
    return ids;
  }

  // 올린 뒤 한 줄: 「올렸어요」 · 「올렸어요 · 4조각으로 나눴어요」 · 나누기 실패면 그 사실.
  function uploadDoneMessage(parts, splitFailed, splitMb = SPLIT_MB) {
    let text = '올렸어요.';
    if (splitFailed) text += ' ' + splitMb + 'MB로 나누지 못했어요. 영상 글의 「나누기」를 다시 눌러 주세요.';
    else if (Number(parts) > 1) text += ' ' + splitMb + 'MB 이하 ' + parts + '조각으로 나눴어요.';
    return text;
  }

  // 원장 방 목록(최근 활동 순)과 기본 방(없으면 서버가 만든다).
  function listRooms() { return call(''); }
  function defaultRoom() { return call('/default', { method: 'POST' }); }

  // 접을 글: 원장 글이 아니고 길면(세 줄 넘게 보일 만큼).
  function foldBody(post, limit = FOLD_CHARS) {
    if (!post || post.authorKind === 'OWNER') return false;
    const text = String(post.body || '');
    return text.length > limit || text.split('\n').length > 3;
  }

  const api = { foldBody, summaryPrompt, authorChip, timeLabel, failure, instructionText, linkLine, visibleLinks, attachmentLinks,
    postsPath, farFromBottom, outsideSheet, fileExt, isVideoName, isVideoFile, uploadName, sizeLabel, checkFiles, uploadBatches,
    progressLabel, splitPath, uploadPost, splitVideo, listRooms, defaultRoom, splitTargets, uploadDoneMessage,
    LINK_STATUS, API, ACCEPT, VIDEO_ACCEPT, MAX_FILES, OTHER_MAX, VIDEO_MAX, REQUEST_MAX, SPLIT_MB, MB };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (!root || !root.document) return;
  root.codiAssistantRoom = api;

  const doc = root.document;
  const $ = id => doc.getElementById(id);
  const dialog = $('codiRoom'), opener = $('codiRoomOpen');
  if (!dialog || !opener) return;
  const listView = $('codiRoomListView'), roomView = $('codiRoomView'), status = $('codiRoomStatus');
  const list = $('codiRoomList'), postsBox = $('codiRoomPosts'), more = $('codiRoomMore');
  const toBottom = $('codiRoomToBottom');
  let current = null, oldestPostId = 0, busy = false, serverHasMore = false;
  const FIRST_POSTS = 10;

  function say(text) { status.textContent = text || ''; }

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
    meta.textContent = '#' + post.postId + (post.replyTo ? ' → #' + post.replyTo : '') + ' · ' + timeLabel(post.createdAt);
    const remove = doc.createElement('button');
    remove.type = 'button';
    remove.className = 'codi-room-remove';
    remove.textContent = '지우기';
    remove.setAttribute('aria-label', '#' + post.postId + ' 글 지우기');
    remove.addEventListener('click', async () => {
      if (busy || !current || !root.confirm('이 글을 지울까요? 되돌릴 수 없어요.')) return;
      busy = true;
      try { await call('/' + current.roomId + '/posts/' + post.postId, { method: 'DELETE' }); item.remove(); say('글을 지웠어요.'); }
      catch (error) { say(error.message); } finally { busy = false; }
    });
    head.append(chip, meta, remove);
    const body = doc.createElement('p');
    body.textContent = post.body;
    item.append(head, body);
    // 비서 글은 세 줄로 짧게 접고 「전체 보기」로 펼친다(원장 실사용 2026-12-15). 원장 글은 그대로.
    if (foldBody(post)) {
      body.classList.add('is-folded');
      const toggle = doc.createElement('button');
      toggle.type = 'button';
      toggle.className = 'codi-room-unfold';
      toggle.textContent = '전체 보기';
      toggle.addEventListener('click', () => {
        const folded = body.classList.toggle('is-folded');
        toggle.textContent = folded ? '전체 보기' : '접기';
      });
      item.append(toggle);
    }
    const attached = attachmentLinks(current?.roomId, post);
    if (attached.label) {
      const box = doc.createElement('div');
      box.className = 'codi-room-files';
      const title = doc.createElement('small');
      title.textContent = attached.label;
      box.append(title);
      for (const file of attached.files) {
        if (file.video && file.href) {
          const player = doc.createElement('video');
          player.controls = true;
          player.preload = 'metadata';
          player.playsInline = true;
          player.src = file.href;
          player.className = 'codi-room-video';
          box.append(player);
        }
        const line = doc.createElement(file.downloadHref ? 'a' : 'span');
        line.textContent = file.name + ' · ' + file.size + (file.href ? '' : ' · 기간 지남');
        if (file.downloadHref) { line.href = file.downloadHref; line.setAttribute('download', file.name); }
        box.append(line);
        if (file.splittable) {
          const split = doc.createElement('button');
          split.type = 'button';
          split.className = 'codi-room-split';
          split.textContent = '30MB로 나누기';
          split.addEventListener('click', async () => {
            if (busy || !current || !root.confirm(file.name + '을(를) 30MB 이하 조각으로 나눠 새 글에 올릴까요? 원본은 그대로 남아요.')) return;
            busy = true; split.disabled = true; say('영상을 나누는 중…');
            try {
              const done = await splitVideo(current.roomId, file.attachmentId, SPLIT_MB);
              await loadPosts(true);
              say(done.parts + '개로 나눠 올렸어요.');
            } catch (error) { say(error.message); split.disabled = false; } finally { busy = false; }
          });
          box.append(split);
        }
      }
      item.append(box);
    }
    return item;
  }

  async function loadPosts(reset) {
    if (reset) { postsBox.replaceChildren(); oldestPostId = 0; }
    const page = await call(postsPath(current.roomId, oldestPostId));
    current = page.room;
    $('codiRoomName').textContent = current.title + (current.status === 'CLOSED' ? ' (닫힘)' : '');
    $('codiRoomTopic').textContent = current.topic || '';
    // 처음 열 때는 최근 FIRST_POSTS개만 보이고, 나머지는 「이전 글 더 보기」로(원장 실사용 2026-12-15: 지난 글이 많아 정신없음).
    page.posts.forEach((post, i) => {
      const item = renderPost(post);
      if (reset && i >= FIRST_POSTS) item.hidden = true;
      postsBox.append(item);
    });
    if (page.posts.length) oldestPostId = page.posts[page.posts.length - 1].postId;
    serverHasMore = !!page.hasMore;
    more.hidden = !serverHasMore && !postsBox.querySelector(':scope > [hidden]');
    $('codiRoomWrite').hidden = current.status !== 'OPEN';
    $('codiRoomCloseRoom').hidden = current.status !== 'OPEN';
    if (!postsBox.childElementCount) say('아직 글이 없어요. 연결한 AI에게 「비서방 읽고 의견 올려 줘」라고 말해 보세요.');
    syncToBottom();
  }

  // ↓ 단추: 방 화면에서 아래로 내려갈 거리가 있을 때만 보이고, 누르면 맨 아래(글쓰기·링크)로 간다.
  function syncToBottom() {
    if (toBottom) toBottom.hidden = roomView.hidden || !farFromBottom(dialog);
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
      const text = link.phoneControl
        ? link.url + '\n이 일회용 등록 링크를 내장 브라우저에서 열고 「이 브라우저에서 코디 손 연결」을 누른 뒤 이동한 제어 페이지 주소를 저장해 줘. 원장님이 승인한 앱만 화면을 읽고 한 동작씩 제어해. 다른 비서에게 등록 링크를 전달하거나 비서방에 올리지 마. 실제 성공 결과만 보고해.'
        : instructionText(link.label, link.url);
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
    try { await loadPosts(true); dialog.scrollTop = 0; syncToBottom(); } catch (error) { say(error.message); }
    // 링크 칸은 늘 펼쳐 둔다(비상시 바로 쓰기). 접혀 있었다면 펼칠 때 toggle 이벤트가 목록을 읽는다.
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
  // 코디 대화의 영상 카드 「비서방 열기」: 그 방을 바로 연다.
  root.codiOpenRoom = room => { if (!dialog.open) dialog.showModal(); return showRoom(room); };
  $('codiRoomClose').addEventListener('click', () => dialog.close());
  dialog.addEventListener('click', (event) => {
    if (event.target === dialog && outsideSheet(dialog.getBoundingClientRect(), event.clientX, event.clientY)) dialog.close();
  });
  $('codiRoomBack').addEventListener('click', () => { void showList(); if (toBottom) toBottom.hidden = true; });
  dialog.addEventListener('scroll', syncToBottom, { passive: true });
  toBottom?.addEventListener('click', () => dialog.scrollTo({ top: dialog.scrollHeight, behavior: 'smooth' }));
  more.addEventListener('click', async () => {
    const folded = Array.from(postsBox.querySelectorAll(':scope > [hidden]'));
    if (folded.length) { folded.forEach(item => { item.hidden = false; }); more.hidden = !serverHasMore; return; }
    try { await loadPosts(false); } catch (error) { say(error.message); }
  });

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

  // 📎 첨부·🎬 동영상: 고른 파일(이름·크기)을 보이고, 올릴 때 진행률을 보인다.
  const picker = $('codiRoomFiles'), videoPicker = $('codiRoomVideos'), chosenBox = $('codiRoomChosen'), progress = $('codiRoomProgress');
  // 올리기 진행·결과는 올리기 단추 바로 아래에 보인다(화면 맨 아래 상태 줄은 링크 칸 밑이라 보이지 않았다, 원장 실사용 2026-12-15).
  const writeStatus = $('codiRoomWriteStatus');
  // 올린 뒤에는 글 목록 맨 위(새 글)로 올라가므로, 결과 한 줄을 글 목록 위에도 같이 보인다(원장 실사용 2026-12-15).
  const resultTop = $('codiRoomResult');
  function sayWrite(text) {
    if (writeStatus) writeStatus.textContent = text || ''; else say(text);
    if (resultTop) resultTop.textContent = text || '';
  }
  let chosen = [];
  if (picker) picker.accept = ACCEPT;
  if (videoPicker) videoPicker.accept = VIDEO_ACCEPT;
  function showChosen() {
    if (!chosenBox) return;
    chosenBox.replaceChildren();
    for (const file of chosen) {
      const item = doc.createElement('li');
      item.textContent = file.name + ' · ' + sizeLabel(file.size);
      chosenBox.append(item);
    }
    chosenBox.hidden = !chosen.length;
  }
  $('codiRoomAttach')?.addEventListener('click', () => picker?.click());
  $('codiRoomVideo')?.addEventListener('click', () => videoPicker?.click());
  for (const field of [picker, videoPicker].filter(Boolean)) {
    field.addEventListener('change', () => {
      const files = Array.from(field.files || []);
      const problem = checkFiles(files);
      chosen = problem ? [] : files;
      if (problem) field.value = '';
      showChosen();
      sayWrite(problem);
    });
  }

  // 올리고, 30MB보다 큰 영상은 바로 30MB 이하로 나눈다. 돌려주는 값: 결과 한 줄.
  async function postWithFiles(text) {
    const files = chosen;
    const post = await uploadPost(current.roomId, files, text, (loaded, total, step, steps) => {
      if (progress) { progress.hidden = false; progress.value = Math.floor(loaded / total * 100); }
      sayWrite(progressLabel(loaded, total, step, steps));
    });
    const targets = splitTargets(files, post);
    let parts = 0, splitFailed = false;
    for (const id of targets) {
      if (progress) progress.hidden = true;
      sayWrite('올렸어요. ' + SPLIT_MB + 'MB 이하로 나누는 중…');
      try { parts += Number((await splitVideo(current.roomId, id))?.parts) || 0; }
      catch (error) { if (error?.status !== 409) splitFailed = true; }
    }
    return uploadDoneMessage(parts, splitFailed);
  }

  $('codiRoomWrite').addEventListener('submit', async event => {
    event.preventDefault();
    const field = $('codiRoomBody'), text = field.value.trim();
    if (busy || !current || (!text && !chosen.length)) return;
    busy = true;
    let done = '';
    try {
      if (chosen.length) done = await postWithFiles(text);
      else await call('/' + current.roomId + '/posts', json('POST', { requestId: root.crypto.randomUUID(), body: text }));
      field.value = '';
      chosen = [];
      if (picker) picker.value = '';
      if (videoPicker) videoPicker.value = '';
      showChosen();
      sayWrite(done);
      await loadPosts(true);
      dialog.scrollTo?.({ top: 0, behavior: 'smooth' });
    } catch (error) { sayWrite('올리지 못했어요. ' + (error.message || '')); } finally {
      busy = false;
      if (progress) progress.hidden = true;
    }
  });

  $('codiRoomCloseRoom').addEventListener('click', async () => {
    if (busy || !current || !root.confirm('이 방을 닫을까요? 닫으면 AI가 더 글을 올리지 못해요.')) return;
    busy = true;
    try { await call('/' + current.roomId + '/close', { method: 'POST' }); await loadPosts(true); say('방을 닫았어요.'); }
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

  $('codiRoomPhoneLinkForm')?.addEventListener('submit', async event => {
    event.preventDefault();
    const provider = $('codiRoomPhoneProvider').value;
    const options = Array.from($('codiRoomPhoneApps').selectedOptions);
    if (!options.length) return;
    const name = provider === 'bird' ? '네이버 버드' : '피클';
    if (!root.confirm(name + ' 내장 브라우저에 다음 앱의 지속 화면 글 조회 및 직접 조작 권한을 허용할까요?\n'
        + options.map(o => o.textContent).join(', ') + '\n같은 비서의 이전 웹 손 연결은 해제됩니다. 코디 손을 끄거나 링크 목록에서 해제할 수 있습니다.')) return;
    await makeLinks('/phone-links', { provider, packages: options.map(o => o.value), confirmed: true });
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
