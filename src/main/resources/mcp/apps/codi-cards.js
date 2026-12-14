const root = document.querySelector("main");
const summary = document.getElementById("summary");
const mascot = document.getElementById("mascot");
const dataImage = /^data:image\/webp;base64,[A-Za-z0-9+/]+=*$/;

function showMascot(asset, unavailable = false) {
  const source = mascot.querySelector("source");
  const image = mascot.querySelector("img");
  if (!dataImage.test(asset?.animated) || !dataImage.test(asset?.still)
      || (asset.pose === "error") !== unavailable) {
    mascot.hidden = true;
    source.removeAttribute("srcset");
    image.removeAttribute("src");
    return;
  }
  image.src = asset.still;
  source.srcset = asset.animated;
  mascot.hidden = false;
}
const status = document.getElementById("status");
const linkStatus = document.getElementById("link-status");
const number = new Intl.NumberFormat("ko-KR");
const amount = (value, unit) => Number.isFinite(value) ? number.format(value) + unit : "—";
const text = (value, fallback = "—") => typeof value === "string" && value.trim() ? value : fallback;
const masked = (value) => typeof value === "string" && value.includes("○") ? value : "—";

function element(tag, value = "", className = "") {
  const node = document.createElement(tag);
  node.textContent = value;
  if (className) node.className = className;
  return node;
}

function section(parent, label) {
  const node = element("section");
  node.append(element("h2", label));
  parent.append(node);
  return node;
}

function facts(parent, rows) {
  const list = element("dl");
  for (const [label, value] of rows) list.append(element("dt", label), element("dd", value));
  parent.append(list);
}

function table(parent, columns, rows, empty) {
  if (!rows.length) {
    parent.append(element("p", empty, "muted"));
    return;
  }
  const node = element("table");
  const row = node.createTHead().insertRow();
  for (const column of columns) {
    const header = element("th", column);
    header.scope = "col";
    row.append(header);
  }
  const body = node.createTBody();
  for (const cells of rows) {
    const row = body.insertRow();
    for (const cell of cells) row.insertCell().textContent = cell;
  }
  parent.append(node);
}

function chart(parent, rows, unit) {
  const max = Math.max(1, ...rows.map(([, value]) => Number.isFinite(value) ? Math.abs(value) : 0));
  for (const [label, value] of rows) {
    const metric = element("div", "", "metric");
    metric.append(element("span", label), element("span", amount(value, unit), "amount"));
    const bar = element("meter");
    bar.max = max;
    bar.value = Number.isFinite(value) ? Math.abs(value) : 0;
    bar.setAttribute("aria-hidden", "true");
    bar.classList.toggle("negative", value < 0);
    parent.append(metric, bar);
  }
}

function ledger(data) {
  const parent = element("div");
  parent.append(element("p", [data.from, data.to].filter(Boolean).join(" ~ "), "muted"));
  const screen = data.dashboard;
  if (screen) {
    // 장부 화면(학원 장부 대시보드)과 같은 숫자를 먼저 보여 준다(원장 지적 2026-12-02).
    parent.append(element("p", "장부 화면 기준 · " + text(screen.months), "muted"));
    chart(parent, [["수입", screen.income], ["지출", screen.expense], ["손익", screen.profit]], "원");
    if (Object.hasOwn(data, "revenue")) {
      const posted = section(parent, "분개 마친 금액");
      facts(posted, [["수입", amount(data.revenue, "원")], ["지출", amount(data.expense, "원")],
        ["순이익", amount(data.netIncome, "원")]]);
      if (data.unposted?.message) posted.append(element("p", text(data.unposted.message), "notice"));
    }
  } else {
    chart(parent, [["수입", data.revenue], ["지출", data.expense], ["순이익", data.netIncome]], "원");
  }
  for (const [label, accounts] of [["주요 수입", data.topRevenue], ["주요 지출", data.topExpense]]) {
    if (!Array.isArray(accounts)) continue;
    table(section(parent, label), ["항목", "금액"], accounts.slice(0, 5)
      .map((row) => [text(row.account), amount(row.amount, "원")]), "해당 항목 없음");
  }
  if (data.lastMonth?.message) parent.append(element("p", data.lastMonth.message, "notice"));
  if (Number(data.questions?.count) > 0) parent.append(element("p", text(data.questions.message), "notice"));
  if (data.taxGrade?.label) parent.append(element("p", "세무 등급 · " + data.taxGrade.label
    + (data.taxGrade.accountantRequired ? " · 세무사 확인 필요" : "")));
  if (data.taxGrade?.warning) parent.append(element("p", data.taxGrade.warning, "notice"));
  const collection = section(parent, "수집 상태");
  for (const source of data.collection ?? []) {
    collection.append(element("h3", text(source.label) + " · " + text(source.statusText)),
      element("p", "마지막 수집일 " + text(source.collectedOn) + " · 마지막 거래일 " + text(source.latestTxnDate), "muted"));
  }
  if (!data.collection?.length) collection.append(element("p", "수집 상태 정보 없음", "muted"));
  collection.append(element("p", text(data.updateNote, ""), "notice"));
  return parent;
}

