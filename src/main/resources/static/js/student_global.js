/* 학생 앱 「토플·SAT·토익」(/naesintest/app/global). 세트를 골라 바로 시작하고, 푼 세트는 결과를 다시 본다. */
(function () {
  'use strict';
  const API = '/api/naesintest/app';
  const NOTE = {
    PRACTICE: '쓰기와 말하기도 제출하면 예상 점수와 첨삭이 나와요. ETS 공식 점수가 아니라 공개된 채점표를 참고한 예상 점수예요.',
    SAT: '디지털 SAT 형식을 바탕으로 F2R이 만든 연습 세트예요. 점수는 College Board 공식 점수가 아니라 예상 점수예요. AP 에세이는 제출하면 채점과 첨삭이 나와요.',
    TOEIC: '토익 형식을 바탕으로 F2R이 만든 연습 세트예요. 점수는 ETS 공식 점수가 아니라 예상 점수예요.'
  };
  const SG = {
    esc: s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c])),
    /** 「TOEFL iBT Practice — Set 03 (…)」 → 「토플 3회」. */
    name(e) {
      const set = /SET(\d+)$/.exec(e.examCode);
      if (e.kind === 'PRACTICE') return set ? '토플 ' + Number(set[1]) + '회' : '토플 1회 (짧은 맛보기)';
      const toeic = /^TP-TOEIC-(FULL|RC)-(\d+)$/.exec(e.examCode);
      if (toeic) return (toeic[1] === 'FULL' ? '토익 실전 ' : '토익 읽기 ') + Number(toeic[2]) + '회';
      const full = /^TP-SAT-FULL-(\d+)$/.exec(e.examCode);
      if (full) return 'SAT 실전 ' + Number(full[1]) + '회';
      const ap = /^TP-AP-LANG-(\d+)$/.exec(e.examCode);
      if (ap) return 'AP 영어(언어와 작문) ' + Number(ap[1]) + '회';
      if (/PRAC-(\d+)$/.test(e.examCode)) return 'SAT 연습 ' + Number(RegExp.$1) + '회';
      if (/-KO-/.test(e.examCode)) return 'SAT 짧은 세트 (한국어)';
      const mini = /MINI-(\d+)$/.exec(e.examCode);
      return mini ? 'SAT 짧은 세트 ' + Number(mini[1]) : e.title;
    },
    isDrill: e => /^TP-TOEIC-DRILL-/.test(e.examCode),
    /** 토익은 가벼운 10문제 연습을 먼저, 긴 시험을 그 아래에 둔다. */
    order: list => list.filter(SG.isDrill).concat(list.filter(e => !SG.isDrill(e))),
    won: n => Number(n).toLocaleString('ko-KR') + '포인트',
    /** 포인트를 쓰기 전에 묻는 말. */
    ask(e, points) {
      return SG.name(e) + '는 ' + SG.won(e.price) + '예요.' + (points == null ? '' : ' 지금 ' + SG.won(points) + '가 있어요.')
        + '\n한 번 사면 다시 풀기와 결과 보기는 무료예요. 시작할까요?';
    },
    /** SAT은 시험 화면이 과목별 시간을 따로 재므로 전체 시간을 적지 않는다. */
    info(e) {
      return e.questionCount + '문항' + (e.kind !== 'SAT' ? ' · ' + Math.round(e.timeLimitSec / 60) + '분' : '')
        + (e.price ? ' · ' + SG.won(e.price) : '');
    },
    result(e) {
      if (e.state === 'IN_PROGRESS') return '푸는 중';
      if (e.state !== 'DONE') return '';
      if (e.kind !== 'PRACTICE') return SG.isDrill(e) && e.correct != null ? e.correct + '개 맞음' : e.score == null ? '풀었어요' : '예상 ' + e.score + '점';
      return e.band == null ? '풀었어요' : '예상 밴드 ' + e.band + ' / 6';
    },
    runUrl: (kind, id) => (kind === 'SAT' ? '/naesintest/app/sat-run' : '/naesintest/app/tp-run') + '?attempt=' + encodeURIComponent(id),
    row(e) {
      const again = e.state === 'DONE', label = again ? '다시 풀기' : e.state === 'IN_PROGRESS' ? '이어 풀기' : '시작';
      const result = SG.result(e);
      return '<li><div><b>' + SG.esc(SG.name(e)) + '</b><span>' + SG.esc(SG.info(e)) + '</span>'
        + (result ? '<span class="sg-score">' + SG.esc(result) + '</span>' : '') + '</div><div class="sg-acts">'
        + (again ? '<button type="button" data-review="' + SG.esc(e.attemptId) + '">결과</button>' : '')
        + '<button type="button"' + (again ? ' class="is-line"' : '') + ' data-start="' + SG.esc(e.examCode) + '" data-kind="' + SG.esc(e.kind) + '">' + label + '</button></div></li>';
    }
  };
  if (typeof module !== 'undefined' && module.exports) { module.exports = SG; return; }

  const $ = id => document.getElementById(id);
  let exams = [], wallet = {}, kind = { '#sat': 'SAT', '#toeic': 'TOEIC' }[location.hash] || 'PRACTICE';

  async function api(path, body) {
    const res = await fetch(API + path, Object.assign({ credentials: 'same-origin' },
      body ? { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) } : {}));
    if (res.status === 401) { location.href = '/student'; throw new Error('다시 들어와 주세요.'); }
    const data = await res.json().catch(() => ({}));
    if (!res.ok) throw Object.assign(new Error(data.message || '연결이 고르지 않아요. 잠시 뒤 다시 눌러 주세요.'), { status: res.status });
    return data;
  }

  function draw() {
    document.querySelectorAll('.sg-tabs button').forEach(b => b.setAttribute('aria-selected', String(b.dataset.kind === kind)));
    $('sgList').setAttribute('aria-labelledby', 'sgTab' + kind);
    $('sgList').innerHTML = SG.order(exams.filter(e => e.kind === kind || (kind === 'SAT' && e.kind === 'AP'))).map(SG.row).join('');
    $('sgNote').textContent = NOTE[kind];
  }

  document.querySelector('.sg-tabs').addEventListener('click', e => {
    const b = e.target.closest('button'); if (!b) return;
    kind = b.dataset.kind; history.replaceState(null, '', { SAT: '#sat', TOEIC: '#toeic' }[kind] || '#toefl'); draw();
  });
  $('sgList').addEventListener('click', async e => {
    const b = e.target.closest('button'); if (!b) return;
    if (b.dataset.review) { location.href = '/naesintest/app/tp-review?attempt=' + encodeURIComponent(b.dataset.review); return; }
    const exam = exams.find(x => x.examCode === b.dataset.start);
    const pays = exam.price && exam.state !== 'IN_PROGRESS';
    $('sgCharge').hidden = true;
    if (pays && (wallet.points == null || wallet.points >= exam.price) && !window.confirm(SG.ask(exam, wallet.points))) return;
    b.disabled = true; $('sgStatus').textContent = '시험을 여는 중…';
    try {
      const attempt = await api('/attempts', { examCode: b.dataset.start, price: pays ? exam.price : null });
      location.href = SG.runUrl(b.dataset.kind, attempt.attemptId);
    } catch (err) {
      $('sgStatus').textContent = err.message; b.disabled = false;
      $('sgCharge').hidden = !(err.status === 402 && wallet.points != null);
      window.scrollTo(0, 0);
    }
  });
  Promise.all([api('/open-exams'), api('/points')]).then(([list, mine]) => {
    exams = list; wallet = mine; $('sgStatus').textContent = '';
    if (mine.points != null) { $('sgPoints').textContent = '내 포인트 ' + Number(mine.points).toLocaleString('ko-KR'); $('sgPoints').hidden = false; }
    draw();
  }).catch(err => { $('sgStatus').textContent = err.message; });
})();
