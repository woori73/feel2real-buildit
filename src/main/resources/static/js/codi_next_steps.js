// 입력창 위 「다음 지시 추천」 칩. 누르면 입력창만 채우고 보내지 않는다(보내기는 원장이 누른다).
(function (root) {
  'use strict';
  // 서버가 최종 답에서 지우는 추천 줄. 스트리밍 미리보기에서도 보이지 않게 같은 모양을 지운다.
  const BLOCK = /\[\[\s*다음\s*[:：][^\]\n]*\]\]/g;
  const PARTIAL = /\[\[[^\]\n]*\]?$/;
  const DEFAULTS = Object.freeze({
    academy: Object.freeze(['오늘 수업 정리해 줘', '이번 주 할 일 알려 줘', '학부모 안내문 써 줘']),
    personal: Object.freeze(['오늘 할 일 정리해 줘', '영어 이메일 다듬어 줘'])
  });
  const MAX = 3;

  function visibleText(text) {
    if (typeof text !== 'string') return '';
    return text.replace(BLOCK, '').replace(PARTIAL, '').replace(/[ \t]+$/gm, '').trimEnd();
  }

  // 결석·미납으로 시작하는 말과 가린 이름(○)은 칩으로 만들지 않는다. 없으면 기본 목록.
  function pick(list, fallback) {
    const clean = (Array.isArray(list) ? list : [])
      .filter(item => typeof item === 'string')
      .map(item => item.trim().replace(/\s+/g, ' '))
      .filter(item => item && item.length <= 40 && !/^(결석|미납)/.test(item) && !/[○●•*]/.test(item));
    const unique = [...new Set(clean)];
    return (unique.length ? unique : Array.from(fallback || [])).slice(0, MAX);
  }

  // 입력창만 채운다(보내지 않음). 먼저 알리기 카드의 「코디에게 맡기기」도 같은 함수를 쓴다.
  function fill(input, text) {
    if (!input || input.readOnly) return false;
    input.value = text;
    input.dispatchEvent(new Event('input', { bubbles: true }));
    input.focus();
    return true;
  }

  function render(box, items, input) {
    if (!box) return;
    box.replaceChildren();
    for (const item of items || []) {
      const chip = box.ownerDocument.createElement('button');
      chip.type = 'button';
      chip.className = 'codi-next-chip';
      chip.textContent = item;
      chip.addEventListener('click', () => fill(input, item));
      box.append(chip);
    }
    box.hidden = !box.childElementCount;
  }

  const api = { visibleText, pick, render, fill, DEFAULTS, MAX };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (root) root.codiNextSteps = api;
})(typeof window !== 'undefined' ? window : null);
