import {EventEmitter, once} from 'node:events';
import {createServer} from 'node:http';
import {mkdtemp, readdir, rm} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import test from 'node:test';
import assert from 'node:assert/strict';
import {workerApi} from './api.mjs';
import {APPROVAL_MAX_MS, runOnce} from './worker.mjs';
import {runWorker} from './run.mjs';
import {permitsRequest, siteConfig} from './sites.mjs';

const password = 'fake-vault-password-62';
const cookie = 'fake-session-cookie-27';
const token = 'fake-dedicated-token';
const id = 'deddc44c-1111-4444-8111-8dadebeda999';
const lease = 'a'.repeat(43);
const approvalId = 'deddc44c-2222-4444-8111-8dadebeda999';
const loopback = ['http:', '', 'localhost'].join('/');
const form = {period: '2026-H2', salesSupply: 900, salesVat: 90, purchaseSupply: 110, purchaseVat: 11};

const loginPage = '<form method="post" action="/login"><input id="user" name="user">' +
  '<input id="password" name="password" type="password"><button id="sign-in">로그인</button></form>';
const reportPage = '<form method="get" action="/report"><input id="ready" aria-label="조회 준비">' +
  '<input id="from" name="from" type="date"><input id="through" name="through" type="date">' +
  '<button id="query">조회</button></form>';
const taxPage = '<div id="ready">신고서</div><span id="period">2026-H2</span><form method="post" action="/tax/submit">' +
  Object.keys(form).filter((key) => key !== 'period').map((key) => '<input id="' + key + '" type="number">').join('') +
  '<button id="final-submit">제출</button></form>';

