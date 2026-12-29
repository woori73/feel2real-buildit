/* 재원생 앱 「코디와 연습」(/naesintest/app/practice). 채점·다음 문제는 서버가 정하고, 여기서는 보여 주기만 한다. */
(function () {
  'use strict';
  const API = '/api/naesintest/app/practice';
  const SP = {
    /** 글을 글자·수식·굵은 글로 나눈다. 수식은 $...$, 핵심어는 [[...]]. */
    parts(text) {
      return String(text == null ? '' : text).split(/(\$[^$]+\$)/).filter(Boolean).flatMap(s => /^\$.+\$$/.test(s)
        ? [{ kind: 'math', text: s.slice(1, -1) }]
        : [{ kind: 'text', text: s }]);
    },
    /** 「-12」「−12」「1,200」을 정수로. 숫자가 아니면 null. */
    readAnswer(raw) {
      const s = String(raw == null ? '' : raw).trim().replace(/[−–]/g, '-').replace(/[,\s]/g, '');
      return /^-?\d{1,7}$/.test(s) ? Number(s) : null;
    },
    flip(raw) {
      const s = String(raw || '').trim().replace(/^[−–]/, '-');
      return s.startsWith('-') ? s.slice(1) : '-' + s;
    },
    /** 단원이 많은 묶음(어휘 회차)은 풀던 것이나 다시 풀 것이 있을 때만 펼쳐 둔다. */
    opens(u) {
      return u.topics.length <= 12 || u.topics.some(t => t.state === 'ING' || t.due > 0);
    },
    /** 짧은 보기는 두 칸으로, 긴 보기는 한 줄씩. 수식 기호는 두 글자로 센다. */
    short(choices) {
      return choices.every(c => c.replace(/\\[a-zA-Z]+/g, '××').replace(/[${}\\^_]/g, '').length <= 9);
    },
    mark(i) {
      return '①②③④⑤'.charAt(i);
    },
    /** 단계별 힌트의 단추 하나와 그 아래 안내. seen은 연 힌트 수, wrong은 방금 틀렸는지. */
    hintButton(helps, seen, wrong) {
      const total = helps.length - 1;
      if (!total) return { step: 4, text: '풀이 보기', note: '이번에는 혼자 풀어 봐.' };
      const left = total - seen;
      const note = wrong ? '힌트를 보고 다시 골라도 돼.' : !seen ? '먼저 혼자 생각해 봐. 힌트는 ' + total + '개까지 있어.'
        : left ? '여기까지 보고 다시 풀어 봐. 힌트가 ' + left + '개 남았어.' : '힌트를 다 봤어. 한 번 더 풀어 봐.';
      return left ? { step: seen + 1, text: '힌트 ' + (seen + 1) + ' 보기', note } : { step: 4, text: '풀이 보기', note: wrong ? '한 번 더 골라 봐도 돼.' : note };
    },
    stateText(t) {
      if (t.due > 0) return '다시 풀 문제 ' + t.due + '개';
      return { NEW: '', ING: '푸는 중', DONE: '완료' }[t.state] || '';
    }
  };
  if (typeof module !== 'undefined' && module.exports) { module.exports = SP; return; }

  const $ = id => document.getElementById(id);
  let topic = null;
  let item = null;
  let next = null;
  let seen = 0;

  /** 핵심어가 수식을 감싼 때도 있어 [[ ]]는 굵은 글 시작·끝으로만 읽는다. */
  function put(el, text) {
    el.replaceChildren();
    let into = el;
    SP.parts(text).forEach(p => {
      if (p.kind === 'math') {
        const span = document.createElement('span');
        try { window.katex.render(p.text, span, { throwOnError: false, output: 'htmlAndMathml' }); } catch (e) { span.textContent = p.text; }
        into.appendChild(span);
        return;
      }
      p.text.split(/(\[\[|\]\]|\n)/).forEach(s => {
        if (s === '[[') { into = document.createElement('strong'); el.appendChild(into); }
        else if (s === ']]') into = el;
        else if (s === '\n') into.appendChild(document.createElement('br'));
        else if (s) into.appendChild(document.createTextNode(s));
      });
    });
  }

  async function call(path, body) {
    const res = await fetch(API + path, { method: body ? 'POST' : 'GET', credentials: 'same-origin',
      headers: { 'Content-Type': 'application/json' }, body: body ? JSON.stringify(body) : undefined });
    if (res.status === 401) { location.href = '/student'; throw new Error('다시 들어와 줘.'); }
    const text = await res.text();
    let data = null;
    try { data = JSON.parse(text); } catch (e) { /* 글로 온 안내 */ }
    if (!res.ok) throw new Error((data && data.message) || (res.status < 500 && !data && text) || '잠시 뒤에 다시 해 줘.');
    return data;
  }

  /** 답을 보내는 동안 단추를 잠가 두 번 눌리지 않게 한다. */
  async function run(work) {
    const buttons = Array.from(document.querySelectorAll('#spWork button, #spList button')).filter(b => !b.disabled);
    buttons.forEach(b => { b.disabled = true; });
    $('spStatus').textContent = '';
    try { await work(); } catch (e) { $('spStatus').textContent = e.message; } finally { buttons.forEach(b => { b.disabled = false; }); }
  }

  function screen(work) {
    $('spList').hidden = work;
    $('spWork').hidden = !work;
    $('spBack').hidden = !work;
    window.scrollTo(0, 0);
  }

  async function showList() {
    const data = await call('');
    $('spSub').textContent = '단원을 고르면 한 문제씩 같이 풀어요';
    const box = $('spList');
    box.replaceChildren();
    data.units.forEach(u => {
      const h = document.createElement('details');
      const name = document.createElement('summary');
      h.className = 'sp-unit'; name.textContent = u.unit; h.appendChild(name);
      h.open = SP.opens(u);
      const ul = document.createElement('ul');
      ul.className = 'sp-topics';
      u.topics.forEach(t => {
        const b = document.createElement('button');
        const state = document.createElement('small');
        state.textContent = SP.stateText(t);
        if (t.due > 0) state.className = 'is-due';
        b.type = 'button';
        b.append(t.title, state);
        b.addEventListener('click', () => go(t.id));
        const li = document.createElement('li');
        li.appendChild(b); ul.appendChild(li);
      });
      h.appendChild(ul);
      box.appendChild(h);
    });
    screen(false);
  }

  function go(id) {
    history.pushState(null, '', id ? '?topic=' + encodeURIComponent(id) : location.pathname);
    return run(route);
  }

  async function route() {
    const id = new URLSearchParams(location.search).get('topic');
    if (!id) return showList();
    show(await call('/' + encodeURIComponent(id)));
  }

  function show(view) {
    topic = view.topic;
    item = view.item || null;
    next = null;
    $('spTitle').textContent = topic.title + ' 개념 다시 보기';
    const line = document.createElement('p');
    put(line, topic.line);
    const ul = document.createElement('ul');
    topic.points.forEach(p => { const li = document.createElement('li'); put(li, p); ul.appendChild(li); });
    $('spConcept').replaceChildren(line, ul);
    $('spNote').hidden = !topic.points.length;
    if (topic.unit) $('spSub').textContent = topic.unit;
    $('spCount').hidden = topic.total < 2;
    $('spCount').textContent = topic.passed + ' / ' + topic.total;
    $('spCard').hidden = !item;
    $('spDone').hidden = !!item;
    if (item) showItem();
    else {
      const b = $('spNextTopic');
      b.hidden = !view.nextTopic;
      if (view.nextTopic) { b.textContent = '다음 단원 · ' + view.nextTopic.title; b.onclick = () => go(view.nextTopic.id); }
    }
    screen(true);
  }

  function showItem() {
    seen = item.help.hints ? item.help.hints.length : 0;
    $('spKind').textContent = topic.unit ? topic.title : item.kind;
    $('spLevel').textContent = topic.unit ? item.kind : item.level;
    $('spLevel').hidden = !!topic.unit && item.kind === '새 문제';
    showSheet();
    put($('spAsk'), item.ask);
    $('spAnswer').value = '';
    say('', '');
    $('spHelps').replaceChildren();
    $('spHelpRow').querySelectorAll('button').forEach(b => { b.hidden = !item.helps.includes(Number(b.dataset.step)); });
    $('spHelpRow').querySelector('[data-step="3"]').textContent = item.firstName || '';
    showChoices();
    showHelp(item.help);
    $('spForm').hidden = !!item.choices;
    $('spHelpRow').hidden = !!topic.unit;
    hintRow(false);
    $('spNext').hidden = true;
  }

  /** 그림·표(서버가 허용한 태그만 남긴 것)와 〈보기〉. */
  function showSheet() {
    $('spFigure').hidden = !item.figure;
    $('spFigure').innerHTML = item.figure || '';
    $('spView').hidden = !item.view;
    $('spView').replaceChildren(...(item.view || []).map((v, i) => {
      const p = document.createElement('p');
      put(p, 'ㄱㄴㄷㄹㅁ'.charAt(i) + '. ' + v);
      return p;
    }));
  }

  function hintRow(wrong) {
    $('spHintRow').hidden = !topic.unit;
    if (!topic.unit) return;
    const b = SP.hintButton(item.helps, seen, wrong);
    $('spHint').textContent = b.text;
    $('spHint').dataset.step = b.step;
    $('spHintNote').textContent = b.note;
  }

  /** 풀이를 단계마다 굵은 제목과 글로, 표는 표로 보인다. */
  function steps(list) {
    const div = box('풀이', '');
    let no = 0;
    list.forEach(s => {
      if (!s.table) {
        const b = document.createElement('strong');
        const p = document.createElement('p');
        put(b, ++no + '. ' + s.title); put(p, s.text);
        div.append(b, p);
        return;
      }
      const wrap = document.createElement('div');
      const table = document.createElement('table');
      wrap.className = 'sp-table';
      s.table.forEach((row, i) => {
        const tr = table.insertRow();
        row.forEach(c => { const cell = document.createElement(i ? 'td' : 'th'); put(cell, c); tr.appendChild(cell); });
      });
      wrap.appendChild(table);
      div.appendChild(wrap);
    });
  }

  /** 객관식은 보기를 누르면 바로 답을 낸다. 틀린 보기는 다시 누르지 못하게 둔다. */
  function showChoices() {
    $('spChoices').classList.toggle('is-hint', !!topic.unit);
    $('spChoices').classList.toggle('is-two', !!topic.unit && SP.short(item.choices));
    $('spChoices').replaceChildren(...(item.choices || []).map((c, i) => {
      const b = document.createElement('button');
      b.type = 'button';
      if (topic.unit) { const span = document.createElement('span'); put(span, c); b.append(SP.mark(i), span); } else b.append(c);
      b.addEventListener('click', () => submit(i + 1, b));
      return b;
    }));
  }

  /** run이 끝나며 단추를 다시 여므로, 틀린 보기는 그 뒤에 잠근다. */
  async function submit(answer, choice) {
    let right = null;
    await run(async () => {
      const r = await call('/' + item.id + '/answer', { again: item.again, answer });
      right = r.correct;
      say(r.say, right ? 'right' : 'wrong');
      if (choice) choice.classList.add(right ? 'is-right' : 'is-wrong');
      if (!right) hintRow(true);
      if (right) {
        if (topic.unit) $('spHelps').replaceChildren(); // 맞힌 뒤에는 풀이만 남긴다
        solution(r, '');
        finish(r);
      }
    });
    if (choice && right === false) choice.disabled = true;
  }

  function solution(r, tail) {
    if (r.steps) { steps(r.steps); return; }
    box('풀이', r.solution + tail);
  }

  function say(text, mood) {
    $('spSay').className = 'sp-say' + (mood ? ' is-' + mood : '');
    put($('spSay'), text);
  }

  function box(label, text) {
    const div = document.createElement('div');
    const b = document.createElement('b');
    const p = document.createElement('div');
    div.className = 'sp-box'; b.textContent = label;
    put(p, text);
    div.append(b, p);
    $('spHelps').appendChild(div);
    return div;
  }

  function hideStep(step) { $('spHelpRow').querySelector('[data-step="' + step + '"]').hidden = true; }

  function showHelp(h) {
    if (h.hints) {
      $('spHelps').replaceChildren();
      h.hints.forEach((t, i) => box('힌트 ' + (i + 1) + ' · ' + t.name, t.text));
      return;
    }
    if (h.clue) { box('단서', h.clue); hideStep(1); }
    if (h.concepts) {
      const div = box('이 문제에 쓸 개념은?', '');
      const picks = document.createElement('div');
      picks.className = 'sp-picks';
      h.concepts.forEach(c => {
        const b = document.createElement('button');
        b.type = 'button';
        put(b, c);
        b.addEventListener('click', () => run(async () => {
          const r = await call('/' + item.id + '/concept', { again: item.again, concept: c });
          b.className = r.correct ? 'is-right' : 'is-wrong';
          put(div.children[1], r.say);
        }));
        picks.appendChild(b);
      });
      div.appendChild(picks);
      hideStep(2);
    }
    if (h.first) { box(item.firstName, h.first); hideStep(3); }
  }

  /** 다음 문제가 정해지면 답 칸을 닫고 풀이와 「다음」만 남긴다. */
  function finish(r) {
    next = r.next;
    $('spForm').hidden = true;
    $('spChoices').querySelectorAll('button').forEach(b => { b.classList.add('is-shut'); });
    $('spHelpRow').hidden = true;
    $('spHintRow').hidden = true;
    $('spNext').hidden = false;
    $('spNext').textContent = !next.item ? '이어서 보기' : topic.unit && next.item.kind === '비슷한 문제' ? '혼자 풀어 보기' : '다음 문제';
  }

  document.addEventListener('DOMContentLoaded', () => {
    $('spForm').addEventListener('submit', e => {
      e.preventDefault();
      const answer = SP.readAnswer($('spAnswer').value);
      if (answer == null) { say('답을 숫자로 써 줘.', 'wrong'); return; }
      submit(answer);
    });
    $('spSign').addEventListener('click', () => { $('spAnswer').value = SP.flip($('spAnswer').value); $('spAnswer').focus(); });
    const help = e => {
      const step = Number(e.target.dataset && e.target.dataset.step);
      if (!step) return;
      run(async () => {
        const r = await call('/' + item.id + '/help', { again: item.again, step });
        if (step < 4) {
          showHelp(r);
          if (r.hints) { seen = r.hints.length; say('', ''); hintRow(false); }
          return;
        }
        if (topic.unit) {
          $('spHelps').replaceChildren();
          $('spChoices').children[r.answer - 1].classList.add('is-right');
          say(r.say, '');
          solution(r, '');
        } else {
          box('풀이', r.solution + '\n답 ' + (item.choices ? item.choices[r.answer - 1] : '$' + r.answer + '$'));
          say(r.say, '');
        }
        finish(r);
      });
    };
    $('spHelpRow').addEventListener('click', help);
    $('spHintRow').addEventListener('click', help);
    $('spNext').addEventListener('click', () => show(next));
    $('spBack').addEventListener('click', () => go(''));
    window.addEventListener('popstate', () => run(route));
    run(route);
  });
})();
