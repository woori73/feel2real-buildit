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
  /** 기한은 한국 날짜(2027-01-28)로 온다. 올해가 아니면 연도를 붙인다. */
  function untilText(until, now = new Date()) {
    const [y, m, d] = until.split('-').map(Number);
    const year = Number(now.toLocaleDateString('en-US', { timeZone: 'Asia/Seoul', year: 'numeric' }));
    return `${y === year ? '' : `${y}년 `}${m}월 ${d}일`;
  }
  /** 쓸 수 있는 포인트를 끝나는 날짜별로. 충전 포인트의 기한이 지났으면 돌려받을 돈을 맨 끝에 보인다. */
  function periodRows(data, now) {
    const rows = data.periods.map((p) => ({ title: `${untilText(p.until, now)}까지`, sub: p.paid ? '충전한 포인트' : '받은 포인트', amount: `${won(p.amount)}포인트` }));
    if (data.late.points > 0) rows.push({ title: '1년이 지난 충전 포인트', sub: `${won(data.late.points)}포인트 · 쓸 수는 없고 돈으로 돌려드립니다`, amount: `${won(data.late.won)}원` });
    return rows;
  }
  /** 카드 충전 한 건을 회원이 어떻게 돌려받는지: 다 남았으면 바로 취소, 일부를 썼으면 부탁. */
  function cardView(c) {
    const whole = c.canceling || c.left >= c.amount;
    const sub = c.canceling ? '취소를 확인하는 중입니다. 다시 누르면 이어서 확인합니다.' : c.asked ? `남은 ${won(c.left)}원 환불을 요청했습니다. 연락드리겠습니다.`
      : whole ? `${day(c.at)} · 쓰지 않아 바로 취소할 수 있습니다` : `${day(c.at)} · 남은 ${won(c.left)}원`;
    return { title: `카드 충전 ${won(c.amount)}원`, sub, act: whole ? 'cancel' : c.asked ? null : 'ask' };
  }
  /** 쓰고 받은 내역에, 기한이 지나 사라진 포인트를 날짜 순서대로 끼운다. */
  function historyRows(data) {
    const ended = data.ended.map((p) => ({ memo: `기간이 끝난 ${p.paid ? '충전 ' : ''}포인트`, at: `${p.until}T14:59:59`, amount: -p.amount }));
    return [...data.entries, ...ended].sort((a, b) => String(b.at).slice(0, 19).localeCompare(String(a.at).slice(0, 19)));
  }
  const GRADES = { 7: '중1', 8: '중2', 9: '중3', 10: '고1', 11: '고2', 12: '고3' };
  /** 관리자에게 보일 의뢰 한 건: 제목, 내용, 보낼 수 있는지(문제지와 해설지가 모두 있어야 한다). */
  function orderView(o) {
    const has = (kind) => o.files.some((f) => f.kind === kind);
    const made = [has('QUESTION') && '문제지', has('ANSWER') && '해설지'].filter(Boolean).join('·');
    const state = o.status === 'SENT' ? '보냄' : o.status === 'REFUNDED' ? `돌려드림 · ${o.reply}` : made ? `${made} 준비됨` : '만드는 중';
    return {
      title: `${o.school} ${GRADES[o.grade] || ''} ${o.subject} ${o.term} · ${o.count}문항`,
      lines: [`${day(o.at)} 의뢰${o.examDate ? ` · 시험 ${o.examDate}` : ''} · ${state}`, `범위: ${o.rangeText}`, ...(o.tips ? [`강조: ${o.tips}`] : [])],
      open: o.status === 'PAID',
      ready: o.status === 'PAID' && has('QUESTION') && has('ANSWER'),
    };
  }
  /** 관리자 자료 목록 한 줄: 누구에게, 종류, 문항, 값, 받은 사람 수, 보이는지. */
  function productText(p) {
    return [p.audience === 'TEACHER' ? '원장·강사' : '학생', p.kind, p.questionCount > 0 ? `${p.questionCount}문항` : null, `${won(p.price)}포인트`,
      `${p.sold}명 받음`, p.visible ? '보이는 중' : '숨김'].filter(Boolean).join(' · ');
  }
  const FILE_NAMES = { EXAM: '기출', NOTE: '필기', QUESTION: '문제지', ANSWER: '해설지' };
  const helpers = { cardView, untilText, periodRows, historyRows, productText, orderView, won, signed, day, examName, waitingRows };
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
    const periods = periodRows(data);
    $('periodBox').hidden = !periods.length;
    fill('periods', periods.map((p) => row(p.title, p.sub, el('span', p.amount, 'amount'))), '');
    fill('products', data.products.map((p) => row(p.title, `${p.questionCount}문항 · ${won(p.price)}포인트`, p.owned
      ? link('내려받기', `/points/products/${p.id}.pdf`)
      : button('받기', false, (b) => {
        if (confirm(`${won(p.price)}포인트를 쓰고 「${p.title}」을 받을까요?`)) act(b, '받았습니다. 「내려받기」를 눌러 주세요.', () => call(`/api/points/products/${p.id}/buy`, {}));
      }))), '지금 받을 수 있는 변형 문제가 없습니다. 올라오면 여기에 보입니다.');
    const waiting = waitingRows(data);
    $('waitingBox').hidden = !waiting.length;
    fill('waiting', waiting.map((w) => row(w.title, w.sub, ...(w.cancel
      ? [button('신청 취소', true, (b) => act(b, '충전 신청을 취소했습니다.', () => call(`/api/points/charges/${w.cancel}/cancel`, {})))] : []))), '');
    $('cardsBox').hidden = !data.cards.length;
    fill('cards', data.cards.map((c) => {
      const v = cardView(c);
      return row(v.title, v.sub, ...(v.act === 'cancel' ? [button('결제 취소', true, (b) => {
        if (confirm(`${won(c.amount)}원 결제를 취소할까요? 돈은 결제한 카드로 돌아가고, 포인트 ${won(c.amount)}이 빠집니다.`)) act(b, '결제를 취소했습니다. 카드에서 빠진 돈은 카드 회사가 돌려드립니다.', () => call(`/api/points/cards/${c.id}/cancel`, {}));
      })] : v.act === 'ask' ? [button('환불 요청', true, (b) => {
        const contact = prompt(`이미 쓴 포인트가 있어 남은 ${won(c.left)}원을 따로 돌려드립니다. 연락받을 전화번호를 적어 주세요.`);
        if (contact) act(b, '환불을 요청했습니다. 연락드리겠습니다.', () => call(`/api/points/cards/${c.id}/refund-request`, { contact }));
      })] : []));
    }), '');
    fill('entries', historyRows(data).map((e) => row(e.memo, day(e.at), amount(e.amount))), '아직 내역이 없습니다.');
  }

  async function loadAdmin() {
    const data = await call('/api/admin/points');
    fill('charges', data.charges.map((c) => row(`${c.depositor} · ${won(c.amount)}원`, `${c.loginId} · ${day(c.at)} 신청`,
      button('입금 확인', false, (b) => act(b, '포인트를 넣었습니다.', () => call(`/api/admin/points/charges/${c.id}/received`, {}))),
      button('취소', true, (b) => confirm('이 충전 신청을 취소할까요?') && act(b, '충전 신청을 취소했습니다.', () => call(`/api/admin/points/charges/${c.id}/canceled`, {}))))), '확인할 입금이 없습니다.');
    const orders = await call('/api/admin/points/orders');
    fill('orderRows', orders.orders.map((o) => {
      const v = orderView(o);
      const li = row(v.title, null, ...o.files.map((f) => link(FILE_NAMES[f.kind], `/api/admin/points/orders/files/${f.id}`)), ...(v.ready
        ? [button('보내기', false, (b) => confirm('문제지와 해설지를 학생에게 보낼까요?') && act(b, '보냈습니다.', () => call(`/api/admin/points/orders/${o.id}/send`, {})))] : []), ...(v.open
        ? [button('포인트 돌려주기', true, (b) => { const reply = prompt(`${won(o.price)}포인트를 모두 돌려줍니다. 학생에게 알려 줄 내용`, '시험 범위 자료가 모자라 만들기 어려워요.'); if (reply) act(b, '돌려주었습니다.', () => call(`/api/admin/points/orders/${o.id}/give-back`, { reply })); })] : []));
      v.lines.forEach((text) => li.firstChild.append(el('small', text)));
      return li;
    }), '새 의뢰가 없습니다.');
    fill('exams', data.exams.map((e) => row(examName(e), `${e.loginId} · ${day(e.at)} 올림`,
      ...e.files.map((f, i) => link(`파일 ${i + 1}`, `/api/admin/points/files/${f.id}`)),
      button(`${won(data.examReward)}포인트 주기`, false, (b) => act(b, '포인트를 넣었습니다.', () => call(`/api/admin/points/exams/${e.id}/accept`, {}))),
      button('받지 않기', true, (b) => { const reply = prompt('학생에게 알려 줄 내용', '시험지가 잘 보이지 않습니다. 다시 찍어 올려 주세요.'); if (reply) act(b, '알렸습니다.', () => call(`/api/admin/points/exams/${e.id}/reject`, { reply })); }))), '새로 올라온 기출이 없습니다.');
    fill('products', data.products.map((p) => row(p.title, productText(p),
      link('열기', `/points/products/${p.id}.pdf`),
      ...(Number(p.hwpx) ? [link('한글', `/points/products/${p.id}/file.hwpx`)] : []),
      button('값 바꾸기', true, (b) => { const price = prompt(`「${p.title}」 포인트`, p.price); if (price !== null && price.trim() !== '') act(b, '값을 바꿨습니다.', () => call(`/api/admin/points/products/${p.id}/price`, { price: Number(price) })); }),
      button(p.visible ? '숨기기' : '보이기', !!p.visible, (b) => act(b, p.visible ? '숨겼습니다.' : '회원에게 보입니다.', () => call(`/api/admin/points/products/${p.id}/visible`, { visible: !p.visible }))))), '올린 자료가 없습니다.');
    fill('members', data.members.map((m) => row(m.loginId, `${won(m.balance)}포인트`, ...(m.refundable > 0
      ? [button('환불 기록', true, (b) => {
        const answer = prompt(`계좌로 돌려준 금액 (${won(m.refundable)}원까지)`, m.refundable);
        if (answer) act(b, '환불한 만큼 포인트를 뺐습니다.', () => call('/api/admin/points/refunds', { userId: m.id, amount: Number(answer), requestId: crypto.randomUUID() }));
      })] : []), ...(m.lateWon > 0
      ? [button(`기간 지난 충전 환불 ${won(m.lateWon)}원`, true, (b) => confirm(`${m.loginId} 님께 ${won(m.lateWon)}원을 계좌로 보내셨나요? 1년이 지난 충전 포인트 ${won(m.latePoints)}포인트를 모두 뺍니다.`)
        && act(b, '환불을 기록했습니다.', () => call('/api/admin/points/late-refunds', { userId: m.id, won: m.lateWon, requestId: crypto.randomUUID() })))] : []))), '아직 포인트를 가진 회원이 없습니다.');
    fill('entries', data.entries.map((e) => row(e.memo, `${e.loginId} · ${day(e.at)}`, amount(e.amount))), '아직 내역이 없습니다.');
  }

  const admin = !!$('adminPoints');
  const load = admin ? loadAdmin : loadMine;
  if (admin) {
    onSubmit('productForm', '올렸습니다. 확인한 뒤 「보이기」를 눌러 주세요.', (f) => call('/api/admin/points/products', new FormData(f)));
  } else {
    onSubmit('chargeForm', '신청했습니다. 아래 계좌로 보내 주세요.', (f) => call('/api/points/charges', { amount: Number(f.amount.value), depositor: f.depositor.value, guardianOk: f.guardianOk.checked }));
    onSubmit('cardForm', '결제 화면을 엽니다.', async (f) => { location.href = (await call('/api/points/card', { amount: Number(f.amount.value), guardianOk: f.guardianOk.checked })).url; });
    onSubmit('examForm', '올렸습니다. 확인한 뒤 포인트가 들어옵니다.', (f) => call('/api/points/exams', new FormData(f)));
    if (location.hash === '#invite') { $('invite').open = true; $('invite').scrollIntoView(); }
    const invite = $('inviteLink');
    invite.value = location.origin + invite.dataset.path;
    $('share').addEventListener('click', async () => {
      try {
        if (navigator.share) await navigator.share({ title: 'F2R', text: '무료 주간지와 변형 문제. 가입하면 1,500포인트를 드립니다.', url: invite.value });
        else { await navigator.clipboard.writeText(invite.value); say('추천 링크를 복사했습니다. 받을 분에게 붙여 넣어 보내 주세요.'); }
      } catch (e) { if (e.name !== 'AbortError') { invite.select(); say('링크를 길게 눌러 복사해 주세요.', true); } }
    });
  }
  // 자료실에서 포인트가 모자라 왔으면 충전 칸을 펴서 보인다. 목록이 채워진 뒤에 옮겨야 자리가 밀리지 않는다.
  load().catch((e) => say(e.message, true)).then(() => {
    if (admin || location.hash !== '#charge') return;
    const box = $('cardBox') || $('chargeBox');
    if (box) box.open = true;
    $('charge').scrollIntoView();
  });
})(typeof window === 'undefined' ? globalThis : window);
