"use strict";

function enterStudentApp() {
  if (document.prerendering || document.visibilityState !== "visible") return;
  document.removeEventListener("visibilitychange", enterStudentApp);
  document.removeEventListener("prerenderingchange", enterStudentApp);
  document.getElementById("student-invite-entry").requestSubmit();
}

document.addEventListener("visibilitychange", enterStudentApp);
document.addEventListener("prerenderingchange", enterStudentApp);
enterStudentApp();
