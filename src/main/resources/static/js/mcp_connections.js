"use strict";
document.querySelectorAll("[data-revoke]").forEach((button) =>
  button.addEventListener("click", async () => {
    button.disabled = true;
    try {
      const r = await fetch(
        "/api/mcp/connections/" +
          encodeURIComponent(button.dataset.revoke) +
          "/revoke",
        { method: "POST", credentials: "same-origin" },
      );
      if (!r.ok) throw Error("연결 폐기 실패 (" + r.status + ")");
      location.reload();
    } catch (e) {
      document.getElementById("connection-message").textContent = e.message;
      button.disabled = false;
    }
  }),
);
const autoSave = document.getElementById("wiki-auto-save");
if (autoSave) {
  autoSave.addEventListener("change", async () => {
    const message = document.getElementById("connection-message");
    autoSave.disabled = true;
    try {
      const r = await fetch("/api/mcp/settings/wiki-auto-save", {
        method: "POST",
        credentials: "same-origin",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ enabled: autoSave.checked }),
      });
      if (!r.ok) throw Error("설정 저장 실패 (" + r.status + ")");
      message.textContent = autoSave.checked
        ? "내신 Wiki 자동 저장을 켰습니다."
        : "내신 Wiki 자동 저장을 껐습니다. 저장 전에 묻습니다.";
    } catch (e) {
      autoSave.checked = !autoSave.checked;
      message.textContent = e.message;
    } finally {
      autoSave.disabled = false;
    }
  });
}
