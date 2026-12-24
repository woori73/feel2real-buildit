// 보이는 브라우저 한 창을 사람과 손이 번갈아 쓴다. 사람은 로그인만, 손은 그 뒤 조회와 내려받기만 한다.
// 자동 접속 방지를 속이는 설정은 넣지 않는다. 사이트가 막으면 거기서 멈춘다.
import fs from 'node:fs/promises';
import path from 'node:path';
import crypto from 'node:crypto';
import { assertAllowedUrl, isDangerous, isDownloadQuestion, maskNumbers } from './guards.js';
import { compareWithScreen, readRows, summarize } from './tableFile.js';

const CONTROLS = 'button, a, input, select, [role=button], [role=tab], [role=menuitem]';

export class BrowserHands {
  constructor(browser, { downloadDir, allowLoopback = false } = {}) {
    Object.assign(this, { browser, downloadDir, allowLoopback, loggedIn: false, refs: new Map(), notices: [] });
  }

  async open(url) {
    const href = assertAllowedUrl(url, this);
    if (!this.context) {
      this.context = await this.browser.newContext({ acceptDownloads: true, viewport: null });
      this.context.on('page', (p) => this.#attach(p));
    }
    const page = await this.context.newPage();
    this.refs.clear();
    this.loggedIn = false;
    await page.goto(href, { waitUntil: 'domcontentloaded' });
    return { status: 'WAITING_FOR_LOGIN' };
  }

  #attach(page) {
    page.on('dialog', async (d) => {
      this.notices.push(maskNumbers(d.message()));
      if (d.type() === 'alert' || isDownloadQuestion(d.message())) await d.accept().catch(() => {});
      else await d.dismiss().catch(() => {});
    });
  }

  get page() {
    const pages = this.context?.pages() ?? [];
    if (!pages.length) throw new Error('WINDOW_CLOSED');
    return pages.at(-1);
  }

