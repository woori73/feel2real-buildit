/* AP 서술형(항목마다 1점) 답 칸: 글 + 그래프 판 + 종이 답안 사진. 저장 모양은 서버 ApFrq와 같다. */
(function (root) {
  'use strict';
  const W = 1000, H = 700, MAX_BOARDS = 3, MAX_PHOTOS = 3, PHOTO_SIDE = 1600;
  const TOOLS = [['line', '직선'], ['arrow', '화살표'], ['pen', '곡선'], ['dash', '점선'], ['fill', '색칠'], ['text', '글자']];
  const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => '&#' + c.charCodeAt(0) + ';');
  const F = {};

  F.is = taskType => /^AP_[A-Z0-9]+_FRQ$/.test(taskType || '');

  /** 저장된 답 → { text, boards: [[그린 것…]…], photos: [data URL…], graphs: [data URL…] } */
  F.parse = function (saved) {
    const empty = { text: '', boards: [[]], photos: [], graphs: [] };
    if (!saved) return empty;
    if (!String(saved).startsWith('{"frq":')) return Object.assign(empty, { text: String(saved) });
    try {
      const n = JSON.parse(saved), images = (n.images || []).filter(s => /^data:image\/(png|jpeg);base64,[A-Za-z0-9+/=]+$/.test(s));
      const boards = Array.isArray(n.boards) && n.boards.length ? n.boards : [[]];
      const drawn = boards.filter(b => b.length).length;
      return { text: n.text || '', boards, graphs: images.slice(0, drawn), photos: images.slice(drawn) };
    } catch (e) { return empty; }
  };

  /** 아무것도 쓰지 않았으면 빈 글자(답하지 않은 문항). 그림은 그래프 판 → 사진 차례로 담는다. */
  F.stringify = function (state) {
    const graphs = state.graphs || [];
    if (!state.text.trim() && !graphs.length && !state.photos.length) return '';
    return JSON.stringify({ frq: 1, text: state.text, images: graphs.concat(state.photos), boards: state.boards });
  };

  /** writing이면 글로만 답하는 시험(심리학)이라 글 칸을 크게 두고 그래프 판은 두지 않는다. */
  F.html = function (writing) {
    if (writing) return '<div class="frq" data-frq-writing><textarea class="answer answer-frq answer-frq-long" data-frq-text placeholder="(a) …\n(b) …\n영어 문장으로 답을 적습니다."></textarea>'
      + '<div class="frq-photos" data-frq-photos></div><div class="frq-more">'
      + '<label class="btn btn-outline btn-sm">종이 답안 사진<input type="file" accept="image/*" multiple hidden data-frq-file></label></div>'
      + '<p class="saved-note" data-frq-note>종이에 쓰고 사진으로 올려도 됩니다. 제출하면 항목별로 채점합니다.</p></div>';
    return '<div class="frq"><textarea class="answer answer-frq" data-frq-text placeholder="(a) …\n(b) …\n글로 쓰는 답과 계산을 적습니다."></textarea>'
      + '<div data-frq-boards></div><div class="frq-photos" data-frq-photos></div><div class="frq-more">'
      + '<button type="button" class="btn btn-outline btn-sm" data-frq-add>그래프 판 더하기</button>'
      + '<label class="btn btn-outline btn-sm">종이 답안 사진<input type="file" accept="image/*" multiple hidden data-frq-file></label></div>'
      + '<p class="saved-note" data-frq-note>그래프는 판에 그리거나, 종이에 쓰고 사진으로 올려도 됩니다. 제출하면 항목별로 채점합니다.</p></div>';
  };

  /** 해설 화면의 「내 답」. */
  F.viewHtml = function (saved) {
    const s = F.parse(saved);
    return (s.text.trim() ? '<div class="q-body" data-own>' + esc(s.text) + '</div>' : '')
      + s.graphs.concat(s.photos).map((src, i) => '<img class="frq-own" src="' + src + '" alt="내가 낸 그림 ' + (i + 1) + '">').join('');
  };

  F.pointsHtml = function (points) {
    if (!points || !points.length) return '';
    return '<ul class="frq-points">' + points.map(p => '<li class="' + (p.got ? 'is-got' : 'is-lost') + '"><b>' + esc(p.part) + ' ' + (p.got ? '1점' : '0점') + '</b> ' + esc(p.why) + '</li>').join('') + '</ul>';
  };

  // ----- 그리기 -----
  function stroke(c, s) {
    const [tool, pts, text] = s, p = pts[0], q = pts[pts.length - 1];
    c.save();
    c.lineCap = c.lineJoin = 'round'; c.strokeStyle = c.fillStyle = '#17324d'; c.lineWidth = 4;
    if (tool === 'text') { c.font = '600 30px sans-serif'; c.fillText(text, p[0], p[1]); c.restore(); return; }
    if (tool === 'dash') c.setLineDash([14, 12]);
    if (tool === 'fill') { c.strokeStyle = 'rgba(66,133,190,.35)'; c.lineWidth = 34; }
    c.beginPath(); c.moveTo(p[0], p[1]);
    if (tool === 'pen' || tool === 'fill') pts.forEach(t => c.lineTo(t[0], t[1])); else c.lineTo(q[0], q[1]);
    c.stroke();
    if (tool === 'arrow') {
      const a = Math.atan2(q[1] - p[1], q[0] - p[0]);
      [a + 2.6, a - 2.6].forEach(t => { c.beginPath(); c.moveTo(q[0], q[1]); c.lineTo(q[0] + 24 * Math.cos(t), q[1] + 24 * Math.sin(t)); c.stroke(); });
    }
    c.restore();
  }

  function draw(canvas, items) {
    const c = canvas.getContext('2d');
    c.fillStyle = '#fff'; c.fillRect(0, 0, W, H);
    items.forEach(s => stroke(c, s));
  }

  /** 가로·세로 축 한 쌍. 두 번째로 누르면 오른쪽에 하나 더 그려 나란한 그래프가 된다. */
  F.axes = function (items) {
    const has = items.filter(s => s[3] === 'axis').length;
    if (has >= 4) return items;
    const x = has ? 560 : 90, w = 390;
    return items.concat([['line', [[x, 60], [x, 600]], '', 'axis'], ['line', [[x, 600], [x + w, 600]], '', 'axis']]);
  };

  function shrink(file) {
    return new Promise((resolve, reject) => {
      const url = URL.createObjectURL(file), img = new Image();
      img.onload = () => {
        const k = Math.min(1, PHOTO_SIDE / Math.max(img.width, img.height)), c = document.createElement('canvas');
        c.width = Math.round(img.width * k); c.height = Math.round(img.height * k);
        c.getContext('2d').drawImage(img, 0, 0, c.width, c.height);
        URL.revokeObjectURL(url); resolve(c.toDataURL('image/jpeg', 0.75));
      };
      img.onerror = () => { URL.revokeObjectURL(url); reject(new Error('image')); };
      img.src = url;
    });
  }

  F.bind = function (el, saved, onChange) {
    const state = F.parse(saved), area = el.querySelector('[data-frq-text]'), list = el.querySelector('[data-frq-boards]');
    const photos = el.querySelector('[data-frq-photos]'), note = el.querySelector('[data-frq-note]');
    const canvases = [];
    const changed = () => {
      state.graphs = canvases.filter((c, i) => state.boards[i].length).map(c => c.toDataURL('image/png'));
      onChange(F.stringify(state));
    };
    area.value = state.text;
    area.addEventListener('input', () => { state.text = area.value; changed(); });

    function board(i) {
      const box = document.createElement('div');
      let tool = 'line', now = null;
      box.className = 'frq-board';
      box.innerHTML = '<div class="frq-tools" role="toolbar" aria-label="그래프 도구"><button type="button" data-axes>축 그리기</button>'
        + TOOLS.map(t => '<button type="button" data-tool="' + t[0] + '" aria-pressed="' + (t[0] === tool) + '">' + t[1] + '</button>').join('')
        + '<button type="button" data-undo>되돌리기</button><button type="button" data-clear>모두 지우기</button></div>'
        + '<div class="frq-canvas"><canvas width="' + W + '" height="' + H + '" aria-label="그래프 판 ' + (i + 1) + '"></canvas></div>';
      list.appendChild(box);
      const canvas = box.querySelector('canvas'), wrap = box.querySelector('.frq-canvas');
      canvases[i] = canvas;
      const at = e => { const r = canvas.getBoundingClientRect(); return [Math.round((e.clientX - r.left) / r.width * W), Math.round((e.clientY - r.top) / r.height * H)]; };
      const set = items => { state.boards[i] = items; draw(canvas, items); changed(); };
      const type = p => {
        const input = document.createElement('input');
        input.className = 'frq-label'; input.maxLength = 24; input.placeholder = 'P1';
        input.style.left = Math.min(p[0] / W * 100, 82) + '%'; input.style.top = Math.max(0, p[1] / H * 100 - 6) + '%';
        wrap.appendChild(input); input.focus();
        let ended = false;
        const end = ok => { if (ended) return; ended = true; const v = input.value.trim(); input.remove(); if (ok && v) set(state.boards[i].concat([['text', [p], v]])); };
        input.addEventListener('keydown', e => { if (e.key === 'Enter') { e.preventDefault(); end(true); } if (e.key === 'Escape') end(false); });
        input.addEventListener('blur', () => end(true));
      };
      box.querySelector('.frq-tools').addEventListener('click', e => {
        const b = e.target.closest('button');
        if (!b) return;
        if (b.dataset.tool) { tool = b.dataset.tool; box.querySelectorAll('[data-tool]').forEach(t => t.setAttribute('aria-pressed', String(t === b))); }
        else if ('axes' in b.dataset) set(F.axes(state.boards[i]));
        else if ('undo' in b.dataset) { const items = state.boards[i], last = items[items.length - 1]; set(items.slice(0, last && last[3] === 'axis' ? -2 : -1)); }
        else if (!state.boards[i].length || confirm('이 판에 그린 것을 모두 지울까요?')) set([]);
      });
      canvas.addEventListener('pointerdown', e => {
        if (now) return;
        const p = at(e);
        if (tool === 'text') { e.preventDefault(); type(p); return; }
        canvas.setPointerCapture(e.pointerId); now = [tool, [p, p], ''];
      });
      canvas.addEventListener('pointermove', e => {
        if (!now) return;
        const p = at(e), pts = now[1], last = pts[pts.length - 1];
        if (now[0] === 'pen' || now[0] === 'fill') { if (Math.hypot(p[0] - last[0], p[1] - last[1]) > 5) pts.push(p); } else pts[1] = p;
        draw(canvas, state.boards[i].concat([now]));
      });
      const up = () => { if (!now) return; const s = now, a = s[1][0], b = s[1][s[1].length - 1]; now = null;
        if (s[1].length > 2 || Math.hypot(a[0] - b[0], a[1] - b[1]) > 6) set(state.boards[i].concat([s])); else draw(canvas, state.boards[i]); };
      canvas.addEventListener('pointerup', up); canvas.addEventListener('pointercancel', up);
      draw(canvas, state.boards[i]);
    }

    const add = el.querySelector('[data-frq-add]');
    if (add) {
      const more = () => { add.hidden = state.boards.length >= MAX_BOARDS; };
      add.addEventListener('click', () => { state.boards.push([]); board(state.boards.length - 1); more(); });
      state.boards.forEach((_, i) => board(i)); more();
    }

    function showPhotos() {
      photos.innerHTML = state.photos.map((src, i) => '<figure><img src="' + src + '" alt="종이 답안 ' + (i + 1) + '"><button type="button" class="btn btn-outline btn-sm" data-drop="' + i + '">빼기</button></figure>').join('');
    }
    photos.addEventListener('click', e => { const b = e.target.closest('[data-drop]'); if (b) { state.photos.splice(Number(b.dataset.drop), 1); showPhotos(); changed(); } });
    el.querySelector('[data-frq-file]').addEventListener('change', async e => {
      const files = Array.from(e.target.files), room = MAX_PHOTOS - state.photos.length;
      e.target.value = '';
      try { for (const f of files.slice(0, room)) state.photos.push(await shrink(f)); note.textContent = files.length > room ? '사진은 ' + MAX_PHOTOS + '장까지 올릴 수 있습니다.' : '사진을 올렸습니다.'; }
      catch (err) { note.textContent = '이 사진은 읽을 수 없습니다. 다른 사진을 골라 주세요.'; }
      showPhotos(); changed();
    });
    showPhotos();
  };

  root.TPFrq = F;
  if (typeof module !== 'undefined') module.exports = F;
})(typeof window !== 'undefined' ? window : globalThis);
