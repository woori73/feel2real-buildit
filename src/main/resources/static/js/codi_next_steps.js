// 입력창 위 「다음 지시 추천」 칩. 누르면 입력창만 채우고 보내지 않는다(보내기는 원장이 누른다).
(function (root) {
  'use strict';
  // 서버가 최종 답에서 지우는 추천 줄. 스트리밍 미리보기에서도 보이지 않게 같은 모양을 지운다.
  // 화면 줄([[화면: room]], CodiScreens)도 같은 방법으로 지운다(「열기」 카드로만 보인다).
  const BLOCK = /\[\[\s*(?:다음|화면)\s*[:：][^\]\n]*\]\]/g;
  const PARTIAL = /\[\[[^\]\n]*\]?$/;
  const DEFAULTS = Object.freeze({
    academy: Object.freeze(['오늘 수업 정리해 줘', '이번 주 할 일 알려 줘', '학부모 안내문 써 줘']),
    personal: Object.freeze(['오늘 할 일 정리해 줘', '영어 이메일 다듬어 줘']),
    member: Object.freeze(['재산은 어디까지 공제되나요?', '추심 전화가 오면 어떻게 하나요?'])
  });
  const MAX = 3;
  // 첫 화면 추천 가운데 누르면 바로 화면을 여는 것(입력창을 채우지 않음). 학원 업무 공간에서만 넣는다.
  const STARTERS = Object.freeze({ '회의 녹음해서 정리': 'meeting' });
  const MEETING_STARTER = '회의 녹음해서 정리';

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

  // 빈 대화의 첫 화면 추천(최대 3개). 학원이면 「회의 녹음해서 정리」를 마지막에 꼭 넣어 회의 기록을 찾지 않아도 보이게 한다.
  // 채무조정 회원 대화에는 채무조정 질문만 보인다.
  function starters(list, personal, member) {
    if (member) return Array.from(DEFAULTS.member);
    const base = pick(list, DEFAULTS[personal ? 'personal' : 'academy']);
    if (personal) return base;
    return [...base.filter(item => item !== MEETING_STARTER).slice(0, MAX - 1), MEETING_STARTER];
  }

  // 입력창만 채운다(보내지 않음). 먼저 알리기 카드의 「코디에게 맡기기」는 채운 뒤 바로 보낸다.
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
      const screen = STARTERS[item];
      chip.addEventListener('click', () => {
        if (!(screen && root?.codiScreens?.openScreen(screen))) fill(input, item);
      });
      box.append(chip);
    }
    box.hidden = !box.childElementCount;
  }

  const api = { visibleText, pick, starters, render, fill, DEFAULTS, STARTERS, MAX };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (root) root.codiNextSteps = api;
})(typeof window !== 'undefined' ? window : null);
