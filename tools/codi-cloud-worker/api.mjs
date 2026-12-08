export function workerApi(base, token, {allowLoopback = false} = {}) {
  const origin = new URL(base);
  const local = allowLoopback && origin.hostname === 'localhost' && origin.protocol === 'http:';
  if (origin.username || origin.password || origin.pathname !== '/' || origin.search || origin.hash ||
      (origin.protocol !== 'https:' && !local)) {
    throw new Error('INVALID_F2R_ORIGIN');
  }

  async function request(method, path, job, body, approvalId) {
    const headers = {Authorization: 'Bearer ' + token, Origin: origin.origin};
    if (job) headers['X-Codi-Job-Lease'] = job.lease;
    if (approvalId) headers['X-Codi-Vault-Approval'] = approvalId;
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    return fetch(new URL('/api/codi-vault-worker/cloud' + path, origin), {
      method, headers, redirect: 'error', cache: 'no-store',
      signal: AbortSignal.timeout(8_000),
      body: body === undefined ? undefined : JSON.stringify(body)
    });
  }

  async function read(method, path, {job, body, approvalId, empty = []} = {}) {
    const response = await request(method, path, job, body, approvalId);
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

  return {
    claim: () => read('POST', '/claim', {empty: [204]}),
    requestApproval: (job) => read('POST', '/approvals', {job, body: {jobId: uuid(job.id)}}),
    approval: (job, id) => read('GET', '/approvals/' + uuid(id) + '?jobId=' + uuid(job.id), {job}),
    session: (job, approvalId) => read('POST', jobPath(job, '/sessions/open'), {job, approvalId, empty: [404, 409]}),
    password: (job, approvalId) => read('POST', jobPath(job, '/secrets'), {job, approvalId, empty: [404, 409]}),
    saveSession: (job, approvalId, state) => read('POST', jobPath(job, '/sessions'), {job, approvalId, body: state}),
    async finish(job, result) {
      const response = await request('POST', jobPath(job, '/finish'), job, result);
      await response.body?.cancel();
      if (response.status !== 204) throw new Error('F2R_WORKER_FINISH_FAILED');
    }
  };
}
