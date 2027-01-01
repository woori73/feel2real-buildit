/* F2R 학원 전용 코디(학생용, 2026-12-26 파일럿). 질문을 몰라도 버튼·사진으로 바로 쓰이게. */
(function () {
  const API = '/api/naesintest/app/codi';
  const MAX_TURNS = 6;
  // $$…$$ · \[…\] · \(…\) · $…$(안쪽 끝이 빈칸이 아니고 뒤에 숫자가 오지 않을 때만 — 「$5와 $10」 같은 돈은 수식으로 보지 않는다).
  const MATH = /\$\$([\s\S]+?)\$\$|\\\[([\s\S]+?)\\\]|\\\(([\s\S]+?)\\\)|\$(?!\s)([^$\n]+?)(?<!\s)\$(?!\d)/g;
  const TEX_SYMBOLS = { times: '×', div: '÷', cdot: '·', pm: '±', mp: '∓', le: '≤', leq: '≤', ge: '≥', geq: '≥', ne: '≠', neq: '≠',
    approx: '≈', pi: 'π', theta: 'θ', alpha: 'α', beta: 'β', gamma: 'γ', infty: '∞', therefore: '∴', because: '∵', angle: '∠',
    triangle: '△', circ: '°', degree: '°', to: '→', rightarrow: '→', Rightarrow: '⇒', sum: 'Σ', int: '∫', lim: 'lim', log: 'log',
    sin: 'sin', cos: 'cos', tan: 'tan', ldots: '…', cdots: '⋯', text: '', mathrm: '', operatorname: '' };

  const SC = {
    /** 원장이 이 학생에게 켠 기능인지(목록에 없거나 정보가 없으면 켜짐). */
    featureOn(home, key) { return !(home && home.features && home.features[key] === false); },
    /** 화면 이름(모르면 홈). 아래 탭은 홈·더보기뿐이고 나머지는 더보기나 코디 권유로 연다. */
    TABS: ['home', 'study', 'admissions', 'academy', 'letters', 'daylog', 'records', 'chief', 'more', 'order', 'mirror', 'diagnosis', 'sheets'],
    gradeName(grade) { const g = Number(grade); return g >= 7 && g <= 12 ? (g < 10 ? '중' + (g - 6) : '고' + (g - 9)) : ''; },
    tabName(name) { return SC.TABS.includes(name) ? name : 'home'; },

    /**
     * 지금 할 것(원장 지시 2026-12-24 「기능은 숨겨 놓고 필요할 때만」). 앞의 하나만 보이고 나머지는 「다음」으로 넘긴다.
     * s: {letter, classDay, checkIn, checkOut, logged, homework, exam, card, asked, order}. order는 회원 학생에게 새로 온 예상문제, member는 학원에 다니지 않는 회원 학생. classDay는 모르면 null, asked는 학생이 출결 칸을 직접 연 것.
     */
    nowQueue(s) {
      const arrive = !s.member && !s.checkIn && !s.checkOut; // 회원 학생은 등원·하원이 없다
      return [
        ['order', s.order],
        ['letter', s.letter],
        ['attendance', (arrive && s.classDay === true) || (s.asked && !s.checkOut)],
        ['daylog', s.checkOut && !s.logged],
        ['exam', s.exam && s.exam.urgent], // 풀던 시험과 마감이 가까운 시험은 숙제보다 먼저
        ['homework', s.homework],
        ['exam', s.exam && !s.exam.urgent],
        ['attendance', s.checkIn && !s.checkOut && !s.asked],
        ['attendance', arrive && s.classDay == null && !s.asked],
        ['practice', s.practice],
        ['mirror', s.mirror],
        ['card', s.card]
      ].filter(x => x[1]).map(x => x[0]);
    },

    /** 「이다음」 줄에 보일 이름. */
    nowTitle(kind, s) {
      return { order: '예상문제 받기', letter: '선생님 글', attendance: s.checkIn ? '하원 표시' : '등원 표시', daylog: '오늘 공부 정리',
        homework: SC.clip((s.homework || {}).text, 30) + ' 숙제', exam: SC.clip((s.exam || {}).title, 30), practice: SC.clip((s.practice || {}).title, 30) + ' 연습',
        mirror: '내 거울', card: (s.card || {}).title || '오늘 할 공부' }[kind];
    },
    clip(text, max) { const t = String(text || '').trim().replace(/\s+/g, ' '); return t.length <= max ? t : t.slice(0, max - 1) + '…'; },

    /** 마감까지: 오늘 18:00까지 · 내일까지 · 12월 31일까지. now는 'YYYY-MM-DD'. */
    dueText(closesAt, day) {
      const m = /^(\d{4}-(\d{2})-(\d{2}))T(\d{2}:\d{2})/.exec(closesAt || '');
      if (!m) return '';
      const left = SC.daysBetween(day, m[1]);
      return left === 0 ? '오늘 ' + m[4] + '까지' : left === 1 ? '내일까지' : Number(m[2]) + '월 ' + Number(m[3]) + '일까지';
    },
    daysBetween(from, to) { return Math.round((Date.parse(to) - Date.parse(from)) / 864e5); },

    /** 숙제를 낸 날: 한 주 안이면 요일, 지났으면 날짜. */
    homeworkWhen(date, day) {
      const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(date || '');
      if (!m) return '';
      const ago = SC.daysBetween(date, day);
      return (ago >= 0 && ago < 7 ? '일월화수목금토'[new Date(date + 'T00:00:00Z').getUTCDay()] + '요일' : Number(m[2]) + '월 ' + Number(m[3]) + '일') + ' 수업 숙제';
    },

    /** 보낸 연습 문제에서 지금 풀 단원 하나: 하던 것, 다시 볼 날이 된 것, 아직 안 연 것 차례. */
    nowPractice(contents) {
      const all = ((contents && contents.units) || []).flatMap(u => (u.topics || []).map(t => Object.assign({ unit: u.unit }, t)));
      return all.find(t => t.state === 'ING') || all.find(t => t.due > 0) || all.find(t => t.state === 'NEW') || null;
    },

    /** 선생님께 남길 막힌 문제 한 줄: 숙제 이름과 코디 풀이의 첫 줄(마크다운 부호는 뺀다). */
    stuckText(homework, answer) {
      const line = String(answer || '').split('\n').map(s => s.replace(/[*#>`$|]|^\s*[-•]\s+/g, '').trim()).find(s => s.length > 3) || '사진으로 물어본 문제';
      return (homework ? SC.clip(homework, 60) + ' · ' : '') + SC.clip(line, 120);
    },

    /** 아직 「확인」하지 않은 선생님의 마지막 글. 내가 답한 뒤면 없다. 코디가 쓴 글(codi)은 선생님 글로 치지 않는다. */
    newLetter(list, seenId) {
      const last = (list || []).filter(m => !m.codi).pop();
      return last && !last.mine && last.id > (Number(seenId) || 0) ? last : null;
    },

    /** 홈 대화창에 섞어 보일 글: 오늘 주고받은 것만, 위 카드에 떠 있는 새 글은 빼고. */
    chatLetters(list, day, newId) {
      return (list || []).filter(m => String(m.at || '').slice(0, 10) === day && m.id !== newId);
    },

    /** 홈에서 권할 카드 하나: 두 주 안의 시험, 아니면 약점. 숙제는 따로 보이고, 근거가 없으면 권하지 않는다. */
    nowCard(cards, daysLeft, hidden) {
      const ok = (cards || []).filter(c => !(hidden || []).includes(c.kind));
      return (daysLeft != null && daysLeft <= 14 && ok.find(c => c.kind === 'EXAM')) || ok.find(c => c.kind === 'WEAKNESS') || null;
    },

    /**
     * 선생님이 배정했고 아직 안 낸 시험 하나: 풀던 것, 마감이 가까운 것, 마감이 없는 것 차례.
     * urgent = 풀던 것이거나 사흘 안에 마감이라 숙제보다 먼저 보일 것. day는 'YYYY-MM-DD'.
     */
    nowExam(me, day) {
      const rank = e => (e.inProgressAttemptId ? '0' : '1') + (e.closesAt || (e.assignmentId ? '8' : '9'));
      const e = ((me && me.exams) || []).filter(x => x.inProgressAttemptId || (x.available && !x.attempts))
        .sort((a, b) => (rank(a) < rank(b) ? -1 : rank(a) > rank(b) ? 1 : 0))[0];
      if (!e) return null;
      const row = SC.examRows({ exams: [e] })[0], going = !!e.inProgressAttemptId, done = Math.min(e.answered || 0, e.questionCount);
      if (going && e.nextNo && SC.naesinScreen(e.kind)) {
        row.action.label = e.nextNo + '번부터 이어서 풀기';
        row.action.url += '&at=' + e.nextNo;
      } else if (!going) row.action.label = '시작하기';
      return Object.assign(row, { going, percent: going && e.questionCount ? Math.round(done / e.questionCount * 100) : 0,
        due: day ? SC.dueText(e.closesAt, day) : '', urgent: going || (!!day && !!e.closesAt && SC.daysBetween(day, e.closesAt.slice(0, 10)) <= 3),
        meta: going && e.answered != null ? done + '문항 풀었어 · ' + (e.questionCount - done) + '문항 남음' : e.questionCount + '문항 · 선생님이 내준 시험' });
    },

    /** 선생님께 하는 말인가. 맞으면 보낼지 먼저 고르게 한다. */
    forTeacher(text) {
      return /선생님|쌤|샘께|샘한테|원장님|학원에 (전해|말해|알려)|가고 있|가는 중|곧 도착|도착해요|늦을/.test(String(text || ''));
    },

    /** 학생이 한 말에 맞는 숨은 기능 하나. go는 화면, feature는 바로 하는 일. 없으면 null. on(기능) → 켜져 있는가. */
    suggestFor(text, on) {
      const t = String(text || '');
      return SC.SUGGESTIONS.find(s => s.when.test(t) && (!s.key || !on || on(s.key))) || null;
    },
    SUGGESTIONS: [
      { when: /숙제.*(다 ?했|끝냈|끝났)/, label: '숙제 다 했다고 알리기', feature: 'HOMEWORK_DONE', key: 'HOMEWORK' },
      { when: /등원|하원|학원 ?(에 )?(왔|도착)/, label: '등원·하원 표시하기', feature: 'ATTENDANCE' },
      { when: /오답/, label: '오답노트 열기', feature: 'WRONG_NOTE_OPEN', key: 'STUDY' },
      { when: /약점|부족한/, label: '약점 3문제 풀기', feature: 'CHIP_WEAK' },
      { when: /시험.*(며칠|언제|날짜)|디데이/, label: '시험까지 며칠?', feature: 'CHIP_EXAM_DAYS' },
      { when: /수행평가/, label: '수행평가 도움 받기', go: 'academy', key: 'COACH' },
      { when: /프린트|시험 ?범위|학교 자료/, label: '학교 자료 올리기', go: 'academy', key: 'MATERIALS' },
      { when: /모의고사|내 시험/, label: '내 시험 보기', go: 'study' },
      { when: /배웠|공부 정리|공부한 거/, label: '오늘 공부 정리하기', go: 'daylog' },
      { when: /채점|학습 기록|내 기록|출결/, label: '내 학습 기록 보기', go: 'records' },
      { when: /입시|수시|정시|학생부/, label: '입시 보기', go: 'admissions', key: 'ADMISSIONS' },
      { when: /챗GPT|챗지피티|제미나이|비서 앱/i, label: '비서 앱 보기', go: 'chief' }
    ],

    /** 사진 미리보기 이름: 한 장이면 「사진」, 여러 장이면 「사진 2/3」. */
    attachLabel(n, total) { return total > 1 ? '사진 ' + n + '/' + total : '사진'; },
    /** 내가 보낸 자료 한 줄: 제목과 상태. */
    materialLine(item) {
      const state = { PENDING: '학원 확인 전', USED: '수업 자료로 씀', DISCARDED: '정리됨' }[item.state] || item.state;
      return String(item.title || '').replace(/^\[[^\]]+\]\s*/, '') + ' · ' + state;
    },
    /** 휴대폰 사용 도와주기 단계(공식 설정 화면·링크로만 연결). */
    PHONE_STEPS: [
      { id: 'PHONE_HOME', title: '코디를 홈 화면에 추가', text: '안드로이드 크롬: ⋮ → 홈 화면에 추가. 아이폰 사파리: 공유(□↑) → 홈 화면에 추가.' },
      { id: 'PHONE_NOTIFY', title: '알림 켜기', text: '코디가 시험·숙제를 먼저 알려 줄 수 있게 알림을 허용해 줘.' },
      { id: 'PHONE_ASSISTANT', title: '비서 앱 설치·연결', text: '휴대폰 비서 앱과 함께 쓰면 일정·알람도 맡길 수 있어. 설치는 직접 눌러서 해.' },
      { id: 'PHONE_FOCUS', title: '공부할 때 방해 알림 줄이기', text: '안드로이드: 설정 → 알림 → 방해 금지. 아이폰: 설정 → 집중 모드 → 학습.' },
      { id: 'PHONE_CALENDAR', title: '캘린더에 시험 일정 넣기', text: '시험 날짜를 저장하면 캘린더 파일로 바로 넣을 수 있어.' }
    ],

    /**
     * 비서 앱 8개(원장 지시 2026-12-22). android·ios는 2026-12-22 두 스토어에서 확인한 공식 앱. note는 공식 약관·앱 설명에 적힌 나이 조건
     * (확인하지 못한 앱은 비워 두고 목록 위 안내로 대신한다). 조건이 있는 앱은 뒤에 둔다.
     */
    ASSISTANTS: [
      { id: 'gemini', name: '제미나이', good: '구글 일정·메일과 이어지는 일', note: '만 14세부터', android: 'com.google.android.apps.bard', ios: '6477489729' },
      { id: 'chatgpt', name: '챗GPT', good: '폭넓은 질문·그림 만들기', note: '만 18세 미만은 보호자 허락', android: 'com.openai.chatgpt', ios: '6448311069' },
      { id: 'modu', name: '모두의 AI', good: '이음큐브 · 단계별 문제 풀이', note: '', android: 'net.daum.moai', ios: '6824723650' },
      { id: 'pickle', name: '피클', good: '전화·예약 같은 생활 일', note: '', android: 'com.pickle.client', ios: '6795790129' },
      { id: 'muse', name: '뮤즈', good: '웹에서 찾기·정리', note: '', android: 'com.facebook.aura', ios: '6760173601' },
      { id: 'grok', name: '그록', good: '질문·조사', note: '', android: 'ai.x.grok', ios: '6670324846' },
      { id: 'claude', name: '클로드', good: '긴 글 읽기·깊이 생각하기', note: '만 18세부터', android: 'com.anthropic.claude', ios: '6473753684' },
      { id: 'bud', name: '네이버 버드', good: '네이버 검색·지도·예약', note: '만 19세부터 · 초대받은 사람 먼저', android: 'com.naver.nep', ios: '6838129845' }
    ],
    /** 설치 화면 주소: 아이폰·아이패드는 앱스토어, 나머지는 구글 플레이. */
    installUrl(app, apple) {
      return apple ? 'https://apps.apple.com/kr/app/id' + app.ios : 'https://play.google.com/store/apps/details?id=' + app.android;
    },
    /** 아이패드 사파리는 자신을 맥이라고 알리므로 손가락 터치로 가린다. */
    isApple(ua, touchPoints) { return /iPhone|iPad|iPod/.test(ua || '') || (/Macintosh/.test(ua || '') && touchPoints > 1); },

    /** 연습 문제 답 맞히기: 객관식은 번호(③·3번·(3) 같게), 주관식은 빈칸·$·끝 마침표를 빼고 비교. */
    choiceIndex(s) {
      let t = SC.plainAnswer(s);
      if (t.length === 1 && t >= '①' && t <= '⑤') return t.charCodeAt(0) - '①'.charCodeAt(0) + 1;
      t = t.replace(/[()번]/g, '');
      return /^[1-5]$/.test(t) ? Number(t) : null;
    },

    plainAnswer(s) {
      return String(s == null ? '' : s).replace(/\$/g, '').replace(/\s+/g, '').replace(/[.。]$/, '').toLowerCase();
    },

    practiceCorrect(problem, mine) {
      if (!problem || mine == null || String(mine).trim() === '') return false;
      if (problem.choices && problem.choices.length) {
        const a = SC.choiceIndex(problem.answer);
        return a != null && a === SC.choiceIndex(mine);
      }
      const a = SC.plainAnswer(problem.answer);
      return a !== '' && a === SC.plainAnswer(mine);
    },

    /** 오답노트(학생 휴대폰에만): 새 오답을 맨 앞에, 같은 문제는 하나만, 최대 max개. */
    addWrongNote(list, item, max) {
      const rest = (list || []).filter(w => w && w.question !== item.question);
      return [item].concat(rest).slice(0, max || 200);
    },

    /** 입시 뉴스 한 줄: 「바뀌는 입시 14-②」 제목 (12월 20일). */
    newsLine(item) {
      if (!item) return '';
      const d = /^(\d{4})-(\d{2})-(\d{2})$/.exec(item.publishedOn || '');
      const when = d ? ' (' + Number(d[2]) + '월 ' + Number(d[3]) + '일)' : '';
      return (item.label ? '[' + item.label + '] ' : '') + (item.title || '') + when;
    },

    /** 학년 3이면 올해 입시(2027), 아니면 2028을 먼저 고른다. */
    admissionsYear(grade) {
      return grade === 3 ? '2027' : '2028';
    },

    esc(s) {
      return String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    },

    /** 시험까지 며칠? — AI 없이 바로 답한다. */
    examDaysText(callName, daysLeft, examTitle) {
      if (daysLeft == null) return null;
      const exam = examTitle || '시험';
      if (daysLeft === 0) return callName + ', 오늘이 ' + exam + '이야. 마지막으로 헷갈리는 것만 보자!';
      return callName + ', ' + exam + '까지 ' + daysLeft + '일 남았어(D-' + daysLeft + ').';
    },

    /** 캘린더에 넣을 하루 일정 파일(.ics). */
    ics(examTitle, isoDate, now) {
      if (!/^\d{4}-\d{2}-\d{2}$/.test(isoDate || '')) return null;
      const day = isoDate.replace(/-/g, '');
      const next = new Date(isoDate + 'T00:00:00Z');
      next.setUTCDate(next.getUTCDate() + 1);
      const end = next.toISOString().slice(0, 10).replace(/-/g, '');
      const stamp = (now || new Date()).toISOString().replace(/[-:]/g, '').replace(/\.\d+Z$/, 'Z');
      const title = String(examTitle || '시험').replace(/[\r\n,;\\]/g, ' ');
      return ['BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//F2R//student-codi//KO', 'BEGIN:VEVENT',
        'UID:exam-' + day + '@f2r-student-codi', 'DTSTAMP:' + stamp, 'DTSTART;VALUE=DATE:' + day,
        'DTEND;VALUE=DATE:' + end, 'SUMMARY:' + title, 'BEGIN:VALARM', 'TRIGGER:-P1D', 'ACTION:DISPLAY',
        'DESCRIPTION:' + title + ' 하루 전', 'END:VALARM', 'END:VEVENT', 'END:VCALENDAR'].join('\r\n');
    },

    /** 시각이 있는 일정 파일(.ics, 기기 시간 그대로). when: yyyy-MM-ddTHH:mm, minutes: 길이(분). */
    eventIcs(title, when, minutes, now) {
      const m = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/.exec(when || '');
      if (!m) return null;
      const start = new Date(Date.UTC(+m[1], +m[2] - 1, +m[3], +m[4], +m[5]));
      const end = new Date(start.getTime() + (Number(minutes) > 0 ? Number(minutes) : 60) * 60000);
      const local = d => d.toISOString().slice(0, 16).replace(/[-:]/g, '') + '00';
      const stamp = (now || new Date()).toISOString().replace(/[-:]/g, '').replace(/\.\d+Z$/, 'Z');
      const name = String(title || '일정').replace(/[\r\n,;\\]/g, ' ');
      return ['BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//F2R//student-codi//KO', 'BEGIN:VEVENT',
        'UID:event-' + local(start) + '@f2r-student-codi', 'DTSTAMP:' + stamp, 'DTSTART:' + local(start),
        'DTEND:' + local(end), 'SUMMARY:' + name, 'END:VEVENT', 'END:VCALENDAR'].join('\r\n');
    },

    /** 카드 링크는 같은 사이트 주소(/…) 또는 https만 연다. */
    safeUrl(url) {
      return typeof url === 'string' && (/^\/(?![/\\])/.test(url) || /^https:\/\/[^\s/@]+(\/|$)/.test(url));
    },

    /**
     * 학생 도구 카드(STUDENT_LINKS·PHONE_ACTION) → 버튼. 원장 코디 카드와 같은 규칙: 서버는 실행하지 않고, 학생이 버튼을 눌러야 열리거나 보내진다.
     * kind: link(주소 열기) · intent(코디 앱이 기본 앱을 엶) · ics(일정 파일) · share(공유로 보내기 — 누르는 것이 승인) · none(안내만).
     */
    cardButtons(card, intents) {
      if (!card) return [];
      if (card.type === 'STUDENT_LINKS') {
        return (card.links || []).filter(l => SC.safeUrl(l.url)).map(l => ({ kind: 'link', label: l.label, url: l.url }));
      }
      if (card.type !== 'PHONE_ACTION' || !card.phone || !card.phone.app) return [];
      const p = card.phone;
      if (p.app === 'LINK' || p.app === 'OPEN_APP') {
        return SC.safeUrl(p.url) ? [{ kind: 'link', label: p.app === 'LINK' ? '링크 열기' : '열기', url: p.url }] : [];
      }
      if (p.app === 'MAP') return [{ kind: 'link', label: '지도에서 찾기', url: 'https://map.naver.com/p/search/' + encodeURIComponent(p.target || '') }];
      if (p.app === 'YOUTUBE') return [{ kind: 'link', label: '유튜브에서 찾기', url: 'https://m.youtube.com/results?search_query=' + encodeURIComponent(p.target || '') }];
      if (['ALARM', 'TIMER', 'CALENDAR', 'NAVIGATE', 'PHONE', 'SMS', 'EMAIL'].includes(p.app)) {
        if (intents) return [{ kind: 'intent', label: '휴대폰에서 직접 실행' }];
        if (p.app === 'CALENDAR') return [{ kind: 'ics', label: '캘린더에 넣기' }];
        if (p.app === 'SMS' || p.app === 'EMAIL') return [{ kind: 'share', label: '공유로 보내기', text: p.message || '' }];
        return [{ kind: 'none', label: p.app === 'ALARM' || p.app === 'TIMER' ? '시계 앱에서 직접 맞춰 줘' : '휴대폰에서 직접 열어 줘' }];
      }
      return [{ kind: 'share', label: p.action === 'DELEGATE' ? '비서 앱에 맡기기(공유)' : '공유로 보내기', text: p.message || p.target || '' }];
    },

    /** 재원생 앱과 같은 시험·해설 화면 주소(naesin_app.js NA.runUrl·reviewUrl과 같음). */
    /** 개념 정리 카드의 글(마크다운). [[핵심어]]는 굵게, 표는 표로. */
    topicText(t) {
      const clean = s => String(s == null ? '' : s).replace(/\[\[/g, '**').replace(/\]\]/g, '**');
      const list = rows => (rows || []).map(r => '- ' + clean(r)).join('\n');
      const table = (t.table || []).filter(r => r.length);
      return [clean(t.line), list(t.points),
        table.length ? table.map((r, i) => '| ' + r.map(c => clean(c)).join(' | ') + ' |'
          + (i ? '' : '\n|' + r.map(() => ' --- |').join(''))).join('\n') : '',
        t.example ? '**보기** ' + clean(t.example.q) + '\n' + clean(t.example.step) + '\n답 ' + clean(t.example.answer) : '',
        (t.traps || []).length ? '**자주 틀리는 곳**\n' + list(t.traps) : ''].filter(Boolean).join('\n\n');
    },
    /** 배정받은 자료의 보기 단추. 정답이 든 화면은 서버가 시험을 낸 뒤에만 알려 준다. */
    sheetButtons(s) {
      const url = '/api/naesintest/app/packs/' + encodeURIComponent(s.packId);
      return [s.guide ? { label: s.wide ? '해설서 보기' : '해설·정답 보기', url } : null,
        s.workbook ? { label: '문제지·정답 보기', url: url + '/workbook' } : null].filter(Boolean);
    },
    naesinScreen(kind) { return !kind || kind === 'NAESIN' || kind === 'STUDYPACK'; },
    runUrl(kind, attemptId) {
      const base = SC.naesinScreen(kind) ? '/naesintest/app/run' : (kind === 'SAT' ? '/naesintest/app/sat-run' : '/naesintest/app/tp-run');
      return base + '?attempt=' + encodeURIComponent(attemptId);
    },
    reviewUrl(kind, attemptId) {
      return (SC.naesinScreen(kind) ? '/naesintest/app/review' : '/naesintest/app/tp-review') + '?attempt=' + encodeURIComponent(attemptId);
    },
    KIND_LABELS: { NAESIN: '디지털 모의고사', TOEIC: 'TOEIC', PRACTICE: 'iBT', VOCAB: '어휘', SAT: 'SAT', AP: 'AP', PREHIGH: '예비고1 모의고사', STUDYPACK: '학원 예상문제' },
    /** 시험 종류 이름. 예비고1 모의고사는 코드(PREHIGH-)로도 알아본다. */
    examLabel(e) {
      if (!e) return '시험';
      if (/^PREHIGH-/.test(String(e.examCode || ''))) return SC.KIND_LABELS.PREHIGH;
      return SC.KIND_LABELS[e.kind] || '시험';
    },

    /**
     * 내 시험 목록(/api/naesintest/app/me): 아직 안 낸 배정 시험은 「시험 보기·이어서 풀기」, 제출한 시험은 해설과 「코디에게 묻기」.
     * action.kind: start(배정 응시 시작) · resume(풀던 응시) · none(응시 기간 외).
     */
    examRows(me) {
      const rows = [];
      ((me && me.exams) || []).forEach(e => {
        if (e.attempts && !e.inProgressAttemptId && (e.assignmentId || !e.available)) return; // 제출한 버전 배정은 아래 기록에
        const meta = [SC.examLabel(e), e.questionCount + '문항'];
        let action;
        if (e.inProgressAttemptId) action = { kind: 'resume', label: '이어서 풀기', url: SC.runUrl(e.kind, e.inProgressAttemptId) };
        else if (e.assignmentId && !e.available) action = { kind: 'none', label: '응시 기간 외' };
        else action = { kind: 'start', label: e.attempts ? '다시 풀기' : '시험 보기', examCode: e.examCode,
          assignmentId: e.assignmentId || null, examKind: e.kind };
        rows.push({ examCode: e.examCode, title: e.title, meta: meta.join(' · '), action });
      });
      return rows;
    },
    resultRows(me) {
      return ((me && me.results) || []).slice(0, 5).map(r => ({
        title: r.examTitle,
        meta: (r.score == null ? '' : r.score + (r.maxScore == null ? '' : '/' + r.maxScore) + '점 · ') + r.correctCount + '/' + r.totalCount + ' 정답',
        reviewUrl: SC.reviewUrl(r.kind, r.attemptId),
        ask: r.examTitle + ' 틀린 문제 같이 보자'
      }));
    },

    /** 친구 초대 문구(이름·학교·학원 없음). 링크는 따로 붙는다. */
    INVITE_TEXT: '공부할 때 쓰는 AI 비서 「코디」 같이 써 보자! 모르는 문제 찍으면 풀어 주고, 알람·일정도 맞춰 줘.',

    /** 내 초대 링크: 서버가 준 /i/{10자} 경로만 받는다(다른 모양이면 빈 값). */
    inviteLink(origin, path) {
      return typeof path === 'string' && /^\/i\/[a-z0-9]{10}$/.test(path) ? String(origin || '') + path : '';
    },

    /**
     * 처음 열었을 때 보일 안내 카드(짧은 말 그대로 코디에게 묻거나 화면을 연다). caps: {intents, share}.
     * 알람은 코디 앱(기본 앱을 직접 여는 곳)에서만, 웹에서는 캘린더 일정으로 대신한다. 초대는 공유·복사가 될 때만.
     */
    guideCards(caps) {
      const c = caps || {};
      const list = [
        { id: 'MOCK', label: '내 모의고사 틀린 문제 설명해 줘', kind: 'ask', text: '내 디지털 모의고사에서 틀린 문제를 하나씩 쉽게 설명해 줘.' },
        { id: 'COMPARE', label: '다른 AI랑 답 비교해 줘', kind: 'compare' },
        c.intents
          ? { id: 'ALARM', label: '내일 7시 단어 시험 알람', kind: 'ask', text: '내일 아침 7시에 「단어 시험」 알람 맞춰 줘.' }
          : { id: 'ALARM', label: '내일 7시 단어 시험 일정 넣기', kind: 'ask', text: '내일 아침 7시에 「단어 시험」 일정을 캘린더에 넣어 줘.' }
      ];
      if (c.share) list.push({ id: 'INVITE', label: '친구 초대하기', kind: 'invite' });
      return list;
    },

    /** 휴대폰 번호·메일이 보이는가(AI 앱으로 보내기 전에 막는다). */
    hasContact(text) {
      return /01[016789][-\s.]?\d{3,4}[-\s.]?\d{4}|[\w.+-]+@[\w-]+\.[\w.]+/.test(String(text || ''));
    },

    /** 「답 비교」 요청: 두 답이 모두 있고 4000자 이내일 때만 /compare 본문을 만든다. */
    compareRequest(first, second) {
      const a = String(first || '').trim(), b = String(second || '').trim();
      if (!a || !b) return { error: '두 AI의 답을 모두 넣어 줘.' };
      if (a.length > 4000 || b.length > 4000) return { error: '답은 4000자까지 비교할 수 있어. 중요한 부분만 남겨 줘.' };
      return { body: { answers: [{ source: '비서 A', text: a, ok: true }, { source: '비서 B', text: b, ok: true }] } };
    },

    /** 휴대폰에 등록된 AI 앱 중 앞의 두 곳 → 첫 번째·두 번째 답 칸. */
    assistantChoices(list) {
      return (Array.isArray(list) ? list : []).filter(a => a && a.source).slice(0, 2)
        .map((a, i) => ({ source: a.source, label: a.label || a.source, box: i }));
    },

    /**
     * 공유로 돌아온 답을 넣을 칸(0·1). 방금 물어본 앱(hint)이 정한 칸이 있으면 그 칸, 없으면 빈 칸 중 첫째. 둘 다 차 있으면 null.
     * sentTo: {앱 출처: 칸}, values: [첫 번째 답, 두 번째 답].
     */
    answerSlot(hint, sentTo, values) {
      const v = values || [];
      if (hint && sentTo && sentTo[hint] !== undefined && !String(v[sentTo[hint]] || '').trim()) return sentTo[hint];
      const empty = [0, 1].find(i => !String(v[i] || '').trim());
      return empty === undefined ? null : empty;
    },

    /** 최근 대화만 남긴다(서버는 대화를 저장하지 않음). */
    trimHistory(history) {
      return history.slice(Math.max(0, history.length - MAX_TURNS));
    },

    /** 로그인이 풀렸을 때. 학생은 받은 링크만 다시 누르면 된다. 넣는 칸은 없다(원장 지시 2026-12-24). */
    LOGIN_LOST: '학원에서 받은 링크를 한 번 눌러 줘. 바로 들어와져. 링크가 없으면 학원에 「앱 링크 보내 주세요」라고 말해 줘.',

    /** 아이패드 사파리는 자신을 맥으로 알린다(Mobile 표시도 없음). 손가락으로 만지는 맥은 없으니 그때는 아이패드로 본다. */
    deviceAgent(ua, touchPoints) {
      const u = String(ua || '');
      return /Macintosh/i.test(u) && touchPoints > 1 && !/Mobile\//i.test(u) ? u + ' Mobile/iPad' : u;
    },

    /** 바탕화면 아이콘 안내를 고르는 기기 구분. 이미 아이콘으로 열었으면 'installed'. */
    installKind(ua, standalone) {
      const u = String(ua || '');
      if (standalone) return 'installed';
      if (/KAKAOTALK/i.test(u)) return 'kakao';
      if (/NAVER\(inapp/i.test(u)) return /iPhone|iPad|iPod|Macintosh/i.test(u) ? 'naver-ios' : 'naver-android';
      if (/iPhone|iPad|iPod/i.test(u) || (/Macintosh/i.test(u) && /Mobile\//i.test(u))) return 'ios';
      return /Android/i.test(u) ? 'android' : 'other';
    },

    /** 네이버·카카오톡 앱 안에서는 설치와 구글 로그인이 막힌다. 바깥 브라우저로 여는 주소, 길이 없으면 빈 글. */
    outside(kind, href) {
      if (kind === 'kakao') return 'kakaotalk://web/openExternal?url=' + encodeURIComponent(href);
      return kind === 'naver-android' ? 'intent://' + href.replace(/^https?:\/\//, '') + '#Intent;scheme=https;package=com.android.chrome;end' : '';
    },

    /** 앱 첫 화면의 구글 단추: 앱 안 브라우저면 바깥에서 열고, 열 길이 없으면(아이폰 네이버 앱) 단추를 감춘다. */
    googleOutside(doc, win, kind) {
      const form = doc.querySelector('[data-app-start] form[action="/auth/google/quick"]');
      if (!form || !['kakao', 'naver-android', 'naver-ios'].includes(kind)) return;
      const url = SC.outside(kind, win.location.origin + win.location.pathname);
      if (!url) { form.hidden = true; return; }
      form.addEventListener('submit', ev => { ev.preventDefault(); win.location.href = url; });
    },

    /** 아이콘 만들기 안내 글. ready = 브라우저가 설치 창을 띄울 준비가 됐는지. */
    installText(kind, ready) {
      if (kind === 'ios') return '사파리의 공유 버튼(□↑, 아이폰은 아래쪽·아이패드는 오른쪽 위) → 「홈 화면에 추가」 → 「추가」를 눌러 줘. 직접 눌러야 아이콘이 생겨.';
      if (kind === 'kakao') return '카카오톡 안에서는 아이콘을 만들 수 없어. 아래 버튼으로 크롬·사파리에서 열어 줘.';
      if (kind === 'naver-android') return '네이버 앱 안에서는 아이콘을 만들 수 없어. 아래 버튼으로 크롬에서 열어 줘.';
      if (kind === 'naver-ios') return '네이버 앱 안에서는 아이콘을 만들 수 없어. 오른쪽 아래 메뉴에서 「Safari로 열기」를 눌러 줘.';
      if (ready) return '「설치」를 누르면 바탕화면에 아이콘이 생겨. 다음부터는 아이콘만 누르면 돼.';
      return '브라우저 메뉴(⋮)에서 「홈 화면에 추가」나 「앱 설치」를 눌러 줘.';
    },

    /**
     * 말하기 방식. 아이폰·아이패드는 브라우저 음성 인식이 홈 화면 앱·카카오톡에서 막혀 있고 사파리에서도 Siri 설정에 달려 있어
     * (2026-12-24 학생 두 명) 어디서 열든 녹음을 서버로 보내 글로 바꾼다. 음성 인식이 없는 브라우저도 녹음으로 한다. 둘 다 없으면 'none'.
     */
    listenMode(ua, hasSpeech, hasRecorder) {
      const blocked = /iPhone|iPad|iPod/i.test(ua) || (/Macintosh/i.test(ua) && /Mobile\//i.test(ua));
      if (hasSpeech && !blocked) return 'speech';
      return hasRecorder ? 'record' : 'none';
    },

    /** 마이크 하나로 말하기. status(안내), dictate(녹음) → {text}. listen(단추, 글 칸, onText)을 돌려준다. 학생 앱과 원장용 앱이 같이 쓴다. */
    mic(status, dictate, words) {
      const say = Object.assign({ listening: '듣고 있어. 다 말했으면 마이크를 한 번 더 눌러 줘.', writing: '글로 바꾸고 있어…',
        again: '마이크를 한 번 더 눌러 줘.', error: code => SC.speechError(code) }, words || {});
      const Speech = window.SpeechRecognition || window.webkitSpeechRecognition;
      const getStream = () => navigator.mediaDevices.getUserMedia({ audio: true });
      const hasRecorder = Boolean(window.MediaRecorder && navigator.mediaDevices && navigator.mediaDevices.getUserMedia);
      let listenMode = SC.listenMode(SC.deviceAgent(navigator.userAgent, navigator.maxTouchPoints), Boolean(Speech), hasRecorder);
      let listening = null;
      let taping = null; // 녹음 중인 말 한 번: { finish }
      let tapeBusy = false; // 마이크를 여는 중이거나 글로 바꾸는 중
      /** 한 번 누르면 녹음, 다시 누르면 글로 바꾼다. 1분이 지나면 스스로 끝낸다. */
      const tape = async (button, box, onText) => {
        if (taping) { taping.finish(); return; }
        if (tapeBusy) return;
        tapeBusy = true;
        const rec = SC.recording(getStream, window.MediaRecorder);
        const fail = code => { status(say.error(code)); box.focus(); };
        try { await rec.start(); }
        catch (e) {
          tapeBusy = false;
          const name = (e && e.name) || 'Error';
          // 학생이 화면 글만 보여 줘도 까닭을 알 수 있게 오류 이름을 붙인다.
          status(say.error(name === 'NotAllowedError' ? 'denied' : 'unsupported') + ' (' + name + ')');
          box.focus();
          return;
        }
        button.classList.add('is-on');
        status(say.listening);
        const finish = async () => {
          clearTimeout(limit);
          taping = null;
          button.classList.remove('is-on');
          status(say.writing);
          try {
            const blob = await SC.speechFile(await rec.stop(), window.OfflineAudioContext || window.webkitOfflineAudioContext);
            const got = blob ? await dictate(blob) : null;
            const text = String((got && got.text) || '').trim();
            if (!text) { fail('no-speech'); return; }
            status('');
            onText(text);
          } catch (e) { status(e.message || say.error('no-speech')); }
          finally { tapeBusy = false; }
        };
        const limit = setTimeout(finish, 60000);
        taping = { finish };
      };
      const listen = (button, box, onText) => {
        if (listenMode === 'record') { tape(button, box, onText); return; }
        const fail = code => {
          if (hasRecorder && ['service-not-allowed', 'not-allowed', 'unsupported', 'language-not-supported', 'network'].includes(code)) {
            listenMode = 'record'; // 음성 인식이 막힌 기기는 녹음으로 바꾼다.
            status(say.again);
            return;
          }
          status(say.error(code)); box.focus();
        };
        if (listening) { listening.abort(); listening = null; }
        try {
          const rec = new Speech();
          listening = rec;
          rec.lang = 'ko-KR';
          rec.onresult = ev => { status(''); onText(ev.results[0][0].transcript); };
          rec.onend = () => { if (listening === rec) listening = null; };
          rec.onerror = ev => { if (ev && ev.error === 'aborted') return; fail(ev && ev.error); };
          rec.start();
        } catch (err) { fail('unsupported'); }
      };
      return { usable: listenMode !== 'none', listen };
    },

    /** 이 기기에서 되는 녹음 형식(아이패드는 mp4). 모르면 빈 글 = 브라우저에 맡김. */
    recordType(Recorder) {
      return ['audio/mp4', 'audio/webm;codecs=opus', 'audio/webm'].find(t => Recorder && Recorder.isTypeSupported && Recorder.isTypeSupported(t)) || '';
    },

    /** 소리 조각(-1~1)을 16비트 한 채널 WAV로. */
    wav(samples, rate) {
      const view = new DataView(new ArrayBuffer(44 + samples.length * 2));
      const word = (at, text) => { for (let i = 0; i < text.length; i++) view.setUint8(at + i, text.charCodeAt(i)); };
      word(0, 'RIFF'); view.setUint32(4, 36 + samples.length * 2, true); word(8, 'WAVEfmt ');
      view.setUint32(16, 16, true); view.setUint16(20, 1, true); view.setUint16(22, 1, true);
      view.setUint32(24, rate, true); view.setUint32(28, rate * 2, true); view.setUint16(32, 2, true); view.setUint16(34, 16, true);
      word(36, 'data'); view.setUint32(40, samples.length * 2, true);
      samples.forEach((v, i) => view.setInt16(44 + i * 2, Math.max(-1, Math.min(1, v)) * 32767, true));
      return new Blob([view.buffer], { type: 'audio/wav' });
    },

    /** 사파리 mp4 녹음은 받아쓰기 서버가 거절하는 일이 있어, 녹음한 기기에서 바로 풀어 WAV로 바꾼다. 못 바꾸면 원래 녹음. */
    async speechFile(blob, Offline) {
      if (!blob || !/mp4/i.test(blob.type) || !Offline) return blob;
      try {
        const bytes = await blob.arrayBuffer();
        const context = new Offline(1, 1, 16000);
        const sound = await new Promise((done, failed) => {
          const waiting = context.decodeAudioData(bytes, done, failed);
          if (waiting && waiting.then) waiting.then(done, failed);
        });
        return sound.length ? SC.wav(sound.getChannelData(0), sound.sampleRate) : blob;
      } catch (e) { return blob; }
    },

    /** 녹음 한 번: start() 마이크 열기 → stop() 녹음 전체(없으면 null). 끝나면 마이크를 끈다. */
    recording(getStream, Recorder) {
      let rec = null, stream = null, chunks = [];
      const release = () => { if (stream) stream.getTracks().forEach(t => t.stop()); stream = null; rec = null; };
      return {
        async start() {
          stream = await getStream();
          try {
            const type = SC.recordType(Recorder);
            rec = new Recorder(stream, type ? { mimeType: type } : undefined);
            rec.ondataavailable = e => { if (e.data && e.data.size) chunks.push(e.data); };
            rec.start();
          } catch (e) { release(); throw e; }
        },
        stop() {
          if (!rec) return Promise.resolve(null);
          return new Promise(done => {
            const now = rec;
            now.onstop = () => {
              const blob = chunks.length ? new Blob(chunks, { type: now.mimeType || chunks[0].type || 'audio/mp4' }) : null;
              release();
              done(blob);
            };
            now.stop();
          });
        }
      };
    },

    /** 말하기가 안 될 때 글. 마이크를 허용하지 않았으면 켜는 법을, 아예 안 되면 자판 마이크를 알려 준다. */
    speechError(code) {
      if (code === 'denied') return '마이크가 막혀 있어. 설정 앱에서 마이크를 허용하거나, 글 칸을 누르고 자판에 있는 마이크 🎤를 눌러 말하면 돼.';
      return ['service-not-allowed', 'not-allowed', 'unsupported'].includes(code)
        ? '여기서는 이 마이크를 쓸 수 없어. 글 칸을 누르고 자판에 있는 마이크 🎤를 눌러 말하면 돼.'
        : '말을 잘 못 들었어. 다시 눌러 줘.';
    },

    /** 알림 열쇠(base64url)를 브라우저가 받는 바이트로. */
    keyBytes(key) {
      const text = atob(String(key).replace(/-/g, '+').replace(/_/g, '/'));
      return Uint8Array.from(text, c => c.charCodeAt(0));
    },

    /** 주고받은 글을 그린다. 내가 보낸 글에는 「지우기」, 학생이 알린 숙제에는 확인 단추. onDelete(id), onCheck(id, 결과). 학생 앱과 원장용 앱이 같이 쓴다. */
    drawLetters(box, list, onDelete, onCheck) {
      box.replaceChildren(...list.map(m => {
        const li = document.createElement('li'), meta = document.createElement('small');
        li.className = 'sc-msg is-' + (m.mine ? 'me' : 'codi');
        li.textContent = m.body;
        if (m.codi) li.prepend(Object.assign(document.createElement('b'), { className: 'sc-letter-who', textContent: '코디' }));
        meta.className = 'sc-letter-meta';
        meta.textContent = SC.letterMeta(m);
        if (m.mine) {
          const x = document.createElement('button');
          x.type = 'button'; x.className = 'na-link'; x.textContent = '지우기';
          x.addEventListener('click', () => { x.disabled = true; onDelete(m.id); });
          meta.append(' ', x);
        }
        li.append(meta);
        if (onCheck && m.task === 'HOMEWORK' && !m.mine && !m.result) {
          const row = document.createElement('div');
          row.className = 'sc-check-row';
          for (const [result, label] of [['DONE', '확인'], ['PARTIAL', '덜 했음']]) {
            const b = document.createElement('button');
            b.type = 'button'; b.className = 'na-btn' + (result === 'DONE' ? '' : ' is-line'); b.textContent = label;
            b.addEventListener('click', () => { row.querySelectorAll('button').forEach(x => { x.disabled = true; }); onCheck(m.id, result); });
            row.append(b);
          }
          li.append(row);
        }
        return li;
      }));
      const last = list.length ? String(list[list.length - 1].id) : '';
      if (box.lastLetter !== last) { box.lastLetter = last; box.scrollTop = box.scrollHeight; } // 새 글이 왔을 때만 맨 아래로
    },

    /** 코디 얼굴을 눌러 부를 때 보낼 글. 이미 코디를 부른 글은 그대로, 빈칸이면 지금까지의 대화를 보고 돕게 한다. */
    callCodi(text) {
      const body = (text || '').trim();
      return (!body ? '코디야, 지금까지 이야기 보고 도와줘.' : body.includes('코디') ? body : '코디야, ' + body).slice(0, 1000);
    },
    /** 글 쓰는 칸 옆 코디 얼굴: 누르면 그 글을 코디에게 묻는 글로 보내고, 답이 올 때까지 몇 번 다시 읽는다. */
    codiButton(button, input, log, reload, say, words) {
      const codiLast = () => !!log.querySelector('li:last-child .sc-letter-who');
      button.addEventListener('click', async () => {
        if (button.disabled) return;
        button.disabled = true;
        try {
          const sent = input.value = SC.callCodi(input.value);
          input.form.requestSubmit();
          for (const wait of [2, 3, 4, 6, 10]) {
            await new Promise(done => setTimeout(done, wait * 1000));
            if (input.value === sent) { if (input.form.querySelector('.sc-send').disabled) continue; return; } // 보내지 못했다. 까닭은 보내기가 알려 준다.
            say(words.wait);
            await reload();
            if (codiLast()) { say(''); return; }
          }
          say(words.none);
        } finally { button.disabled = false; }
      });
    },

    /** 숙제 상태 한 마디. */
    homeworkState(state, teacher) {
      return { DOING: teacher ? '하는 중' : '', TOLD: teacher ? '다 했다고 알렸어요' : '선생님께 알렸어', DONE: '확인 끝', PARTIAL: teacher ? '덜 했음' : '조금 더 해 오기' }[state] || '';
    },

    /** 글 아래 작은 줄: 12월 24일 18:05 · 읽음. */
    letterMeta(m) {
      const at = /^\d{4}-(\d{2})-(\d{2})T(\d{2}:\d{2})/.exec(m.at || '');
      return [at ? Number(at[1]) + '월 ' + Number(at[2]) + '일 ' + at[3] : '', m.task === 'HOMEWORK' && m.result ? (m.result === 'DONE' ? '숙제 확인' : m.mine ? '조금 더 해 오기' : '숙제 덜 함') : m.mine && m.read ? '읽음' : ''].filter(Boolean).join(' · ');
    },

    /** 채점 한 줄: 12월 23일 · 영어 문법 · 37/50. */
    gradingLine(g) {
      const d = String(g.date || '').split('-');
      return [d.length === 3 ? Number(d[1]) + '월 ' + Number(d[2]) + '일' : '', g.subject,
        g.total == null || g.correct == null ? '' : g.correct + '/' + g.total].filter(Boolean).join(' · ');
    },

    /** 지난 공부 한 줄: 12월 23일 · 배운 것 · 숙제. */
    logLine(item) {
      const d = String(item.date || '').split('-');
      return [d.length === 3 ? Number(d[1]) + '월 ' + Number(d[2]) + '일' : '', item.learned, item.homework ? '숙제: ' + item.homework : '']
        .filter(Boolean).join(' · ');
    },

    /** 오늘 출결 한 줄. */
    attendanceText(day) {
      const done = [day && day.checkIn ? '등원 ' + day.checkIn : '', day && day.checkOut ? '하원 ' + day.checkOut : ''].filter(Boolean);
      return done.join(' · ');
    },

    /** 주소 조각(#code=ab12-cd34)이나 입력한 글 → 'AB12CD34'. 형식이 틀리면 빈 값(서버 StudentAppCodeService.normalize와 같은 규칙). */
    loginCode(raw) {
      const v = String(raw || '').replace(/^#code=/, '').toUpperCase().replace(/[\s-]/g, '');
      return /^[A-HJ-NP-Z2-9]{8}$/.test(v) ? v : '';
    },

    /** 아이폰용 주소 조각(#i=학생 링크)에서 링크 열쇠만 꺼낸다. 모양이 다르면 빈 값. */
    inviteKey(hash) {
      const m = /^#i=([A-Za-z0-9_-]{43})$/.exec(String(hash || ''));
      return m ? m[1] : '';
    },

    /** 「시작하기」 전에 빠진 것(없으면 빈 글). age는 고른 값, 만 14세 미만이면 보호자 확인이 있어야 한다. */
    consentMissing(age, guardian) {
      if (!age) return '나이를 골라 줘.';
      if (age === 'under14' && !guardian) return '만 14세 미만은 보호자가 읽고 아래 동의 칸에 표시해야 시작할 수 있어.';
      return '';
    },

    /** 오류 응답 → 학생에게 보일 짧은 안내. */
    failureText(status) {
      if (status === 429) return '오늘은 여기까지! 내일 아침에 다시 채워져.';
      if (status === 401) return SC.LOGIN_LOST;
      if (status === 402) return '포인트가 모자라. 충전하면 바로 이어서 할 수 있어. 대화는 10포인트, 사진 풀이·어려운 질문은 50포인트, 문제 만들기는 100포인트야.';
      if (status === 503) return '코디가 아직 준비 중이야. 원장님께 알려 줘.';
      if (status === 0) return '인터넷 연결이 잠깐 끊겼어.';
      return '잠깐 문제가 생겼어.';
    },

    /**
     * 해설 화면 「이 문제 코디에게 묻기」(?attempt=응시&q=문항)로 들어왔을 때 보낼 질문. 숫자만 받고, 없거나 틀리면 null.
     * text는 코디가 my_attempt_review(attemptId·orderNo)로 그 문항을 읽게 응시·문항 번호를 담고, shown은 대화창에 보일 짧은 말.
     */
    itemAsk(search) {
      const p = new URLSearchParams(search || '');
      const a = (p.get('attempt') || '').trim(), q = (p.get('q') || '').trim();
      if (!/^\d{1,12}$/.test(a) || !/^\d{1,4}$/.test(q)) return null;
      const n = Number(q);
      return {
        text: '방금 해설 화면에서 본 시험(응시 번호 ' + a + ')의 ' + n + '번 문제를 같이 보자. '
          + '그 문항의 지문·내 답·정답·해설을 확인하고, 내 답이 왜 틀렸는지(맞았으면 정답 근거) 쉽게 설명해 줘.',
        shown: n + '번 문제 같이 보자'
      };
    },

    /**
     * 코디 답의 수식 구간을 표시(\uE000번호\uE001)로 바꾸고 수식은 따로 모은다. 마크다운 렌더러가 수식 속 *·_를 건드리지 않게 하기 위해서다.
     * 글 속 수식: \( … \) · $…$ / 따로 한 줄 수식: \[ … \] · $$…$$. 원래 글에 섞인 표시 글자는 먼저 지운다.
     */
    mathParts(text) {
      const math = [];
      const out = String(text == null ? '' : text).replace(/[\uE000\uE001]/g, '').replace(MATH, (all, dd, br, pa, d) => {
        const display = dd != null || br != null;
        const tex = (dd != null ? dd : br != null ? br : pa != null ? pa : d).trim();
        if (!tex) return all;
        math.push({ tex, display });
        const mark = '\uE000' + (math.length - 1) + '\uE001';
        return display ? '\n' + mark + '\n' : mark;
      });
      return { text: out, math };
    },

    /** 수식 그리기 전(또는 그리기 실패) 보일 읽을 수 있는 글: 자주 쓰는 기호만 바꾸고 \·{}는 지운다. */
    texText(tex) {
      return String(tex || '')
        .replace(/\\(?:left|right|displaystyle|,|;|!|quad|qquad)/g, ' ')
        .replace(/\\d?frac\{([^{}]*)\}\{([^{}]*)\}/g, '($1)/($2)')
        .replace(/\\sqrt\{([^{}]*)\}/g, '√($1)')
        .replace(/\\([a-zA-Z]+)/g, (all, name) => TEX_SYMBOLS[name] != null ? TEX_SYMBOLS[name] : '')
        .replace(/[{}\\]/g, '')
        .replace(/\s+/g, ' ').trim();
    },

    /**
     * 코디 답 → 화면(Claude 앱처럼 굵게·제목·목록·수식). 원장 코디와 같은 렌더러(codi_message_markup.js: HTML을 만들지 않고
     * 글자 노드로만 그린다)를 쓰고, 수식 표시 자리에 수식 칸(span.sc-math, data-tex)을 끼운다. 실제 수식 모양은 typesetMath가 그린다.
     */
    renderAnswer(el, text) {
      const parts = SC.mathParts(text);
      el.replaceChildren();
      globalThis.codiMessageMarkup(el, parts.text);
      SC.swapMath(el, parts.math);
      return el;
    },

    /** 그려진 글 속 수식 표시를 수식 칸으로 바꾼다(글자 노드만 건드린다). */
    swapMath(node, math) {
      if (!math.length) return;
      const next = [];
      let changed = false;
      Array.from(node.childNodes || []).forEach(child => {
        if (child.nodeType === 1) { SC.swapMath(child, math); next.push(child); return; }
        const value = child.nodeType === 3 ? String(child.nodeValue) : '';
        if (!value.includes('\uE000')) { next.push(child); return; }
        changed = true;
        value.split(/\uE000(\d+)\uE001/).forEach((piece, i) => {
          if (i % 2 === 0) { if (piece) next.push(document.createTextNode(piece)); return; }
          const m = math[Number(piece)];
          if (!m) return;
          const span = document.createElement('span');
          span.className = m.display ? 'sc-math is-display' : 'sc-math';
          span.setAttribute('data-tex', m.tex);
          span.textContent = SC.texText(m.tex);
          next.push(span);
        });
      });
      if (changed) node.replaceChildren(...next);
    },
    /** 페이지 HTML·스크립트 주소에서 학생앱 버전(?v=…)을 읽는다. 없으면 null. */
    assetVersion(text) {
      const m = /student_codi\.js\?v=([\w.-]+)/.exec(text || '');
      return m ? m[1] : null;
    },
    /** 서버에 새 버전이 올라왔는가. 둘 다 읽혔고 다를 때만. */
    hasNewVersion(mine, server) {
      return !!(mine && server && mine !== server);
    }
  };

  if (typeof module !== 'undefined' && module.exports) { module.exports = SC; return; }
  window.StudentCodi = SC;
  if (!document.querySelector('.sc-main #scHome') && document.body && document.body.dataset.teacher !== undefined) return; // 원장용 앱(/teacher)은 도구만 쓴다

  const $ = id => document.getElementById(id);
  let home = null;
  let history = [];
  let lastAction = null;
  let deferredInstall = null;
  let pendingRating = null;

  let pendingWrites = 0;
  async function call(path, options) {
    // Do not unload an unfinished answer or submission when an update arrives.
    if (!options || !options.method || path === '/events') return request(path, options);
    pendingWrites++;
    $('scUpdate').disabled = true;
    try { return await request(path, options); }
    finally { $('scUpdate').disabled = --pendingWrites > 0; }
  }

  async function request(path, options) {
    let res;
    try {
      res = await fetch(API + path, Object.assign({ credentials: 'same-origin' }, options || {}));
    } catch (e) {
      const err = new Error(SC.failureText(0)); err.status = 0; throw err;
    }
    if (!res.ok) {
      let msg = SC.failureText(res.status);
      try {
        const raw = await res.text();
        let body = null;
        try { body = JSON.parse(raw); } catch (e) { body = null; }
        if (body && body.message) msg = body.message;
        else if (!body && raw && raw.length < 120 && !raw.includes('<')) msg = raw;
      } catch (e) { /* 안내는 기본 문구로 */ }
      if (home && home.member && res.status === 503) msg = '코디가 잠깐 쉬고 있어. 조금 뒤에 다시 물어봐 줘.';
      const err = new Error(msg); err.status = res.status; throw err;
    }
    return res.status === 204 ? null : res.json();
  }

  function json(method, body) {
    return { method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) };
  }

  function status(text, retry) {
    $('scStatus').hidden = !text;
    $('scStatusText').textContent = text || '';
    $('scRetry').hidden = !retry;
    $('scCharge').hidden = true;
    lastAction = retry || null;
  }

  /** 답을 못 받았을 때. 한도(429)는 다시 해도 같으니 「다시 시도」를 빼고, 회원 포인트가 모자라면(402) 충전 버튼을 보인다. */
  function failed(e, again) {
    status(e.message, e.status === 429 || e.status === 402 ? null : again);
    $('scCharge').hidden = e.status !== 402;
  }

  function report(feature, outcome, latencyMs) {
    // 사용 기록은 실패해도 화면을 막지 않는다.
    call('/events', json('POST', { feature, outcome, latencyMs: latencyMs || 0 })).catch(() => {});
  }

  /** 아래 탭 바꾸기. */
  function showTab(name) {
    const tab = SC.tabName(name);
    $('scHome').dataset.on = tab;
    document.querySelectorAll('.sc-tab').forEach(b => {
      if (b.dataset.go === (tab === 'home' ? 'home' : 'more')) b.setAttribute('aria-current', 'page'); else b.removeAttribute('aria-current');
    });
    if (tab === 'order') { MemberApp.seen(); MemberApp.loadOrders().catch(e => status(e.message)); }
    if (tab === 'mirror') StudentMirror.open();
    if (tab === 'diagnosis') StudentDiagnosis.open();
    if (tab === 'sheets') StudentSheets.open();
    if (tab === 'letters') $('scLetterLog').scrollTop = $('scLetterLog').scrollHeight; // 가장 새 글부터 보이게
  }

  function addLog(who, text, stay) {
    // 대화는 홈 탭에 있다: 다른 탭에서 물어도 답이 보이게 홈으로 간다. stay = 선생님과 나눈 글을 홈에도 비출 때는 보던 화면에 둔다.
    if (!stay && who === 'me' && $('scHome').dataset.on !== 'home') { showTab('home'); window.scrollTo(0, document.body.scrollHeight); }
    const li = document.createElement('li');
    li.className = 'sc-msg is-' + who;
    li.textContent = text;
    $('scLog').appendChild(li);
    li.scrollIntoView({ block: 'nearest' });
    return li;
  }

  // 수식 모양은 KaTeX(내려받아 둔 복사본, /vendor)로 그린다. 수식이 있는 답이 처음 올 때만 불러온다.
  const KATEX = '/vendor/katex-0.19.1/';
  let katexLoad = null;
  function loadKatex() {
    if (window.katex) return Promise.resolve(window.katex);
    if (!katexLoad) {
      katexLoad = new Promise((resolve, reject) => {
        const css = document.createElement('link');
        css.rel = 'stylesheet';
        css.href = KATEX + 'katex.min.css';
        document.head.appendChild(css);
        const js = document.createElement('script');
        js.src = KATEX + 'katex.min.js';
        js.onload = () => (window.katex ? resolve(window.katex) : reject(new Error('katex')));
        js.onerror = () => { katexLoad = null; reject(new Error('katex')); };
        document.head.appendChild(js);
      });
    }
    return katexLoad;
  }

  function typesetMath(el) {
    const spans = el.querySelectorAll('.sc-math[data-tex]');
    if (!spans.length) return;
    loadKatex().then(katex => spans.forEach(span => {
      try {
        katex.render(span.getAttribute('data-tex'), span,
          { displayMode: span.classList.contains('is-display'), throwOnError: false, output: 'htmlAndMathml' });
      } catch (e) { /* 그리기 실패: 읽을 수 있는 글(texText) 그대로 */ }
    })).catch(() => { /* 못 불러오면 읽을 수 있는 글 그대로 */ });
  }

  /** 코디 답(입력 답·사진 풀이·답 비교·문항 묻기)을 마크다운·수식으로 그린다. 오류·안내와 학생 말은 글자 그대로. */
  function showAnswer(el, text) {
    SC.renderAnswer(el, text);
    el.classList.add('is-rich');
    typesetMath(el);
  }

  async function ask(feature, text, photo, shown, turns) {
    const started = Date.now();
    const label = { CHIP_TODAY: '오늘 할 공부', CHIP_PERFORMANCE: '수행평가 도와줘', CHIP_WEAK: '약점 3문제', PHOTO_SOLVE: '📷 사진 풀이',
      SIMILAR_PRACTICE: '🔁 비슷한 문제 3개', PERFORMANCE_DEEP: '🔎 더 깊게 도와줘' }[feature];
    addLog('me', feature === 'PHOTO_SOLVE' && shown ? '📷 ' + shown : label || shown || text);
    const wait = addLog('codi', '생각하는 중…');
    const form = new FormData();
    form.append('feature', feature);
    if (text) form.append('text', text);
    SC.trimHistory(turns || history).forEach(t => { form.append('q', t.q); form.append('a', t.a); });
    if (photo) form.append('photo', photo);
    if (intentsReady()) form.append('phoneReady', 'true');
    status('');
    try {
      const answer = await call('/ask', { method: 'POST', body: form });
      showAnswer(wait, answer.text);
      (answer.cards || []).forEach(addToolCard);
      history.push({ q: label || text, a: answer.text });
      if (feature === 'PERFORMANCE_COACH') {
        const step = [{ q: text || '수행평가 과제', a: answer.text }];
        addNext(wait, '🔎 더 깊게 도와줘', () => ask('PERFORMANCE_DEEP', text, photo, null, step));
      }
      if (feature === 'PHOTO_SOLVE' && SC.featureOn(home, 'STUDY')) {
        // 이 풀이 하나를 기준으로 만든다(뒤에 다른 문제를 풀어도 섞이지 않게).
        const solved = [{ q: label, a: answer.text }];
        if (!alone()) addStuck(wait, SC.stuckText(shown, answer.text));
        addNext(wait, '🔁 비슷한 문제 3개' + (home.member ? ' · 100포인트' : ''), () => ask('SIMILAR_PRACTICE', null, null, null, solved));
      }
      const found = /^ASK_/.test(feature) && !turns && SC.suggestFor(text, key => (key === 'HOMEWORK' ? now.homework : SC.featureOn(home, key)));
      if (found) addNext(wait, found.label, () => { if (found.go) openView(found.go); else runFeature(found.feature); });
      showLimit(answer.usedToday, answer.dailyLimit);
      MemberApp.show(answer.member);
      return true;
    } catch (e) {
      wait.remove();
      if (e.status === 0) report(feature, 'FAIL', Date.now() - started);
      failed(e, () => ask(feature, text, photo, shown, turns));
      return false;
    }
  }

  /** 풀이를 봐도 모르겠을 때 한 번 누르면 선생님의 「다음 수업 준비」에 올라간다. 누르지 않은 대화는 선생님께 보이지 않는다. */
  function addStuck(box, text) {
    const b = addNext(box, '다음 수업에 물어보기', async () => {
      try { await call('/messages/stuck', json('POST', { text })); b.textContent = '선생님께 남겼어'; status(''); return true; }
      catch (e) { status(e.message); return false; }
    });
  }

  // 학생 도구 카드(내 모의고사·학습 자료 링크, 휴대폰 카드). 저장하지 않고 방금 받은 답에만 붙는다.
  function intentsReady() {
    const native = window.Capacitor;
    return !!(native && native.isNativePlatform && native.isNativePlatform() && native.isPluginAvailable
      && native.isPluginAvailable('CodiIntents'));
  }

  // 코디 스터디: 사진 풀이 → 비슷한 문제 → 채점 → 틀린 문제는 오답노트(이 휴대폰에만 저장, 서버에 남기지 않음).
  function wrongKey() {
    return 'f2r.codi.wrongNotes.' + ((home && home.noteKey) || 'me');
  }

  function wrongNotes() {
    try { return JSON.parse(localStorage.getItem(wrongKey()) || '[]'); } catch (e) { return []; }
  }

  function saveWrong(item) {
    try { localStorage.setItem(wrongKey(), JSON.stringify(SC.addWrongNote(wrongNotes(), item, 200))); } catch (e) { /* 저장 못 해도 채점은 그대로 */ }
    showWrongCount();
  }

  function showWrongCount() {
    const chip = $('scWrongNote');
    if (chip) { const label = chip.querySelector('span'); (label || chip).textContent = (label ? '' : '📒 ') + '오답노트 ' + wrongNotes().length; }
  }

  function addNext(after, label, run) {
    const row = document.createElement('div');
    row.className = 'sc-row';
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'na-btn is-line sc-small';
    btn.textContent = label;
    btn.addEventListener('click', async () => { btn.disabled = true; if (!(await run())) btn.disabled = false; });
    row.appendChild(btn);
    after.appendChild(row);
    return btn;
  }

  function addPractice(card, fromNote) {
    const li = document.createElement('li');
    li.className = 'sc-msg is-codi sc-tool sc-practice';
    const head = document.createElement('p');
    head.textContent = (fromNote ? '📒 다시 풀기 · ' : '') + (card.topic || '연습 문제');
    li.appendChild(head);
    const picks = [];
    (card.problems || []).forEach((p, i) => {
      const box = document.createElement('div');
      box.className = 'sc-practice-item';
      const q = document.createElement('div');
      showAnswer(q, (i + 1) + '. ' + p.question);
      box.appendChild(q);
      const pick = { problem: p, value: null, box };
      if (p.choices && p.choices.length) {
        const row = document.createElement('div');
        row.className = 'sc-row';
        p.choices.forEach((c, n) => {
          const b = document.createElement('button');
          b.type = 'button';
          b.className = 'sc-chip';
          showAnswer(b, '①②③④⑤'[n] + ' ' + c);
          b.addEventListener('click', () => {
            row.querySelectorAll('button').forEach(x => x.classList.remove('is-main'));
            b.classList.add('is-main');
            pick.value = String(n + 1);
          });
          row.appendChild(b);
        });
        box.appendChild(row);
      } else {
        const input = document.createElement('input');
        input.className = 'na-input';
        input.placeholder = '답 쓰기';
        input.addEventListener('input', () => { pick.value = input.value; });
        box.appendChild(input);
      }
      picks.push(pick);
      li.appendChild(box);
    });
    const grade = document.createElement('button');
    grade.type = 'button';
    grade.className = 'na-btn sc-small';
    grade.textContent = '채점';
    grade.addEventListener('click', () => {
      grade.disabled = true;
      let right = 0;
      picks.forEach(pk => {
        const ok = SC.practiceCorrect(pk.problem, pk.value);
        if (ok) right++;
        else if (!fromNote) saveWrong({ topic: card.topic || '', question: pk.problem.question, choices: pk.problem.choices || [],
          answer: pk.problem.answer, explanation: pk.problem.explanation || '', mine: pk.value || '', at: new Date().toISOString() });
        const res = document.createElement('div');
        showAnswer(res, (ok ? '⭕ 맞았어' : '❌ 정답: ' + pk.problem.answer) + (pk.problem.explanation ? '\n' + pk.problem.explanation : ''));
        pk.box.appendChild(res);
      });
      const sum = document.createElement('p');
      sum.textContent = picks.length + '문제 중 ' + right + '개 맞았어.' + (right < picks.length && !fromNote ? ' 틀린 문제는 오답노트에 넣었어.' : '');
      li.appendChild(sum);
      report('PRACTICE_GRADE', 'OK');
    });
    li.appendChild(grade);
    $('scLog').appendChild(li);
    li.scrollIntoView({ block: 'nearest' });
  }

  async function loadMaterials() {
    try {
      const mine = await call('/materials');
      if (mine.notice) { $('scMatNotice').textContent = mine.notice; $('scCoachNotice').textContent = mine.notice; }
      const ul = $('scMatList');
      ul.replaceChildren();
      (mine.items || []).slice(0, 10).forEach(item => {
        const li = document.createElement('li');
        li.textContent = SC.materialLine(item);
        if (item.state === 'PENDING') {
          const b = document.createElement('button');
          b.type = 'button'; b.className = 'na-btn sc-small'; b.textContent = '취소';
          b.addEventListener('click', async () => {
            try { await call('/materials/' + encodeURIComponent(item.id), { method: 'DELETE' }); loadMaterials(); }
            catch (e) { status(e.message); }
          });
          li.append(' ', b);
        }
        ul.append(li);
      });
    } catch (e) { /* 목록은 다음에 */ }
  }

  /** 붙인 사진을 입력창 위에 작은 미리보기로 보여 준다(✕로 한 장씩 뺀다). */
  function showThumbs(inputId, boxId) {
    const input = $(inputId), box = $(boxId);
    box.querySelectorAll('img').forEach(img => URL.revokeObjectURL(img.src));
    const files = Array.from(input.files || []);
    box.hidden = !files.length;
    box.innerHTML = '';
    files.forEach((f, i) => {
      const item = document.createElement('span');
      item.className = 'sc-thumb';
      const img = document.createElement('img');
      img.src = URL.createObjectURL(f);
      img.alt = SC.attachLabel(i + 1, files.length);
      const x = document.createElement('button');
      x.type = 'button'; x.className = 'sc-thumb-x'; x.setAttribute('aria-label', img.alt + ' 빼기'); x.textContent = '✕';
      x.addEventListener('click', () => {
        try {
          const keep = new DataTransfer();
          Array.from(input.files).forEach((g, j) => { if (j !== i) keep.items.add(g); });
          input.files = keep.files;
        } catch (e) { input.value = ''; }
        showThumbs(inputId, boxId);
      });
      item.append(img, x);
      box.append(item);
    });
  }

  /** 입력창이 글 길이에 맞춰 늘어난다(최대 6줄쯤). */
  function autoGrow(el) {
    el.style.height = 'auto';
    el.style.height = Math.min(el.scrollHeight, 160) + 'px';
  }

  async function sendMaterials() {
    const files = Array.from($('scMatPhotos').files || []);
    if (!files.length) { status('사진을 골라 줘.'); return; }
    if (files.length > 10) { status('사진은 한 번에 10장까지야.'); return; }
    const form = new FormData();
    form.append('kind', (document.querySelector('input[name="scMatKind"]:checked') || { value: 'OTHER' }).value);
    form.append('subject', $('scMatSubject').value.trim());
    form.append('note', $('scMatNote').value.trim());
    files.forEach(f => form.append('photos', f));
    status('학원에 보내는 중…');
    try {
      const r = await call('/materials', { method: 'POST', body: form });
      status(r.message || '보냈어.');
      $('scMatPhotos').value = ''; $('scMatNote').value = ''; showThumbs('scMatPhotos', 'scMatThumbs');
      loadMaterials();
    } catch (e) { status(e.message); }
  }

  async function loadNews() {
    $('scAdmissions').hidden = false;
    $('scAdmYear').value = SC.admissionsYear(home.grade);
    try {
      const news = await call('/admissions/news');
      const ul = $('scNews');
      ul.replaceChildren();
      (news.items || []).forEach(n => {
        const li = document.createElement('li');
        const a = document.createElement('a');
        a.className = 'na-link';
        a.href = n.url;
        a.textContent = SC.newsLine(n);
        a.addEventListener('click', () => report('ADMISSIONS_NEWS_OPEN', 'OK'));
        li.appendChild(a);
        ul.appendChild(li);
      });
      if (news.total) $('scNewsMore').textContent = '「바뀌는 입시」 전체 ' + news.total + '편 보기';
    } catch (e) { /* 뉴스를 못 불러와도 나머지는 그대로 */ }
  }

  async function askAdmissions(text, chosenYear) {
    const year = chosenYear || Number($('scAdmYear').value);
    addLog('me', '🎓 ' + text);
    const wait = addLog('codi', '입시 자료 찾는 중…');
    status('');
    try {
      const r = await call('/admissions/ask', json('POST', { message: text, academicYear: year }));
      showAnswer(wait, r.text);
      const links = (r.sources || []).filter(src => src.url && SC.safeUrl(src.url));
      if (links.length) {
        const row = document.createElement('div');
        row.className = 'sc-row';
        links.slice(0, 5).forEach(src => {
          const a = document.createElement('a');
          a.className = 'na-btn is-line sc-small';
          a.href = src.url;
          if (/^https:/.test(a.href) && !a.href.startsWith(location.origin)) { a.target = '_blank'; a.rel = 'noopener noreferrer'; }
          a.textContent = '근거: ' + src.title;
          row.appendChild(a);
        });
        wait.appendChild(row);
      }
      showLimit(r.usedToday, r.dailyLimit);
      MemberApp.show(r.member);
    } catch (e) {
      wait.remove();
      failed(e, () => askAdmissions(text, year));
    }
  }

  function openWrongNotes(from) {
    const start = from || 0;
    if (!start) report('WRONG_NOTE_OPEN', 'OK');
    const list = wrongNotes();
    if (!list.length) { addLog('codi', '오답노트가 비어 있어. 사진 풀이 뒤 「비슷한 문제 3개」를 풀면 틀린 문제가 여기 모여.'); return; }
    const page = list.slice(start, start + 5);
    addPractice({ topic: '오답노트 ' + list.length + '문제 중 ' + (start + 1) + '~' + (start + page.length) + '번', problems: page }, true);
    if (start + 5 < list.length) addNext($('scLog').lastElementChild, '다음 5문제', () => { openWrongNotes(start + 5); return true; });
  }

  /** 개념 정리 카드. O·X의 답은 학생이 고른 뒤에 보여 준다. */
  function addTopic(t) {
    const li = document.createElement('li');
    li.className = 'sc-msg is-codi sc-tool sc-topic';
    const box = document.createElement('details');
    box.innerHTML = '<summary>📘 ' + SC.esc(t.title) + '<small>' + SC.esc(t.unit) + '</small></summary>';
    const body = document.createElement('div');
    showAnswer(body, SC.topicText(t));
    box.appendChild(body);
    (t.ox || []).forEach(o => {
      const q = document.createElement('div');
      q.className = 'sc-topic-ox';
      const text = document.createElement('div');
      showAnswer(text, 'O·X ' + o.text);
      const row = document.createElement('div');
      row.className = 'sc-chips';
      [true, false].forEach(v => {
        const b = document.createElement('button');
        b.type = 'button'; b.className = 'sc-chip'; b.textContent = v ? 'O' : 'X';
        b.addEventListener('click', () => {
          row.querySelectorAll('button').forEach(x => { x.disabled = true; });
          b.setAttribute('aria-pressed', 'true');
          const res = document.createElement('div');
          showAnswer(res, (v === o.right ? '⭕ 맞았어' : '❌ 정답은 ' + (o.right ? 'O' : 'X')) + '\n' + (o.why || ''));
          q.appendChild(res);
        });
        row.appendChild(b);
      });
      q.append(text, row);
      box.appendChild(q);
    });
    li.appendChild(box);
    if (t.practice) {
      const link = document.createElement('a');
      link.className = 'na-btn is-line sc-small';
      link.href = '/naesintest/app/practice?topic=' + encodeURIComponent(t.practice);
      link.textContent = '이 단원 코디와 연습';
      li.appendChild(link);
    }
    $('scLog').appendChild(li);
    li.scrollIntoView({ block: 'nearest' });
  }

  function addSheetCard(card) {
    const li = document.createElement('li');
    li.className = 'sc-msg is-codi sc-tool';
    li.innerHTML = '<p>' + SC.esc(card.summary) + '</p>';
    const row = document.createElement('div');
    row.className = 'sc-row sc-tool-actions';
    SC.sheetButtons(card.sheet).forEach(b => addButton(row, b.label, () => openSheet(b.url, card.sheet), true));
    li.appendChild(row);
    $('scLog').appendChild(li);
    li.scrollIntoView({ block: 'nearest' });
  }

  /** 해설서·문제지를 앱 안에서 연다(닫기 단추로 돌아온다). 영어 자료는 인쇄 폭(751px)이라 화면에 맞춰 줄이고 「크게」로 키운다. */
  function openSheet(url, sheet) {
    const dlg = document.createElement('dialog');
    dlg.className = 'sc-sheet';
    dlg.innerHTML = '<div class="sc-sheet-bar"><b>' + SC.esc(sheet.title) + '</b></div><div class="sc-sheet-view"><iframe title="자료"></iframe></div>';
    const bar = dlg.firstChild, view = dlg.lastChild, frame = view.firstChild;
    let big = false;
    const fit = () => {
      view.style.overflow = big ? 'auto' : 'hidden'; // 맞춤 화면은 자료 안에서만 넘긴다
      const scale = sheet.wide && !big ? Math.min(1, view.clientWidth / 760) : 1;
      frame.style.width = sheet.wide ? Math.max(760, view.clientWidth / scale) + 'px' : '100%';
      frame.style.height = view.clientHeight / scale + 'px';
      frame.style.transform = 'scale(' + scale + ')';
    };
    if (sheet.wide) addButton(bar, '크게', e => { big = !big; e.currentTarget.textContent = big ? '화면에 맞춤' : '크게'; fit(); }, true);
    addButton(bar, '닫기', () => dlg.close());
    dlg.addEventListener('close', () => { window.removeEventListener('resize', fit); dlg.remove(); });
    window.addEventListener('resize', fit);
    document.body.appendChild(dlg);
    dlg.showModal();
    fit();
    frame.src = url;
  }

  function addToolCard(card) {
    if (card.type === 'PRACTICE') { addPractice(card); return; }
    if (card.type === 'STUDY_TOPIC') { addTopic(card.topic || {}); return; }
    if (card.type === 'STUDY_SHEET') { addSheetCard(card); return; }
    const buttons = SC.cardButtons(card, intentsReady());
    if (!buttons.length && card.type !== 'PHONE_ACTION') return;
    const li = document.createElement('li');
    li.className = 'sc-msg is-codi sc-tool';
    const summary = document.createElement('p');
    summary.textContent = card.summary || '';
    li.appendChild(summary);
    const row = document.createElement('div');
    row.className = 'sc-row sc-tool-actions';
    buttons.forEach(b => {
      if (b.kind === 'none') {
        const hint = document.createElement('span');
        hint.className = 'na-meta';
        hint.textContent = b.label;
        row.appendChild(hint);
        return;
      }
      if (b.kind === 'link') {
        const a = document.createElement('a');
        a.className = 'na-btn is-line sc-small';
        a.href = b.url;
        if (/^https:/.test(b.url)) { a.target = '_blank'; a.rel = 'noopener noreferrer'; }
        a.textContent = b.label;
        a.addEventListener('click', () => report('PHONE_ACTION_RUN', 'OK'));
        row.appendChild(a);
        return;
      }
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'na-btn sc-small';
      btn.textContent = b.label;
      btn.addEventListener('click', () => runToolButton(card, b));
      row.appendChild(btn);
    });
    li.appendChild(row);
    $('scLog').appendChild(li);
    li.scrollIntoView({ block: 'nearest' });
  }

  async function runToolButton(card, b) {
    const p = card.phone || {};
    try {
      if (b.kind === 'intent') {
        const r = await window.Capacitor.Plugins.CodiIntents.open({ app: p.app, action: p.action, target: p.target || '',
          message: p.message || '', when: p.when || '', minutes: p.minutes || '', subject: p.subject || '' });
        if (r && r.opened === false) status(r.message || '');
      } else if (b.kind === 'ics') {
        const file = SC.eventIcs(p.target, p.when, p.minutes);
        if (!file) { status('일정 날짜를 확인하지 못했어.'); return; }
        const a = document.createElement('a');
        a.href = URL.createObjectURL(new Blob([file], { type: 'text/calendar' }));
        a.download = 'codi-event.ics';
        a.click();
      } else if (b.kind === 'share') {
        if (!navigator.share) { status('이 브라우저에서는 공유창을 열 수 없어. 문장을 길게 눌러 복사해 줘.'); return; }
        await navigator.share({ text: b.text });
      }
      report('PHONE_ACTION_RUN', 'OK');
    } catch (e) {
      if (e && e.name !== 'AbortError') status('휴대폰에서 열지 못했어. 다시 눌러 줘.');
    }
  }

  let lastLeftPct = null;
  /** 학원 없이 혼자 쓰는 회원인가. 학원에 연결한 회원은 무료 횟수와 포인트는 회원처럼, 화면은 재원생처럼 쓴다. */
  const alone = () => !!home.member && !home.connected;

  function showLimit(used, max, leftPct) {
    if (!max || home.member) return; // 회원 학생은 남은 무료 횟수를 대화창 아래에 보인다
    if (typeof leftPct === 'number') lastLeftPct = leftPct;
    const left = lastLeftPct === null ? '' : ' · 오늘 몫 ' + lastLeftPct + '% 남음';
    $('scLimit').textContent = '오늘 ' + used + ' / ' + max + '번 썼어' + left + ' (재원생 무료)';
  }

  /** 코디 앱(안드로이드) 안에서만 있는 기능. 웹에서는 null. */
  function nativePlugin(name) {
    const n = window.Capacitor;
    return n && n.isNativePlatform && n.isNativePlatform() && n.isPluginAvailable && n.isPluginAvailable(name)
      ? n.Plugins[name] : null;
  }

  function addButton(row, label, run, line) {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'na-btn sc-small' + (line ? ' is-line' : '');
    btn.textContent = label;
    btn.addEventListener('click', run);
    row.appendChild(btn);
  }

  // 처음 안내: 처음 열었을 때만 짧은 말 카드를 보여 준다(하나 누르거나 닫으면 다음부터 안 보임).
  function canShareInvite() {
    return !!(nativePlugin('CodiKakaoShare') || navigator.share || (navigator.clipboard && navigator.clipboard.writeText));
  }

  function guideSeen(set) {
    try {
      if (set) localStorage.setItem('scGuideSeen', '1');
      return localStorage.getItem('scGuideSeen') === '1';
    } catch (e) { return !!set; }
  }

  function renderGuide() {
    const box = $('scGuide');
    if (guideSeen()) { box.hidden = true; return; }
    const chips = $('scGuideChips');
    chips.innerHTML = '';
    SC.guideCards({ intents: intentsReady(), share: canShareInvite() }).forEach(g => {
      const b = document.createElement('button');
      b.type = 'button';
      b.className = 'sc-chip sc-guide-chip';
      b.textContent = g.label;
      b.addEventListener('click', () => {
        guideSeen(true);
        report('GUIDE_OPEN', 'OK');
        if (g.kind === 'ask') ask('ASK_TYPED', g.text);
        else if (g.kind === 'compare') openCompare();
        else if (g.kind === 'invite') openInvite();
      });
      chips.appendChild(b);
    });
    box.hidden = false;
  }

  // 답 비교: 같은 질문을 내 AI 앱 두 곳에 보내고, 받은 답 두 개를 코디가 비교한다(원장 비서실장과 같은 공유 통로·같은 비교).
  const sentTo = {};
  let receiving = false;

  function openCompare() {
    showTab('study');
    const box = $('scCompare');
    box.open = true;
    if (!$('scCmpQ').value && history.length) $('scCmpQ').value = history[history.length - 1].q;
    box.scrollIntoView({ block: 'start' });
    $('scCmpQ').focus();
  }

  async function renderCompareSend() {
    const row = $('scCmpSend');
    const share = nativePlugin('CodiShare');
    let choices = [];
    if (share && share.assistants) {
      try { choices = SC.assistantChoices((await share.assistants()).list); } catch (e) { choices = []; }
    }
    row.innerHTML = '';
    choices.forEach(c => addButton(row, c.label + '에 물어보기', () => sendQuestion(c)));
    if (!choices.length) addButton(row, share || navigator.share ? 'AI 앱에 보내기' : '질문 복사', () => sendQuestion(null));
    if (share && share.registerAssistant) {
      addButton(row, 'AI 앱 등록', async () => {
        try { await share.registerAssistant(); } catch (e) { status((e && e.message) || '등록하지 못했어.'); }
        renderCompareSend();
      }, true);
    }
    $('scCmpHow').textContent = choices.length
      ? '버튼을 누르면 그 AI 앱이 열려. 거기서 보내고, 답이 나오면 「공유 → 코디」를 눌러 줘. 답이 아래 칸에 들어와.'
      : 'AI 앱 하나에 보내 답을 받고, 다른 AI 앱에도 한 번 더 보내 줘. 받은 답은 복사해서 아래 칸에 붙여 넣어.';
  }

  async function sendQuestion(choice) {
    const text = $('scCmpQ').value.trim();
    if (!text) { status('물어볼 것을 먼저 써 줘.'); $('scCmpQ').focus(); return; }
    if (SC.hasContact(text)) { status('전화번호·메일은 빼고 보내 줘.'); return; }
    const share = nativePlugin('CodiShare');
    try {
      if (choice && share) {
        await share.handoff({ source: choice.source, text });
        sentTo[choice.source] = choice.box;
      } else if (share && share.open) await share.open({ text });
      else if (navigator.share) await navigator.share({ text });
      else { await navigator.clipboard.writeText(text); status('질문을 복사했어. AI 앱에 붙여 넣어 줘.'); }
      report('ASSISTANT_SEND', 'OK');
    } catch (e) {
      if (!e || e.name !== 'AbortError') status((e && e.message) || 'AI 앱을 열지 못했어. 다시 눌러 줘.');
    }
  }

  async function compare() {
    const req = SC.compareRequest($('scCmpA').value, $('scCmpB').value);
    if (req.error) { status(req.error); return; }
    const out = $('scCmpResult');
    out.hidden = false;
    $('scCmpReport').classList.remove('is-rich');
    $('scCmpReport').textContent = '비교하는 중…';
    $('scCmpGo').disabled = true;
    status('');
    try {
      const r = await call('/compare', json('POST', req.body));
      showAnswer($('scCmpReport'), r.report);
      showLimit(r.usedToday, r.dailyLimit);
      MemberApp.show(r.member);
      out.scrollIntoView({ block: 'nearest' });
    } catch (e) {
      out.hidden = true;
      failed(e, compare);
    } finally {
      $('scCmpGo').disabled = false;
    }
  }

  /** AI 앱에서 「공유 → 코디」로 돌아온 글을 답 칸에 넣는다(코디 앱 안에서만). 학생이 보고 「답 비교」를 누른다. */
  async function receive() {
    const share = nativePlugin('CodiShare');
    if (!share || !share.peek || !home || !home.consented || receiving) return;
    receiving = true;
    let again = false;
    try {
      const item = await share.peek();
      if (!item || !item.id) return;
      if (!item.text) {
        await share.dismiss({ id: item.id });
        status('답 비교에는 글만 받을 수 있어. 사진은 「모르는 문제 찍기」로 올려 줘.');
        return;
      }
      const boxes = [$('scCmpA'), $('scCmpB')];
      const slot = SC.answerSlot(item.handoff, sentTo, boxes.map(b => b.value));
      $('scCompare').open = true;
      if (slot === null) { status('답 칸이 다 찼어. 한 칸을 비우면 받은 답을 넣어 줄게.'); return; }
      boxes[slot].value = item.text;
      await share.dismiss({ id: item.id });
      status('AI 답을 받았어. 두 답이 모이면 「답 비교」를 눌러 줘.');
      boxes[slot].scrollIntoView({ block: 'center' });
      again = true;
    } catch (e) {
      /* 대화 화면이 아니면 받지 않는다 */
    } finally {
      receiving = false;
    }
    if (again) receive();
  }

  // 친구 초대하기: 내 초대 링크(무작위 코드만)를 학생이 카카오톡·공유로 직접 보낸다. 코디는 아무에게도 먼저 보내지 않는다.
  let inviteLink = '';

  async function loadInvite() {
    $('scInviteJoined').textContent = '불러오는 중…';
    try {
      const v = await call('/invite');
      inviteLink = SC.inviteLink(location.origin, v.path);
      $('scInviteLink').value = inviteLink;
      const n = Number(v.joined) || 0;
      $('scInviteJoined').textContent = n > 0 ? '내 링크로 ' + n + '명이 가입했어.' : '아직 내 링크로 가입한 친구가 없어.';
    } catch (e) {
      inviteLink = '';
      $('scInviteJoined').textContent = e.message;
    }
  }

  function openInvite() {
    showTab('more');
    $('scInvite').open = true;
    $('scInvite').scrollIntoView({ block: 'start' });
    if (!inviteLink) loadInvite();
  }

  async function inviteKakao() {
    if (!inviteLink) return;
    const nativeKakao = nativePlugin('CodiKakaoShare');
    try {
      if (nativeKakao) await nativeKakao.open({ text: SC.INVITE_TEXT, url: inviteLink });
      else {
        const key = document.body.dataset.kakaoKey;
        if (!key || !window.Kakao) throw new Error('kakao');
        if (!window.Kakao.isInitialized()) window.Kakao.init(key);
        window.Kakao.Share.sendDefault({ objectType: 'text', text: SC.INVITE_TEXT,
          link: { mobileWebUrl: inviteLink, webUrl: inviteLink }, buttonTitle: '코디 보러 가기' });
      }
      report('INVITE', 'OK');
    } catch (e) { inviteShare(); }
  }

  async function inviteShare() {
    if (!inviteLink) return;
    if (navigator.share) {
      try { await navigator.share({ title: '코디 초대', text: SC.INVITE_TEXT, url: inviteLink }); report('INVITE', 'OK'); return; }
      catch (e) { if (e && e.name === 'AbortError') return; }
    }
    inviteCopy();
  }

  async function inviteCopy() {
    if (!inviteLink) return;
    try {
      await navigator.clipboard.writeText(SC.INVITE_TEXT + '\n' + inviteLink);
      report('INVITE', 'OK');
      $('scInviteJoined').textContent = '복사했어. 카카오톡이나 문자에 붙여 넣어 줘.';
    } catch (e) {
      $('scInviteLink').select();
      $('scInviteJoined').textContent = '링크를 길게 눌러 복사해 줘.';
    }
  }

  // 지금 할 것: 읽어 온 것을 모아 두고 하나만 보인다. 처음에는 다 읽은 뒤에 그려서 칸이 바뀌며 깜빡이지 않게 한다.
  let stuckHomework = null; // 숙제 칸의 「막힌 문제 찍기」로 찍는 중인 숙제
  const now = { ready: false, at: 0, shown: '' };
  function setNow(part) { Object.assign(now, part); renderNow(); }
  function renderNow() {
    if (!now.ready) return;
    const queue = SC.nowQueue(now);
    if (now.shown !== queue.join()) { now.shown = queue.join(); now.at = 0; } // 할 일이 달라지면 다시 맨 앞부터
    const at = queue.length ? now.at % queue.length : 0;
    document.querySelectorAll('#scNow [data-now]').forEach(n => { n.hidden = n.dataset.now !== queue[at]; });
    $('scNowNext').hidden = queue.length < 2;
    if (queue.length > 1) $('scNowNext').textContent = '이다음: ' + SC.nowTitle(queue[(at + 1) % queue.length], now) + ' ›';
  }

  function hiddenCards() {
    try { return JSON.parse(sessionStorage.getItem('scHidden') || '[]'); } catch (e) { return []; }
  }

  function renderCards(cards) {
    const ul = $('scCards'), c = SC.nowCard(cards, home.daysLeft, hiddenCards());
    ul.replaceChildren();
    if (c) {
      const li = document.createElement('li');
      li.className = 'na-card sc-card';
      li.innerHTML = '<div class="sc-row"><b>' + SC.esc(c.title) + '</b>'
        + '<button type="button" class="sc-x" aria-label="이 카드 숨기기">×</button></div>'
        + '<p>' + SC.esc(c.body) + '</p>'
        + (c.action ? '<button type="button" class="na-btn sc-small">' + SC.esc(c.action.label) + '</button>' : '');
      li.querySelector('.sc-x').addEventListener('click', () => {
        try { sessionStorage.setItem('scHidden', JSON.stringify(hiddenCards().concat(c.kind))); } catch (e) { /* 저장 못 해도 숨김 */ }
        report('BRIEF_HIDE', 'OK');
        setNow({ card: null });
      });
      const go = li.querySelector('.na-btn');
      if (go) go.addEventListener('click', () => { report('BRIEF_OPEN', 'OK'); runFeature(c.action.feature); });
      ul.appendChild(li);
    }
    setNow({ card: c });
  }

  // 내 시험: 원장님이 배정한 시험(TestPrep 세트·디지털 모의고사)과 최근 제출 기록. 풀기는 기존 학생 앱 시험 화면을 연다.
  let examsLoad = 0;
  async function loadExams() {
    const turn = ++examsLoad; // 겹쳐 부르면 마지막 응답만 그린다(같은 시험이 두 번 보이지 않게).
    const ul = $('scExams'), state = $('scExamState');
    ul.replaceChildren();
    $('scExamsBox').hidden = true;
    state.textContent = '배정된 시험을 확인하고 있어요.';
    state.hidden = false;
    let me;
    try {
      const res = await fetch('/api/naesintest/app/me', { credentials: 'same-origin', cache: 'no-store' });
      if (turn !== examsLoad) return;
      if (res.status === 401) { state.textContent = SC.LOGIN_LOST; return; }
      if (!res.ok) throw new Error();
      me = await res.json();
      if (turn !== examsLoad) return;
    } catch (e) {
      if (turn !== examsLoad) return;
      state.textContent = '시험 목록을 불러오지 못했어요. ';
      addButton(state, '다시 불러오기', loadExams);
      return;
    }
    const next = SC.nowExam(me, today());
    if (next) {
      $('scNowExamKind').textContent = next.going ? '하던 것' : '오늘 할 일';
      $('scNowExamDue').textContent = next.due;
      $('scNowExamMeta').textContent = next.meta;
      $('scNowExamBar').hidden = !next.percent;
      $('scNowExamBar').firstElementChild.style.width = next.percent + '%';
      $('scNowExam').textContent = next.title;
      $('scNowExamGo').textContent = next.action.label;
      $('scNowExamGo').onclick = () => openExam(next.action);
    }
    setNow({ exam: next });
    let sheets = [];
    try { // 자료 목록을 못 읽어도 시험 목록은 그대로 보인다
      const res = await fetch('/api/naesintest/app/packs', { credentials: 'same-origin', cache: 'no-store' });
      if (res.ok) sheets = await res.json();
    } catch (e) { /* 자료 단추만 빠진다 */ }
    if (turn !== examsLoad) return;
    state.textContent = '아직 배정된 시험이 없어요.';
    SC.examRows(me).forEach(row => {
      const li = document.createElement('li');
      li.className = 'na-card sc-card';
      li.innerHTML = '<b>' + SC.esc(row.title) + '</b><p>' + SC.esc(row.meta) + '</p>';
      if (row.action.kind === 'none') li.insertAdjacentHTML('beforeend', '<p class="sc-tip">' + SC.esc(row.action.label) + '</p>');
      else addButton(li, row.action.label, () => openExam(row.action));
      sheets.filter(s => s.examCode === row.examCode).forEach(s =>
        SC.sheetButtons(s).forEach(b => addButton(li, b.label, () => openSheet(b.url, s), true)));
      ul.appendChild(li);
    });
    SC.resultRows(me).forEach(row => {
      const li = document.createElement('li');
      li.className = 'na-card sc-card';
      li.innerHTML = '<b>' + SC.esc(row.title) + '</b><p>' + SC.esc(row.meta) + '</p>';
      addButton(li, '틀린 문제 코디에게 묻기', () => ask('ASK_TYPED', row.ask));
      addButton(li, '해설 보기', () => { location.href = row.reviewUrl; }, true);
      ul.appendChild(li);
    });
    $('scExamsBox').hidden = !ul.children.length;
    state.hidden = !!ul.children.length;
  }

  async function openExam(action) {
    if (action.url) { location.href = action.url; return; }
    try {
      const res = await fetch('/api/naesintest/app/attempts', Object.assign({ credentials: 'same-origin' },
        json('POST', action.assignmentId ? { assignmentId: Number(action.assignmentId) } : { examCode: action.examCode })));
      const body = await res.json().catch(() => ({}));
      if (!res.ok) { status(body.message || SC.failureText(res.status)); return; }
      report('EXAM_APP', 'OK');
      location.href = SC.runUrl(body.kind || action.examKind, body.attemptId);
    } catch (e) { status(SC.failureText(0)); }
  }

  function runFeature(feature) {
    if (feature === 'PHOTO_SOLVE') { $('scPhoto').click(); return; }
    if (feature === 'WRONG_NOTE_OPEN') { openWrongNotes(); return; }
    if (feature === 'CHIP_EXAM_DAYS') { examDays(); return; }
    if (feature === 'HOMEWORK_DONE') { showTab('home'); $('scHomeworkDone').click(); return; }
    if (feature === 'ATTENDANCE') { openView('home'); now.at = 0; setNow({ asked: true }); return; }
    ask(feature);
  }

  function openView(name) { showTab(name); window.scrollTo(0, 0); }

  function examDays() {
    const text = SC.examDaysText(home.callName, home.daysLeft, home.examTitle);
    if (text) {
      addLog('me', '시험까지 며칠?');
      addLog('codi', text);
      report('CHIP_EXAM_DAYS', 'OK');
    } else {
      showTab('study');
      $('scExamForm').hidden = false;
      $('scExamDate').focus();
    }
  }

  function renderSteps() {
    const ol = $('scSteps');
    ol.innerHTML = '';
    let done = [];
    try { done = JSON.parse(localStorage.getItem('scPhoneDone') || '[]'); } catch (e) { done = []; }
    SC.PHONE_STEPS.forEach(step => {
      const li = document.createElement('li');
      li.className = done.includes(step.id) ? 'is-done' : '';
      li.innerHTML = '<b>' + SC.esc(step.title) + '</b><p>' + SC.esc(step.text) + '</p>'
        + '<div class="sc-row"><button type="button" class="na-btn sc-small">열기</button>'
        + '<button type="button" class="na-link">다 했어</button></div>';
      li.querySelector('.na-btn').addEventListener('click', () => openStep(step.id));
      li.querySelector('.na-link').addEventListener('click', () => {
        if (!done.includes(step.id)) done.push(step.id);
        try { localStorage.setItem('scPhoneDone', JSON.stringify(done)); } catch (e) { /* 표시만 */ }
        li.className = 'is-done';
        report(step.id, 'OK');
      });
      ol.appendChild(li);
    });
  }

  /** 비서 앱 8개: 누르면 공식 스토어의 그 앱 설치 화면이 열린다(이미 있으면 스토어에 「열기」가 보인다). 설치는 학생이 직접 한다. */
  function renderAssistants() {
    const apple = SC.isApple(SC.deviceAgent(navigator.userAgent, navigator.maxTouchPoints), navigator.maxTouchPoints);
    const ul = $('scAssistantList');
    SC.ASSISTANTS.forEach(app => {
      const li = document.createElement('li');
      li.innerHTML = '<a class="sc-assistant" target="_blank" rel="noopener"><b>' + SC.esc(app.name) + '</b><span>' + SC.esc(app.good) + '</span>'
        + (app.note ? '<small>' + SC.esc(app.note) + '</small>' : '') + '<em>설치하기</em></a>';
      const a = li.querySelector('a');
      a.href = SC.installUrl(app, apple);
      a.addEventListener('click', () => report('PHONE_ASSISTANT', 'OK'));
      ul.appendChild(li);
    });
  }

  let inviteKey = '';

  function installKind() {
    const standalone = navigator.standalone || window.matchMedia('(display-mode: standalone)').matches;
    return SC.installKind(SC.deviceAgent(navigator.userAgent, navigator.maxTouchPoints), !!standalone);
  }

  /** 바탕화면 아이콘 만들기: 들어오자마자 맨 위에 보인다. 브라우저 규칙상 마지막 「설치」는 학생이 누른다. */
  function showInstall() {
    const kind = installKind();
    $('scInstall').hidden = kind === 'installed' || kind === 'other' && !deferredInstall;
    $('scInstallText').textContent = SC.installText(kind, !!deferredInstall);
    $('scInstallBtn').hidden = !deferredInstall && !SC.outside(kind, location.href);
    $('scInstallBtn').textContent = kind === 'kakao' ? '크롬·사파리로 열기' : kind === 'naver-android' ? '크롬에서 열기' : '설치';
  }

  async function install() {
    const out = SC.outside(installKind(), inviteKey ? location.origin + '/s/' + inviteKey : location.href);
    if (out) { location.href = out; return; }
    if (!deferredInstall) return;
    const asked = deferredInstall;
    deferredInstall = null;
    asked.prompt();
    await asked.userChoice.catch(() => null);
    showInstall();
  }

  /** 브라우저마다 로그인이 따로라, 어느 브라우저에서 만든 아이콘이든 코드 없이 들어가지게 아이콘이 학생 링크로 열리게 설치 정보를 바꾼다. */
  function linkAppleIcon() {
    let key = SC.inviteKey(location.hash);
    try {
      if (key) sessionStorage.setItem('scInviteKey', key); else key = SC.inviteKey('#i=' + sessionStorage.getItem('scInviteKey'));
    } catch (e) { /* 저장이 막혀도 이번 화면에서는 쓴다 */ }
    if (SC.inviteKey(location.hash)) window.history.replaceState(null, '', location.pathname + location.search);
    inviteKey = key;
    if (key) document.querySelector('link[rel="manifest"]').href = `/s/${key}.webmanifest`;
  }

  async function openStep(id) {
    if (id === 'PHONE_HOME' && deferredInstall) { install(); return; }
    if (id === 'PHONE_NOTIFY' && 'Notification' in window) { if (!$('scPushBtn').dataset.on) await togglePush(); return; }
    if (id === 'PHONE_FOCUS' && /Android/i.test(SC.deviceAgent(navigator.userAgent, navigator.maxTouchPoints))) {
      location.href = 'intent:#Intent;action=android.settings.ZEN_MODE_SETTINGS;end';
      return;
    }
    if (id === 'PHONE_CALENDAR') {
      const file = SC.ics(home.examTitle, home.examDate);
      if (!file) { showTab('study'); $('scExamForm').hidden = false; status('시험 날짜를 먼저 저장해 줘.'); return; }
      const a = document.createElement('a');
      a.href = URL.createObjectURL(new Blob([file], { type: 'text/calendar' }));
      a.download = 'exam.ics';
      a.click();
      return;
    }
    if (id === 'PHONE_ASSISTANT') {
      showTab('chief');
      $('scAssistants').scrollIntoView({ block: 'start' });
      return;
    }
    status('위 안내대로 휴대폰 설정에서 해 줘.');
  }

  function renderMake() {
    $('scIdeaNotice').textContent = home.ideaNotice || '';
    $('scNick').value = home.nickname || '';
    $('scCredit').checked = !!home.creditOk;
    $('scBeta').checked = !!home.betaOk;
    $('scPromo').checked = !!home.promoOk;
    const votes = $('scVotes');
    votes.innerHTML = '';
    (home.candidates || []).forEach(c => {
      const li = document.createElement('li');
      li.innerHTML = '<span>' + c.priority + '. ' + SC.esc(c.title) + '</span><button type="button" class="na-btn is-line sc-small">한 표</button>';
      li.querySelector('button').addEventListener('click', async e => {
        try { await call('/votes', json('POST', { candidateKey: c.key })); e.target.textContent = '투표함'; e.target.disabled = true; }
        catch (err) { status(err.message); }
      });
      votes.appendChild(li);
    });
    if (!votes.children.length) votes.innerHTML = '<li class="sc-empty">이번 주 후보는 쓰는 기록이 쌓이면 생겨.</li>';
  }

  async function loadMine() {
    try {
      const list = await call('/contributions');
      $('scMine').innerHTML = list.length ? list.map(m => '<li>' + SC.esc(m.summary) + ' · '
        + (m.status === 'REFLECTED' ? '반영됨 ' + SC.esc(m.reflectedOn || '') + (m.releaseRef ? ' (' + SC.esc(m.releaseRef) + ')' : '')
          : m.adopted ? '채택됨' : m.status === 'DECLINED' ? '보류' : '검토 중') + '</li>').join('')
        : '<li class="sc-empty">아직 없어. 첫 제안을 보내 줘!</li>';
    } catch (e) { /* 목록만 못 보임 */ }
  }

  /** 선생님이 문제를 보낸 학생에게만 「코디와 연습」을 보인다. */
  async function showPractice() {
    try {
      const res = await fetch('/api/naesintest/app/practice', { credentials: 'same-origin' });
      $('scPractice').hidden = !res.ok;
      const next = res.ok ? SC.nowPractice(await res.json()) : null;
      if (next) {
        $('scNowPractice').textContent = next.title;
        $('scNowPracticeMeta').textContent = next.unit + ' · 선생님이 보낸 연습';
        $('scNowPracticeGo').textContent = next.state === 'ING' ? '이어서 풀기' : next.due > 0 ? '다시 풀어 보기' : '시작하기';
        $('scNowPracticeGo').href = '/naesintest/app/practice?topic=' + encodeURIComponent(next.id);
      }
      setNow({ practice: next });
    } catch (e) { /* 연결이 안 되면 숨긴 채로 둔다 */ }
  }

  function render() {
    document.body.classList.toggle('is-connected', !!home.connected);
    $('scConnected').hidden = !home.connected;
    $('scConnectedName').textContent = home.connected || '';
    document.body.classList.toggle('is-member', alone()); // 회원 학생에게는 학원 기록이 있어야 하는 칸을 보이지 않는다
    MemberApp.show(home.member);
    $('scHello').textContent = home.callName + '의 공부 비서';
    $('scUsageNotice').textContent = home.usageNotice || '';
    $('scFootNotice').textContent = home.usageNotice || '';
    $('scConsent').hidden = home.consented;
    $('scHome').hidden = !home.consented;
    if (!home.consented) return;
    renderCards(home.cards);
    // 방학에는 「수행평가 도와줘」 버튼만 숨긴다(서버 기능은 그대로). 설정: buildit.student-codi.performance-chip
    const performance = document.querySelector('[data-feature="CHIP_PERFORMANCE"]');
    if (performance) performance.hidden = home.performanceChip !== true;
    // 원장이 학생별로 끈 기능은 화면에서 숨긴다(서버도 막는다).
    const wrong = $('scWrongNote');
    if (wrong) wrong.hidden = !SC.featureOn(home, 'STUDY');
    $('scAcademyUrl').hidden = !home.academyUrl;
    if (home.academyUrl) $('scAcademyUrl').href = home.academyUrl;
    now.exams = loadExams();
    now.drills = showPractice();
    askFromLink();
    showLimit(home.usedToday, home.dailyLimit, home.todayLeftPct);
    $('scExamTitle').value = home.examTitle || '';
    $('scExamDate').value = home.examDate || '';
    renderGuide();
    renderSteps();
    renderMake();
    receive();
    Object.entries(home.credits || {}).forEach(([feature, text]) => {
      const chip = document.querySelector('[data-feature="' + feature + '"]');
      if (chip && !chip.querySelector('.sc-credit')) chip.insertAdjacentHTML('beforeend', '<small class="sc-credit">' + SC.esc(text) + '</small>');
    });
  }

  // 해설 화면에서 「이 문제 코디에게 묻기」로 왔으면 그 문항을 한 번만 묻고, 새로 고침에 다시 묻지 않게 주소에서 지운다.
  function askFromLink() {
    const item = SC.itemAsk(location.search);
    if (!item) return;
    window.history.replaceState(null, '', location.pathname);
    ask('ASK_TYPED', item.text, null, item.shown);
  }

  /** 새 버전 확인: 앱을 다시 볼 때와 15분마다 이 페이지를 다시 읽어 스크립트 버전을 비교한다. 바뀌면 업데이트 버튼. */
  const myScript = document.querySelector('script[src*="student_codi.js"]');
  const myVersion = SC.assetVersion(myScript && myScript.getAttribute('src'));
  let lastVersionCheck = 0;
  async function checkUpdate() {
    if (!myVersion || Date.now() - lastVersionCheck < 60000) return;
    lastVersionCheck = Date.now();
    try {
      const res = await fetch(location.pathname, { credentials: 'same-origin', cache: 'no-store' });
      if (!res.ok) return;
      if (SC.hasNewVersion(myVersion, SC.assetVersion(await res.text()))) $('scUpdate').hidden = false;
    } catch (e) { /* 연결이 없으면 다음에 다시 */ }
  }
  if ($('scUpdate')) {
    $('scUpdate').addEventListener('click', () => location.reload());
    document.addEventListener('visibilitychange', () => { if (document.visibilityState === 'visible') { checkUpdate(); loadAttendance(); loadLetters(); } });
    setInterval(checkUpdate, 15 * 60 * 1000);
    setInterval(() => { if (document.visibilityState === 'visible') loadLetters(); }, 20000); // 켜 둔 채로도 선생님 글이 뜨게(원장용 앱과 같은 간격)
  }

  /** 받은 첫 화면 정보(home)로 화면 전체를 그린다. 처음 동의한 직후에도 같은 길로 모든 탭을 채운다. */
  /** 알림을 쓸 수 있는 휴대폰에만 보인다(아이폰은 홈 화면 아이콘으로 연 앱만). */
  async function showPush() {
    if (!('serviceWorker' in navigator) || !('PushManager' in window) || !('Notification' in window)) return;
    $('scPush').hidden = false;
    const reg = await navigator.serviceWorker.getRegistration();
    const sub = Notification.permission === 'granted' && reg && await reg.pushManager.getSubscription();
    // 형제가 같이 쓰는 휴대폰: 지금 로그인한 학생이 켠 알림일 때만 켜진 것으로 본다.
    const on = sub && (await call('/push/message', json('POST', { endpoint: sub.endpoint }))).mine;
    $('scPushBtn').textContent = on ? '숙제 알림 끄기' : '🔔 숙제 알림 켜기';
    $('scPushBtn').dataset.on = on ? '1' : '';
  }

  async function turnOnPush() {
    const reg = await navigator.serviceWorker.ready;
    const had = await reg.pushManager.getSubscription();
    const sub = had || await reg.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: SC.keyBytes((await call('/push/key')).key) });
    try { await call('/push', json('POST', { endpoint: sub.endpoint })); }
    catch (e) { if (!had) await sub.unsubscribe(); throw e; }
  }

  /**
   * 학생이 따로 켜지 않아도 알림이 켜지게 한다. 휴대폰의 「허용」은 사람이 한 번 눌러야 하므로 등원·하원·공부 정리를 누를 때 묻는다(askPush).
   * 학생이 스스로 껐거나(scPushOff), 이 휴대폰에서 이미 다른 학생이 켠 알림은 건드리지 않는다.
   */
  async function autoPush() {
    try {
      if ($('scPush').hidden || localStorage.getItem('scPushOff')) return;
      if (Notification.permission !== 'granted') return;
      const reg = await navigator.serviceWorker.getRegistration();
      if (!reg || await reg.pushManager.getSubscription()) return;
      await turnOnPush();
      await showPush();
    } catch (e) { /* 알림이 안 켜져도 하던 일은 그대로 한다. 버튼으로 다시 켤 수 있다 */ }
  }

  /** 허용 창에 답할 때까지만(길어도 15초) 기다리고, 등록은 뒤에서 한다 — 알림 때문에 등원·공부 정리가 막히지 않게. */
  async function askPush() {
    if ($('scPush').hidden || localStorage.getItem('scPushOff')) return;
    if (Notification.permission === 'default') {
      status('숙제가 나오면 알려 줄게. 「허용」을 눌러 줘.');
      try { await Promise.race([Notification.requestPermission(), new Promise(done => setTimeout(done, 15000))]); }
      catch (e) { /* 묻지 못하는 휴대폰 */ }
      status('');
    }
    autoPush();
  }

  async function togglePush() {
    const button = $('scPushBtn');
    button.disabled = true;
    status('');
    try {
      if (!button.dataset.on && await Notification.requestPermission() !== 'granted') {
        throw new Error('휴대폰 설정에서 코디 알림을 허용한 뒤 다시 눌러 줘.');
      }
      if (button.dataset.on) {
        const sub = await (await navigator.serviceWorker.ready).pushManager.getSubscription();
        if (sub) { await call('/push', json('DELETE', { endpoint: sub.endpoint })); await sub.unsubscribe(); }
        localStorage.setItem('scPushOff', '1');
      } else {
        await turnOnPush();
        localStorage.removeItem('scPushOff');
      }
    } catch (e) { status(e.message); }
    finally { button.disabled = false; showPush().catch(() => {}); }
  }

  /** 내 거울: 공부 탭 카드와 홈의 「다시 볼 유형」. 못 읽으면 카드 없이 다른 화면은 그대로 쓴다. */
  function loadMirror() {
    StudentMirror.load({
      price: home.member ? 100 : 0,
      gradeName: SC.gradeName(home.grade),
      show: () => openView('mirror'),
      practice: SC.featureOn(home, 'STUDY') ? type => ask('SIMILAR_PRACTICE', type, null, null, []) : null,
      onData: StudentDiagnosis.useMirror,
      onDue: due => { $('scNowMirror').textContent = due.length ? StudentMirror.dueText(due) : ''; setNow({ mirror: due.length > 0 }); }
    }).catch(() => { /* 다음에 열 때 다시 읽는다 */ });
  }

  /** 진학 진단: 고등학생에게만 카드를 권한다(중학생은 더보기에서 열 수 있다). 계산은 기기에서 한다. */
  function loadDiagnosis() {
    const on = SC.featureOn(home, 'ADMISSIONS'), gradeName = SC.gradeName(home.grade);
    $('scTabDiagnosis').hidden = !on;
    if (!on) return;
    StudentDiagnosis.load({
      owner: home.callName, gradeName, price: home.member ? 100 : 0, suggest: !/^중/.test(gradeName),
      show: () => openView('diagnosis'),
      practice: SC.featureOn(home, 'STUDY') ? type => ask('SIMILAR_PRACTICE', type, null, null, []) : null
    });
  }

  /** 채점·확인 시험. 종이 QR(?sheet=쪽)로 왔으면 로그인한 뒤 그 쪽 채점을 바로 연다. */
  function loadSheets() {
    const study = SC.featureOn(home, 'STUDY');
    let link = StudentSheets.fromLink(location.search);
    try { link = link || sessionStorage.getItem('scSheet') || ''; sessionStorage.removeItem('scSheet'); } catch (e) { /* 주소에 있는 것만 쓴다 */ }
    if (StudentSheets.fromLink(location.search)) window.history.replaceState(null, '', location.pathname);
    StudentSheets.load({
      owner: home.callName, price: home.member ? 100 : 0, call, json, status, link,
      show: () => openView('sheets'),
      practice: study ? s => ask('SIMILAR_PRACTICE', StudentMirror.practiceType(s, SC.gradeName(home.grade)), null, null, []) : null,
      grades: StudentDiagnosis.useSheets,
      college: SC.featureOn(home, 'ADMISSIONS') ? () => openView('diagnosis') : null
    }).catch(() => { /* 다음에 열 때 다시 읽는다 */ });
  }

  async function loadRecords() {
    try {
      const book = await call('/records');
      const el = (tag, text) => { const n = document.createElement(tag); n.textContent = text || ''; return n; };
      const graded = book.gradings || [], attended = book.attendance || [];
      $('scRecordsNone').hidden = !!(graded.length || attended.length);
      $('scTalkBox').hidden = $('scGradingBox').hidden = !graded.length;
      $('scAttendBox').hidden = !attended.length;
      if (graded.length) $('scTalkWhen').textContent = '최근 채점: ' + SC.gradingLine(graded[0]);
      $('scGradingList').replaceChildren(...graded.map(g => {
        const box = el('details'), items = el('ul');
        box.className = 'sc-graded';
        items.append(...(g.wrong || []).map(w => {
          const li = el('li');
          li.append(el('b', [w.no, w.topic].filter(Boolean).join(' · ')), el('p', w.reason));
          return li;
        }));
        box.append(el('summary', SC.gradingLine(g)), el('p', g.material), (g.wrong || []).length ? items : el('p', g.total != null && g.correct === g.total ? '모두 맞았어!' : '틀린 문항 기록이 없어. 선생님께 물어봐 줘.'));
        return box;
      }));
      $('scAttendList').replaceChildren(...attended.map(a => el('li', [a.date, a.label, a.time].filter(Boolean).join(' '))));
    } catch (e) { /* 기록은 다음에 */ }
  }

  async function talkGrading() {
    const button = $('scTalk'), label = button.textContent;
    button.disabled = true; button.textContent = '채점한 것 보는 중…';
    status('');
    try {
      $('scTalkText').textContent = (await call('/records/coach', { method: 'POST' })).text;
      $('scTalkResult').hidden = false;
      $('scTalkVoice').hidden = !('speechSynthesis' in window);
    } catch (e) { status(e.message, talkGrading); }
    finally { button.disabled = false; button.textContent = label; }
  }

  /** 읽는 중에 다시 누르면 멈춘다. */
  function speakGrading() {
    if (speechSynthesis.speaking) { speechSynthesis.cancel(); return; }
    const say = new SpeechSynthesisUtterance($('scTalkText').textContent);
    say.lang = 'ko-KR';
    speechSynthesis.speak(say);
  }

  let logId = null;

  function showLog(item, message) {
    logId = item.id;
    $('scDayLogDone').textContent = message;
    $('scDayLogLearned').value = item.learned || '';
    $('scDayLogHomework').value = item.homework || '';
    $('scDayLogResult').hidden = false;
  }

  async function loadLogs() {
    try {
      const items = (await call('/study-log')).items || [];
      $('scDayLogPast').hidden = !items.length;
      setNow({ logged: items.some(item => item.date === today()) });
      $('scDayLogList').replaceChildren(...items.map(item => {
        const li = document.createElement('li');
        li.textContent = SC.logLine(item);
        return li;
      }));
    } catch (e) { /* 지난 기록은 다음에 */ }
  }

  async function sendLog() {
    const text = $('scDayLogText').value.trim();
    const files = Array.from($('scDayLogPhotos').files || []);
    if (!text && !files.length) { status('오늘 공부한 것을 찍거나 말해 줘.'); return; }
    if (files.length > 5) { status('사진은 한 번에 5장까지 보낼 수 있어.'); return; }
    const body = new FormData();
    if (text) body.append('text', text);
    files.forEach(f => body.append('photos', f));
    const send = $('scDayLogSend');
    const locked = [send, $('scDayLogText'), $('scDayLogPhotos'), $('scDayLogMic'), $('scDayLogFix')];
    locked.forEach(x => { x.disabled = true; }); send.textContent = '정리하는 중…';
    status('');
    try {
      await askPush();
      showLog(await call('/study-log', { method: 'POST', body }), '정리해서 저장했어! 틀린 곳이 있으면 고쳐 줘.');
      $('scDayLogText').value = ''; $('scDayLogPhotos').value = ''; showThumbs('scDayLogPhotos', 'scDayLogThumbs');
      loadLogs();
    } catch (e) { status(e.message, sendLog); }
    finally { locked.forEach(x => { x.disabled = false; }); send.textContent = '정리해 줘'; }
  }

  async function fixLog() {
    try {
      showLog(await call('/study-log/' + logId, json('PUT', { learned: $('scDayLogLearned').value, homework: $('scDayLogHomework').value })), '고쳐서 저장했어!');
      loadLogs();
    } catch (e) { status(e.message); }
  }

  /** 선생님과 이야기: 앱을 열거나 돌아올 때 새로 읽는다. */
  const saved = (key, value) => {
    try { if (value === undefined) return localStorage.getItem(key); localStorage.setItem(key, value); } catch (e) { /* 저장소가 막힌 브라우저 */ }
    return value === undefined ? null : value;
  };
  const today = () => new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Seoul' });
  // 홈 대화창 하나에 코디 답과 오늘 선생님과 나눈 글을 함께 보인다. 아직 확인하지 않은 글은 위 카드에만 둔다.
  let letters = [];
  const inChat = new Map();
  function showInChat() {
    const show = SC.chatLetters(letters, today(), now.letter && now.letter.id);
    inChat.forEach((li, id) => { if (!show.some(m => m.id === id)) { li.remove(); inChat.delete(id); } });
    show.filter(m => !inChat.has(m.id)).forEach(m => {
      const li = addLog(m.mine ? 'me' : 'codi', m.body, true);
      li.append(Object.assign(document.createElement('small'), { className: 'sc-letter-meta', textContent: m.mine ? '선생님께 보냄' : m.codi ? '코디 · 선생님도 봐요' : '선생님' }));
      inChat.set(m.id, li);
    });
  }
  function drawLetters(list) {
    SC.drawLetters($('scLetterLog'), list, id => call('/messages/' + id, { method: 'DELETE' }).then(drawLetters).catch(e => status(e.message)));
    const fresh = SC.newLetter(list, saved('scSeen' + (home.noteKey || '')));
    $('scLetterNew').textContent = fresh ? fresh.body : '';
    letters = list;
    setNow({ letter: fresh });
    showInChat();
  }
  function seenLetter() {
    if (!now.letter) return;
    saved('scSeen' + (home.noteKey || ''), String(now.letter.id));
    setNow({ letter: null });
    showInChat();
  }
  function loadLetters() {
    if (!home || !home.consented || alone()) return null;
    return Promise.all([
      call('/messages').then(drawLetters).catch(() => { /* 다음에 다시 읽는다 */ }),
      call('/messages/homework').then(showHomework).catch(() => { /* 다음에 다시 읽는다 */ })
    ]);
  }
  const LETTER_HINT = '학원 선생님이 봐. 글은 학원에 보관돼';
  const sendLetter = body => call('/messages', json('POST', { body })).then(drawLetters);

  /** 선생님 글에 「답하기」를 누른 동안: 다음 글 하나는 묻지 않고 바로 선생님께 간다. */
  let toTeacher = false;
  function answering(on) {
    toTeacher = on;
    $('scText').placeholder = on ? '선생님께 답하기' : '적거나 말해 봐';
    $('scToTeacher').hidden = !on;
    $('scCompHint').hidden = on;
  }
  async function answerTeacher(text) {
    answering(false);
    try { await sendLetter(text); status(''); }
    catch (e) { $('scText').value = text; answering(true); status(e.message); }
  }

  /** 선생님께 하는 말 같으면 보낼지 먼저 고르게 한다. 고르기 전에는 어디에도 보내지 않는다. */
  function offerTeacher(text, feature) {
    const mine = addLog('me', text), box = addLog('codi', '선생님께 보낼까? 글은 학원에 보관돼.'), row = document.createElement('div');
    row.className = 'sc-row';
    addButton(row, '선생님께 보내기', async () => {
      row.querySelectorAll('button').forEach(b => { b.disabled = true; });
      try { await sendLetter(text); mine.remove(); box.remove(); status(''); }
      catch (e) { status(e.message); row.querySelectorAll('button').forEach(b => { b.disabled = false; }); }
    });
    addButton(row, '코디에게 묻기', () => { mine.remove(); box.remove(); ask(feature, text); }, true);
    box.appendChild(row);
    box.scrollIntoView({ block: 'nearest' });
  }

  // 「하는 중」은 오늘 하루만 접어 둔다. 내일이면 다시 묻는다.
  const doingKey = h => [today(), h.date, h.text].join('|');
  function showHomework(h) {
    $('scHomeworkText').textContent = h.text || '';
    $('scHomeworkWhen').textContent = SC.homeworkWhen(h.date, today());
    $('scHomeworkState').textContent = h.text && h.state ? '숙제 ' + h.text + ' · ' + SC.homeworkState(h.state) : '';
    setNow({ homework: h.text && !h.state && saved('scDoing') !== doingKey(h) ? h : null });
  }

  /** 앱을 켜 둔 채 날이 바뀌어도 오늘 것만 보이게, 화면에 돌아올 때마다 다시 읽는다. */
  function loadAttendance() {
    return home && home.consented && !alone() ? call('/attendance').then(showAttendance).catch(() => { /* 다음에 다시 읽는다 */ }) : null;
  }

  function showAttendance(day) {
    $('scNowDone').textContent = SC.attendanceText(day);
    document.querySelectorAll('[data-attendance]').forEach(b => {
      b.disabled = false;
      b.hidden = (b.dataset.attendance === 'CHECK_IN') === !!day.checkIn;
    });
    setNow({ classDay: day.classDay, checkIn: day.checkIn, checkOut: day.checkOut, asked: false });
  }

  async function markAttendance(button) {
    const label = button.textContent;
    button.disabled = true;
    await askPush();
    if (!window.confirm('지금 「' + label + '」으로 표시할까?')) { button.disabled = false; return; }
    try { showAttendance(await call('/attendance', json('POST', { eventType: button.dataset.attendance }))); }
    catch (e) { button.disabled = false; status(e.message); }
  }

  function showHome() {
    render();
    showWrongCount();
    if (!home.consented) return;
    Promise.all(alone() ? [now.exams, now.drills] : [loadAttendance(), loadLetters(), loadLogs(), now.exams, now.drills]).then(() => { now.ready = true; renderNow(); });
    now.member = alone();
    if (home.member) MemberApp.loadOrders(order => setNow({ order })).catch(() => { /* 의뢰 칸을 열면 다시 읽는다 */ });
    if (!alone()) loadRecords();
    loadDiagnosis();
    loadMirror();
    loadSheets();
    if (!alone()) showPush().then(autoPush).catch(() => {});
    if (SC.featureOn(home, 'ADMISSIONS')) loadNews();
    $('scMaterials').hidden = !SC.featureOn(home, 'MATERIALS');
    $('scCoach').hidden = !SC.featureOn(home, 'COACH');
    // 원장이 끈 기능의 탭은 숨긴다. 앱은 늘 홈에서 연다.
    $('scTabAdmissions').hidden = !SC.featureOn(home, 'ADMISSIONS');
    $('scTabAcademy').hidden = $('scMaterials').hidden && $('scCoach').hidden;
    const from = document.querySelector('.sc-tile[data-go="' + $('scHome').dataset.on + '"]');
    if (from && from.hidden) showTab('home');
    if (!$('scMaterials').hidden) loadMaterials();
    report('HOME', 'OK');
  }

  async function load() {
    try {
      const mine = await call('/home');
      if (mine.member && !(await MemberApp.sameMember(mine.member))) { MemberApp.enter(load); return; }
      if (mine.moved) { await call('/academy', { method: 'POST' }); return load(); } // 원장님이 받은 뒤 처음 연 때: 학원 자리로 옮겨 탄다
      home = mine;
      showHome();
    } catch (e) {
      if (e.status === 401) {
        // 로그인이 풀린 재원생에게는 전처럼 받은 링크를 안내한다.
        if (await MemberApp.enter(load)) { $('smAcademy').hidden = false; $('smAcademy').textContent = 'F2R 학원 학생은 ' + SC.LOGIN_LOST; SC.googleOutside(document, window, installKind()); }
        return;
      }
      status(e.message, load);
    }
  }

  /** 예전에 나눠 준 QR(#code=…)로 열면 그대로 들어가게 한다. */
  async function loginByCode(raw) {
    const code = SC.loginCode(raw);
    if (!code) { $('scStatusText').textContent = '코드는 8글자야(예: AB12-CD34).'; return; }
    try {
      const res = await fetch('/api/naesintest/app/login', Object.assign({ credentials: 'same-origin' }, json('POST', { code })));
      if (!res.ok) { $('scStatusText').textContent = SC.LOGIN_LOST; return; }
      try { sessionStorage.removeItem('scInviteKey'); } catch (e) { /* 다른 학생 링크로 아이콘이 만들어지지 않게 지운다 */ }
      inviteKey = '';
      status('');
      await load();
    } catch (e) { $('scStatusText').textContent = SC.failureText(0); }
  }

  async function boot() {
    const code = /^#code=/.test(location.hash) ? location.hash : '';
    wire();
    // 로그인하러 다른 화면에 다녀와도 채점할 쪽을 잊지 않는다.
    const sheet = StudentSheets.fromLink(location.search);
    if (sheet) try { sessionStorage.setItem('scSheet', sheet); } catch (e) { /* 주소에 남아 있으면 된다 */ }
    if (code) window.history.replaceState(null, '', location.pathname + location.search); // 코드를 주소창에 남기지 않는다
    await load();
    if (code) await loginByCode(code);
  }

  function wire() {
    document.querySelectorAll('[data-go]').forEach(b => b.addEventListener('click', () => openView(b.dataset.go)));
    $('scDisconnect').addEventListener('click', async () => {
      if (!window.confirm(home.connected + ' 연결을 끊을까?')) return;
      try { await call('/academy', { method: 'DELETE' }); location.reload(); } catch (e) { status(e.message); }
    });
    $('scNowNext').addEventListener('click', () => { now.at++; renderNow(); });
    $('scLetterSeen').addEventListener('click', seenLetter);
    $('scToTeacher').addEventListener('click', () => { answering(false); $('scText').focus(); });
    $('scLetterReply').addEventListener('click', () => {
      if (!now.letter) return;
      seenLetter(); answering(true); $('scText').focus();
    });
    // 코디 비서실장 칸: 이미 있는 기능을 그대로 부른다(보내기·저장은 학생이 직접).
    renderAssistants();
    $('scChiefHandoff').addEventListener('click', () => { showTab('home'); $('scHandoff').click(); });
    $('scChiefCompare').addEventListener('click', () => {
      showTab('study');
      $('scCompare').open = true;
      $('scCompare').scrollIntoView({ block: 'start' });
      $('scCompare').querySelector('summary').focus();
    });
    $('scChiefCalendar').addEventListener('click', () => openStep('PHONE_CALENDAR'));
    $('scMatForm').addEventListener('submit', ev => { ev.preventDefault(); sendMaterials(); });
    $('scMatPhotos').addEventListener('change', () => showThumbs('scMatPhotos', 'scMatThumbs'));
    $('scCoachPhoto').addEventListener('change', () => showThumbs('scCoachPhoto', 'scCoachThumbs'));
    document.querySelectorAll('textarea.sc-comp-text, #scIdeaText').forEach(t => t.addEventListener('input', () => autoGrow(t)));
    // 입시 질문 칸: 엔터로 보내고 Shift+엔터는 줄바꿈(Claude 앱과 같음). 한글 조합 중 엔터는 무시.
    $('scAdmText').addEventListener('keydown', ev => {
      if (ev.key === 'Enter' && !ev.shiftKey && !ev.isComposing) { ev.preventDefault(); $('scAdmForm').requestSubmit(); }
    });
    $('scCoachForm').addEventListener('submit', ev => {
      ev.preventDefault();
      const text = $('scCoachText').value.trim();
      const photo = ($('scCoachPhoto').files || [])[0] || null;
      if (!text && !photo) { status('과제를 쓰거나 사진을 골라 줘.'); return; }
      $('scCoachText').value = ''; $('scCoachPhoto').value = ''; showThumbs('scCoachPhoto', 'scCoachThumbs');
      ask('PERFORMANCE_COACH', text, photo, text || '📝 수행평가 사진');
    });
    $('scAdmForm').addEventListener('submit', ev => {
      ev.preventDefault();
      const text = $('scAdmText').value.trim();
      if (!text) return;
      $('scAdmText').value = '';
      askAdmissions(text);
    });
    $('scDayLogForm').addEventListener('submit', ev => { ev.preventDefault(); sendLog(); });
    $('scDayLogPhotos').addEventListener('change', () => showThumbs('scDayLogPhotos', 'scDayLogThumbs'));
    $('scDayLogFix').addEventListener('click', fixLog);
    $('scHomeworkDone').addEventListener('click', async e => {
      e.target.disabled = true;
      try {
        showHomework(await call('/messages/homework', { method: 'POST' })); drawLetters(await call('/messages')); status('');
        $('scNowDone').textContent = '선생님께 알렸어';
      } catch (err) { status(err.message); }
      finally { e.target.disabled = false; }
    });
    $('scHomeworkStuck').addEventListener('click', () => { runFeature('PHOTO_SOLVE'); stuckHomework = now.homework && now.homework.text; });
    $('scHomeworkDoing').addEventListener('click', async e => {
      const h = now.homework;
      if (!h) return;
      e.target.disabled = true;
      try { await sendLetter('숙제 하는 중이에요: ' + h.text); saved('scDoing', doingKey(h)); showHomework(h); $('scNowDone').textContent = '선생님께 알렸어'; status(''); }
      catch (err) { status(err.message); }
      finally { e.target.disabled = false; }
    });
    $('scLetterForm').addEventListener('submit', async e => {
      e.preventDefault();
      const body = $('scLetterText').value.trim(), button = e.target.querySelector('.sc-send');
      if (!body || button.disabled) return;
      button.disabled = true;
      try { await sendLetter(body); $('scLetterText').value = ''; status(''); }
      catch (err) { status(err.message); }
      finally { button.disabled = false; }
    });
    SC.codiButton($('scLetterCodi'), $('scLetterText'), $('scLetterLog'), async () => loadLetters(), t => { $('scLetterHint').textContent = t || LETTER_HINT; },
      { wait: '코디가 읽고 있어…', none: '지금은 코디가 답하지 못했어. 선생님께는 갔어' });
    try { $('scTeacherBack').hidden = !localStorage.getItem('scTeacher'); } catch (e) { /* 저장소가 막힌 브라우저 */ }
    $('scPushBtn').addEventListener('click', togglePush);
    $('scTalk').addEventListener('click', talkGrading);
    $('scTalkVoice').addEventListener('click', speakGrading);
    linkAppleIcon();
    document.querySelectorAll('[data-attendance]').forEach(b => b.addEventListener('click', () => markAttendance(b)));
    window.addEventListener('beforeinstallprompt', e => { e.preventDefault(); deferredInstall = e; showInstall(); });
    window.addEventListener('appinstalled', () => {
      deferredInstall = null;
      $('scInstallText').textContent = '아이콘을 만들었어! 이제 바탕화면의 「학원 코디」를 누르면 바로 들어와.';
      $('scInstallBtn').hidden = true;
    });
    $('scInstallBtn').addEventListener('click', install);
    showInstall();
    $('scRetry').addEventListener('click', () => { const again = lastAction; status(''); if (again) again(); });
    document.querySelectorAll('input[name="scAge"]').forEach(r => r.addEventListener('change', () => {
      $('scGuardianRow').hidden = r.value !== 'under14' || !r.checked;
    }));
    $('scConsentBtn').addEventListener('click', async () => {
      const age = document.querySelector('input[name="scAge"]:checked');
      const missing = SC.consentMissing(age && age.value, $('scGuardian').checked);
      if (missing) { status(missing); $('scStatus').scrollIntoView({ block: 'center' }); return; }
      try {
        home = await call('/consent', json('POST', { age14Plus: age.value === '14plus', guardianConfirmed: $('scGuardian').checked }));
        status('');
        showHome();
      } catch (e) { status(e.message); }
    });
    document.querySelectorAll('[data-feature]').forEach(b => b.addEventListener('click', () => runFeature(b.dataset.feature)));
    let photoOpened = 0;
    document.querySelectorAll('label[for="scPhoto"]').forEach(l => l.addEventListener('click', () => { photoOpened = Date.now(); }));
    $('scPhoto').addEventListener('change', e => {
      const file = e.target.files && e.target.files[0];
      e.target.value = '';
      const homework = stuckHomework;
      stuckHomework = null;
      if (file) ask('PHOTO_SOLVE', null, file, homework);
    });
    $('scPhoto').addEventListener('cancel', () => report('PHOTO_SOLVE', 'ABANDON', Date.now() - photoOpened));
    $('scAskForm').addEventListener('submit', e => {
      e.preventDefault();
      const text = $('scText').value.trim();
      if (!text) return;
      $('scText').value = '';
      const feature = $('scText').dataset.voice ? 'ASK_VOICE' : 'ASK_TYPED';
      delete $('scText').dataset.voice;
      if (toTeacher) answerTeacher(text); else if (!alone() && SC.forTeacher(text)) offerTeacher(text, feature); else ask(feature, text);
    });
    const mic = SC.mic(status, blob => call('/dictation', { method: 'POST', headers: { 'Content-Type': blob.type }, body: blob }));
    const listen = mic.listen;
    if (mic.usable) {
      $('scDayLogMic').hidden = false;
      $('scDayLogMic').addEventListener('click', () => listen($('scDayLogMic'), $('scDayLogText'), t => { $('scDayLogText').value = ($('scDayLogText').value + ' ' + t).trim(); }));
      $('scLetterMic').hidden = false;
      $('scLetterMic').addEventListener('click', () => listen($('scLetterMic'), $('scLetterText'), t => { $('scLetterText').value = ($('scLetterText').value + ' ' + t).trim(); }));
      $('scMic').hidden = false;
      $('scMic').addEventListener('click', () => listen($('scMic'), $('scText'), t => { $('scText').value = t; $('scText').dataset.voice = '1'; $('scAskForm').requestSubmit(); }));
    }
    $('scExamForm').addEventListener('submit', async e => {
      e.preventDefault();
      try {
        home = await call('/profile', json('PUT', profileBody({ examTitle: $('scExamTitle').value, examDate: $('scExamDate').value })));
        $('scExamForm').hidden = true;
        render();
        examDays();
      } catch (err) { status(err.message); }
    });
    $('scHandoff').addEventListener('click', async () => {
      try {
        const brief = await call('/handoff');
        $('scHandoffText').textContent = brief.text;
        $('scHandoffBox').hidden = false;
        $('scHandoffBox').scrollIntoView({ block: 'nearest' });
      } catch (e) { status(e.message, () => $('scHandoff').click()); }
    });
    $('scHandoffNo').addEventListener('click', () => { $('scHandoffBox').hidden = true; report('HANDOFF', 'ABANDON'); });
    $('scHandoffOk').addEventListener('click', async () => {
      const text = $('scHandoffText').textContent;
      try {
        if (navigator.share) await navigator.share({ text });
        else await navigator.clipboard.writeText(text);
        $('scHandoffBox').hidden = true;
        report('HANDOFF', 'OK');
        status(navigator.share ? '' : '복사했어. 비서 앱에 붙여 넣어 줘.');
      } catch (e) { report('HANDOFF', 'ABANDON'); }
    });
    document.querySelectorAll('[data-rating]').forEach(b => b.addEventListener('click', () => {
      pendingRating = Number(b.dataset.rating);
      document.querySelectorAll('[data-rating]').forEach(x => x.setAttribute('aria-pressed', String(x === b)));
    }));
    $('scIdeaForm').addEventListener('submit', async e => {
      e.preventDefault();
      try {
        await call('/ideas', json('POST', { kind: $('scIdeaKind').value, text: $('scIdeaText').value, rating: pendingRating }));
        $('scIdeaText').value = '';
        autoGrow($('scIdeaText'));
        pendingRating = null;
        status('고마워! 원장님이 보고 반영하면 「내가 한 기여」에 떠.');
        loadMine();
      } catch (err) { status(err.message); }
    });
    $('scMake').addEventListener('toggle', () => { if ($('scMake').open) loadMine(); });
    $('scSaveSettings').addEventListener('click', async () => {
      try { home = await call('/profile', json('PUT', profileBody({}))); render(); status('저장했어.'); }
      catch (e) { status(e.message); }
    });
    $('scDelete').addEventListener('click', async () => {
      if (!confirm('내 사용 기록과 제안을 지울까? 학원 통계 숫자와 이미 회의방에 올라간 의견은 남아.')) return;
      try { await call('/records', { method: 'DELETE' }); status('지웠어.'); loadMine(); } catch (e) { status(e.message); }
    });
    document.querySelectorAll('[data-feature-link]').forEach(a => a.addEventListener('click', () => report('EXAM_APP', 'OK')));
    $('scGuideClose').addEventListener('click', () => { guideSeen(true); $('scGuide').hidden = true; });
    $('scCompare').addEventListener('toggle', () => { if ($('scCompare').open) renderCompareSend(); });
    $('scCmpGo').addEventListener('click', compare);
    const canPaste = !!(navigator.clipboard && navigator.clipboard.readText);
    document.querySelectorAll('[data-paste]').forEach(b => {
      b.hidden = !canPaste;
      b.addEventListener('click', async () => {
        try { $(b.dataset.paste).value = await navigator.clipboard.readText(); }
        catch (e) { status('칸을 길게 눌러 붙여 넣어 줘.'); }
      });
    });
    ['scCmpA', 'scCmpB'].forEach(id => $(id).addEventListener('input', () => { if (!$(id).value.trim()) receive(); }));
    $('scInvite').addEventListener('toggle', () => { if ($('scInvite').open && !inviteLink) loadInvite(); });
    $('scInviteKakao').addEventListener('click', inviteKakao);
    $('scInviteShare').addEventListener('click', inviteShare);
    $('scInviteCopy').addEventListener('click', inviteCopy);
    const share = nativePlugin('CodiShare');
    if (share && share.addListener) share.addListener('incoming', receive);
    window.addEventListener('pageshow', receive);
  }

  function profileBody(over) {
    return Object.assign({
      nickname: $('scNick').value, creditOk: $('scCredit').checked, betaOk: $('scBeta').checked, promoOk: $('scPromo').checked,
      examTitle: home.examTitle, examDate: home.examDate
    }, over);
  }

  document.addEventListener('DOMContentLoaded', boot);
})();
