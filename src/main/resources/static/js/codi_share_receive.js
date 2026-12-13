(() => {
  const plugin = window.Capacitor?.Plugins?.CodiShare;
  if (!plugin || !window.Capacitor.isPluginAvailable?.('CodiShare')) return;
  const el = suffix => document.getElementById('codiReceive' + suffix);
  const dialog = el(''), field = el('Text'), image = el('Image'), note = el('Note');
  const add = el('Add'), dismiss = el('Dismiss'), source = el('Source');
  const sessionUrl = '/api/dashboard/codi-agent/session';
  let owner, current, objectUrl, blob, room, delegation, generation = 0, saving = false;
  const local = () => window.codiLocalAttachments;
  function reset() {
    if (dialog.open) dialog.close();
    if (objectUrl) URL.revokeObjectURL(objectUrl);
    image.removeAttribute('src');
    objectUrl = blob = current = delegation = room = null;
    field.value = '';
  }
  function privacy() {
    const contact = window.codiChatPrivacy?.hasMobileNumber(field.value)
      || /\d{6}[- ]?[1-8]\d{6}|[\w.+-]+@[\w.-]+\.[a-z]+/i.test(field.value);
    const person = /학생|학부모|어머님|아버님|보호자|원생/.test(field.value);
    note.textContent = blob || person || contact
      ? '학생·학부모 이름이나 연락처가 보이면 먼저 가려 주세요.'
      : '대화에 저장하기 전에 내용과 개인정보를 확인해 주세요.';
    const tooLong = source.value !== '공유 자료' && field.value.length > 4000;
    if (tooLong) note.textContent = '비서 답을 비교할 부분을 4000자 이내로 골라 주세요.';
    add.disabled = !source.value || !!contact || tooLong || (!blob && !field.value.trim());
  }
  async function show() {
    if (!owner || saving) return;
    const epoch = generation;
    try {
      const item = await plugin.peek();
      if (epoch !== generation || !item.id || current?.id === item.id) return;
      reset();
      current = item;
      if (item.document) {
        // 공유받은 거래내역·PDF 파일: 확인 창 없이 입력창 첨부에 붙인다. 원장이 「장부에 넣어줘」처럼 한마디와 함께 보낸다.
        const types = {pdf:'application/pdf', csv:'text/csv', xls:'application/vnd.ms-excel',
          xlsx:'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'};
        const ext = types[item.extension] ? item.extension : null;
        const status = document.getElementById('codiWorkStatus');
        let added = false;
        if (ext) {
          const bytes = Uint8Array.from(atob(item.document), c => c.charCodeAt(0));
          added = window.codiAttachFile?.(new File([bytes], '공유 파일.' + ext, {type:types[ext]})) === true;
        }
        await plugin.dismiss({id:item.id});
        if (epoch === generation && current === item) current = null;
        status.textContent = added ? '공유받은 파일을 붙였어요. 할 일을 적어 보내 주세요.'
          : '공유받은 파일을 붙이지 못했어요. 엑셀·CSV·PDF 10MB까지 받을 수 있어요.';
        void show();
        return;
      }
      if (item.recording) {
        await window.codiMeeting.receive(item,async () => {
          if(current===item && generation===epoch) await cancel();
        });
        return;
      }
      const response = await fetch(sessionUrl, {cache:'no-store'});
      if (!response.ok) throw Error();
      const session = await response.json();
      const lastRoom = session.conversations.at(-1)?.conversationId || null;
      const link = lastRoom ? await local().read(owner,'delegation/' + lastRoom) : null;
      if (epoch !== generation || current !== item) return;
      room = lastRoom; delegation = link;
      if (item.image) {
        const bytes = Uint8Array.from(atob(item.image), c => c.charCodeAt(0));
        blob = new Blob([bytes], {type:item.mime});
        objectUrl = URL.createObjectURL(blob);
        image.src = objectUrl;
        delete item.image;
      }
      field.hidden = !!blob || !!item.error;
      image.hidden = !blob;
      field.value = item.text || '';
      // 방금 외부 AI 비서 앱으로 넘긴 뒤 돌아온 글이면 그 비서를 먼저 골라 둔다(원장이 바꿀 수 있다).
      source.value = link && !blob && !item.error && item.handoff && !link[item.handoff] ? item.handoff : '공유 자료';
      for (const option of source.querySelectorAll('[data-delegation]')) option.remove();
      let matches = {choices:[],selected:null};
      if (!blob && !item.error && item.origin !== 'selection' && lastRoom && window.codiDelegations)
        matches = await window.codiDelegations.incoming(owner,lastRoom);
      if (epoch !== generation || current !== item) return;
      for (const r of matches.choices) {
        const option = new Option('비서 ' + r.slot + ' · ' + r.summary + ' · ' + new Date(r.sent).toLocaleTimeString('ko-KR'),r.id);
        option.dataset.delegation = ''; source.add(option);
      }
      for (const option of source.options) {
        if (option.value === '비서 A' || option.value === '비서 B')
          option.hidden = option.disabled = matches.choices.length > 0 || !link;
      }
      if (matches.choices.length) {
        if (!matches.selected) {
          const prompt = new Option('연결할 위임 또는 일반 자료를 고르세요','');
          prompt.dataset.delegation = ''; prompt.disabled = true; source.add(prompt,0);
        }
        source.value = matches.selected || '';
        el('SourceLabel').hidden = false;
      } else el('SourceLabel').hidden = !link || !!blob || !!item.error;
      el('Title').textContent = blob ? '공유받은 사진' : item.origin === 'selection' ? '선택한 글 · 코디에게' : '공유받은 글';
      privacy();
      if (item.error) { add.disabled = true; note.textContent = item.error; }
      if (matches.selected && !add.disabled && item.origin === 'share'
          && !/학생|학부모|어머님|아버님|보호자|원생|장부|수납|계좌|성적|출결/.test(field.value)) {
        // The owner has already shared this result into Codi. Review is read-only.
        dialog.showModal();
        await add.onclick();
      } else dialog.showModal();
    } catch (_) {
      if (epoch === generation && !dialog.open) {
        reset();
        document.getElementById('codiWorkStatus').textContent = '공유 자료를 열지 못했어요. 다시 열어 주세요.';
      }
    }
  }
  field.oninput = source.onchange = privacy;
  async function cancel() {
    if (saving || !current) return;
    const id = current.id;
    ++generation; reset();
    await plugin.dismiss({id});
    void show();
  }
  dialog.oncancel = event => { event.preventDefault(); void cancel(); };
  dismiss.onclick = cancel;
  add.onclick = async () => {
    if (saving || !current || add.disabled) return;
    saving = true; add.disabled = dismiss.disabled = true; field.readOnly = source.disabled = true;
    const epoch = generation, account = owner, id = current.id;
    try {
      const kind = source.value;
      if (source.selectedOptions[0]?.hasAttribute('data-delegation')) {
        await window.codiDelegations.review(account,room,kind,id,field.value.trim());
        if (epoch !== generation || owner !== account) return;
        await plugin.dismiss({id}); reset(); return;
      }
      const peer = kind === '비서 A' ? '비서 B' : '비서 A';
      const material = {source:kind, peerRequestId:kind !== '공유 자료' ? delegation?.[peer] || null : null};
      const request = {requestId:id, conversationId:room, message:blob ? '공유받은 사진' : '공유받은 글\n' + field.value.trim(),
        sharedMaterial:material};
      let upload, thumb;
      if (blob) {
        request.attachmentSources = [null];
        upload = await window.codiPhotoRequest(request, blob);
        thumb = await window.codiAttachments.thumbnail(blob);
        if (!thumb) throw Error();
      }
      if (epoch !== generation || owner !== account) return;
      const response = await fetch('/api/dashboard/codi-agent/conversation', {method:'POST',
        ...(upload || {headers:{'Content-Type':'application/json'},body:JSON.stringify(request)})});
      if (!response.ok) throw Error();
      if (epoch !== generation || owner !== account) return;
      if (thumb) await local().sent(account,id,[thumb]);
      if (kind !== '공유 자료') await local().delegation(account,room,delegation.cardId,kind,id);
      await plugin.dismiss({id});
      if (epoch !== generation || owner !== account) return;
      reset();
      window.dispatchEvent(new CustomEvent('codi-session',{detail:{principal:account}}));
    } catch (_) {
      if (epoch === generation) note.textContent = '추가하지 못했어요. 내용을 확인하고 다시 눌러 주세요.';
    } finally {
      saving = false; dismiss.disabled = field.readOnly = source.disabled = false;
      add.disabled = false;
      void show();
    }
  };
  window.addEventListener('codi-session', event => {
    const next = event.detail?.principal || null;
    if (owner && owner !== next) { void plugin.forget(); ++generation; reset(); }
    owner = next;
    void show();
  });
  plugin.addListener('incoming',show);
  window.addEventListener('pageshow',show);
})();
