(() => {
  'use strict';
  const page = document.getElementById('cloud-state');
  const root = '/api/dashboard/codi-agent/cloud-work/';
  const intervals = new Map();
  const won = (value) => new Intl.NumberFormat('ko-KR').format(value) + '원';
  const messages = {
    approved: '승인 완료 · 클라우드 워커 대기 중',
    running: '클라우드에서 처리 중',
    expired: '작업 시간이 지났습니다.',
    APPROVAL_WAIT: '승인을 기다려요. 작업을 다시 요청해 주세요.',
    FAILED: '사이트에서 작업을 완료하지 못했습니다.',
    PHONE_REQUIRED: '휴대폰 확인 필요 · 사이트에서 직접 인증해 주세요.',
  };

  function line(parent, text) {
    const p = document.createElement('p');
    p.textContent = text;
    parent.append(p);
  }

  function result(data, id) {
    const parent = document.getElementById('cloud-result');
    const value = data.result;
    if (!parent || value?.outcome !== 'DONE') return;
    parent.replaceChildren();
    if (value.filled !== undefined) {
      line(parent, value.filled + '칸 입력 완료 · 제출 전 중단. 브라우저 작업을 종료했습니다.');
      return;
    }
    line(parent, value.from + ' ~ ' + value.through);
    line(parent, '합계 ' + won(value.total));
    if (value.count !== undefined) {
      line(parent, value.count + '건');
      const link = document.createElement('a');
      link.href = root + id + '/csv';
      link.textContent = '월간 집계 CSV 내려받기';
      parent.append(link);
    }
    if (value.rows) {
      const table = document.createElement('table');
      const header = table.createTHead().insertRow();
      for (const label of ['카드사', '카드 끝 4자리', '매출']) {
        const cell = document.createElement('th');
        cell.scope = 'col';
        cell.textContent = label;
        header.append(cell);
      }
      const body = table.createTBody();
      for (const item of value.rows) {
        const row = body.insertRow();
        row.insertCell().textContent = item.issuer;
        row.insertCell().textContent = item.lastFour ? '•••• ' + item.lastFour : '—';
        row.insertCell().textContent = won(item.amount);
      }
      parent.append(table);
    }
  }

  async function update(id, element) {
    intervals.delete(element);
    if (!element.isConnected) return;
    try {
      const response = await fetch(root + id, {cache: 'no-store', signal: AbortSignal.timeout(8000)});
      if (!response.ok) {
        element.textContent = '작업을 확인할 수 없습니다.';
        return;
      }
      const data = await response.json();
      const outcome = data.result?.outcome;
      element.textContent = outcome === 'DONE' ? (page ? '로그인 끝남 · 작업 완료' :
        data.result.total !== undefined ? '합계 ' + won(data.result.total) +
          (data.result.count !== undefined ? ' · ' + data.result.count + '건' : '') : '신고서 입력 완료 · 제출 전 중단')
        : messages[outcome || data.status] || '작업 결과를 확인해 주세요.';
      if (page) {
        document.getElementById('cloud-title').textContent = data.title;
        result(data, id);
      }
      if (!outcome && ['approved', 'running'].includes(data.status)) {
        intervals.set(element, setTimeout(() => update(id, element), 3000));
      }
    } catch {
      if (element.isConnected) intervals.set(element, setTimeout(() => update(id, element), 6000));
    }
  }

  function observeLinks() {
    for (const link of document.querySelectorAll('a[data-cloud-job]:not([data-cloud-observed])')) {
      link.dataset.cloudObserved = 'true';
      const state = document.createElement('span');
      state.setAttribute('role', 'status');
      state.className = 'codi-cloud-state';
      link.after(document.createTextNode(' · '), state);
      update(link.dataset.cloudJob, state);
    }
  }
  if (page) {
    update(location.pathname.split('/').pop(), page);
  } else {
    new MutationObserver(observeLinks).observe(document.body, {childList: true, subtree: true});
    observeLinks();
  }
  window.addEventListener('pagehide', () => {
    for (const timer of intervals.values()) clearTimeout(timer);
    intervals.clear();
  });
})();
