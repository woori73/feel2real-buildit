// 「코디 도우미 설치하고 연결」의 순서 규칙(화면 없이 시험). 코디 앱이 휴대폰 상태(CodiHelper.status)를 보고 다음 한 단계만 고른다.
// 사람이 누르는 것: 「이 출처 허용」(처음 한 번), 시스템 「설치」, 도우미의 「연결」, 접근성 켜기·「허용」. 나머지는 코디가 연다.
(function () {
  'use strict';

  /**
   * @param info CodiHelper.status() 결과 {forkInstalled, canInstall, installAllowed, canConnect, accessibilityOn}
   * @param ctx {online: 서버가 본 휴대폰 접속, paired: 이번에 도우미와 연결함, hasToken: 열쇠 있음, mayIssue: 사람이 눌러 시작함,
   *             askedAccess: 접근성 화면을 이미 한 번 열었음}
   * @returns 'done'|'install'|'allowSource'|'connect'|'issue'|'accessibility'|'restricted'|'waitOnline'|'manual'
   */
  function nextStep(info, ctx) {
    const c = ctx || {};
    if (!info) return 'manual';
    if (c.online && info.accessibilityOn) return 'done';
    if (!info.forkInstalled) {
      if (!info.canInstall) return 'manual';
      return info.installAllowed ? 'install' : 'allowSource';
    }
    if (!c.online && !c.paired) {
      if (!info.canConnect) return 'manual';
      if (c.hasToken) return 'connect';
      return c.mayIssue ? 'issue' : 'manual';
    }
    if (!info.accessibilityOn) return c.askedAccess ? 'restricted' : 'accessibility';
    return 'waitOnline';
  }

  /** 단계마다 화면에 보이는 한 줄. */
  const SAY = {
    install: '코디 도우미를 받는 중이에요. 설치 창이 뜨면 「설치」를 눌러 주세요.',
    allowSource: '「이 출처 허용」을 켜고 뒤로 돌아오세요. 처음 한 번만 하면 돼요.',
    connect: '「코디와 연결할까요?」가 뜨면 「연결」을 눌러 주세요.',
    issue: '연결 열쇠를 새로 받는 중이에요.',
    accessibility: '접근성 화면에서 「설치된 앱」 → 「코디 도우미」 → 켜기 → 「허용」을 누른 뒤 돌아오세요.',
    restricted: '「코디 도우미」가 회색으로 막혀 켜지지 않았다면 아래 「앱 정보 열기」 → 오른쪽 위 ⋮ → 「제한된 설정 허용」을 누른 뒤 다시 켜 주세요.',
    waitOnline: '연결을 확인하는 중이에요.',
    done: '연결됐어요.',
    manual: '아래 순서대로 해 주세요.',
  };

  /** 연결 뒤 이어서 할 일을 들고 대화로 돌아갈 주소(없으면 null). from=chat 은 대화의 카드에서 왔다는 뜻. */
  function returnUrl(resume, fromChat) {
    if (resume) return '/codi?phoneReady=1';
    return fromChat ? '/codi' : null;
  }

  const api = { nextStep, SAY, returnUrl };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (typeof window !== 'undefined') window.CodiPhoneSetup = api;
})();
