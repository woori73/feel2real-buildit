(() => {
  const panel=document.getElementById('phonePanel');
  if (!panel) return;
  const form=document.getElementById('phoneForm');
  async function update(remove) {
    const path=location.pathname + '/parent-phone' + (remove ? '/delete' : '');
    const status=panel.querySelector('[role=status]');
    try {
      const response=await fetch(path,{method:'POST',cache:'no-store',headers:{'Content-Type':'application/json','X-F2R-CSRF':panel.dataset.csrf},
        body:JSON.stringify(remove ? {} : {phone:form.elements.phone.value,consent:form.elements.consent.checked})});
      if(response.ok) { form.reset(); location.reload(); return; }
      status.textContent=response.status===429?'10분 후 다시 시도해 주세요.':response.status===503?'학부모 번호 기능 준비 중':'번호 또는 청구 링크를 확인해 주세요.';
    } catch { status.textContent='연결을 확인하고 다시 시도해 주세요.'; }
  }
  form.addEventListener('submit',e=>{e.preventDefault();update(false);});
  document.getElementById('erasePhone')?.addEventListener('click',()=>update(true));
})();
