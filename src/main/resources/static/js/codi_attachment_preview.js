(function () {
  'use strict';
  const dialog = document.getElementById('codiAttachmentDialog');
  const content = dialog.querySelector('.codi-attachment-content');
  const caption = dialog.querySelector('h2');
  const pageNumber = dialog.querySelector('output');
  const previous = dialog.querySelector('[data-page="-1"]');
  const next = dialog.querySelector('[data-page="1"]');
  const counts = new WeakMap(), storedPdf = new WeakMap();
  let library, documentTask, drawing, page = 1, generation = 0;

  const isPdf = file => file.type === 'application/pdf' || /\.pdf$/i.test(file.name);
  const sheetKind = file => file?.name?.match(/\.(xlsx|xls|csv)$/i)?.[1]?.toUpperCase() || null;
  async function pdfDocument(file) {
    if (!library) library = new Promise((resolve, reject) => {
      const script = document.createElement('script');
      script.src = '/vendor/pdfjs/pdf.min.js';
      script.onload = () => {
        const pdf = window.pdfjsLib;
        pdf.GlobalWorkerOptions.workerSrc = '/vendor/pdfjs/pdf.worker.min.js';
        resolve(pdf);
      };
      script.onerror = () => { library = null; script.remove(); reject(Error('PDF')); };
      document.head.append(script);
    });
    const pdf = await library;
    return pdf.getDocument({data: new Uint8Array(await file.arrayBuffer()), isEvalSupported:false,
      useSystemFonts:true, disableFontFace:true}).promise;
  }
  function countPages(file) {
    if (!counts.has(file)) counts.set(file, pdfDocument(file).then(async doc => {
      try { return doc.numPages; } finally { await doc.destroy(); }
    }).catch(() => null));
    return counts.get(file);
  }
  async function thumbnail(file) {
    let bitmap, doc;
    if (sheetKind(file)) return null;
    try {
      const canvas = document.createElement('canvas');
      let pages;
      if (isPdf(file)) {
        doc = await pdfDocument(file);
        pages = doc.numPages;
        const first = await doc.getPage(1), size = first.getViewport({scale:1});
        const viewport = first.getViewport({scale:Math.min(1,320 / Math.max(size.width,size.height))});
        canvas.width = Math.max(1,Math.ceil(viewport.width)); canvas.height = Math.max(1,Math.ceil(viewport.height));
        await first.render({canvasContext:canvas.getContext('2d'),viewport}).promise;
      } else {
        bitmap = await createImageBitmap(file);
        const scale = Math.min(1,320 / Math.max(bitmap.width,bitmap.height));
        canvas.width = Math.max(1,Math.round(bitmap.width*scale)); canvas.height = Math.max(1,Math.round(bitmap.height*scale));
        canvas.getContext('2d').drawImage(bitmap,0,0,canvas.width,canvas.height);
      }
      const blob = await new Promise(resolve => canvas.toBlob(resolve,'image/webp',0.8));
      return blob && {blob, pdfName:pages ? file.name : null, pages};
    } catch (_) { return null; }
    finally { bitmap?.close(); if (doc) await doc.destroy(); }
  }
  function fromThumbnail(record) {
    if (!record?.blob) return null;
    if (record.pdfName) storedPdf.set(record.blob,record);
    return record.blob;
  }
  function photo(file, label) {
    const image = document.createElement('img');
    image.alt = label;
    image.src = URL.createObjectURL(file);
    return image;
  }
  function release(node) {
    for (const img of node.querySelectorAll('img[src^="blob:"]')) URL.revokeObjectURL(img.src);
  }
  function closePreview() {
    generation++;
    drawing?.cancel(); drawing = null;
    if (documentTask) { void documentTask.destroy(); documentTask = null; }
    release(content); content.replaceChildren();
  }
  async function drawPage() {
    const id = ++generation;
    drawing?.cancel();
    const doc = documentTask;
    previous.disabled = page <= 1; next.disabled = page >= doc.numPages;
    pageNumber.textContent = page + ' / ' + doc.numPages;
    try {
      const current = await doc.getPage(page);
      if (id !== generation) return;
      const frame = current.getViewport({scale:1});
      const viewport = current.getViewport({scale:Math.min(2, 1400 / Math.max(frame.width,frame.height))});
      const canvas = document.createElement('canvas');
      canvas.width = Math.ceil(viewport.width); canvas.height = Math.ceil(viewport.height);
      content.replaceChildren(canvas);
      drawing = current.render({canvasContext:canvas.getContext('2d'),viewport});
      await drawing.promise;
    } catch (_) {
      if (id === generation) content.textContent = '이 쪽을 표시할 수 없습니다.';
    }
  }
  async function show(file, label) {
    closePreview();
    const id = generation;
    caption.textContent = label;
    dialog.querySelector('nav').hidden = true;
    if (!dialog.open) dialog.showModal();
    if (sheetKind(file)) { content.textContent = '거래내역 파일은 코디가 읽어 건수·합계로 보여 드려요.'; return; }
    if (!isPdf(file)) { content.append(photo(file,label)); return; }
    content.textContent = 'PDF를 여는 중…';
    try {
      const doc = await pdfDocument(file);
      if (id !== generation || !dialog.open) { await doc.destroy(); return; }
      documentTask = doc; page = 1;
      dialog.querySelector('nav').hidden = false;
      await drawPage();
    } catch (_) { if (id === generation) content.textContent = 'PDF를 열 수 없습니다.'; }
  }
  dialog.querySelector('[data-close]').addEventListener('click', () => dialog.close());
  dialog.addEventListener('close', closePreview);
  previous.addEventListener('click', () => { page--; void drawPage(); });
  next.addEventListener('click', () => { page++; void drawPage(); });

  function render(list, files, remove) {
    release(list); list.replaceChildren();
    list.hidden = !files.length;
    files.forEach((file, index) => {
      const item = document.createElement('li'), tile = document.createElement('button');
      if (!file) {
        item.textContent = '미리보기 만료'; item.className = 'codi-preview-expired'; list.append(item); return;
      }
      const saved = storedPdf.get(file), pdf = saved || isPdf(file);
      const label = saved?.pdfName || (pdf || sheetKind(file) ? file.name : '첨부 사진 ' + (index + 1));
      tile.type = 'button'; tile.className = 'codi-attachment-tile';
      tile.setAttribute('aria-label', label + ' 크게 보기');
      const sheet = !saved && sheetKind(file);
      if (sheet) {
        const name = document.createElement('span'), kind = document.createElement('small');
        name.textContent = file.name; kind.textContent = sheet === 'CSV' ? 'CSV' : '엑셀';
        tile.append(name,kind);
        tile.setAttribute('aria-label', file.name + ' 거래내역 파일');
      } else if (pdf) {
        const name = document.createElement('span'), pages = document.createElement('small');
        name.textContent = label; pages.textContent = 'PDF';
        tile.append(name,pages);
        void (saved ? Promise.resolve(saved.pages) : countPages(file)).then(count => { pages.textContent = count ? 'PDF · ' + count + '쪽' : 'PDF · 쪽수 확인 불가'; });
      } else tile.append(photo(file,label));
      tile.addEventListener('click', () => void show(file,label));
      item.append(tile);
      if (remove) {
        const button = document.createElement('button');
        button.type = 'button'; button.className = 'codi-photo-remove';
        button.setAttribute('aria-label', label + ' 삭제'); button.textContent = '✕';
        button.addEventListener('click', () => remove(index)); item.append(button);
      }
      list.append(item);
    });
  }
  window.codiAttachments = {render,release,thumbnail,fromThumbnail,close:() => { if (dialog.open) dialog.close(); }};
})();
