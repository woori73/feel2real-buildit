(() => {
  'use strict';

  const dashboard = '/dashboard/hit-reports';
  const api = '/api' + dashboard;
  const root = document.querySelector('[data-report-id]');
  const reportApi = root ? api + '/' + root.dataset.reportId : api;
  const message = document.getElementById('hit-message');
  let pending = false;

  async function change(method, path, body, destination) {
    if (pending) return;
    pending = true;
    message.textContent = '저장 중…';
    try {
      const options = { method, redirectOnForbidden: false };
      if (body !== undefined) {
        options.headers = { 'Content-Type': 'application/json' };
        options.body = JSON.stringify(body);
      }
      const response = await fetchAuth(path, options);
      if (!response.ok) {
        const problem = await response.json().catch(() => ({}));
        throw new Error(problem.detail || problem.message || '리포트를 저장할 수 없습니다.');
      }
      if (destination) {
        window.location.assign(destination);
      } else if (path === api) {
        const { report } = await response.json();
        window.location.assign(dashboard + '/' + report.heading.id);
      } else {
        window.location.reload();
      }
    } catch (error) {
      message.textContent = error.message;
      pending = false;
    }
  }

  document.querySelector('[data-create]')?.addEventListener('submit', event => {
    event.preventDefault();
    const draft = Object.fromEntries(new FormData(event.currentTarget));
    for (const key of ['businessId', 'grade', 'examYear', 'semester', 'totalQuestions', 'preparedRounds', 'preparedQuestions']) {
      draft[key] = Number(draft[key]);
    }
    const { studentCount, studentAverage, studentHighest, ...request } = draft;
    if (studentCount || studentAverage || studentHighest) {
      if (!studentCount || !studentAverage || !studentHighest) {
        message.textContent = '수강생 인원·평균·최고 점수를 모두 입력해 주세요.';
        return;
      }
      request.studentSummary = {
        count: Number(studentCount),
        average: Number(studentAverage),
        highest: Number(studentHighest)
      };
    }
    change('POST', api, request);
  });

  const decision = document.querySelector('[data-decision]');
  function evidenceFields() {
    const hit = ['SAME', 'SIMILAR'].includes(decision.elements.verdict.value);
    decision.elements.evidenceType.disabled = !hit;
    for (const name of ['round', 'question']) {
      decision.elements[name].disabled = !hit;
      decision.elements[name].required = hit;
    }
  }
  function showDecision() {
    const saved = decision.elements.questionNo.selectedOptions[0].dataset;
    decision.elements.questionType.value = saved.type || '';
    decision.elements.note.value = saved.note || '';
    decision.elements.verdict.value = saved.verdict;
    decision.elements.round.value = saved.round || '';
    decision.elements.question.value = saved.question || '';
    decision.elements.evidenceType.value = saved.evidenceType || '';
    evidenceFields();
  }
  if (decision) {
    showDecision();
    decision.elements.questionNo.addEventListener('change', showDecision);
    decision.elements.verdict.addEventListener('change', evidenceFields);
    decision.addEventListener('submit', event => {
      event.preventDefault();
      const values = new FormData(decision);
      const evidence = values.has('round') ? {
        round: Number(values.get('round')),
        question: Number(values.get('question')),
        type: values.get('evidenceType')
      } : null;
      change('PUT', reportApi + '/items/' + values.get('questionNo'), {
        verdict: values.get('verdict'),
        evidence,
        questionType: values.get('questionType'),
        note: values.get('note')
      });
    });
  }

  document.querySelector('[data-basis]')?.addEventListener('submit', event => {
    event.preventDefault();
    const values = new FormData(event.currentTarget);
    const type = values.get('type');
    const excludedQuestions = type === 'RANGE' ? values.get('excluded').split(',').map(value => Number(value.trim())) : [];
    change('PUT', reportApi + '/basis', { type, excludedQuestions, note: values.get('note') });
  });

  document.querySelector('[data-action="confirm"]')?.addEventListener('click', () => {
    if (window.confirm('판정을 확정하고 학부모 공유 링크와 PDF를 발행할까요?')) {
      change('POST', reportApi + '/confirm', { revision: Number(root.dataset.revision) });
    }
  });
  document.querySelector('[data-action="revoke"]')?.addEventListener('click', () => {
    if (window.confirm('학부모 공유 링크를 회수할까요?')) change('DELETE', reportApi + '/share');
  });
  document.querySelector('[data-action="publish"]')?.addEventListener('click', () => {
    if (window.confirm('이 리포트를 홈페이지 적중 리포트 목록에 공개할까요? 검색에도 보일 수 있습니다.')) {
      change('PUT', reportApi + '/publish', { publish: true });
    }
  });
  document.querySelector('[data-action="unpublish"]')?.addEventListener('click', () => {
    if (window.confirm('홈페이지 공개를 내릴까요?')) change('PUT', reportApi + '/publish', { publish: false });
  });
  document.querySelector('[data-action="delete"]')?.addEventListener('click', () => {
    if (window.confirm('리포트를 삭제하고 공유 링크를 끊을까요?')) change('DELETE', reportApi, undefined, dashboard);
  });

  const shareLink = document.querySelector('[data-share-link]');
  document.querySelector('[data-copy]')?.addEventListener('click', async () => {
    try {
      await navigator.clipboard.writeText(shareLink.href);
      message.textContent = '공유 링크를 복사했습니다.';
    } catch {
      message.textContent = '공유 화면을 열어 주소를 복사해 주세요.';
    }
  });
  const kakao = document.querySelector('[data-kakao]');
  if (kakao?.dataset.key) {
    const sdk = document.createElement('script');
    sdk.src = 'https://t1.kakaocdn.net/kakao_js_sdk/2.8.5/kakao.min.js';
    sdk.integrity = 'sha384-v6JKY3z4FUkWq21oZDHZe74YvuPk/WUrVLrDHTBojHXClOSa3iXy7sCXPY1jkFbj';
    sdk.crossOrigin = 'anonymous';
    sdk.onload = () => {
      window.Kakao.init(kakao.dataset.key);
      kakao.hidden = false;
    };
    document.head.append(sdk);
    kakao.addEventListener('click', () => {
      window.Kakao.Share.sendDefault({
        objectType: 'text',
        text: '학교별 적중 리포트',
        link: { mobileWebUrl: shareLink.href, webUrl: shareLink.href },
        buttonTitle: '리포트 보기'
      });
    });
  }
})();
