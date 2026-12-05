'use strict';

function handoffSteps(shell, copied) {
  const steps = [shell ? 'Play 스토어에서 「열기」' : 'Claude 열기', '입력창을 길게 눌러 「붙여넣기」', '보내기 ↑'];
  if (!copied) steps.unshift('위 문장을 직접 길게 눌러 복사');
  return steps;
}

function bindHandoff(doc, shell, copy, openClaude) {
  const dialog = doc.getElementById('codiHandoff');
  if (!dialog) return;
  const q = key => dialog.querySelector(`[data-handoff-${key}]`);
  const close = () => dialog.close ? dialog.close() : dialog.removeAttribute('open');
  let onLaunch;
  q('close').addEventListener('click', close);
  q('go').addEventListener('click', async () => {
    try {
      await openClaude();
      onLaunch?.();
      close();
    } catch {
      q('status').textContent = 'Claude를 열 수 없습니다. 다시 시도해 주세요.';
    }
  });
  return async (sentence, launched) => {
    let copied = false;
    try { copied = await copy(sentence); } catch { /* Manual copying is available below. */ }
    onLaunch = launched;
    q('say').textContent = copied ? `「${sentence}」` : sentence;
    q('copied').textContent = copied ? '복사했어요' : '문장을 복사하지 못했어요';
    const steps = q('steps');
    steps.textContent = '';
    for (const text of handoffSteps(shell, copied)) {
      const li = doc.createElement('li');
      li.textContent = text;
      steps.appendChild(li);
    }
    q('status').textContent = '';
    if (dialog.showModal) dialog.showModal(); else dialog.setAttribute('open', '');
  };
}

if (typeof module !== 'undefined' && module.exports) module.exports = { bindHandoff, handoffSteps };
else window.CodiHandoff = { bindHandoff };
