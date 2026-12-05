'use strict';

function bindCodiQuick(win, doc) {
  const handoff = win.CodiHandoff.bindHandoff(doc, false, async sentence => {
    await win.navigator.clipboard.writeText(sentence);
    return true;
  }, () => win.open('https://claude.ai/new', '_blank', 'noopener'));
  for (const button of doc.querySelectorAll('[data-codi-prompt]')) {
    button.addEventListener('click', event => {
      if (!button.dataset.codiPrompt?.trim()) return;
      event.preventDefault();
      return handoff(button.dataset.codiPrompt);
    });
  }
}

if (typeof module !== 'undefined' && module.exports) module.exports = { bindCodiQuick };
if (typeof document !== 'undefined') bindCodiQuick(window, document);
