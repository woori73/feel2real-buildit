// Only text, emphasis, lists, tables, quotes and https links. Model output never becomes HTML.
(function (root) {
  'use strict';
  // 웹 검색 출처 「문장. ([사이트](주소))」: 괄호째 출처 칩이 된다. 출처가 다 빠져도 빈 「()」는 남기지 않는다(원장 실사용 2026-12-14).
  const TARGET = String.raw`(?:[^\s()]|\([^\s()]*\))+`;
  const SOURCE = String.raw`(?:\[[^\]\n]*\]\(${TARGET}\)|https?:\/\/[^\s<>()\[\]"'\x60]+)`;
  const CITE = String.raw`[ \t]*\(\s*${SOURCE}(?:\s*[,;·]?\s*${SOURCE})*\s*\)`;
  const EMPTY = String.raw`(?:[ \t]+|(?<=[.。!?가-힣]))\(\s*\)(?=[\s.,!?;:)]|$)`;
  const LINK = new RegExp(String.raw`(${CITE}|${EMPTY}|!?\[[^\]\n]+\]\(${TARGET}\)|\x60[^\x60\n]+\x60|\*\*[^*\n]+\*\*|(?<![*\w])\*(?=[^\s*])[^*\n]*[^\s*]\*(?![*\w])|(?:https?:\/\/|www\.)[^\s<>()\[\]"'\x60]+)`, 'g');
  const CITE_PART = new RegExp('^' + CITE + '$');
  const CITE_ITEM = new RegExp(String.raw`\[([^\]\n]*)\]\((${TARGET})\)|(https?:\/\/[^\s<>()\[\]"'\x60]+)`, 'g');
  const APP_LINK = /^(?:\/codi\/(?:agent\/connect|settings|setup|memories|work-screen\/[\da-f-]{36}|ask\/\d{1,18})|\/codi|\/dashboard\/parent-notices|\/pay\/[\w-]+)(?:[?#].*)?$/;
  const INTERNAL = /(?:^|\/)(?:api|mcp)(?:\/|$)/i;
  const origin = () => typeof location !== 'undefined' ? location.origin : 'https://example.invalid';

  // 링크로 열 수 있는 주소만 돌려준다. 앱 밖 주소는 http·https이고 아이디·비밀번호가 없어야 한다.
  // 「/api」·「/mcp」 같은 엔진 내부 주소는 이 앱(같은 서버) 주소일 때만 막는다 — 바깥 뉴스 사이트는 막지 않는다.
  function destination(address) {
    try {
      const relative = address.startsWith('/');
      if (relative && !APP_LINK.test(address)) return null;
      const url = new URL(address.startsWith('www.') ? 'https://' + address : address, origin());
      if (!['http:', 'https:'].includes(url.protocol) || url.username || url.password) return null;
      const own = url.origin === origin();
      if (own && INTERNAL.test(url.pathname)) return null;
      return { url, own, href: relative ? url.pathname + url.search + url.hash : url.href };
    } catch (_) { return null; } // An invalid or credential-bearing destination never becomes a link.
  }

  // 출처 칩: 작은 둥근 알약 + 사이트 이름(도메인)만. 제목은 길게 눌렀을 때만(title).
  function sourceChip(element, label, address) {
    const target = destination(address);
    if (!target || target.own) return false;
    const site = target.url.hostname.replace(/^www\./i, '');
    const anchor = document.createElement('a');
    anchor.className = 'codi-source-chip';
    anchor.href = target.href;
    anchor.textContent = site;
    anchor.target = '_blank'; anchor.rel = 'noopener noreferrer';
    if (label && label !== site && !/^(?:https?:\/\/|www\.)/i.test(label)) anchor.title = label;
    anchor.setAttribute('aria-label', '출처 ' + site + (anchor.title ? ', ' + anchor.title : ''));
    element.append(anchor);
    return true;
  }

  function citation(element, part) {
    const shown = new Set();
    const chips = [];
    for (const item of part.matchAll(CITE_ITEM)) {
      const address = item[2] || item[3];
      const target = destination(address);
      if (!target || shown.has(target.url.href)) continue;
      shown.add(target.url.href);
      chips.push([item[1] || '', address]);
    }
    if (!chips.length) return;
    for (const [label, address] of chips) {
      element.append(document.createTextNode(' '));
      if (!sourceChip(element, label, address)) appendLink(element, label, address, new Map(), Boolean(label));
    }
  }

  function appendLink(element, label, address, links, named) {
    const target = destination(address);
    if (!target) return;
    const { url, href } = target;
    // 이름 없이 적힌 바깥 주소도 출처 칩으로 보인다(「출처 보기」 대신 사이트 이름).
    if (!named && !target.own) {
      if (links.has(url.href)) return;
      links.set(url.href, { named: false, chip: true });
      sourceChip(element, '', address);
      return;
    }
    const visible = label && !/^(?:https?:\/\/|www\.)/i.test(label) ? label :
      url.pathname === '/dashboard/parent-notices' ? '안내문 열기' :
      url.pathname.startsWith('/pay/') ? '결제 화면' : '출처 보기';
    const prior = links.get(url.href);
    if (prior) {
      if (named && !prior.named && prior.anchor) prior.anchor.textContent = visible;
      return;
    }
    const anchor = document.createElement('a');
    anchor.className = 'codi-message-link';
    anchor.href = href;
    anchor.textContent = visible;
    if (!target.own) { anchor.target = '_blank'; anchor.rel = 'noopener noreferrer'; }
    links.set(url.href, { anchor, named });
    element.append(anchor);
  }

  function inline(element, text, links) {
    for (const part of text.split(LINK)) {
      if (!part) continue;
      if (part.startsWith('**') && part.endsWith('**')) {
        const strong = document.createElement('strong');
        inline(strong, part.slice(2, -2), links);
        element.append(strong);
      } else if (/^\*[^*]+\*$/.test(part)) {
        const em = document.createElement('em');
        inline(em, part.slice(1, -1), links);
        element.append(em);
      } else if (part.startsWith('`') && part.endsWith('`')) {
        const code = document.createElement('code');
        code.textContent = part.slice(1, -1);
        element.append(code);
      } else if (CITE_PART.test(part)) {
        citation(element, part);
      } else if (/^\s*\(\s*\)$/.test(part)) {
        continue;
      } else {
        const link = /^(!?)\[([^\]]+)\]\((.*)\)$/.exec(part);
        if (link) {
          if (!link[1]) appendLink(element, link[2], link[3], links, true);
          else element.append(document.createTextNode(link[2]));
          continue;
        }
        if (/^(?:https?:\/\/|www\.)/.test(part)) {
          const [, address, punctuation] = /^(.*?)([.,!?;:。、]*)$/.exec(part);
          appendLink(element, '', address, links, false);
          if (punctuation) element.append(document.createTextNode(punctuation));
          continue;
        }
        element.append(document.createTextNode(part));
      }
    }
  }

  function cells(line) {
    return line.trim().replace(/^\||(?<!\\)\|$/g, '').split(/(?<!\\)\|/)
      .map(value => value.trim().replace(/\\\|/g, '|'));
  }
  // 휴대폰에서 표는 표 그대로 두고 표 안에서만 옆으로 민다(Claude 앱처럼, 원장 2026-12-11).
  // 두 칸 표는 화면 너비에 맞춰 줄바꿈하고, 세 칸 이상은 칸마다 읽을 만한 너비를 주고 옆으로 민다.
  function tableFrame(table, columns) {
    const frame = document.createElement('div');
    frame.className = columns >= 3 ? 'codi-table-scroll codi-table-wide' : 'codi-table-scroll';
    frame.tabIndex = 0;
    frame.setAttribute('role', 'region');
    frame.setAttribute('aria-label', columns >= 3 ? '표, 옆으로 밀어 보기' : '표');
    frame.append(table);
    return frame;
  }
  const QUOTE = /^\s*>/;
  // Consecutive 「>」 lines are one quote box; an empty 「>」 line starts a new paragraph inside it.
  // The box text (without 「>」 and **) goes to options.quoteActions so the page can add copy/share buttons.
  function quote(element, lines, options, links) {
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
      inline(paragraph, line, links);
    }
    const text = plain.join('\n').trim();
    if (!text) return;
    element.append(box);
    if (typeof options?.quoteActions === 'function') options.quoteActions(box, text);
  }
  function render(element, text, options) {
    const lines = text.split(/\r?\n/);
    const links = new Map();
    for (let i=0; i<lines.length;) {
      const line = lines[i++];
      if (!line.trim()) continue;
      const fence = /^\s*(`{3,}|~{3,})/.exec(line);
      if (fence) {
        const code = document.createElement('code'), pre = document.createElement('pre');
        const block = [];
        const close = new RegExp('^\\s*' + fence[1][0] + '{' + fence[1].length + ',}\\s*$');
        while (i < lines.length && !close.test(lines[i])) block.push(lines[i++]);
        if (i < lines.length) i++;
        code.textContent = block.join('\n'); pre.append(code); element.append(pre);
        continue;
      }
      const heading = /^ {0,3}(#{1,6})\s+(.+?)\s*#*\s*$/.exec(line);
      if (heading) {
        const title = document.createElement('h' + heading[1].length);
        inline(title, heading[2], links); element.append(title);
        continue;
      }
      if (QUOTE.test(line)) {
        const block = [line];
        while (i<lines.length && QUOTE.test(lines[i])) block.push(lines[i++]);
        quote(element, block, options, links);
        continue;
      }
      if (line.includes('|') && i<lines.length && lines[i].includes('|') && cells(lines[i]).every(v => /^:?-{3,}:?$/.test(v))) {
        const table = document.createElement('table');
        const row = table.createTHead().insertRow();
        const header = cells(line);
        for (const value of header) { const th = document.createElement('th'); th.scope='col'; inline(th,value,links); row.append(th); }
        i++;
        const body = table.createTBody();
        while(i<lines.length && lines[i].includes('|')) {
          const tr=body.insertRow();
          for(const value of cells(lines[i++])) inline(tr.insertCell(),value,links);
        }
        element.append(tableFrame(table, header.length));
        continue;
      }
      const list = /^\s*(?:[-*+] |\d+[.)] )/.exec(line);
      if (list) {
        const numbered=/\d/.test(list[0]);
        const pattern=numbered ? /^\s*\d+[.)] / : /^\s*[-*+] /;
        const items=document.createElement(numbered?'ol':'ul');
        let value=line;
        do {
          const li=document.createElement('li'); inline(li,value.replace(pattern,''),links); items.append(li);
          if(i===lines.length || !pattern.test(lines[i])) break;
          value=lines[i++];
        } while(true);
        element.append(items);
      } else {
        const p=document.createElement('p'); inline(p,line,links); element.append(p);
      }
    }
  }
  root.codiMessageMarkup = render;
  root.codiMessageMarkup.tableFrame = tableFrame;
})(globalThis);