function ledgerQuestions(data) {
  const parent = element("div");
  const selected = new Map();
  const rows = data.questions ?? [];
  parent.append(element("p", data.total == null ? text(data.month) + " · " + amount(data.count, "건")
    : text(data.monthLabel, text(data.month)) + " 거래 " + amount(data.total, "건") + " · 자동 정리 " + amount(data.autoReady, "건")
      + " · 확인 필요 " + amount(data.needsCheck, "건")));
  const review = element("button", "고른 거래 함께 검토");
  review.type = "button";
  review.disabled = true;
  function requestDraft(button, prompt) {
    if (!initialized || !canMessage) { linkStatus.textContent = "선택한 거래와 답을 대화에 입력해 주세요."; return; }
    const id = ++requestId;
    pendingAnswers.set(id, {button});
    button.disabled = true;
    post({id, method:"ui/message", params:{role:"user", content:[{type:"text", text:prompt}]}});
  }
  review.onclick = () => {
    const answers = Array.from(selected, ([txnId, item]) => ({txnId, choice:item.choice,
      remember:Boolean(item.remember?.checked && item.choice !== "SAME")}));
    requestDraft(review, "사업체 " + data.businessId + "에서 고른 거래 답 " + JSON.stringify(answers)
      + "를 f2r_ledger_answer 초안 하나로 보여 주세요. 승인 전에는 저장하지 마세요.");
  };
  if (!data.questions?.length) parent.append(element("p", "확인할 거래가 없습니다."));
  for (const row of data.questions ?? []) {
    const block = section(parent, text(row.date) + " · " + text(row.merchant, "거래") + " · " + amount(row.amount, "원"));
    block.append(element("p", text(row.message)));
    if (row.reason) block.append(element("p", (row.suggested ? "추천 " + row.suggested.label + " · " : "") + row.reason));
    const buttons = [];
    const remember = row.canRemember ? element("input") : null;
    if (remember) {
      remember.type = "checkbox";
      const label = element("label");
      label.append(remember, " 다음 거래에도 같은 답 사용");
      const preference = element("p");
      preference.append(label);
      block.append(preference);
    }
    for (const item of row.choices ?? []) {
      const button = element("button", text(item.label));
      button.type = "button";
      button.addEventListener("click", () => {
        if (rows.length > 1) {
          const clear = button.getAttribute("aria-pressed") === "true";
          buttons.forEach(other => other.setAttribute("aria-pressed", String(!clear && other === button)));
          if (clear) selected.delete(row.txnId);
          else selected.set(row.txnId, {choice:item.choice, remember});
          review.disabled = selected.size === 0;
          review.textContent = "고른 거래 " + selected.size + "건 함께 검토";
          return;
        }
        const prompt = "거래 " + row.txnId + "에 「" + item.label + "」를 골랐습니다. 사업체 " + data.businessId
          + "의 f2r_ledger_answer 초안을 만들어 주세요. choice=" + item.choice
          + ", remember=" + Boolean(remember?.checked && item.choice !== "SAME") + ". 저장 전에 대화로 물어봐 주세요.";
        requestDraft(button, prompt);
      });
      if (rows.length > 1) button.setAttribute("aria-pressed","false");
      buttons.push(button);
      block.append(button);
    }
  }
  if (rows.length > 1) parent.append(review);
  parent.append(element("p", "승인 전에는 장부에 아무것도 저장되지 않습니다.", "notice"));
  return parent;
}

