(function (root) {
  'use strict';
  /** 응답 머리말의 파일 이름에서 화면 제목을 얻는다. */
  function fileTitle(disposition) {
    const m = /filename\*=UTF-8''([^;]+)/i.exec(disposition || '');
    if (!m) return '자료 보기';
    try { return decodeURIComponent(m[1]).replace(/\.pdf$/i, ''); } catch (e) { return '자료 보기'; }
  }
  /** 화면 폭과 화소 밀도에 맞는 배율. 확대해도 읽히게 조금 크게 그리되 휴대폰 메모리를 넘기지 않는다. */
  function drawScale(pageWidth, cssWidth, ratio) {
    return Math.min(cssWidth * Math.max(ratio || 1, 1) * 1.6, 1800) / pageWidth;
  }

  async function open(doc, win) {
    const $ = (id) => doc.getElementById(id);
    const pages = $('pages');
    $('back').onclick = () => { if (win.history.length > 1) win.history.back(); else win.location.href = '/'; };
    try {
      const res = await win.fetch(win.location.pathname, { credentials: 'same-origin', headers: { Accept: 'application/pdf, application/json' } });
      if (!res.ok || !(res.headers.get('content-type') || '').includes('pdf')) {
        const body = await res.json().catch(() => ({}));
        $('save').hidden = true; $('save').style.display = 'none';
        $('msg').textContent = body.message || '이 자료를 열 수 없습니다. 로그인한 뒤 다시 눌러 주세요.';
        return;
      }
      $('name').textContent = fileTitle(res.headers.get('content-disposition'));
      doc.title = $('name').textContent + ' | F2R';
      const lib = win.pdfjsLib;
      lib.GlobalWorkerOptions.workerSrc = '/vendor/pdfjs/pdf.worker.min.js';
      const pdf = await lib.getDocument({ data: new Uint8Array(await res.arrayBuffer()), isEvalSupported: false }).promise;
      const size = (await pdf.getPage(1)).getViewport({ scale: 1 });
      $('count').textContent = '1 / ' + pdf.numPages;
      $('msg').remove();

      const draw = async (box) => {
        if (box.drawing) return;
        box.drawing = true;
        const page = await pdf.getPage(Number(box.dataset.no));
        const base = page.getViewport({ scale: 1 });
        box.style.aspectRatio = base.width + ' / ' + base.height;
        const view = page.getViewport({ scale: drawScale(base.width, box.clientWidth, win.devicePixelRatio) });
        const canvas = doc.createElement('canvas');
        canvas.width = Math.floor(view.width); canvas.height = Math.floor(view.height);
        await page.render({ canvasContext: canvas.getContext('2d'), viewport: view }).promise;
        if (box.near) box.replaceChildren(canvas);
        box.drawing = false;
      };
      // 가까운 쪽만 그리고 멀어진 쪽은 비워, 쪽수가 많아도 휴대폰이 멈추지 않게 한다.
      const near = new win.IntersectionObserver((list) => list.forEach(({ target, isIntersecting }) => {
        target.near = isIntersecting;
        if (isIntersecting) { if (!target.firstChild) draw(target).catch(() => { target.drawing = false; }); }
        else target.replaceChildren();
      }), { rootMargin: '1500px 0px' });
      const now = new win.IntersectionObserver((list) => list.forEach(({ target, isIntersecting }) => {
        if (isIntersecting) $('count').textContent = target.dataset.no + ' / ' + pdf.numPages;
      }), { rootMargin: '-45% 0px -54% 0px' });
      for (let no = 1; no <= pdf.numPages; no++) {
        const box = doc.createElement('div');
        box.className = 'page'; box.dataset.no = no;
        box.setAttribute('role', 'img'); box.setAttribute('aria-label', no + '쪽');
        box.style.aspectRatio = size.width + ' / ' + size.height;
        pages.append(box); near.observe(box); now.observe(box);
      }
    } catch (e) {
      const msg = $('msg') || pages.appendChild(doc.createElement('p'));
      msg.id = 'msg';
      msg.textContent = '화면에 펼치지 못했습니다. 위의 「저장」을 눌러 열어 주세요.';
    }
  }

  if (typeof module !== 'undefined' && module.exports) module.exports = { fileTitle, drawScale };
  else open(root.document, root);
})(typeof window === 'undefined' ? globalThis : window);
