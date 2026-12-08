export const vatFields = ['salesSupply', 'salesVat', 'purchaseSupply', 'purchaseVat'];

export class PhoneRequired extends Error {
  constructor() { super('PHONE_REQUIRED'); }
}

export function siteConfig(domain, config, allowLoopback) {
  if (!domain || !config) throw new Error('SITE_NOT_CONFIGURED');
  const origins = new Set(config.origins.map((literal) => {
    const url = new URL(literal);
    if (literal !== url.origin || url.username || url.password) throw new Error('INVALID_SITE_ORIGIN');
    if (allowLoopback && url.protocol === 'http:' && url.hostname === 'localhost' && domain === 'localhost') return literal;
    if (url.protocol !== 'https:' || url.port ||
        (url.hostname !== domain && !url.hostname.endsWith('.' + domain))) {
      throw new Error('INVALID_SITE_ORIGIN');
    }
    return literal;
  }));
  const configUrl = (literal) => {
    const url = new URL(literal);
    if (!origins.has(url.origin) || url.username || url.password) throw new Error('INVALID_SITE_URL');
    return url;
  };
  const login = configUrl(config.loginUrl);
  configUrl(config.workUrl);
  const postRules = new Map();
  for (const rule of config.postRules || []) {
    const endpoint = configUrl(rule.url);
    if (endpoint.search || endpoint.hash || postRules.has(endpoint.href)) throw new Error('INVALID_POST_RULE');
    const actionIds = rule.actionIds || [];
    if (!Array.isArray(actionIds) || actionIds.some((id) => typeof id !== 'string' || !id.trim() || id.length > 150)) {
      throw new Error('INVALID_POST_ACTION');
    }
    if ((actionIds.length > 0 && !['query', 'form'].includes(rule.actionIdSource)) ||
        (actionIds.length === 0 && (rule.actionIdSource || multiplexed(endpoint)))) {
      throw new Error('INVALID_POST_ACTION_SOURCE');
    }
    postRules.set(endpoint.href, {actionIds: new Set(actionIds), source: rule.actionIdSource});
  }
  return {...config, domain, origins, postRules, loginOrigin: login.origin};
}

function multiplexed(url) {
  return /(?:^|\/)wqAction\.do(?:$|[;/])/i.test(decodeURIComponent(url.pathname));
}

export function permitsRequest(config, url, method, body, contentType = '') {
  if (!config.origins.has(url.origin) || url.username || url.password) return false;
  const post = method === 'POST';
  if (!post && !['GET', 'HEAD'].includes(method)) return false;
  const rule = config.postRules.get(url.origin + url.pathname);
  if (!post && !multiplexed(url)) return true;
  if (!rule) return false;

  const query = url.searchParams.getAll('actionId');
  const mediaType = contentType.split(';', 1)[0].trim().toLowerCase();
  const isForm = mediaType === 'application/x-www-form-urlencoded';
  if (body && rule.source && !isForm) {
    if (mediaType !== 'application/json') return false;
    try {
      const nodes = [JSON.parse(body)];
      while (nodes.length) {
        const node = nodes.pop();
        if (node && typeof node === 'object') {
          if (Object.hasOwn(node, 'actionId')) return false;
          for (const value of Object.values(node)) nodes.push(value);
        }
      }
    } catch {
      return false;
    }
  }
  const form = isForm ? new URLSearchParams(body || '').getAll('actionId') : [];
  if (!rule.source) return query.length + form.length === 0;
  const selected = rule.source === 'query' ? query : form;
  return query.length + form.length === 1 && selected.length === 1 && rule.actionIds.has(selected[0]);
}

export function scopedState(state, config) {
  const {domain: site, origins} = config;
  if (!state) return undefined;
  const hosts = [...origins].map((value) => new URL(value).hostname);
  return {
    cookies: (state.cookies || []).filter((cookie) => {
      const domain = cookie.domain.replace(/^\./, '').toLowerCase();
      const insideSite = domain === site || domain.endsWith('.' + site);
      return insideSite && hosts.some((host) => host === domain || host.endsWith('.' + domain));
    }),
    origins: (state.origins || []).filter((entry) => origins.has(entry.origin)),
  };
}

const genericChallenge = [
  'input[autocomplete="one-time-code"]',
  'input[name="otp" i]',
  'input[name="verificationCode" i]',
  'input[name="smsCode" i]',
  'input[id="otp" i]',
  'input[type="password"][name*="cert" i]',
  'iframe[title*="간편인증"]',
  'iframe[title*="공동인증서"]',
  'iframe[title*="CAPTCHA" i]',
].join(',');

const blockedPages = new WeakSet();

export function watchAccess(page) {
  page.on('response', (response) => {
    if (!['document', 'xhr', 'fetch'].includes(response.request().resourceType())) return;
    if ([403, 429].includes(response.status())) blockedPages.add(page);
  });
}

async function challenge(page, config) {
  if (blockedPages.has(page) || await page.getByText(
    /자동\s*접속.{0,12}(차단|금지)|보안\s*문자를\s*입력|접속이\s*제한되었습니다/
  ).filter({visible: true}).first().isVisible()) throw new PhoneRequired();
  const markers = config.challenge ? [genericChallenge, config.challenge] : [genericChallenge];
  for (const frame of page.frames()) {
    for (const selector of markers) {
      if (await frame.locator(selector).filter({visible: true}).first().isVisible()) {
        throw new PhoneRequired();
      }
    }
  }
}

