(() => {
  const card = document.getElementById('codiAbsenceSchedule');
  if (!card) return;
  let owner = null, timer, generation = 0;

  function hide() {
    card.hidden = true;
    card.replaceChildren();
  }

  async function refresh() {
    clearTimeout(timer);
    const current = ++generation;
    if (!owner || document.hidden) return;
    let hasSchedule = false;
    try {
      const response = await fetch('/api/dashboard/codi-agent/absence-schedule', {
        credentials: 'same-origin', cache: 'no-store'
      });
      if (current !== generation) return;
      if (!response.ok) {
        if (response.status === 401 || response.status === 403) hide();
        return;
      }
      const [schedule] = await response.json();
      if (current !== generation) return;
      if (!schedule) { hide(); return; }
      hasSchedule = true;
      const title = '매일 ' + schedule.time + ' 결석 알림';
      const report = schedule.reportedAt ? schedule.reportedAt.substring(0, 16).replace('T', ' ')
        + ' 기준 · 결석 ' + schedule.absentCount + '명' : '첫 알림을 기다리고 있어요.';
      const next = '다음 알림 ' + schedule.nextRun.substring(0, 16).replace('T', ' ');
      const text = [title, report, next].join('\n');
      if (card.textContent !== text) card.textContent = text;
      card.hidden = false;
    } catch {
      // Retry while the app is visible.
    } finally {
      if (current === generation && owner && !document.hidden)
        timer = setTimeout(refresh, hasSchedule || !card.hidden ? 30000 : 120000);
    }
  }

  window.addEventListener('codi-session', event => {
    owner = event.detail?.principal;
    hide();
    void refresh();
  });
  window.addEventListener('codi-approval-completed', refresh);
  document.addEventListener('visibilitychange', refresh);
  window.addEventListener('pagehide', () => { ++generation; clearTimeout(timer); hide(); });
  window.addEventListener('pageshow', refresh);
})();
