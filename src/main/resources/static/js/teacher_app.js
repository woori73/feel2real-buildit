// 원장용 앱(/teacher): 설치 안내, 학생 화면 보기, 학생과 이야기.
(function () {
  'use strict';
  const SC = typeof module !== 'undefined' && module.exports ? require('./student_codi.js') : window.StudentCodi;

  /** 학생 목록 한 줄: 이름·학년, 마지막 글, 안 읽은 수. */
  function studentLine(s) {
    return { name: s.name + (s.grade ? ' · ' + s.grade : ''), last: s.last || '아직 나눈 이야기가 없어요', unread: s.unread ? s.unread + '개' : '' };
  }
  /** 다음 수업 준비: 학생이 물어보기로 남긴 문제(id 있음)와 시험에서 비워 둔 문제. 없으면 null. */
  function prepView(p) {
    const blanks = (p && p.blanks) || [], stuck = (p && p.stuck) || [];
    const count = stuck.length + blanks.reduce((n, b) => n + b.nos.length, 0);
    if (!count) return null;
    const d = String(p.nextClass || '').split('-');
    return { title: '막힌 문제 ' + count + '개',
      day: d.length === 3 ? Number(d[1]) + '월 ' + Number(d[2]) + '일 ' + '일월화수목금토'[new Date(p.nextClass + 'T00:00:00Z').getUTCDay()] + '요일' : '',
      rows: stuck.concat(blanks.map(b => ({ text: b.title + ' ' + b.nos.slice(0, 10).join(', ') + '번' + (b.nos.length > 10 ? ' 외 ' + (b.nos.length - 10) + '개' : '') + ' · 빈칸으로 둠' }))) };
  }
  /** 아직 안 낸 시험 한 줄: [시험 이름, 12/20 푸는 중 · 내일까지]. */
  function examLine(e, day) {
    const state = e.status === 'IN_PROGRESS' ? (e.total ? e.answered + '/' + e.total + ' ' : '') + '푸는 중' : '아직 안 풀었어요';
    return [e.title, [state, SC.dueText(e.closesAt, day)].filter(Boolean).join(' · ')];
  }
  /** 학생을 열면 맨 위에 보이는 줄: [이름, 내용]. 없는 것은 뺀다. */
  function glanceLines(g, today) {
    const day = d => { const p = String(d || '').split('-'); return p.length === 3 ? Number(p[1]) + '/' + Number(p[2]) + ' ' : ''; };
    const h = g.homework || {}, q = g.grading, out = ((g.prep || {}).exams || []).map(e => examLine(e, today));
    if (h.text) out.push(['숙제', h.text + ' (' + (SC.homeworkState(h.state, true) || '아직 알림 없음') + ')']);
    if (g.study) out.push(['공부 정리', day(g.study.date) + g.study.learned]);
    if (q) {
      const wrong = (q.wrong || []).map(w => w.no + '번' + (w.topic ? ' ' + w.topic : ''));
      out.push(['틀린 문제', day(q.date) + (q.subject || q.material || '') + (q.total == null ? '' : ' ' + q.correct + '/' + q.total)
        + (wrong.length ? ': ' + wrong.slice(0, 5).join(', ') + (wrong.length > 5 ? ' 외 ' + (wrong.length - 5) + '개' : '') : '')]);
    }
    if ((g.attendance || []).length) out.push(['오늘', g.attendance.map(a => a.label + (a.time ? ' ' + a.time : '')).join(' · ')]);
    return out;
  }
  /** 링크 보낼 학생 한 줄. 이미 들어온 학생은 「사용 중」. */
  const linkLine = s => ({ name: s.name + (s.grade ? ' · ' + s.grade : ''), state: s.entered ? '사용 중' : '아직 안 들어왔어요' });
  /** 이름 찾기: 띄어쓰기는 보지 않는다. */
  const nameMatches = (name, typed) => name.replace(/\s/g, '').includes(typed.replace(/\s/g, ''));
  /** 원장용 말하기 안내(존댓말). */
  const MIC_WORDS = { listening: '듣고 있어요. 다 말했으면 마이크를 한 번 더 눌러 주세요.', writing: '글로 바꾸고 있어요…', again: '마이크를 한 번 더 눌러 주세요.',
    error: code => code === 'denied' ? '마이크가 막혀 있어요. 아이폰 설정에서 마이크를 허용하거나, 글 칸을 누르고 자판의 마이크를 눌러 말해 주세요.'
      : ['service-not-allowed', 'not-allowed', 'unsupported'].includes(code) ? '여기서는 이 마이크를 쓸 수 없어요. 글 칸을 누르고 자판의 마이크를 눌러 말해 주세요.'
        : '말을 잘 못 들었어요. 다시 눌러 주세요.' };
  /** 페이지나 스크립트 주소에서 원장용 앱 버전(?v=…)을 읽는다. 없으면 null. */
  const version = text => (/teacher_app\.js\?v=([\w.-]+)/.exec(text || '') || [])[1] || null;
  if (typeof module !== 'undefined' && module.exports) { module.exports = { studentLine, prepView, glanceLines, linkLine, nameMatches, MIC_WORDS, version }; return; }

  const $ = id => document.getElementById(id);
  const API = '/api/tutor/easy/teacher-app';
  const status = text => { $('taStatus').hidden = !text; $('taStatus').textContent = text || ''; };
  const json = (method, body) => ({ method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });
  async function call(path, options) {
    let res;
    try { res = await fetch(API + path, Object.assign({ credentials: 'same-origin' }, options || {})); }
    catch (e) { throw new Error('인터넷 연결을 확인하고 다시 눌러 주세요.'); }
    if (res.status === 401) { location.href = '/teacher?app=1'; throw new Error('다시 로그인해 주세요.'); }
    if (!res.ok) {
      const body = await res.json().catch(() => null);
      throw Object.assign(new Error((body && body.message) || '잠시 뒤 다시 눌러 주세요. (' + res.status + ')'), { status: res.status });
    }
    return res.json();
  }

  let open = null; // 지금 보는 학생
  const path = () => '/students/' + open.studentId + '/messages';
  const query = () => '?businessId=' + open.businessId;

  async function students() {
    let got;
    try { got = await call('/students'); }
    catch (e) {
      if (e.status !== 403) throw e;
      // 가입만 하고 학원을 아직 만들지 않은 원장·강사다. 자료실·코디는 그대로 쓴다.
      $('taNoAcademy').hidden = false; $('taLinks').hidden = true; $('taPush').hidden = true;
      return;
    }
    $('taPreview').hidden = !got.preview;
    const row = s => {
      const line = studentLine(s), li = document.createElement('li'), b = document.createElement('button');
      b.type = 'button'; b.className = 'sc-person';
      for (const [tag, text] of [['strong', line.name], ['small', line.last], ['em', line.unread]]) {
        if (!text) continue;
        const el = document.createElement(tag); el.textContent = text; b.append(el);
      }
      b.addEventListener('click', () => talk(s).catch(e => status(e.message)));
      li.append(b); return li;
    };
    const waiting = got.students.filter(s => s.waiting), rest = got.students.filter(s => !s.waiting);
    $('taStudents').replaceChildren(...waiting.map(row));
    $('taOthers').replaceChildren(...rest.map(row));
    $('taWaiting').hidden = !waiting.length;
    $('taNone').hidden = waiting.length > 0 || !got.students.length;
    $('taRest').hidden = !rest.length;
    $('taRestTitle').textContent = '다른 학생 ' + rest.length + '명';
    if (!got.students.length) status('앱을 쓰는 학생이 아직 없어요.');
  }

  const draw = list => SC.drawLetters($('taLog'), list, id => call(path() + '/' + id + query(), { method: 'DELETE' }).then(draw).catch(e => status(e.message)),
    (id, result) => call(path() + '/' + id + '/homework' + query(), json('POST', { result })).then(l => { draw(l); return glance(); }).catch(e => { status(e.message); talk(open); }));
  const glance = () => call('/students/' + open.studentId + '/glance' + query()).then(g => {
    drawPrep(prepView(g.prep));
    $('taGlance').replaceChildren(...glanceLines(g, new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Seoul' })).map(([name, text]) => {
      const li = document.createElement('li'), b = document.createElement('b');
      b.textContent = name; li.append(b, ' ' + text); return li;
    }));
  });
  function drawPrep(v) {
    $('taPrep').hidden = !v;
    if (!v) return;
    $('taPrepDay').textContent = v.day; $('taPrepTitle').textContent = v.title;
    $('taPrepList').replaceChildren(...v.rows.map(r => {
      const li = document.createElement('li'), text = document.createElement('span');
      text.textContent = r.text; li.append(text);
      if (r.id) {
        const b = document.createElement('button');
        b.type = 'button'; b.className = 'na-btn is-line sc-small'; b.textContent = '봤어요'; b.setAttribute('aria-label', r.text + ' 봤어요');
        b.addEventListener('click', () => {
          b.disabled = true;
          call(path() + '/' + r.id + '/stuck' + query(), { method: 'POST' }).then(glance).catch(e => { b.disabled = false; status(e.message); });
        });
        li.append(b);
      }
      return li;
    }));
  }
  async function talk(s) {
    status(''); open = s;
    $('taName').textContent = studentLine(s).name;
    $('taLog').replaceChildren(); $('taGlance').replaceChildren(); $('taPrep').hidden = true;
    $('taHome').hidden = true; $('taTalk').hidden = false;
    draw(await call(path() + query()));
    await glance();
  }
  /** 학생 글 알림. 켠 휴대폰은 앱을 열 때마다 조용히 맞추고, 단추는 켜기 전에만 보인다(아이폰은 홈 화면 앱만 된다). */
  async function push(turnOn) {
    if (!('serviceWorker' in navigator) || !('PushManager' in window) || !('Notification' in window)) return;
    if (turnOn && Notification.permission === 'default') await Notification.requestPermission();
    if (Notification.permission === 'denied') {
      if (turnOn) status('알림이 막혀 있어요. 휴대폰 설정에서 「코디 원장용」 알림을 허용해 주세요.');
      $('taPush').hidden = false; return;
    }
    const reg = await navigator.serviceWorker.ready;
    let sub = Notification.permission === 'granted' ? await reg.pushManager.getSubscription() : null;
    const had = Boolean(sub);
    if (turnOn && !sub && Notification.permission === 'granted') {
      sub = await reg.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: SC.keyBytes((await call('/push/key')).key) });
    }
    if (sub) {
      try { await call('/push', json('POST', { endpoint: sub.endpoint, test: Boolean(turnOn) })); }
      catch (e) { if (!had) await sub.unsubscribe(); throw e; }
    }
    $('taPush').hidden = Boolean(sub);
  }
  /** 앱 링크 보내기: 이름을 누르면 바로 아래에 보내기 칸이 열리고, 다시 누르면 닫힌다. */
  async function links() {
    const rows = await call('/links');
    const find = () => $('taLinkList').querySelectorAll('li').forEach(li => { li.hidden = !nameMatches(li.dataset.name, $('taLinkFind').value); });
    $('taLinkNone').textContent = rows.length ? '' : '다니는 학생이 없어요.';
    $('taLinkList').replaceChildren(...rows.map(s => {
      const line = linkLine(s), li = document.createElement('li'), b = document.createElement('button');
      const name = document.createElement('strong'), state = document.createElement('small');
      li.dataset.name = s.name; b.type = 'button'; b.className = 'sc-person';
      name.textContent = line.name; state.textContent = line.state; b.append(name, state); li.append(b);
      b.addEventListener('click', () => {
        const opened = $('taLinkList').querySelector('.sl-box'), again = opened && opened.parentElement === li;
        if (opened) opened.remove();
        if (again) return;
        const box = document.createElement('div');
        box.className = 'sl-box'; li.append(box);
        window.StudentLink.open(box, s.businessId, s.studentId, s.name, Boolean(navigator.share));
      });
      return li;
    }));
    $('taLinkFind').oninput = find; find();
  }
  function home() {
    open = null; status('');
    $('taTalk').hidden = true; $('taHome').hidden = false;
    students().catch(e => status(e.message));
  }

  function install() {
    const standalone = navigator.standalone === true || window.matchMedia('(display-mode: standalone)').matches;
    const kind = SC.installKind(SC.deviceAgent(navigator.userAgent, navigator.maxTouchPoints), standalone);
    const out = SC.outside(kind, location.href);
    SC.googleOutside(document, window, kind);
    let ask = null;
    const show = () => {
      $('taInstall').hidden = kind === 'installed';
      $('taInstallText').textContent = kind === 'ios'
        ? '사파리의 공유 버튼(□↑, 아이폰은 아래쪽·아이패드는 오른쪽 위) → 「홈 화면에 추가」 → 「추가」를 누르고, 새 아이콘으로 열어 로그인해 주세요. 로그인은 한 번만 하면 됩니다.'
        : out ? '여기서는 설치할 수 없어요. 아래 단추로 인터넷 앱에서 열어 주세요.'
        : kind === 'naver-ios' ? '네이버 앱에서는 설치할 수 없어요. 오른쪽 아래 메뉴에서 「Safari로 열기」를 눌러 주세요.'
          : ask ? '「설치」를 누르면 바탕화면에 아이콘이 생깁니다.' : '브라우저 메뉴(⋮)에서 「홈 화면에 추가」나 「앱 설치」를 눌러 주세요.';
      $('taInstallBtn').hidden = !ask && !out;
      $('taInstallBtn').textContent = out ? '인터넷 앱에서 열기' : '설치';
    };
    window.addEventListener('beforeinstallprompt', e => { e.preventDefault(); ask = e; show(); });
    $('taInstallBtn').addEventListener('click', () => { if (out) location.href = out; else if (ask) ask.prompt(); });
    show();
  }

  /** 앱을 다시 볼 때와 15분마다 이 페이지를 다시 읽어, 새 버전이면 업데이트 단추를 보인다(학생 앱과 같음). */
  const mine = version(document.currentScript && document.currentScript.getAttribute('src'));
  let checked = 0;
  async function checkUpdate() {
    if (document.visibilityState !== 'visible' || Date.now() - checked < 60000) return;
    checked = Date.now();
    try {
      const res = await fetch('/teacher?app=1', { credentials: 'same-origin', cache: 'no-store' });
      if (res.ok && SC.hasNewVersion(mine, version(await res.text()))) $('taUpdate').hidden = false;
    } catch (e) { /* 연결이 없으면 다음에 다시 */ }
  }

  document.addEventListener('DOMContentLoaded', () => {
    install();
    $('taUpdate').addEventListener('click', () => location.reload());
    document.addEventListener('visibilitychange', checkUpdate);
    setInterval(checkUpdate, 15 * 60 * 1000);
    if (document.body.dataset.teacher !== 'true') return;
    $('taBack').addEventListener('click', home);
    if ($('taLinks')) $('taLinks').addEventListener('toggle', () => { if ($('taLinks').open) links().catch(e => { $('taLinkNone').textContent = e.message; }); });
    $('taPush').addEventListener('click', () => push(true).catch(e => status(e.message)));
    push(false).catch(() => { /* 알림이 안 되는 휴대폰에서도 나머지는 그대로 쓴다 */ });
    $('taPreview').addEventListener('click', async () => {
      try {
        const got = await call('/preview', { method: 'POST' });
        try { localStorage.setItem('scTeacher', '1'); } catch (e) { /* 돌아오기 단추만 안 보인다 */ }
        location.href = got.path;
      } catch (e) { status(e.message); }
    });
    $('taForm').addEventListener('submit', async e => {
      e.preventDefault();
      const body = $('taText').value.trim(), button = e.target.querySelector('.sc-send');
      if (!body || button.disabled) return;
      button.disabled = true; status('');
      try { draw(await call(path() + query(), json('POST', { body }))); $('taText').value = ''; }
      catch (err) { status(err.message); }
      finally { button.disabled = false; }
    });
    SC.codiButton($('taCodi'), $('taText'), $('taLog'), () => open ? call(path() + query()).then(draw).catch(() => {}) : null, t => { $('taHint').textContent = t; },
      { wait: '코디가 읽고 있어요…', none: '지금은 코디가 답하지 못했어요. 글은 학생에게 갔어요.' });
    const dictate = async blob => {
      const res = await fetch('/api/codi/dictation', { method: 'POST', credentials: 'same-origin', headers: { 'Content-Type': blob.type }, body: blob });
      if (!res.ok) throw new Error('말을 글로 바꾸지 못했어요. 다시 눌러 주세요. (' + res.status + ')');
      return res.json();
    };
    for (const [button, box, hint] of [['taMic', 'taText', 'taHint'], ['taFixMic', 'taFixText', 'taFixSent']]) {
      const mic = SC.mic(text => { $(hint).textContent = text || ''; }, dictate, MIC_WORDS);
      $(button).hidden = !mic.usable;
      $(button).addEventListener('click', () => mic.listen($(button), $(box), t => { $(box).value = ($(box).value + ' ' + t).trim(); $(box).dispatchEvent(new Event('input')); }));
    }
    let fix = null; // 다시 눌러도 같은 글은 한 번만 올라간다.
    $('taFixText').addEventListener('input', () => { fix = null; $('taFixSent').textContent = ''; });
    $('taFixForm').addEventListener('submit', async e => {
      e.preventDefault();
      const text = $('taFixText').value.trim(), button = e.target.querySelector('.sc-send');
      if (!text || button.disabled) return;
      button.disabled = true; status('');
      fix = fix || crypto.randomUUID();
      try {
        await call('/feedback', json('POST', { text, requestId: fix }));
        $('taFixText').value = ''; fix = null; $('taFixSent').textContent = '보냈어요. 고칠 때 바로 볼게요.';
      } catch (err) { status(err.message); }
      finally { button.disabled = false; }
    });
    const refresh = () => {
      if (document.visibilityState !== 'visible') return;
      if (open) call(path() + query()).then(draw).catch(() => {}); else students().catch(() => {});
    };
    document.addEventListener('visibilitychange', refresh);
    setInterval(refresh, 20000);
    home();
  });
})();
