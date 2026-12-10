// Only text, emphasis, lists, tables, quotes and https links. Model output never becomes HTML.
(function (root) {
  'use strict';
  const LINK = /(!?\[[^\]\n]+\]\((?:[^\s()]|\([^\s()]*\))+\)|`[^`\n]+`|\*\*[^*\n]+\*\*|(?:https?:\/\/|www\.)[^\s<>()\[\]"'`]+)/g;
  const APP_LINK = /^(?:\/codi\/(?:agent\/connect|settings|setup|memories|work-screen\/[\da-f-]{36})|\/codi|\/dashboard\/parent-notices|\/pay\/[\w-]+)(?:[?#].*)?$/;
  const INTERNAL = /(?:^|\/)(?:api|mcp)(?:\/|$)/i;

  function appendLink(element, label, address, links, named) {
    const origin = typeof location !== 'undefined' ? location.origin : 'https://example.invalid';
    try {
      const relative = address.startsWith('/');
      if (relative && !APP_LINK.test(address)) return;
      const url = new URL(address.startsWith('www.') ? 'https://' + address : address, origin);
      if (!['http:', 'https:'].includes(url.protocol) || url.username || url.password || INTERNAL.test(url.pathname)) return;
      const href = relative ? url.pathname + url.search + url.hash : url.href;
      const visible = label && !/^(?:https?:\/\/|www\.)/i.test(label) ? label :
        url.pathname === '/dashboard/parent-notices' ? '안내문 열기' :
        url.pathname.startsWith('/pay/') ? '결제 화면' : '출처 보기';
      const prior = links.get(url.href);
      if (prior) {
        if (named && !prior.named) prior.anchor.textContent = visible;
        return;
      }
      const anchor = document.createElement('a');
      anchor.className = 'codi-message-link';
      anchor.href = href;
      anchor.textContent = visible;
      if (url.origin !== origin) { anchor.target = '_blank'; anchor.rel = 'noopener noreferrer'; }
      links.set(url.href, { anchor, named });
      element.append(anchor);
    } catch (_) { /* An invalid or credential-bearing destination never becomes a link. */ }
  }

  function inline(element, text, links) {
    for (const part of text.split(LINK)) {
      if (!part) continue;
      if (part.startsWith('**') && part.endsWith('**')) {
        const strong = document.createElement('strong');
        inline(strong, part.slice(2, -2), links);
        element.append(strong);
      } else if (part.startsWith('`') && part.endsWith('`')) {
        const code = document.createElement('code');
        code.textContent = part.slice(1, -1);
        element.append(code);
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
        for (const value of cells(line)) { const th = document.createElement('th'); th.scope='col'; inline(th,value,links); row.append(th); }
        i++;
        const body = table.createTBody();
        while(i<lines.length && lines[i].includes('|')) {
          const tr=body.insertRow();
          for(const value of cells(lines[i++])) inline(tr.insertCell(),value,links);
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
})(globalThis);
