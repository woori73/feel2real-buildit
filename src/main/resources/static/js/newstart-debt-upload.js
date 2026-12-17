(function () {
  'use strict';

  var MAX_BYTES = 20 * 1024 * 1024;
  var MAX_PDF_PAGES = 20;
  var MAX_DEBT_ROWS = 50;
  var draftItems = [];

  function el(id) { return document.getElementById(id); }
  function setStatus(message) { var node = el('ns-debt-upload-state'); if (node) node.textContent = message || ''; }
  function clean(text) {
    return String(text || '')
      .replace(/\b\d{6}[- ]?[1-4]\d{6}\b/g, '[개인정보 제거]')
      // 10~16자리 숫자는 계좌번호 등으로 보고 제거하되, 금액(뒤에 '원'이 옴)은 보존한다.
      .replace(/\b\d{10,16}\b(?!\s*원)/g, '[개인정보 제거]')
      .replace(/[ \t]+/g, ' ').trim();
  }

  /**
   * 서버 Vision API로 이미지 분석 (Meta Muse Spark).
   * 브라우저 내 OCR의 인식률 문제를 해결하기 위해 서버 사이드 분석으로 교체.
   */
  async function analyzeViaApi(file) {
    if (file.size > MAX_BYTES) throw new Error('파일은 20MB 이하만 선택할 수 있습니다.');
    var type = (file.type || '').toLowerCase();
    var name = (file.name || '').toLowerCase();
    var isPdf = type === 'application/pdf' || /\.pdf$/i.test(name);
    var isImage = /image\/(jpeg|png|webp)/.test(type) || /\.(jpe?g|png|webp)$/i.test(name);
    if (!isPdf && !isImage) throw new Error('JPG, PNG, WebP, PDF만 선택할 수 있습니다.');

    var formData = new FormData();
    formData.append('file', file, file.name || 'debt-image');
    setStatus('이미지를 분석하고 있습니다.');
    var response = await fetch('/api/newstart/debt-image/analyze', {
      method: 'POST',
      body: formData
    });
    var data = await response.json().catch(function () { return {}; });
    if (!response.ok) {
      throw new Error((data && data.errorMessage) || '이미지 분석에 실패했습니다.');
    }
    var debts = (data && data.debts) || [];
    return debts.map(function (d) {
      return {
        creditor: clean(d.creditor),
        debtType: clean(d.debtType),
        balance: clean(d.balance),
        loanAmount: clean(d.loanAmount),
        overdueInfo: clean(d.overdueInfo),
        creditorChange: clean(d.creditorChange),
        confidence: d.confidence || 'medium',
        needsVerification: !!d.needsVerification
      };
    }).slice(0, MAX_DEBT_ROWS);
  }

  // ===== 채무 파싱 (블록 기반) =====
  // Credit4U처럼 여러 채무가 반복되는 자료에서 채무 1건 = 1행을 보장한다.
  // 전략: 채권기관명으로 블록 경계를 찾고, 각 블록 안에서 필드를 우선순위로 추출한다.

  // 강한 채권기관 패턴: 기관명 + 접미사 (헤더/채무종류 오인 방지)
  var STRONG_CREDITOR_RE = /([가-힣A-Za-z0-9]+(은행|카드|캐피탈|저축은행|신용금고|농협|수협|새마을금고|신협|자산관리|파이낸스))/;
  // 제외할 헤더 패턴
  var HEADER_RE = /(신용정보|등록현황|대출정보|연체정보|보증정보|조회결과|본인신용|현황조회)/;
  // 채무종류 패턴
  var TYPE_RE = /(대출|카드론|현금서비스|할부|보증|채무|신용공여)/;
  // 연체 패턴
  var OVERDUE_RE = /(장기연체|연체|신용도판단|공공정보)/;
  // 채권자변동 패턴
  var CHANGE_RE = /(채권자\s*변동|양도|양수|이관|매각)/;
  // 잔액 우선 패턴 (진짜 잔액)
  var BALANCE_PRIORITY_RE = /(채무잔액|대출잔액|잔액)/;
  // 대출원금 패턴 (잔액이 없을 때 차선책)
  var PRINCIPAL_RE = /(대출금액|대출액|원금|이용금액)/;
  // 금액 패턴
  var AMOUNT_RE = /([\d,]+)\s*원/;

  function isCreditorBoundary(line) {
    if (!line) return false;
    if (HEADER_RE.test(line)) return false;
    if (CHANGE_RE.test(line)) return false; // "채권자 변동 한국자산관리공사"는 경계가 아님
    // 강한 패턴 매칭 (기관명 + 접미사)
    var m = STRONG_CREDITOR_RE.exec(line);
    if (!m) return false;
    // 채무종류가 주된 내용인 줄 제외 (예: "일반신용대출" — "신용"만으로는 기관 아님)
    // 강한 패턴은 접미사(은행/카드 등)가 있어야 하므로 이미 걸러짐
    return true;
  }

  function extractCreditorName(line) {
    var m = STRONG_CREDITOR_RE.exec(line || '');
    return m ? m[1] : clean(line);
  }

  function extractAmount(line) {
    var m = AMOUNT_RE.exec(line || '');
    return m ? m[1] + '원' : '';
  }

  // OCR이 한글 음절 사이에 공백을 넣는 경우("신 한 은 행")를 정규화한다.
  // 줄바꿈은 유지하고, 음절 사이의 공백/탭만 제거한다.
  function normalizeOcrSpacing(text) {
    var prev;
    var result = String(text || '');
    do {
      prev = result;
      result = result.replace(/([가-힣])[ \t]+([가-힣])/g, '$1$2');
    } while (result !== prev);
    return result;
  }

  function segmentDebtBlocks(lines) {
    var boundaries = [];
    lines.forEach(function (line, i) {
      if (isCreditorBoundary(line)) boundaries.push(i);
    });
    if (!boundaries.length) {
      // 채권기관을 못 찾으면 전체를 1개 블록으로 (기존 동작의 안전한 fallback)
      return lines.length ? [lines] : [];
    }
    var blocks = [];
    for (var b = 0; b < boundaries.length; b++) {
      var start = boundaries[b];
      var end = (b + 1 < boundaries.length) ? boundaries[b + 1] : lines.length;
      var block = lines.slice(start, end);
      if (block.length) blocks.push(block);
    }
    return blocks;
  }

  function extractDebtFields(block) {
    var item = { creditor: '', debtType: '', balance: '', overdueInfo: '', creditorChange: '' };
    if (!block || !block.length) return item;

    // 채권기관: 블록의 첫 줄 (경계선 자체)
    item.creditor = extractCreditorName(block[0]);

    var i, line;
    // 채무종류: 블록 안에서 종류 패턴이 있는 첫 줄 (기관줄 제외)
    for (i = 1; i < block.length; i++) {
      line = block[i];
      if (TYPE_RE.test(line) && !isCreditorBoundary(line)) {
        item.debtType = clean(line);
        break;
      }
    }

    // 잔액: 우선순위 1) 잔액/채무잔액/대출잔액 라벨 + 금액
    //       우선순위 2) 라벨 없는 순수 금액 (대출금액/원금 라벨이 없는 것)
    //       우선순위 3) 대출금액/원금 (차선책 — 그래도 비워두기보다는 표시)
    var balanceLine = '';
    for (i = 0; i < block.length; i++) {
      line = block[i];
      if (BALANCE_PRIORITY_RE.test(line) && AMOUNT_RE.test(line)) { balanceLine = line; break; }
    }
    if (!balanceLine) {
      for (i = 0; i < block.length; i++) {
        line = block[i];
        if (AMOUNT_RE.test(line) && !PRINCIPAL_RE.test(line)) { balanceLine = line; break; }
      }
    }
    if (!balanceLine) {
      for (i = 0; i < block.length; i++) {
        line = block[i];
        if (AMOUNT_RE.test(line)) { balanceLine = line; break; }
      }
    }
    if (balanceLine) item.balance = extractAmount(balanceLine);

    // 연체정보: 블록 안에서 연체 패턴이 있는 첫 줄
    for (i = 0; i < block.length; i++) {
      line = block[i];
      if (OVERDUE_RE.test(line)) { item.overdueInfo = clean(line); break; }
    }

    // 채권자변동: 블록 안에서 변동 패턴이 있는 첫 줄
    for (i = 0; i < block.length; i++) {
      line = block[i];
      if (CHANGE_RE.test(line)) { item.creditorChange = clean(line); break; }
    }

    return item;
  }

  function parseDebt(text) {
    // OCR 음절 공백을 먼저 정규화한 뒤 줄 단위로 분리
    var lines = String(normalizeOcrSpacing(text) || '').split(/\n+/).map(clean).filter(Boolean);
    if (!lines.length) return [];

    var blocks = segmentDebtBlocks(lines);
    var items = [];
    var seen = {};
    blocks.forEach(function (block) {
      var item = extractDebtFields(block);
      // 빈 블록 제거: 기관도 잔액도 없으면 버림
      if (!item.creditor && !item.balance) return;
      // 완전 동일 블록만 제거 (과도한 중복제거 금지 — 유사한 채무는 별도 행으로 유지)
      var key = [item.creditor, item.debtType, item.balance, item.overdueInfo, item.creditorChange].join('|');
      if (seen[key]) return;
      seen[key] = true;
      items.push(item);
    });
    return items.slice(0, MAX_DEBT_ROWS);
  }

  // 하위호환: 기존 findNear를 쓰는 코드가 있으면 동작하도록 유지
  function findNear(lines, index, pattern) {
    for (var distance = 0; distance <= 5; distance++) {
      var candidates = [lines[index + distance], lines[index - distance]];
      for (var i = 0; i < candidates.length; i++) if (candidates[i] && pattern.test(candidates[i])) return candidates[i];
    }
    return '';
  }

  function input(value, label) {
    var node = document.createElement('input');
    node.type = 'text'; node.className = 'ns-input ns-debt-result-input';
    node.value = clean(value); node.maxLength = 200; node.setAttribute('aria-label', label);
    return node;
  }

  function render() {
    var host = el('ns-debt-analysis-results');
    if (!host) return;
    host.innerHTML = '';
    if (!draftItems.length) { host.hidden = true; return; }
    host.hidden = false;
    draftItems.forEach(function (item, index) {
      var card = document.createElement('div'); card.className = 'ns-debt-result-card'; card.dataset.index = index;
      // 확인 필요 표시 (추측 금지 규칙: needsVerification 또는 low confidence)
      if (item.needsVerification || item.confidence === 'low') {
        var warn = document.createElement('p'); warn.className = 'ns-debt-verify-warn';
        warn.textContent = '⚠ 이미지에서 명확히 확인되지 않았습니다. 직접 확인해 주세요.';
        card.appendChild(warn);
      }
      [['creditor', '채권기관'], ['debtType', '채무종류'], ['balance', '채무잔액'], ['loanAmount', '최초 대출금액'],
        ['overdueInfo', '연체·장기연체'], ['creditorChange', '채권자 변동']]
        .forEach(function (field) {
          var label = document.createElement('label'); label.className = 'ns-debt-result-field';
          var title = document.createElement('span'); title.textContent = field[1];
          var control = input(item[field[0]] || '', field[1] + ' ' + (index + 1));
          control.addEventListener('input', function () { draftItems[index][field[0]] = clean(control.value); });
          label.appendChild(title); label.appendChild(control); card.appendChild(label);
        });
      var remove = document.createElement('button'); remove.type = 'button'; remove.className = 'ns-btn ns-btn-ghost';
      remove.textContent = '이 항목 제외'; remove.addEventListener('click', function () { draftItems.splice(index, 1); render(); });
      card.appendChild(remove); host.appendChild(card);
    });
  }

  function draftSummary() {
    if (!draftItems.length) return '';
    return '[Credit4U 분석]\n' + draftItems.map(function (item) {
      var parts = ['기관 ' + item.creditor, '종류 ' + item.debtType, '잔액 ' + item.balance];
      if (item.loanAmount) parts.push('대출금 ' + item.loanAmount);
      parts.push('연체 ' + item.overdueInfo, '변동 ' + item.creditorChange);
      if (item.needsVerification) parts.push('(확인필요)');
      return parts.filter(function (v) { return !/\s$/.test(v); }).join(' / ');
    }).join('\n');
  }

  function init() {
    var inputNode = el('ns-debt-file');
    var upload = el('ns-debt-upload');
    var clear = el('ns-debt-analysis-clear');
    if (!inputNode || !upload) return;
    upload.addEventListener('click', function () { inputNode.click(); });
    inputNode.addEventListener('change', async function () {
      var file = inputNode.files && inputNode.files[0]; inputNode.value = '';
      if (!file) return;
      upload.disabled = true;
      try {
        draftItems = await analyzeViaApi(file);
        if (!draftItems.length) draftItems = [{ creditor: '', debtType: '', balance: '', overdueInfo: '', creditorChange: '' }];
        render();
        setStatus('분석 결과를 확인하고 수정하세요. 아직 저장되지 않았습니다. (' + draftItems.length + '건 인식)');
      } catch (e) { setStatus(e && e.message ? e.message : '이미지 분석에 실패했습니다.'); }
      upload.disabled = false;
    });
    if (clear) clear.addEventListener('click', function () { draftItems = []; render(); setStatus('분석 결과를 지웠습니다. 기존 메모는 그대로입니다.'); });
  }

  window.NewStartDebtDraft = {
    summary: draftSummary,
    markSaved: function () { draftItems = []; render(); },
    parseDebt: parseDebt,
    analyzeFile: analyzeViaApi
  };
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init); else init();
})();
