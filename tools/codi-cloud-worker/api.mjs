export function workerApi(base, token, {allowLoopback = false} = {}) {
  const origin = new URL(base);
  const local = allowLoopback && origin.hostname === 'localhost' && origin.protocol === 'http:';
  if (origin.username || origin.password || origin.pathname !== '/' || origin.search || origin.hash ||
      (origin.protocol !== 'https:' && !local)) {
    throw new Error('INVALID_F2R_ORIGIN');
  }

  async function request(method, path, {job, body, approvalId, signal, timeoutMs = 8000} = {}) {
    const headers = {Authorization: 'Bearer ' + token, Origin: origin.origin};
    if (job) headers['X-Codi-Job-Lease'] = job.lease;
    if (approvalId) headers['X-Codi-Vault-Approval'] = approvalId;
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    return fetch(new URL('/api/codi-vault-worker/cloud' + path, origin), {
      method, headers, redirect: 'error', cache: 'no-store',
      signal: signal ? AbortSignal.any([signal, AbortSignal.timeout(timeoutMs)]) : AbortSignal.timeout(timeoutMs),
      body: body === undefined ? undefined : JSON.stringify(body)
    });
  }

  async function read(method, path, {empty = [], ...options} = {}) {
    const response = await request(method, path, options);
    if (empty.includes(response.status)) {
      await response.body?.cancel();
      return null;
    }
    if (!response.ok) {
      await response.body?.cancel();
      throw new Error('F2R_WORKER_REQUEST_FAILED');
    }
    return response.json();
  }

  function uuid(id) {
    if (!/^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/.test(id)) throw new Error('INVALID_IDENTIFIER');
    return id;
  }

  function jobPath(job, suffix) {
    return '/jobs/' + uuid(job.id) + suffix;
  }

  async function finishAttempt(job, result) {
    const response = await request('POST', jobPath(job, '/finish'), {job, body: result, timeoutMs: 2500});
    await response.body?.cancel();
    if (response.status !== 204) throw new Error('F2R_WORKER_FINISH_FAILED');
  }

  return {
    claim: (signal) => read('POST', '/claim', {signal, empty: [204]}),
    requestApproval: (job, signal) => read('POST', '/approvals', {job, signal, body: {jobId: uuid(job.id)}}),
    approval: (job, id, signal) => read('GET', '/approvals/' + uuid(id) + '?jobId=' + uuid(job.id), {job, signal}),
    session: (job, approvalId, signal) => read('POST', jobPath(job, '/sessions/open'),
      {job, approvalId, signal, empty: [404, 409]}),
    password: (job, approvalId, signal) => read('POST', jobPath(job, '/secrets'),
      {job, approvalId, signal, empty: [404, 409]}),
    saveSession: (job, approvalId, state, signal) => read('POST', jobPath(job, '/sessions'),
      {job, approvalId, signal, body: state}),
    async finish(job, result) {
      try {
        await finishAttempt(job, result);
        return result.outcome;
      } catch {
        await finishAttempt(job, {outcome: 'FAILED'});
        return 'FAILED';
      }
    }
  };
}
