const test = require('node:test');
const assert = require('node:assert/strict');
const { fresh, seen } = require('../../main/resources/static/js/teacher_news.js');

test('given 새 소식 when 한 번 보면 then 같은 소식은 다시 안 보이고 다음 소식은 보인다', () => {
  // given
  const map = new Map(), store = { getItem: k => map.get(k) ?? null, setItem: (k, v) => map.set(k, v) };
  assert.equal(fresh('a', store), true);
  // when
  seen('a', store);
  // then
  assert.equal(fresh('a', store), false);
  assert.equal(fresh('b', store), true);
});

test('given 저장소를 못 쓰는 브라우저 when 소식을 보면 then 오류 없이 보인다', () => {
  // given
  const broken = { getItem() { throw new Error(); }, setItem() { throw new Error(); } };
  // when / then
  seen('a', broken);
  assert.equal(fresh('a', broken), true);
});