  async #any(selector) {
    for (const page of this.context.pages()) {
      for (const frame of page.frames()) {
        for (const el of await frame.locator(selector).all().catch(() => [])) {
          if (await el.isVisible().catch(() => false)) return true;
        }
      }
    }
    return false;
  }

  /** 「로그아웃」이 보이고 비밀번호 칸이 없으면 사람이 로그인을 끝낸 것이다. 비밀번호 칸의 값은 읽지 않는다. */
  async waitLogin(timeoutMs = 300_000) {
    const until = Date.now() + timeoutMs;
    do {
      this.page;
      if (await this.#any(':text("로그아웃"), [alt="로그아웃"], [title="로그아웃"]')
          && !(await this.#any('input[type=password]'))) {
        this.loggedIn = true;
        return { status: 'LOGGED_IN' };
      }
      await new Promise((r) => setTimeout(r, Math.min(500, timeoutMs)));
    } while (Date.now() < until);
    return { status: 'WAITING_FOR_LOGIN' };
  }

  async #assertMyTurn() {
    if (!this.loggedIn) throw new Error('LOGIN_IS_FOR_THE_PERSON');
    if (await this.#any('input[type=password]')) {
      this.loggedIn = false;
      throw new Error('LOGIN_IS_FOR_THE_PERSON');
    }
    for (const page of this.context.pages()) if (page.url() !== 'about:blank') assertAllowedUrl(page.url(), this);
  }

  /** 누를 것·넣을 칸·건수와 합계만 돌려준다. 거래 표의 줄은 옮기지 않고 줄 수만 센다. */
  async look() {
    await this.#assertMyTurn();
    this.refs.clear();
    const controls = [];
    const facts = [];
    let tableRows = 0;
    for (const frame of this.page.frames()) {
      for (const el of await frame.locator(CONTROLS).all().catch(() => [])) {
        if (!(await el.isVisible().catch(() => false))) continue;
        const info = await el.evaluate((e) => {
          const row = e.closest('tbody tr');
          if (row && row.parentElement.rows.length > 3 && row.cells.length > 3) return null;
          const type = e.tagName === 'INPUT' ? e.type : e.tagName.toLowerCase();
          const label = e.labels?.[0]?.innerText || e.getAttribute('aria-label') || e.title || e.innerText
            || (['button', 'submit', 'image'].includes(type) ? e.value || e.alt : '') || e.placeholder || e.name || e.id || '';
          const field = ['select', 'text', 'date', 'month', 'tel', 'search'].includes(type);
          return { type, label: (type === 'select' ? e.labels?.[0]?.innerText || e.getAttribute('aria-label') || e.title || e.name || e.id : label).trim().slice(0, 60),
            ...(field ? { value: type === 'select' ? e.selectedOptions[0]?.text : e.value } : {}),
            ...(type === 'select' ? { options: [...e.options].slice(0, 20).map((o) => o.text) } : {}),
            ...(['radio', 'checkbox'].includes(type) ? { on: e.checked } : {}) };
        }).catch(() => null);
        if (!info || ['hidden', 'password', 'file'].includes(info.type) || !info.label) continue;
        const ref = `e${this.refs.size + 1}`;
        this.refs.set(ref, { el, ...info });
        controls.push({ ref, ...info, label: maskNumbers(info.label), ...(info.value ? { value: maskNumbers(info.value) } : {}) });
        if (this.refs.size >= 300) break;
      }
      const seen = await frame.evaluate(() => {
        const bodies = [...document.querySelectorAll('tbody')].filter((b) => b.rows.length > 3);
        const inBody = (n) => bodies.some((b) => b.contains(n));
        const lines = [...document.querySelectorAll('h1,h2,h3,p,li,dt,dd,span,strong,div,tfoot tr,caption')]
          .filter((e) => e.getClientRects().length && !inBody(e) && ![...e.children].some((c) => /^(DIV|P|TABLE|UL|DL|SECTION|FORM)$/.test(c.tagName)))
          .map((e) => e.innerText.replace(/\s+/g, ' ').trim())
          .filter((t) => t && t.length < 120 && (/건|합계|총|기간|없습니다|오류/.test(t)));
        return { lines: [...new Set(lines)].slice(0, 40), rows: bodies.reduce((n, b) => n + b.rows.length, 0) };
      }).catch(() => ({ lines: [], rows: 0 }));
      facts.push(...seen.lines.map(maskNumbers));
      tableRows += seen.rows;
    }
    return { title: await this.page.title(), controls, facts, tableRows, notices: this.notices.splice(0) };
  }

  async #ref(ref) {
    await this.#assertMyTurn();
    const found = this.refs.get(ref);
    if (!found) throw new Error('LOOK_AGAIN');
    if (isDangerous(found.label)) throw new Error('NOT_ALLOWED_BUTTON');
    return found;
  }

  async click(ref) {
    const { el } = await this.#ref(ref);
    await el.click({ timeout: 10_000 });
    await this.page.waitForLoadState('domcontentloaded').catch(() => {});
    await this.page.waitForLoadState('networkidle', { timeout: 5000 }).catch(() => {});
    return this.look();
  }

  async fill(ref, value) {
    const { el, type } = await this.#ref(ref);
    if (type === 'select') await el.selectOption({ label: value }, { timeout: 5000 });
    else await el.fill(value, { timeout: 5000 });
    return { status: 'FILLED' };
  }

  /** 엑셀 단추를 누르고, 받은 파일의 건수·합계를 화면 값과 맞춘다. matched가 true일 때만 저장해도 된다. */
  async download(ref, screen) {
    const { el } = await this.#ref(ref);
    const page = this.page;
    const [file] = await Promise.all([
      Promise.race([page.waitForEvent('download', { timeout: 60_000 }), this.context.waitForEvent('page', { timeout: 60_000 }).then((p) => p.waitForEvent('download', { timeout: 60_000 }))]),
      el.click({ timeout: 10_000 }),
    ]);
    const buffer = await fs.readFile(await file.path());
    await file.delete().catch(() => {});
    if (buffer.length > 20 * 1024 * 1024) throw new Error('FILE_TOO_LARGE');
    const summary = summarize(readRows(buffer));
    await fs.mkdir(this.downloadDir, { recursive: true, mode: 0o700 });
    const target = path.join(this.downloadDir, `${crypto.randomUUID()}.json`);
    const compared = compareWithScreen(summary, screen);
    await fs.writeFile(target, JSON.stringify({ header: summary.header, rows: summary.rows }), { mode: 0o600 });
    return { rowsFile: target, header: summary.header, amountColumn: summary.amountColumn, count: summary.count, total: summary.total, ...compared };
  }

  async close() {
    await this.browser.close();
    return { status: 'CLOSED' };
  }
}
