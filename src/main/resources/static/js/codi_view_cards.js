(() => {
  'use strict';
  const types = new Set(['ATTENDANCE_VIEW','TUITION_VIEW','GRADING_VIEW','LEDGER_VIEW','LEDGER_REVIEW','SUPPORT_LIST','LECTURE_STATUS','SCREEN_FIND']);
  function element(tag, value) {
    const node = document.createElement(tag);
    if (value != null) node.textContent = String(value);
    return node;
  }
  function svgNode(tag, attributes) {
    const node = document.createElementNS('http://www.w3.org/2000/svg',tag);
    for (const [key,value] of Object.entries(attributes)) node.setAttribute(key,String(value));
    return node;
  }
  function chart(rows, trend) {
    if (!rows.length) return null;
    const values = rows.map(r => r.value);
    const lo = Math.min(0,...values), hi = Math.max(0,...values), span = hi-lo || 1;
    const height = trend ? 76 : rows.length*15;
    const svg = svgNode('svg',{viewBox:'0 0 240 '+height, 'aria-hidden':'true',focusable:'false'});
    if (trend) {
      const points = values.map((v,i) => [5+230*i/Math.max(1,values.length-1),70-64*(v-lo)/span]);
      svg.append(svgNode('polyline',{points:points.map(p=>p.join(',')).join(' '),fill:'none',stroke:'currentColor','stroke-width':2}));
      points.forEach(([cx,cy])=>svg.append(svgNode('circle',{cx,cy,r:3,fill:'currentColor'})));
    } else {
      values.forEach((v,i) => svg.append(svgNode('rect',{
        x:235*(Math.min(0,v)-lo)/span, y:i*15+2, width:235*Math.abs(v)/span, height:9, rx:3, fill:'currentColor'
      })));
    }
    return svg;
  }
  function table(rows, caption, unit) {
    const t=element('table');
    t.append(element('caption',caption));
    for (const r of rows) {
      const tr=element('tr'), th=element('th',r.label), value=element('td');
      th.scope='row';
      if (Number.isSafeInteger(r.value)) value.append(element('strong',r.value.toLocaleString('ko-KR')+unit(r)));
      if (r.detail) value.append(element('span',r.detail));
      if (r.url && /^\/(?!\/)/.test(r.url)) {
        // 화면 찾기: 같은 사이트 안 화면만 「열기」로 연다.
        const url=new URL(r.url,location.origin);
        if (url.origin===location.origin) { const a=element('a','열기'); a.href=url.href; value.append(a); }
      } else if (r.url) {
        const a=element('a','공고 보기');
        try {
          const url=new URL(r.url);
          if (url.protocol==='https:' && ['www.bizinfo.go.kr','bizinfo.go.kr'].includes(url.hostname)) {
            a.href=url.href; a.target='_blank'; a.rel='noopener noreferrer'; value.append(a);
          }
        } catch { /* malformed links are optional */ }
      }
      tr.append(th,value); t.append(tr);
    }
    return t;
  }
  function roster(students) {
    const list=element('ul');
    list.className='codi-attendance-students';
    for(const student of students) {
      const li=element('li');
      li.append(element('span',student.displayName),element('span',student.status));
      if(student.time) li.append(element('time',student.time));
      list.append(li);
    }
    return list;
  }

  function dailySheet(card,sheet) {
    card.append(element('time',sheet.date));
    if(sheet.notice) card.append(element('p',sheet.notice));
    if(Array.isArray(sheet.students)) card.append(roster(sheet.students));
    for(const group of sheet.groups || []) {
      const details=element('details');
      const summary=element('summary',group.className);
      summary.append(element('span','등원 '+group.present+' (지각 '+group.late+') · 결석 '+group.absent+' · 미기록 '+group.unrecorded));
      details.append(summary,roster(group.students));
      card.append(details);
    }
    if(!sheet.students?.length && !sheet.groups?.length && !sheet.notice)
      card.append(element('p','조회한 출결이 없어요.'));
  }
  window.CodiViewCards = {render(view,field) {
    if (!types.has(view?.type) || !Array.isArray(view.rows)) return null;
    const card=element('section');
    card.className='codi-view-card'; card.setAttribute('aria-label',view.title);
    card.append(element('h3',view.title));
    function unit(r) {
      if(view.type==='TUITION_VIEW') return r.label==='미납 인원' ? '명' : '원';
      return ['LEDGER_VIEW','LEDGER_REVIEW'].includes(view.type) ? '원' : '';
    }
    let bars=view.rows.filter(r=>Number.isSafeInteger(r.value));
    if(view.type==='TUITION_VIEW') bars=bars.filter(r=>unit(r)==='원');
    if(view.type==='GRADING_VIEW') bars=bars.filter(r=>r.label.endsWith('오답'));
    if (['TUITION_VIEW','GRADING_VIEW','LECTURE_STATUS'].includes(view.type) && bars.length) card.append(chart(bars,false));
    if (view.type==='LECTURE_STATUS' && view.rows[0]?.label==='현재 단계') {
      const current=view.rows[0].detail;
      const stages=['접수','제작 중','검수','완료'];
      if (['승인 대기','콘티','제작 대기'].includes(current)) stages.splice(1,0,current);
      if (stages.includes(current)) {
        const progress=element('ol');
        progress.className='codi-view-progress'; progress.setAttribute('aria-label','제작 단계');
        for(const stage of stages) {
          const li=element('li',stage);
          if(stage===current) li.setAttribute('aria-current','step');
          progress.append(li);
        }
        card.append(progress);
      }
    }
    if(view.type==='ATTENDANCE_VIEW' && view.attendance) dailySheet(card,view.attendance);
    else if(view.rows.length) card.append(table(view.rows,view.title,unit));
    else card.append(element('p','조회한 항목이 없어요.'));
    if(Array.isArray(view.series) && view.series.length) {
      card.append(chart(view.series,true),table(view.series,'월별 남은 돈',()=> '원'));
    }
    for(const action of (view.actions || []).slice(0,2)) { // 카드 단추는 두 개까지(codi_ui.css)
      const button=element('button',action.label);
      button.type='button';
      button.addEventListener('click',()=>{
        if(field.disabled || field.readOnly) return;
        field.value=action.fill;
        delete field.dataset.voiceDraft;
        field.dispatchEvent(new Event('input',{bubbles:true}));
        field.focus();
      });
      card.append(button);
    }
    return card;
  }};
})();
