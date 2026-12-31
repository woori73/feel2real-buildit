// A status-only view. No browser capture, frames, external messaging or persisted approval.
// Only a trusted APK adapter may supply channel. Never derive it from page data.
export function mountShare(panel, channel = null) {
  if (!panel || !channel) return; // Static, disabled fallback also works without JS.
  const [start, pause, resume, stop] = panel.querySelectorAll('button');
  const output = panel.querySelector('[role=status]');
  const binding = channel.binding;
  let state, generation = 0;
  function show(next) {
    state = next;
    const labels = {off:'공유 꺼짐', pending:'휴대폰 승인 대기', live:'공유 중 · 읽기 전용',
      paused:'일시정지 중', closed:'연결 종료 · 공유 꺼짐'};
    output.textContent = labels[next] + (next === 'live' || next === 'pending'
      ? ' · 전송 대상은 공식 코디 앱의 가상 연습실' : ' · 전송 대상 없음');
    start.disabled = next !== 'off';
    pause.disabled = next !== 'live';
    resume.disabled = next !== 'paused';
    stop.disabled = !['pending','live','paused'].includes(next);
  }
  function valid() {
    return !!binding && channel.binding === binding && channel.isApprovedDemo(binding) === true;
  }
  function end() {
    if (state === 'closed') return;
    generation++;
    show('closed');
    channel.stop(binding);
  }
  function request() {
    if (!valid()) return end();
    const current = ++generation;
    show('pending');
    channel.requestPhoneApproval(binding, current).then(result => {
      if (current !== generation) return;
      if (!valid() || result?.binding !== binding || result.generation !== current ||
          result.phoneConfirmed !== true) return end();
      show('live');
    }).catch(end);
  }
  if (!valid()) return;
  show('off');
  start.onclick = resume.onclick = request;
  pause.onclick = () => {
    generation++;
    show('paused');
    channel.pause(binding);
  };
  stop.onclick = end;
  channel.onInvalidated(end);
  window.addEventListener('pagehide', end, {once:true});
  document.addEventListener('visibilitychange', () => { if (document.hidden) end(); });
}

mountShare(document.getElementById('scShare'));
