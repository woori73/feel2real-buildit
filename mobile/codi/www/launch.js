const retry = document.getElementById('retry');
if (retry) {
  retry.addEventListener('click', () => window.location.replace(codiEntry));
  // 배포로 서버가 잠깐 꺼진 동안이면 사람이 누르지 않아도 다시 연결한다.
  window.setTimeout(() => window.location.replace(codiEntry), 5000);
} else {
  window.location.replace(codiEntry);
}
