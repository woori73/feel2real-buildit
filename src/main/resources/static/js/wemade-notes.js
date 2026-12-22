/* 위메이드방 「최근 소식」: 올라간 글 보기, 관리자는 초안 올리기·지우기 */
(function () {
  'use strict';
  var box = document.getElementById('wemade-notes');
  if (!box) return;
  var list = document.getElementById('wemade-notes-list');
  var drafts = document.getElementById('wemade-notes-drafts');

  function node(tag, cls, text) {
    var n = document.createElement(tag);
    if (cls) n.className = cls;
    if (text) n.textContent = text;
    return n;
  }
  function act(btn, id, publish) {
    btn.disabled = true;
    fetch('/api/wemade/notes/' + id + (publish ? '/publish' : ''), { method: publish ? 'POST' : 'DELETE' })
      .then(function (r) { if (!r.ok) throw new Error('http ' + r.status); return load(); })
      .catch(function () { btn.disabled = false; alert('처리하지 못했습니다. 잠시 후 다시 눌러 주세요.'); });
  }
  function button(text, secondary, run) {
    var b = node('button', 'btn' + (secondary ? ' secondary' : ''), text);
    b.type = 'button';
    b.style.margin = '0 8px 16px 0';
    b.addEventListener('click', function () { run(b); });
    return b;
  }
  function article(it, admin, draft) {
    var a = node('article', 'cn-article');
    a.appendChild(node('h4', '', (draft ? '[초안] ' : '') + it.title));
    a.appendChild(node('div', 'meta', [it.author, it.date].filter(Boolean).join(' · ')));
    var p = node('p', '', it.body);
    p.style.whiteSpace = 'pre-line';
    p.style.overflowWrap = 'anywhere';
    a.appendChild(p);
    if (/^https?:\/\//i.test(it.sourceUrl || '')) {
      var link = node('a', '', '출처 보기');
      link.href = it.sourceUrl; link.target = '_blank'; link.rel = 'noopener noreferrer';
      var line = node('p'); line.appendChild(link); a.appendChild(line);
    }
    if (admin) {
      if (draft) a.appendChild(button('올리기', false, function (b) { act(b, it.id, true); }));
      a.appendChild(button('지우기', true, function (b) {
        if (confirm('「' + it.title + '」 글을 지울까요?')) act(b, it.id, false);
      }));
    }
    return a;
  }
  function load() {
    return fetch('/api/wemade/notes', { headers: { Accept: 'application/json' }, cache: 'no-store' })
      .then(function (r) { if (!r.ok) throw new Error('http ' + r.status); return r.json(); })
      .then(function (d) {
        drafts.replaceChildren.apply(drafts, d.drafts.map(function (it) { return article(it, d.admin, true); }));
        list.replaceChildren.apply(list, d.items.map(function (it) { return article(it, d.admin, false); }));
        box.hidden = !d.admin && !d.items.length;
        if (d.admin && !d.items.length && !d.drafts.length) list.appendChild(node('p', 'muted', '아직 올린 글이 없습니다.'));
      });
  }
  load().catch(function () { /* 이 칸만 숨긴 채 나머지 화면은 그대로 둔다 */ });
})();