async function waitStage(page, config, stages, timeout = 12_000) {
  const end = Date.now() + timeout;
  while (Date.now() < end) {
    await challenge(page, config);
    for (const [name, selector] of stages) {
      if (selector && await page.locator(selector).filter({visible: true}).first().isVisible()) return name;
    }
    await new Promise((resolve) => setTimeout(resolve, 120));
  }
  throw new PhoneRequired();
}

export async function openWork(page, config) {
  await page.goto(config.workUrl, {waitUntil: 'domcontentloaded'});
  if (await waitStage(page, config, [['work', config.ready], ['login', config.user]]) === 'work') return true;
  return false;
}

export async function login(page, config, getPassword) {
  await page.goto(config.loginUrl, {waitUntil: 'domcontentloaded'});
  const stage = await waitStage(page, config, [['logged', config.logged], ['login', config.user]]);
  if (stage === 'logged') return false;
  if (new URL(page.url()).origin !== config.loginOrigin) throw new PhoneRequired();
  const user = page.locator(config.user);
  const password = page.locator(config.password);
  const signIn = page.locator(config.signIn);
  if (!await password.isVisible() || !await signIn.isVisible() ||
      !await password.evaluate((field) => field instanceof HTMLInputElement && field.type === 'password')) {
    throw new PhoneRequired();
  }
  let secret = (await getPassword())?.secret;
  if (!secret || typeof secret.loginId !== 'string' || typeof secret.password !== 'string') throw new PhoneRequired();
  try {
    await challenge(page, config);
    if (new URL(page.url()).origin !== config.loginOrigin) throw new PhoneRequired();
    await user.fill(secret.loginId);
    await challenge(page, config);
    await password.fill(secret.password);
    await challenge(page, config);
    await signIn.click();
  } finally {
    secret = undefined;
  }
  const result = await waitStage(page, config, [['logged', config.logged], ['denied', config.loginFailed]]);
  if (result !== 'logged') throw new PhoneRequired();
  return true;
}

function won(text, signed = true) {
  const raw = text.trim().replace(/\s*(?:원|건)$/, '');
  if (!/^-?(?:\d+|\d{1,3}(?:,\d{3})+)$/.test(raw)) throw new Error('INVALID_AMOUNT');
  const value = Number(raw.replaceAll(',', ''));
  if (!Number.isSafeInteger(value) || Math.abs(value) > 999_999_999_999 || (!signed && value < 0)) {
    throw new Error('INVALID_AMOUNT');
  }
  return value;
}

const issuers = new Map(Object.entries({
  '신한': '신한', 'KB국민': 'KB국민', '국민': 'KB국민', '삼성': '삼성', '현대': '현대',
  '롯데': '롯데', 'BC': '비씨', '비씨': '비씨', '하나': '하나', '우리': '우리',
  'NH농협': 'NH농협', '농협': 'NH농협', '씨티': '씨티', '수협': '수협',
  '광주': '광주', '전북': '전북', '제주': '제주', '기타': '기타',
}));

export async function work(page, job, config) {
  if (job.task === 'HOMETAX_FILL') {
    await challenge(page, config);
    const period = (await page.locator(config.filingPeriod).innerText()).trim();
    if (period !== job.form?.period || !await page.locator(config.reviewBoundary).isVisible()) {
      throw new Error('INVALID_FILING_FORM');
    }
    for (const field of vatFields) {
      await challenge(page, config);
      const amount = job.form[field];
      if (!Number.isSafeInteger(amount) || amount < 0) throw new Error('INVALID_FILING_FORM');
      const input = page.locator(config.fields[field]);
      await input.fill(String(amount));
      if (won(await input.inputValue(), false) !== amount) throw new Error('INVALID_FILING_FORM');
    }
    await challenge(page, config);
    if (!await page.locator(config.reviewBoundary).isVisible()) throw new Error('REVIEW_BOUNDARY_MISSING');
    return {outcome: 'DONE'};
  }

  await challenge(page, config);
  const from = page.locator(config.from);
  const through = page.locator(config.through);
  await from.fill(job.from);
  await through.fill(job.through);
  await challenge(page, config);
  await page.locator(config.query).click();
  await waitStage(page, config, [['results', config.resultReady]]);
  if (await from.inputValue() !== job.from || await through.inputValue() !== job.through) {
    throw new Error('INVALID_QUERY_PERIOD');
  }
  const total = won(await page.locator(config.total).innerText());
  if (job.task !== 'CARD_SALES') {
    return {outcome: 'DONE', total, count: won(await page.locator(config.count).innerText(), false)};
  }
  const rows = [];
  const source = page.locator(config.rows);
  if (await source.count() > 100) throw new Error('INVALID_SALES_ROWS');
  for (const row of await source.all()) {
    const label = (await row.locator(config.issuer).innerText()).trim().replace(/카드$/, '');
    const issuer = issuers.get(label);
    if (!issuer) throw new Error('INVALID_ISSUER');
    const entry = {issuer, amount: won(await row.locator(config.amount).innerText())};
    if (config.cardNumber) {
      const field = row.locator(config.cardNumber);
      if (await field.count() === 1) {
        const masked = (await field.innerText()).trim().replace(/[\s-]/g, '');
        const lastFour = /^(?:[\d*•●xX]{8,15})?(\d{4})$/.exec(masked)?.[1];
        if (lastFour) entry.lastFour = lastFour;
      }
    }
    rows.push(entry);
  }
  if (rows.reduce((sum, row) => sum + row.amount, 0) !== total) throw new Error('SALES_TOTAL_MISMATCH');
  return {outcome: 'DONE', total, rows};
}
