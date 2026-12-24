// 「장부 수집」 화면: 원장이 직접 받은 카드매출 엑셀 → 건수·합계 확인 → 장부에 넣기. 로그인 정보는 다루지 않는다.
(function (root) {
  'use strict';
  const API = '/api/tutor/easy/ledger-collect';
  const won = n => Number(n || 0).toLocaleString('ko-KR') + '원';
  const day = iso => { const [, m, d] = iso.split('-'); return Number(m) + '월 ' + Number(d) + '일'; };

  function latestText(status) {
    return status.latest ? '장부에 ' + day(status.latest) + ' 거래까지 들어 있어요.' : '아직 넣은 카드매출이 없어요.';
  }

  function numbers(p) {
    const rows = [['기간', day(p.from) + ' ~ ' + day(p.to)], ['전체', p.count + '건'], ['승인', won(p.approvedTotal)]];
    if (p.canceledTotal) rows.push(['취소', won(p.canceledTotal)]);
    rows.push(['합계', won(p.netTotal)], ['새로 넣을 거래', p.newCount + '건']);
    if (p.existingCount) rows.push(['이미 있어 뺄 거래', p.existingCount + '건']);
    return rows;
  }

  function savedText(r) {
    let text = r.saved ? '장부에 ' + r.saved + '건을 넣었어요.' : '새로 넣을 거래가 없었어요.';
    if (r.existing) text += ' 이미 있던 ' + r.existing + '건은 뺐어요.';
    if (r.errors) text += ' ' + r.errors + '건은 넣지 못해 확인이 필요해요.';
    return text;
  }

  async function read(response) {
    if (response.ok) return response.json();
    const text = response.status === 400 ? (await response.text()).trim() : '';
    if (response.status === 401 || response.status === 403) throw new Error('F2R에 다시 로그인해 주세요.');
    throw new Error(text && text.length < 400 && !text.startsWith('<') && !text.startsWith('{') ? text : '처리하지 못했어요. 잠시 뒤 다시 해 주세요.');
  }

  function bind(win, doc) {
    const el = id => doc.getElementById(id);
    let list = [], file = null, seen = null, turn = 0;
    const current = () => list.find(s => String(s.businessId) === el('business').value) || list[0];
    const say = (text, bad) => { el('message').textContent = text; el('message').className = bad ? 'bad' : ''; };
    const reset = () => { turn++; file = null; seen = null; el('result').hidden = true; el('file').value = ''; };
    const form = extra => {
      const data = new win.FormData();
      data.append('file', file);
      data.append('businessId', current().businessId);
      for (const [k, v] of Object.entries(extra || {})) data.append(k, v);
      return data;
    };

    function show() {
      const status = current();
      el('latest').textContent = status ? latestText(status) : '연결된 사업체가 없어요.';
      el('periods').replaceChildren(...(status ? status.periods : []).map(p => {
        const li = doc.createElement('li');
        li.textContent = p.from + ' ~ ' + p.to;
        return li;
      }));
    }

    async function load() {
      const before = el('business').value;
      list = await read(await win.fetch(API, { credentials: 'same-origin', cache: 'no-store' }));
      el('business').replaceChildren(...list.map(s => {
        const option = doc.createElement('option');
        option.value = String(s.businessId); option.textContent = s.name;
        return option;
      }));
      if (list.some(s => String(s.businessId) === before)) el('business').value = before;
      el('business').hidden = list.length < 2;
      show();
    }

    el('business').addEventListener('change', () => { reset(); say(''); show(); });
    el('file').addEventListener('change', async () => {
      const picked = el('file').files[0];
      if (!picked || !current()) return;
      reset();
      file = picked;
      const mine = turn;
      say('파일을 읽고 있어요.');
      try {
        const p = await read(await win.fetch(API + '/preview', { method: 'POST', credentials: 'same-origin', body: form() }));
        if (mine !== turn) return;
        seen = p;
        el('numbers').replaceChildren(...numbers(p).flatMap(([k, v]) => {
          const dt = doc.createElement('dt'), dd = doc.createElement('dd');
          dt.textContent = k; dd.textContent = v;
          return [dt, dd];
        }));
        el('result').hidden = false;
        el('save').hidden = !p.newCount;
        say(p.newCount ? '' : '이미 장부에 다 들어 있어요.');
      } catch (e) {
        if (mine === turn) say(e.message, true);
      }
    });
    el('save').addEventListener('click', async () => {
      if (!seen) return;
      el('save').disabled = true;
      say('장부에 넣고 있어요.');
      try {
        const r = await read(await win.fetch(API + '/save', { method: 'POST', credentials: 'same-origin',
          body: form({ count: seen.count, netTotal: seen.netTotal }) }));
        reset();
        say(savedText(r), r.errors > 0);
        await load().catch(() => {});
      } catch (e) {
        say(e.message, true);
      } finally {
        el('save').disabled = false;
      }
    });
    return load().catch(e => { el('latest').textContent = e.message; });
  }

  const api = { latestText, numbers, savedText, read, bind };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (root && root.document) bind(root, root.document);
})(typeof window !== 'undefined' ? window : null);
