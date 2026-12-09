// Only text, emphasis, lists, tables, quotes and https links. Model output never becomes HTML.
(function (root) {
  'use strict';
  function inline(element, text) {
    if (text === 'F2R 도구 연결이 필요합니다. [연결](/codi/agent/connect)') {
      element.append(document.createTextNode('F2R 도구 연결이 필요합니다. '));
      const link = document.createElement('a');
      link.href = '/codi/agent/connect';
      link.textContent = '연결';
      element.append(link);
      return;
    }
    if (text === '청소기를 움직이려면 기기 제어에 동의해 주세요. [연결](/codi#lg-thinq)') {
      const link = document.createElement('a');
      link.href = '#lg-thinq';
      link.textContent = '연결';
      element.append(document.createTextNode('청소기를 움직이려면 기기 제어에 동의해 주세요. '), link);
      return;
    }
    const settingsLink = '[LG 열쇠 설정](/codi/settings#lg-thinq)';
    if (text.includes(settingsLink)) {
      const parts = text.split(settingsLink);
      for (const [index, part] of parts.entries()) {
        if (index) {
          const link = document.createElement('a');
          link.href = '/codi/settings#lg-thinq';
          link.textContent = 'LG 열쇠 설정';
          element.append(link);
        }
        if (part) inline(element, part);
      }
      return;
    }
    const screenPath = /^\[작업 화면 보기\]\((\/codi\/work-screen\/[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12})\)$/;
    const memory = /^\[코디 기억 설정\]\((\/codi\/memories#(?:CONTACT|ACCOUNT))\)$/.exec(text);
    if (memory) {
      const link = document.createElement('a');
      link.href = memory[1];
      link.textContent = '코디 기억 설정';
      element.append(link);
      return;
    }
    const receipt = /^\[(공유 화면 열기|대시보드 열기|결과 열기)\]\((\/(?!\/)[^\s()\\<>]*)\)$/.exec(text);
    if (receipt) {
      const link = document.createElement('a');
      link.href = receipt[2];
      link.textContent = receipt[1];
      element.append(link);
      return;
    }
    const notice = /^\[안내문 열기\]\((\/dashboard\/parent-notices\?draft=[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12})\)$/.exec(text);
    if (notice) {
      const link = document.createElement('a');
      link.href = notice[1];
      link.textContent = '안내문 열기';
      element.append(link);
      return;
    }
    const screen = screenPath.exec(text);
    if (screen) {
      const link = document.createElement('a');
      link.href = screen[1];
      link.textContent = '작업 화면 보기';
      element.append(link);
      return;
    }
    for (const part of text.split(/(\*\*[^*\n]+\*\*|\[[^\]\n]+\]\(https?:\/\/[^\s)]+\)|https?:\/\/[^\s<>()\[\]"'`]+)/g)) {
      if (part.startsWith('**') && part.endsWith('**') && part.length > 4) {
        const strong = document.createElement('strong');
        strong.textContent = part.slice(2, -2);
        element.append(strong);
      } else {
        const link=/^\[([^\]]+)\]\((https?:\/\/[^\s)]+)\)$/.exec(part);
        if (link) {
          try {
            const url=new URL(link[2]);
            if (!url.username && !url.password) {
              const anchor=document.createElement('a'); anchor.href=url.href; anchor.textContent=link[1];
              anchor.target='_blank'; anchor.rel='noopener noreferrer'; element.append(anchor); continue;
            }
          } catch (_) { /* Display malformed destinations as text. */ }
        }
        if (/^https?:\/\//.test(part) && bareLink(element, part)) continue;
        element.append(document.createTextNode(part));
      }
    }
  }
  // A plain address in an answer (e.g. a share link) becomes a tappable link. Trailing punctuation stays text.
  function bareLink(element, part) {
    const [, address, rest] = /^(.*?)([.,!?;:。、]*)$/.exec(part);
    let url;
    try { url = new URL(address); } catch (_) { return false; }
    if (url.username || url.password || !/^https?:$/.test(url.protocol)) return false;
    const anchor = document.createElement('a');
    anchor.href = url.href; anchor.textContent = address;
    if (typeof location === 'undefined' || url.origin !== location.origin) { anchor.target = '_blank'; anchor.rel = 'noopener noreferrer'; }
    element.append(anchor);
    if (rest) element.append(document.createTextNode(rest));
    return true;
  }
  function cells(line) { return line.trim().replace(/^\||\|$/g, '').split('|').map(v => v.trim()); }
  const QUOTE = /^\s*>/;
  // Consecutive 「>」 lines are one quote box; an empty 「>」 line starts a new paragraph inside it.
  // The box text (without 「>」 and **) goes to options.quoteActions so the page can add copy/share buttons.
  function quote(element, lines, options) {
    const box = document.createElement('blockquote');
    box.className = 'codi-quote';
    const plain = [];
    let paragraph = null;
    for (const raw of lines) {
      const line = raw.replace(/^\s*> ?/, '');
      plain.push(line.replaceAll('**', ''));
      if (!line.trim()) { paragraph = null; continue; }
      if (paragraph) paragraph.append(document.createElement('br'));
      else { paragraph = document.createElement('p'); box.append(paragraph); }
      inline(paragraph, line);
    }
    const text = plain.join('\n').trim();
    if (!text) return;
    element.append(box);
    if (typeof options?.quoteActions === 'function') options.quoteActions(box, text);
  }
  function render(element, text, options) {
    const lines = text.split(/\r?\n/);
    for (let i=0; i<lines.length;) {
      const line = lines[i++];
      if (!line.trim()) continue;
      if (QUOTE.test(line)) {
        const block = [line];
        while (i<lines.length && QUOTE.test(lines[i])) block.push(lines[i++]);
        quote(element, block, options);
        continue;
      }
      if (line.includes('|') && i<lines.length && lines[i].includes('|') && cells(lines[i]).every(v => /^:?-{3,}:?$/.test(v))) {
        const table = document.createElement('table');
        const row = table.createTHead().insertRow();
        for (const value of cells(line)) { const th = document.createElement('th'); th.scope='col'; inline(th,value); row.append(th); }
        i++;
        const body = table.createTBody();
        while(i<lines.length && lines[i].includes('|')) {
          const tr=body.insertRow();
          for(const value of cells(lines[i++])) inline(tr.insertCell(),value);
        }
        const frame=document.createElement('div'); frame.className='codi-table-scroll'; frame.append(table); element.append(frame);
        continue;
      }
      const list = /^\s*(?:[-*+] |\d+[.)] )/.exec(line);
      if (list) {
        const numbered=/\d/.test(list[0]);
        const pattern=numbered ? /^\s*\d+[.)] / : /^\s*[-*+] /;
        const items=document.createElement(numbered?'ol':'ul');
        let value=line;
        do {
          const li=document.createElement('li'); inline(li,value.replace(pattern,'')); items.append(li);
          if(i===lines.length || !pattern.test(lines[i])) break;
          value=lines[i++];
        } while(true);
        element.append(items);
      } else {
        const p=document.createElement('p'); inline(p,line); element.append(p);
      }
    }
  }
  root.codiMessageMarkup = render;
})(globalThis);
