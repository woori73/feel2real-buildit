const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
function node() {
  return { textContent: '', innerHTML: '', hidden: true, disabled: false, value: '', events: {},
    classList: { toggle() {} }, setAttribute() {}, focus() {},
    addEventListener(name, handler) { this.events[name] = handler; } };
}
async function admin(emailRegistered = true, fail = false) {
  const ids = Object.fromEntries(['memberBody', 'sectionSubtitle', 'tpConfirmRows', 'tpSameNick', 'tpConfirmError',
    'tpIssueBtn', 'tpConfirm', 'tpResult', 'tpResultWho', 'userName', 'tpRecipientBox', 'tpRecipient'].map(id => [id, node()]));
  const member = { userId: 12, displayName: '예시 회원', loginId: 'student01', role: 'STUDENT', emailRegistered };
  const calls = [];
  const context = { window: { AdminMembersView: require('../../main/resources/static/js/admin_members_view.js'), userDisplayName: () => '관리자' },
    document: { getElementById: id => ids[id], querySelectorAll: () => [] }, location: {},
    ensureCurrentUser: async () => ({ role: 'ADMIN' }),
    fetchAuth: async (url, options) => { calls.push([url, options]); return options
      ? { ok: !fail, json: async () => ({ loginId: member.loginId, displayName: member.displayName, emailSent: true, sentTo: 'st*******@naver.com' }), text: async () => '메일 발송 실패' }
      : { ok: true, json: async () => [member] }; } };
  vm.runInNewContext(fs.readFileSync('src/main/resources/static/js/admin_members.js', 'utf8'), context);
  await new Promise(resolve => setImmediate(resolve));
  ids.memberBody.events.click({ target: { closest: () => ({ dataset: { issue: '0' } }) } });
  return { ids, calls };
}
test('given registered email when admin issues then email success without password or clipboard elements', async () => {
  // given
  const { ids, calls } = await admin();
  assert.equal(ids.tpIssueBtn.disabled, false);
  // when
  await ids.tpIssueBtn.events.click();
  // then
  assert.equal(ids.tpResult.hidden, false);
  assert.equal(ids.tpResultWho.textContent, '예시 회원 (student01) → st*******@naver.com');
  assert.equal(calls[1][0], '/api/admin/members/12/temporary-password');
  assert.equal(calls[1][1].body, undefined);
  assert.equal(ids.tpRecipientBox.hidden, true);
});
test('given no email when confirm opens then recipient is prefilled and sent only after admin clicks', async () => {
  // given
  const { ids, calls } = await admin(false);
  assert.equal(ids.tpIssueBtn.disabled, false);
  assert.equal(ids.tpRecipientBox.hidden, false);
  assert.equal(ids.tpRecipient.value, 'student01@naver.com');
  assert.equal(calls.length, 1);
  // when
  await ids.tpIssueBtn.events.click();
  // then
  assert.deepEqual(JSON.parse(calls[1][1].body), { email: 'student01@naver.com' });
  assert.equal(ids.tpResult.hidden, false);
});
test('given mail rejection when admin issues then show error and allow retry without success', async () => {
  // given
  const { ids } = await admin(true, true);
  // when
  await ids.tpIssueBtn.events.click();
  // then
  assert.equal(ids.tpResult.hidden, true);
  assert.match(ids.tpConfirmError.textContent, /발송 실패/);
  assert.equal(ids.tpIssueBtn.disabled, false);
});
test('given self reset when response arrives then show email instruction without rendering any credential', async () => {
  // given
  const form = node(), button = node(), error = node(), modal = node(), email = node();
  form.loginId = node(); form.loginId.value = 'member';
  form.email = node(); form.email.value = 'member@example.com';
  form.querySelector = () => button;
  const selector = { '[data-password-reset-request-form]': form, '[data-password-reset-error]': error,
    '[data-password-reset-result]': modal, '[data-password-reset-result-email]': email };
  const context = { document: { querySelector: key => selector[key] || null, addEventListener() {} },
    fetch: async () => ({ ok: true, json: async () => ({ email: 'member@example.com', temporaryPassword: 'MUST_NOT_RENDER' }) }) };
  vm.runInNewContext(fs.readFileSync('src/main/resources/static/js/password_reset_request.js', 'utf8'), context);
  // when
  await form.events.submit({ preventDefault() {} });
  // then
  assert.equal(modal.hidden, false);
  assert.equal(email.textContent, 'member@example.com');
  assert.equal(button.disabled, false);
  assert.equal(error.textContent, '');
});
