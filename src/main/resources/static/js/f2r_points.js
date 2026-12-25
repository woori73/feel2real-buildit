/** 회원 포인트(/points)와 관리자 확인(/admin/points) 화면. */
(function (root) {
  const won = (n) => Number(n).toLocaleString('ko-KR');
  const signed = (n) => (Number(n) > 0 ? '+' : '') + won(n);
  // 서버 시각은 UTC로 온다.
  const day = (at) => new Date(String(at).replace(/Z?$/, 'Z')).toLocaleDateString('ko-KR', { timeZone: 'Asia/Seoul', month: 'long', day: 'numeric' });
  const examName = (e) => `${e.school} ${e.grade}학년 ${e.term} ${e.subject}`;
  /** 확인 중인 충전·기출과, 받지 못한 기출의 이유. */
  function waitingRows(data) {
    return [
      ...data.charges.map((c) => ({ title: `충전 ${won(c.amount)}원`, sub: `${c.depositor} · ${day(c.at)} 신청`, cancel: c.id })),
      ...data.exams.filter((e) => e.status !== 'DONE').map((e) => ({ title: examName(e), sub: e.status === 'REJECTED' ? e.reply : `${day(e.at)} 올림` })),
    ];
  }
  const helpers = { won, signed, day, examName, waitingRows };
  if (typeof module !== 'undefined' && module.exports) { module.exports = helpers; return; }

  const $ = (id) => document.getElementById(id);
  function el(tag, text, className) {
    const node = document.createElement(tag);
    if (text != null) node.textContent = text;
    if (className) node.className = className;
    return node;
  }
  function row(title, sub, ...right) {
    const li = el('li');
    const left = el('div', title);
    if (sub) left.append(el('small', sub));
    li.append(left);
    if (right.length) { const acts = el('div', null, 'acts'); acts.append(...right); li.append(acts); }
    return li;
  }
  function fill(id, rows, empty) { $(id).replaceChildren(...(rows.length ? rows : [el('li', empty, 'empty')])); }
  function say(text, bad) { $('notice').textContent = text; $('notice').className = bad ? 'bad' : ''; if (text) $('notice').scrollIntoView({ block: 'nearest' }); }
  async function call(url, body) {
    const form = body instanceof FormData;
    const res = await root.fetchAuth(url, body === undefined ? { redirectOnForbidden: false }
      : { method: 'POST', redirectOnForbidden: false, headers: form ? {} : { 'Content-Type': 'application/json' }, body: form ? body : JSON.stringify(body) });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) throw new Error(data.message || '처리하지 못했습니다. 잠시 뒤 다시 해 주세요.');
    return data;
  }
  async function act(button, done, work) {
    button.disabled = true;
    try { await work(); await load(); say(done); } catch (e) { say(e.message, true); } finally { button.disabled = false; }
  }
  function button(text, plain, onClick) {
    const b = el('button', text, plain ? 'plain' : ''); b.type = 'button'; b.addEventListener('click', () => onClick(b)); return b;
  }
  function link(text, href) { const a = el('a', text, 'button plain'); a.href = href; return a; }
  function amount(n) { return el('span', signed(n), 'amount' + (n > 0 ? ' in' : '')); }
  function onSubmit(id, done, work) {
    const form = $(id);
    if (form) form.addEventListener('submit', (e) => { e.preventDefault(); act(form.querySelector('button[type=submit]'), done, async () => { await work(form); form.reset(); }); });
  }

  async function loadMine() {
    const data = await call('/api/points');
    $('balance').textContent = won(data.balance);
    fill('products', data.products.map((p) => row(p.title, `${p.questionCount}문항 · ${won(p.price)}포인트`, p.owned
      ? link('내려받기', `/points/products/${p.id}.pdf`)
      : button('받기', false, (b) => {
        if (confirm(`${won(p.price)}포인트를 쓰고 「${p.title}」을 받을까요?`)) act(b, '받았습니다. 「내려받기」를 눌러 주세요.', () => call(`/api/points/products/${p.id}/buy`, {}));
      }))), '지금 받을 수 있는 변형 문제가 없습니다. 올라오면 여기에 보입니다.');
    const waiting = waitingRows(data);
    $('waitingBox').hidden = !waiting.length;
    fill('waiting', waiting.map((w) => row(w.title, w.sub, ...(w.cancel
      ? [button('신청 취소', true, (b) => act(b, '충전 신청을 취소했습니다.', () => call(`/api/points/charges/${w.cancel}/cancel`, {})))] : []))), '');
    fill('entries', data.entries.map((e) => row(e.memo, day(e.at), amount(e.amount))), '아직 내역이 없습니다.');
  }

  async function loadAdmin() {
    const data = await call('/api/admin/points');
    fill('charges', data.charges.map((c) => row(`${c.depositor} · ${won(c.amount)}원`, `${c.loginId} · ${day(c.at)} 신청`,
      button('입금 확인', false, (b) => act(b, '포인트를 넣었습니다.', () => call(`/api/admin/points/charges/${c.id}/received`, {}))),
      button('취소', true, (b) => confirm('이 충전 신청을 취소할까요?') && act(b, '충전 신청을 취소했습니다.', () => call(`/api/admin/points/charges/${c.id}/canceled`, {}))))), '확인할 입금이 없습니다.');
    fill('exams', data.exams.map((e) => row(examName(e), `${e.loginId} · ${day(e.at)} 올림`,
      ...e.files.map((f, i) => link(`파일 ${i + 1}`, `/api/admin/points/files/${f.id}`)),
      button(`${won(data.examReward)}포인트 주기`, false, (b) => act(b, '포인트를 넣었습니다.', () => call(`/api/admin/points/exams/${e.id}/accept`, {}))),
      button('받지 않기', true, (b) => { const reply = prompt('학생에게 알려 줄 내용', '시험지가 잘 보이지 않습니다. 다시 찍어 올려 주세요.'); if (reply) act(b, '알렸습니다.', () => call(`/api/admin/points/exams/${e.id}/reject`, { reply })); }))), '새로 올라온 기출이 없습니다.');
    fill('products', data.products.map((p) => row(p.title, `${p.questionCount}문항 · ${won(p.price)}포인트 · ${p.sold}명 받음 · ${p.visible ? '보이는 중' : '숨김'}`,
      link('열기', `/points/products/${p.id}.pdf`),
      button(p.visible ? '숨기기' : '보이기', !!p.visible, (b) => act(b, p.visible ? '숨겼습니다.' : '회원에게 보입니다.', () => call(`/api/admin/points/products/${p.id}/visible`, { visible: !p.visible }))))), '올린 변형 문제가 없습니다.');
    fill('members', data.members.map((m) => row(m.loginId, `${won(m.balance)}포인트`, ...(m.refundable > 0
      ? [button('환불 기록', true, (b) => {
        const answer = prompt(`계좌로 돌려준 금액 (${won(m.refundable)}원까지)`, m.refundable);
        if (answer) act(b, '환불한 만큼 포인트를 뺐습니다.', () => call('/api/admin/points/refunds', { userId: m.id, amount: Number(answer), requestId: crypto.randomUUID() }));
      })] : []))), '아직 포인트를 가진 회원이 없습니다.');
    fill('entries', data.entries.map((e) => row(e.memo, `${e.loginId} · ${day(e.at)}`, amount(e.amount))), '아직 내역이 없습니다.');
  }

  const admin = !!$('adminPoints');
  const load = admin ? loadAdmin : loadMine;
  if (admin) {
    onSubmit('productForm', '올렸습니다. 확인한 뒤 「보이기」를 눌러 주세요.', (f) => call('/api/admin/points/products', new FormData(f)));
  } else {
    onSubmit('chargeForm', '신청했습니다. 아래 계좌로 보내 주세요.', (f) => call('/api/points/charges', { amount: Number(f.amount.value), depositor: f.depositor.value }));
    onSubmit('examForm', '올렸습니다. 확인한 뒤 포인트가 들어옵니다.', (f) => call('/api/points/exams', new FormData(f)));
    const invite = $('inviteLink');
    invite.value = location.origin + invite.dataset.path;
    $('share').addEventListener('click', async () => {
      try {
        if (navigator.share) await navigator.share({ title: 'F2R', text: '무료 주간지와 변형 문제', url: invite.value });
        else { await navigator.clipboard.writeText(invite.value); say('추천 링크를 복사했습니다. 친구에게 붙여 넣어 보내 주세요.'); }
      } catch (e) { if (e.name !== 'AbortError') { invite.select(); say('링크를 길게 눌러 복사해 주세요.', true); } }
    });
  }
  load().catch((e) => say(e.message, true));
})(typeof window === 'undefined' ? globalThis : window);