function attendance(data) {
  const parent = element("div");
  const draft = data.summary;
  const labels = {CHECK_IN: "등원", CHECK_OUT: "하원", ABSENT: "결석", LATE: "지각", EARLY_LEAVE: "조퇴"};
  if (draft) {
    facts(parent, [["학생", masked(draft.student)], ["학년", amount(draft.grade, "학년")],
      ["구분", labels[draft.eventType] ?? "—"], ["시각", text(draft.occurredAt).replace("T", " ")]]);
  }
  const state = String(data.status).toUpperCase();
  if (state === "REVIEW_REQUIRED") {
    parent.append(element("p", "기록할까요? 이 대화에서 답해 주세요.", "notice"));
  } else if (state === "ALREADY_RECORDED" || state === "COMPLETED") {
    parent.append(element("p", "이미 기록된 출결입니다.", "notice"));
  } else {
    parent.append(element("p", "현재 상태는 대화의 조회 결과에서 확인해 주세요.", "notice"));
  }
  return parent;
}

function studentRegistration(data) {
  const parent = element("div");
  if (data.kind === "STUDENT_CREATE" && String(data.status).toUpperCase() === "REVIEW_REQUIRED") {
    const target = data.summary?.target;
    facts(parent, [["학생", masked(target?.displayName)], ["학년", amount(target?.grade, "학년")]]);
    parent.append(element("p", "등록할까요? 이 대화에서 답해 주세요.", "notice"));
  } else {
    parent.append(element("p", "학생 변경 결과는 대화에서 확인해 주세요.", "muted"));
  }
  return parent;
}

function grading(data, extra) {
  const parent = element("div");
  const student = extra.displayName ?? data.displayName;
  const grade = extra.grade ?? data.grade;
  facts(parent, [["학생", masked(student)], ["학년", amount(grade, "학년")]]);
  const records = data.gradings ?? (Object.hasOwn(extra, "wrongItems") ? [extra] : []);
  for (const record of records) {
    const detail = section(parent, text(record.gradedOn, "채점 결과"));
    if (record.status === "PENDING") {
      detail.append(element("p", "채점 대기", "muted"));
      continue;
    }
    facts(detail, [["맞은 수 / 전체", amount(record.correctCount, "") + " / " + amount(record.totalCount, "")]]);
    table(detail, ["틀린 문항", "유형"], (record.wrongItems ?? [])
      .map((item) => [text(item.no), text(item.topic, "분류 없음")]), "등록된 오답 없음");
  }
  if (!records.length) parent.append(element("p",
    data.gradings ? "채점 기록이 없습니다." : "채점 상세는 대화의 결과에서 확인해 주세요.", "muted"));
  if (data.status === "REVIEW_REQUIRED") {
    parent.append(element("p", "채점 결과를 저장할까요? 이 대화에서 답해 주세요.", "notice"));
  } else if (data.unchanged) {
    parent.append(element("p", "동일한 채점 결과가 이미 저장돼 있습니다.", "notice"));
  }
  addLink(parent, "학생부 열기", extra.bookUrl ?? data.bookUrl, "/easy/records");
  return parent;
}

function testprep(data) {
  const parent = element("div");
  const kinds = data.kinds ?? [];
  facts(parent, [["전체 시험", amount(data.totalExams, "개")], ["전체 문항", amount(data.totalQuestions, "문항")]]);
  const breakdown = section(parent, "시험 종류별 문항 수");
  if (!kinds.length) breakdown.append(element("p", "집계된 시험이 없습니다.", "muted"));
  chart(breakdown, kinds.map((row) => [text(row.kind), row.questions]), "문항");
  for (const kind of kinds) {
    const detail = section(parent, text(kind.kind) + " 문항 유형");
    table(detail, ["유형", "문항 수"], Object.entries(kind.taskTypes ?? {})
      .map(([type, count]) => [type, amount(count, "문항")]), "등록된 유형 없음");
  }
  const recent = section(parent, "최근 " + amount(data.recentDays, "일") + " 등록 시험");
  table(recent, ["시험", "등록일", "상태"], (data.recent ?? []).map((exam) => [
    text(exam.title, text(exam.examCode)), text(exam.createdOn), exam.status === "PUBLISHED" ? "게시" : "미게시"
  ]), "최근 등록 시험 없음");
  return parent;
}

