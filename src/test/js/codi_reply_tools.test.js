const { test } = require('node:test');
const assert = require('node:assert/strict');
const { replyTime, copyText, copyButton } = require('../../main/resources/static/js/codi_reply_tools.js');

test('given a stored reply time when showing it then it reads as Korean month, day and time', () => {
  // given: 지난 대화에서 다시 연 답(서버가 준 원래 시각)
  const stored = '2026-12-10T11:38:00Z';
  const reopened = new Date('2026-12-11T09:00:00Z');
  // when
  const label = replyTime(stored, reopened, 'Asia/Seoul');
  // then: 다시 연 시각이 아니라 원래 시각
  assert.equal(label, '12월 10일 오후 8:38');
});

test('given no stored time when showing a fresh reply then the receive time is used', () => {
  // given
  const received = new Date('2026-12-10T00:05:00Z');
  // when / then
  assert.equal(replyTime(undefined, received, 'Asia/Seoul'), '12월 10일 오전 9:05');
  assert.equal(replyTime('not a date', received, 'Asia/Seoul'), '12월 10일 오전 9:05');
});

test('given midnight and noon when showing then 오전 12시·오후 12시로 읽힌다', () => {
  // given / when / then
  assert.equal(replyTime('2026-12-09T15:00:00Z', undefined, 'Asia/Seoul'), '12월 10일 오전 12:00');
  assert.equal(replyTime('2026-12-10T03:07:00Z', undefined, 'Asia/Seoul'), '12월 10일 오후 12:07');
});

test('given a working clipboard when copying a reply then the plain text is written once', async () => {
  // given
  const written = [];
  const nav = { clipboard: { writeText: async text => { written.push(text); } } };
  // when
  const ok = await copyText('  민수 3시 등원 기록했어요.  ', nav, null);
  // then
  assert.equal(ok, true);
  assert.deepEqual(written, ['민수 3시 등원 기록했어요.']);
});

test('given the WebView blocks the clipboard API when copying then it falls back to execCommand', async () => {
  // given
  const commands = [], appended = [];
  const nav = { clipboard: { writeText: async () => { throw new Error('NotAllowedError'); } } };
  const doc = {
    body: { append: node => appended.push(node) },
    createElement: () => ({ style: {}, setAttribute() {}, select() { this.selected = true; }, remove() { this.removed = true; } }),
    execCommand: command => { commands.push(command); return true; }
  };
  // when
  const ok = await copyText('답 글', nav, doc);
  // then
  assert.equal(ok, true);
  assert.deepEqual(commands, ['copy']);
  assert.equal(appended[0].value, '답 글');
  assert.equal(appended[0].selected, true);
  assert.equal(appended[0].removed, true);
});

test('given a copy button when pressed then it copies the reply and briefly says 복사했어요', async () => {
  // given
  const doc = { createElement: () => ({ attrs: {}, setAttribute(k, v) { this.attrs[k] = v; }, addEventListener(t, f) { this[t] = f; } }) };
  const copied = [], timers = [];
  const button = copyButton(() => '오늘 할 일 세 가지', doc, async text => { copied.push(text); return true; }, fn => timers.push(fn));
  // when
  await button.click();
  // then
  assert.equal(button.attrs['aria-label'], '복사했어요');
  assert.match(button.innerHTML, /복사했어요/);
  assert.deepEqual(copied, ['오늘 할 일 세 가지']);
  timers.shift()();
  assert.equal(button.attrs['aria-label'], '답 복사');
});