async function fixture(t, {
  approved = true, session, otp = false, blocked = false, task = 'CARD_SALES', unsafeTotal = false,
  approvalStates = ['APPROVED'], statusPolls = ['APPROVED'], lastApprovalStatus = 'APPROVED',
  finishFailures = [], holdWork, approvalWaitMs,
} = {}) {
  let isVaultApproved = false;
  const history = [];
  const logs = [];
  const root = await mkdtemp(join(tmpdir(), 'codi-fixture-'));
  const server = createServer(async (req, res) => {
    const url = new URL(req.url, loopback);
    const send = (data) => {
      res.setHeader('content-type', 'application/json');
      res.end(JSON.stringify(data));
    };
    const redirect = (target) => {
      res.statusCode = 302;
      res.setHeader('location', target);
      res.end();
    };
    if (url.pathname.startsWith('/api/')) {
      assert.equal(req.headers.authorization, 'Bearer ' + token);
      const action = url.pathname.split('/').slice(4).join('/').replace('jobs/' + id + '/', '');
      history.push(action);
      if (action === 'claim') {
        if (!approved) { res.statusCode = 204; return res.end(); }
        return send({id, lease, task, siteHost: 'localhost', preferredWorker: 'CLOUD_BROWSER', from: '2026-12-01', through: '2026-12-08', form});
      }
      assert.equal(req.headers['x-codi-job-lease'], lease);
      let payload = '';
      for await (const chunk of req) payload += chunk;
      if (action === 'approvals') {
        assert.equal(req.method, 'POST');
        assert.deepEqual(JSON.parse(payload), {jobId: id});
        const status = approvalStates.shift() ?? 'APPROVED';
        isVaultApproved = status === 'APPROVED';
        return send({id: approvalId, status});
      }
      if (action === 'approvals/' + approvalId) {
        assert.equal(req.method, 'GET');
        assert.equal(url.searchParams.get('jobId'), id);
        const status = statusPolls.shift() ?? lastApprovalStatus;
        isVaultApproved = status === 'APPROVED';
        return send({id: approvalId, status});
      }
      if (['sessions/open', 'secrets', 'sessions'].includes(action)) {
        assert.equal(isVaultApproved, true);
        assert.equal(req.headers['x-codi-vault-approval'], approvalId);
      }
      if (action === 'sessions/open') {
        if (!session) { res.statusCode = 404; return res.end(); }
        return send({state: {cookies: [{name: 'sid', value: session, domain: 'localhost', path: '/',
          expires: -1, httpOnly: true, secure: false, sameSite: 'Lax'}], origins: []}});
      }
      if (action === 'secrets') return send({secret: {loginId: 'fixture-owner', password}});
      if (action === 'sessions') {
        assert.equal(JSON.parse(payload).cookies.find((value) => value.name === 'sid')?.value, cookie);
        return send({saved: true});
      }
      assert.equal(action, 'finish');
      history.push(JSON.parse(payload));
      const failure = finishFailures.shift();
      if (failure === 'NETWORK') return req.socket.destroy();
      res.statusCode = failure || 204;
      return res.end();
    }
    history.push(req.method + ' ' + url.pathname);
    res.setHeader('content-type', 'text/html; charset=UTF-8');
    if (holdWork && url.pathname === '/report') {
      holdWork();
      return;
    }
    if (blocked && url.pathname === '/report') {
      res.statusCode = 429;
      return res.end('자동 접속 차단');
    }
    if (url.pathname === '/login' && req.method === 'POST') {
      let payload = '';
      for await (const chunk of req) payload += chunk;
      assert.equal(new URLSearchParams(payload).get('password'), password);
      if (otp) return redirect('/otp');
      res.setHeader('set-cookie', 'sid=' + cookie + '; Path=/; HttpOnly');
      return redirect('/signed-in');
    }
    if (url.pathname === '/login') return res.end(loginPage);
    if (url.pathname === '/otp') return res.end('<label>인증번호<input autocomplete="one-time-code"></label>');
    if (url.pathname === '/signed-in') return res.end('<div id="logged">로그인 끝남</div>');
    if (url.pathname === '/tax/submit') { res.statusCode = 500; return res.end(); }
    if (!req.headers.cookie?.includes('sid=' + cookie)) return redirect('/login');
    if (url.pathname === '/tax') return res.end(taxPage);
    if (url.searchParams.get('from') === '2026-12-01' && url.searchParams.get('through') === '2026-12-08') {
      const summary = unsafeTotal ? '4321000011115678' : '12,000원';
      return res.end(reportPage.replace('name="from"', 'name="from" value="2026-12-01"')
        .replace('name="through"', 'name="through" value="2026-12-08"') +
        '<div id="result"><strong id="total">' + summary + '</strong><span id="count">2건</span>' +
        '<div class="row"><span class="issuer">신한카드</span><span class="amount">12,000원</span>' +
        '<span class="number">4321-0000-1111-5678</span></div></div>');
    }
    res.end(reportPage);
  });
  server.listen(0, 'localhost');
  await once(server, 'listening');
  t.after(async () => {
    server.closeAllConnections();
    await new Promise((resolve) => server.close(resolve));
    await rm(root, {recursive: true, force: true});
  });
  const url = loopback + ':' + server.address().port;
  const config = {origins: [url], loginUrl: url + '/login', workUrl: url + (task === 'HOMETAX_FILL' ? '/tax' : '/report'),
    postRules: [{url: url + '/login'}], ready: '#ready', logged: '#logged', user: '#user',
    password: '#password', signIn: '#sign-in', from: '#from', through: '#through', query: '#query',
    total: '#total', count: '#count', resultReady: '#result', rows: '.row', issuer: '.issuer',
    amount: '.amount', cardNumber: '.number', filingPeriod: '#period', reviewBoundary: '#final-submit',
    fields: Object.fromEntries(Object.keys(form).map((key) => [key, '#' + key])),
  };
  const options = {api: workerApi(url, token, {allowLoopback: true}), configs: {[task]: config},
    tmpRoot: root, executablePath: process.env.TEST_CHROMIUM_EXECUTABLE, testBrowser: true,
    approvalWaitMs, approvalPollMs: 2, log: (value) => logs.push(value)};
  return {history, logs, root, options, run: () => runOnce(options)};
}

test('given approval is absent, when the worker polls, then no browser or vault are used', async (t) => {
  const f = await fixture(t, {approved: false});
  assert.equal(await f.run(), 'IDLE');
  assert.deepEqual(f.history, ['claim']);
  assert.deepEqual(await readdir(f.root), []);
});

test('given approval and a valid session, when monthly sales run, then the session is used and only last four are emitted', async (t) => {
  const f = await fixture(t, {session: cookie});
  assert.equal(await f.run(), 'DONE');
  assert.equal(f.history.includes('secrets'), false);
  assert.deepEqual(f.history.at(-1), {outcome: 'DONE', total: 12_000,
    rows: [{issuer: '신한', amount: 12_000, lastFour: '5678'}]});
  assert.deepEqual(await readdir(f.root), []);
});

test('given an expired session, when login is retried, then the new session is saved without logging credentials', async (t) => {
  const f = await fixture(t, {session: 'expired-fixture-session'});
  assert.equal(await f.run(), 'DONE');
  assert.ok(f.history.indexOf('secrets') > f.history.indexOf('sessions/open'));
  assert.equal(f.history.filter((action) => action === 'approvals').length, 2);
  assert.ok(f.history.indexOf('sessions') > f.history.indexOf('secrets'));
  assert.deepEqual(f.logs, ['DONE']);
  assert.deepEqual(await readdir(f.root), []);
  const emitted = JSON.stringify([f.logs, f.history.at(-1)]);
  for (const forbidden of [password, cookie, 'expired-fixture-session', token, lease, '4321-0000-1111-5678']) {
    assert.equal(emitted.includes(forbidden), false);
  }
});

