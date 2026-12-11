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

// 자동 제작 연결: GitHub 호출 토큰 붙여 넣기 · 다시 연결 · 시험 실행. 토큰 값은 화면에 다시 보이지 않는다.
// Claude 토큰은 F2R에 보내지 않는다(원장이 GitHub secret에 직접 넣는다).
(() => {
  const section = document.getElementById("worker-connection");
  if (!section) return;
  const message = document.getElementById("connection-message");
  const form = document.getElementById("worker-form");
  const show = (status) => {
    document.getElementById("worker-status").textContent = status.label;
    document.getElementById("worker-reason").textContent = status.reason ? " — " + status.reason : "";
  };
  const call = async (url, body) => {
    const r = await fetch(url, {
      method: "POST",
      credentials: "same-origin",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(body || {}),
    });
    const data = await r.json().catch(() => ({}));
    if (!r.ok) throw Error(data.message || data.error || "요청 실패 (" + r.status + ")");
    return data;
  };
  document.getElementById("worker-reconnect").addEventListener("click", () => {
    form.hidden = !form.hidden;
  });
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    const button = form.querySelector("button[type=submit]");
    button.disabled = true;
    try {
      const status = await call("/api/mcp/worker-connection", {
        githubToken: form.githubToken.value,
      });
      form.reset();
      show(status);
      form.hidden = status.connected;
      message.textContent = status.connected
        ? "연결했습니다. 「시험 실행」으로 한 번 확인해 주세요."
        : "연결하지 못했습니다 — " + status.reason;
    } catch (e) {
      message.textContent = e.message;
    } finally {
      button.disabled = false;
    }
  });
  const test = document.getElementById("worker-test");
  test.addEventListener("click", async () => {
    test.disabled = true;
    try {
      const result = await call("/api/mcp/worker-connection/test");
      if (result.status) show(result.status);
      message.textContent = result.message;
    } catch (e) {
      message.textContent = e.message;
    } finally {
      test.disabled = false;
    }
  });
})();