function production(data, extra) {
  const parent = element("div");
  const jobs = [...(data.open ?? []), ...(data.done ?? [])];
  if (!jobs.length) parent.append(element("p", "표시할 제작 작업이 없습니다.", "muted"));
  for (const job of jobs) {
    const task = element("article", "", "task");
    task.append(element("h3", text(job.title, "제작 작업")));
    const stage = extra.stages?.[job.jobId];
    const inReview = job.reviewsRequired && (["REVIEW", "REVISE", "PUBLISH"].includes(stage) || job.reviewsPassed > 0);
    const state = String(job.status).toUpperCase();
    const current = {QUEUED: 0, RUNNING: inReview ? 2 : 1, COMPLETED: 3}[state];
    const reviews = job.reviewsRequired ? "검수 " + (job.reviewsPassed ?? 0) + "/" + job.reviewsRequired : "검수";
    if (current === undefined) {
      task.append(element("p", state === "FAILED" ? "제작 실패" : "종료된 작업", "muted"));
    } else {
      const steps = element("ol", "", "stages");
      ["대기", "제작", reviews, "완료"].forEach((label, index) => {
        const step = element("li", label);
        if (index === current) step.setAttribute("aria-current", "step");
        steps.append(step);
      });
      task.append(steps);
      if (stage === "REVISE") task.append(element("p", "검수 의견 반영 중", "muted"));
      if (stage === "PUBLISH") task.append(element("p", "검수 통과 · 원장 확인 대기", "muted"));
    }
    if (state === "COMPLETED") {
      for (const file of job.result?.downloads ?? []) {
        addLink(task, "다운로드 · " + text(file.label, "완성 파일"), file.url);
      }
    }
    parent.append(task);
  }
  if (!Object.hasOwn(data, "done")) {
    parent.append(element("p", "완료 작업과 다운로드는 대화에서 함께 요청해 주세요.", "muted"));
  }
  return parent;
}

function homepage(data, extra) {
  const parent = element("div");
  if (data.status === "published") {
    parent.append(element("p", "공개 홈페이지에 게시했습니다.", "notice"));
    return parent;
  }
  const changes = section(parent, "바뀐 문구");
  if (extra.changes?.length) {
    facts(changes, extra.changes.map((row) => [text(row.label), text(row.value, "문구 삭제")]));
  } else {
    changes.append(element("p", data.dirty && !extra.changes
      ? "문구 차이는 작업본 미리보기에서 확인해 주세요."
      : "공개본과 다른 문구가 없습니다.", "muted"));
  }
  addLink(parent, "작업본 미리보기", data.previewUrl, "/tutor/academy/preview");
  if (data.status === "needs_confirmation") {
    const publish = section(parent, "게시 요약");
    publish.append(element("p", text(data.summary)),
      element("p", "게시할까요? 이 대화에서 답해 주세요.", "notice"));
  }
  return parent;
}

function assignmentDraft(data) {
  const body = element("div");
  const draft = data.summary || {};
  body.append(element("p", text(draft.title)));
  const students = Array.isArray(draft.maskedStudents) ? draft.maskedStudents.slice(0, 12).map(masked) : [];
  if (students.length) body.append(element("p", students.join(" · "), "muted"));
  if (draft.versionHash) body.append(element("p", "버전 " + text(draft.versionHash).slice(0, 8), "muted"));
  if (data.status === "review_required") body.append(element("p", "배정할까요? 대화에서 확인해 주세요.", "notice"));
  return body;
}

function assignmentStatus(data) {
  const body = element("div");
  if (!Array.isArray(data.assignments) || !data.assignments.length) {
    body.append(element("p", "확정된 배정이 없습니다.", "muted"));
    return body;
  }
  for (const row of data.assignments) {
    const part = section(body, text(row.cohortLabel) + " · " + text(row.examTitle) + " v" + row.versionNo + " · #" + row.assignmentId);
    facts(part, [
      ["대상", amount(row.targets, "명")],
      ["미응시", amount(row.notStarted, "명")],
      ["응시 중", amount(row.inProgress, "명")],
      ["제출", amount(row.submitted, "명")],
      ["채점 완료", amount(row.graded, "명")],
      ["정답률", amount(row.accuracy, "%")],
      ["평균 점수", amount(row.averageScore, "점")]
    ]);
    if (Array.isArray(row.students)) {
      const chips = element("ul", "", "assignment-chips");
      for (const student of row.students.slice(0, 12)) {
        chips.append(element("li", masked(student.maskedName) + " · " + amount(student.score, "점")));
      }
      part.append(chips);
    }
    addLink(part, "웹에서 자세히", row.linkUrl, "/dashboard/exam-assignments");
  }
  return body;
}

const cards = {
  "exam-assign": ["시험 배정 초안", assignmentDraft],
  "assignment-status": ["배정 현황", assignmentStatus],
  "ledger-summary": ["장부 요약", ledger],
  "ledger-questions": ["확인할 거래", ledgerQuestions],
  attendance: ["출결", attendance],
  "student-registration": ["학생 등록", studentRegistration],
  grading: ["채점·학생부", grading],
  testprep: ["TESTPREP 현황", testprep],
  production: ["문제제작 현황", production],
  homepage: ["홈페이지", homepage]
};
const [title, render] = cards[root.dataset.card];
document.getElementById("title").textContent = title;
document.title = "F2R 코디 · " + title;

