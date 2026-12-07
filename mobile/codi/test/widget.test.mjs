import assert from 'node:assert/strict';
import { test } from 'node:test';
import widget from '../../../src/main/resources/static/js/codi_widget.js';

function page({ plugin, search = '', micDisabled = false } = {}) {
  const listeners = [], appended = [], replaced = [];
  const nodes = {
    codiWorkStatus: { textContent: '' },
    codiWorkCommand: { value: '' },
    codiWorkMic: { disabled: micDisabled, clicks: 0, click() { this.clicks++; } }
  };
  const nav = { appendChild(node) { appended.push(node); } };
  const doc = {
    getElementById: id => nodes[id] ?? appended.find(node => node.id === id) ?? null,
    querySelector: selector => selector === '.codi-bar nav' ? nav : null,
    createElement: () => ({ addEventListener(type, callback) { this[type] = callback; } }),
    addEventListener: (type, callback, capture) => listeners.push({ type, callback, capture })
  };
  const win = {
    Capacitor: plugin ? { Plugins: { CodiWidget: plugin } } : undefined,
    location: { search, pathname: '/codi' },
    history: { replaceState: (...args) => replaced.push(args) }
  };
  return { win, doc, nodes, appended, listeners, replaced };
}

const flush = () => new Promise(resolve => setImmediate(resolve));

test('given spoken widget requests when checking command then only short widget asks match', () => {
  // given
  const yes = ['코디 위젯 만들어 줘', '위젯 해 줘', '홈 화면에 위젯 추가해줘'];
  const no = ['민수 3시에 왔어', '위젯이 뭐야?', ''];
  // when / then
  for (const text of yes) assert.equal(widget.isWidgetCommand(text), true, text);
  for (const text of no) assert.equal(widget.isWidgetCommand(text), false, text);
});

test('given native plugin results when pinning then each status gets a plain message', async () => {
  // given
  const statuses = ['requested', 'already', 'unsupported', 'weird'];
  // when
  const messages = await Promise.all(statuses.map(status => widget.pinWidget({ requestPin: async () => ({ status }) })));
  // then
  assert.deepEqual(messages, [widget.MESSAGES.requested, widget.MESSAGES.already, widget.MESSAGES.unsupported, widget.MESSAGES.failed]);
  assert.equal(await widget.pinWidget(undefined), widget.MESSAGES.missing);
  assert.equal(await widget.pinWidget({ requestPin: async () => { throw new Error('x'); } }), widget.MESSAGES.failed);
});

test('given app with widget plugin when chat page loads then pin button appears and widget refreshes', async () => {
  // given
  let refreshed = 0, pinned = 0;
  const plugin = { isSupported: async () => ({ supported: true, placed: false }), refresh: async () => { refreshed++; },
    requestPin: async () => { pinned++; return { status: 'requested' }; } };
  const { win, doc, nodes, appended } = page({ plugin });
  // when
  widget.bindCodiWidget(win, doc);
  await flush();
  await appended[0].click();
  // then
  assert.equal(appended[0].textContent, '코디 위젯 만들어 줘');
  assert.equal(refreshed, 1);
  assert.equal(pinned, 1);
  assert.equal(nodes.codiWorkStatus.textContent, widget.MESSAGES.requested);
});

test('given typed widget command when form submits then it pins instead of sending to the agent', async () => {
  // given
  let pinned = 0, stopped = 0, prevented = 0;
  const plugin = { isSupported: async () => ({ supported: true }), requestPin: async () => { pinned++; return { status: 'already' }; } };
  const { win, doc, nodes, listeners } = page({ plugin });
  widget.bindCodiWidget(win, doc);
  nodes.codiWorkCommand.value = '코디 위젯 만들어 줘';
  const submit = listeners.find(l => l.type === 'submit');
  // when
  submit.callback({ target: { id: 'codiWorkForm' }, preventDefault: () => prevented++, stopImmediatePropagation: () => stopped++ });
  await flush();
  // then
  assert.equal(submit.capture, true);
  assert.deepEqual([pinned, stopped, prevented], [1, 1, 1]);
  assert.equal(nodes.codiWorkCommand.value, '');
  assert.equal(nodes.codiWorkStatus.textContent, widget.MESSAGES.already);
});

test('given ordinary message when form submits then agent receives it untouched', () => {
  // given
  const { win, doc, nodes, listeners } = page({});
  widget.bindCodiWidget(win, doc);
  nodes.codiWorkCommand.value = '민수 3시에 왔어';
  let stopped = 0;
  // when
  listeners.find(l => l.type === 'submit').callback({ target: { id: 'codiWorkForm' }, preventDefault() {}, stopImmediatePropagation: () => stopped++ });
  // then
  assert.equal(stopped, 0);
  assert.equal(nodes.codiWorkCommand.value, '민수 3시에 왔어');
});

test('given widget deep link when mic becomes ready then voice input starts once and query is cleared', () => {
  // given
  const { win, doc, nodes, replaced } = page({ search: '?voice=1', micDisabled: true });
  const timers = [];
  // when
  widget.bindCodiWidget(win, doc);
  widget.startVoiceWhenReady(doc, fn => timers.push(fn), 2);
  nodes.codiWorkMic.disabled = false;
  timers.shift()();
  // then
  assert.equal(nodes.codiWorkMic.clicks, 1);
  assert.deepEqual(replaced[0], [null, '', '/codi']);
  assert.equal(widget.wantsVoice(''), false);
});

test('given voice conversation button exists when deep link starts voice then talk is pressed instead of dictation mic', () => {
  // given
  const { doc, nodes } = page({});
  nodes.codiTalk = { disabled: false, clicks: 0, click() { this.clicks++; } };
  // when
  widget.startVoiceWhenReady(doc, () => {}, 0);
  // then
  assert.equal(nodes.codiTalk.clicks, 1);
  assert.equal(nodes.codiWorkMic.clicks, 0);
});
