/** 회원용 학생 앱(원장 지시 2026-12-25): 회원으로 시작하기, 오늘 무료 횟수·포인트, 우리 학교 예상문제 의뢰. 재원생 화면은 student_codi.js. */
(function (root) {
  const GRADES = [[7, '중1'], [8, '중2'], [9, '중3'], [10, '고1'], [11, '고2'], [12, '고3']];
  const won = n => Number(n).toLocaleString('ko-KR');
  const M = {
    GRADES,
    won,
    /** 대화창 아래 한 줄. 무료가 남았으면 무료, 다 썼으면 포인트로 몇 번 더 물을 수 있는지. */
    leftText(m) {
      if (m.spent > 0) return '방금 ' + m.spent + '포인트 썼어 · ' + won(m.points) + '포인트 남음';
      if (m.freeLeft > 0) return '오늘 무료 대화 ' + m.freeLeft + '번 남음';
      if (m.points < m.talkCost) return '오늘 무료 대화를 다 썼어 · 내일 다시 ' + m.freeLimit + '번';
      return '대화 ' + m.talkCost + ' · 사진 풀이·어려운 질문 ' + m.strongCost + '포인트 · ' + won(m.points) + '포인트 있음';
    },
    orderTitle(o) { return o.school + ' ' + o.subject + ' ' + o.term; },
    orderState(o) {
      if (o.status === 'SENT') return o.count + '문항 · 다 됐어';
      if (o.status === 'REFUNDED') return won(o.price) + '포인트를 돌려줬어 · ' + (o.reply || '');
      return o.count + '문항 · 만들고 있어';
    },
    /** 새로 온 예상문제(아직 열어 보지 않은 가장 새 것). */
    newOrder(orders, seenId) {
      const sent = (orders || []).find(o => o.status === 'SENT');
      return sent && sent.id > (Number(seenId) || 0) ? sent : null;
    }
  };
  if (typeof module !== 'undefined' && module.exports) { module.exports = M; return; }

  const $ = id => document.getElementById(id);
  let onOrder = () => {}, prices = {}, orders = [];
  root.MemberApp = M;

  function options(select, list, value) {
    select.replaceChildren(...list.map(([v, text]) => { const o = document.createElement('option'); o.value = v; o.textContent = text; return o; }));
    if (value) select.value = String(value);
  }

  /** 앱 제목과 바탕화면 아이콘 이름을 회원용으로 바꾼다. */
  function memberIcon() {
    document.body.classList.add('is-member');
    document.querySelector('.sc-top h1').textContent = 'F2R 코디';
    document.querySelector('link[rel="manifest"]').href = '/manifest-student-member.json';
    const title = document.querySelector('meta[name="apple-mobile-web-app-title"]');
    if (title) title.content = 'F2R 코디';
  }

  /** 한 기기에서 다른 회원이 홈페이지에 로그인했으면 앞 회원의 기록을 보이지 않고 그 회원으로 다시 연다. */
  M.sameMember = async function (m) {
    memberIcon();
    try {
      const res = await fetch('/api/member-app', { credentials: 'same-origin' });
      return !res.ok || (await res.json()).member === m.member;
    } catch (e) { return true; }
  };

  /** 학생 앱 로그인이 없을 때. 홈페이지에 로그인한 회원이면 시작 칸, 아니면 로그인 칸을 보이고 true를 돌려준다(재원생 안내도 함께 보이게). */
  M.enter = async function (loaded) {
    memberIcon();
    let res;
    try { res = await fetch('/api/member-app', { credentials: 'same-origin' }); } catch (e) { return; }
    $('smStart').hidden = false;
    const member = res.ok ? await res.json() : null;
    $('smLogin').hidden = !!member;
    $('smStartForm').hidden = !member;
    if (!member) return true;
    $('smSchool').value = member.school || '';
    options($('smGrade'), [['', '학년']].concat(GRADES), member.grade);
    if (member.started) { await start(loaded); return; } // 전에 시작한 회원은 묻지 않고 바로 들어간다
    $('smStartForm').onsubmit = ev => { ev.preventDefault(); start(loaded); };
  };

  async function start(loaded) {
    $('smStartBtn').disabled = true;
    $('smStartState').textContent = '';
    try {
      const res = await fetch('/api/member-app/start', { method: 'POST', credentials: 'same-origin', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ school: $('smSchool').value, grade: Number($('smGrade').value) }) });
      if (!res.ok) { $('smStartState').textContent = (await res.text()).slice(0, 100) || '다시 눌러 줘.'; return; }
      $('smStart').hidden = true;
      await loaded();
    } catch (e) { $('smStartState').textContent = '인터넷 연결이 잠깐 끊겼어. 다시 눌러 줘.'; }
    finally { $('smStartBtn').disabled = false; }
  }

  /** 남은 횟수를 다시 그린다. 재원생(m 없음)이면 아무것도 하지 않는다. */
  M.show = function (m) {
    if (!m) return;
    $('smLeft').textContent = M.leftText(m);
    $('smPoints').textContent = m.freeLeft > 0 ? won(m.points) + '포인트' : '충전하기';
  };

  async function call(url, options) {
    let res;
    try { res = await fetch(url, Object.assign({ credentials: 'same-origin' }, options || {})); } catch (e) { throw new Error('인터넷 연결이 잠깐 끊겼어.'); }
    const body = await res.json().catch(() => ({}));
    if (!res.ok) { const err = new Error(body.message || '잠깐 문제가 생겼어. 다시 눌러 줘.'); err.status = res.status; throw err; }
    return body;
  }

  /** 내 의뢰와 고를 것을 읽는다. told: 새로 온 예상문제를 홈 카드에 알린다. */
  M.loadOrders = async function (told) {
    if (told) onOrder = told;
    const data = await call('/api/naesintest/app/orders');
    prices = data.prices;
    $('smLibrary').hidden = !data.library;
    $('smPick').hidden = !data.picks;
    orders = data.orders;
    if (!$('smOrderSchool').value) $('smOrderSchool').value = data.school || '';
    if (!$('smOrderGrade').options.length) options($('smOrderGrade'), GRADES, data.grade);
    if (!$('smOrderSubject').options.length) options($('smOrderSubject'), data.subjects.map(s => [s, s]), '영어');
    if (!$('smOrderTerm').options.length) options($('smOrderTerm'), data.terms.map(s => [s, s]));
    $('smOrderPoints').textContent = '내 포인트 ' + won(data.points);
    $('smOrderList').replaceChildren(...orders.map(row));
    $('smOrders').hidden = !orders.length;
    price();
    onOrder(M.newOrder(orders, localStorage.getItem('smOrderSeen')));
  };

  function row(o) {
    const li = document.createElement('li');
    const title = document.createElement('b'), state = document.createElement('p');
    title.textContent = M.orderTitle(o);
    state.textContent = M.orderState(o);
    li.append(title, state);
    if (o.files.length) {
      const acts = document.createElement('div');
      acts.className = 'sc-row sc-tool-actions';
      o.files.forEach(f => {
        const a = document.createElement('a');
        a.className = 'na-btn sc-small' + (f.kind === 'QUESTION' ? '' : ' is-line');
        a.href = '/api/naesintest/app/orders/files/' + f.id;
        a.textContent = f.kind === 'QUESTION' ? '문제지' : '해설지';
        acts.append(a);
      });
      li.append(acts);
    }
    return li;
  }

  M.seen = function () {
    const sent = M.newOrder(orders, 0);
    if (sent) localStorage.setItem('smOrderSeen', sent.id);
    onOrder(null);
  };

  const count = () => Number(document.querySelector('[name=smCount]:checked').value);
  function price() { if (prices[count()]) $('smOrderSend').textContent = won(prices[count()]) + '포인트로 의뢰하기'; }

  async function order() {
    if (!confirm(won(prices[count()]) + '포인트를 쓰고 ' + count() + '문항을 의뢰할까?')) return;
    const form = new FormData($('smOrderForm'));
    form.delete('smCount');
    form.append('count', count());
    $('smOrderSend').disabled = true;
    $('smCharge').hidden = true;
    $('smOrderState').textContent = '보내는 중…';
    try {
      await call('/api/naesintest/app/orders', { method: 'POST', body: form });
      ['smOrderRange', 'smOrderTips', 'smOrderExams', 'smOrderNotes'].forEach(id => { $(id).value = ''; });
      $('smOrderRights').checked = false;
      await M.loadOrders();
      $('smOrderState').textContent = '의뢰했어. 다 되면 이 앱에서 문제지와 해설지를 받아.';
    } catch (e) {
      $('smOrderState').textContent = e.message;
      $('smCharge').hidden = e.status !== 402;
    } finally { $('smOrderSend').disabled = false; }
  }

  document.addEventListener('DOMContentLoaded', () => {
    $('smOrderForm').addEventListener('submit', ev => { ev.preventDefault(); order(); });
    document.querySelectorAll('[name=smCount]').forEach(r => r.addEventListener('change', price));
  });
})(typeof window === 'undefined' ? globalThis : window);