// MCP Apps UI handshake (SEP-1865, protocol 2026-01-26).
const protocolVersion = "2026-01-26";
const post = (payload) => window.parent.postMessage({jsonrpc: "2.0", ...payload}, "*");
const notify = (method, params = {}) => post({method, params});
let initialized = false;
let openLinks = false;
let canMessage = false;
const pendingAnswers = new Map();
let requestId = 1;
const pendingLinks = new Set();
let lastHeight = 0;

function addLink(parent, label, input, path) {
  if (typeof input !== "string") return;
  let url;
  try {
    url = new URL(input);
  } catch {
    return;
  }
  if (!["https://feel2real.co.kr", "https://www.feel2real.co.kr"].includes(url.origin)
      || url.username || url.password || (path && url.pathname !== path)) return;
  const button = element("button", label);
  button.type = "button";
  button.addEventListener("click", () => {
    if (!openLinks) {
      linkStatus.textContent = "이 앱에서 링크를 열 수 없습니다. 대화의 링크를 이용해 주세요.";
      return;
    }
    linkStatus.textContent = "";
    const id = ++requestId;
    pendingLinks.add(id);
    post({id, method: "ui/open-link", params: {url: url.href}});
  });
  parent.append(button);
}

function showUnavailable(message = "표시할 수 없음. 대화의 조회 결과를 확인해 주세요.", asset) {
  showMascot(asset, true);
  summary.hidden = true;
  summary.replaceChildren();
  linkStatus.textContent = "";
  status.hidden = false;
  status.textContent = message;
}

function setTheme(context) {
  if (context?.theme === "light" || context?.theme === "dark") {
    document.documentElement.dataset.theme = context.theme;
  }
}

const observer = new ResizeObserver(() => {
  const height = Math.ceil(root.getBoundingClientRect().height);
  if (height === lastHeight) return;
  lastHeight = height;
  notify("ui/notifications/size-changed", {height});
});

window.addEventListener("message", ({source, data: message}) => {
  if (source !== window.parent || message?.jsonrpc !== "2.0") return;
  if (!initialized && message.id === 1) {
    if (message.result?.protocolVersion !== protocolVersion) {
      showUnavailable();
      return;
    }
    initialized = true;
    openLinks = Boolean(message.result.hostCapabilities?.openLinks);
    canMessage = Boolean(message.result.hostCapabilities?.message);
    setTheme(message.result.hostContext);
    notify("ui/notifications/initialized");
    observer.observe(root);
  }
  if (!initialized) return;
  const answer = pendingAnswers.get(message.id);
  if (answer) {
    pendingAnswers.delete(message.id);
    const failed = message.error || message.result?.isError;
    answer.button.disabled = false;
    linkStatus.textContent = failed ? "대화로 전달하지 못했어요. 고른 답을 다시 보낼 수 있어요." : "답을 대화에 보냈습니다. 초안을 확인해 주세요.";
    return;
  }
  if (pendingLinks.delete(message.id) && message.error) {
    linkStatus.textContent = "링크를 열 수 없습니다. 대화의 링크를 이용해 주세요.";
  }
  if (message.method === "ui/notifications/host-context-changed") setTheme(message.params);
  if (message.method === "ui/notifications/tool-cancelled") showUnavailable("조회가 취소되었습니다.");
  if (message.method !== "ui/notifications/tool-result") return;
  const result = message.params;
  const asset = result?._meta?.["f2r/mascot"];
  try {
    if (result.isError || Object.hasOwn(result, "error")) throw new Error("Tool result error");
    const block = result.content?.find(({type}) => type === "text");
    const data = JSON.parse(block?.text);
    if (!data || typeof data !== "object" || Array.isArray(data) || Object.hasOwn(data, "error")) {
      throw new Error("Invalid card data");
    }
    summary.replaceChildren(render(data, result._meta?.["f2r/card"] ?? {}));
    showMascot(asset);
    linkStatus.textContent = "";
    summary.hidden = false;
    status.hidden = true;
  } catch {
    showUnavailable(undefined, asset);
  }
});

post({
  id: 1, method: "ui/initialize",
  params: {protocolVersion, appInfo: {name: "F2R 코디", version: "1.0.0"}, appCapabilities: {}}
});
