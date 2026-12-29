// 회원 충전(/admin/charges, 운영자만). 회원이 낸 충전 신청을 한 번 눌러 충전한다.
(function () {
  'use strict';
  const won = n => Number(n).toLocaleString('ko-KR');
  /** 서버 시각(UTC)을 한국 시각 「12월 29일 10:05」로. */
  const when = at => { const m = /^(\d+)-(\d+)-(\d+)T(\d+):(\d+)/.exec(at || ''); if (!m) return ''; const d = new Date(Date.UTC(+m[1], m[2] - 1, +m[3], +m[4] + 9, +m[5])); return (d.getUTCMonth() + 1) + '월 ' + d.getUTCDate() + '일 ' + String(d.getUTCHours()).padStart(2, '0') + ':' + m[5]; };
  /** 이름과 금액이 같은 신청이 또 있으면 아이디를 보고 고르게 알린다. */
  const twin = (c, list) => list.some(o => o.id !== c.id && o.amount === c.amount && o.depositor.replace(/\s/g, '') === c.depositor.replace(/\s/g, ''));
  /** 카드 충전 한 줄에 덧붙일 말. */
  const cardNote = c => c.canceling ? '카드 취소가 확인되지 않았어요. 다시 눌러 주세요.' : c.contact ? '환불 요청 · 남은 ' + won(c.left) + '원 · 연락처 ' + c.contact : '';
  if (typeof module !== 'undefined' && module.exports) { module.exports = { won, when, twin, cardNote }; return; }

  const $ = id => document.getElementById(id);
  const status = text => { $('acStatus').hidden = !text; $('acStatus').textContent = text || ''; };
  const make = (tag, cls, text) => { const el = document.createElement(tag); if (cls) el.className = cls; if (text) el.textContent = text; return el; };
  const button = (cls, text, onClick) => { const b = make('button', cls, text); b.type = 'button'; b.addEventListener('click', onClick); return b; };
  async function call(method, path, json, base = '/api/admin/points') {
    let res;
    try { res = await fetch(base + path, { method, credentials: 'same-origin', cache: 'no-store', ...(json ? { headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(json) } : {}) }); }
    catch (e) { throw new Error('인터넷 연결을 확인하고 다시 눌러 주세요.'); }
    if (res.status === 401) { location.href = '/?login=required&returnUrl=%2Fadmin%2Fcharges'; throw new Error('다시 로그인해 주세요.'); }
    const body = await res.json().catch(() => null);
    if (!res.ok) throw new Error((body && body.message) || '잠시 뒤 다시 눌러 주세요. (' + res.status + ')');
    return body;
  }
  function row(c, i, list) {
    const li = make('li', 'td-row'), who = make('div', 'td-who'), acts = make('div', 'td-acts');
    const act = async (answer, said) => {
      li.querySelectorAll('button').forEach(b => { b.disabled = true; });
      let text = said;
      try { await call('POST', '/charges/' + c.id + '/' + answer); } catch (e) { text = e.message; }
      await load().catch(() => { /* 다음에 다시 읽는다 */ });
      status(text);
    };
    who.append(make('strong', '', c.depositor), make('small', '', c.loginId + ' · ' + when(c.at)));
    li.append(who);
    if (twin(c, list)) li.append(make('p', 'td-sum', '이름과 금액이 같은 신청이 또 있어요. 아이디를 확인하세요.'));
    acts.append(button('na-btn', won(c.amount) + '원 충전', () => act('received', c.depositor + ' 님께 ' + won(c.amount) + '포인트를 충전했어요.')),
      button('td-act', '신청 취소', () => { if (confirm(c.depositor + ' 님의 충전 신청을 취소할까요?')) act('canceled', '신청을 취소했어요.'); }));
    li.append(acts);
    return li;
  }
  function cardRow(c) {
    const li = make('li', 'td-row'), who = make('div', 'td-who');
    who.append(make('strong', '', won(c.amount) + '원'), make('small', '', c.loginId + ' · ' + when(c.at)));
    if (cardNote(c)) who.append(make('small', '', cardNote(c)));
    if (c.contact && c.left < c.amount) {
      li.append(who, button('na-btn', won(c.left) + '원 돌려줬어요', async e => {
        if (!confirm(won(c.left) + '원을 계좌로 보내셨나요? 회원의 포인트 ' + won(c.left) + '을 뺍니다.')) return;
        e.target.disabled = true;
        let text = '환불을 기록했어요.';
        try { await call('POST', '/cards/' + c.id + '/sent', { amount: c.left }); } catch (x) { text = x.message; }
        await load().catch(() => { /* 다음에 다시 읽는다 */ });
        status(text);
      }));
      return li;
    }
    li.append(who, button('td-act', '결제 취소', async e => {
      if (!confirm(won(c.amount) + '원 결제를 취소하고 돈을 돌려줄까요?')) return;
      e.target.disabled = true;
      let text = '결제를 취소했어요.';
      try { await call('POST', '/cards/' + c.id + '/cancel'); } catch (x) { text = x.message; }
      await load().catch(() => { /* 다음에 다시 읽는다 */ });
      status(text);
    }));
    return li;
  }
  async function load() {
    const data = await call('GET', '/charges'), list = data.charges;
    $('acCardBox').hidden = !data.cards.length;
    $('acCards').replaceChildren(...data.cards.map(cardRow));
    $('acNone').hidden = list.length > 0;
    $('acList').replaceChildren(...list.map(row));
  }
  /** 소상공인 앱 회원의 AI 사용 여닫기(원장 지시 2026-12-28). */
  const memberAi = (method, json) => call(method, '', json, '/api/admin/codi/member-ai');
  function paintAi(data) {
    $('acAi').hidden = false;
    $('acAiNow').textContent = data.open ? '열려 있어요. 회원이 지피지기에게 물을 수 있어요.' : (data.opens ? data.opens + '에 저절로 열려요. ' : '닫혀 있어요. ') + '회원이 누르면 안내만 나오고 AI 비용이 들지 않아요.';
    $('acAiTurn').textContent = data.open ? '닫기' : '열기';
    $('acAiTurn').dataset.next = String(!data.open);
  }
  $('acAiTurn').addEventListener('click', async e => {
    e.target.disabled = true;
    try { paintAi(await memberAi('POST', { open: e.target.dataset.next === 'true' })); status('바꿨어요.'); } catch (x) { status(x.message); }
    e.target.disabled = false;
  });
  memberAi('GET').then(paintAi).catch(e => status(e.message));
  document.addEventListener('visibilitychange', () => { if (!document.hidden) load().catch(() => { /* 다음에 다시 읽는다 */ }); });
  load().catch(e => status(e.message));
})();
