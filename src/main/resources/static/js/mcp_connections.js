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
document.querySelectorAll("[data-setting]").forEach(setting => {
  setting.addEventListener("change", async () => {
    const message = document.getElementById("connection-message");
    setting.disabled = true;
    try {
      const r = await fetch("/api/mcp/settings/" + setting.dataset.setting, {
        method: "POST",
        credentials: "same-origin",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          enabled: setting.checked,
          ...(setting.dataset.businessId ? { businessId: Number(setting.dataset.businessId) } : {}),
        }),
      });
      if (!r.ok) throw Error("설정 저장 실패 (" + r.status + ")");
      message.textContent = setting.checked
        ? setting.dataset.enabledText : setting.dataset.disabledText;
    } catch (e) {
      setting.checked = !setting.checked;
      message.textContent = e.message;
    } finally {
      setting.disabled = false;
    }
  });
});
