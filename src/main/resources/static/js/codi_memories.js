(() => {
  'use strict';
  const api = '/api/dashboard/codi-agent/memories';
  const labels = {OWNER:'내 습관·일정', STUDENT:'학생 특징·학습 기록', CONTACT:'학부모 연락처', ACCOUNT:'계좌 정보'};
  const groups = document.getElementById('groups');
  const status = document.getElementById('status');
  const dialog = document.getElementById('editor');
  const form = dialog.querySelector('form');
  let data, draft, busy = false;
  function text(tag, value) {
    const node = document.createElement(tag);
    node.textContent = value;
    return node;
  }
  function button(label, act) {
    const node = text('button', label);
    node.type = 'button';
    node.addEventListener('click', act);
    return node;
  }
  async function request(path = '', method = 'GET', body) {
    const response = await fetch(api + path, {method, credentials:'same-origin', cache:'no-store',
      headers:body ? {'Content-Type':'application/json'} : {}, body:body && JSON.stringify(body)});
    if (!response.ok) throw Error(response.status === 409 ? '설정이 바뀌었어요. 다시 확인해 주세요.' :
      response.status === 400 ? '대상과 내용을 확인해 주세요. 연락처와 계좌는 해당 항목에 숫자로 입력해 주세요.' :
      '기억 설정을 열 수 없어요. 다시 확인해 주세요.');
    if (response.status !== 204) return response.json();
  }
  async function reload() {
    data = await request();
    document.getElementById('notice').textContent = data.notice;
    groups.replaceChildren();
    for (const [category, label] of Object.entries(labels)) {
      const section = document.createElement('section');
      section.id = category;
      const header = document.createElement('header');
      const on = data.choices[category].enabled;
      // 켜기·끄기 스위치: 트랙 + 「켜짐/꺼짐」 글자. 누르면 예전처럼 change()가 확인을 묻는다.
      const toggle = button('', () => change(category,on));
      toggle.className = 'codi-toggle';
      toggle.setAttribute('role', 'switch');
      toggle.setAttribute('aria-label', label + ' 기억');
      toggle.setAttribute('aria-checked', String(on));
      const track = document.createElement('span'); track.className = 'codi-toggle-track'; track.setAttribute('aria-hidden', 'true');
      toggle.append(track, text('span', on ? '켜짐' : '꺼짐'));
      header.append(text('h2',label), toggle);
      section.append(header);
      const cards = data.cards.filter(card => card.category === category);
      for (const card of cards) {
        const article = document.createElement('article');
        const actions = document.createElement('div');
        const note = text('p',card.note);
        if (on && ['CONTACT','ACCOUNT'].includes(category)) actions.append(button('번호 보기',async event => {
          const control = event.currentTarget;
          if (control.textContent === '번호 숨기기') {
            note.textContent = card.note;
            control.textContent = '번호 보기';
            return;
          }
          try {
            const revealed = await request('/cards/'+card.id);
            note.textContent = revealed.note;
            control.textContent = '번호 숨기기';
          } catch (error) { status.textContent = error.message; }
        }));
        if (on) actions.append(button('수정', () => edit(category,card)));
        actions.append(button('삭제', () => {
          if (confirm('이 기억 카드를 지울까요?')) mutate('/cards/'+category+'/'+card.id,'DELETE');
        }));
        article.append(text('strong',card.subject), note, actions);
        section.append(article);
      }
      const footer = document.createElement('footer');
      if (on) { const add = button('＋ 카드 추가', () => edit(category)); add.className = 'codi-pill'; footer.append(add); }
      if (cards.length) {
        const download = text('a','내보내기');
        download.className = 'codi-pill';
        download.href = api + '/export/' + category;
        download.download = 'codi-memory-' + category + '.json';
        footer.append(download,button('항목 전체 지우기', () => {
          if (confirm(label + ' 기억을 모두 지울까요?')) mutate('/cards/'+category,'DELETE');
        }));
      }
      section.append(footer);
      groups.append(section);
    }
  }
  async function mutate(path, method, body) {
    if (busy) return;
    busy = true;
    try {
      await request(path,method,body);
      if (dialog.open) dialog.close();
      await reload();
      status.textContent = '변경했습니다.';
    } catch (error) {
      (dialog.open ? form.querySelector('[role=alert]') : status).textContent = error.message;
    } finally { busy = false; }
  }
  function change(category,on) {
    if (!on && !confirm(data.notice + '\n' + labels[category] + ' 기억을 켤까요?')) return;
    const erase = on && data.cards.some(card => card.category === category) &&
      confirm('기억을 끕니다. 저장한 카드도 지울까요? 취소를 누르면 카드는 보관합니다.');
    mutate('/settings/'+category,'PUT',{enabled:!on,deleteExisting:erase,noticeVersion:on ? null : data.version});
  }
  function edit(category,card) {
    draft = {id:card?.id || crypto.randomUUID(),category,editing:Boolean(card)};
    const privateValue = ['CONTACT','ACCOUNT'].includes(category);
    form.elements.subject.value = card?.subject || '';
    form.elements.note.value = privateValue ? '' : card?.note || '';
    form.elements.note.placeholder = privateValue ? '전체 번호 입력' : '예: 전화 상담을 선호해요.';
    form.querySelector('[role=alert]').textContent = '';
    dialog.showModal();
  }
  form.addEventListener('submit', event => {
    event.preventDefault();
    mutate('/cards/'+draft.id,draft.editing ? 'PUT':'POST',
      {category:draft.category,subject:form.elements.subject.value,note:form.elements.note.value});
  });
  document.getElementById('close').onclick = () => dialog.close();
  dialog.addEventListener('close', () => { form.reset(); draft = null; });
  window.addEventListener('pageshow', () => reload().then(() => {
    const category = location.hash.slice(1);
    if (['CONTACT','ACCOUNT'].includes(category)) {
      document.getElementById(category).scrollIntoView();
      if (data.choices[category].enabled && !dialog.open) edit(category);
    }
  }).catch(error => {groups.replaceChildren(); status.textContent=error.message;}));
  window.addEventListener('pagehide', () => {if (dialog.open) dialog.close(); groups.replaceChildren(); data=null;});
})();