test('given OTP after password login, when the challenge opens, then the phone alert ends the job', async (t) => {
  const f = await fixture(t, {otp: true});
  assert.equal(await f.run(), 'PHONE_REQUIRED');
  assert.deepEqual(f.history.at(-1), {outcome: 'PHONE_REQUIRED'});
  assert.equal(f.history.includes('sessions'), false);
  assert.equal(f.history.includes('POST /otp'), false);
  assert.deepEqual(await readdir(f.root), []);
});

test('given approved VAT inputs, when HomeTax is filled, then the worker stops before submission', async (t) => {
  const f = await fixture(t, {task: 'HOMETAX_FILL', session: cookie});
  assert.equal(await f.run(), 'DONE');
  assert.equal(f.history.includes('POST /tax/submit'), false);
  assert.deepEqual(f.history.at(-1), {outcome: 'DONE'});
  assert.deepEqual(await readdir(f.root), []);
});

test('given a site returns invalid monetary data, when the result cannot be parsed, then the browser folder is removed', async (t) => {
  const f = await fixture(t, {session: cookie, unsafeTotal: true});
  assert.equal(await f.run(), 'FAILED');
  assert.deepEqual(f.history.at(-1), {outcome: 'FAILED'});
  assert.deepEqual(await readdir(f.root), []);
});

test('given card issuer activity, when a month is queried, then only the total and count reach the server', async (t) => {
  const f = await fixture(t, {session: cookie, task: 'SHINHAN_USAGE'});
  assert.equal(await f.run(), 'DONE');
  assert.deepEqual(f.history.at(-1), {outcome: 'DONE', total: 12_000, count: 2});
});

test('given the site blocks automatic access, when the worker sees HTTP 429, then it alerts before requesting a password', async (t) => {
  const f = await fixture(t, {session: cookie, blocked: true});
  assert.equal(await f.run(), 'PHONE_REQUIRED');
  assert.equal(f.history.includes('secrets'), false);
  assert.deepEqual(f.history.at(-1), {outcome: 'PHONE_REQUIRED'});
});

test('given approval stays pending, when polling advances, then session opens only after approval', async (t) => {
  const f = await fixture(t, {session: cookie, approvalStates: ['PENDING'], statusPolls: ['PENDING', 'APPROVED']});
  assert.equal(await f.run(), 'DONE');
  assert.deepEqual(f.history.slice(0, 5), ['claim', 'approvals',
    'approvals/' + approvalId, 'approvals/' + approvalId, 'sessions/open']);
});

for (const status of ['DENIED', 'EXPIRED']) {
  test('given the approval is ' + status + ', then no vault value is opened and finish records approval wait', async (t) => {
    const f = await fixture(t, {session: cookie, approvalStates: ['PENDING'], statusPolls: [status]});
    assert.equal(await f.run(), 'APPROVAL_WAIT');
    assert.deepEqual(f.history, ['claim', 'approvals', 'approvals/' + approvalId, 'finish', {outcome: 'APPROVAL_WAIT'}]);
    assert.deepEqual(await readdir(f.root), []);
  });
}

test('given the password approval is denied, then the stale session cannot fall through to a secret', async (t) => {
  const f = await fixture(t, {session: 'expired-fixture-session', approvalStates: ['APPROVED', 'DENIED']});
  assert.equal(await f.run(), 'APPROVAL_WAIT');
  assert.equal(f.history.includes('secrets'), false);
  assert.equal(f.history.includes('finish'), true);
  assert.deepEqual(await readdir(f.root), []);
});


test('given a pending approval, when its wait budget expires, then the worker finishes without opening any vault value', async (t) => {
  // given
  const f = await fixture(t, {session: cookie, approvalStates: ['PENDING'], statusPolls: [], lastApprovalStatus: 'PENDING',
    approvalWaitMs: 100});
  assert.equal(APPROVAL_MAX_MS, 12 * 60_000);

  // when
  const outcome = await f.run();

  // then
  assert.equal(outcome, 'APPROVAL_WAIT');
  assert.ok(f.history.some((action) => typeof action === 'string' && action.startsWith('approvals/')));
  assert.equal(f.history.includes('sessions/open'), false);
  assert.deepEqual(f.history.at(-1), {outcome: 'APPROVAL_WAIT'});
});

