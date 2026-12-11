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
    if (caption) t.append(element('caption',caption));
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
  // 제작 현황(문제제작 대기열): 막대·단계 표 대신 「무엇이 몇 건, 실패는 무엇이 왜, 다음에 할 일」을 글로(원장 2026-12-11).
  const FAILED_JOB='실패한 작업', OPEN=['접수','승인 대기','제작 대기','콘티','제작 중','검수'];
  function productionSummary(rows) {
    const counts=rows.filter(r=>Number.isSafeInteger(r.value) && r.value>0);
    const total=counts.reduce((sum,r)=>sum+r.value,0);
    const failures=rows.filter(r=>r.label===FAILED_JOB && r.detail).map(r=>r.detail);
    const done=counts.find(r=>r.label==='완료')?.value || 0;
    const failed=counts.find(r=>r.label==='실패')?.value || 0;
    const open=counts.filter(r=>OPEN.includes(r.label)).reduce((sum,r)=>sum+r.value,0);
    const parts=counts.map(r=>r.label+' '+r.value+'건');
    let headline='최근 맡긴 문제제작 '+total+'건: '+parts.join(' · ');
    if (total && done===total) headline='문제제작 '+total+'건 모두 완료';
    if (!total) headline='진행 중인 문제제작이 없어요.';
    const steps=[];
    if (open) steps.push('진행 중인 '+open+'건은 끝나면 제작 현황판에 올라와요.');
    if (done && done!==total) steps.push('완료된 '+done+'건은 「결과 보기」에서 내려받거나 학생 풀이 페이지 게시를 승인할 수 있어요.');
    if (failed) steps.push(failures.length ? '실패한 '+failed+'건은 아래 이유를 보고 고쳐서 다시 맡기면 돼요.'
      : '실패한 '+failed+'건의 이유는 「결과 보기」에서 확인하고 다시 맡기면 돼요.'); // 이유 줄이 없는 지난 대화 카드
    return {headline,steps,failures,total,open,collapsed:Boolean(total) && done===total};
  }
  function factoryLink() {
    const a=element('a','결과 보기'); a.href='/dashboard/factory'; return a;
  }
  function production(card,view) {
    const info=productionSummary(view.rows);
    if (info.collapsed) {
      // 모두 끝났고 할 일이 없으면 한 줄로 접는다.
      card.classList.add('codi-view-line');
      const line=element('p',info.headline+' · ');
      line.append(factoryLink());
      card.append(line);
      return;
    }
    card.append(element('h3',view.title),element('p',info.headline));
    for (const step of info.steps) card.append(element('p',step));
    if (info.failures.length) {
      const list=element('ul'); list.className='codi-view-failures'; list.setAttribute('aria-label','실패한 작업');
      for (const line of info.failures) list.append(element('li',line));
      card.append(list);
    }
    if (info.total) card.append(factoryLink());
  }
  if (typeof module !== 'undefined' && module.exports) module.exports = { productionSummary };
  if (typeof window === 'undefined') return;
  window.CodiViewCards = {productionSummary, render(view,field) {
    if (!types.has(view?.type) || !Array.isArray(view.rows)) return null;
    const card=element('section');
    card.className='codi-view-card'; card.setAttribute('aria-label',view.title);
    const queue=view.type==='LECTURE_STATUS' && view.rows[0]?.label!=='현재 단계';
    if (queue) production(card,view);
    else card.append(element('h3',view.title));
    function unit(r) {
      if(view.type==='TUITION_VIEW') return r.label==='미납 인원' ? '명' : '원';
      return ['LEDGER_VIEW','LEDGER_REVIEW'].includes(view.type) ? '원' : '';
    }
    let bars=view.rows.filter(r=>Number.isSafeInteger(r.value));
    if(view.type==='TUITION_VIEW') bars=bars.filter(r=>unit(r)==='원');
    if(view.type==='GRADING_VIEW') bars=bars.filter(r=>r.label.endsWith('오답'));
    if (['TUITION_VIEW','GRADING_VIEW'].includes(view.type) && bars.length) card.append(chart(bars,false));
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
    else if(queue) { /* production()이 글로 그렸다 */ }
    else if(view.rows.length) card.append(table(view.rows,null,unit)); // 제목(h3)을 표 제목으로 한 번 더 쓰지 않는다
    else card.append(element('p','조회한 항목이 없어요.'));
    if(Array.isArray(view.series) && view.series.length) {
      card.append(chart(view.series,true),table(view.series,'월별 남은 돈',()=> '원'));
    }
    let actions=view.actions || [];
    // 지난 대화에 저장된 카드에도 「완성 알림」이 남아 있다. 진행 중인 작업이 없으면 보이지 않는다.
    if (queue) { const info=productionSummary(view.rows); actions=info.collapsed ? [] : actions.filter(a=>a.label!=='완성 알림' || info.open); }
    for(const action of actions.slice(0,2)) { // 카드 단추는 두 개까지(codi_ui.css)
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
