(() => {
  'use strict';
  const image = document.querySelector('#frame');
  const state = document.querySelector('#state');
  const id = location.pathname.split('/').pop();
  let sequence = -1;
  let url;
  let timer;
  let active;

  function clearFrame() {
    image.hidden = true;
    image.removeAttribute('src');
    if (url) URL.revokeObjectURL(url);
    url = null;
    sequence = -1;
  }

  function suspend() {
    clearTimeout(timer);
    if (active) active.abort();
    active = null;
    clearFrame();
  }

  async function update() {
    if (document.hidden || active) return;
    clearTimeout(timer);
    const request = new AbortController();
    active = request;
    let delay = 750;
    try {
      const response = await fetch('/api/dashboard/codi-agent/work-screen/' + id + '?after=' + sequence,
        {cache: 'no-store', signal: request.signal});
      if (request.signal.aborted) return;
      if ([401, 403, 404].includes(response.status)) {
        clearFrame();
        state.textContent = '작업을 열 수 없습니다. 코디 대화에서 다시 확인해 주세요.';
        delay = 0;
        return;
      }
      if (!response.ok) throw new Error();
      const status = response.headers.get('X-Codi-Job-Status');
      if (response.status === 200) {
        const blob = await response.blob();
        if (request.signal.aborted) return;
        if (blob.type !== 'image/jpeg') throw new Error();
        clearFrame();
        sequence = Number(response.headers.get('X-Codi-Frame'));
        url = URL.createObjectURL(blob);
        image.src = url;
        image.hidden = false;
      } else if (!response.headers.has('X-Codi-Frame')) clearFrame();
      const labels = {queued: '학원 PC가 작업을 가져가기를 기다리고 있습니다.',
        completed: '입력 연습이 끝났습니다.', failed: '입력 연습이 중단됐습니다.'};
      state.textContent = labels[status] || (sequence < 0 ? '학원 PC의 첫 화면을 기다리고 있습니다.'
        : sequence === 5 ? '입력 완료 · 원장 확인 대기' : '학원 PC에서 입력 중');
      if (status === 'running' && sequence < 5) delay = 300;
      if (status === 'completed' || status === 'failed') delay = sequence < 0 ? 0 : 15000;
    } catch (_) {
      if (!request.signal.aborted) {
        state.textContent = '연결이 끊겼습니다. 다시 연결 중입니다.';
        delay = 2000;
      }
    } finally {
      if (active === request) {
        active = null;
        if (delay && !document.hidden) timer = setTimeout(update, delay);
      }
    }
  }

  document.addEventListener('visibilitychange', () => document.hidden ? suspend() : update());
  window.addEventListener('pagehide', suspend);
  window.addEventListener('pageshow', update);
  update();
})();
