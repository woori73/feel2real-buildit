const { test } = require('node:test');
const assert = require('node:assert/strict');
const contacts = require('../../main/resources/static/js/codi_contacts.js');

const book = [
  { name: '하늘 예시', phones: ['010-1111-2222'] },
  { name: '가람 예시', phones: ['+82 10-3333-4444', '010 3333 4444'] },
  { name: '나래 예시', phones: ['02-123-4567'] },
  { name: '', phones: ['01055556666'] }
];

test('given a phone address book when preparing then every person with a mobile number is kept in 가나다 order', async () => {
  // given / when
  const people = await contacts.prepare(book);
  // then: 휴대폰 번호 없는 사람(유선만)은 맞출 수 없어 빠지고, 나머지는 이름순(이름 없으면 번호)
  assert.deepEqual(people.map(p => p.name), ['010-5555-6666', '가람 예시', '하늘 예시']);
  assert.deepEqual(people[1].phones, ['01033334444']);
});

test('given a mobile number when showing it on the device then it is formatted for reading', () => {
  // given / when / then
  assert.equal(contacts.formatPhone('01033334444'), '010-3333-4444');
  assert.equal(contacts.formatPhone('0111234567'), '011-123-4567');
});

test('given prepared contacts when building the match request then no name or raw number leaves the phone', async () => {
  // given
  const people = await contacts.prepare(book);
  // when
  const body = contacts.matchBody(people.flatMap(p => p.hashes));
  // then: 바꾼 번호(알아볼 수 없는 값)만 간다
  assert.deepEqual(Object.keys(JSON.parse(body)), ['hashes']);
  for (const person of book) {
    if (person.name) assert.equal(body.includes(person.name), false, person.name);
    for (const phone of person.phones) {
      assert.equal(body.includes(phone), false, phone);
      assert.equal(body.includes(phone.replace(/[^0-9]/g, '')), false, phone);
    }
  }
  assert.equal(body.includes('01033334444'), false);
  for (const hash of JSON.parse(body).hashes) assert.match(hash, /^[0-9a-f]{64}$/);
});

test('given an invite for one person when opening the text message then the number and my link are prefilled', () => {
  // given / when
  const href = contacts.smsHref('01011112222', '같이 써 봐요', 'https://example.test/i/abc');
  // then: 보내기는 사용자가 문자 앱에서 누른다
  assert.equal(href, 'sms:01011112222?body=' + encodeURIComponent('같이 써 봐요\nhttps://example.test/i/abc'));
});
