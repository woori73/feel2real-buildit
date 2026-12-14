(function () {
  'use strict';
  const mobile = /(?<![0-9])01[0-9](?:[.\s-]*[0-9]){7,8}(?![0-9])/u;
  window.codiChatPrivacy = {
    notice: '전화번호는 코디에 입력하지 않아요. 안내문은 초안을 만든 뒤 [카톡으로 보내기]로 학부모님께 직접 보내 주세요.',
    hasMobileNumber: text => typeof text === 'string' && mobile.test(text)
  };
})();
