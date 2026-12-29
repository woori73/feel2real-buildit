/* 「처음부터 수학」 시작 확인: 스스로 표시한 번호를 내가 볼 회로 알려 준다. */
(function (root) {
  const READY = 10; // 지금 볼 수 있는 마지막 회

  /** marks: {번호: 'ok' | 'again'} → {text, lessons} */
  function startResult(marks) {
    const again = Object.keys(marks).filter(n => marks[n] === 'again').map(Number).sort((a, b) => a - b);
    const lessons = again.filter(n => n <= READY);
    const later = again.filter(n => n > READY);
    if (lessons.length) return { text: '먼저 볼 회', lessons };
    if (later.length) return { text: later.join(', ') + '회는 2단계에서 배웁니다. 2단계는 만드는 중입니다.', lessons };
    const done = Object.keys(marks).filter(n => n <= READY).length;
    return { text: done === READY ? '1단계는 이미 됩니다. 11~20번도 풀어 보세요.' : done + '문항을 확인했습니다. 나머지도 풀어 보세요.', lessons };
  }

  function init(doc) {
    const box = doc.getElementById('result');
    if (!box) return;
    const marks = {};
    doc.querySelectorAll('.mk').forEach(m => { m.hidden = false; });
    doc.addEventListener('click', e => {
      const button = e.target.closest('[data-mark]');
      if (!button) return;
      marks[button.closest('[data-no]').dataset.no] = button.dataset.mark;
      button.parentElement.querySelectorAll('button').forEach(b => b.setAttribute('aria-pressed', String(b === button)));
      const result = startResult(marks);
      box.hidden = false;
      box.querySelector('p').textContent = result.text;
      box.querySelector('span').replaceChildren(...result.lessons.map(n => {
        const link = doc.createElement('a');
        link.href = doc.querySelector('#l' + n + ' .go a').getAttribute('href');
        link.textContent = n + '회';
        return link;
      }));
    });
  }

  if (typeof module !== 'undefined') module.exports = { startResult, init };
  else init(root.document);
})(this);
