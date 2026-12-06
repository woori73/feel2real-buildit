document.querySelectorAll('[data-copy]').forEach(button => {
  button.addEventListener('click', async () => {
    const field = document.getElementById(button.dataset.copy);
    const feedback = document.getElementById('feedback');
    try {
      await navigator.clipboard.writeText(field.value);
      feedback.textContent = '주소를 복사했습니다.';
    } catch {
      field.focus();
      field.select();
      feedback.textContent = '선택한 주소를 길게 눌러 복사하세요.';
    }
  });
});

document.querySelectorAll('iframe[data-preview]').forEach(frame => {
  frame.parentElement.addEventListener('toggle', () => {
    if (frame.parentElement.open && !frame.hasAttribute('src')) frame.src = frame.dataset.preview;
  });
});