test('given a claimed job waiting on approval, when the process deadline arrives, then it sends FAILED before returning', async (t) => {
  // given
  const f = await fixture(t, {approvalStates: ['PENDING'], statusPolls: [], lastApprovalStatus: 'PENDING'});

  // when
  const outcome = await runWorker(f.options, {deadlineMs: 160, events: new EventEmitter()});

  // then
  assert.equal(outcome, 'FAILED');
  assert.equal(f.history.includes('sessions/open'), false);
  assert.deepEqual(f.history.slice(-2), ['finish', {outcome: 'FAILED'}]);
  assert.deepEqual(await readdir(f.root), []);
});

test('given a browser is waiting on the site, when the process deadline fires, then the worker closes the browser before finish', async (t) => {
  // given
  let visited = false;
  const f = await fixture(t, {session: cookie, holdWork: () => { visited = true; }});

  // when
  const outcome = await runWorker(f.options, {deadlineMs: 1500, events: new EventEmitter()});

  // then
  assert.equal(visited, true);
  assert.equal(outcome, 'FAILED');
  assert.deepEqual(f.history.slice(-2), ['finish', {outcome: 'FAILED'}]);
  assert.deepEqual(await readdir(f.root), []);
});

for (const event of ['uncaughtException', 'SIGTERM']) {
  test('given a browser is running, when the process receives ' + event + ', then it closes and sends FAILED', async (t) => {
    // given
    const events = new EventEmitter();
    let browserRequestedWork;
    const started = new Promise((resolve) => { browserRequestedWork = resolve; });
    const f = await fixture(t, {session: cookie, holdWork: browserRequestedWork});

    // when
    const running = runWorker(f.options, {events});
    await started;
    events.emit(event);
    const outcome = await running;

    // then
    assert.equal(outcome, 'FAILED');
    assert.deepEqual(f.history.slice(-2), ['finish', {outcome: 'FAILED'}]);
    assert.deepEqual(await readdir(f.root), []);
  });
}

for (const initialFailure of [422, 'NETWORK']) {
  test('given finish fails with ' + initialFailure + ', when notifying F2R, then it retries once with FAILED', async (t) => {
    // given
    const f = await fixture(t, {session: cookie, task: 'KB_USAGE', finishFailures: [initialFailure]});

    // when
    const outcome = await f.run();

    // then
    assert.equal(outcome, 'FAILED');
    assert.deepEqual(f.history.slice(-4), ['finish', {outcome: 'DONE', total: 12_000, count: 2},
      'finish', {outcome: 'FAILED'}]);
  });
}

test('given both finish calls fail, when F2R cannot be reached, then there is no third attempt', async (t) => {
  // given
  const f = await fixture(t, {session: cookie, task: 'KB_USAGE', finishFailures: [409, 'NETWORK']});

  // when
  const operation = f.run();

  // then
  await assert.rejects(operation);
  assert.equal(f.history.filter((entry) => entry === 'finish').length, 2);
  assert.deepEqual(f.history.at(-1), {outcome: 'FAILED'});
});

for (const source of ['query', 'form']) {
  test('given a multiplexed endpoint, when a POST is checked, then only its single allowed action passes (' + source + ')', () => {
    // given
    const endpoint = new URL('/wqAction.do', loopback);
    const config = siteConfig('localhost', {
      origins: [loopback], loginUrl: loopback, workUrl: loopback,
      postRules: [{url: endpoint.href, actionIdSource: source, actionIds: ['fixtureReadOnly']}],
    }, true);
    const formType = 'application/x-www-form-urlencoded';
    const isAllowed = (query, body, type = formType) =>
      permitsRequest(config, new URL(endpoint.href + query), 'POST', body, type);

    const approved = 'actionId=fixtureReadOnly';
    const other = 'actionId=fixtureOther';

    // when
    const accepted = isAllowed(source === 'query' ? '?' + approved : '', source === 'form' ? approved : '');

    // then
    assert.equal(accepted, true);
    assert.equal(isAllowed(source === 'query' ? '?' + other : '', source === 'form' ? other : ''), false);
    assert.equal(isAllowed('', ''), false);
    assert.equal(isAllowed('?' + approved, approved), false);
    assert.equal(isAllowed('', approved, 'application/json'), false);
    assert.equal(isAllowed('?' + approved, '{"nested":{"actionId":"fixtureOther"}}', 'application/json'), false);
    assert.equal(isAllowed('?' + approved, 'fixture-content', 'text/plain'), false);
    if (source === 'query') assert.equal(isAllowed('?' + approved, '{"page":1}', 'application/json'), true);
    assert.equal(permitsRequest(config, endpoint, 'GET'), false);
    assert.throws(() => siteConfig('localhost', {
      origins: [loopback], loginUrl: loopback, workUrl: loopback, postRules: [{url: endpoint.href}],
    }, true), /INVALID_POST_ACTION_SOURCE/);
  });
}
