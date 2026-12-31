// 금융감독원 민원을 정해진 순서로 함께 채운다(원장 지시 2026-12-27 「누르면 코디 토큰이 나가면 안 돼」). AI를 부르지 않는다.
// 앞쪽 화면(신청 → 사실확인 → 동의 → 개인정보)은 2026-12-27 실제 화면을 휴대폰 폭으로 보고 적었다. 본인인증 뒤 화면은 카페 안내(#2961)
// 14단계를 따르며, 화면이 다르면 누르지 않고 할 일만 알려 준다. 본인인증·주소·비밀번호·마지막 [등록]은 사용자가 직접 한다.
(function (root) {
  'use strict';
  const HOW = { call: '전화', sms: '문자', visit: '방문', law: '법적 조치를 하겠다는 연락' };

  /** 민원 글. 사용자가 고르거나 쓴 사실만 넣고 위법이라고 단정하지 않는다. */
  function complaint(d) {
    const who = (d.company || '').trim() || '○○카드';
    const applied = d.stage === 'after';
    const how = (d.how || []).map((h) => HOW[h]).filter(Boolean).join(', ');
    const facts = ['추심한 곳: ' + who, d.agent?.trim() && '담당자와 연락처: ' + d.agent.trim(),
      (d.when?.trim() || how) && '받은 연락: ' + [d.when?.trim(), how].filter(Boolean).join(' · ')].filter(Boolean);
    return {
      title: (who + ' 채권추심 중단 요청').slice(0, 40),
      gist: '새출발기금 ' + (applied ? '신청 뒤 심사 중' : '신청 준비 중') + '인데 ' + who + '의 추심이 이어져 심신이 지치고 정상적인 생활이 어렵습니다. 추심 중단과 확인을 요청합니다.',
      body: [
        '저는 새출발기금 채무조정을 ' + (applied ? '신청해 심사를 기다리고 있습니다.' : '신청하려고 준비하고 있습니다.') + ' 채무를 성실히 갚으려는 뜻이 있습니다.',
        facts.map((f, i) => (i + 1) + '. ' + f).join('\n'),
        d.extra?.trim(),
        // 하소연과 부탁(원장 지시 2026-12-27). 회원이 내기 전에 읽고 고칠 수 있다.
        '빚과 계속되는 추심으로 몸과 마음이 많이 지쳐 정상적인 생활을 하기 어렵습니다. 추심 연락이 올 때마다 가슴이 뛰고 불안해서 하루하루 생활하기가 힘듭니다.',
        '위 추심이 적절한 절차인지 확인해 주시고, 채무조정이 진행되는 동안 추심 연락과 법적 조치를 멈추도록 조치해 주시기 바랍니다.',
        '제가 채무조정을 무사히 마치고 다시 일상에 전념할 수 있도록 금융감독원에서 꼭 도와주시기를 간곡히 부탁드립니다.',
      ].filter(Boolean).join('\n\n'),
    };
  }

  /** 신용보증재단·신용보증기금은 금융감독원 소관이 아니다. */
  const elsewhere = (company) => /신용보증|신보|지역신보/.test(company || '');

  /** 전화번호를 칸 셋에 넣을 모양으로 나눈다. 모양이 다르면 null. */
  function phoneParts(phone) {
    const m = /^(01\d)(\d{3,4})(\d{4})$/.exec((phone || '').replace(/\D/g, ''));
    return m && [m[1], m[2], m[3]];
  }

  const clean = (text) => (text || '').replace(/\s+/g, ' ').trim();
  const button = (page, pattern) => page.elements.filter((e) => /^(button|link)$/.test(e.role) && pattern.test(clean(e.name))).pop();
  const box = (page, pattern) => page.elements.find((e) => /^(textbox|combobox)$/.test(e.role) && e.type !== 'password' && pattern.test(clean(e.name)));
  /** 실제 화면의 칸 이름(name·id)으로 찾는다. 같은 이름표가 둘인 칸(휴대폰번호)도 헷갈리지 않는다. */
  const field = (page, name) => page.elements.find((e) => e.field === name && !/^(radio|checkbox)$/.test(e.role));
  const choice = (page, name, value) => page.elements.find((e) => e.field === name && e.choice === value);
  const click = (e) => ({ click: e.ref });
  const type = (e, text) => ({ type: e.ref, text });
  const pick = (page, name, value) => { const e = choice(page, name, value); return e && e.value !== 'checked' ? [click(e)] : []; };

  /** 개인정보 화면에 넣을 것: 사용자가 우리 양식에 적은 값만. 이미 찬 칸은 건드리지 않는다. */
  function fillPerson(page, d) {
    const acts = [];
    const put = (name, text) => { const e = field(page, name); if (e && text && !(e.role === 'combobox' ? e.value === text : e.value)) acts.push(type(e, text)); };
    const answered = (name) => page.elements.some((e) => e.field === name && e.value === 'checked');
    if (d.reply && !answered('receiveYn')) acts.push(...pick(page, 'receiveYn', d.reply));
    if (d.before && !answered('rsltReceiveYn')) acts.push(...pick(page, 'rsltReceiveYn', d.before));
    put('inquiManNm', d.name?.trim());
    const phone = phoneParts(d.phone);
    if (phone) ['ddd2', 'mobile1', 'mobile2'].forEach((name, i) => put(name, phone[i]));
    const mail = /^([^@\s]+)@([^@\s]+\.[^@\s]+)$/.exec((d.email || '').trim());
    const domain = field(page, 'emailCd'), list = field(page, 'sr-email-more');
    if (mail && domain && list && !domain.value) {
      put('emailId', mail[1]);
      const known = (list.options || '').split(' | ').includes(mail[2]);
      acts.push(type(list, known ? mail[2] : '직접입력'));
      if (!known) acts.push(type(domain, mail[2]));
    }
    return acts;
  }

  /** 개인정보 화면에서 사용자가 직접 할 일을 한 가지씩. 본인인증 → 주소 → 비밀번호. */
  function own(page, verified) {
    if (!verified) return { say: '「본인인증받기」를 누르고 인증해 주세요. (1/3)', show: button(page, /본인인증/)?.ref };
    if (!field(page, 'zip1')?.value) return { say: '「주소 찾기」를 눌러 집 주소를 골라 주세요. (2/3)', show: button(page, /^주소 ?찾기/)?.ref };
    return { say: '상세주소를 쓰고, 비밀번호를 두 번 넣어 주세요. (3/3)\n대문자·소문자·숫자를 섞어 8~12자리. 결과를 볼 때 쓰니 적어 두세요.',
      show: page.elements.find((e) => e.type === 'password')?.ref, action: '다음으로' };
  }

  /** 접수가 끝난 화면이면 접수번호(없으면 빈 글), 아니면 null. */
  function receipt(text) {
    const number = /접수\s?번호\s*[:：]?\s*([0-9A-Z][0-9A-Z-]{5,})/i.exec(text);
    return number ? number[1] : /민원(이|신청이)?\s*(정상적으로\s*)?(접수|등록)\s?(되었|됐)습니다/.test(text) ? '' : null;
  }

  /**
   * 지금 화면에서 할 일. acts는 앱이 차례로 하고, say·action은 아래 줄에 보인다. show는 사용자가 직접 할 칸.
   * next면 acts를 한 뒤 곧바로 다음 화면을 읽고, 아니면 사용자를 기다린다. pressed는 방금 단추를 눌렀는가,
   * verified는 본인인증 창을 다녀왔는가.
   */
  function plan(page, d, pressed, verified) {
    const text = clean(page.text), url = page.url || '';
    if (/error\.jsp/.test(url)) return { say: '금감원 화면이 끊겼어요. 처음부터 다시 열게요.', action: '다시 열기', restart: pressed };
    if (!/^https:\/\/([\w-]+\.)*fss\.or\.kr\//.test(url) || /certification/i.test(url)) {
      return /postcode|daum|kakao\.com\/.*post/.test(url) ? { say: '집 주소를 찾아 눌러 주세요.' } : { say: '본인인증을 마치면 신청 화면으로 돌아와요.' };
    }
    const got = receipt(text);
    if (got !== null && !/search\.jsp|forInsert(Select|Agre|Step1)/.test(url)) return { say: got ? '접수됐어요. 접수번호 ' + got : '접수됐어요. 화면의 접수번호를 적어 두세요.', action: '마치기', done: true, end: pressed };
    if (/search\.jsp/.test(url)) {
      const go = button(page, /^(민원신청 버튼|신청)$/);
      return go ? { say: '신청 화면으로 가고 있어요.', acts: [click(go)], next: true } : { say: '맨 아래 「신청」을 눌러 주세요.' };
    }
    if (/forInsertSelect/.test(url)) {
      // 「네」는 주민등록번호 전체를 넣어야 하고 「아니요」는 본인인증으로 대신한다(카페 안내 #2961도 「아니요」).
      const no = choice(page, 'minwonChk', 'N'), go = button(page, /^다음/);
      return no && go ? { say: '첫 질문에 답하고 있어요.', acts: [...pick(page, 'minwonChk', 'N'), click(go)], next: true }
        : { say: '「아니요」를 고르고 「다음」을 눌러 주세요.' };
    }
    if (/forInsertAgre/.test(url)) {
      const sure = button(page, /^재설정$/) && button(page, /^민원신청$/);
      if (sure) return { say: '개인정보 화면으로 가고 있어요.', acts: [click(sure)], next: true };
      const go = button(page, /^다음/), names = ['agreechkYn', 'sinfoSndYn', 'agreechkRgnoYn'];
      if (!go || !names.every((name) => choice(page, name, 'Y'))) return { say: '내용을 읽고 세 곳 모두 「동의」를 고른 뒤 「다음」을 눌러 주세요.' };
      if (!pressed) return { say: '민원을 처리하려고 내 개인정보·민감정보·고유식별정보를 금융회사에 전달합니다. 읽어 보고 동의하시면 눌러 주세요.', action: '세 가지 모두 동의' };
      return { say: '동의를 고르고 있어요.', acts: [...names.flatMap((name) => pick(page, name, 'Y')), click(go)], next: true };
    }
    if (/forInsertStep1(?!\d)/.test(url)) {
      const go = button(page, /^다음/);
      if (pressed && go) return { say: '맞는지 묻는 창이 나오면 확인해 주세요.', acts: [click(go)], next: true };
      return { ...own(page, verified), acts: fillPerson(page, d) };
    }
    // 본인인증 뒤 화면. 실제로 본 적이 없으므로 글 칸만 채우고 고르기는 안내한다.
    const acts = [];
    const put = (pattern, value) => { const e = box(page, pattern); if (e && !e.value && value) acts.push(type(e, value)); };
    put(/제목/, d.title); put(/요지/, d.gist); put(/(민원)?\s?(내용|본문)/, d.body);
    const wrote = acts.length > 0 || [/제목/, /요지/, /내용|본문/].some((p) => box(page, p)?.value);
    if (button(page, /^(민원)?\s?(등록|제출)(하기)?$/)) return { acts, say: '써 둔 글이 맞는지 보고 「등록」을 직접 누르세요. 누르면 제출됩니다.' };
    if (wrote) return { acts, say: '준비한 글을 넣었어요. 확인하고 「다음단계」를 눌러 주세요.' };
    if (/금융회사/.test(text) && /(선택|검색)/.test(text) && !/상품/.test(text)) return { say: (d.company || '추심한 회사') + '를 고르고 「다음단계」. 카드사는 「기타」 → 「카드」에 있어요.' };
    if (/해당\s?없음/.test(text)) return { say: '맞는 것이 없으면 「해당없음」을 고르고 「다음단계」를 누르세요.' };
    if (/유형/.test(text)) return { say: '「기타」를 고르고 「추심 중단 요청」이라고 쓴 뒤 「다음단계」를 누르세요.' };
    if (/상품/.test(text)) return { say: '내 빚과 가장 가까운 상품을 고르고 「다음단계」를 누르세요.' };
    return { say: '화면 안내대로 고르고 「다음단계」를 누르세요. 글 쓰는 칸이 나오면 제가 넣을게요.' };
  }

  /** 막혔을 때 코디에게 넘길 단계 이름. 사용자가 적은 값은 넣지 않는다. */
  function stage(page) {
    const url = page?.url || '';
    if (/newstartfund/.test(url)) return page.title || '신청 화면';
    return /search\.jsp/.test(url) ? '신청 시작' : /forInsertSelect/.test(url) ? '사실확인 질문' : /forInsertAgre/.test(url) ? '개인정보 동의' : /forInsertStep1(?!\d)/.test(url) ? '개인정보 입력과 본인인증'
      : /fss\.or\.kr/.test(url) ? page.title || '민원 내용 쓰기' : '본인인증 또는 주소 찾기 창';
  }

  /** 단계별로 확인해 둔 방법. 코디가 짐작하지 않고 이것부터 답하게 질문에 함께 넘긴다. */
  function known(page) {
    const url = page?.url || '';
    if (!/fss\.or\.kr/.test(url)) return '';
    if (/search\.jsp/.test(url)) return '맨 아래 「신청」을 누르면 시작한다.';
    if (/forInsertSelect/.test(url)) return '첫 질문은 「아니요」를 고르고 「다음」. 「네」를 고르면 주민등록번호 전체를 넣어야 하고, 「아니요」는 본인인증으로 대신한다.';
    if (/forInsertAgre/.test(url)) return '개인정보·민감정보·고유식별정보 세 곳 모두 「동의」를 골라야 「다음」으로 넘어간다.';
    if (/forInsertStep1(?!\d)/.test(url)) return '「본인인증받기」를 눌러 인증을 마치고 신청 화면으로 돌아온 뒤, 「주소 찾기」로 주소를 고르고, 상세주소와 비밀번호를 넣고 「다음」. 비밀번호는 대문자·소문자·숫자를 섞어 8~12자리로 두 번 넣는다. 본인인증을 마치지 않으면 넘어가지 않는다.';
    return '카드사는 「기타」 → 「카드」에 있다. 맞는 것이 없으면 「해당없음」, 유형은 「기타」에 「추심 중단 요청」. 마지막 「등록」은 본인이 누른다.';
  }

  /** 부르면 바로 돕도록 어디서 막혔는지 담은 질문. 무엇을 도울지 되묻지 않게 한다(원장 지시 2026-12-27). */
  function helpText(name, page) {
    const refused = page?.notice ? ' 화면에 「' + clean(page.notice).slice(0, 150) + '」라고 나와요.' : '', way = known(page);
    return name + '을 하다가 「' + stage(page) + '」에서 막혔어요.' + refused
      + (way ? '\n이 단계의 확인된 방법: ' + way : '')
      + '\n신청 화면은 위에 열려 있어요. 지금 화면을 읽고, 무엇을 도울지 되묻지 말고 ' + (way ? '확인된 방법에 맞춰 ' : '지피지기 자료로 ') + '지금 누를 것부터 세 줄 안으로 알려 주세요.';
  }

  /** 화면이 바뀌었는지 보는 표시. 사용자가 칸에 쓰는 값은 넣지 않는다. */
  const mark = (page) => page.url + '|' + clean(page.text).length + '|' + page.elements.length;

  /**
   * 브라우저를 열고 끝까지 함께 간다. 끝나면 'done', 막혀서 코디를 부르면 'help', 사용자가 닫으면 'closed', 열지 못하면 'failed'.
   * 회원이 넣은 값은 휴대폰 안에서 금융감독원 화면으로만 가고 우리 서버로 보내지 않는다.
   */
  async function run(browser, d, site, { step = () => {}, help = () => {}, wait = (ms) => new Promise((r) => setTimeout(r, ms)) } = {}) {
    let pressed = false, closed = false, asked = false, verified = false;
    const ears = [await browser.addListener('guideNext', () => { pressed = true; }), await browser.addListener('guideHelp', () => { asked = true; }),
      await browser.addListener('closed', () => { closed = true; })];
    let page = null, filled = '', stuck = 0, last = '', finished = false;
    try {
      page = await browser.open({ url: site.url });
      step(site.kind + '_START');
      for (;;) {
        if (closed) return finished ? 'done' : 'closed';
        if (asked) { await browser.guide({ text: '', action: '', ref: '' }); help(helpText(site.name, page)); return 'help'; }
        const tap = pressed; pressed = false;
        if (/본인인증/.test(page.notice || '')) verified = false;
        const now = site.plan(page, d, tap, verified);
        if (now.end) { await browser.finish(); return 'done'; }
        if (now.restart) { page = await browser.open({ url: site.url }); continue; }
        if (now.done && !finished) { finished = true; step(site.kind + '_SUBMIT'); step(site.kind + '_DONE'); } // 접수 화면이 나왔으면 마지막 단추도 눌렀다
        // 사이트가 「○○를 입력하세요」라고 막았으면 그 말을 그대로 보여 준다.
        const refused = page.notice && !/유사사례/.test(page.notice) ? page.notice + '\n' : '';
        const before = mark(page), again = filled === page.url && !now.next;
        await browser.guide({ text: refused + now.say, action: now.next ? '' : now.action || '', ref: again ? now.show || '' : '' });
        const acts = again ? [] : now.acts || [];
        if (acts.length && !now.next) await browser.guide({ text: '적어 둔 내용을 넣고 있어요.', action: '', ref: '' });
        for (const [i, act] of acts.entries()) {
          const quick = i < acts.length - 1; // 마지막 것만 화면이 가라앉기를 기다려 읽는다
          const after = act.click ? await browser.click({ ref: act.click, quick }) : await browser.type({ ref: act.type, text: act.text, quick });
          if (after?.url) page = after;
        }
        if (now.next) {
          // 눌러도 같은 화면이면 두 번만 더 해 보고 사용자에게 넘긴다.
          stuck = before === last ? stuck + 1 : 0; last = before;
          if (page.notice && !/유사사례/.test(page.notice)) { filled = page.url; continue; }
          if (stuck < 2) { page = page.loading ? await browser.read() : page; continue; }
          await browser.guide({ text: '여기서 멈췄어요. 화면에서 직접 고르고 넘어가 주세요. 다음 화면부터 이어서 도울게요.', action: '', ref: '' });
        } else if (!again) {
          filled = page.url;
          if (now.show || acts.length) await browser.guide({ text: refused + now.say, action: now.action || '', ref: now.show || '' });
        }
        const seen = mark(page), url = page.url;
        while (!pressed && !closed && !asked) {
          await wait(1500);
          if (closed || asked) break;
          const look = await browser.read().catch(() => null);
          if (look && url !== look.url && /forInsertStep1/.test(look.url) && !/postcode|daum/.test(url)) verified = true; // 인증 창에서 돌아왔다
          if (look && (look.url !== url || (!/forInsertStep1(?!\d)/.test(url) && mark(look) !== seen))) { page = look; filled = look.url === url ? filled : ''; stuck = 0; break; }
          if (look) page = look;
          // 주소 창처럼 금방 닫힌 창도 놓치지 않게, 할 일이 바뀌었으면 줄을 새로 쓴다.
          if (look && !now.next && site.plan(look, d, false, verified).say !== now.say) break;
        }
      }
    } catch (error) {
      return closed ? (finished ? 'done' : 'closed') : 'failed';
    } finally {
      ears.forEach((ear) => ear?.remove?.());
    }
  }

  /** 새출발기금: 아직 안쪽 화면을 보지 못해 누르거나 쓰지 않고, 순서만 알려 준다(운영 시간 평일 9~18시에 보고 채우기를 더한다). */
  function fundPlan(page, d, pressed) {
    if (!/^https:\/\/([\w-]+\.)*newstartfund\.or\.kr\//.test(page.url || '')) return { say: '인증을 마치면 신청 화면으로 돌아와요.' };
    if (/서비스가? 중단|운영 ?시간이 아닙니다/.test(clean(page.text))) return { say: '지금은 신청을 받지 않는 시간이에요. 평일 오전 9시~오후 6시에 열려요.', action: '닫기', end: pressed };
    return { say: '본인인증 → 정보 제공 동의 → 자격 확인 → 채무 확인 → 추가 정보 → 신청 순서예요. 마지막 신청은 직접 누르세요.' };
  }

  const FSS = { kind: 'FSS', name: '금감원 민원', url: 'https://www.fss.or.kr/fss/minwon/search.jsp', plan };
  const FUND = { kind: 'FUND', name: '새출발기금 신청', url: 'https://www.newstartfund.or.kr/', plan: fundPlan };
  const api = { complaint, elsewhere, phoneParts, plan, fundPlan, receipt, helpText, run, FSS, FUND };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else root.codiFiling = api;
})(typeof window !== 'undefined' ? window : globalThis);
