// 코디 대화에서 영상을 비서방으로(원장 실사용 2026-12-14): 대화 첨부로 고른 영상은 모델에 보내지 않고
// 「이 영상을 비서방에 올릴까요?」 카드를 띄운다. 방 고르기 · 남길 말 · 30MB 이하로 나누기 → 올리기(진행률) → 나누기 → 결과 한 줄.
// 코디가 room_video_upload_card 도구로 띄운 카드(보기 카드 ROOM_VIDEO_UPLOAD)는 [동영상 고르기]부터 시작한다.
// 올리기·나누기·방 목록은 codi_assistant_room.js(window.codiAssistantRoom)를 그대로 쓴다.
(function (root) {
  'use strict';
  const room = (typeof module !== 'undefined' && module.exports)
    ? require('./codi_assistant_room.js') : (root && root.codiAssistantRoom);
  const LAST_ROOM_KEY = 'codi.videoRoom.last';
  const DEFAULT_ROOM = 'default';

  // 30MB가 넘으면 「30MB 이하로 나누기」를 미리 켠다.
  function splitByDefault(bytes, splitMb = room.SPLIT_MB) {
    return Number(bytes) > splitMb * room.MB;
  }

  // 고를 방: 지난번에 올린 방이 열려 있으면 그 방, 아니면 최근 활동한 열린 방(목록은 최근 순). 열린 방이 없으면 'default'(서버가 만든다).
  function pickRoom(rooms, preferredId) {
    const open = (Array.isArray(rooms) ? rooms : []).filter(r => r && r.status === 'OPEN' && Number.isSafeInteger(r.roomId));
    const wanted = Number(preferredId);
    if (open.some(r => r.roomId === wanted)) return wanted;
    return open.length ? open[0].roomId : DEFAULT_ROOM;
  }

  // 방 고르기 줄: 열린 방만, 없으면 「내 비서방 (새로 만들기)」 하나.
  function roomOptions(rooms) {
    const open = (Array.isArray(rooms) ? rooms : []).filter(r => r && r.status === 'OPEN' && Number.isSafeInteger(r.roomId));
    return open.length ? open.map(r => ({ value: String(r.roomId), label: String(r.title || '비서방') }))
      : [{ value: DEFAULT_ROOM, label: '내 비서방 (새로 만들기)' }];
  }

  // 올린 글에서 나눌 영상 첨부 번호(같은 이름 우선, 없으면 첫 영상).
  function videoAttachmentId(post, filename) {
    const files = Array.isArray(post?.attachments) ? post.attachments : [];
    const videos = files.filter(f => String(f?.contentType || '').startsWith('video/') || room.isVideoName(f?.filename));
    const same = videos.find(f => f.filename === filename);
    return (same || videos[0])?.attachmentId ?? null;
  }

  // 결과 한 줄: 「비서방 「겨울 특강」에 올렸어요 · 6조각으로 나눴어요」.
  function resultMessage(title, parts, splitNote) {
    const name = String(title || '').replace(/\s+/g, ' ').trim() || '비서방';
    let text = '비서방 「' + name + '」에 올렸어요';
    if (Number(parts) > 1) text += ' · ' + parts + '조각으로 나눴어요';
    else if (splitNote) text += ' · ' + splitNote;
    return text;
  }

  // 실패 안내(쉬운 한국어). stage: 'upload' | 'split'.
  function errorMessage(status, stage) {
    if (status === 0) return '연결이 끊겼어요. 다시 시도해 주세요.';
    if (status === 413) return '영상이 너무 커요. 300MB까지 올릴 수 있어요.';
    if (stage === 'split' && status === 503) return '영상은 올렸어요. 나누기가 지금 바빠요. 잠시 뒤 다시 시도해 주세요.';
    if (stage === 'split' && status === 422) return '영상은 올렸어요. 나누지 못했어요. 비서방에서 다시 나눠 보세요.';
    return room.failure(status);
  }

  // 다시 시도할 만한 실패인가(연결 끊김·서버 바쁨).
  function retryable(status) {
    return status === 0 || status === 503 || status >= 500 || !status;
  }

  // 보기 카드(ROOM_VIDEO_UPLOAD) 행 → { roomId, splitMb }.
  function cardOptions(view) {
    const rows = Array.isArray(view?.rows) ? view.rows : [];
    const value = label => rows.find(r => r?.label === label)?.value;
    const roomId = Number(value('roomId'));
    const splitMb = Number(value('splitMb'));
    return { roomId: Number.isSafeInteger(roomId) && roomId > 0 ? roomId : null,
      splitMb: Number.isInteger(splitMb) && splitMb >= 5 && splitMb <= 100 ? splitMb : room.SPLIT_MB };
  }

  const api = { splitByDefault, pickRoom, roomOptions, videoAttachmentId, resultMessage, errorMessage, retryable, cardOptions,
    VIEW_TYPE: 'ROOM_VIDEO_UPLOAD' };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (!root || !root.document || !room) return;
  const doc = root.document;

  function remembered() { try { return root.localStorage.getItem(LAST_ROOM_KEY); } catch (_) { return null; } }
  function remember(id) { try { root.localStorage.setItem(LAST_ROOM_KEY, String(id)); } catch (_) { /* 브라우저 저장 없음 */ } }
  function el(tag, className, text) {
    const node = doc.createElement(tag);
    if (className) node.className = className;
    if (text != null) node.textContent = text;
    return node;
  }
  function button(text, className) {
    const node = el('button', className, text);
    node.type = 'button';
    return node;
  }
  let serial = 0;

  // 카드 하나. file이 없으면 [동영상 고르기]부터. 상태는 data-state(choose → picker-open → ready → uploading → splitting → done | error).
  function card(file, options = {}) {
    const box = el('section', 'codi-video-room');
    box.id = 'codiVideoRoom' + (++serial);
    box.setAttribute('aria-label', '영상을 비서방에 올리기');
    const question = el('p', 'codi-video-room-q', '이 영상을 비서방에 올릴까요?');
    const chosen = el('p', 'codi-video-room-file');
    const picker = el('input');
    picker.type = 'file'; picker.accept = room.VIDEO_ACCEPT; picker.hidden = true;
    picker.setAttribute('aria-hidden', 'true');
    const pick = button('동영상 고르기', 'codi-video-room-pick');
    const roomLabel = el('label', 'codi-video-room-field', '비서방');
    const select = el('select');
    roomLabel.append(select);
    const note = el('input');
    note.type = 'text'; note.maxLength = 4000; note.value = '';
    note.placeholder = '함께 남길 말 (선택)';
    note.setAttribute('aria-label', '함께 남길 말');
    const splitLabel = el('label', 'codi-video-room-split');
    const split = el('input');
    split.type = 'checkbox';
    const splitMb = options.splitMb || room.SPLIT_MB;
    splitLabel.append(split, doc.createTextNode(' ' + splitMb + 'MB 이하로 나누기'));
    const progress = el('progress');
    progress.max = 100; progress.value = 0; progress.hidden = true;
    const status = el('p', 'codi-video-room-status');
    status.setAttribute('role', 'status');
    const actions = el('div', 'codi-video-room-actions');
    const upload = button('올리기', 'codi-video-room-go');
    const cancel = button('취소');
    actions.append(upload, cancel);
    const form = el('div', 'codi-video-room-form');
    form.append(roomLabel, note, splitLabel);
    box.append(question, chosen, pick, picker, form, progress, status, actions);

    let current = null, uploaded = null, rooms = [], busy = false;
    const setState = state => { box.dataset.state = state; };
    function show(f) {
      current = f || null;
      const problem = current ? room.checkFiles([current]) : '';
      chosen.textContent = current ? current.name + ' · ' + room.sizeLabel(current.size) : '';
      chosen.hidden = !current;
      pick.textContent = current ? '다른 영상 고르기' : '동영상 고르기';
      pick.classList.toggle('codi-video-room-pick-big', !current);
      form.hidden = !current;
      upload.hidden = !current;
      split.checked = !!current && splitByDefault(current.size, splitMb);
      status.textContent = problem;
      upload.disabled = !!problem;
      setState(current ? (problem ? 'error' : 'ready') : 'choose');
    }
    async function loadRooms() {
      select.replaceChildren(el('option', null, '불러오는 중…'));
      try { rooms = await room.listRooms(); } catch (_) { rooms = []; }
      select.replaceChildren(...roomOptions(rooms).map(o => { const opt = el('option', null, o.label); opt.value = o.value; return opt; }));
      select.value = String(pickRoom(rooms, options.roomId || remembered()));
    }
    pick.addEventListener('click', () => { setState('picker-open'); picker.click(); });
    picker.addEventListener('cancel', () => show(current));
    picker.addEventListener('change', () => { const f = picker.files?.[0]; picker.value = ''; show(f || current); });
    cancel.addEventListener('click', () => { if (!busy) box.remove(); });

    function finish(target, parts, splitNote) {
      setState('done');
      progress.hidden = true;
      question.textContent = resultMessage(target.title, parts, splitNote);
      for (const node of [chosen, pick, form, status]) node.hidden = true;
      const open = button('비서방 열기', 'codi-video-room-go');
      open.addEventListener('click', () => root.codiOpenRoom?.({ roomId: target.roomId, title: target.title }));
      actions.replaceChildren(open);
    }
    function fail(error, stage) {
      setState('error');
      progress.hidden = true;
      status.textContent = errorMessage(error?.status, stage);
      upload.textContent = retryable(error?.status) || stage === 'split' ? '다시 시도' : '올리기';
      upload.disabled = false; cancel.disabled = false; pick.disabled = false;
    }
    upload.addEventListener('click', async () => {
      if (busy || !current) return;
      busy = true; upload.disabled = true; cancel.disabled = true; pick.disabled = true;
      let stage = 'upload';
      try {
        if (!uploaded) {
          setState('uploading');
          let target = select.value === DEFAULT_ROOM ? await room.defaultRoom()
            : rooms.find(r => String(r.roomId) === select.value);
          if (!target) target = await room.defaultRoom();
          progress.hidden = false; progress.value = 0;
          status.textContent = '올리는 중 0%';
          const post = await room.uploadPost(target.roomId, [current], note.value.trim(), (loaded, total, step, steps) => {
            progress.value = Math.floor(loaded / total * 100);
            status.textContent = room.progressLabel(loaded, total, step, steps);
          });
          uploaded = { target, attachmentId: videoAttachmentId(post, room.uploadName(current)) };
          remember(target.roomId);
        }
        if (!split.checked || uploaded.attachmentId == null) { finish(uploaded.target, 0); return; }
        stage = 'split';
        setState('splitting');
        progress.hidden = true;
        status.textContent = '영상을 나누는 중…';
        try {
          const done = await room.splitVideo(uploaded.target.roomId, uploaded.attachmentId, splitMb);
          finish(uploaded.target, done?.parts);
        } catch (error) {
          if (error?.status === 409) { finish(uploaded.target, 0, '나눌 필요가 없었어요'); return; }
          throw error;
        }
      } catch (error) { fail(error, stage); } finally { busy = false; }
    });

    show(file);
    void loadRooms();
    return box;
  }

  // 대화 첨부로 고른 영상: 카드를 대화 끝에 붙인다.
  function offer(file) {
    const log = doc.getElementById('codiWorkLog');
    if (!log || !file) return false;
    const box = card(file);
    log.append(box);
    box.scrollIntoView?.({ block: 'end', behavior: 'smooth' });
    return true;
  }

  // 코디 답의 보기 카드(ROOM_VIDEO_UPLOAD): [동영상 고르기]부터.
  function viewCard(view) {
    return view?.type === api.VIEW_TYPE ? card(null, cardOptions(view)) : null;
  }

  root.codiVideoToRoom = { ...api, offer, viewCard };
})(typeof window !== 'undefined' ? window : null);
