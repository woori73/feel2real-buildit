// 「코디 도우미 설치하고 연결」의 순서 규칙(화면 없이 시험). 코디 앱이 휴대폰 상태(CodiHelper.status)를 보고 다음 한 단계만 고른다.
// 사람이 누르는 것: 「이 출처 허용」(처음 한 번), 시스템 「설치」, 도우미의 「연결」, 접근성 켜기·「허용」. 나머지는 코디가 연다.
(function () {
  'use strict';

  /**
   * @param info CodiHelper.status() 결과 {forkInstalled, canInstall, installAllowed, canConnect, accessibilityOn,
   *             builtin: 코디 손, linked: 코디 손이 주소·열쇠를 쥐고 있음(코디 손일 때만)}
   * @param ctx {online: 서버가 본 휴대폰 접속, paired: 이번에 도우미와 연결함, hasToken: 열쇠 있음, mayIssue: 사람이 눌러 시작함,
   *             askedAccess: 접근성 화면을 이미 한 번 열었음, issued: 서버에 이미 열쇠가 있음(도우미가 쥐고 있을 수 있음),
   *             graceOver: 도우미가 스스로 다시 붙기를 RECONNECT_GRACE_MS 동안 기다렸는데도 오지 않음}
   * @returns 'done'|'install'|'allowSource'|'connect'|'issue'|'reconnecting'|'accessibility'|'restricted'|'waitOnline'|'manual'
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
      // 이미 열쇠가 있으면 도우미가 그 열쇠로 스스로 다시 붙는 중일 수 있다(배포·다른 앱에 간 동안 끊김). 새 열쇠는 도우미 열쇠를
      // 무효로 만들어 연결을 아예 끊으므로, 도우미가 한 바퀴(최대 30초) 다시 붙어 볼 시간을 먼저 준다.
      // 단, 코디 손이 연결 정보를 쥐고 있지 않으면(옛 코디 도우미 앱이 받은 열쇠·앱을 지웠다 다시 설치) 다시 붙을 손이 없다: 기다리지 않는다.
      const nobodyHoldsKey = info.builtin && info.linked === false;
      if (c.issued && !c.graceOver && !nobodyHoldsKey) return 'reconnecting';
      return c.mayIssue ? 'issue' : 'manual';
    }
    if (!info.accessibilityOn) {
      // 새 코디 앱은 「제한된 설정」 잠금을 직접 알려 준다(restricted). 잠겼으면 스위치를 찾기 전에 잠금부터 푼다.
      if (info.restricted === true) return 'restricted';
      if (info.restricted === false) return 'accessibility';
      return c.askedAccess ? 'restricted' : 'accessibility';
    }
    return 'waitOnline';
  }

  /** 단계마다 화면에 보이는 한 줄. */
  const SAY = {
    install: '코디 도우미를 받는 중이에요. 설치 창이 뜨면 「설치」를 눌러 주세요.',
    allowSource: '「이 출처 허용」을 켜고 뒤로 돌아오세요. 처음 한 번만 하면 돼요.',
    connect: '「코디와 연결할까요?」가 뜨면 「연결」을 눌러 주세요.',
    issue: '연결 열쇠를 새로 받는 중이에요.',
    reconnecting: '코디 도우미가 다시 연결하는 중이에요. 잠시만 기다려 주세요.',
    accessibility: '접근성 화면에서 「설치된 앱」 → 「코디 도우미」 → 켜기 → 「허용」을 누른 뒤 돌아오세요.',
    restricted: '「코디 도우미」가 회색으로 막혀 켜지지 않았다면 아래 「앱 정보 열기」 → 오른쪽 위 ⋮ → 「제한된 설정 허용」을 누른 뒤 다시 켜 주세요.',
    waitOnline: '연결을 확인하는 중이에요.',
    done: '연결됐어요.',
    manual: '아래 순서대로 해 주세요.',
  };

  /** 코디 손(코디 앱 안 화면 조작)일 때 달라지는 줄: 따로 설치할 앱이 없고, 접근성에서 「코디 손」을 켠다. */
  const SAY_BUILTIN = {
    connect: '연결하는 중이에요.',
    reconnecting: '코디가 다시 연결하는 중이에요. 잠시만 기다려 주세요.',
    accessibility: '이제 접근성에서 「코디 손」을 눌러 맨 위 스위치만 켜면 돼요(「코디 도우미」가 아니고, 아래 「바로가기」 스위치도 아니에요). 제가 그 화면을 열고, 어디를 누를지 화면 아래에 계속 알려 드려요. 켜면 코디로 저절로 돌아와요.',
    restricted: '안드로이드가 링크로 받은 앱의 화면 조작 스위치를 잠가 두었어요(「제한된 설정」). 고장이 아니에요. ' +
      '아래 「잠금 풀러 가기」를 누르면 제가 그 화면을 열고, 누를 곳(오른쪽 위 ⋮ → 「제한된 설정 허용」 → 지문)을 화면 아래에 계속 알려 드려요. ' +
      '풀리면 「코디 손」 켜는 화면까지 제가 이어서 열어요.',
  };

  /** 길잡이 단추 글(코디가 화면을 열고 누를 곳을 띄운다). */
  const GUIDE_BUTTON = { restricted: '잠금 풀러 가기', accessibility: '「코디 손」 켜는 화면 열기' };

  /** 단계 한 줄(코디 손이면 그 문구). */
  function say(step, builtin) {
    return (builtin && SAY_BUILTIN[step]) || SAY[step] || '';
  }

  /** 도우미의 다시 붙기 간격은 최대 30초(±20%)다. 그보다 조금 더 기다려도 오지 않을 때만 새 열쇠로 다시 잇는다. */
  const RECONNECT_GRACE_MS = 40000;

  /** 연결 뒤 이어서 할 일을 들고 대화로 돌아갈 주소(없으면 null). from=chat 은 대화의 카드에서 왔다는 뜻. */
  function returnUrl(resume, fromChat) {
    if (resume) return '/codi?phoneReady=1';
    return fromChat ? '/codi' : null;
  }

  /** 자동 연결이 안 될 때 기본 안내(도우미가 이유를 주지 않았을 때). */
  const COPY_FALLBACK = '자동 연결이 안 돼 아래 주소와 열쇠를 복사해 코디 도우미에 넣어 주세요.';
  const HANDED_OFF = '연결했어요. 잠시 뒤 「연결됨」이 떠요.';
  /** 넘겼는데도 접속이 없을 때(도우미 설정에 원본 주소가 그대로 보이는 경우). */
  const NOT_ARRIVED = '도우미 연결 칸에 다른 주소(wss://api.mobilerun…)가 보이면 아래 주소와 열쇠를 복사해 넣어 주세요.';

  /**
   * 「코디 도우미와 연결」 한 번에 할 일. 열쇠가 없으면 거절하지 않고 새 열쇠를 받은 뒤 바로 넘긴다.
   * @returns ['issue','connect'] 또는 ['connect']
   */
  function connectSteps(hasToken) {
    return hasToken ? ['connect'] : ['issue', 'connect'];
  }

  /**
   * 코디 앱의 연결 결과(CodiHelper.connect) → 화면에 보일 것. 넘기지 못하면 이유와 함께 주소·열쇠 복사 줄을 앱 안에서도 보인다.
   * @param result {connected, reason} 또는 null, @param error 거절 오류(있으면)
   */
  function handoffOutcome(result, error) {
    if (!error && result && result.connected) return { connected: true, showCopy: false, message: HANDED_OFF };
    const reason = (result && result.reason) || (error && error.message) || '';
    return { connected: false, showCopy: true, message: reason || COPY_FALLBACK };
  }

  /** 복사 줄을 숨겨도 되는가: 코디 앱이 자동으로 넘길 수 있고, 열쇠가 있고, 아직 넘기기가 실패하지 않았을 때만. */
  function copyHidden(canConnect, hasToken, handoffFailed) {
    return !!canConnect && !!hasToken && !handoffFailed;
  }

  /**
   * 「내 폰 연결」 연결됨 아래 한 줄: 연결(🟢)과 따로 화면 조작 권한(접근성) 상태를 늘 보인다(서버가 도우미에 방금 물은 값).
   * @param accessibility 'on'|'off'|'not_running'|'unknown'
   */
  function onlineNote(accessibility) {
    if (accessibility === 'off' || accessibility === 'not_running') return '연결은 돼 있지만 아래 권한을 켜야 휴대폰 일을 할 수 있어요.';
    if (accessibility === 'on') return '화면 조작 권한도 켜져 있어요. 코디에게 말하면 내 휴대폰에서 바로 해요.';
    return '화면 조작 권한은 아직 확인하지 못했어요(도우미 응답 없음). 코디에게 시키면 그때 다시 확인해요.';
  }

  const api = { nextStep, SAY, SAY_BUILTIN, GUIDE_BUTTON, say, returnUrl, connectSteps, handoffOutcome, copyHidden, onlineNote, COPY_FALLBACK, HANDED_OFF,
    NOT_ARRIVED, RECONNECT_GRACE_MS };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (typeof window !== 'undefined') window.CodiPhoneSetup = api;
})();
